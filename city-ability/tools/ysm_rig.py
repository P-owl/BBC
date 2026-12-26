"""YSM 표준 뼈대 (내장 Alex / Steve, CC0 — 모델 GODZILLA256 · 애니메이션 Duan Mu · Sweetzonzi) 정운동학 · 상자 그림.

모든 플레이어가 '본인 스킨 Alex/Steve' 를 쓰면 뼈대가 하나라서, 모션을 이 뼈대 기준으로 한 번만 만들면 됨.
rig/alex_main.json · steve_main.json 은 YSM 에 들어 있는 CC0 모델 그대로 (라이선스: ysm.json metadata.license = CC 0).

좌표 (GeckoLib 과 같은 약속 — YSM 슬롯도 이렇게 읽음):
  파일 피벗 · 상자 x 는 뒤집어서 (오른팔 파일 x = -5 → 그림 공간 +5, 플레이어 오른쪽 = +x), y 위, 앞 = -z
  모션 회전(도) r → 행렬 Rz(r.z)·Ry(-r.y)·Rx(-r.x) (+ 기본 회전), 위치 p(픽셀) → (-p.x, p.y, p.z)
Bedrock 회전 약속 (모션 파일 값):
  팔 x 음수 = 앞으로 듦 · 오른팔 z 양수 = 바깥 / 왼팔 z 음수 = 바깥 · 아래팔 x 음수 = 팔꿈치 굽힘
  다리 x 음수 = 앞으로 듦 · 정강이 x 양수 = 무릎 굽힘 · 몸통 x 양수 = 앞으로 숙임 · 머리 x 양수 = 아래를 봄
"""
import json, math, os
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
_CACHE = {}


def load(kind='alex'):
    if kind in _CACHE: return _CACHE[kind]
    g = json.load(open(os.path.join(HERE, 'rig', kind + '_main.json'), encoding='utf-8'))['minecraft:geometry'][0]
    bones = {}
    for b in g['bones']:
        piv = b.get('pivot', [0, 0, 0])
        rot = b.get('rotation', [0, 0, 0])
        cubes = []
        for c in b.get('cubes', []):
            o, s = c['origin'], c['size']
            inf = c.get('inflate', 0)
            cubes.append({'min': [-(o[0] + s[0]) - inf, o[1] - inf, o[2] - inf], 'max': [-o[0] + inf, o[1] + s[1] + inf, o[2] + s[2] + inf],
                          'pivot': [-c['pivot'][0], c['pivot'][1], c['pivot'][2]] if 'pivot' in c else None,
                          'rot': c.get('rotation'), 'uv': c.get('uv'), 'inflate': inf})
        bones[b['name']] = {'parent': b.get('parent'), 'pivot': np.array([-piv[0], piv[1], piv[2]], float),
                            'rest': [math.radians(-rot[0]), math.radians(-rot[1]), math.radians(rot[2])], 'cubes': cubes}
    _CACHE[kind] = bones
    return bones


def R(rx, ry, rz):
    cx, sx, cy, sy, cz, sz = math.cos(rx), math.sin(rx), math.cos(ry), math.sin(ry), math.cos(rz), math.sin(rz)
    return np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]) @ np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]) @ np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])


def fk(pose, kind='alex'):
    """pose: {뼈: {'rot': [x,y,z] 도, 'pos': [x,y,z] 픽셀}} → {뼈: 4x4 월드 행렬}"""
    bones = load(kind)
    out = {}

    def get(n):
        if n in out: return out[n]
        b = bones[n]
        d = pose.get(n, {})
        r = d.get('rot', (0, 0, 0)); p = d.get('pos', (0, 0, 0))
        Rl = R(b['rest'][0] + math.radians(-r[0]), b['rest'][1] + math.radians(-r[1]), b['rest'][2] + math.radians(r[2]))
        M = np.eye(4)
        piv = b['pivot']
        # 위치 → 피벗으로 → 회전 → 피벗에서 되돌림
        T = np.eye(4); T[:3, 3] = [-p[0], p[1], p[2]]
        A = np.eye(4); A[:3, 3] = piv
        Rm = np.eye(4); Rm[:3, :3] = Rl
        B = np.eye(4); B[:3, 3] = -piv
        M = T @ A @ Rm @ B
        if b['parent']: M = get(b['parent']) @ M
        out[n] = M
        return M

    for n in bones: get(n)
    return out


def point(W, bone, local):
    """뼈 공간(그림 공간 좌표, 기본 자세 기준) 점 → 월드"""
    v = W[bone] @ np.array([local[0], local[1], local[2], 1.0])
    return v[:3]


def joint(W, bone, kind='alex'):
    """뼈 피벗의 월드 위치"""
    return point(W, bone, load(kind)[bone]['pivot'])


