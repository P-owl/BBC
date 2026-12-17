"""옛 모션(playerAnimator 에서 옮긴 60Hz 곡선)에 YSM 모델 애니메이션 원리를 자동으로 입힘.

진단 (pa_convert --stats, 받은 YSM 모델 1,620개 기준값과 견줌):
  전투 362개: 예비동작 16% (기준 34) · 오버슈트 8% (기준 25) · 최고 속도 중앙 2,251°/s (2,000 넘으면 한 프레임에 튐)
  맞기: 예비 14% (33) · 오버슈트 3% (19)
  + 몸이 한 덩어리 (허리 · 가슴이 따로 안 돎 → 비틀면 다리째 돌아 발이 미끄러짐), 머리 · 아래팔이 몸과 같은 프레임에 움직임

고치는 순서 (곡선만 바꿈 — 판정 틱(맞는 순간)은 그대로):
  1. 한 프레임 튐 → 끌어당김(예비)을 앞당겨 끝내고, 그 자리에서 판정 순간까지 빠르게 뻗되 살짝 지나쳤다 자리잡음
  2. 큰 동작 뒤 멈춤 → 작은 오버슈트 · 자리잡기 / 멈춤에서 시작하는 큰 동작 → 작은 예비동작
  3. 몸 회전을 엉덩이 · 허리 · 가슴에 나눔 (다리를 든 동작은 엉덩이가 다 돎)
  4. 머리는 몸이 빨리 돌 때 한 박자 늦게, 아래팔은 2프레임 늦게 (채찍)
  5. 되풀이 자세는 숨쉬기 (가슴 · 어깨 · 머리)
"""
import math
import numpy as np

FPS = 60
LIMBS = ('RightArm', 'LeftArm', 'RightForeArm', 'LeftForeArm', 'RightLeg', 'LeftLeg', 'RightLowerLeg', 'LeftLowerLeg', 'AllBody', 'Head')


def speed(arr):
    v = np.zeros(len(arr))
    v[1:] = np.linalg.norm(np.diff(arr, axis=0), axis=1) * FPS
    return v


def minjerk(u):
    u = np.clip(u, 0, 1)
    return u ** 3 * (10 - 15 * u + 6 * u * u)


def bump(n_up, n_down):
    """0 → 1 → 0 매끄러운 혹 (올라가는 프레임 수, 내려가는 프레임 수)"""
    up = minjerk(np.arange(1, n_up + 1) / n_up)
    dn = 1 - minjerk(np.arange(1, n_down + 1) / n_down)
    return np.concatenate([up, dn])


# ───────────────────────── 1. 튐 → 끌어당겼다 뻗기 ─────────────────────────
def unsnap(arr, vmax=1900.0, overs=True):
    """한두 프레임에 큰 각도를 도는 곳(속도 > vmax)을 찾아: 앞의 끌어당김을 시간상 앞당기고, 그 끝에서 판정 프레임까지
    최소 저크 곡선으로 뻗음 (판정 프레임에 목표의 ~96%, 3프레임 뒤 살짝 지나쳤다가 10프레임 뒤 자리)."""
    a = arr.copy(); n = len(a)
    sp = speed(a)
    i = 1
    events = []
    while i < n:
        if sp[i] > vmax:
            j = i
            while j + 1 < n and sp[j + 1] > vmax * 0.5: j += 1
            events.append((i - 1, j))
            i = j + 1
        else: i += 1
    for s, e in events:
        d = a[e] - a[s]; mag = float(np.linalg.norm(d))
        if mag < 20: continue
        need = int(math.ceil(1.875 * mag / vmax * FPS))          # 이만큼 프레임이면 vmax 안
        pre = max(0, min(8, need - (e - s)))
        if pre == 0: continue
        # 끌어당김 시작 = s 앞의 가장 가까운 멈춤 (최대 0.4초 앞)
        sp2 = speed(a)
        w0 = s
        k = s - 1
        while k > max(0, s - 24):
            if sp2[k] < 40: w0 = k; break
            k -= 1
        else: w0 = max(0, s - 24)
        room = s - w0
        if room < 3: pre = min(pre, max(0, room - 1))
        if pre <= 0: continue
        # [w0, s] 를 [w0, s - pre] 로 눌러 담음 (끌어당긴 자세에 pre 프레임 일찍 도착)
        if s - pre > w0:
            seg = a[w0:s + 1].copy()
            m = (s - pre) - w0
            src = np.linspace(0, len(seg) - 1, m + 1)
            for c in range(3): a[w0:s - pre + 1, c] = np.interp(src, np.arange(len(seg)), seg[:, c])
        start = a[s - pre].copy(); target = arr[e].copy()
        ov = 0.0
        if overs:
            ov = min(0.08 * mag, 8.0)
        # 뻗기: s-pre → e+3 (목표 + 오버슈트) 최소 저크, e+3 → e+12 자리잡기
        dirv = d / mag
        peak = target + dirv * ov
        e3 = min(n - 1, e + (3 if ov > 0 else 0))
        T = e3 - (s - pre)
        for f in range(s - pre, e3 + 1):
            u = (f - (s - pre)) / max(1, T)
            a[f] = start + (peak - start) * minjerk(u)
        if ov > 0:
            e12 = min(n - 1, e + 12)
            for f in range(e3, e12 + 1):
                u = (f - e3) / max(1, e12 - e3)
                base = arr[f]
                a[f] = base + dirv * ov * (1 - minjerk(u))
    return a


