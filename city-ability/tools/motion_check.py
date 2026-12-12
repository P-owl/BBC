"""YSM 모션 자동 검사 — 생성기(ysm_motions.py)가 모션을 쓴 뒤 부름.

받은 YSM 모델 21개 · 애니메이션 1,620개를 같은 잣대(60Hz 곡선)로 잰 분류별 기준값과 견줘서 벗어나는 곳을 알려 줌.
곡선 계산은 이 파일 안에서 다 함 (모델 데이터는 없음, 기준 숫자만).

  큰 동작   = 멈춤과 멈춤 사이에 한 뼈가 25° 넘게 도는 구간
  예비동작  = 큰 동작 바로 앞에 반대쪽으로 2° 넘게, 그 동작보다 작게 움직임
  오버슈트  = 큰 동작 바로 뒤에 반대쪽으로 2° 넘게, 그 동작의 60% 보다 작게 되돌아옴

발 미끄럼 · 소품이 머리를 뚫는지는 뼈대 측정값이 필요해서, BBC_FK 환경변수로 로컬 도구 폴더를 주면 그쪽 fk_check 를 같이 부름.
"""
import math, os, sys

FPS = 60
STOP_V, BIG = 15.0, 25.0
MAJOR = {'UpBody': 'torso', 'UpperBody': 'torso', 'Head': 'head', 'AllBody': 'root',
         'RightArm': 'arm', 'LeftArm': 'arm', 'RightForeArm': 'fore', 'LeftForeArm': 'fore', 'RightHand': 'hand', 'LeftHand': 'hand',
         'RightLeg': 'leg', 'LeftLeg': 'leg', 'RightLowerLeg': 'shin', 'LeftLowerLeg': 'shin'}

# 분류별 기준값 — (큰 동작 길이 p25, p75 초, 예비동작 %, 오버슈트 %, 초당 큰 동작 p90)
REF = {
    'combat': (0.27, 0.50, 34, 25, 18.0),
    'emote':  (0.20, 0.45, 42, 26, 17.6),
    'react':  (0.22, 0.28, 33, 19, 24.4),
    'dance':  (0.20, 0.48, 45, 25, 19.6),
    'loco':   (0.08, 0.48, 41, 6, 16.0),
}
MAX_BIG_PER_BONE = 3
MAX_SPEED = 2000.0   # °/s — 넘으면 한 프레임에 튀어 보임


def _cr(keys, t):
    """Catmull-Rom (YsmMotionPlayer 와 같은 식). keys: [(t, [x,y,z])] 정렬됨"""
    n = len(keys)
    if n == 1 or t <= keys[0][0]: return keys[0][1]
    if t >= keys[-1][0]: return keys[-1][1]
    i = 0
    while i < n - 2 and t > keys[i + 1][0]: i += 1
    u = (t - keys[i][0]) / max(1e-6, keys[i + 1][0] - keys[i][0])
    p0, p1, p2, p3 = keys[max(0, i - 1)][1], keys[i][1], keys[i + 1][1], keys[min(n - 1, i + 2)][1]
    u2, u3 = u * u, u * u * u
    return [0.5 * (2 * p1[k] + (-p0[k] + p2[k]) * u + (2 * p0[k] - 5 * p1[k] + 4 * p2[k] - p3[k]) * u2 + (-p0[k] + 3 * p1[k] - 3 * p2[k] + p3[k]) * u3) for k in range(3)]


def _curve(chan, length):
    keys = sorted((float(t), v) for t, v in chan.items())
    return [_cr(keys, i / FPS) for i in range(int(length * FPS) + 1)]


def _speed(rot):
    s = [0.0] + [math.dist(rot[i], rot[i - 1]) * FPS for i in range(1, len(rot))]
    return [s[0]] + [(s[i - 1] + s[i] + s[i + 1]) / 3 for i in range(1, len(s) - 1)] + [s[-1]] if len(s) > 2 else s


def _moves(rot, sp):
    n = len(sp); stops = [0]
    for i in range(1, n - 1):
        if sp[i] <= sp[i - 1] and sp[i] <= sp[i + 1]:
            loc = max(sp[max(0, i - 30):min(n, i + 30)])
            if (sp[i] < STOP_V or sp[i] < 0.15 * loc) and i - stops[-1] >= 3: stops.append(i)
    if n - 1 - stops[-1] >= 3: stops.append(n - 1)
    out = []
    for a, b in zip(stops, stops[1:]):
        d = [rot[b][j] - rot[a][j] for j in range(3)]
        out.append((a, b, d, math.sqrt(sum(x * x for x in d))))
    return out


