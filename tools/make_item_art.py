#!/usr/bin/env python3
"""공용 아이템 도트 (16x16): 강화 재료 · 소모품 · 유물 · 임플란트 + 부엉이 공방 블록.
모든 그림은 이 스크립트의 도형 명령으로 새로 그린 오리지널. 실행하면 텍스처 · 아이템 모델 · 블록 모델을 씀.
  python3 tools/make_item_art.py [--preview out.png]
"""
import json, math, os, sys
from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), '..', 'city-ability', 'src', 'main', 'resources', 'assets', 'bbc')
TEX = os.path.join(ROOT, 'textures', 'item')
BTEX = os.path.join(ROOT, 'textures', 'block')
MOD = os.path.join(ROOT, 'models', 'item')
BMOD = os.path.join(ROOT, 'models', 'block')
BST = os.path.join(ROOT, 'blockstates')


def hx(c):
    c = c.lstrip('#')
    return (int(c[0:2], 16), int(c[2:4], 16), int(c[4:6], 16), 255)


def shade(c, k):
    r, g, b, a = c
    if k >= 0:
        return (int(r + (255 - r) * k), int(g + (255 - g) * k), int(b + (255 - b) * k), a)
    return (int(r * (1 + k)), int(g * (1 + k)), int(b * (1 + k)), a)


class S:
    """16x16 캔버스 + 도형 (픽셀 단위)"""
    def __init__(self, n=16):
        self.n = n
        self.px = [[None] * n for _ in range(n)]

    def set(self, x, y, c):
        if 0 <= x < self.n and 0 <= y < self.n and c is not None:
            self.px[y][x] = c

    def get(self, x, y):
        return self.px[y][x] if 0 <= x < self.n and 0 <= y < self.n else None

    def rect(self, x0, y0, x1, y1, c):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.set(x, y, c)

    def disc(self, cx, cy, r, c):
        for y in range(self.n):
            for x in range(self.n):
                if (x - cx) ** 2 + (y - cy) ** 2 <= r * r + 0.3:
                    self.set(x, y, c)

    def ring(self, cx, cy, r, c, w=1.0):
        for y in range(self.n):
            for x in range(self.n):
                d = math.hypot(x - cx, y - cy)
                if r - w / 2 - 0.25 <= d <= r + w / 2 + 0.05:
                    self.set(x, y, c)

    def line(self, x0, y0, x1, y1, c):
        n = int(max(abs(x1 - x0), abs(y1 - y0))) + 1
        for i in range(n):
            t = i / max(1, n - 1)
            self.set(round(x0 + (x1 - x0) * t), round(y0 + (y1 - y0) * t), c)

    def poly(self, pts, c):
        for y in range(self.n):
            for x in range(self.n):
                px, py = x + 0.5, y + 0.5
                inside = False
                j = len(pts) - 1
                for i in range(len(pts)):
                    xi, yi = pts[i]; xj, yj = pts[j]
                    if (yi > py) != (yj > py) and px < (xj - xi) * (py - yi) / (yj - yi + 1e-9) + xi:
                        inside = not inside
                    j = i
                if inside:
                    self.set(x, y, c)

    def grid(self, rows, pal, ox=0, oy=0):
        for y, row in enumerate(rows):
            for x, ch in enumerate(row):
                if ch in pal:
                    self.set(ox + x, oy + y, pal[ch])

    def light(self, k=0.25):
        """위 · 왼쪽 가장자리를 밝게, 아래 · 오른쪽을 어둡게 (마크식 입체감)"""
        src = [row[:] for row in self.px]
        for y in range(self.n):
            for x in range(self.n):
                c = src[y][x]
                if c is None:
                    continue
                up = src[y - 1][x] if y > 0 else None
                lf = src[y][x - 1] if x > 0 else None
                dn = src[y + 1][x] if y < self.n - 1 else None
                rt = src[y][x + 1] if x < self.n - 1 else None
                if up is None or lf is None:
                    self.px[y][x] = shade(c, k)
                elif dn is None or rt is None:
                    self.px[y][x] = shade(c, -k)

    def outline(self, c=(24, 20, 28, 255)):
        src = [row[:] for row in self.px]
        for y in range(self.n):
            for x in range(self.n):
                if src[y][x] is not None:
                    continue
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    xx, yy = x + dx, y + dy
                    if 0 <= xx < self.n and 0 <= yy < self.n and src[yy][xx] is not None:
                        self.px[y][x] = c
                        break

    def img(self):
        im = Image.new('RGBA', (self.n, self.n), (0, 0, 0, 0))
        for y in range(self.n):
            for x in range(self.n):
                if self.px[y][x]:
                    im.putpixel((x, y), self.px[y][x])
        return im


def fin(s, light=0.22, ol=True):
    s.light(light)
    if ol:
        s.outline()
    return s


# ── 팔레트 ──
WHITE = hx('f2f0ea'); GRAY = hx('9a9aa6'); DGRAY = hx('5a5a66'); STEEL = hx('b8c4cc'); DSTEEL = hx('6f7c86')
GOLD = hx('e8b84a'); DGOLD = hx('a8742a'); RED = hx('c8323c'); DRED = hx('7a1820'); PINK = hx('ff8a9a')
BLUE = hx('4a8ae8'); CYAN = hx('6ae0f0'); GREEN = hx('5ac85a'); DGREEN = hx('2a7a3a'); PURPLE = hx('9a5ad8')
ORANGE = hx('f08a3a'); BROWN = hx('8a5a34'); DBROWN = hx('5a3a20'); CREAM = hx('efe0b8'); BLACK = hx('2a2430')
AMBER = hx('ffc86a'); TEAL = hx('3ab8a8'); SKIN = hx('d8a080'); PAPER = hx('e8dcc0')

ART = {}


def art(name):
    def deco(fn):
        ART[name] = fn
        return fn
    return deco


