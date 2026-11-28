"""석가면 3D 아이템 모델 — 마크 느낌 (1칸 = 1 픽셀 덩어리, 단색 칸을 층층이 쌓은 돋을새김).
참고 (받은 그림: 마크풍 가면들 · 3D 가면) 에서 원칙만: 세로로 긴 타원 · 이마 고리 문양과 콧날로 이어지는 세로 능선 · 감은 눈 (어두운 가로 줄) · 다문 입 · 회색 돌 얼룩.
  stone_mask        보통 가면
  stone_mask_aja    custom_model_data 1 — 이마 고리 안에 적석 (빨강 · 주황 · 진홍 칸)
  stone_mask_spikes custom_model_data 2 — 가면이 깨어날 때: 옆 · 위에서 뼈 가시가 튀어나와 머리를 찌름
좌표: 아이템 모델 0~16 (머리 1.6~14.4 정육면체, 얼굴 = 북쪽 z 작은 쪽). 그림 한 칸 = 모델 1칸."""
import json, os
from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..", "city-ability", "src", "main", "resources", "assets", "bbc")
# 색 (텍스처 16x16 에 2x2 칸씩)
COL = {"L": (196, 196, 194), "l": (212, 212, 210), "M": (158, 158, 156), "D": (116, 116, 116), "K": (38, 36, 40),
       "W": (236, 232, 220), "R": (206, 28, 40), "O": (236, 104, 52), "C": (164, 12, 56), "G": (214, 170, 72), "B": (226, 220, 204)}
SPOT = {}
img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
for i, (k, c) in enumerate(COL.items()):
    u, v = (i % 8) * 2, (i // 8) * 2
    SPOT[k] = (u, v)
    for x in range(2):
        for y in range(2): img.putpixel((u + x, v + y), c + (255,))
img.save(os.path.join(ROOT, "textures", "item", "stone_mask_3d.png"))
def uv(k): u, v = SPOT[k]; return [u + 0.5, v + 0.5, u + 1.5, v + 1.5]

# 얼굴 그림 (위 줄부터, 12칸 · 앞에서 본 모습) — 글자: 색, '.' 빈칸
FACE = [
    "....MlLM....",
    "...MlLLlM...",
    "..MLlMMLlM..",
    ".MLLMKKMLlM.",
    ".MlLMKKMLLM.",
    "MLLlLMMLlLLM",
    "MlLLDMMDLLlM",
    "MLKKKlLKKKLM",
    "MlLLLMMLLlLM",
    ".MLlLMMLlLM.",
    ".MLLDMMDLLM.",
    ".MLLDKKDLLM.",
    "..MLlLLlLM..",
    "...MLLLLM...",
]
# 앞으로 나온 정도 (0 뒤 · 1 얼굴 · 2 능선 · 고리 · 눈썹 · 입술 · 3 코끝)
DEPTH = [
    "....1221....",
    "...112211...",
    "..11222211..",
    ".1112002111.",
    ".1112002111.",
    "011112211110",
    "122221122221",
    "111111111111",
    "011112211110",
    ".1111221111.",
    ".1111331111.",
    ".1122222211.",
    "..11122111..",
    "...111111...",
]
X0, Y_TOP, BACK = 2.0, 15.6, 1.9
Z = {0: 1.3, 1: 0.8, 2: 0.3, 3: -0.2}
def face_elems(face, depth):
    out = []
    for r, (row, drow) in enumerate(zip(face, depth)):
        y1 = Y_TOP - r; y0 = y1 - 1
        c = 0
        while c < 12:
            ch = row[c]
            if ch == ".": c += 1; continue
            dp = int(drow[c]); s = c
            while c < 12 and row[c] == ch and int(drow[c]) == dp: c += 1
            # 북쪽 면을 앞에서 보면 x 가 왼쪽으로 커지므로 그림을 좌우로 뒤집어 놓음
            xa, xb = X0 + (12 - c), X0 + (12 - s)
            side = "D" if ch in "KD" else "M"
            faces = {f: {"uv": uv(side), "texture": "#m"} for f in ("south", "east", "west", "up", "down")}
            faces["north"] = {"uv": uv(ch), "texture": "#m"}
            out.append({"from": [xa, y0, Z[dp]], "to": [xb, y1, BACK], "faces": faces})
    return out

def cube(a, b, k, side=None):
    faces = {f: {"uv": uv(side or k), "texture": "#m"} for f in ("south", "east", "west", "up", "down")}
    faces["north"] = {"uv": uv(k), "texture": "#m"}
    return {"from": a, "to": b, "faces": faces}

BASE = face_elems(FACE, DEPTH)
# 적석: 고리 구멍(2x2)을 메우고 앞으로 볼록 — 빨강 · 주황 빛 · 진홍
GEM_FACE = [r for r in FACE]
GEM_FACE[3] = ".MLLGOCGLlM."; GEM_FACE[4] = ".MlLGRRGLLM."; GEM_FACE[2] = "..MLlGGLlM.."; GEM_FACE[5] = "MLLlLGGLlLLM"
GEM_DEPTH = [r for r in DEPTH]
GEM_DEPTH[3] = ".1112332111."; GEM_DEPTH[4] = ".1112332111."
AJA = face_elems(GEM_FACE, GEM_DEPTH)   # 고리는 금빛으로
# 가시: 양옆 셋 · 위로 둘 (뼈색, 1칸 굵기, 바깥으로 뻗었다가 끝이 머리 쪽으로 꺾임)
SPIKES = []
for y in (5.0, 8.0, 11.0):
    SPIKES += [cube([14.0, y, 1.0], [17.5, y + 1, 2.0], "B", "W"), cube([17.5, y + 0.2, 1.2], [19.0, y + 0.8, 1.8], "W"),
               cube([-1.5, y, 1.0], [2.0, y + 1, 2.0], "B", "W"), cube([-3.0, y + 0.2, 1.2], [-1.5, y + 0.8, 1.8], "W")]
for x in (5.0, 10.0):
    SPIKES += [cube([x, 15.6, 1.0], [x + 1, 18.6, 2.0], "B", "W"), cube([x + 0.2, 18.6, 1.2], [x + 0.8, 20.0, 1.8], "W")]

def model(els):
    return {"textures": {"m": "bbc:item/stone_mask_3d", "particle": "bbc:item/stone_mask_3d"}, "elements": els,
            "display": {
                "head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
                "gui": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [0.9, 0.9, 0.9]},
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
