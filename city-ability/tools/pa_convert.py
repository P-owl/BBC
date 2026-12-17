"""playerAnimator(Emotecraft 3판) 모션 → YSM 표준 뼈대(Alex/Steve) 모션 변환.

  python tools/pa_convert.py [이름 ...]        # 변환해서 assets/bbc/ysm_motions/<이름>.json (없으면 전부)
  python tools/pa_convert.py --stats            # 옛 모션 진단 (motion_check 기준값과 견줌)

옮기는 규칙 (playerAnimator · bendy-lib 동작과 YSM 슬롯 약속에서):
  팔 · 다리 · 머리 회전 (pitch, yaw, roll)  → 같은 값 그대로 Bedrock (x, y, z)  [두 공간이 S=diag(-1,-1,1) 관계라 상쇄]
  bend (팔꿈치 · 무릎)                         → 아래팔 · 정강이 x  (팔 음수 = 앞으로 굽힘, 다리 양수 = 뒤로 굽힘 — 부호 같음)
  팔 z (픽셀, 음수 = 앞)                       → 팔 위치 z 그대로
  body (몸 전체, 발 위 0.7칸 축)                → AllBody 회전 (-pitch, -yaw, roll), 축 차이(12 - 11.2 px)는 위치로 보정
  body 위치 (블록, z 양수 = 앞)                 → AllBody 위치 픽셀 (-16x, 16y, -16z)
값 보간은 playerAnimator 그대로 (키마다 '들어오는' 이징) 60Hz 로 뽑은 뒤, YSM 재생기와 같은 Catmull-Rom 으로
오차 0.4° 안에 들어올 때까지 키를 더함 → 모양은 그대로 옮겨짐.
"""
import json, math, os, sys, glob
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import motion_check

RES = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'bbc')
PA = os.path.join(RES, 'player_animations')
OUT = os.environ.get('BBC_YSM_OUT') or os.path.join(RES, 'ysm_motions')
FPS = 60
PIVOT_PA = 11.2      # playerAnimator 몸 회전 축 (발 위 0.7칸, 픽셀)
PIVOT_ALL = 12.0     # Alex AllBody 피벗


def ease(name, f):
    n = name.upper().replace('EASE', '')
    if n == 'LINEAR': return f
    if n == 'CONSTANT': return 0.0
    if n == 'OUTQUAD': return 1 - (1 - f) ** 2
    if n == 'INQUAD': return f * f
    if n == 'INOUTQUAD': return 2 * f * f if f < 0.5 else 1 - (-2 * f + 2) ** 2 / 2
    if n == 'INOUTSINE': return -(math.cos(math.pi * f) - 1) / 2
    if n == 'OUTSINE': return math.sin(f * math.pi / 2)
    if n == 'INSINE': return 1 - math.cos(f * math.pi / 2)
    if n == 'OUTEXPO': return 1 if f >= 1 else 1 - 2 ** (-10 * f)
    if n == 'INEXPO': return 0 if f <= 0 else 2 ** (10 * f - 10)
    if n == 'OUTCUBIC': return 1 - (1 - f) ** 3
    if n == 'INCUBIC': return f ** 3
    if n == 'INOUTCUBIC': return 4 * f ** 3 if f < 0.5 else 1 - (-2 * f + 2) ** 3 / 2
    if n == 'OUTBACK':
        c1 = 1.70158; c3 = c1 + 1
        return 1 + c3 * (f - 1) ** 3 + c1 * (f - 1) ** 2
    return f


PARTS = ('head', 'body', 'rightArm', 'leftArm', 'rightLeg', 'leftLeg')
AXES = ('pitch', 'yaw', 'roll', 'bend', 'z', 'x', 'y')