# ═════════ 강화 재료 ═════════
@art('enhance_shard')
def _():
    s = S(); s.poly([(5, 13), (3, 8), (7, 3), (10, 6), (9, 12)], hx('8ab8d8')); s.line(6, 5, 5, 10, hx('d8f0ff'))
    s.poly([(10, 14), (10, 10), (13, 9), (13, 13)], hx('6a98c0')); return fin(s)


@art('enhance_stone')
def _():
    s = S(); s.poly([(3, 9), (6, 3), (11, 3), (14, 8), (11, 14), (5, 14)], hx('4a7ad8'))
    s.poly([(6, 5), (10, 5), (12, 8), (9, 11), (6, 9)], hx('7ab0ff')); s.line(7, 6, 8, 6, WHITE); return fin(s)


@art('refined_stone')
def _():
    s = S(); s.poly([(8, 1), (14, 7), (8, 15), (2, 7)], hx('b04ae8')); s.poly([(8, 3), (12, 7), (8, 12), (4, 7)], hx('e08aff'))
    s.line(6, 6, 8, 4, WHITE); s.set(12, 2, WHITE); s.set(13, 3, AMBER); return fin(s)


@art('relic_shard')
def _():
    s = S(); s.poly([(4, 14), (2, 9), (6, 2), (12, 4), (13, 11), (9, 14)], DGOLD); s.poly([(5, 11), (5, 7), (8, 4), (11, 6), (10, 11)], GOLD)
    s.line(7, 6, 9, 9, hx('fff0a0')); s.set(8, 8, RED); return fin(s)


@art('circuit_board')
def _():
    s = S(); s.rect(2, 3, 13, 12, hx('2a8a4a'))
    for x, y in ((4, 5), (8, 5), (11, 8), (5, 10)): s.set(x, y, GOLD)
    s.line(4, 5, 8, 5, hx('8ae0a0')); s.line(8, 5, 11, 8, hx('8ae0a0')); s.line(5, 10, 11, 8, hx('8ae0a0'))
    s.rect(6, 7, 8, 9, BLACK); return fin(s)


@art('wind_essence')
def _():
    s = S(); s.disc(8, 8, 5.2, hx('bfe8f0'))
    for i in range(18):
        a = i * 0.55; r = 1 + i * 0.25
        s.set(round(8 + math.cos(a) * r), round(8 + math.sin(a) * r), WHITE)
    s.disc(8, 8, 1.2, hx('5ab8d0')); return fin(s, 0.15)


# ═════════ 소모품 ═════════
@art('bandage')
def _():
    s = S(); s.poly([(2, 10), (10, 2), (14, 6), (6, 14)], CREAM); s.rect(6, 6, 9, 9, hx('d8c8a0'))
    s.line(4, 9, 9, 4, hx('fffaf0')); s.set(7, 7, RED); s.set(8, 7, RED); s.set(7, 8, RED); s.set(8, 8, RED); return fin(s)


@art('syringe')
def _():
    s = S(); s.poly([(3, 11), (10, 4), (12, 6), (5, 13)], hx('dfeaf0')); s.poly([(4, 11), (9, 6), (11, 7), (6, 12)], hx('e84a5a'))
    s.line(11, 4, 13, 2, DSTEEL); s.line(12, 5, 14, 3, DSTEEL); s.line(3, 13, 1, 15, GRAY); s.rect(10, 2, 11, 3, DSTEEL); return fin(s)


def bottle(liquid, cork=BROWN, glow=None):
    s = S(); s.rect(6, 1, 9, 3, cork); s.rect(6, 4, 9, 5, hx('cfe8f0'))
    s.disc(7.5, 10, 4.6, hx('cfe8f0')); s.disc(7.5, 10.6, 3.6, liquid); s.set(5, 8, WHITE); s.set(5, 9, WHITE)
    if glow: s.set(8, 11, glow); s.set(9, 12, glow)
    return fin(s)


@art('stamina_ampoule')
def _():
    s = S(); s.rect(6, 2, 9, 13, hx('cfe8f0')); s.rect(7, 5, 8, 12, hx('f0d04a')); s.rect(6, 1, 9, 1, DSTEEL)
    s.line(5, 7, 5, 9, WHITE); s.set(7, 3, WHITE); return fin(s)


@art('awaken_serum')
def _():
    s = S(); s.poly([(7, 1), (9, 1), (9, 4), (12, 8), (12, 14), (4, 14), (4, 8), (7, 4)], hx('cfe8f0'))
    s.poly([(5, 9), (11, 9), (11, 13), (5, 13)], hx('ff4a7a')); s.set(7, 10, AMBER); s.set(9, 12, AMBER); s.rect(7, 0, 9, 1, BLACK); return fin(s)


@art('potion_might')
def _(): return bottle(hx('e04a2a'), glow=AMBER)


@art('potion_iron')
def _(): return bottle(hx('8a9aaa'), glow=WHITE)


@art('potion_gale')
def _(): return bottle(hx('5ae0c0'), glow=WHITE)


@art('detox')
def _():
    s = bottle(hx('7ad84a'), cork=WHITE)
    s.set(7, 10, WHITE); s.set(8, 10, WHITE); s.set(7, 9, WHITE); s.set(7, 11, WHITE); return s


# ═════════ 유물 ═════════
@art('relic_pocket_watch')
def _():
    s = S(); s.ring(8, 2, 1.3, DGOLD); s.disc(8, 9, 5.4, GOLD); s.disc(8, 9, 4.2, CREAM)
    s.line(8, 9, 8, 6, BLACK); s.line(8, 9, 10, 10, BLACK); s.line(5, 6, 11, 12, hx('a09080')); s.line(6, 12, 9, 7, hx('a09080')); return fin(s)


@art('relic_red_thread')
def _():
    s = S(); s.disc(8, 8, 5.4, RED); s.disc(8, 8, 2.3, DRED)
    for i in range(3): s.line(4 + i * 2, 4, 12 - i, 12, hx('f06070'))
    s.disc(8, 8, 1.1, BROWN); s.line(12, 12, 15, 15, RED); return fin(s)


