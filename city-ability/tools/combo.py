"""콤보 모션 공용 도구 (remake_alchemist 에서 확정한 방식) — 원리는 그 파일 머리말 참고.
  body/lean_to  몸통 한 덩어리 회전 + 상대 쪽 숙임
  aim           월드 자리를 겨눈 손 (어깨 기준 값)
  PR · PL       당기는 손 (주먹 옆구리, 팔꿈치 뒤)
  build(..., blade=, grip=)  칼끝 방향을 키마다 지정하면 손목(RightHand)을 매 프레임 풀고, grip 이면 왼손을 자루에 붙임
"""
import sys, os, json
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np
from scipy.spatial.transform import Rotation as Ro
import alex_author as A, ysm_rig as Y, motion_check
from alex_author import Pose, hip

def at(pt, pole=None, bend=None): return ('at', tuple(pt), pole, bend)
def sh(dx, dy, dz, pole=None, bend=None): return ('sh', (dx, dy, dz), pole, bend)
def add(a, b): return tuple(x + y for x, y in zip(a, b))
LOOK = ('look', (0, 24, -40))
E, EL = (1, -0.4, 0.4), (-1, -0.4, 0.4)
PR, PL = sh(0.9, -4.6, -1.6, (0.25, -0.2, 1), -112), sh(-0.9, -4.6, -1.6, (-0.25, -0.2, 1), -112)
PR2, PL2 = sh(0.9, -4.4, -0.8, (0.25, -0.1, 1), -116), sh(-0.9, -4.4, -0.8, (-0.25, -0.1, 1), -116)
# 발: 선 자세 / 내디딘 자세
LF, RF = (-2.8, 0.1, -3.0), (3.0, 0.1, 2.6)
CL, CR = (-2.6, 0.1, -6.0), (3.0, 0.1, 3.6)

def lean_to(yaw, lean, roll=0.0): return tuple(A.to_bedrock(A.Rb((lean, 0, 0)) @ A.Rb((0, yaw, roll)), (0, yaw, roll)))
def body(yaw, lean, pos=(0, 0, 0), roll=0):
    return dict(hip=hip(lean_to(yaw * .72, lean, roll), pos), waist=(0, yaw * .11, 0), chest=(0, yaw * .17, 0))
def spin(yaw, lean, pos=(0, 0, 0), roll=0): return dict(hip=hip(lean_to(yaw, lean, roll), pos), waist=(0, 0, 0), chest=(0, 0, 0))
def _trunk(b): return A.trunk({'AllBody': {'rot': list(b['hip']['rot']), 'pos': list(b['hip']['pos'])}, 'UpBody': {'rot': list(b['waist'])}, 'UpperBody': {'rot': list(b['chest'])}})
def aim(b, side, target, bend=-8, pole=None, reach=9.5):
    W = _trunk(b); v = W['UpperBody'][:3, :3].T @ (np.array(target, float) - A.shoulder(W, side)); n = float(np.linalg.norm(v))
    return sh(*(v * min(1.0, reach / n)), pole or (E if side == 'R' else EL), bend)
def feet(b, rt, lt, pr=(0, 0, 0, 20), pl=(0, 0, 0, 20)):
    """월드 발 자리 → 다리 각도 (공중 · 회전 모션에서 관절값으로 쓸 때)"""
    W = _trunk(b)
    return dict(rf=tuple(A.solve_leg(W['DownBody'], 'R', np.array(rt, float), None, prev=list(pr))), lf=tuple(A.solve_leg(W['DownBody'], 'L', np.array(lt, float), None, prev=list(pl))))

# ── 무기: 바닐라 3인칭 표시 기준, 손목 0 이면 칼끝이 팔과 직각 앞(10° 손끝 쪽) ──
EDGE = np.array([0.0, -np.sin(np.radians(10)), -np.cos(np.radians(10))])
HANDP = (5.5, 12.5, 0)
PLANE = {}          # 모션 이름 → 휘두른 면의 법선 (다음 타가 첫 프레임 손목을 이어 받음)
def _frame3(d, e):
    """칼끝 d · 날 방향 e → 손 회전 (손 기준: 칼끝 EDGE, 날 = 팔 끝 쪽)"""
    d = d / np.linalg.norm(d); e = e - d * np.dot(e, d); e /= np.linalg.norm(e)
    l0 = np.array([0.0, EDGE[2], -EDGE[1]]); l0 = l0 if l0[1] < 0 else -l0           # 날 (팔 끝 쪽)
    return np.stack([d, e, np.cross(d, e)], 1) @ np.stack([EDGE, l0, np.cross(EDGE, l0)], 1).T