class Emote:
    def __init__(self, path):
        a = json.load(open(path, encoding='utf-8'))
        e = a['emote']
        self.name = os.path.basename(path)[:-5]
        self.loop = e.get('isLoop', False); self.ret = e.get('returnTick', 0)
        self.end = e['endTick']; self.stop = e.get('stopTick', self.end + 1)
        self.tr = {}
        for m in e['moves']:
            for p in PARTS:
                if p in m:
                    for ax, v in m[p].items():
                        self.tr.setdefault(p, {}).setdefault(ax, []).append((m['tick'], v, m['easing']))
        for p in self.tr:
            for ax in self.tr[p]:
                self.tr[p][ax].sort(key=lambda k: k[0])

    def has(self, part, ax=None):
        return part in self.tr and (ax is None or ax in self.tr[part])

    def value(self, part, ax, t):
        keys = self.tr.get(part, {}).get(ax)
        if not keys: return 0.0
        before = (0, 0.0, 'LINEAR') if keys[0][0] > 0 else keys[0]
        after = None
        for k in keys:
            if k[0] <= t: before = k
            else: after = k; break
        if after is None: return before[1]
        if after[0] == before[0]: return before[1]
        f = (t - before[0]) / (after[0] - before[0])
        return before[1] + (after[1] - before[1]) * ease(after[2], f)


def _rot(rx, ry, rz):
    """그림 공간 행렬 Rz·Ry·Rx (라디안)"""
    cx, sx, cy, sy, cz, sz = math.cos(rx), math.sin(rx), math.cos(ry), math.sin(ry), math.cos(rz), math.sin(rz)
    return np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]) @ np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]) @ np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])


LIMB = {'rightArm': ('RightArm', 'RightForeArm'), 'leftArm': ('LeftArm', 'LeftForeArm'),
        'rightLeg': ('RightLeg', 'RightLowerLeg'), 'leftLeg': ('LeftLeg', 'LeftLowerLeg')}


def pose_at(em, t):
    """틱 t 의 YSM 자세 {뼈: {'rot':[..], 'pos':[..]}} — 키가 없는 부위는 넣지 않음 (YSM 자체 애니메이션이 돎)"""
    out = {}
    if em.has('head'):
        out['Head'] = {'rot': [em.value('head', 'pitch', t), em.value('head', 'yaw', t), em.value('head', 'roll', t)]}
    for part, (up, low) in LIMB.items():
        if not em.has(part): continue
        d = {'rot': [em.value(part, 'pitch', t), em.value(part, 'yaw', t), em.value(part, 'roll', t)]}
        if em.has(part, 'z'): d['pos'] = [0, 0, em.value(part, 'z', t)]
        out[up] = d
        if em.has(part, 'bend'): out[low] = {'rot': [em.value(part, 'bend', t), 0, 0]}
    if em.has('body'):
        p, y, r = em.value('body', 'pitch', t), em.value('body', 'yaw', t), em.value('body', 'roll', t)
        bx, by, bz = em.value('body', 'x', t), em.value('body', 'y', t), em.value('body', 'z', t)
        # 그림 공간: playerAnimator 몸 회전은 그대로 (pitch+ = 젖힘), Bedrock 으로는 (-p, -y, r)
        Rm = _rot(math.radians(p), math.radians(y), math.radians(r))
        d = np.array([0.0, PIVOT_PA - PIVOT_ALL, 0.0])
        tr = d - Rm @ d + 16 * np.array([bx, by, -bz])
        out['AllBody'] = {'rot': [-p, -y, r], 'pos': [-tr[0], tr[1], tr[2]]}
    return out


def _cr_eval(keys, t):
    return motion_check._cr(keys, t)


def fit(samples, must, tol=0.4):
    """samples: [(t, [x,y,z])] 60Hz. must: 꼭 넣을 시각들. Catmull-Rom 오차가 tol 안이 될 때까지 키를 더함"""
    ts = [s[0] for s in samples]
    idx = sorted({0, len(samples) - 1} | {min(range(len(ts)), key=lambda i: abs(ts[i] - m)) for m in must})
    while True:
        keys = [(ts[i], samples[i][1]) for i in idx]
        worst, wi = 0.0, -1
        for i, (t, v) in enumerate(samples):
            e = _cr_eval(keys, t)
            err = max(abs(e[k] - v[k]) for k in range(3))
            if err > worst: worst, wi = err, i
        if worst <= tol or wi in idx: break
        idx = sorted(set(idx) | {wi})
    # 값이 그대로인 연속 키 줄이기 (양 끝 키는 둠)
    keys = [(ts[i], samples[i][1]) for i in idx]
    return keys


