"""의체 집행자 정강이 톱날 텍스처 (받은 영상 5:53.4~5:54.6 을 보고 원리만 따라 그림).
   정강이를 앞뒤로 꿰뚫은 회녹색 가이드 바 · 그 둘레를 도는 베이지색 체인 (링크마다 리벳 둘) · 체인에서 비스듬히 솟은 원뿔 톱니.
   큰 판 두 장 + 텍스처: 바(두께 0.7) 와 톱니 판(두께 0, 바 바깥으로 톱니만 보임). 체인이 도는 모양은 프레임 둘 (링크 반 칸 어긋남).
   모델 텍스처 크기는 64x32 로 선언, 이미지는 4배(256x128). 상자 자리·크기는 AutomailRender.SAW_* 와 같음"""
from PIL import Image
import math, random, os, sys

K = 4
im = Image.new('RGBA', (64 * K, 32 * K), (0, 0, 0, 0)); px = im.load()
random.seed(5)
BAR, BAR_HI, BAR_DK = (122, 142, 130), (168, 186, 174), (46, 54, 50)    # 회녹색 바 (게임 조명에서 어둡게 묻혀 밝힘)
CH, CH_HI, CH_DK, RIV = (206, 192, 140), (232, 222, 180), (96, 88, 58), (132, 120, 80)   # 베이지 체인 · 리벳
TO, TO_SH, TO_DK = (236, 222, 160), (176, 160, 104), (92, 84, 52)        # 톱니 (영상: 누르스름한 원뿔)
def c(col, n=3): return tuple(max(0, min(255, v + random.randint(-n, n))) for v in col) + (255,)

# ── 크기 (AutomailRender 와 같음, 단위 = 모델 픽셀) ──
BX, BY, BZ = 1.0, 6.6, 8.8          # 바: x 두께 · y 길이(무릎→발끝 아래) · z 폭(정강이 4 + 앞뒤 2.4) — 첫 촬영에서 바가 다리에 묻혀 안 보여 키움
TY, TZ = 9.0, 13.4                  # 톱니 판: y · z (두께 0) — 바 둘레 밖으로 2.1~2.3칸
LINK = 1.6                          # 체인 링크 길이
BAND = 1.2                          # 체인 띠 폭
R_BOT, R_TOP = 2.0, 1.2             # 바 아래(코) · 위 모서리 둥글기


def path(x0, y0, x1, y1):
    """둥근 바 둘레 (앞 모서리 위 → 아래 → 코 → 뒤 모서리 위) — 점 · 바깥 방향 · 진행 방향 · 누적 길이"""
    pts = []
    def arc(cx, cy, r, a0, a1, n=24):
        for i in range(n + 1):
            a = a0 + (a1 - a0) * i / n
            pts.append((cx + r * math.cos(a), cy + r * math.sin(a), math.cos(a), math.sin(a)))
    arc(x0 + R_TOP, y0 + R_TOP, R_TOP, -math.pi / 2 - 0.0001, -math.pi)                       # 앞 위 모서리
    for i in range(1, 30): t = i / 30; pts.append((x0, y0 + R_TOP + (y1 - R_BOT - y0 - R_TOP) * t, -1, 0))
    arc(x0 + R_BOT, y1 - R_BOT, R_BOT, math.pi, math.pi / 2)                                   # 앞 아래 (코)
    for i in range(1, 30): t = i / 30; pts.append((x0 + R_BOT + (x1 - x0 - 2 * R_BOT) * t, y1, 0, 1))
    arc(x1 - R_BOT, y1 - R_BOT, R_BOT, math.pi / 2, 0)                                         # 뒤 아래
    for i in range(1, 30): t = i / 30; pts.append((x1, y1 - R_BOT - (y1 - R_BOT - y0 - R_TOP) * t, 1, 0))
    arc(x1 - R_TOP, y0 + R_TOP, R_TOP, 0, -math.pi / 2 + 0.0001)                               # 뒤 위 모서리
    out, s = [], 0.0
    for i, (x, y, nx, ny) in enumerate(pts):
        if i: s += math.hypot(x - pts[i - 1][0], y - pts[i - 1][1])
        tx, ty = -ny, nx   # 진행 방향 (앞 모서리에선 아래로)
        out.append((x, y, nx, ny, tx, ty, s))
    return out


