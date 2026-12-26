"""YSM 표준 뼈대(Alex/Steve) 모션 저작 도구 — 손 · 발을 '어디에 둘지'로 자세를 적고 관절 각도는 IK 로 푼다.

코토네 모션 방식(받은 YSM 모델들의 원리)을 그대로 씀:
  · 큰 동작 앞 예비동작, 끝에 살짝 지나쳤다 자리잡기 — 키로 직접 적음
  · 몸통 → 팔 → 아래팔 → 머리 순으로 늦게 따라옴 (lag)
  · 발은 땅에 붙임: 몸이 내려가고 돌아도 디딘 발은 같은 자리 (매 프레임 다리 IK)
  · 주먹 · 칼끝은 '상대 쪽'(앞 -z) 목표점으로 조준 — 몸을 돌린 만큼 팔이 빗나가지 않게
  · 팔꿈치는 뒤로, 무릎은 앞으로 꺾이지 않음 (관절 한계), 팔이 얼굴을 가리지 않음 (검사)

공간 (그림 공간, ysm_rig 와 같음): +x = 플레이어 오른쪽, +y = 위, -z = 앞. 단위 픽셀 (1칸 = 16). 발바닥 = y 0
뼈 값은 Bedrock 약속(도): 팔 x 음수 = 앞으로 듦, 오른팔 z 양수 = 바깥, 아래팔 x 음수 = 굽힘, 다리 x 음수 = 앞으로, 정강이 x 양수 = 굽힘,
몸통 x 양수 = 숙임, y 양수 = 오른쪽으로 돎, 머리 x 양수 = 아래를 봄
"""
import json, math, os, sys
import numpy as np
from scipy.optimize import least_squares

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import ysm_rig as Y
import motion_check
import pa_convert as PC

FPS = 60
OUT = os.environ.get('BBC_YSM_OUT') or os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'bbc', 'ysm_motions')

RIG = Y.load('alex')
def piv(n): return RIG[n]['pivot'].copy()


def Rb(r):
    """Bedrock 회전(도) → 그림 공간 행렬"""
    return Y.R(math.radians(-r[0]), math.radians(-r[1]), math.radians(r[2]))


def M4(R=None, t=None):
    M = np.eye(4)
    if R is not None: M[:3, :3] = R
    if t is not None: M[:3, 3] = t
    return M


def local(n, rot=(0, 0, 0), pos=(0, 0, 0)):
    p = RIG[n]['pivot']
    return M4(t=np.array([-pos[0], pos[1], pos[2]], float)) @ M4(t=p) @ M4(Rb(rot)) @ M4(t=-p)


def tp(M, v): return (M @ np.array([v[0], v[1], v[2], 1.0]))[:3]


# ───────────────────────── 몸통 ─────────────────────────
def trunk(P):
    """P: {'AllBody': {'rot','pos'}, 'UpBody': {'rot'}, 'UpperBody': {'rot'}} → 월드 행렬 {AllBody, UpBody, UpperBody, Arm, DownBody, Head}"""
    g = lambda b, c, d=(0, 0, 0): P.get(b, {}).get(c, d)
    W = {}
    W['AllBody'] = local('AllBody', g('AllBody', 'rot'), g('AllBody', 'pos'))
    W['UpBody'] = W['AllBody'] @ local('UpBody', g('UpBody', 'rot'))
    W['UpperBody'] = W['UpBody'] @ local('UpperBody', g('UpperBody', 'rot'))
    W['Arm'] = W['UpperBody'] @ local('Arm', g('Arm', 'rot'), g('Arm', 'pos'))
    W['DownBody'] = W['AllBody'] @ local('DownBody')
    W['Head'] = W['UpperBody'] @ local('AllHead') @ local('MHead') @ local('Head', g('Head', 'rot'))
    return W


SIDE = {'R': ('RightArm', 'RightForeArm', 'RightHand', 'RightLeg', 'RightLowerLeg'), 'L': ('LeftArm', 'LeftForeArm', 'LeftHand', 'LeftLeg', 'LeftLowerLeg')}
HAND_TIP = {'R': np.array([5.5, 11.8, 0.0]), 'L': np.array([-5.5, 11.8, 0.0])}     # 주먹 가운데 (손 상자 아래쪽)
SOLE = {'R': np.array([1.9, 0.1, 0.0]), 'L': np.array([-1.9, 0.1, 0.0])}         # 발바닥 가운데


from scipy.spatial.transform import Rotation as _Rot