# ───────────────────────── 2. 오버슈트 · 예비동작 ─────────────────────────
def moves(arr, stop_v=15.0):
    sp = speed(arr)
    sm = np.convolve(sp, np.ones(3) / 3, mode='same')
    n = len(arr); stops = [0]
    for i in range(1, n - 1):
        if sm[i] <= sm[i - 1] and sm[i] <= sm[i + 1]:
            loc = sm[max(0, i - 30):min(n, i + 30)].max()
            if (sm[i] < stop_v or sm[i] < 0.15 * loc) and i - stops[-1] >= 3: stops.append(i)
    if n - 1 - stops[-1] >= 3: stops.append(n - 1)
    out = []
    for s, e in zip(stops, stops[1:]):
        d = arr[e] - arr[s]
        out.append((s, e, d, float(np.linalg.norm(d))))
    return out, sm


def settle_antic(arr, big=25.0, k_over=0.07, k_ant=0.09):
    a = arr.copy(); n = len(a)
    mv, sm = moves(arr)
    for idx, (s, e, d, mag) in enumerate(mv):
        if mag <= big: continue
        dirv = d / mag
        # 오버슈트: 뒤가 멈춤(6프레임 이상 느림)이고 이미 되돌아오는 움직임이 없으면
        nxt = mv[idx + 1] if idx + 1 < len(mv) else None
        has_over = nxt is not None and 2 < nxt[3] < 0.6 * mag and float(np.dot(nxt[2], d)) < 0
        hold_after = e + 6 < n and sm[e:e + 6].max() < 40
        if not has_over and hold_after:
            A = min(k_over * mag, 6.0)
            b = bump(3, 8) * A
            for k2, f in enumerate(range(e + 1, min(n, e + 1 + len(b)))): a[f] += dirv * b[k2]
        # 예비동작: 앞이 멈춤이고 반대쪽 움직임이 없으면
        prv = mv[idx - 1] if idx > 0 else None
        has_ant = prv is not None and 2 < prv[3] < mag and float(np.dot(prv[2], d)) < 0
        hold_before = s - 6 >= 0 and sm[max(0, s - 6):s + 1].max() < 40
        if not has_ant and hold_before and s >= 7:
            A = min(k_ant * mag, 6.0)
            b = bump(5, 3) * A
            f0 = s - 6
            for k2 in range(len(b)):
                f = f0 + k2
                if 0 <= f < n: a[f] -= dirv * b[k2]
    return a


# ───────────────────────── 3. 몸 회전 나누기 ─────────────────────────
def spine(ch, n):
    if ('AllBody', 'rot') not in ch: return
    B = ch[('AllBody', 'rot')]
    lift = np.zeros(n)
    for leg in ('RightLeg', 'LeftLeg'):
        if (leg, 'rot') in ch:
            lift = np.maximum(lift, np.abs(ch[(leg, 'rot')][:, 0]))
    r = np.clip((lift - 25) / 35, 0, 1)[:, None]          # 다리를 든 만큼 엉덩이가 다 돎 (발차기 · 점프)
    hip = np.concatenate([0.6 + 0.4 * r, 0.4 + 0.6 * r, 0.6 + 0.4 * r], axis=1)     # 엉덩이 몫: x(숙임) · y(돌기) · z(기울기)
    rest = B * (1 - hip)
    ch[('AllBody', 'rot')] = B * hip
    ub = rest * np.array([0.5, 0.55, 0.6]); ubb = rest - ub
    ch[('UpBody', 'rot')] = ch.get(('UpBody', 'rot'), np.zeros((n, 3))) + ub
    ch[('UpperBody', 'rot')] = ch.get(('UpperBody', 'rot'), np.zeros((n, 3))) + ubb


