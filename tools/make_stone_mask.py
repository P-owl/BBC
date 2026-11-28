"""석가면 3D 아이템 모델 — 마크 느낌. 참고 (받은 마크풍 가면 그림) 의 비율 · 배치 원칙만 (그림을 칸 그대로 옮기지 않고 새로 그림):
  거의 정사각형인 두툼한 판 (16x16, 두께 ~2칸) · 모서리만 계단으로 깎음 · 큰 이마 (위 절반) 에 밝은 가로 판과 깨진 자국 ·
  가운데 짙은 눈썹 띠 · 그 아래 (60% 높이) 째려보는 검은 눈 · 바로 밑 가는 흰 송곳니 둘 · 좁아지는 턱 · 회갈색 돌.
  stone_mask        보통 가면
  stone_mask_aja    custom_model_data 1 — 이마 가운데 2x3 칸 적석 (주황 · 빨강 · 진홍, 앞으로 볼록)
  stone_mask_spikes custom_model_data 2 — 가면이 깨어날 때 양옆으로 가시가 뻗어 나옴
좌표: 아이템 모델 0~16 (얼굴 = 북쪽 z 작은 쪽, 머리 앞면 z 1.6). 그림 한 칸 = 1칸."""
import json, os
from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..", "city-ability", "src", "main", "resources", "assets", "bbc")
COL = {"l": (204, 196, 190), "L": (190, 182, 175), "M": (154, 141, 133), "D": (115, 99, 92), "K": (26, 21, 19),
       "W": (236, 232, 226), "R": (204, 36, 36), "O": (222, 104, 44), "C": (168, 18, 62), "S": (132, 124, 118), "B": (160, 154, 148)}
SPOT = {}
img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
for i, (k, c) in enumerate(COL.items()):
    u, v = (i % 8) * 2, (i // 8) * 2
    SPOT[k] = (u, v)
    for x in range(2):
        for y in range(2): img.putpixel((u + x, v + y), c + (255,))
img.save(os.path.join(ROOT, "textures", "item", "stone_mask_3d.png"))
def uv(k): u, v = SPOT[k]; return [u + 0.5, v + 0.5, u + 1.5, v + 1.5]
def box(a, b, front, side=None):
    side = side or ("D" if front in "KD" else "S")
    f = {k: {"uv": uv(side), "texture": "#m"} for k in ("south", "east", "west", "up", "down")}
    f["north"] = {"uv": uv(front), "texture": "#m"}
    return {"from": [round(v, 3) for v in a], "to": [round(v, 3) for v in b], "faces": f}

FRONT = [   # 앞에서 본 그림 (위 → 아래), 16칸
    "...LLLLMMMMMM...",
    "..LLLlLMMMMMML..",
    ".LLLlLMMMMMMMLL.",
    "LLLDKDLlllMMLLDL",
    "LLlLDDMMMMMMLLDL",
    "LLLLLDMMMMMMlLLL",
    "MLlLLMlllllMLLLM",
    "MMLLLMLLLLLMLlMM",
    "MMMMMDDDDDDDMMMM",
    "MMMMDDDDDDDDDMMM",
    ".DDKKKMMMMKKKDD.",
    ".DMDKKKMMKKKDMD.",
    ".MMMMWDDDDWMMMM.",
    ".DDMMWMMMMWMMDD.",
    ".DDMMMMMMMMMMDD.",
    "...MMMMMMMMMM...",
]
ZF = {"l": -0.5, "L": -0.5, "M": 0.0, "D": 0.0, "K": 0.6, "W": 0.0, "R": -0.9, "O": -0.9, "C": -0.9}
BACK = 1.6
def front_elems(front):
    out = []
    for r, row in enumerate(front):
        y1 = 16 - r; y0 = y1 - 1
        c = 0
        while c < 16:
            ch = row[c]
            if ch == ".": c += 1; continue
            s = c
            while c < 16 and row[c] == ch: c += 1
            xa, xb = 16 - c, 16 - s   # 북쪽 면을 앞에서 보면 좌우가 뒤집힘
            if ch == "W":   # 송곳니: 돌 칸 앞에 가는 흰 줄
                out.append(box([xa, y0, 0.0], [xb, y1, BACK], "M"))
                cx = (xa + xb) / 2
                out.append(box([cx - 0.2, y0 - 0.3, -0.15], [cx + 0.2, y1 + 0.1, 0.3], "W", "W"))
                continue
            out.append(box([xa, y0, ZF[ch]], [xb, y1, BACK], ch))
    return out

BASE = front_elems(FRONT)
AJA_FRONT = list(FRONT)
AJA_FRONT[3] = "LLLDKDLOClMMLLDL"; AJA_FRONT[4] = "LLlLDDMRRMMMLLDL"; AJA_FRONT[5] = "LLLLLDMRCMMMlLLL"
AJA = front_elems(AJA_FRONT)
SPIKES = []
for y in (5.0, 8.0, 11.0):
    for sgn in (1, -1):
        xa, xb = (16.0, 20.0) if sgn < 0 else (-4.0, 0.0)
        ta, tb = (20.0, 21.5) if sgn < 0 else (-5.5, -4.0)
        SPIKES += [box([xa, y, 0.3], [xb, y + 1, 1.3], "B", "B"), box([ta, y + 0.3, 0.5], [tb, y + 0.7, 1.1], "W", "W")]

def model(els):
    return {"textures": {"m": "bbc:item/stone_mask_3d", "particle": "bbc:item/stone_mask_3d"}, "elements": els,
            "display": {
                "head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.9, 0.9, 0.9]},
                "gui": {"rotation": [15, 200, 0], "translation": [0, 0, 0], "scale": [0.8, 0.8, 0.8]},
                "fixed": {"rotation": [0, 180, 0], "scale": [1, 1, 1]},
                "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
                "thirdperson_righthand": {"rotation": [0, 180, 0], "translation": [0, 2, 1], "scale": [0.45, 0.45, 0.45]},
                "thirdperson_lefthand": {"rotation": [0, 180, 0], "translation": [0, 2, 1], "scale": [0.45, 0.45, 0.45]},
                "firstperson_righthand": {"rotation": [0, 160, 0], "translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]},
                "firstperson_lefthand": {"rotation": [0, 200, 0], "translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]}}}
base = model(BASE)
base["overrides"] = [{"predicate": {"custom_model_data": 1}, "model": "bbc:item/stone_mask_aja"},
                     {"predicate": {"custom_model_data": 2}, "model": "bbc:item/stone_mask_spikes"}]
M = os.path.join(ROOT, "models", "item")
json.dump(base, open(os.path.join(M, "stone_mask.json"), "w"), indent=1)
json.dump(model(AJA), open(os.path.join(M, "stone_mask_aja.json"), "w"), indent=1)
json.dump(model(BASE + SPIKES), open(os.path.join(M, "stone_mask_spikes.json"), "w"), indent=1)
print(len(BASE), len(AJA), len(BASE + SPIKES))