def inside_rr(x, y, x0, y0, x1, y1):
    """둥근 사각형 안인가 · 가장자리까지 거리"""
    def corner(cx, cy, r): return r - math.hypot(x - cx, y - cy)
    if x < x0 or x > x1 or y < y0 or y > y1: return -1
    if x < x0 + R_TOP and y < y0 + R_TOP: return corner(x0 + R_TOP, y0 + R_TOP, R_TOP)
    if x > x1 - R_TOP and y < y0 + R_TOP: return corner(x1 - R_TOP, y0 + R_TOP, R_TOP)
    if x < x0 + R_BOT and y > y1 - R_BOT: return corner(x0 + R_BOT, y1 - R_BOT, R_BOT)
    if x > x1 - R_BOT and y > y1 - R_BOT: return corner(x1 - R_BOT, y1 - R_BOT, R_BOT)
    return min(x - x0, x1 - x, y - y0, y1 - y)


def chain_px(s, d, phase):
    """체인 띠 안의 한 점: s = 둘레 따라 거리 · d = 가장자리에서 안쪽 거리 (0~BAND)"""
    q = ((s + phase * LINK * 0.5) % LINK) / LINK
    if d < 0.12 or d > BAND - 0.12: return c(CH_DK, 2)                    # 띠 윤곽
    if q < 0.07 or q > 0.93: return c(CH_DK, 2)                           # 링크 이음
    if abs(q - 0.5) < 0.05: return c(CH_DK, 2)
    for rq in (0.26, 0.74):                                               # 리벳 둘
        if math.hypot((q - rq) * LINK, d - BAND * 0.5) < 0.17: return c(RIV if math.hypot((q - rq) * LINK - 0.05, d - BAND * 0.5 + 0.05) > 0.08 else CH_HI, 2)
    return c(CH_HI if d < 0.32 else CH)


def rect(u, v, w, h, fn):
    for y in range(int(round(v * K)), int(round((v + h) * K))):
        for x in range(int(round(u * K)), int(round((u + w) * K))):
            fx, fy = (x + 0.5) / K - u, (y + 0.5) / K - v
            col = fn(fx, fy)
            if col is not None: px[x, y] = col


def bar(u, v, phase):
    """바 상자 펼침: 윗줄 [sz][위 sx][아래 sx], 아랫줄 [옆 sz][앞 sx][옆 sz][뒤 sx]"""
    P = path(0, 0, BZ, BY)
    def side(fx, fy):
        d = inside_rr(fx, fy, 0, 0, BZ, BY)
        if d < 0: return None                                             # 둥근 코 바깥은 비움
        if d < BAND:
            best = min(P, key=lambda p: (p[0] - fx) ** 2 + (p[1] - fy) ** 2)
            return chain_px(best[6], d, phase)
        if d < BAND + 0.18: return c(BAR_DK, 2)                           # 체인과 바 사이 검은 선
        if d < BAND + 0.45: return c(BAR_HI)                              # 바 가장자리 빛
        return c(BAR, 4)
    def narrow(fx, fy, along):   # 앞 · 뒤 · 아래 좁은 면: 체인 링크를 정면으로
        s = along(fx, fy); q = ((s + phase * LINK * 0.5) % LINK) / LINK
        if q < 0.08 or q > 0.92: return c(CH_DK, 2)
        if abs(fx - BX / 2) < 0.12 and abs(q - 0.5) < 0.18: return c(RIV, 2)
        return c(CH_HI if q < 0.3 else CH)
    rect(u + BZ, v, BX, BZ, lambda fx, fy: narrow(fx, fy, lambda a, b: b))        # 위
    rect(u + BZ + BX, v, BX, BZ, lambda fx, fy: narrow(fx, fy, lambda a, b: b))   # 아래 (코)
    rect(u, v + BZ, BZ, BY, side)
    rect(u + BZ, v + BZ, BX, BY, lambda fx, fy: narrow(fx, fy, lambda a, b: b))   # 앞
    rect(u + BZ + BX, v + BZ, BZ, BY, side)
    rect(u + 2 * BZ + BX, v + BZ, BX, BY, lambda fx, fy: narrow(fx, fy, lambda a, b: b))