def _nlerp(a, b, u):
    v = a * (1 - u) + b * u; n = np.linalg.norm(v)
    if n < 0.15: v = v + np.cross(a, [0.3, 0.2, 1.0]) * 0.5; n = np.linalg.norm(v)
    return v / n
def _hand_solve(ch, n, length, blade, grip, name='', strike=None, prevname=None, oneedge=False):
    """blade: [(시각, 가슴 기준 칼끝 방향)]. strike: 판정 시각 — 그 순간 칼끝이 지나간 면을 구해, 날이 늘 그 면 위에서 나아가는 쪽을 봄
    (칼끝만 맞추면 옆면으로 때리게 됨). oneedge: 도끼처럼 날이 한쪽뿐이면 앞뒤도 가림. grip: 자루를 따라 왼손 거리 또는 [(시각, 거리, 비중)]"""
    Ws, ds, tips = [], [], []
    for i in range(n):
        P = {}
        for (b, c), arr in ch.items(): P.setdefault(b, {})[c] = list(arr[i])
        P.pop('RightHand', None); W = Y.fk(P)
        d = np.array(motion_check._cr(blade, i / A.FPS), float); d = W['UpperBody'][:3, :3] @ (d / (np.linalg.norm(d) + 1e-9)); d /= np.linalg.norm(d)
        Ws.append(W); ds.append(d); tips.append(Y.point(W, 'RightForeArm', HANDP) + d * 14)
    N = None
    if strike:
        k = int(round(strike * A.FPS)); a = max(1, k - 4)
        N = sum(np.cross(ds[i], tips[i] - tips[i - 1]) for i in range(a, k + 1)); N /= np.linalg.norm(N)
        Np = PLANE.get(prevname)
        if not oneedge and Np is not None and np.dot(N, Np) < 0: N = -N                   # 양날이면 손목을 덜 돌리는 쪽
        PLANE[name] = N
        if Np is None: Np = N
    prev = None; prevL = None; rot = np.zeros((n, 3))
    sm = lambda x: (lambda y: y * y * (3 - 2 * y))(min(1.0, max(0.0, x)))
    for i in range(n):
        t = i / A.FPS; W, d = Ws[i], ds[i]; F = W['RightForeArm'][:3, :3]
        neutral = F @ np.array([0.0, -1.0, 0.0]) * 1.0 + F @ np.array([0.0, 0.0, 1.0]) * 0.02      # 힘 뺀 손: 날이 팔 끝 쪽
        if abs(np.dot(neutral / np.linalg.norm(neutral), d)) > 0.97: neutral = F @ np.array([0.0, 0.0, 1.0])
        e = neutral
        if N is not None:
            nn = _nlerp(Np, N, sm(t / (strike * 0.55)))
            es = np.cross(nn, d); w = 1 - sm((t - strike - 0.35) / max(0.05, length - strike - 0.40))
            if np.linalg.norm(es) > 0.15:
                es /= np.linalg.norm(es); ne = neutral - d * np.dot(neutral, d); ne /= np.linalg.norm(ne)
                if not oneedge and np.dot(es, ne) < 0 and False: es = -es
                e = _nlerp(ne, es, w) if w < 1 else es
        H = F.T @ _frame3(d, e)
        eu = A.to_bedrock(H, prev or (0, 0, 0)); prev = tuple(eu); rot[i] = eu
        if grip is not None:
            g, w = (motion_check._cr([(a, [b, c, 0]) for a, b, c in grip], t)[:2] if isinstance(grip, list) else (grip, 1.0))
            if w > 0.01:
                hp = Y.point(W, 'RightForeArm', HANDP)
                a = A.solve_arm(W['Arm'], 'L', hp + d * g, np.array(W['UpperBody'][:3, :3] @ np.array([-0.8, -0.8, 0.4])), prev=prevL or [*ch[('LeftArm', 'rot')][i], ch[('LeftForeArm', 'rot')][i][0]])
                prevL = a; w = min(1.0, max(0.0, w))
                ch[('LeftArm', 'rot')][i] = ch[('LeftArm', 'rot')][i] * (1 - w) + np.array(a[:3]) * w
                ch[('LeftForeArm', 'rot')][i] = ch[('LeftForeArm', 'rot')][i] * (1 - w) + np.array([a[3], 0, 0]) * w
    ch[('RightHand', 'rot')] = rot
    ch[('RightHandLocator', 'rot')] = np.zeros((n, 3)); ch[('RightHandLocator', 'pos')] = np.full((n, 3), 1e-5)    # YSM 의 검 · 창 애니메이션이 부착점을 따로 돌리는 걸 막음
