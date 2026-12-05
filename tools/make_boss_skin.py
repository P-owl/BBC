"""보스 '바람의 전사' 스킨 (64x64 플레이어 스킨, 직접 그림).
바람 기둥 사내의 인상만: 햇볕에 그을린 피부 · 크림색 머리 감개 + 금 머리 장식(초록 보석) · 눈 밑 붉은 줄 · 금 목걸이 · 보라 민소매 · 맨팔에 금 팔찌 · 어깨의 은빛 가시 · 짙은 남색 바지 · 갈색 장화."""
import os, random
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..", "city-ability", "src", "main", "resources", "assets", "bbc", "textures", "entity", "boss", "wind_warrior.png")
random.seed(21)
img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
px = img.load()

SKIN, SKIN_D, SKIN_L = (190, 142, 104), (158, 112, 80), (212, 166, 128)
WRAP, WRAP_D = (232, 220, 182), (196, 182, 140)
GOLD, GOLD_D, GEM = (222, 178, 66), (166, 124, 38), (56, 190, 140)
HAIR = (226, 198, 112)
PURPLE, PURPLE_D, PURPLE_L = (120, 66, 160), (86, 44, 120), (150, 96, 190)
PANTS, PANTS_D = (54, 48, 92), (38, 34, 66)
BOOT, BOOT_D = (106, 70, 44), (78, 50, 30)
SILVER = (206, 210, 216)
EYE, PUPIL, RED, LINE = (240, 244, 250), (70, 130, 190), (176, 36, 36), (60, 36, 28)

def n(c, a=7):
    k = random.randint(-a, a)
    return tuple(max(0, min(255, v + k)) for v in c) + (255,)
def rect(x0, y0, x1, y1, c, a=7):
    for x in range(x0, x1):
        for y in range(y0, y1): px[x, y] = n(c, a)
def put(x, y, c): px[x, y] = tuple(c) + (255,)

def box(u, v, w, h, d, side, front=None, top=None, bottom=None):
    """플레이어 스킨의 상자 펼침: (u,v) 기준, 폭 w · 높이 h · 깊이 d. side(x0,y0,x1,y1 영역 칠하기 함수) 로 네 옆면"""
    top = top or side; bottom = bottom or side; front = front or side
    top(u + d, v, u + d + w, v + d)
    bottom(u + d + w, v, u + d + 2 * w, v + d)
    side(u, v + d, u + d, v + d + h)                    # 오른쪽
    front(u + d, v + d, u + d + w, v + d + h)           # 앞
    side(u + d + w, v + d, u + 2 * d + w, v + d + h)    # 왼쪽
    side(u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h)   # 뒤

# ── 머리: 피부 + 앞머리 + 얼굴 ──
box(0, 0, 8, 8, 8, lambda a, b, c, d: rect(a, b, c, d, SKIN), top=lambda a, b, c, d: rect(a, b, c, d, HAIR))
rect(24, 8, 32, 16, HAIR)                   # 뒤통수 머리
for x in (0, 16):
    rect(x, 8, x + 8, 11, HAIR)             # 옆머리 위쪽
fx, fy = 8, 8                                # 얼굴 (앞면 8x8)
rect(fx, fy, fx + 8, fy + 2, HAIR)           # 이마 위 머리
for x in range(8): put(fx + x, fy + 2, SKIN_D)   # 이마 그늘
for x in (1, 2): put(fx + x, fy + 3, LINE)   # 굵은 눈썹
for x in (5, 6): put(fx + x, fy + 3, LINE)
put(fx + 1, fy + 4, EYE); put(fx + 2, fy + 4, PUPIL); put(fx + 5, fy + 4, PUPIL); put(fx + 6, fy + 4, EYE)
put(fx + 1, fy + 5, RED); put(fx + 6, fy + 5, RED); put(fx + 1, fy + 6, RED); put(fx + 6, fy + 6, RED)   # 눈 밑 붉은 줄
put(fx + 3, fy + 5, SKIN_D); put(fx + 4, fy + 5, SKIN_D)   # 코 그늘
for x in (3, 4): put(fx + x, fy + 6, LINE)   # 다문 입
for x in range(2, 6): put(fx + x, fy + 7, SKIN_D)