def measure(m):
    """모션 dict → 통계 (뼈별 큰 동작 목록 포함)"""
    L = m['length']; per = {}; big = antic = over = 0; durs = []; peak = (0, '', 0)
    for b, ch in m['bones'].items():
        if b not in MAJOR or 'rot' not in ch: continue
        rot = _curve(ch['rot'], L); sp = _speed(rot); mv = _moves(rot, sp)
        lst = []
        for k, (a, e, d, mag) in enumerate(mv):
            if mag <= BIG: continue
            tag = ''
            if k > 0:
                pd, pm = mv[k - 1][2], mv[k - 1][3]
                if 2 < pm < mag and sum(p * q for p, q in zip(pd, d)) < 0: tag += 'A'; antic += 1
            if k + 1 < len(mv):
                nd, nm = mv[k + 1][2], mv[k + 1][3]
                if 2 < nm < 0.6 * mag and sum(p * q for p, q in zip(nd, d)) < 0: tag += 'O'; over += 1
            big += 1; durs.append((e - a) / FPS)
            lst.append((a / FPS, e / FPS, mag, tag))
        per[b] = lst
        i = max(range(len(sp)), key=lambda j: sp[j])
        if sp[i] > peak[0]: peak = (sp[i], b, i / FPS)
    durs.sort()
    return {'length': L, 'big': big, 'antic': antic, 'over': over, 'dur': durs[len(durs) // 2] if durs else None,
            'bps': big / L if L > 0 else 0, 'per_bone': per, 'peak': peak}


def check(name, m, kind='emote', fk=None, allow=()):
    """경고 목록 돌려줌 (빈 목록 = 통과). fk: {'prop': 모델 json 경로} 를 주면 로컬 FK 검사도. allow: 알고 둔 경고 (글자 일부)"""
    ref = REF.get(kind, REF['emote'])
    s = measure(m); w = []
    if s['big'] == 0: return [f'{name}: 큰 동작이 없음 (25° 넘게 도는 뼈가 없다)']
    d25, d75, ra, ro, bps90 = ref
    if s['dur'] is not None and s['dur'] < d25 * 0.6: w.append(f"큰 동작이 너무 짧음 {s['dur']:.2f}초 (기준 {d25}~{d75})")
    if s['dur'] is not None and s['dur'] > d75 * 1.5: w.append(f"큰 동작이 너무 김 {s['dur']:.2f}초 (기준 {d25}~{d75})")
    a = 100 * s['antic'] / s['big']; o = 100 * s['over'] / s['big']
    if a < ra - 15: w.append(f'예비동작 부족 {a:.0f}% (기준 {ra}%)')
    if o < ro - 15: w.append(f'오버슈트 부족 {o:.0f}% (기준 {ro}%) — 닿은 뒤 반동')
    if o > ro + 45: w.append(f'오버슈트 많음 {o:.0f}% (기준 {ro}%) — 멈출 때 흔들림 확인')
    if s['bps'] > bps90: w.append(f"바쁨: 초당 큰 동작 {s['bps']:.1f} (기준 상위 10% {bps90})")
    for b, lst in s['per_bone'].items():
        if len(lst) > MAX_BIG_PER_BONE: w.append(f'{b} 큰 동작 {len(lst)}번 — 키를 줄이거나 작게')
    if s['peak'][0] > MAX_SPEED: w.append(f"{s['peak'][1]} {s['peak'][0]:.0f}°/s @ {s['peak'][2]:.2f}초 — 한 프레임에 튀어 보일 수 있음")
    tool = os.environ.get('BBC_FK')
    if tool:
        sys.path.insert(0, tool)
        try:
            import fk_check
            w += fk_check.check(m, fk or {})
        except Exception as e:
            w.append(f'(FK 검사 못 함: {e})')
    ok = [x for x in w if any(a in x for a in allow)]
    w = [x for x in w if x not in ok]
    head = f"[검사] {name} ({kind}) 큰 동작 {s['big']} · 초당 {s['bps']:.1f} · 예비 {a:.0f}% · 오버슈트 {o:.0f}% · 길이 {s['dur']:.2f}초"
    print(head + ('' if w else ' — 통과'))
    for x in w: print('   ⚠ ' + x)
    for x in ok: print('   · (둠) ' + x)
    return w


if __name__ == '__main__':
    import json
    for p in sys.argv[1:]:
        check(os.path.basename(p)[:-5], json.load(open(p, encoding='utf-8')))