def build(name, L, keys, blade=None, grip=None, turn=None, foot=None, ground=False, strike=None, prev=None, oneedge=False, allow=('얼굴을 가림', '미끄럼', '바쁨', '예비', '오버슈트', '큰 동작'), **kw):
    """turn: [(시각, 돈 각도, 숙임)] — 도는 모션은 몸 회전을 매 프레임 계산 (각도 키만 이으면 도는 중간에 옆으로 쓰러짐). ground: 낮은 발이 땅에 닿게 몸 높이를 맞춤
    turn 의 숙임은 월드 기준 (+ 상대 쪽). foot: {'R'|'L': [(시각, (x, y, z))]} — turn 뒤에 그 발을 매 프레임 월드 자리에 붙임 (축발이 도는 동안 미끄러지지 않게)
    keys: [(시각, Pose)] 또는 blade 를 쓸 때 [(시각, Pose, 월드 칼끝 방향)]"""
    post = None
    if blade is None and len(keys[0]) == 3:
        bl = []
        for t, p, d in keys:
            W = _trunk(dict(hip=p.hip, waist=p.waist, chest=p.chest)); d = np.array(d, float); d /= np.linalg.norm(d)
            bl.append((t, list(W['UpperBody'][:3, :3].T @ d)))
        keys = [(t, p) for t, p, _ in keys]; blade = bl
    def post(ch, n, L_):
        if turn:
            pv = None
            for i in range(n):
                y, l, _ = motion_check._cr([(a, [b, c, 0]) for a, b, c in turn], i / A.FPS)
                e = A.to_bedrock(A.Rb((l, 0, 0)) @ A.Rb((0, y, 0)), pv or (0, y, 0)); pv = tuple(e); ch[('AllBody', 'rot')][i] = e
        for sd, path in (foot or {}).items():
            pv = None; up, lo = ('RightLeg', 'RightLowerLeg') if sd == 'R' else ('LeftLeg', 'LeftLowerLeg')
            for i in range(n):
                P = {'AllBody': {'rot': list(ch[('AllBody', 'rot')][i]), 'pos': list(ch[('AllBody', 'pos')][i])}, 'UpBody': {'rot': [0, 0, 0]}, 'UpperBody': {'rot': [0, 0, 0]}}
                W = A.trunk(P)['DownBody']; pole = W[:3, :3] @ np.array([0.25 if sd == 'R' else -0.25, 0, -1.0])
                a = A.solve_leg(W, sd, np.array(motion_check._cr([(t, list(q)) for t, q in path], i / A.FPS), float), pole, prev=pv or [*ch[(up, 'rot')][i], ch[(lo, 'rot')][i][0]]); pv = a
                ch[(up, 'rot')][i] = a[:3]; ch[(lo, 'rot')][i] = [a[3], 0, 0]
        if ground:
            for i in range(n):
                P = {}
                for (b, c), arr in ch.items(): P.setdefault(b, {})[c] = list(arr[i])
                W = Y.fk(P); ch[('AllBody', 'pos')][i][1] += 0.1 - min(Y.point(W, 'RightLowerLeg', (1.9, 0.1, 0))[1], Y.point(W, 'LeftLowerLeg', (-1.9, 0.1, 0))[1])
        if blade: _hand_solve(ch, n, L_, blade, grip, name, strike, prev, oneedge)
    kw.setdefault('blend_in', 0.08); kw.setdefault('blend_out', 0.25)
    return A.build(name, L, keys, allow=allow, post=post, **kw)
def dump(m, n): json.dump(m, open(os.path.join(A.OUT, n + '.json'), 'w'), separators=(',', ':'))
def legless(m, n):
    """다리 · 몸 높이를 뺀 판 (공중 · 걷기용)"""
    m = json.loads(json.dumps(m))
    for b in ('RightLeg', 'LeftLeg', 'RightLowerLeg', 'LeftLowerLeg'): m['bones'].pop(b, None)
    m['bones'].get('AllBody', {}).pop('pos', None); dump(m, n)