@art('relic_silver_cross')
def _():
    s = S(); s.rect(7, 1, 9, 14, hx('dfe6ee')); s.rect(3, 5, 13, 7, hx('dfe6ee')); s.rect(7, 5, 9, 7, hx('aac0d0'))
    s.set(8, 6, hx('6ac0ff')); return fin(s, 0.3)


@art('relic_witch_lamp')
def _():
    s = S(); s.ring(8, 2.5, 1.6, DGRAY); s.rect(4, 4, 12, 5, BLACK); s.rect(5, 6, 11, 12, hx('3a2a40'))
    s.rect(6, 7, 10, 11, AMBER); s.rect(7, 8, 9, 10, hx('fff0b0')); s.rect(4, 13, 12, 14, BLACK); return fin(s)


@art('relic_alchemy_ring')
def _():
    s = S(); s.ring(8, 9, 4.3, GOLD, 1.8); s.poly([(8, 1), (11, 4), (8, 7), (5, 4)], hx('e03a4a'))
    s.line(7, 3, 8, 2, PINK); return fin(s)


@art('relic_fang_necklace')
def _():
    s = S()
    for i in range(12):
        a = math.pi * (0.1 + 0.8 * i / 11)
        s.set(round(8 - math.cos(a) * 6), round(2 + math.sin(a) * 6), BROWN)
    s.poly([(6, 8), (10, 8), (8, 15)], CREAM); s.poly([(3, 6), (5, 6), (4, 10)], CREAM); s.poly([(11, 6), (13, 6), (12, 10)], CREAM)
    return fin(s)


@art('relic_old_telegram')
def _():
    s = S(); s.poly([(2, 3), (14, 2), (14, 13), (2, 14)], PAPER)
    for y in (5, 7, 9, 11): s.line(4, y, 12 if y != 11 else 8, y, hx('8a7a60'))
    s.disc(11, 11, 1.5, RED); s.line(2, 3, 5, 5, hx('c8b890')); return fin(s)


@art('relic_grail_shard')
def _():
    s = S(); s.poly([(2, 3), (14, 3), (12, 8), (9, 9), (7, 9), (4, 8)], GOLD); s.rect(7, 9, 9, 12, DGOLD); s.rect(4, 13, 12, 14, GOLD)
    s.poly([(10, 3), (14, 3), (12, 6)], (0, 0, 0, 0)); s.rect(4, 4, 9, 5, hx('c8323c')); s.line(4, 4, 6, 4, hx('ff7a8a'))
    s.px = [[None if (c and c[3] == 0) else c for c in row] for row in s.px]; return fin(s, 0.3)


@art('relic_swordsman_band')
def _():
    s = S(); B = hx('d8d8e0'); D = hx('8a8a9a')
    for i in range(40):
        a = i / 40 * 2 * math.pi
        x = 7 + math.cos(a) * 5.5; y = 6 + math.sin(a) * 3
        s.set(round(x), round(y), B if math.sin(a) > -0.2 else D)
        s.set(round(x), round(y) + 1, B if math.sin(a) > -0.2 else D)
    s.rect(11, 8, 12, 9, hx('c8323c'))
    s.line(12, 9, 15, 14, B); s.line(11, 10, 12, 15, B); s.set(14, 14, D); s.set(12, 15, D)
    return fin(s)


@art('relic_owl_feather')
def _():
    s = S(); s.poly([(13, 1), (15, 3), (8, 11), (4, 13), (3, 12), (5, 8)], hx('b8986a')); s.line(13, 2, 3, 14, hx('5a4030'))
    for i in range(3): s.line(6 + i * 2, 9 - i * 2, 8 + i * 2, 11 - i * 2, hx('e8d0a0'))
    s.line(3, 14, 1, 15, hx('5a4030')); return fin(s)


@art('relic_black_sun')
def _():
    s = S()
    for i in range(8):
        a = i * math.pi / 4
        s.line(8 + math.cos(a) * 4, 8 + math.sin(a) * 4, 8 + math.cos(a) * 7, 8 + math.sin(a) * 7, hx('6a1a2a'))
    s.disc(8, 8, 4.4, BLACK); s.ring(8, 8, 3.6, hx('c8323c'), 0.8); s.set(7, 7, hx('ff6a6a')); return fin(s, 0.15)


@art('relic_circuit_crystal')
def _():
    s = S(); s.poly([(8, 1), (12, 6), (8, 15), (4, 6)], hx('3ab0e0')); s.poly([(8, 3), (10, 6), (8, 12), (6, 6)], hx('9af0ff'))
    s.line(4, 6, 12, 6, hx('1a6a9a')); s.set(1, 9, GOLD); s.line(2, 9, 5, 9, GOLD); s.line(11, 10, 14, 10, GOLD); s.set(14, 11, GOLD); return fin(s)


@art('relic_wind_horn')
def _():
    s = S()
    pts = [(3, 14), (2, 10), (4, 6), (8, 3), (13, 1), (11, 4), (8, 8), (7, 12)]
    s.poly(pts, hx('dfe8ee'))
    for i, (a, b) in enumerate(((3, 11), (5, 7), (8, 5))): s.line(a, b, a + 3, b + 2, hx('8aa0b0'))
    s.line(12, 2, 9, 5, WHITE); s.set(14, 5, CYAN); s.set(13, 7, CYAN); return fin(s, 0.3)


# ═════════ 임플란트 ═════════
def chip(base, accent, shape):
    s = S(); shape(s, base, accent); return fin(s)


@art('implant_muscle_fiber')
def _():
    s = S(); s.poly([(2, 12), (6, 3), (10, 3), (14, 12), (10, 14), (6, 14)], hx('c84a5a'))
    for x in (5, 8, 11): s.line(x, 4 if x == 8 else 6, x, 13, hx('f08a9a'))
    s.rect(6, 1, 10, 2, STEEL); s.rect(6, 14, 10, 15, STEEL); return fin(s)


