"""YSM 모션 8방향 검증표 — 행 = 보는 방향(45° 간격), 열 = 시각. 모션을 만들면 반드시 이걸로 모든 방향을 확인.
  python tools/ysm_turn.py <출력.png> --seq al_1@0.1,al_2@0.46 --t 0.1,0.3,... [--base stance_al] [--dir 폴더]
같이 찍는 수치 (60Hz 전체): 손 · 팔꿈치가 몸통/머리 속으로 들어간 깊이, 팔꿈치가 어깨보다 올라간 높이, 손이 등 뒤로 간 거리
"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np
from PIL import Image
import ysm_video as V, ysm_rig as Y
YAWS = ((180, 'back'), (225, 'back-R'), (270, 'right'), (315, 'front-R'), (0, 'front'), (45, 'front-L'), (90, 'left'), (135, 'back-L'))

def poses(base, seq, ts, d):
    b = V.M(base, d) if base else None; s = [(t, V.M(n, d)) for n, t in seq]
    return [(t,) + V.frame_pose(t, b, s) for t in ts]

def fk(pose):
    p = {}
    for (b, k), v in pose.items(): p.setdefault(b, {})[k] = v
    return Y.fk(p)

def inside(W, bone, q, lo, hi):
    """q(월드)가 뼈 상자 안으로 얼마나 들어갔나 (px, 밖이면 0)"""
    c = np.linalg.inv(W[bone]) @ np.append(q, 1.0)
    return max(0.0, min(min(c[i] - lo[i], hi[i] - c[i]) for i in range(3)))

def measure(base, seq, end, d):
    out = {}
    for t, pose, lab in poses(base, seq, np.arange(0, end, 1 / 60), d):
        W = fk(pose)
        if Y.WEAPON:
            for q in np.linspace(Y.WEAPON[0], Y.WEAPON[1], 24):
                pw = Y.point(W, 'RightHand', np.array([5.5, 12.5, 0]) + q * np.array([0, -0.1736, -0.9848]))
                v = max(inside(W, 'UpperBody', pw, (-4, 18, -2), (4, 24, 2)), inside(W, 'UpBody', pw, (-4, 12, -2), (4, 18, 2)), inside(W, 'Head', pw, (-4, 24, -4), (4, 32, 4)))
                key = (lab or '대기', '무기', '몸관통')
                if v > out.get(key, (0, 0))[0]: out[key] = (round(float(v), 1), round(float(t), 2))
        for s, x in (('Right', 5.5), ('Left', -5.5)):
            hand = Y.point(W, s + 'ForeArm', (x, 11.8, 0)); mid = Y.point(W, s + 'ForeArm', (x, 14.6, 0)); elb = Y.point(W, s + 'ForeArm', (x, 17.5, 0))
            sho = Y.point(W, s + 'Arm', (x, 21.5, 0)); cb = np.linalg.inv(W['UpperBody'])
            pen = max(inside(W, 'UpperBody', q, (-4, 18, -2), (4, 24, 2)) for q in (hand, mid)); pen = max(pen, max(inside(W, 'UpBody', q, (-4, 12, -2), (4, 18, 2)) for q in (hand, mid)))
            hd = max(inside(W, 'Head', q, (-4, 24, -4), (4, 32, 4)) for q in (hand, mid, elb))
            for k, v in (('몸통관통', pen), ('머리관통', hd), ('팔꿈치높이', elb[1] - sho[1]), ('손_등뒤', (cb @ np.append(hand, 1))[2])):
                key = (lab or '대기', s, k)
                if v > out.get(key, (0, 0))[0]: out[key] = (round(float(v), 1), round(float(t), 2))
    return out

def sheet(out, base, seq, ts, d, cw=210, ch=325):
    im = Image.new('RGB', (cw * len(ts), (ch + 22) * 8))
    for i, (t, pose, lab) in enumerate(poses(base, seq, ts, d)):
        r = V.render(pose, lab, t, YAWS, (cw, ch))
        for j in range(8): im.paste(r.crop((cw * j, 0, cw * j + cw, ch + 22)), (cw * i, (ch + 22) * j))
    im.save(out)

if __name__ == '__main__':
    a = sys.argv[1:]
    if '--weapon' in a: Y.WEAPON = Y.WEAPONS[a[a.index('--weapon') + 1]]
    g = lambda k, z=None: a[a.index(k) + 1] if k in a else z
    seq = [(s.split('@')[0], float(s.split('@')[1])) for s in g('--seq', '').split(',') if s]; ts = [float(x) for x in g('--t').split(',')]
    base, d = g('--base', 'stance_al'), g('--dir', V.YSM)
    sheet(a[0], base, seq, ts, d)
    for k, v in measure(base, seq, max(ts) + 0.02, d).items():
        if v[0] > {'몸관통': 1.0, '몸통관통': .8, '머리관통': .3, '팔꿈치높이': 1.5, '손_등뒤': 4}[k[2]]: print(*k, f'{v[0]}px @ {v[1]}초')