def chest_angle(ch, n):
    out = np.zeros((n, 3))
    for b in ('AllBody', 'UpBody', 'UpperBody'):
        if (b, 'rot') in ch: out += ch[(b, 'rot')]
    return out


def lowpass(x, tau, loop=False):
    """임계 감쇠 2차 (따라가는 늦음). loop 면 두 바퀴 돌려 처음을 맞춤"""
    n = len(x); y = x[0].copy(); v = np.zeros_like(y); out = np.zeros_like(x)
    w = 1.0 / tau; dt = 1.0 / FPS
    rounds = 2 if loop else 1
    for r in range(rounds):
        for i in range(n):
            acc = w * w * (x[i] - y) - 2 * w * v
            v = v + acc * dt; y = y + v * dt
            out[i] = y
    return out


# ───────────────────────── 4. 머리 · 아래팔 늦게 ─────────────────────────
def head_lag(ch, n, loop=False, k=(0.6, 0.75, 0.4), tau=0.05):
    if ('Head', 'rot') not in ch: return
    c = chest_angle(ch, n)
    lp = lowpass(c, tau, loop)
    ch[('Head', 'rot')] = ch[('Head', 'rot')] + (lp - c) * np.array(k)


def delay(arr, frames, loop=False):
    if frames <= 0: return arr
    if loop: return np.roll(arr, frames, axis=0)
    out = arr.copy()
    out[frames:] = arr[:-frames]
    return out


def fore_lag(ch, frames=2, loop=False):
    for b in ('RightForeArm', 'LeftForeArm'):
        if (b, 'rot') in ch: ch[(b, 'rot')] = delay(ch[(b, 'rot')], frames, loop)


# ───────────────────────── 5. 숨쉬기 (되풀이 자세) ─────────────────────────
def breathe(ch, n, L):
    """되풀이 길이 안에 정수 번 (약 2.5~3.5초에 한 번) — 가슴 숙임 ±1.2°, 어깨(Arm) 들썩, 머리는 반 박자 늦게"""
    cyc = max(1, round(L / 3.0))
    t = np.arange(n) / FPS
    ph = 2 * math.pi * cyc * t / L
    s = np.sin(ph)
    def add(b, c, v):
        ch[(b, c)] = ch.get((b, c), np.zeros((n, 3))) + v
    add('UpperBody', 'rot', np.stack([-1.2 * s, 0 * s, 0 * s], 1))
    add('Arm', 'pos', np.stack([0 * s, 0.18 * (s + 1) / 2, 0 * s], 1))
    if ('Head', 'rot') in ch:
        add('Head', 'rot', np.stack([1.0 * np.sin(ph - 0.8), 0 * s, 0 * s], 1))


def limits(ch):
    """관절 한계: 팔꿈치는 뒤로 안 꺾임 (아래팔 x ≤ 0), 무릎은 앞으로 안 꺾임 (정강이 x ≥ 0) — 부드럽게 눌러 담음"""
    for b, sgn in (('RightForeArm', -1), ('LeftForeArm', -1), ('RightLowerLeg', 1), ('LeftLowerLeg', 1)):
        if (b, 'rot') not in ch: continue
        a = ch[(b, 'rot')]
        x = a[:, 0] * sgn          # 굽힘 쪽이 양수
        soft = 3.0
        x = np.where(x < soft, soft * np.exp((np.minimum(x, soft) - soft) / soft), x)
        a[:, 0] = x * sgn


def improve(ch, n, L, kind, loop=False, name=''):
    """ch: {(뼈, 'rot'|'pos'): (n,3)} 를 고쳐서 돌려줌"""
    ch = {k: v.copy() for k, v in ch.items()}
    if not loop:
        for (b, c), arr in list(ch.items()):
            if c != 'rot' or b not in LIMBS: continue
            arr = unsnap(arr, overs=(kind == 'combat'))
            if kind in ('combat', 'react'): arr = settle_antic(arr, k_ant=0.09 if kind == 'combat' else 0.0)
            ch[(b, c)] = arr
    spine(ch, n)
    head_lag(ch, n, loop, tau=0.05 if kind != 'react' else 0.08)
    fore_lag(ch, 1, loop)
    limits(ch)
    if loop and kind == 'loco' and name.startswith('stance') and not name.endswith('_walk'):
        breathe(ch, n, L)
    return ch