def to_bedrock(Rm, ref=None):
    """그림 공간 행렬 → Bedrock (x, y, z) 도. Rm = Rz(z)·Ry(-y)·Rx(-x). 두 풀이 중 ref 에 가까운 것"""
    b = math.asin(max(-1.0, min(1.0, -Rm[2, 0])))
    a = math.atan2(Rm[2, 1], Rm[2, 2]); c = math.atan2(Rm[1, 0], Rm[0, 0])
    cands = [(a, b, c), (a + math.pi, math.pi - b, c + math.pi)]
    out = []
    for a1, b1, c1 in cands:
        e = [-math.degrees(a1), -math.degrees(b1), math.degrees(c1)]
        if ref is not None:
            e = [v + 360 * round((r - v) / 360) for v, r in zip(e, ref)]
        out.append(e)
    if ref is None: ref = (0, 0, 0)
    return min(out, key=lambda e: sum((v - r) ** 2 for v, r in zip(e, ref)))


def _local_R(n, Rm, bend=None):
    p = RIG[n]['pivot']
    return M4(t=p) @ M4(Rm) @ M4(t=-p)


def arm_points(Warm, side, a):
    """a = (x, y, z, bend) → (어깨, 팔꿈치, 주먹) 월드"""
    up, lo, hand = SIDE[side][:3]
    Wu = Warm @ local(up, a[:3])
    Wl = Wu @ local(lo, (a[3], 0, 0))
    return tp(Wu, piv(up)), tp(Wl, piv(lo)), tp(Wl, HAND_TIP[side])


def _arm_pts_R(Warm, side, Rm, bend):
    up, lo, hand = SIDE[side][:3]
    Wu = Warm @ _local_R(up, Rm)
    Wl = Wu @ local(lo, (bend, 0, 0))
    return tp(Wu, piv(up)), tp(Wl, piv(lo)), tp(Wl, HAND_TIP[side])


def leg_points(Wdown, side, a):
    up, lo = SIDE[side][3:]
    Wu = Wdown @ local(up, a[:3])
    Wl = Wu @ local(lo, (a[3], 0, 0))
    return tp(Wu, piv(up)), tp(Wl, piv(lo)), tp(Wl, SOLE[side]), Wl


def _leg_pts_R(Wdown, side, Rm, bend):
    up, lo = SIDE[side][3:]
    Wu = Wdown @ _local_R(up, Rm)
    Wl = Wu @ local(lo, (bend, 0, 0))
    return tp(Wu, piv(up)), tp(Wl, piv(lo)), tp(Wl, SOLE[side])


def _twist(rv, axis):
    q = _Rot.from_rotvec(rv).as_quat()       # x y z w
    return 2 * math.atan2(float(np.dot(q[:3], axis)), q[3])


def _solve_chain(pts_fn, Wpar, side, target, pole, prev, bend_rng, axis, w_twist, w_pole_full, bend_sign, bend_pref=None):
    target = np.asarray(target, float)
    pole = np.asarray(pole, float); pole = pole / np.linalg.norm(pole)
    cont = None
    if prev is not None and all(v is not None for v in prev):
        Rprev = Rb(prev[:3])
        rv0 = _Rot.from_matrix(Rprev).as_rotvec(); b0 = prev[3]
        cont = _Rot.from_matrix(Rprev)
    else:
        root = pts_fn(Wpar, side, np.eye(3), 0.0)[0]
        d = np.linalg.inv(Wpar[:3, :3]) @ (target - root); d /= (np.linalg.norm(d) + 1e-9)
        a0 = np.array([0, -1.0, 0])
        ax = np.cross(a0, d); s_ = np.linalg.norm(ax); c_ = float(np.dot(a0, d))
        rv0 = np.zeros(3) if s_ < 1e-6 else ax / s_ * math.atan2(s_, c_)
        b0 = bend_sign * 20.0

    def res(v):
        Rm = _Rot.from_rotvec(v[:3]).as_matrix(); bend = v[3]
        s0, e, h = pts_fn(Wpar, side, Rm, bend)
        mid = (s0 + h) / 2
        ev = e - mid; ln = np.linalg.norm(ev)
        wp = w_pole_full * min(1.0, max(0.1, abs(bend) / 45))
        r = list((h - target) * 3.0)
        r += list((ev / (ln + 1e-6) - pole) * wp)
        if cont is not None:       # 앞 프레임과 이어지게 (팔이 축으로 한 바퀴 휙 돌아 다른 풀이로 넘어가지 않게)
            d = (cont.inv() * _Rot.from_rotvec(v[:3])).as_rotvec()
            r += list(d * 0.9)
        else:
            r += [_twist(v[:3], axis) * w_twist]
        lo_, hi_ = bend_rng
        r += [max(0, bend - hi_) * 0.5, max(0, lo_ - bend) * 0.5]
        if bend_pref is not None: r += [(bend - bend_pref) * 0.03]     # 바라는 굽힘 (훅 90° 등) — 손 자리가 먼저
        return r
    sol = least_squares(res, np.concatenate([rv0, [b0]]), method='lm', max_nfev=800)
    v = sol.x
    Rm = _Rot.from_rotvec(v[:3]).as_matrix()
    e = to_bedrock(Rm, prev[:3] if prev is not None and all(x is not None for x in prev) else (0, 0, 0))
    bend = max(bend_rng[0], min(bend_rng[1], v[3]))
    return [round(float(x), 2) for x in e] + [round(float(bend), 2)]