# ── 모자 층: 크림색 머리 감개 (정수리 · 뒤 · 옆 위) + 앞 금 장식 ──
hu, hv = 32, 0
rect(hu + 8, hv, hu + 16, hv + 8, WRAP)                  # 위
rect(hu + 24, hv + 8, hu + 32, hv + 16, WRAP)            # 뒤 (늘어진 천)
rect(hu, hv + 8, hu + 8, hv + 12, WRAP); rect(hu + 16, hv + 8, hu + 24, hv + 12, WRAP)   # 옆 위
rect(hu, hv + 12, hu + 2, hv + 16, WRAP_D); rect(hu + 22, hv + 12, hu + 24, hv + 16, WRAP_D)   # 옆으로 늘어진 자락
rect(hu + 8, hv + 8, hu + 16, hv + 10, WRAP)             # 앞 이마 위 천
for x in range(8): put(hu + 8 + x, hv + 10, GOLD if x % 3 else GOLD_D)   # 금 띠
put(hu + 9, hv + 9, GEM); put(hu + 14, hv + 9, GEM); put(hu + 11, hv + 8, GOLD); put(hu + 12, hv + 8, GOLD)
put(hu + 11, hv + 9, GEM); put(hu + 12, hv + 9, GOLD_D)
for x in range(8):
    put(hu + x, hv + 11, GOLD_D); put(hu + 16 + x, hv + 11, GOLD_D); put(hu + 24 + x, hv + 11, GOLD_D)

# ── 몸: 보라 민소매 (가운데 가슴이 드러남) + 금 목걸이 + 허리띠 ──
def torso(a, b, c, d): rect(a, b, c, d, PURPLE)
box(16, 16, 8, 12, 4, torso)
bx, by = 20, 20   # 앞면
rect(bx + 3, by + 2, bx + 5, by + 8, SKIN)            # 드러난 가슴 가운데
rect(bx + 2, by + 5, bx + 6, by + 9, SKIN)
for x in range(8): put(bx + x, by, GOLD if x % 2 else GOLD_D); put(bx + x, by + 1, GOLD_D if x in (0, 7) else GOLD)   # 금 목걸이
for x in range(8): put(bx + x, by + 10, PURPLE_D); put(bx + x, by + 11, PURPLE_D)   # 허리띠
put(bx + 3, by + 10, GOLD); put(bx + 4, by + 10, GOLD)
for x in range(8): put(32 + x, 20, GOLD_D)            # 뒤 목걸이
for x in (16, 28):
    for y in range(20, 32): px[x + 1, y] = n(PURPLE_L)

# ── 팔: 맨팔 (그을린 피부) + 어깨 은빛 가시 + 손목 금 팔찌 ──
def arm(a, b, c, d): rect(a, b, c, d, SKIN)
box(40, 16, 4, 12, 4, arm)
box(32, 48, 4, 12, 4, arm)
for (u, v) in ((40, 16), (32, 48)):
    rect(u + 4, v, u + 8, v + 4, SKIN_L)                  # 어깨 위
    put(u + 5, v + 1, SILVER); put(u + 6, v + 2, SILVER)  # 어깨 가시
    for x in range(u, u + 16): px[x, v + 13] = n(GOLD); px[x, v + 14] = n(GOLD_D)   # 팔찌
    for x in range(u, u + 16): px[x, v + 15] = n(SKIN_D)  # 손

# ── 다리: 짙은 남색 바지 + 갈색 장화 ──
def leg(a, b, c, d): rect(a, b, c, d, PANTS)
box(0, 16, 4, 12, 4, leg)
box(16, 48, 4, 12, 4, leg)
for (u, v) in ((0, 16), (16, 48)):
    for x in range(u, u + 16):
        for y in range(v + 12, v + 16): px[x, y] = n(BOOT)
        px[x, v + 11] = n(BOOT_D)
        px[x, v + 4] = n(PANTS_D)
    rect(u + 8, v, u + 12, v + 4, BOOT_D)                 # 신발 밑창

os.makedirs(os.path.dirname(OUT), exist_ok=True)
img.save(OUT)
img.resize((256, 256), Image.NEAREST).save(os.path.join(os.path.dirname(__file__), "..", "..", "wind_warrior_skin_x4.png"))
print("saved", OUT)