def dense(em):
    """60Hz 곡선 {(뼈, 'rot'|'pos'): numpy (n+1, 3)} · 꼭 넣을 시각(원래 키) · 길이(초)"""
    L = em.end / 20.0
    n = int(round(L * FPS))
    frames = [pose_at(em, i / FPS * 20) for i in range(n + 1)]
    key_ticks = sorted({k[0] for p in em.tr.values() for ax in p.values() for k in ax})
    must = [t / 20.0 for t in key_ticks if t <= em.end]
    ch = {}
    for b in sorted({b for f in frames for b in f}):
        for c in ('rot', 'pos'):
            if c not in frames[0].get(b, {}): continue
            arr = np.array([frames[i][b][c] for i in range(n + 1)], float)
            if c == 'pos' and np.abs(arr).max() < 1e-6: continue
            ch[(b, c)] = arr
    return ch, must, L


def pack(ch, must, L, name, loop=False, tol_rot=0.4, tol_pos=0.05, extra=None):
    """60Hz 곡선 → 모션 dict (Catmull-Rom 키)"""
    bones = {}
    for (b, c), arr in sorted(ch.items()):
        samples = [(i / FPS, arr[i].tolist()) for i in range(len(arr))]
        keys = fit(samples, must, tol_rot if c == 'rot' else tol_pos)
        bones.setdefault(b, {})[c] = {f'{t:.3f}': [round(float(x), 2) for x in v] for t, v in keys}
    m = {'length': round(L, 3), 'blend_in': 0.1, 'blend_out': 0.15, 'hold': False, 'bones': bones, 'source': name}
    if loop: m['loop'] = True; m['blend_in'] = 0.2; m['blend_out'] = 0.2
    if extra: m.update(extra)
    return m


def convert(em, improved=True):
    ch, must, L = dense(em)
    if improved:
        import ysm_improve
        n = int(round(L * FPS)) + 1
        ch = ysm_improve.improve(ch, n, L, kind_of(em.name), em.loop, em.name)
        must = sorted(set(must))
    return pack(ch, must, L, ('auto:' if improved else 'pa:') + em.name, em.loop)


def all_names():
    return sorted(os.path.basename(p)[:-5] for p in glob.glob(os.path.join(PA, '*.json')))


def kind_of(name):
    if name.startswith(('stance', 'run', 'walk', 'air_', 'ul_fly')) or name.endswith(('_walk', '_arms')): return 'loco'
    if name.startswith(('hit', 'knock', 'down', 'getup', 'parry_hit', 'stagger')): return 'react'
    return 'combat'


if __name__ == '__main__':
    args = [a for a in sys.argv[1:] if not a.startswith('--')]
    names = args or all_names()
    if '--stats' in sys.argv:
        import collections
        agg = collections.defaultdict(list)
        for nm in names:
            em = Emote(os.path.join(PA, nm + '.json'))
            m = convert(em, '--raw' not in sys.argv)
            s = motion_check.measure(m)
            agg[kind_of(nm)].append((nm, s))
        for k, lst in agg.items():
            big = sum(s['big'] for _, s in lst); an = sum(s['antic'] for _, s in lst); ov = sum(s['over'] for _, s in lst)
            peaks = sorted(s['peak'][0] for _, s in lst)
            print(f"{k}: {len(lst)}개 큰 동작 {big} 예비 {100 * an / max(1, big):.0f}% 오버슈트 {100 * ov / max(1, big):.0f}% 최고속도 중앙 {peaks[len(peaks) // 2]:.0f}°/s 상위10% {peaks[int(len(peaks) * 0.9)]:.0f}")
        sys.exit()
    os.makedirs(OUT, exist_ok=True)
    for nm in names:
        em = Emote(os.path.join(PA, nm + '.json'))
        m = convert(em)
        with open(os.path.join(OUT, nm + '.json'), 'w', encoding='utf-8') as f:
            json.dump(m, f, ensure_ascii=False, separators=(',', ':'))
    print('converted', len(names))