def solve_arm(Warm, side, target, pole=None, prev=None, bend_pref=None):
    """주먹을 target(월드)에. pole: 팔꿈치가 가고 싶은 쪽 (월드 방향, 기본 아래 · 바깥 · 살짝 뒤). 팔꿈치 굽힘 -150..-0.5"""
    sgn = 1 if side == 'R' else -1
    if pole is None: pole = (sgn * 0.6, -1.0, 0.25)
    return _solve_chain(_arm_pts_R, Warm, side, target, pole, prev, (-150, -0.5), np.array([0, -1.0, 0]), 0.6, 1.2, -1, bend_pref)


def solve_leg(Wdown, side, target, pole=None, prev=None):
    """발바닥을 target(월드)에. pole: 무릎이 가고 싶은 쪽 (기본 앞 · 살짝 바깥). 무릎 0.5..155"""
    sgn = 1 if side == 'R' else -1
    if pole is None: pole = (sgn * 0.25, 0.0, -1.0)
    return _solve_chain(_leg_pts_R, Wdown, side, target, pole, prev, (0.5, 155), np.array([0, -1.0, 0]), 0.8, 0.8, 1)


def shoulder(W, side):
    """어깨(위팔 피벗)의 월드 자리"""
    up = SIDE[side][0]
    return tp(W['Arm'], piv(up))


def look_at(Wupper, target, roll=0.0):
    """머리가 target(월드)을 보게 하는 Head 값 (가슴 기준)"""
    Wh = Wupper @ local('AllHead') @ local('MHead')
    eye = tp(Wh, (0, 27, -2))
    d = np.asarray(target, float) - eye
    inv = np.linalg.inv(Wh[:3, :3])
    dl = inv @ d; dl /= np.linalg.norm(dl)
    yaw = math.degrees(math.atan2(dl[0], -dl[2]))          # 오른쪽 = +
    pitch = math.degrees(math.atan2(-dl[1], math.hypot(dl[0], dl[2])))  # 아래 = +
    return [round(pitch, 2), round(yaw, 2), roll]


# ───────────────────────── 자세 → 뼈 값 ─────────────────────────
class Pose:
    """한 키 자세. 몸통은 각도, 손발은 목표점 또는 각도.
    hip: AllBody {'rot','pos'} / waist: UpBody rot / chest: UpperBody rot / head: 각도 또는 ('look', 점)
    rh, lh: ('at', 점[, 팔꿈치 방향]) 또는 (x,y,z,bend) / rf, lf: ('at', 점[, 무릎 방향]) 또는 (x,y,z,bend) 또는 'plant'(앞 키의 발 자리 유지)
    extra: {뼈: {'rot':..,'pos':..}} 그대로 (손목 · 표정 등)"""
    def __init__(self, hip=None, waist=(0, 0, 0), chest=(0, 0, 0), head=(0, 0, 0), rh=None, lh=None, rf=None, lf=None, extra=None, arm=(0, 0, 0)):
        self.hip = hip or {'rot': (0, 0, 0), 'pos': (0, 0, 0)}
        self.waist, self.chest, self.head = waist, chest, head
        self.rh, self.lh, self.rf, self.lf = rh, lh, rf, lf
        self.extra = extra or {}
        self.arm = arm

    def copy(self, **kw):
        p = Pose(self.hip, self.waist, self.chest, self.head, self.rh, self.lh, self.rf, self.lf, dict(self.extra), self.arm)
        for k, v in kw.items(): setattr(p, k, v)
        return p


def hip(rot=(0, 0, 0), pos=(0, 0, 0)): return {'rot': tuple(rot), 'pos': tuple(pos)}


