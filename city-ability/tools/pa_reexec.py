"""옛 모션 다시 실행 (2판 자동 리메이크) — 설계(키 자세 · 판정 틱 · 길이)는 옛 모션 그대로, 실행은 코토네 방식으로.

pa_convert(1판)는 관절 각도를 그대로 옮기고 곡선만 손봤다. 여기서는 옛 모션의 키 자세마다
  손 · 발 · 팔꿈치 · 무릎이 '공간 어디에 있었는지' 를 뽑아 목표점으로 삼고, alex_author 로 다시 푼다:
  · 손발은 목표점을 매 프레임 IK (공간에서 매끄러운 길 — 오일러 보간으로 팔이 비틀려 도는 일 없음)
  · 몸 회전은 엉덩이 · 허리 · 가슴에 나눔 (다리를 든 키는 엉덩이가 다 돎)
  · 땅에 있던 발이 두 키 사이 2.5px 안으로만 움직였으면 미끄럼으로 보고 그 자리에 고정 (내딛기는 그대로)
  · 옛 이징 모양(빠르게 들어가 천천히 멈춤 등)은 구간 1/3 · 2/3 자리 자세를 키로 더 넣어 지킴
  · 한 틱 만에 끝나는 타격(EASEOUTEXPO) 뒤엔 2프레임 지나쳤다(오버슈트) 자리잡음, 아래팔은 1프레임 늦게 (채찍)
  python tools/pa_reexec.py [이름 ...]    (없으면 skip 목록 · 손으로 만든 것 빼고 전부)
"""
import json, math, os, sys
import numpy as np
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import pa_convert as PC
import alex_author as A
from alex_author import Pose

def hand_made(name):
    """손으로 다시 만든 모션 (remake_*.py → source 'author:') 은 덮어쓰지 않음"""
    p = os.path.join(A.OUT, name + '.json')
    try: return json.load(open(p, encoding='utf-8')).get('source', '').startswith('author:')
    except Exception: return False


def world_points(res):
    """변환된 자세(Bedrock 값) → 손 · 팔꿈치 · 어깨 · 발 · 무릎 월드 자리"""
    W = A.trunk(res)
    out = {}
    for sd in ('R', 'L'):
        up, lo = A.SIDE[sd][:2]
        if up in res:
            a = list(res[up]['rot']) + [res.get(lo, {}).get('rot', [0])[0]]
            s, e, h = A.arm_points(W['Arm'], sd, a)
            out[sd] = (s, e, h, a)
        up, lo = A.SIDE[sd][3:]
        if up in res:
            a = list(res[up]['rot']) + [res.get(lo, {}).get('rot', [0])[0]]
            hp, kn, so, _ = A.leg_points(W['DownBody'], sd, a)
            out[sd + 'F'] = (hp, kn, so, a)
    return out


def split_body(rot, lift):
    """몸 전체 회전 → (엉덩이, 허리, 가슴). 다리를 든 만큼 엉덩이가 다 돎"""
    r = min(1.0, max(0.0, (lift - 25) / 35))
    hx, hy, hz = 0.6 + 0.4 * r, 0.4 + 0.6 * r, 0.6 + 0.4 * r
    hipv = [rot[0] * hx, rot[1] * hy, rot[2] * hz]
    rest = [rot[0] - hipv[0], rot[1] - hipv[1], rot[2] - hipv[2]]
    waist = [rest[0] * 0.5, rest[1] * 0.55, rest[2] * 0.6]
    chest = [rest[i] - waist[i] for i in range(3)]
    return hipv, waist, chest


def pole_of(s, e, h, fallback):
    mid = (s + h) / 2; v = e - mid; n = np.linalg.norm(v)
    return tuple(v / n) if n > 0.35 else fallback


