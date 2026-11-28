"""석가면 3D 아이템 모델 (머리에 쓰면 얼굴을 덮는 돌 가면) + 적석을 끼운 가면 (custom_model_data 1) 을 만듦.
디자인은 원작 소품을 그대로 옮기지 않고 '돌로 깎은 사람 얼굴 가면' 의 원칙만: 이마 · 굵은 눈두덩 · 뚫린 눈 · 콧날 · 송곳니 드러난 입 · 관자놀이 날개 · 정수리 곱슬 장식.
좌표: 아이템 모델 0~16 (머리는 1.6~14.4 정육면체, 얼굴 = 북쪽 z 작은 쪽)."""
import json, os, random
from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..", "city-ability", "src", "main", "resources", "assets", "bbc")
random.seed(7)
# 텍스처 32x32: 8x8 칸 — 0 밝은 돌 · 1 중간 돌 · 2 어두운 돌(골) · 3 검은 구멍 · 4 상아(이빨) · 5 붉은 돌 · 6 붉은 돌 빛 · 7 금
COL = [(206, 201, 188), (172, 166, 152), (118, 112, 102), (18, 14, 16), (236, 228, 206), (196, 20, 30), (255, 110, 110), (214, 170, 70)]
img = Image.new("RGBA", (32, 32))
for k, c in enumerate(COL):
    u0, v0 = (k % 4) * 8, (k // 4) * 8
    for x in range(8):
        for y in range(8):
            n = random.randint(-10, 10) if k in (0, 1, 2) else random.randint(-4, 4)
            if k == 5 and (x - 3) ** 2 + (y - 2) ** 2 < 3: n = 40      # 붉은 돌 속 하이라이트
            img.putpixel((u0 + x, v0 + y), tuple(max(0, min(255, ch + n)) for ch in c) + (255,))
img.save(os.path.join(ROOT, "textures", "item", "stone_mask_3d.png"))

def uv(k): u0, v0 = (k % 4) * 8, (k // 4) * 8; return [u0 / 2 + 0.5, v0 / 2 + 0.5, u0 / 2 + 3.5, v0 / 2 + 3.5]   # 16 단위 uv
def box(a, b, k, side=None, rot=None):
    faces = {f: {"uv": uv(k if f == "north" else (side if side is not None else min(k + 1, 2) if k <= 2 else k)), "texture": "#m"}
             for f in ("north", "south", "east", "west", "up", "down")}
    e = {"from": a, "to": b, "faces": faces}
    if rot: e["rotation"] = rot
    return e

E = []
# 이마 · 정수리 쪽 판
E += [box([2, 9.6, 0.7], [14, 13.6, 1.7], 0)]
E += [box([2.6, 11.7, 0.45], [13.4, 12.1, 0.7], 1)]                                   # 이마 가로 결
E += [box([4, 12.6, 0.5], [12, 13.0, 0.7], 1)]
# 눈두덩 (가운데로 내려오는 굵은 이마뼈)
E += [box([2.4, 9.0, 0.2], [5.0, 10.0, 0.9], 0), box([5.0, 8.6, 0.15], [7.4, 9.7, 0.9], 0)]          # 바깥이 높고 가운데로 내려옴 (회전은 22.5° 단위라 계단으로)
E += [box([11.0, 9.0, 0.2], [13.6, 10.0, 0.9], 0), box([8.6, 8.6, 0.15], [11.0, 9.7, 0.9], 0)]
# 콧날 · 코끝
E += [box([7.0, 5.0, 0.4], [9.0, 9.6, 1.7], 0), box([7.2, 4.1, -0.1], [8.8, 5.6, 0.7], 0), box([6.6, 4.0, 0.3], [9.4, 4.6, 0.9], 1)]
# 눈 구멍 (뒤 검은 판) + 눈 둘레
E += [box([3.0, 6.4, 1.7], [7.0, 8.7, 2.1], 3), box([9.0, 6.4, 1.7], [13.0, 8.7, 2.1], 3)]
# 눈을 아몬드꼴 · 치켜뜬 눈으로: 안쪽 위 · 바깥 아래 모서리를 돌로 메움
E += [box([5.6, 7.9, 0.75], [7.0, 8.7, 1.7], 1), box([9.0, 7.9, 0.75], [10.4, 8.7, 1.7], 1)]
E += [box([3.0, 6.4, 0.75], [4.2, 7.2, 1.7], 1), box([11.8, 6.4, 0.75], [13.0, 7.2, 1.7], 1)]
E += [box([3.0, 8.2, 0.75], [3.6, 8.7, 1.7], 1), box([12.4, 8.2, 0.75], [13.0, 8.7, 1.7], 1)]
E += [box([2, 6.4, 0.7], [3.0, 8.7, 1.7], 1), box([13.0, 6.4, 0.7], [14, 8.7, 1.7], 1)]
E += [box([3.0, 6.0, 0.7], [7.0, 6.5, 1.7], 1), box([9.0, 6.0, 0.7], [13.0, 6.5, 1.7], 1)]  # 아래 눈꺼풀
# 광대 · 볼
E += [box([2, 4.2, 0.7], [7.0, 6.0, 1.7], 0), box([9.0, 4.2, 0.7], [14, 6.0, 1.7], 0)]
E += [box([2.3, 4.6, 0.45], [5.4, 5.0, 0.7], 2), box([10.6, 4.6, 0.45], [13.7, 5.0, 0.7], 2)]  # 볼 주름
# 윗입술 · 입 (검은 틈) · 송곳니 · 아랫니
E += [box([4.4, 3.2, 0.5], [11.6, 4.2, 1.7], 0)]
E += [box([4.6, 2.1, 1.3], [11.4, 3.2, 1.8], 3)]
for x in (5.0, 6.3, 7.5, 8.5, 9.7, 11.0):
    long = x in (5.0, 11.0)
    E += [box([x - (0.45 if long else 0.3), 1.2 if long else 2.4, 0.45 if long else 0.8], [x + (0.45 if long else 0.3), 3.2, 1.0 if long else 1.3], 4)]
# 턱 · 턱선
E += [box([5.0, 0.6, 1.0], [11.0, 2.1, 1.7], 0), box([2.6, 1.4, 0.9], [5.0, 4.2, 1.7], 1), box([11.0, 1.4, 0.9], [13.4, 4.2, 1.7], 1)]
# 관자놀이 날개 (옆으로 머리를 감쌈)
E += [box([0.9, 4.4, 1.0], [2.0, 13.2, 4.2], 1, side=2), box([14.0, 4.4, 1.0], [15.1, 13.2, 4.2], 1, side=2)]
E += [box([0.6, 8.0, 1.6], [1.0, 11.6, 3.6], 2), box([15.0, 8.0, 1.6], [15.4, 11.6, 3.6], 2)]
# 정수리 곱슬 장식 (위로 말린 돌 다발)
for i, x in enumerate((2.6, 5.0, 7.4, 9.8, 12.2)):
    h = 15.2 if i in (1, 3) else 16.0 if i == 2 else 14.8
    E += [box([x, 13.4, 0.5], [x + 1.6, h, 1.9], 0 if i % 2 == 0 else 1)]
    E += [box([x + 0.3, h - 0.2, 1.0], [x + 1.3, h + 0.6, 2.4], 1, rot={"origin": [x + 0.8, h, 1.6], "axis": "x", "angle": 22.5})]

def model(extra):
    return {"textures": {"m": "bbc:item/stone_mask_3d", "particle": "bbc:item/stone_mask_3d"},
            "elements": E + extra,
            "display": {
                "head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
                "gui": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
                "fixed": {"rotation": [0, 180, 0], "scale": [1, 1, 1]},
                "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
                "thirdperson_righthand": {"rotation": [0, 180, 0], "translation": [0, 2, 1], "scale": [0.45, 0.45, 0.45]},
                "thirdperson_lefthand": {"rotation": [0, 180, 0], "translation": [0, 2, 1], "scale": [0.45, 0.45, 0.45]},
                "firstperson_righthand": {"rotation": [0, 160, 0], "translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]},
                "firstperson_lefthand": {"rotation": [0, 200, 0], "translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]}}}

# 적석: 이마 가운데 금 테 + 둥근 붉은 돌 (앞으로 볼록) + 마름모 빛
GEM = [box([6.5, 9.9, 0.15], [9.5, 12.5, 0.7], 7),
       box([6.9, 10.2, -0.35], [9.1, 12.2, 0.2], 5),
       box([7.4, 10.6, -0.6], [8.6, 11.8, -0.3], 6)]
base = model([])
base["overrides"] = [{"predicate": {"custom_model_data": 1}, "model": "bbc:item/stone_mask_aja"}]
json.dump(base, open(os.path.join(ROOT, "models", "item", "stone_mask.json"), "w"), indent=1)
json.dump(model(GEM), open(os.path.join(ROOT, "models", "item", "stone_mask_aja.json"), "w"), indent=1)
print(len(E), "elements")