def resolve(p, prev=None, feet=None):
    """Pose → {뼈: {'rot':[..], 'pos':[..]}}. prev: 앞 키 결과(IK 시작값). feet: 'plant' 용 앞 발 월드 자리 {'R':점,'L':점}"""
    out = {'AllBody': {'rot': list(p.hip['rot']), 'pos': list(p.hip['pos'])}, 'UpBody': {'rot': list(p.waist)}, 'UpperBody': {'rot': list(p.chest)}}
    if any(abs(v) > 1e-6 for v in p.arm): out['Arm'] = {'rot': list(p.arm)}
    W = trunk(out)
    if isinstance(p.head, tuple) and len(p.head) == 2 and p.head[0] == 'look': out['Head'] = {'rot': look_at(W['UpperBody'], p.head[1])}
    elif p.head is not None: out['Head'] = {'rot': list(p.head)}
    pv = prev or {}
    for side, spec in (('R', p.rh), ('L', p.lh)):
        up, lo = SIDE[side][:2]
        if spec is None: continue
        if isinstance(spec, tuple) and spec and spec[0] in ('at', 'chest', 'sh'):
            tg = spec[1]; pl = spec[2] if len(spec) > 2 else None
            if spec[0] == 'chest':
                tg = tp(W['UpperBody'], tg)
                if pl is not None: pl = W['UpperBody'][:3, :3] @ np.asarray(pl, float)
            elif spec[0] == 'sh':
                tg = shoulder(W, side) + W['UpperBody'][:3, :3] @ np.asarray(tg, float)
                if pl is not None: pl = W['UpperBody'][:3, :3] @ np.asarray(pl, float)
            a = solve_arm(W['Arm'], side, tg, pl, bend_pref=spec[3] if len(spec) > 3 else None,
                          prev=(pv.get(up, {}).get('rot', [None])[:3] + [pv.get(lo, {}).get('rot', [None])[0]]) if up in pv and lo in pv else None)
        else: a = list(spec)
        out[up] = {'rot': a[:3]}; out[lo] = {'rot': [a[3], 0, 0]}
    newfeet = {}
    for side, spec in (('R', p.rf), ('L', p.lf)):
        up, lo = SIDE[side][3:]
        if spec is None: continue
        if spec == 'plant':
            spec = ('at', feet[side]) if feet and side in feet else None
            if spec is None: continue
        if isinstance(spec, tuple) and spec and spec[0] == 'at':
            a = solve_leg(W['DownBody'], side, spec[1], spec[2] if len(spec) > 2 else None,
                          prev=(pv.get(up, {}).get('rot', [None])[:3] + [pv.get(lo, {}).get('rot', [None])[0]]) if up in pv and lo in pv else None)
        else: a = list(spec)
        out[up] = {'rot': a[:3]}; out[lo] = {'rot': [a[3], 0, 0]}
        newfeet[side] = leg_points(W['DownBody'], side, a)[2]
    for b, d in p.extra.items(): out.setdefault(b, {}).update({k: list(v) for k, v in d.items()})
    return out, newfeet


def feet_of(res):
    W = trunk(res)
    f = {}
    for side in ('R', 'L'):
        up, lo = SIDE[side][3:]
        a = res.get(up, {}).get('rot', [0, 0, 0]) + [res.get(lo, {}).get('rot', [0])[0]]
        f[side] = leg_points(W['DownBody'], side, a)[2]
    return f


def hands_of(res):
    W = trunk(res)
    f = {}
    for side in ('R', 'L'):
        up, lo = SIDE[side][:2]
        a = res.get(up, {}).get('rot', [0, 0, 0]) + [res.get(lo, {}).get('rot', [0])[0]]
        f[side] = arm_points(W['Arm'], side, a)[2]
    return f


# ───────────────────────── 모션 만들기 ─────────────────────────
WARN = {}


