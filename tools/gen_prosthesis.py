"""의체 집행자 의수 텍스처 (받은 영상 5:20~5:35 · 6:37~7:03 · 7:29 를 보고 원리만 따라 그림 — 상아빛 뼈 같은 판 · 검은 틈 · 마디 손가락 · 주황 소켓)
   모델 텍스처 크기는 64x32 로 선언, 이미지는 4배(256x128). 상자마다 자리(u,v)와 크기는 AutomailRender.PROS_* 와 같음"""
from PIL import Image
import random, math, os
K = 4
im = Image.new('RGBA', (64 * K, 32 * K), (0, 0, 0, 0)); px = im.load()
random.seed(11)
IV, HI, SH, GAP, DK, COIL = (178, 166, 136), (204, 194, 164), (140, 130, 104), (18, 20, 22), (38, 42, 44), (64, 70, 72)   # 상아빛 (5:35 밝은 데서 본 색)
def c(col, n=4): return tuple(max(0, min(255, v + random.randint(-n, n))) for v in col) + (255,)
def rect(x0, y0, w, h, fn):
    for y in range(int(round(y0 * K)), int(round((y0 + h) * K))):
        for x in range(int(round(x0 * K)), int(round((x0 + w) * K))):
            fx = (x / K - x0) / w; fy = (y / K - y0) / h
            px[x, y] = fn(fx, fy)
def faces(u, v, sx, sy, sz, top, bottom, side):
    """마인크래프트 상자 펼침: 윗줄 [sz 빈칸][윗면 sx][아랫면 sx], 아랫줄 [동 sz][북 sx][서 sz][남 sx] — side(fx, fy, 면 번호, 면 폭)"""
    rect(u + sz, v, sx, sz, top); rect(u + sz + sx, v, sx, sz, bottom)
    x = u
    for i, w in enumerate((sz, sx, sz, sx)):
        rect(x, v + sz, w, sy, (lambda i, w: lambda fx, fy: side(fx, fy, i, w))(i, w)); x += w
dark = lambda fx, fy: c(GAP if (fx * 7 + fy * 5) % 1 > 0.25 else DK)
# 끝면(팔꿈치 · 손목 쪽): 손목이 가늘어 드러나니 검정 대신 그늘진 판 + 테두리 (첫 촬영에서 아래서 보면 검은 격자처럼 보였음)
cap = lambda fx, fy: c(GAP, 2) if fx < 0.08 or fx > 0.92 or fy < 0.08 or fy > 0.92 else c(SH)
# 팔뚝: 면마다 판 두 장 (가운데로 살짝 휜 검은 틈) · 가장자리 그늘 · 위쪽 밝음
def fore(fx, fy, i, w):
    mid = 0.5 + 0.12 * math.sin(fy * math.pi * 1.2 + i)
    if abs(fx - mid) < 0.05: return c(GAP, 2)
    if fx < 0.07 or fx > 0.93: return c(SH)
    if fy < 0.08 or fy > 0.94: return c(GAP, 2)
    base = HI if fy < 0.3 and abs(fx - mid) > 0.12 else IV
    if abs(fx - mid) < 0.1: base = SH
    return c(base)
faces(0, 0, 4.5, 4.1, 4.5, cap, cap, fore)
# 손등·손바닥: 윗판 + 아래쪽 마디 틈
def palm(fx, fy, i, w):
    if fy > 0.8: return c(GAP, 2)
    if fx < 0.06 or fx > 0.94: return c(SH)
    return c(HI if fy < 0.35 else IV)
faces(20, 0, 4.2, 1.5, 4.2, cap, lambda fx, fy: c(IV if 0.1 < fx < 0.9 and 0.1 < fy < 0.9 else SH), palm)
# 손가락: 앞뒤면은 네 가닥 (사이 검은 틈) + 가운데 마디 틈 · 옆면은 한 가닥 · 끝(아랫면)은 네 끝
def fing(fx, fy, i, w):
    n = 4 if i in (1, 3) else 1
    k = (fx * n) % 1
    if k < 0.12 or k > 0.9: return c(GAP, 2)
    if abs(fy - 0.5) < 0.09: return c(GAP, 2)
    return c(HI if fy < 0.5 and 0.3 < k < 0.7 else IV if fy < 0.5 else SH if k < 0.25 or k > 0.75 else IV)
faces(20, 6, 4.0, 1.7, 2.9, cap, lambda fx, fy: c(GAP if (fx * 4) % 1 < 0.15 else IV), fing)
# 엄지
faces(38, 0, 0.9, 1.9, 1.3, dark, lambda fx, fy: c(IV), lambda fx, fy, i, w: c(GAP, 2) if abs(fy - 0.5) < 0.1 else c(IV if fy < 0.5 else SH))
# 소매 이음 · 손목: 검정에 나선 스프링 줄
coil = lambda fx, fy, i=0, w=1: c(COIL if (fx * 3 + fy * 2) % 1 < 0.22 else GAP, 3)
faces(0, 10, 4.8, 0.6, 4.8, coil, coil, coil)
faces(20, 12, 3.2, 0.6, 3.2, coil, coil, coil)
# 소켓: 윗면·아랫면 주황 원 (가장자리 어두운 테) · 옆면 검정
def disc(fx, fy):
    r = math.hypot(fx - 0.5, fy - 0.5)
    return c((222, 134, 40) if r < 0.3 else (168, 90, 26) if r < 0.4 else DK if r < 0.47 else GAP, 3)
faces(36, 12, 3.4, 0.5, 3.4, disc, disc, lambda fx, fy, i, w: c(DK))
out = os.path.join(os.path.dirname(__file__), '..', 'city-ability', 'src', 'main', 'resources', 'assets', 'bbc', 'textures', 'entity', 'prosthesis.png')
im.save(out); print('saved', im.size)