# ───────────────────── 상자 그림 ─────────────────────
# 부위별 색 (읽기 쉽게 — 피부 · 윗옷 · 팔(위/아래 진하기 다름) · 바지 · 신발)
SKIN = (236, 200, 170); SHIRT = (70, 120, 190); SHIRT2 = (52, 92, 150); PANTS = (60, 62, 80); PANTS2 = (44, 46, 62); SHOE = (35, 35, 40); HAIR = (90, 60, 40)
COLOR = {'Head': SKIN, 'UpBody': SHIRT2, 'UpperBody': SHIRT, 'RightArm': SHIRT, 'LeftArm': SHIRT, 'RightForeArm': SKIN, 'LeftForeArm': SKIN,
         'RightHand': SKIN, 'LeftHand': SKIN, 'RightLeg': PANTS, 'LeftLeg': PANTS, 'RightLowerLeg': PANTS2, 'LeftLowerLeg': PANTS2,
         'RightFoot': SHOE, 'LeftFoot': SHOE}
SKIP = {'Hat', 'Jacket', 'RightSleeve', 'LeftSleeve', 'rightForeSleeve', 'LeftForeSleeve', 'RightLowerPants', 'LeftLowerPants', 'RightPants', 'LeftPants'}
FACES = [((0, 2, 3, 1), (-1, 0, 0)), ((4, 5, 7, 6), (1, 0, 0)), ((0, 1, 5, 4), (0, -1, 0)), ((2, 6, 7, 3), (0, 1, 0)), ((0, 4, 6, 2), (0, 0, -1)), ((1, 3, 7, 5), (0, 0, 1))]


def boxes(W, kind='alex', highlight=()):
    """[(꼭짓점 8개 월드, 색, 뼈 이름, 얼굴 표시 여부)]"""
    out = []
    for n, b in load(kind).items():
        if n in SKIP or n not in COLOR: continue
        for c in b['cubes']:
            if c['inflate'] > 0 or c['rot']: continue   # 겉옷 겹 · 관절 채움 조각은 안 그림
            mn, mx = c['min'], c['max']
            corners = [np.array([x, y, z]) for x in (mn[0], mx[0]) for y in (mn[1], mx[1]) for z in (mn[2], mx[2])]
            if c['rot'] and c['pivot']:
                rr = c['rot']; Rc = R(math.radians(-rr[0]), math.radians(-rr[1]), math.radians(rr[2])); pv = np.array(c['pivot'])
                corners = [Rc @ (q - pv) + pv for q in corners]
            ws = [point(W, n, q) for q in corners]
            col = COLOR[n]
            if n in highlight: col = (230, 90, 60)
            out.append((ws, col, n))
    # 앞뒤가 보이게: 눈 두 개 · 머리카락 뚜껑 (그림 전용)
    extra = [((-3.0, 26.0, -4.3), (-1.0, 27.5, -4.0), (25, 25, 30)), ((1.0, 26.0, -4.3), (3.0, 27.5, -4.0), (25, 25, 30)),
             ((-4.2, 31.0, -4.2), (4.2, 32.4, 4.2), HAIR), ((-4.2, 26.5, 3.0), (4.2, 32.0, 4.2), HAIR)]
    for mn, mx, col in extra:
        corners = [np.array([x, y, z]) for x in (mn[0], mx[0]) for y in (mn[1], mx[1]) for z in (mn[2], mx[2])]
        out.append(([point(W, 'Head', q) for q in corners], col, 'Head'))
    if WEAPON:   # 손에 든 무기 (그림 전용): (자루 뒤, 칼끝, 반두께, 색)
        import numpy as _n
        lo, hi, th, col = WEAPON; e = _n.array([0.0, -0.1736, -0.9848]); u = _n.array([0.0, 0.9848, -0.1736]); g = _n.array([5.5, 12.5, 0.0])
        for a_, b_, c_, k_ in ((lo, 1.6, (95, 70, 45), 0.5), (1.6, hi, col, th)):
            ws = [point(W, 'RightHand', g + e * z + u * y * k_ + _n.array([x * 0.35, 0, 0])) for x in (-1, 1) for y in (-1, 1) for z in (a_, b_)]
            out.append((ws, c_, 'Weapon'))
        if hi == 17.0 and th > 1:   # 도끼날 (한쪽) — 날이 나아가는 쪽을 보는지 확인용
            out.append(([point(W, 'RightHand', g + e * z + u * y + _n.array([x * 0.3, 0, 0])) for x in (-1, 1) for y in (-6.0, -1.0) for z in (9.5, 16.5)], (225, 205, 120), 'Weapon'))
    return out


WEAPON = None
WEAPONS = {'sword': (-2.5, 14.0, 1.0, (190, 215, 225)), 'gs': (-7.0, 17.0, 1.9, (170, 180, 195)), 'spear': (-13.0, 17.0, 0.6, (120, 190, 185))}