def _ctrl(p, prev_res=None):
    """Pose → 보간할 조종값 (몸통 각도 · 손발 목표점 · 팔꿈치/무릎 방향). 각도로 적은 팔다리는 그 자세의 손발 자리로 바꿔 둠"""
    res, _ = resolve(p, prev_res)
    W = trunk(res)
    c = {'hip_rot': list(p.hip['rot']), 'hip_pos': list(p.hip['pos']), 'waist': list(p.waist), 'chest': list(p.chest), 'arm': list(p.arm)}
    if isinstance(p.head, tuple) and len(p.head) == 2 and p.head[0] == 'look': c['look'] = list(p.head[1]); c['head'] = res['Head']['rot']
    elif p.head is not None: c['head'] = list(p.head)
    for side, spec, chain in (('R', p.rh, 'arm'), ('L', p.lh, 'arm'), ('RF', p.rf, 'leg'), ('LF', p.lf, 'leg')):
        if spec is None: continue
        sd = side[0]
        if chain == 'arm':
            up, lo = SIDE[sd][:2]
            a = res[up]['rot'] + [res[lo]['rot'][0]]
            s0, e, h = arm_points(W['Arm'], sd, a)
        else:
            up, lo = SIDE[sd][3:]
            a = res[up]['rot'] + [res[lo]['rot'][0]]
            s0, e, h, _ = leg_points(W['DownBody'], sd, a)
        frame = 'world'; joint = not (isinstance(spec, tuple) and spec and spec[0] in ('at', 'chest', 'sh'))
        if isinstance(spec, tuple) and spec and spec[0] in ('at', 'chest', 'sh'):
            tgt = list(spec[1]); pole = list(spec[2]) if len(spec) > 2 and spec[2] is not None else None
            bpref = spec[3] if len(spec) > 3 else None
            if spec[0] in ('chest', 'sh'): frame = spec[0]
        else:
            tgt = list(h); pole = None; bpref = a[3]
        if pole is None:
            mid = (s0 + h) / 2; ev = e - mid
            if np.linalg.norm(ev) > 0.3: pole = list(ev / np.linalg.norm(ev))
            else: pole = [0.6 if sd == 'R' else -0.6, -1, 0.25] if chain == 'arm' else [0.25 if sd == 'R' else -0.25, 0, -1]
        pole = list(np.asarray(pole, float) / np.linalg.norm(pole))
        if frame == 'chest':   # 이 키의 몸통으로 월드 값도 같이 (다른 키가 월드 기준이면 이걸 씀)
            tw = list(tp(W['UpperBody'], tgt)); pw = list(W['UpperBody'][:3, :3] @ np.asarray(pole))
        elif frame == 'sh':    # 어깨에서 가슴 방향 기준으로 얼마나 (팔 길이 ≈ 9.5px 안)
            tw = list(shoulder(W, side) + W['UpperBody'][:3, :3] @ np.asarray(tgt, float)); pw = list(W['UpperBody'][:3, :3] @ np.asarray(pole))
        else: tw, pw = tgt, pole
        c[side] = {'t': tgt, 'p': pole, 'tw': tw, 'pw': pw, 'b': bpref, 'a': a, 'f': frame, 'j': joint}
    for b, d in p.extra.items(): c['x:' + b] = d
    return c, res