def build_pose(res, walk=False):
    """옛 키 자세 → Pose: 몸통은 엉덩이 · 허리 · 가슴에 나눔, 팔다리는 옛 관절 각도 그대로 (각도로 이음 — 큰 휘두름이 몸을 뚫지 않음).
    발 자리(땅에 붙은지)는 따로 돌려줌 — 디딘 구간은 build 의 plant 창에서 IK 로 고정"""
    pts = world_points(res)
    lift = 0.0
    for leg in ('RightLeg', 'LeftLeg'):
        if leg in res: lift = max(lift, abs(res[leg]['rot'][0]))
    p = Pose()
    if 'AllBody' in res and walk:
        # 걷기: 다리 · 엉덩이 · 몸 높이는 YSM 모델 걷기에 맡김 (발이 실제 이동과 맞음) — 자세의 몸 돌림은 허리 · 가슴이 다 가짐
        r = res['AllBody']['rot']
        p.hip = A.hip((0, 0, 0), (0, 0, 0)); p.waist = (r[0] * 0.5, r[1] * 0.55, r[2] * 0.5); p.chest = (r[0] * 0.5, r[1] * 0.45, r[2] * 0.5)
    elif 'AllBody' in res:
        hp, w, c = split_body(res['AllBody']['rot'], lift)
        p.hip = A.hip(tuple(hp), tuple(res['AllBody'].get('pos', (0, 0, 0))))
        p.waist, p.chest = tuple(w), tuple(c)
    else:
        p.hip = A.hip((0, 0, 0), (0, 0, 0)); p.waist = (0, 0, 0); p.chest = (0, 0, 0)
    p.head = tuple(res['Head']['rot']) if 'Head' in res else None
    for sd, attr in (('R', 'rh'), ('L', 'lh')):
        up, lo = A.SIDE[sd][:2]
        if up in res: setattr(p, attr, tuple(res[up]['rot']) + (res.get(lo, {}).get('rot', [0])[0],))
    feet = {}
    if not walk:
        for sd, attr in (('R', 'rf'), ('L', 'lf')):
            up, lo = A.SIDE[sd][3:]
            if up in res:
                setattr(p, attr, tuple(res[up]['rot']) + (res.get(lo, {}).get('rot', [0])[0],))
                feet[sd] = pts[sd + 'F'][2]
    return p, feet


def plant_windows(times, feet_seq, L, always=False):
    """땅에 붙은 발이 이어지는 구간 (두 키 사이 2.5px 안으로만 움직임) → [(시작, 끝, 'R'|'L')]"""
    out = []
    for sd in ('R', 'L'):
        run = None
        for i, (t, f) in enumerate(zip(times, feet_seq)):
            q = f.get(sd)
            on = q is not None and q[1] < 1.5
            if on and run is not None:
                q0 = feet_seq[run[1]][sd]
                if math.hypot(q[0] - q0[0], q[2] - q0[2]) >= 2.5 and not always: on = False
            if on:
                if run is None: run = [t, i, t]
                else: run[2] = t
            else:
                if run is not None and run[2] > run[0]: out.append((run[0], run[2], sd))
                run = [t, i, t] if (q is not None and q[1] < 1.5) else None
        if run is not None and run[2] > run[0]: out.append((run[0], run[2], sd))
    return out