@art('implant_mono_blade')
def _():
    s = S(); s.poly([(3, 14), (12, 2), (14, 3), (5, 15)], hx('dff4ff')); s.line(4, 14, 13, 3, CYAN)
    s.rect(1, 11, 5, 15, DSTEEL); s.rect(2, 12, 4, 14, STEEL); return fin(s, 0.3)


@art('implant_piston_arm')
def _():
    s = S(); s.rect(2, 5, 8, 11, DSTEEL); s.rect(3, 6, 7, 10, STEEL); s.rect(9, 7, 11, 9, hx('d8d8d8')); s.rect(12, 4, 14, 12, ORANGE)
    s.rect(4, 7, 6, 9, BLACK); s.set(5, 8, ORANGE); return fin(s)


@art('implant_achilles')
def _():
    s = S()
    for i in range(5): s.line(4, 3 + i * 2, 12, 4 + i * 2, STEEL); s.line(12, 4 + i * 2, 4, 5 + i * 2, DSTEEL)
    s.rect(3, 1, 13, 2, GOLD); s.rect(3, 14, 13, 15, GOLD); return fin(s)


@art('implant_shock_absorber')
def _():
    s = S(); s.rect(6, 1, 10, 5, DSTEEL); s.rect(5, 6, 11, 10, hx('e0a030')); s.rect(6, 11, 10, 15, DSTEEL)
    for y in (7, 9): s.line(5, y, 11, y, hx('9a6a1a'))
    s.rect(7, 2, 9, 4, STEEL); return fin(s)


@art('implant_dash_spring')
def _():
    s = S()
    for i in range(6):
        y = 2 + i * 2
        s.line(3, y, 13, y + 1, hx('7ad0ff')); s.set(3, y + 1, hx('3a8ab8')); s.set(13, y, hx('3a8ab8'))
    s.poly([(10, 0), (15, 0), (15, 5)], WHITE); return fin(s)


@art('implant_weak_scanner')
def _():
    s = S(); s.disc(8, 8, 6, DSTEEL); s.disc(8, 8, 4.4, BLACK); s.ring(8, 8, 3, hx('ff4a4a'), 0.7)
    s.line(8, 3, 8, 13, hx('ff4a4a')); s.line(3, 8, 13, 8, hx('ff4a4a')); s.set(8, 8, WHITE); return fin(s, 0.15)


@art('implant_thermal_eye')
def _():
    s = S(); s.poly([(1, 8), (5, 4), (11, 4), (15, 8), (11, 12), (5, 12)], hx('2a2430'))
    s.disc(8, 8, 3.4, hx('e04a2a')); s.disc(8, 8, 2.2, ORANGE); s.disc(8, 8, 1, hx('fff07a')); return fin(s, 0.1)


@art('implant_reflex_nerve')
def _():
    s = S(); s.rect(3, 3, 12, 12, hx('3a3a5a')); s.rect(5, 5, 10, 10, hx('6a5ad8'))
    for x in (4, 7, 10): s.line(x, 0, x, 2, GOLD); s.line(x + 1, 13, x + 1, 15, GOLD)
    s.line(5, 9, 7, 6, hx('d0c8ff')); s.line(7, 6, 10, 8, hx('d0c8ff')); return fin(s)


@art('implant_sub_heart')
def _():
    s = S(); s.disc(5.5, 6, 3.2, hx('c8323c')); s.disc(10.5, 6, 3.2, hx('c8323c')); s.poly([(2, 7), (14, 7), (8, 14)], hx('c8323c'))
    s.rect(6, 2, 10, 3, STEEL); s.line(6, 9, 10, 9, hx('ff8a9a')); s.set(4, 5, PINK); return fin(s)


@art('implant_adrenaline')
def _():
    s = S(); s.rect(5, 2, 11, 14, STEEL); s.rect(6, 4, 10, 12, hx('ffde3a')); s.rect(7, 0, 9, 1, DSTEEL)
    s.line(6, 8, 7, 8, RED); s.line(8, 6, 8, 10, RED); s.line(9, 8, 10, 8, RED); return fin(s)


@art('implant_cooler')
def _():
    s = S(); s.disc(8, 8, 6, DSTEEL); s.disc(8, 8, 4.6, hx('3a7ab8'))
    for i in range(4):
        a = i * math.pi / 2 + 0.4
        s.line(8, 8, 8 + math.cos(a) * 4.4, 8 + math.sin(a) * 4.4, hx('bfefff'))
    s.disc(8, 8, 1, WHITE); return fin(s, 0.15)


@art('implant_reflex_web')
def _():
    s = S()
    for i in range(6):
        a = i * math.pi / 3
        s.line(8, 8, 8 + math.cos(a) * 6.5, 8 + math.sin(a) * 6.5, hx('9a8aff'))
    s.ring(8, 8, 3, hx('6a5ad8'), 0.8); s.ring(8, 8, 5.6, hx('6a5ad8'), 0.8); s.disc(8, 8, 1.2, WHITE); return fin(s, 0.1)


@art('implant_steel_spine')
def _():
    s = S()
    for i in range(5):
        y = 1 + i * 3
        s.rect(5, y, 11, y + 1, STEEL); s.set(4, y, DSTEEL); s.set(12, y, DSTEEL)
    s.line(8, 0, 8, 15, DSTEEL); return fin(s)


@art('implant_overclock')
def _():
    s = S(); s.rect(3, 3, 12, 12, hx('3a2430'))
    for x in (5, 8, 11): s.line(x - 1, 0, x - 1, 2, GOLD); s.line(x - 1, 13, x - 1, 15, GOLD); s.line(0, x - 1, 2, x - 1, GOLD); s.line(13, x - 1, 15, x - 1, GOLD)
    s.poly([(9, 4), (5, 9), (8, 9), (6, 12), (11, 7), (8, 7)], hx('ff6a3a')); return fin(s)