def build(name, length, keys, lag=None, plant=(), loop=False, blend_in=0.1, blend_out=0.18, kind='combat', allow=(), tol=0.35, write=True, extra=None, step_lift=1.2, post=None):
    """keys: [(시각, Pose)] → 조종값(몸통 각도 · 손발 목표점)을 Catmull-Rom 으로 이어 60Hz 마다 IK → 키 맞춤 → JSON.
    손발이 공간에서 매끄러운 길로 움직이고 (오일러 각을 이으면 팔이 엉뚱하게 비틀려 돌 수 있음), 디딘 발은 그 자리.
    plant: [(시작, 끝, 'R'|'L')] — 그 시간 동안 그 발바닥을 시작 순간 자리에 붙임.
    lag: {뼈: 초} — 그 뼈 곡선을 늦춤 (몸통 → 팔 → 아래팔)"""
    lag = lag or {}
    ctrls, prev = [], None
    for t, p in keys:
        c, prev = _ctrl(p, prev)
        ctrls.append((t, c))
    n = int(round(length * FPS))
    ts = np.arange(n + 1) / FPS
    interp = (lambda kk, t: _cr_loop(kk, t, length)) if loop else motion_check._cr

    def track(getter):
        kk = []
        for t, c in ctrls:
            v = getter(c)
            if v is not None: kk.append((t, list(v)))
        return kk

    def at_t(kk, t):
        return None if not kk else np.array(interp(kk, t), float)

    fields = {}
    for f in ('hip_rot', 'hip_pos', 'waist', 'chest', 'arm', 'head', 'look'):
        fields[f] = track(lambda c, f=f: c.get(f))
    def _fr(sd):
        fs = {c[sd].get('f') for _, c in ctrls if sd in c}
        return fs.pop() if len(fs) == 1 and fs <= {'chest', 'sh'} else 'world'
    frame_of = {sd: _fr(sd) for sd in ('R', 'L', 'RF', 'LF')}
    sides = {}
    for sd in ('R', 'L', 'RF', 'LF'):
        if any(sd in c for _, c in ctrls):
            kt, kp = ('t', 'p') if frame_of[sd] in ('chest', 'sh') else ('tw', 'pw')
            sides[sd] = (track(lambda c, sd=sd, kt=kt: c[sd][kt] if sd in c else None), track(lambda c, sd=sd, kp=kp: c[sd][kp] if sd in c else None),
                         track(lambda c, sd=sd: [c[sd]['b'], 0, 0] if sd in c and c[sd]['b'] is not None else None))
    xb = sorted({k for _, c in ctrls for k in c if k.startswith('x:')})
    # 관절로 적은 팔다리 (모든 키가 각도): 각도를 이음 — 큰 휘두름에서 손 목표점을 직선으로 이으면 몸을 뚫고 IK 풀이가 뒤집힘
    joint_of = {sd: all(c[sd].get('j') for _, c in ctrls if sd in c) for sd in sides}
    # 관절로 적은 다리가 땅을 따라 2.5px 넘게 옮겨지면 (내딛기) 그 사이 허벅지를 들고 무릎을 굽혀 발을 띄움
    jlift = {}
    for sd in ('RF', 'LF'):
        if sd not in sides or not joint_of.get(sd): continue
        kk = sides[sd][0]
        for (t0, a0), (t1, a1) in zip(kk, kk[1:]):
            if a0[1] < 1.5 and a1[1] < 1.5 and math.hypot(a1[0] - a0[0], a1[2] - a0[2]) > 2.5 and t1 - t0 > 1.5 / FPS:
                jlift.setdefault(sd, []).append((t0, t1, min(1.0, 0.25 * math.hypot(a1[0] - a0[0], a1[2] - a0[2]))))
    jtr = {sd: (track(lambda c, sd=sd: c[sd]['a'][:3] if sd in c else None), track(lambda c, sd=sd: [c[sd]['a'][3], 0, 0] if sd in c else None))
           for sd in sides if joint_of[sd]}
    # 내딛기: 땅에 있던 발이 두 키 사이 2.5px 넘게 옮겨지면 그 사이에 발을 살짝 들어 올림 (땅을 끌지 않게)
    lifts = {}
    for sd in ('RF', 'LF'):
        if sd not in sides: continue
        kk = sides[sd][0]
        for (t0, a0), (t1, a1) in zip(kk, kk[1:]):
            if a0[1] < 1.5 and a1[1] < 1.5 and math.hypot(a1[0] - a0[0], a1[2] - a0[2]) > 2.5 and t1 > t0:
                lifts.setdefault(sd, []).append((t0, t1, min(step_lift, 0.25 * math.hypot(a1[0] - a0[0], a1[2] - a0[2]))))
    use_look = len(fields['look']) == len(ctrls) and len(ctrls) > 0
    # 가슴 기준 목표 (가드 · 턱 옆 주먹 — 몸을 숙이거나 돌려도 얼굴 앞 자리 그대로): 모든 키가 가슴 기준일 때만
    frames = []
    last = {}
    plant_spot = {}
    for i, t in enumerate(ts):
        P_ = {'AllBody': {'rot': list(at_t(fields['hip_rot'], t)), 'pos': list(at_t(fields['hip_pos'], t))},
              'UpBody': {'rot': list(at_t(fields['waist'], t))}, 'UpperBody': {'rot': list(at_t(fields['chest'], t))}}
        av = at_t(fields['arm'], t)
        if av is not None and np.abs(av).max() > 1e-6: P_['Arm'] = {'rot': list(av)}
        W = trunk(P_)
        if use_look: P_['Head'] = {'rot': look_at(W['UpperBody'], at_t(fields['look'], t))}
        elif fields['head']: P_['Head'] = {'rot': list(at_t(fields['head'], t))}
        for sd, (tt, pp, bb) in sides.items():
            if not tt: continue
            s1 = sd[0]
            if joint_of.get(sd):
                ja = list(at_t(jtr[sd][0], t)) + [at_t(jtr[sd][1], t)[0]]
                for (t0, t1, k_) in jlift.get(sd, ()):
                    if t0 < t < t1 and not any(ps == s1 and q0 <= t <= q1 for (q0, q1, ps) in plant):
                        b_ = math.sin(math.pi * (t - t0) / (t1 - t0)) * k_
                        ja[0] -= 14 * b_; ja[3] += 26 * b_
                up, lo = SIDE[s1][3:] if sd in ('RF', 'LF') else SIDE[s1][:2]
                if sd in ('RF', 'LF'):
                    for (t0, t1, ps) in plant:
                        if ps == s1 and t0 - 1e-6 <= t <= t1 + 1e-6:
                            key = (t0, t1, ps)
                            if key not in plant_spot:
                                sp_ = leg_points(W['DownBody'], s1, ja)[2].copy(); sp_[1] = max(0.1, sp_[1]); plant_spot[key] = sp_
                            ik = solve_leg(W['DownBody'], s1, plant_spot[key], None, prev=last.get(sd) or ja)
                            sm_ = lambda x: (lambda y: y * y * (3 - 2 * y))(min(1.0, max(0.0, x)))
                            w = (sm_((t - t0) * FPS / 4) if t0 > 1e-6 else 1.0) * (sm_((t1 - t) * FPS / 4) if t1 < length - 1e-6 else 1.0)   # 창 가장자리 4프레임 섞기
                            ja = [x + (y - x) * w for x, y in zip(ja, ik)]
                last[sd] = ja
                P_[up] = {'rot': ja[:3]}; P_[lo] = {'rot': [ja[3], 0, 0]}
                continue
            tgt = at_t(tt, t); pole = at_t(pp, t); pole = pole / (np.linalg.norm(pole) + 1e-9)
            for (t0, t1, hgt) in lifts.get(sd, ()):
                if t0 < t < t1: tgt = tgt + np.array([0, hgt * math.sin(math.pi * (t - t0) / (t1 - t0)), 0])
            if frame_of.get(sd) == 'chest':
                tgt = tp(W['UpperBody'], tgt); pole = W['UpperBody'][:3, :3] @ pole
            elif frame_of.get(sd) == 'sh':
                r_ = at_t([(tq, [float(np.linalg.norm(v)), 0, 0]) for tq, v in tt], t)[0]   # 어깨를 중심으로 호를 그림 (직선이면 휘두르는 중간에 팔이 접힘)
                tgt = tgt * (r_ / max(1e-6, float(np.linalg.norm(tgt))))
                tgt = shoulder(W, sd[0]) + W['UpperBody'][:3, :3] @ tgt; pole = W['UpperBody'][:3, :3] @ pole
            bp = at_t(bb, t)[0] if bb and len(bb) == len(tt) else None
            if sd in ('RF', 'LF'):
                for (t0, t1, ps) in plant:
                    if ps == s1 and t0 - 1e-6 <= t <= t1 + 1e-6:
                        key = (t0, t1, ps)
                        if key not in plant_spot: plant_spot[key] = tgt.copy()
                        tgt = plant_spot[key]
                up, lo = SIDE[s1][3:]
                a = solve_leg(W['DownBody'], s1, tgt, pole, prev=last.get(sd))
            else:
                up, lo = SIDE[s1][:2]
                a = solve_arm(W['Arm'], s1, tgt, pole, prev=last.get(sd), bend_pref=bp)
            last[sd] = a
            P_[up] = {'rot': a[:3]}; P_[lo] = {'rot': [a[3], 0, 0]}
        for k in xb:
            b = k[2:]
            for chn in ('rot', 'pos', 'scl'):
                kk = [(tq, c[k][chn]) for tq, c in ctrls if k in c and chn in c[k]]
                if kk: P_.setdefault(b, {})[chn] = list(interp(kk, t))
        frames.append(P_)
    ch = {}
    for b in sorted({b for f in frames for b in f}):
        for c in ('rot', 'pos', 'scl'):
            if c not in frames[0].get(b, {}): continue
            arr = np.array([f[b][c] for f in frames], float)
            if c == 'pos' and np.abs(arr).max() < 1e-6: continue
            ch[(b, c)] = arr
    for b, s_ in lag.items():
        for c in ('rot', 'pos'):
            if (b, c) in ch:
                ch[(b, c)] = ysm_improve_delay(ch[(b, c)], int(round(s_ * FPS)), loop)
    if post: post(ch, n + 1, length)
    import ysm_improve
    ysm_improve.limits(ch)
    must = sorted({t for t, _ in keys} | {min(length, t + s_) for t, _ in keys for s_ in lag.values()})
    m = PC.pack(ch, must, length, 'author:' + name, loop, tol_rot=tol, extra=extra)
    m['blend_in'] = blend_in; m['blend_out'] = blend_out
    if write:
        os.makedirs(OUT, exist_ok=True)
        with open(os.path.join(OUT, name + '.json'), 'w', encoding='utf-8') as f:
            json.dump(m, f, ensure_ascii=False, separators=(',', ':'))
    WARN[name] = check(name, m, kind, allow)
    return m