def reexec(name, write=True):
    em = PC.Emote(os.path.join(PC.PA, name + '.json'))
    L = em.end / 20.0
    ticks = sorted({k[0] for part in em.tr.values() for ax in part.values() for k in ax if k[0] <= em.end} | {0, em.end})
    # 구간마다 이징 모양을 지키는 중간 자리 (1/3 · 2/3), 한 틱 구간은 빼고
    strikes = set()
    for part in em.tr.values():
        for ax in part.values():
            for k in ax:
                if k[2].upper() == 'EASEOUTEXPO': strikes.add(k[0])
    # 한 번에 뻗는 타격 (EASEOUTEXPO 키): 옛 판은 1/60초에 90% 를 가서 순간이동처럼 보임 →
    #   그 타격의 관절 변화가 1,700°/s 안에 들도록 앞 키(끌어당긴 자세)를 앞당김 (최대 0.12초 전), 그 구간엔 중간 키를 안 넣어 매끄러운 S 로
    from scipy.spatial.transform import Rotation as _R
    def big_angle(a, b):
        pa_, pb_ = PC.pose_at(em, a), PC.pose_at(em, b)
        best = 0.0
        for bone in ('RightArm', 'LeftArm', 'RightLeg', 'LeftLeg', 'AllBody'):
            if bone in pa_ and bone in pb_:
                best = max(best, math.degrees(_R.from_matrix(A.Rb(pa_[bone]['rot']).T @ A.Rb(pb_[bone]['rot'])).magnitude()))
        return best
    strike_seg = {}                      # 앞 키 틱 → (판정 틱, 새 시각(초))
    for h in sorted(strikes):
        prevs = [t for t in ticks if t < h]
        if not prevs: continue
        hp = prevs[-1]
        D = min(0.12, max((h - hp) / 20.0, big_angle(hp, h) / 1700.0))
        floor = (prevs[-2] / 20.0 + 0.02) if len(prevs) >= 2 else 0.0
        strike_seg[hp] = (h, min(hp / 20.0, max(floor, h / 20.0 - D)))
    samples = []                         # (틱, 시각(초))
    for a, b in zip(ticks, ticks[1:]):
        ta = strike_seg[a][1] if a in strike_seg else a / 20.0
        samples.append((a, ta))
        if a in strike_seg and strike_seg[a][0] == b: continue
        # 다음 키가 앞당겨졌으면 이 구간 중간 키도 그 시각 안으로 눌러 담음
        tb = strike_seg[b][1] if b in strike_seg else b / 20.0
        inner = [a + (b - a) / 3, a + 2 * (b - a) / 3] if b - a >= 3 else [a + 1] if b - a == 2 else []
        for q in inner: samples.append((q, ta + (tb - ta) * (q - a) / (b - a)))
    samples.append((ticks[-1], ticks[-1] / 20.0))
    walk = name.endswith('_walk')
    keys, feet_seq = [], []
    for tk, tsec in samples:
        res = PC.pose_at(em, tk)
        p, f = build_pose(res, walk=walk)
        feet_seq.append(f)
        keys.append((tsec, p))
    still = name.startswith(('stance', 'guard')) and not walk          # 자세 · 가드 되풀이: 발은 내내 그 자리
    plant = [] if (em.loop and not still) else plant_windows([t for t, _ in keys], feet_seq, L, always=still)
    # 타격 뒤 오버슈트: 판정 틱 +2프레임에 그 타격의 관절 변화 방향으로 8% 더 (최대 8°), 몸 돌림도 12% 더
    extra = []
    times = [t for t, _ in keys]
    for h in sorted(strikes):
        th = h / 20.0
        if th <= 0 or th >= L - 0.08: continue
        i = min(range(len(times)), key=lambda j: abs(times[j] - th))
        if i == 0: continue
        p0, p1 = keys[i - 1][1], keys[i][1]
        po = p1.copy()
        for attr in ('rh', 'lh', 'rf', 'lf'):
            a0, a1 = getattr(p0, attr), getattr(p1, attr)
            if a0 and a1 and not isinstance(a1[0], str):
                d = [y - x for x, y in zip(a0, a1)]
                n = math.sqrt(sum(x * x for x in d))
                if n > 20:
                    k = min(8.0, 0.08 * n) / n
                    setattr(po, attr, tuple(y + k * dd for y, dd in zip(a1, d)))
        po.chest = tuple(c1 + 0.12 * (c1 - c0) for c0, c1 in zip(p0.chest, p1.chest))
        t_over = th + 2 / 60
        if all(abs(t_over - t) > 1 / 60 for t in times): extra.append((t_over, po))
    keys = sorted(keys + extra, key=lambda k: k[0])
    kind = PC.kind_of(name)
    post = None
    if em.loop and name.startswith('stance') and not walk:
        import ysm_improve
        post = lambda ch, n, L_: ysm_improve.breathe(ch, n, L_)     # 자세: 가슴 · 어깨 · 머리 숨쉬기 (손은 가슴을 따라 같이 들썩)
    m = A.build(name, L, keys, lag={'RightForeArm': 1 / 60, 'LeftForeArm': 1 / 60}, loop=em.loop, kind=kind, write=False,
                blend_in=0.2 if em.loop else 0.1, blend_out=0.2 if em.loop else 0.15, post=post, plant=plant)
    if walk:
        for b in ('AllBody', 'RightLeg', 'LeftLeg', 'RightLowerLeg', 'LeftLowerLeg'): m['bones'].pop(b, None)
    m['source'] = 'reexec:' + name
    if write:
        with open(os.path.join(A.OUT, name + '.json'), 'w', encoding='utf-8') as f:
            json.dump(m, f, ensure_ascii=False, separators=(',', ':'))
    return m


if __name__ == '__main__':
    names = [a for a in sys.argv[1:] if not a.startswith('--')] or [n for n in PC.all_names() if not hand_made(n)]
    bad = []
    for n in names:
        try: reexec(n)
        except Exception as e: bad.append((n, repr(e))); print('실패', n, e)
    print('완료', len(names) - len(bad), '실패', len(bad))
