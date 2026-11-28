"""석가면 3D 아이템 모델 — 머리에 쓰면 얼굴을 덮는 돌 가면 + 적석을 끼운 가면 (custom_model_data 1).
참고 (받은 그림: 3D 가면 앞모습 · 마크풍 가면들) 에서 원칙만: 세로로 긴 타원 얼굴 · 감은 눈(눈꺼풀 주름) · 이마의 고리 문양에서 위로는 정수리, 아래로는 콧날까지 이어지는 세로 능선 ·
처진 눈썹뼈 · 긴 코 · 다문 도톰한 입술 · 둥근 턱 · 갈라진 금 · 회색 돌. 적석은 이마 고리 안에 박힘. 옆으로 짧은 뼈 가시.
좌표: 아이템 모델 0~16 (머리 1.6~14.4 정육면체, 얼굴 = 북쪽 z 작은 쪽). 앞면은 그린 텍스처(2px/칸) + 위에 덧붙인 돋을새김."""
import json, math, os, random
from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(__file__), "..", "city-ability", "src", "main", "resources", "assets", "bbc")
random.seed(11)
TW = 64
img = Image.new("RGBA", (TW, TW), (0, 0, 0, 0))
px = img.load()

# ── 얼굴 그림 (가면 앞면 전체): x 1.5~14.5, y 0~16 → 텍스처 (0,0)~(26,32), 2px/칸. 텍스처 왼쪽 = 큰 x (북쪽 면을 앞에서 볼 때)
FX0, FX1, FY0, FY1, S = 1.5, 14.5, 0.0, 16.0, 2
FW, FH = int((FX1 - FX0) * S), int((FY1 - FY0) * S)
def tex_of(x, y):   # 모델 좌표 → 텍스처 픽셀
    return (FX1 - x) * S, (FY1 - y) * S
def face_shape(x, y):   # 타원 안쪽 정도 (1 가운데 → 0 테두리)
    cx, cy, rx, ry = 8.0, 8.1, 6.0, 7.9
    d = ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2
    return 1 - d
for ty in range(FH):
    for tx in range(FW):
        x = FX1 - (tx + 0.5) / S; y = FY1 - (ty + 0.5) / S
        k = face_shape(x, y)
        base = 128 + 34 * max(0, min(1, k * 1.6)) + random.randint(-7, 7)   # 가운데 밝고 테두리 어두움
        g = int(base)
        px[tx, ty] = (g, g, g + 3, 255)
d = ImageDraw.Draw(img)
def line(pts, col, w=1):
    d.line([tex_of(x, y) for x, y in pts], fill=col, width=w)
DARK, CREASE, CRACK = (40, 40, 44, 255), (70, 70, 74, 255), (104, 104, 108, 255)
for sgn in (1, -1):   # 감은 눈: 아래로 처진 눈꺼풀 주름 + 속눈썹 선
    ex = lambda t: 8 + sgn * t
    line([(ex(1.3), 8.5), (ex(2.2), 8.25), (ex(3.2), 8.25), (ex(4.3), 8.6)], DARK)
    line([(ex(1.5), 9.0), (ex(2.6), 9.15), (ex(3.8), 9.0)], CREASE)
    line([(ex(1.6), 7.6), (ex(3.0), 7.4), (ex(4.0), 7.7)], CREASE)               # 눈 밑
    line([(ex(1.0), 5.0), (ex(2.1), 4.2), (ex(2.6), 3.2)], CREASE)               # 팔자 주름
for x in (7.35, 8.65): d.point(tex_of(x, 5.15), fill=DARK)                        # 콧구멍
line([(6.0, 3.85), (7.2, 3.75), (8.0, 3.85), (8.8, 3.75), (10.0, 3.85)], DARK)    # 입 선
d.ellipse([tex_of(8.75, 13.3), tex_of(7.25, 11.3)], fill=(34, 32, 36, 255))       # 고리 안 구멍 (보통 가면)
d.rounded_rectangle([tex_of(9.6, 14.05), tex_of(6.4, 10.55)], radius=2, outline=(70, 70, 74, 255))   # 고리 둘레 그림자 (돋을새김이 도드라지게)
line([(8.6, 15.9), (8.6, 14.0)], (96, 96, 100, 255)); line([(7.4, 15.9), (7.4, 14.0)], (96, 96, 100, 255))
# 갈라진 금
for _ in range(6):
    x, y = random.uniform(3, 13), random.uniform(1.5, 15)
    pts = [(x, y)]
    for _ in range(random.randint(3, 6)):
        x += random.uniform(-0.9, 0.9); y += random.uniform(-1.0, 0.4); pts.append((x, y))
    line(pts, CRACK)