def ysm_improve_delay(arr, frames, loop):
    import ysm_improve
    return ysm_improve.delay(arr, frames, loop)


def _cr_loop(kk, t, L):
    """되풀이 곡선: 처음 · 끝 키가 같을 때 이웃을 반대편에서 (YsmMotionPlayer.atLoop 와 같음)"""
    n = len(kk)
    if n < 3: return motion_check._cr(kk, t)
    if t <= 0: return kk[0][1]
    if t >= kk[-1][0]: return kk[-1][1]
    i = 0
    while i < n - 2 and t > kk[i + 1][0]: i += 1
    u = (t - kk[i][0]) / max(1e-6, kk[i + 1][0] - kk[i][0])
    p0 = kk[n - 2][1] if i == 0 else kk[i - 1][1]; p1 = kk[i][1]; p2 = kk[i + 1][1]; p3 = kk[1][1] if i + 2 >= n else kk[i + 2][1]
    u2, u3 = u * u, u * u * u
    return [0.5 * (2 * p1[k] + (-p0[k] + p2[k]) * u + (2 * p0[k] - 5 * p1[k] + 4 * p2[k] - p3[k]) * u2 + (-p0[k] + 3 * p1[k] - 3 * p2[k] + p3[k]) * u3) for k in range(3)]


