"""석가면 3D 아이템 모델 — 마크 느낌 (받은 마크풍 가면 그림의 원칙: 머리 앞 · 옆 · 위를 감싸는 두툼한 덩어리, 큰 픽셀,
따뜻한 회갈색 돌, 모서리를 계단으로 깎은 실루엣, 짙은 눈썹 띠 아래 째려보는 검은 눈, 입가의 흰 송곳니, 이마 가운데 적석 자리, 옆으로 뻗는 가시).
  stone_mask        보통 가면
  stone_mask_aja    custom_model_data 1 — 이마 가운데 2x3 칸 적석 (주황 · 빨강 · 진홍)
  stone_mask_spikes custom_model_data 2 — 가면이 깨어날 때 양옆으로 가시가 뻗어 나옴
좌표: 아이템 모델 0~16 (머리 1.6~14.4 정육면체, 얼굴 = 북쪽 z 작은 쪽). 앞 그림 한 칸 = 1.3칸."""
import json, os, random
from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..", "city-ability", "src", "main", "resources", "assets", "bbc")
COL = {"l": (212, 205, 198), "L": (196, 188, 180), "M": (158, 146, 138), "m": (140, 130, 122), "D": (116, 98, 92),
       "K": (26, 20, 18), "W": (238, 234, 228), "R": (204, 36, 36), "O": (222, 104, 44), "C": (168, 18, 62), "B": (150, 146, 142)}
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
    side = side or ("D" if front in "KD" else "m" if front in "MmB" else "M")
    f = {k: {"uv": uv(side), "texture": "#m"} for k in ("south", "east", "west", "up", "down")}
    f["north"] = {"uv": uv(front), "texture": "#m"}
    return {"from": [round(v, 3) for v in a], "to": [round(v, 3) for v in b], "faces": f}

P = 1.3                       # 앞 그림 한 칸
X0, YT = 8 - 5 * P, 15.0      # 10칸 폭 (1.5~14.5), 위 15.0 에서 11줄 아래로
FRONT = [   # 앞에서 본 그림 (위 → 아래)
    "..lLMMLL..",
    ".LlLMMMLL.",
    "LKDlllMMLL",
    "LDLlllLMlL",
    "MMLLLLMMLM",
    "MDDDDDDDDM",
    "DKKKMMKKKD",
    "MDKKMMKKDM",
    "MLWMDDMWLM",
    ".MLWLLWLM.",
    "..MMLLMM..",
]
DEPTH = [   # 0 들어감 · 1 얼굴 · 2 튀어나옴
    "..1111111.",
    ".11112111.",
    "100222111 ",
    "101222111.",
    "1111111111",
    "1000000001",
    "1000110001",
    "1100110011",
    "1121001211",
    ".1121121 .",
    "..111111..",
]
Z = {0: 0.9, 1: 0.4, 2: -0.2}
def front_elems(front):
    out = []
    for r, row in enumerate(front):
        y1 = YT - r * P; y0 = y1 - P
        c = 0
        while c < 10:
            ch = row[c]
            if ch == ".": c += 1; continue
            dc = DEPTH[r][c]; dp = int(dc) if dc.isdigit() else 1
            s = c
            while c < 10 and front[r][c] == ch and (int(DEPTH[r][c]) if DEPTH[r][c].isdigit() else 1) == dp: c += 1
            xa, xb = X0 + (10 - c) * P, X0 + (10 - s) * P   # 북쪽 면을 앞에서 보면 좌우가 뒤집힘
            if ch == "W":   # 송곳니: 돌 칸 앞에 가는 흰 줄 (칸보다 조금 아래로)
                out.append(box([xa, y0, Z[dp]], [xb, y1, 1.7], "M"))
                for k in range(s, c):
                    cx = X0 + (10 - k - 0.5) * P
                    out.append(box([cx - 0.22, y0 - 0.35, Z[dp] - 0.15], [cx + 0.22, y1, Z[dp] + 0.3], "W", "W"))
                continue
            out.append(box([xa, y0, Z[dp]], [xb, y1, 1.7], ch))
    return out

# 옆벽 · 윗벽: 머리 옆을 앞에서 절반쯤 감쌈 (큰 픽셀 얼룩)
random.seed(5)
SIDE = []
for sgn in (1, -1):
    for r in range(1, 10):
        y1 = YT - r * P; y0 = y1 - P
        depth_n = 5 if 2 <= r <= 8 else 3
        for d in range(depth_n):
            z0 = 0.4 + d * P; z1 = z0 + P
            ch = random.choice("LLMMMmD" if d else "LMM")
            xa, xb = (14.4, 15.4) if sgn < 0 else (0.6, 1.6)
            SIDE.append(box([xa, y0, z0], [xb, y1, z1], ch, ch))
for c in range(1, 9):
    xa, xb = X0 + c * P, X0 + (c + 1) * P
    for d in range(4 if 2 <= c <= 7 else 2):
        z0 = 0.4 + d * P
        ch = random.choice("lLLM")
        SIDE.append(box([xa, 14.4, z0], [xb, 15.4, z0 + P], ch, ch))
BASE = front_elems(FRONT) + SIDE

AJA_FRONT = list(FRONT)
AJA_FRONT[2] = "LKDlOCMMLL"; AJA_FRONT[3] = "LDLlRRLMlL"; AJA_FRONT[4] = "MMLLRCMMLM"
AJA = front_elems(AJA_FRONT) + SIDE
for e in AJA:   # 적석 칸은 앞으로 볼록
    if e["faces"]["north"]["uv"] in (uv("R"), uv("O"), uv("C")): e["from"][2] = -0.6

SPIKES = []
for y in (5.2, 8.0, 10.8):
    for sgn in (1, -1):
        xa, xb = (15.4, 19.6) if sgn < 0 else (-3.6, 0.6)
        ta, tb = (19.6, 21.0) if sgn < 0 else (-5.0, -3.6)
        SPIKES += [box([xa, y, 2.0], [xb, y + 0.9, 2.9], "B", "B"), box([ta, y + 0.25, 2.2], [tb, y + 0.65, 2.7], "W", "W")]
        SPIKES += [box([xa + (1.6 if sgn < 0 else 0), y + 1.1, 3.4], [xb - (0 if sgn < 0 else 1.6), y + 1.7, 4.0], "B", "B")]

def model(els):
    return {"textures": {"m": "bbc:item/stone_mask_3d", "particle": "bbc:item/stone_mask_3d"}, "elements": els,
            "display": {
                "head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
                "gui": {"rotation": [20, 200, 0], "translation": [0, 0, 0], "scale": [0.8, 0.8, 0.8]},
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