def teeth(u, v, phase):
    """톱니 판 펼침 (두께 0): 옆면 둘만 [sz][sz] — 바 둘레 밖으로 솟은 원뿔 톱니만 그리고 나머지는 비움"""
    ox, oy = (TZ - BZ) / 2, 0.3                       # 바가 판 안에서 놓인 자리
    P = path(ox, oy, ox + BZ, oy + BY)
    L = P[-1][6]
    tris = []
    s = (phase * 0.75 + 0.35) * LINK
    while s < L - 0.3:
        p = min(P, key=lambda q: abs(q[6] - s))
        x, y, nx, ny, tx, ty, _ = p
        if not (y < oy + 0.9):                        # 무릎 쪽 위 모서리엔 톱니 없음 (다리 속)
            b0 = (x - tx * 0.55 - nx * 0.3, y - ty * 0.55 - ny * 0.3)
            b1 = (x + tx * 0.55 - nx * 0.3, y + ty * 0.55 - ny * 0.3)
            tip = (x + nx * 2.1 + tx * 0.7, y + ny * 2.1 + ty * 0.7)      # 체인 도는 쪽으로 기움 (영상: 체인 폭보다 길게)
            tris.append((b0, b1, tip))
        s += LINK * 1.5   # 첫 촬영에서 촘촘하면 털처럼 보여 띄엄띄엄
    def tri_hit(fx, fy):
        for b0, b1, tp in tris:
            def sgn(a, b, cc): return (a[0] - cc[0]) * (b[1] - cc[1]) - (b[0] - cc[0]) * (a[1] - cc[1])
            pt = (fx, fy)
            d1, d2, d3 = sgn(pt, b0, b1), sgn(pt, b1, tp), sgn(pt, tp, b0)
            if (d1 < 0 or d2 < 0 or d3 < 0) and (d1 > 0 or d2 > 0 or d3 > 0): continue
            # 원뿔처럼: 가운데 줄은 밝게, 한쪽은 그늘
            mx, my = (b0[0] + b1[0]) / 2, (b0[1] + b1[1]) / 2
            ax, ay = tp[0] - mx, tp[1] - my; al = math.hypot(ax, ay)
            side = ((fx - mx) * -ay + (fy - my) * ax) / al
            edge = min(abs(d1), abs(d2), abs(d3)) / al
            if edge < 0.06: return c(TO_DK, 2)
            return c(TO if side > -0.02 else TO_SH)
        return None
    def face(fx, fy):
        if inside_rr(fx, fy, ox, oy, ox + BZ, oy + BY) > 0.2: return None   # 바 안쪽은 비움 (바가 가림)
        return tri_hit(fx, fy)
    rect(u, v + TZ, TZ, TY, face)
    rect(u + TZ, v + TZ, TZ, TY, face)


# 자리 (64x32 단위, 정수만): 바 A (0,0) · 바 B (0,16) (높이 15.4) · 톱니 A (20,0) — 옆면이 v 13.4~22.4 · 톱니 B (20,9) — 옆면이 v 22.4~31.4
bar(0, 0, 0); bar(0, 16, 1)
teeth(20, 0, 0)
teeth(20, 9, 1)
out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), '..', 'city-ability', 'src', 'main', 'resources', 'assets', 'bbc', 'textures', 'entity', 'leg_saw.png')
im.save(out)
print(out, im.size)