# ═════════ 유물 2차 (기획 계열 유물) ═════════
@art('relic_ignite_glove')
def _():
    s = S(); s.poly([(3, 15), (3, 8), (4, 4), (6, 4), (6, 7), (7, 3), (9, 3), (9, 7), (10, 4), (12, 5), (12, 9), (13, 11), (11, 15)], WHITE)
    s.ring(8, 11, 2.2, hx('c8323c'), 0.8); s.set(8, 11, RED); s.line(8, 9, 8, 13, RED); s.line(6, 11, 10, 11, RED)
    s.set(13, 2, ORANGE); s.set(14, 3, AMBER); s.set(12, 1, AMBER); return fin(s)


@art('relic_state_watch')
def _():
    s = S(); s.ring(8, 2, 1.3, hx('c8ccd4')); s.disc(8, 9, 5.4, hx('c8ccd4')); s.disc(8, 9, 4.2, hx('e8ecf0'))
    s.poly([(8, 6), (10, 9), (8, 12), (6, 9)], hx('7a8a9a')); s.line(8, 9, 10, 7, BLACK); s.set(8, 9, RED); return fin(s, 0.3)


@art('relic_ripple_muffler')
def _():
    s = S(); Y = hx('e8c84a'); D = hx('a8842a')
    for i in range(40):
        t = i / 40 * 2 * math.pi
        x = 8 + math.cos(t) * 5.5; y = 5 + math.sin(t) * 2.5
        c = Y if math.sin(t) > -0.3 else D
        s.set(round(x), round(y), c); s.set(round(x), round(y) + 1, c)
    s.poly([(4, 7), (7, 7), (6, 15), (3, 14)], Y); s.poly([(7, 7), (10, 8), (10, 14), (7, 13)], D)
    for y in (10, 13): s.line(3, y, 6, y, D)
    return fin(s)


@art('relic_breath_mask')
def _():
    s = S(); s.poly([(2, 5), (14, 5), (13, 11), (8, 14), (3, 11)], hx('6a6a7a'))
    s.rect(4, 6, 6, 7, CYAN); s.rect(10, 6, 12, 7, CYAN)
    s.disc(8, 11, 2, DGRAY); s.set(8, 11, BLACK); s.set(7, 10, GRAY); s.line(1, 5, 0, 3, BROWN); s.line(15, 5, 15, 3, BROWN); return fin(s)


@art('relic_whirl_wire')
def _():
    s = S()
    for i in range(48):
        a = i * 0.42; r = 0.8 + i * 0.12
        s.set(round(8 + math.cos(a) * r), round(8 + math.sin(a) * r), hx('d0dce4'))
    s.rect(12, 12, 14, 14, DSTEEL); s.set(13, 13, GOLD); return fin(s, 0.1)


@art('relic_black_keys')
def _():
    s = S()
    for k, x in enumerate((4, 8, 12)):
        s.line(x, 1, x, 10, hx('2a2a34')); s.set(x, 0, hx('5a5a6a'))
        s.line(x - 1, 11, x + 1, 11, hx('8a8a9a')); s.line(x, 12, x, 14, hx('8a8a9a'))
    s.line(3, 13, 13, 13, hx('c8323c')); return fin(s, 0.2)


@art('relic_red_shroud')
def _():
    s = S(); s.poly([(3, 2), (13, 2), (14, 14), (10, 12), (7, 15), (2, 13)], hx('a8202a'))
    s.line(5, 4, 4, 12, hx('e04a5a')); s.line(9, 3, 8, 12, hx('7a1018')); s.line(12, 4, 12, 11, hx('e04a5a'))
    s.rect(7, 5, 8, 6, GOLD); return fin(s)


@art('relic_baptism_rosary')
def _():
    s = S()
    for i in range(18):
        a = i / 18 * 2 * math.pi
        s.set(round(8 + math.cos(a) * 5), round(6 + math.sin(a) * 4.5), hx('c8b890') if i % 3 else hx('8a6a4a'))
    s.line(8, 10, 8, 12, hx('c8b890'))
    s.rect(7, 12, 9, 15, hx('dfe6ee')); s.rect(6, 13, 10, 13, hx('dfe6ee')); return fin(s, 0.2)


@art('relic_mana_gem')
def _():
    s = S(); s.poly([(4, 5), (7, 2), (10, 2), (13, 5), (8, 14)], hx('3a6ae8')); s.poly([(6, 5), (8, 3), (11, 5), (8, 11)], hx('7ab0ff'))
    s.line(4, 5, 13, 5, hx('2a4ab8')); s.set(7, 4, WHITE); s.set(13, 1, CYAN); s.set(2, 9, CYAN); return fin(s, 0.25)


@art('relic_mercury_veil')
def _():
    s = S(); s.disc(8, 9, 5.2, hx('b8bcc8')); s.disc(6, 7, 1.8, hx('e8ecf4')); s.disc(10, 11, 1.2, hx('8a8e9a'))
    s.poly([(8, 1), (10, 4), (6, 4)], hx('b8bcc8')); s.set(5, 6, WHITE); return fin(s, 0.15)


@art('relic_dragon_glove')
def _():
    s = S(); s.poly([(3, 15), (3, 8), (4, 4), (6, 4), (6, 7), (7, 3), (9, 3), (9, 7), (10, 4), (12, 5), (12, 9), (13, 11), (11, 15)], hx('7a2a2a'))
    for (x, y) in ((5, 9), (8, 9), (10, 11), (6, 12), (9, 13)): s.set(x, y, hx('e04a2a'))
    s.line(4, 14, 11, 14, GOLD); s.set(13, 3, ORANGE); s.set(14, 2, AMBER); return fin(s)


@art('relic_mud')
def _():
    s = S(); s.disc(8, 9.5, 5.6, hx('1a0a12')); s.disc(6.5, 6.5, 3.2, hx('1a0a12')); s.disc(10.5, 7.5, 2.6, hx('24101a'))
    s.rect(4, 12, 5, 15, hx('1a0a12')); s.rect(11, 13, 12, 15, hx('1a0a12'))
    s.disc(7.5, 10, 2.6, hx('5a0a1e')); s.disc(7, 9.5, 1.3, hx('a01030'))
    s.set(5, 6, hx('c8324a')); s.set(10, 8, hx('8a1a3a')); s.set(9, 12, hx('6a1028'))
    s.rect(11, 3, 11, 6, hx('d8b060')); s.rect(10, 4, 12, 4, hx('d8b060'))
    return fin(s, 0.15)