def _frame(ch, i):
    fr = {}
    for (b, c), arr in ch.items(): fr.setdefault(b, {})[c] = list(arr[min(i, len(arr) - 1)])
    return fr


# ───────────────────────── 검사 ─────────────────────────
def check(name, m, kind, allow=()):
    w = motion_check.check(name, m, kind, None, allow) if kind != 'loco' else []
    w += fk_check(name, m, allow)
    return w


def sample(m, t):
    pose = {}
    for b, ch in m['bones'].items():
        for c in ('rot', 'pos'):
            if c in ch:
                keys = sorted((float(k), v) for k, v in ch[c].items())
                pose.setdefault(b, {})[c] = motion_check._cr(keys, t)
    return pose


def fk_check(name, m, allow=()):
    """발 미끄럼 · 땅 뚫음 · 팔이 얼굴을 가림 · 손이 몸통을 뚫음"""
    L = m['length']; n = int(L * FPS)
    msgs = []
    face_cover = 0; under = 0; inside = 0
    prev_feet = None; slide = {'R': 0.0, 'L': 0.0}
    for i in range(n + 1):
        t = i / FPS
        p = sample(m, t)
        W = Y.fk(p)
        # 얼굴 앞 사각형 (머리 앞면 중심 기준)
        hc = Y.point(W, 'Head', (0, 28, -4.0)); hR = W['Head'][:3, :3]
        fwd = hR @ np.array([0, 0, -1.0]); upv = hR @ np.array([0, 1.0, 0]); rgt = hR @ np.array([1.0, 0, 0])
        cover = False
        for side, b in (('R', 'RightForeArm'), ('L', 'LeftForeArm')):
            for q in ((5.5 if side == 'R' else -5.5, 12.5, 0), (6 if side == 'R' else -6, 16, 0)):
                pw = Y.point(W, b if q[1] > 13 else ('RightHand' if side == 'R' else 'LeftHand'), q)
                d = pw - hc
                if abs(np.dot(d, rgt)) < 3.4 and -3.0 < np.dot(d, upv) < 3.6 and 0.3 < np.dot(d, fwd) < 9: cover = True
        face_cover = face_cover + 1 if cover else 0
        if face_cover == 10: msgs.append(f'팔이 얼굴을 가림 @ {t:.2f}초')
        # 땅
        low = min(Y.point(W, 'RightLowerLeg', (1.9, 0.1, 0))[1], Y.point(W, 'LeftLowerLeg', (-1.9, 0.1, 0))[1])
        if low < -1.2: under += 1
        # 미끄럼: 땅에 닿은 발이 수평으로 움직인 거리
        ft = {'R': Y.point(W, 'RightLowerLeg', (1.9, 0.1, 0)), 'L': Y.point(W, 'LeftLowerLeg', (-1.9, 0.1, 0))}
        if prev_feet:
            for s in ('R', 'L'):
                if ft[s][1] < 0.8 and prev_feet[s][1] < 0.8:
                    slide[s] += float(np.hypot(*(ft[s] - prev_feet[s])[[0, 2]]))
        prev_feet = ft
    if under > 6: msgs.append(f'발이 땅을 뚫음 ({under}프레임)')
    for s in ('R', 'L'):
        if slide[s] > 6: msgs.append(f'{"오른" if s == "R" else "왼"}발 미끄럼 {slide[s]:.1f}px')
    out = [x for x in msgs if not any(a in x for a in allow)]
    for x in out: print('   ⚠ ' + x)
    return out