def project(p, yaw_deg, pitch_deg=12):
    """카메라: 몸 앞(-z)에서 yaw 만큼 돌아 본 직교 투영 → (화면 x, 화면 y, 깊이)"""
    a = math.radians(yaw_deg); e = math.radians(pitch_deg)
    # 세계를 카메라 쪽으로 돌림 (y 축 회전 후 x 축 기울임)
    x = p[0] * math.cos(a) + p[2] * math.sin(a)
    z = -p[0] * math.sin(a) + p[2] * math.cos(a)
    y = p[1]
    y2 = y * math.cos(e) + z * math.sin(e)
    z2 = -y * math.sin(e) + z * math.cos(e)
    return -x, -y2, z2   # 화면 x (카메라 기준 오른쪽), 화면 y 아래, 깊이 (클수록 멂)


def draw(img, W, cx, cy, scale, yaw_deg, kind='alex', highlight=(), ground=True, box=None):
    """PIL 이미지에 한 자세 그림 (깊이 버퍼). 몸 앞(-z) 이 카메라 쪽일 때 yaw 0. box = (x0, y0, x1, y1) 그릴 칸"""
    from PIL import ImageDraw
    if ground:
        d = ImageDraw.Draw(img)
        g = [project(np.array(q), yaw_deg) for q in ((-14, 0, -14), (14, 0, -14), (14, 0, 14), (-14, 0, 14))]
        d.polygon([(cx + q[0] * scale, cy + q[1] * scale) for q in g], fill=(214, 214, 206), outline=(180, 180, 170))
    light = np.array([0.4, 0.8, -0.45]); light /= np.linalg.norm(light)
    x0, y0, x1, y1 = box or (0, 0, img.width, img.height)
    w, h = x1 - x0, y1 - y0
    zb = np.full((h, w), np.inf); cb = np.array(img.crop((x0, y0, x1, y1)), dtype=np.uint8).copy(); ib = np.full((h, w), -1, int)
    fid = 0
    for ws, col, n in boxes(W, kind, highlight):
        ctr = sum(ws) / 8
        for idx, _ in FACES:
            q = [ws[i] for i in idx]
            nrm = np.cross(q[1] - q[0], q[2] - q[0]); ln = np.linalg.norm(nrm)
            if ln < 1e-9: continue
            nrm /= ln
            if np.dot(nrm, sum(q) / 4 - ctr) < 0: nrm = -nrm          # 바깥쪽으로
            if project(nrm, yaw_deg)[2] >= 0: continue                  # 카메라 반대쪽 면
            sh = 0.55 + 0.45 * max(0.0, float(np.dot(nrm, light)))
            c2 = np.array([min(255, ch * sh) for ch in col], dtype=np.uint8)
            pr = [project(v, yaw_deg) for v in q]
            P = [(cx - x0 + v[0] * scale, cy - y0 + v[1] * scale, v[2]) for v in pr]
            fid += 1
            for tri in ((P[0], P[1], P[2]), (P[0], P[2], P[3])):
                _tri(zb, cb, ib, tri, c2, fid)
    # 테두리: 면이 바뀌는 곳
    edge = np.zeros((h, w), bool)
    edge[:, 1:] |= ib[:, 1:] != ib[:, :-1]; edge[1:, :] |= ib[1:, :] != ib[:-1, :]
    edge &= (ib >= 0) | np.roll(ib >= 0, 1, 0) | np.roll(ib >= 0, 1, 1)
    cb[edge] = (cb[edge] * 0.35).astype(np.uint8)
    from PIL import Image as _I
    img.paste(_I.fromarray(cb), (x0, y0))
    return img


def _tri(zb, cb, ib, t, col, fid):
    (ax, ay, az), (bx, by, bz), (qx, qy, qz) = t
    h, w = zb.shape
    mnx, mxx = int(max(0, math.floor(min(ax, bx, qx)))), int(min(w - 1, math.ceil(max(ax, bx, qx))))
    mny, mxy = int(max(0, math.floor(min(ay, by, qy)))), int(min(h - 1, math.ceil(max(ay, by, qy))))
    if mnx > mxx or mny > mxy: return
    area = (bx - ax) * (qy - ay) - (by - ay) * (qx - ax)
    if abs(area) < 1e-9: return
    xs, ys = np.meshgrid(np.arange(mnx, mxx + 1) + 0.5, np.arange(mny, mxy + 1) + 0.5)
    w0 = ((bx - xs) * (qy - ys) - (by - ys) * (qx - xs)) / area
    w1 = ((qx - xs) * (ay - ys) - (qy - ys) * (ax - xs)) / area
    w2 = 1 - w0 - w1
    m = (w0 >= -1e-6) & (w1 >= -1e-6) & (w2 >= -1e-6)
    z = w0 * az + w1 * bz + w2 * qz
    sub = zb[mny:mxy + 1, mnx:mxx + 1]
    m &= z < sub
    sub[m] = z[m]
    cb[mny:mxy + 1, mnx:mxx + 1][m] = col
    ib[mny:mxy + 1, mnx:mxx + 1][m] = fid