@art('relic_true_blood')
def _():
    s = S(); s.rect(6, 1, 9, 2, GOLD); s.rect(6, 3, 9, 4, hx('cfe8f0'))
    s.disc(7.5, 9.5, 5, hx('cfe8f0')); s.disc(7.5, 10, 4, hx('8a0a1a')); s.set(5, 8, WHITE); s.set(9, 11, hx('ff3a4a')); s.set(6, 12, hx('c8202a'))
    return fin(s)


@art('relic_uv_lamp')
def _():
    s = S(); s.rect(2, 6, 8, 10, DGRAY); s.rect(9, 4, 11, 12, GRAY); s.rect(12, 3, 13, 13, hx('b07aff'))
    s.rect(3, 10, 5, 14, BLACK); s.set(4, 7, hx('b07aff')); s.set(14, 5, hx('d0b0ff')); s.set(15, 8, hx('d0b0ff')); s.set(14, 11, hx('d0b0ff')); return fin(s)


@art('relic_circuit_breaker')
def _():
    s = S(); s.rect(5, 3, 10, 12, hx('3a4a5a')); s.poly([(5, 3), (7, 0), (8, 0), (10, 3)], hx('7a8a9a'))
    s.line(7, 5, 6, 8, CYAN); s.line(6, 8, 9, 8, CYAN); s.line(9, 8, 8, 11, CYAN); s.rect(5, 13, 10, 14, GOLD); return fin(s)


@art('relic_ball_crossbow')
def _():
    s = S(); s.line(2, 13, 12, 3, BROWN); s.line(3, 13, 13, 3, DBROWN)
    s.line(2, 6, 9, 2, DSTEEL); s.line(6, 12, 13, 8, DSTEEL); s.line(4, 4, 11, 10, GRAY)
    s.disc(13, 2, 1.1, GRAY); return fin(s)


@art('relic_molotov')
def _():
    s = S(); s.rect(6, 4, 9, 6, hx('cfe8f0')); s.disc(7.5, 10.5, 4.6, hx('cfe8f0')); s.disc(7.5, 11, 3.6, hx('c87a2a'))
    s.line(7, 4, 6, 1, CREAM); s.line(8, 4, 9, 2, CREAM); s.set(6, 0, ORANGE); s.set(9, 1, AMBER); s.set(5, 9, WHITE); return fin(s)


# ═════════ 임플란트 2차 ═════════
@art('implant_hidden_blade')
def _():
    s = S(); s.rect(3, 8, 9, 13, DSTEEL); s.rect(4, 9, 8, 12, STEEL); s.poly([(9, 9), (15, 4), (15, 6), (10, 11)], hx('e8f4ff'))
    s.line(10, 10, 15, 5, CYAN); return fin(s, 0.3)


@art('implant_mech_arm')
def _():
    s = S(); s.rect(2, 6, 11, 10, STEEL); s.rect(11, 5, 14, 11, DSTEEL)
    for x in (4, 7, 10): s.line(x, 6, x, 10, DSTEEL)
    s.disc(3, 8, 1.2, GOLD); s.set(13, 8, ORANGE); return fin(s)


@art('implant_ultimate_nail')
def _():
    s = S(); s.poly([(2, 14), (3, 8), (6, 6), (11, 7), (12, 12), (9, 15)], SKIN)
    for x in (5, 8, 11): s.poly([(x - 1, 7), (x + 1, 7), (x + 2, 1), (x + 1, 1)], hx('f0f0f8'))
    return fin(s)


@art('implant_chimera')
def _():
    s = S(); s.poly([(5, 1), (10, 1), (11, 8), (13, 14), (4, 14), (6, 8)], hx('7a5a3a'))
    for (x, y) in ((7, 3), (9, 6), (6, 9), (10, 11)): s.set(x, y, hx('3a8a4a'))
    s.line(4, 14, 13, 14, hx('2a2a2a')); s.set(3, 15, hx('f0f0f0')); s.set(13, 15, hx('f0f0f0')); s.set(8, 15, hx('f0f0f0')); return fin(s)


@art('implant_neuro_accel')
def _():
    s = S(); s.rect(3, 4, 12, 11, hx('2a3a4a'))
    s.line(4, 8, 6, 8, CYAN); s.line(6, 8, 7, 5, CYAN); s.line(7, 5, 8, 10, CYAN); s.line(8, 10, 9, 7, CYAN); s.line(9, 7, 11, 7, CYAN)
    for x in (4, 7, 10): s.set(x, 12, GOLD); s.set(x, 13, GOLD); s.set(x + 1, 3, GOLD)
    return fin(s)


@art('implant_graft_eye')
def _():
    s = S(); s.disc(8, 8, 6, hx('e8e0f0')); s.disc(8, 8, 3.8, hx('8a3ad8')); s.disc(8, 8, 2, hx('2a0a4a'))
    s.set(6, 6, WHITE); s.ring(8, 8, 6.4, hx('5a2a8a'), 0.6); return fin(s, 0.1)


@art('implant_heart_pump')
def _():
    s = S(); s.disc(5.5, 7, 3, hx('c8323c')); s.disc(10.5, 7, 3, hx('c8323c')); s.poly([(2, 8), (14, 8), (8, 14)], hx('c8323c'))
    s.rect(6, 1, 7, 4, DSTEEL); s.rect(9, 1, 10, 4, DSTEEL); s.rect(4, 8, 12, 9, STEEL); s.set(8, 8, CYAN); return fin(s)