# 테두리 어둡게
for ty in range(FH):
    for tx in range(FW):
        x = FX1 - (tx + 0.5) / S; y = FY1 - (ty + 0.5) / S
        if face_shape(x, y) < 0.08:
            r, g, b, a = px[tx, ty]; px[tx, ty] = (int(r * 0.72), int(g * 0.72), int(b * 0.72), 255)

# ── 단색 칸 (8x8): 오른쪽 열과 아래 줄
SOL = {"light": (188, 188, 190), "mid": (142, 142, 145), "dark": (98, 98, 102), "hole": (30, 28, 32), "red": (200, 18, 34), "redhi": (255, 120, 120), "gold": (214, 170, 72), "bone": (226, 220, 206)}
SPOT = {}
for i, (k, c) in enumerate(SOL.items()):
    u0, v0 = 32 + (i % 4) * 8, (i // 4) * 8
    SPOT[k] = (u0, v0)
    for x in range(8):
        for y in range(8):
            n = random.randint(-6, 6) if k in ("light", "mid", "dark") else random.randint(-3, 3)
            if k == "red" and (x - 2) ** 2 + (y - 2) ** 2 < 3: n = 45
            px[u0 + x, v0 + y] = tuple(max(0, min(255, v + n)) for v in c) + (255,)
img.save(os.path.join(ROOT, "textures", "item", "stone_mask_3d.png"))

U = 16 / TW   # 픽셀 → 모델 uv (16 기준)
def solid(k): u0, v0 = SPOT[k]; return [(u0 + 1) * U, (v0 + 1) * U, (u0 + 7) * U, (v0 + 7) * U]
def face_uv(a, b):
    (u1, v1), (u0, v0) = tex_of(a[0], b[1]), tex_of(b[0], a[1])
    return [u1 * U, v1 * U, u0 * U, v0 * U]

E = []
def plate(a, b, side="mid"):   # 그린 얼굴을 앞면에 붙인 판
    f = {fc: {"uv": solid(side), "texture": "#m"} for fc in ("south", "east", "west", "up", "down")}
    f["north"] = {"uv": face_uv(a, b), "texture": "#m"}
    E.append({"from": a, "to": b, "faces": f})
def relief(a, b, front="light", side="mid", rot=None):
    f = {fc: {"uv": solid(side), "texture": "#m"} for fc in ("south", "east", "west", "up", "down")}
    f["north"] = {"uv": solid(front), "texture": "#m"}
    e = {"from": a, "to": b, "faces": f}
    if rot: e["rotation"] = rot
    E.append(e)

# 타원 실루엣: 가운데가 가장 앞(z 0.5), 바깥으로 갈수록 뒤로 (얼굴이 둥글게 휨)
plate([4.5, 0.4, 0.5], [11.5, 15.8, 1.8])
plate([3.0, 1.4, 0.8], [4.5, 14.8, 1.9]); plate([11.5, 1.4, 0.8], [13.0, 14.8, 1.9])
plate([2.2, 3.0, 1.2], [3.0, 13.4, 2.1]); plate([13.0, 3.0, 1.2], [13.8, 13.4, 2.1])
plate([1.7, 5.0, 1.6], [2.2, 11.6, 2.3]); plate([13.8, 5.0, 1.6], [14.3, 11.6, 2.3])
# 이마 문양: 정수리에서 내려오는 능선 → 고리 → 콧날
relief([7.55, 13.6, 0.15], [8.45, 15.8, 0.6])
relief([6.75, 11.1, 0.05], [7.25, 13.5, 0.6]); relief([8.75, 11.1, 0.05], [9.25, 13.5, 0.6])
relief([7.1, 13.3, 0.05], [8.9, 13.8, 0.6]); relief([7.1, 10.8, 0.05], [8.9, 11.3, 0.6])
relief([7.45, 6.2, 0.1], [8.55, 10.9, 0.6])                                  # 콧날
relief([7.05, 5.0, -0.3], [8.95, 6.4, 0.6], side="light")                    # 코끝
relief([6.8, 5.0, 0.15], [7.1, 5.6, 0.6], "mid"); relief([8.9, 5.0, 0.15], [9.2, 5.6, 0.6], "mid")   # 콧방울
# 처진 눈썹뼈 (안쪽이 높고 바깥이 낮음 — 계단) + 감은 눈꺼풀 볼록
for sgn in (1, -1):
    X = lambda a, b: [min(8 + sgn * a, 8 + sgn * b), max(8 + sgn * a, 8 + sgn * b)]
    x0, x1 = X(0.6, 2.4); relief([x0, 9.7, 0.15], [x1, 10.6, 0.6])
    x0, x1 = X(2.4, 4.2); relief([x0, 9.35, 0.2], [x1, 10.25, 0.6])
    x0, x1 = X(4.2, 5.3); relief([x0, 8.9, 0.45], [x1, 9.8, 0.9], "mid")
    x0, x1 = X(1.3, 4.1); relief([x0, 8.3, 0.3], [x1, 9.25, 0.6], "light", "mid")   # 눈꺼풀
    x0, x1 = X(1.4, 4.0); relief([x0, 8.15, 0.32], [x1, 8.32, 0.6], "dark")         # 감은 눈 선
    x0, x1 = X(2.0, 4.6); relief([x0, 5.6, 0.35], [x1, 7.0, 0.7], "light")          # 광대
# 입술 · 인중 · 턱
relief([7.7, 4.4, 0.2], [8.3, 5.0, 0.6], "mid")
relief([6.0, 3.95, 0.05], [10.0, 4.6, 0.6]); relief([6.5, 3.75, 0.25], [9.5, 3.95, 0.6], "dark")
relief([6.4, 3.0, 0.05], [9.6, 3.75, 0.6]); relief([6.9, 2.7, 0.15], [9.1, 3.0, 0.6], "mid")
relief([6.6, 0.6, 0.1], [9.4, 2.3, 0.6]); relief([7.2, 0.3, 0.3], [8.8, 0.6, 0.8], "mid")
# 옆 뼈 가시 (짧게 접힌 채)
for sgn in (1, -1):
    for y in (6.0, 8.6, 11.2):
        x0, x1 = (14.1, 15.4) if sgn > 0 else (0.6, 1.9)
        relief([x0, y, 1.9], [x1, y + 0.55, 2.5], "bone", "bone")

def model(extra):
    return {"textures": {"m": "bbc:item/stone_mask_3d", "particle": "bbc:item/stone_mask_3d"},
            "elements": E + extra,
            "display": {
                "head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
                "gui": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [0.9, 0.9, 0.9]},
                "fixed": {"rotation": [0, 180, 0], "scale": [1, 1, 1]},
                "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
                "thirdperson_righthand": {"rotation": [0, 180, 0], "translation": [0, 2, 1], "scale": [0.45, 0.45, 0.45]},
                "thirdperson_lefthand": {"rotation": [0, 180, 0], "translation": [0, 2, 1], "scale": [0.45, 0.45, 0.45]},
                "firstperson_righthand": {"rotation": [0, 160, 0], "translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]},
                "firstperson_lefthand": {"rotation": [0, 200, 0], "translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]}}}

# 적석: 이마 고리 안을 채우는 볼록한 붉은 돌 + 빛 (고리 테는 금빛으로 덧칠)
GEM = []
def gem(a, b, front, side):
    f = {fc: {"uv": solid(side), "texture": "#m"} for fc in ("south", "east", "west", "up", "down")}
    f["north"] = {"uv": solid(front), "texture": "#m"}
    GEM.append({"from": a, "to": b, "faces": f})
gem([7.2, 11.25, -0.25], [8.8, 13.35, 0.4], "red", "red")
gem([7.45, 11.6, -0.45], [8.55, 13.0, -0.25], "red", "red")
gem([7.65, 12.3, -0.55], [8.1, 12.85, -0.45], "redhi", "redhi")
gem([6.7, 11.05, 0.0], [6.8, 13.55, 0.55], "gold", "gold"); gem([9.2, 11.05, 0.0], [9.3, 13.55, 0.55], "gold", "gold")
base = model([])
base["overrides"] = [{"predicate": {"custom_model_data": 1}, "model": "bbc:item/stone_mask_aja"}]
json.dump(base, open(os.path.join(ROOT, "models", "item", "stone_mask.json"), "w"), indent=1)
json.dump(model(GEM), open(os.path.join(ROOT, "models", "item", "stone_mask_aja.json"), "w"), indent=1)
print(len(E), "elements")