@art('implant_ghoul_serum')
def _():
    s = S(); s.rect(5, 2, 10, 14, hx('cfe8f0')); s.rect(6, 6, 9, 13, hx('5a7a3a')); s.rect(4, 1, 11, 1, BLACK)
    s.set(7, 8, hx('8ab84a')); s.set(8, 11, hx('3a4a2a')); s.line(4, 4, 4, 6, WHITE); return fin(s)


@art('implant_homunculus_core')
def _():
    s = S(); s.disc(8, 8, 5, hx('a8101a')); s.disc(8, 8, 3.2, hx('e02a3a')); s.disc(7, 7, 1.2, hx('ff8a9a'))
    for (x, y) in ((2, 3), (14, 4), (3, 13), (13, 13)): s.line(8, 8, x, y, hx('5a0a10'))
    s.disc(8, 8, 3.2, hx('e02a3a')); s.disc(7, 7, 1.2, hx('ff8a9a')); return fin(s, 0.15)


@art('implant_carbon_skin')
def _():
    s = S()
    for y in range(2, 14, 3):
        for x in range(2 if (y // 3) % 2 == 0 else 3, 14, 3):
            s.poly([(x, y + 1), (x + 1, y), (x + 2, y + 1), (x + 1, y + 2)], hx('3a3a44'))
    return fin(s, 0.3)


@art('implant_saint_bone')
def _():
    s = S(); s.line(8, 2, 8, 13, hx('f0e8d0')); s.line(7, 2, 7, 13, hx('e0d8c0'))
    for (x, y) in ((6, 1), (9, 1), (6, 14), (9, 14)): s.disc(x, y, 1.2, hx('f0e8d0'))
    s.rect(4, 6, 11, 7, hx('f0e8d0')); s.set(13, 3, AMBER); s.set(2, 10, AMBER); return fin(s, 0.25)


@art('implant_artificial_circuit')
def _():
    s = S(); s.ring(8, 8, 5.5, hx('3ab0e0'), 0.8)
    s.line(2, 8, 14, 8, hx('3ab0e0')); s.line(8, 2, 8, 14, hx('3ab0e0'))
    for (x, y) in ((8, 8), (3, 8), (13, 8), (8, 3), (8, 13)): s.disc(x, y, 1, hx('9af0ff'))
    return fin(s, 0.1)


@art('implant_crest_worm')
def _():
    s = S()
    for i in range(30):
        t = i / 29
        x = 2 + t * 12; y = 8 + math.sin(t * 9) * 3.5
        s.disc(x, y, 1.3 - t * 0.5, hx('4a2a5a'))
    s.set(2, 7, hx('d04aff')); s.set(3, 9, hx('d04aff')); return fin(s, 0.15)


@art('implant_full_conversion')
def _():
    s = S(); s.disc(8, 3, 2.2, DSTEEL); s.rect(5, 6, 11, 11, STEEL); s.rect(6, 7, 10, 10, DSTEEL)
    s.rect(3, 6, 4, 11, STEEL); s.rect(12, 6, 13, 11, STEEL); s.rect(5, 12, 7, 15, STEEL); s.rect(9, 12, 11, 15, STEEL)
    s.set(7, 3, hx('d04aff')); s.set(9, 3, hx('d04aff')); s.set(8, 8, hx('d04aff')); return fin(s)


# ═════════ 직업 아이템 ═════════
def catalyst(c1, c2):
    s = S(); s.poly([(8, 1), (13, 6), (11, 14), (5, 14), (3, 6)], hx('6a6a5a'))
    s.poly([(8, 3), (11, 7), (9, 12), (6, 11), (5, 7)], c1); s.poly([(8, 5), (9, 8), (8, 10), (7, 8)], c2)
    return fin(s)


@art('wind_catalyst')
def _(): return catalyst(hx('8ad8e8'), WHITE)


@art('heat_catalyst')
def _(): return catalyst(hx('e85a2a'), AMBER)


@art('light_catalyst')
def _(): return catalyst(hx('f0e8a0'), WHITE)


@art('absorb_catalyst')
def _(): return catalyst(hx('6a2a8a'), hx('d04aff'))


@art('rebirth_book')
def _():
    s = S(); s.rect(3, 2, 12, 14, hx('3a6a5a')); s.rect(12, 3, 13, 14, CREAM); s.rect(3, 2, 4, 14, hx('2a4a3a'))
    s.ring(8, 8, 2.6, GOLD, 0.7); s.set(8, 8, AMBER); s.set(8, 4, GOLD); s.set(8, 12, GOLD); return fin(s)


@art('church_oath')
def _():
    s = S(); s.poly([(3, 2), (13, 2), (13, 13), (3, 14)], PAPER)
    s.rect(7, 4, 8, 10, hx('2a2a34')); s.rect(5, 6, 10, 7, hx('2a2a34'))
    s.line(5, 12, 11, 12, hx('8a7a60')); s.disc(11, 12, 1.3, hx('a8202a')); return fin(s)


@art('magic_primer')
def _():
    s = S(); s.rect(3, 2, 12, 14, hx('3a2a6a')); s.rect(12, 3, 13, 14, CREAM); s.rect(3, 2, 4, 14, hx('2a1a4a'))
    s.ring(8, 8, 3, hx('b07aff'), 0.7)
    for i in range(5):
        a = -math.pi / 2 + i * 4 * math.pi / 5
        b = -math.pi / 2 + (i + 1) * 4 * math.pi / 5
        s.line(8 + math.cos(a) * 3, 8 + math.sin(a) * 3, 8 + math.cos(b) * 3, 8 + math.sin(b) * 3, hx('d0b0ff'))
    return fin(s)


@art('apostle_drug')
def _():
    s = S(); s.rect(6, 1, 9, 2, BLACK); s.rect(6, 3, 9, 4, hx('cfe8f0'))
    s.poly([(4, 6), (11, 6), (12, 14), (3, 14)], hx('cfe8f0')); s.poly([(4, 9), (11, 9), (12, 14), (3, 14)], hx('3a0a2a'))
    s.set(6, 11, hx('c8202a')); s.set(9, 12, hx('c8202a')); s.rect(5, 7, 10, 7, hx('e8e8e8')); return fin(s)


@art('black_grail')
def _():
    s = S(); s.poly([(2, 3), (14, 3), (12, 8), (9, 9), (7, 9), (4, 8)], hx('3a2a30')); s.rect(7, 9, 9, 12, hx('2a1a20')); s.rect(4, 13, 12, 14, hx('3a2a30'))
    s.rect(4, 4, 12, 6, hx('0a0408')); s.set(6, 4, hx('c8203a')); s.set(10, 5, hx('c8203a')); s.line(8, 6, 8, 8, hx('1a0a10'))
    s.set(3, 2, hx('ff4a8a')); s.set(13, 1, hx('ff4a8a')); return fin(s, 0.25)


@art('party_charter')
def _():
    s = S(); s.poly([(2, 2), (14, 2), (14, 14), (2, 14)], PAPER)
    s.rect(4, 4, 12, 5, hx('2a4a8a'))
    for y in (7, 9, 11): s.line(4, y, 12 if y != 11 else 8, y, hx('8a7a60'))
    s.disc(11, 11, 1.6, hx('c8323c')); s.set(11, 11, GOLD); return fin(s)


# ═════════ 부엉이 공방 블록 ═════════
def workshop():
    W1 = hx('9a6a3a'); W2 = hx('7a4e28'); W3 = hx('5a3618')
    top = S()
    top.rect(0, 0, 15, 15, W1)
    for y in (3, 7, 11): top.line(0, y, 15, y, W2)
    top.rect(0, 0, 15, 0, W3); top.rect(0, 15, 15, 15, W3); top.rect(0, 0, 0, 15, W3); top.rect(15, 0, 15, 15, W3)
    # 부엉이 얼굴 문장 (가운데)
    top.disc(5.5, 7, 2.2, CREAM); top.disc(10.5, 7, 2.2, CREAM); top.set(5, 7, BLACK); top.set(10, 7, BLACK)
    top.poly([(7, 8), (9, 8), (8, 11)], AMBER); top.line(3, 4, 6, 5, W3); top.line(12, 4, 9, 5, W3)
    # 공구 (렌치 · 드라이버)
    top.line(1, 13, 4, 10, STEEL); top.set(1, 14, DSTEEL); top.line(14, 13, 12, 11, GOLD); top.set(14, 14, DRED)
    side = S()
    side.rect(0, 0, 15, 15, W2); side.rect(0, 0, 15, 2, W1); side.rect(0, 13, 15, 15, W3)
    side.rect(2, 4, 13, 11, W3); side.rect(3, 5, 12, 10, hx('3a2410'))
    side.rect(4, 6, 6, 9, STEEL); side.rect(7, 6, 8, 9, GOLD); side.rect(9, 6, 11, 9, hx('2a8a4a')); side.set(10, 7, GOLD)
    side.rect(1, 3, 1, 12, W3); side.rect(14, 3, 14, 12, W3)
    front = S()
    front.px = [r[:] for r in side.px]
    front.rect(3, 5, 12, 10, hx('3a2410'))
    front.disc(6, 7.5, 1.6, AMBER); front.disc(10, 7.5, 1.6, AMBER); front.set(6, 7, BLACK); front.set(10, 7, BLACK)
    front.poly([(7, 9), (9, 9), (8, 11)], hx('c8a050'))
    bottom = S(); bottom.rect(0, 0, 15, 15, W3)
    for y in (4, 9, 13): bottom.line(0, y, 15, y, hx('4a2a10'))
    return {'owl_workshop_top': top, 'owl_workshop_side': side, 'owl_workshop_front': front, 'owl_workshop_bottom': bottom}


def main():
    os.makedirs(TEX, exist_ok=True); os.makedirs(MOD, exist_ok=True); os.makedirs(BTEX, exist_ok=True); os.makedirs(BMOD, exist_ok=True)
    imgs = {}
    for name, fn in ART.items():
        im = fn().img()
        im.save(os.path.join(TEX, name + '.png'))
        imgs[name] = im
        with open(os.path.join(MOD, name + '.json'), 'w') as f:
            json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'bbc:item/' + name}}, f, indent=2)
    blk = workshop()
    for name, s in blk.items():
        s.img().save(os.path.join(BTEX, name + '.png'))
    with open(os.path.join(BMOD, 'owl_workshop.json'), 'w') as f:
        json.dump({'parent': 'minecraft:block/cube', 'textures': {
            'particle': 'bbc:block/owl_workshop_side', 'up': 'bbc:block/owl_workshop_top', 'down': 'bbc:block/owl_workshop_bottom',
            'north': 'bbc:block/owl_workshop_front', 'south': 'bbc:block/owl_workshop_front',
            'east': 'bbc:block/owl_workshop_side', 'west': 'bbc:block/owl_workshop_side'}}, f, indent=2)
    with open(os.path.join(MOD, 'owl_workshop.json'), 'w') as f:
        json.dump({'parent': 'bbc:block/owl_workshop'}, f, indent=2)
    with open(os.path.join(BST, 'owl_workshop.json'), 'w') as f:
        json.dump({'variants': {'': {'model': 'bbc:block/owl_workshop'}}}, f, indent=2)
    print(len(ART), 'item sprites')
    if '--preview' in sys.argv:
        out = sys.argv[sys.argv.index('--preview') + 1]
        names = list(imgs) + list(blk)
        cols = 10; sc = 8
        sheet = Image.new('RGBA', (cols * 18 * sc, ((len(names) + cols - 1) // cols) * 18 * sc), (60, 60, 70, 255))
        for i, n in enumerate(names):
            im = imgs.get(n) or blk[n].img()
            sheet.paste(im.resize((16 * sc, 16 * sc), Image.NEAREST), ((i % cols) * 18 * sc + sc, (i // cols) * 18 * sc + sc), im.resize((16 * sc, 16 * sc), Image.NEAREST))
        sheet.save(out)


if __name__ == '__main__':
    main()
