"""재능 카드 상징 (2차 묶음 99장). make_card_art.py 의 Ink 붓으로 그림. 모두 직접 만든 상징 조합.
기본 도형(칼 · 주먹 · 방패 · 심장 · 달 …)을 V(위치 · 크기 · 회전) 위에 얹어 카드마다 다르게 조합한다."""
import math


class V:
    """Ink 위의 변환된 붓 (ox, oy 이동 · s 배율 · r 회전)"""

    def __init__(self, ink, ox=0.0, oy=0.0, s=1.0, r=0.0):
        self.ink, self.ox, self.oy, self.s, self.r = ink, ox, oy, s, r

    def at(self, x=0.0, y=0.0, s=1.0, r=0.0):
        X, Y = self.T(x, y)
        return V(self.ink, X, Y, self.s * s, self.r + r)

    def T(self, x, y):
        c, s = math.cos(self.r), math.sin(self.r)
        return (self.ox + (x * c - y * s) * self.s, self.oy + (x * s + y * c) * self.s)

    def Ts(self, pts):
        return [self.T(x, y) for x, y in pts]

    def stroke(self, pts, w0=0.07, w1=None, **kw):
        self.ink.stroke(self.Ts(pts), w0 * self.s, None if w1 is None else w1 * self.s, **kw)

    def taper(self, pts, w=0.1, **kw):
        self.ink.taper(self.Ts(pts), w * self.s, **kw)

    def dot(self, x, y, r, v=255):
        X, Y = self.T(x, y)
        self.ink.dot(X, Y, r * self.s, v)

    def poly(self, pts, v=255):
        self.ink.poly(self.Ts(pts), v)

    def outline(self, pts, w=0.06, closed=True, **kw):
        self.stroke(pts + ([pts[0]] if closed else []), w, **kw)

    def ellipse(self, x, y, rx, ry, w=0.06, a0=0, a1=360, rot=0, fill=False, v=255, **kw):
        pts = []
        for i in range(33):
            a = math.radians(a0 + (a1 - a0) * i / 32)
            px, py = math.cos(a) * rx, math.sin(a) * ry
            c, s = math.cos(rot), math.sin(rot)
            pts.append((x + px * c - py * s, y + px * s + py * c))
        if fill:
            self.poly(pts, v)
        else:
            self.stroke(pts, w, v=v, **kw)

    @staticmethod
    def curve(f, t0, t1, n=24):
        return [f(t0 + (t1 - t0) * i / n) for i in range(n + 1)]


# ═════════ 기본 도형 (대략 -1..1 안) ═════════

def sword(p, v=255):
    p.outline([(-0.07, 0.45), (-0.07, -0.85), (0, -1.05), (0.07, -0.85), (0.07, 0.45)], 0.045, v=v)
    p.stroke([(-0.3, 0.45), (0.3, 0.45)], 0.08, v=v)
    p.stroke([(0, 0.5), (0, 0.85)], 0.09, v=v)
    p.dot(0, 0.93, 0.07, v)


def dagger(p):
    p.poly([(-0.08, 0.2), (0, -0.75), (0.08, 0.2)])
    p.stroke([(-0.22, 0.22), (0.22, 0.22)], 0.07)
    p.stroke([(0, 0.25), (0, 0.6)], 0.08)


def spear(p):
    p.stroke([(0, 1.0), (0, -0.55)], 0.06)
    p.poly([(-0.13, -0.5), (0, -1.05), (0.13, -0.5), (0, -0.42)])
    p.stroke([(-0.12, -0.4), (0.12, -0.4)], 0.04)


def axe(p):
    p.stroke([(0, 1.0), (0, -0.95)], 0.07)
    p.poly([(0.02, -0.85), (0.55, -1.0), (0.7, -0.55), (0.55, -0.1), (0.02, -0.3)])
    p.poly([(0.12, -0.75), (0.45, -0.82), (0.55, -0.55), (0.45, -0.25), (0.12, -0.38)], 120)


def hammer(p):
    p.stroke([(0, 1.0), (0, -0.5)], 0.08)
    p.poly([(-0.5, -0.95), (0.5, -0.95), (0.5, -0.45), (-0.5, -0.45)])
    p.stroke([(-0.35, -0.85), (0.35, -0.85)], 0.03, v=120)


def fist(p):
    p.outline([(-0.75, -0.45), (0.25, -0.62), (0.45, -0.45), (0.5, 0.25), (0.25, 0.48), (-0.55, 0.48), (-0.8, 0.2)], 0.07)
    for y in (-0.2, 0.05, 0.28):
        p.stroke([(-0.05, y - 0.08), (0.42, y - 0.04)], 0.045)
    p.stroke([(-0.75, -0.1), (-0.35, -0.2), (-0.1, -0.05), (-0.25, 0.2)], 0.06)


def palm(p):
    p.outline([(-0.45, 1.0), (-0.5, 0.0), (-0.75, -0.35), (-0.6, -0.45), (-0.4, -0.2), (-0.4, -0.85), (-0.25, -0.9), (-0.18, -0.35),
               (-0.12, -1.0), (0.05, -1.0), (0.08, -0.35), (0.15, -0.9), (0.3, -0.85), (0.3, -0.3), (0.38, -0.7), (0.52, -0.62), (0.45, 0.1), (0.35, 1.0)], 0.06)


def shield(p, v=255):
    right = [(0.62, -0.78), (0.64, -0.2)] + V.curve(lambda t: (0.64 * (1 - t ** 1.6), -0.2 + t * 1.15), 0, 1, 10)[1:]
    left = [(-x, y) for x, y in reversed(right)]
    p.outline([(-0.62, -0.78), (0.62, -0.78)] + right[1:] + left[1:-1], 0.07, v=v)


def heart(p, fill=False, v=255):
    pts = []
    for t in [i * 2 * math.pi / 48 for i in range(49)]:
        x = 16 * math.sin(t) ** 3
        y = -(13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t))
        pts.append((x / 17, y / 17 + 0.05))
    if fill:
        p.poly(pts, v)
    else:
        p.stroke(pts, 0.08, v=v)


def drop(p, fill=True, v=255):
    pts = [(0, -0.9)] + [(math.cos(a) * 0.45, 0.25 + math.sin(a) * 0.45) for a in [math.radians(-30 + i * 240 / 20) for i in range(21)]]
    pts = [(0, -0.9)] + [(math.cos(math.radians(a)) * 0.45, 0.25 + math.sin(math.radians(a)) * 0.45) for a in range(-25, 206, 10)]
    if fill:
        p.poly(pts, v)
    else:
        p.outline(pts, 0.06, v=v)


def eye(p):
    p.stroke(V.curve(lambda t: (-1 + 2 * t, -0.45 * math.sin(t * math.pi)), 0, 1, 16), 0.07)
    p.stroke(V.curve(lambda t: (-1 + 2 * t, 0.45 * math.sin(t * math.pi)), 0, 1, 16), 0.07)
    p.ellipse(0, 0, 0.28, 0.28, 0.05)
    p.dot(0, 0, 0.15)


def flame(p, v=255):
    out = [(0, -1.0), (0.3, -0.55), (0.55, -0.1), (0.5, 0.4), (0.25, 0.7), (0, 0.75), (-0.3, 0.68), (-0.52, 0.35), (-0.45, -0.1), (-0.25, -0.35), (-0.1, -0.15)]
    p.poly(out, v)
    p.poly([(0.0, -0.25), (0.2, 0.15), (0.15, 0.5), (-0.1, 0.55), (-0.25, 0.3)], 0)


def swirl(p, turns=2.0):
    pts = V.curve(lambda t: (math.cos(t) * (0.05 + t * 0.08), math.sin(t) * (0.05 + t * 0.08)), 0, turns * 2 * math.pi, 50)
    p.stroke(pts, 0.06)


def moon(p, v=255):
    a = [(math.cos(math.radians(t)) * 0.8, math.sin(math.radians(t)) * 0.8) for t in range(60, 301, 10)]
    b = [(0.3 + math.cos(math.radians(t)) * 0.6, math.sin(math.radians(t)) * 0.65) for t in range(250, 109, -10)]
    p.poly(a + b, v)


def sun(p, rays=8):
    p.ellipse(0, 0, 0.42, 0.42, 0.07)
    for i in range(rays):
        a = i * 2 * math.pi / rays
        p.taper([(math.cos(a) * 0.6, math.sin(a) * 0.6), (math.cos(a) * 0.95, math.sin(a) * 0.95)], 0.08)


def star(p, n=5, r0=0.4, r1=1.0, fill=True, v=255):
    pts = []
    for i in range(n * 2):
        a = -math.pi / 2 + i * math.pi / n
        r = r1 if i % 2 == 0 else r0
        pts.append((math.cos(a) * r, math.sin(a) * r))
    if fill:
        p.poly(pts, v)
    else:
        p.outline(pts, 0.06, v=v)


def skull(p):
    p.ellipse(0, -0.2, 0.62, 0.6, 0.07)
    p.stroke([(-0.35, 0.35), (-0.3, 0.75), (0.3, 0.75), (0.35, 0.35)], 0.06)
    p.dot(-0.24, -0.15, 0.15); p.dot(0.24, -0.15, 0.15)
    p.poly([(0, 0.08), (-0.08, 0.25), (0.08, 0.25)])
    for x in (-0.15, 0, 0.15):
        p.stroke([(x, 0.55), (x, 0.75)], 0.03)


def arrow(p):
    p.stroke([(-1, 0), (0.7, 0)], 0.06)
    p.poly([(0.5, -0.22), (1.0, 0), (0.5, 0.22)])
    for k in (0, 1):
        x = -0.95 + k * 0.18
        p.stroke([(x, 0), (x - 0.15, -0.2)], 0.04); p.stroke([(x, 0), (x - 0.15, 0.2)], 0.04)


def bolt(p, v=255):
    p.poly([(0.15, -1.0), (-0.45, 0.1), (-0.05, 0.1), (-0.25, 1.0), (0.45, -0.2), (0.05, -0.2), (0.3, -1.0)], v)


def leaf(p):
    p.poly(V.curve(lambda t: (0.4 * math.sin(t * math.pi), -0.9 + 1.6 * t), 0, 1, 12) + V.curve(lambda t: (-0.4 * math.sin(t * math.pi), 0.7 - 1.6 * t), 0, 1, 12))
    p.stroke([(0, -0.8), (0, 0.95)], 0.04, v=0)


def mountain(p):
    p.outline([(-1.0, 0.7), (-0.35, -0.6), (0.0, -0.1), (0.35, -0.8), (1.0, 0.7)], 0.07, closed=False)
    p.stroke([(-1.05, 0.7), (1.05, 0.7)], 0.07)
    p.stroke([(0.2, -0.5), (0.35, -0.8), (0.5, -0.5)], 0.05)


def wave(p, y=0.0, amp=0.15, w=0.07):
    p.stroke(V.curve(lambda t: (-1 + 2 * t, y + amp * math.sin(t * 4 * math.pi)), 0, 1, 30), w)


def gem(p):
    p.outline([(-0.6, -0.3), (-0.3, -0.7), (0.3, -0.7), (0.6, -0.3), (0, 0.8)], 0.06)
    p.stroke([(-0.6, -0.3), (0.6, -0.3)], 0.05)
    p.stroke([(-0.3, -0.7), (-0.15, -0.3), (0, 0.8)], 0.035); p.stroke([(0.3, -0.7), (0.15, -0.3), (0, 0.8)], 0.035)


def wing(p):
    for k in range(4):
        y = -0.6 + k * 0.32
        p.taper(V.curve(lambda t: (-0.8 + 1.6 * t, y + 0.25 * math.sin(t * math.pi) * (1 - k * 0.15)), 0, 1, 10), 0.13 - k * 0.015)
    p.stroke([(-0.8, -0.6), (-0.9, 0.5)], 0.06)


def feather(p):
    p.stroke(V.curve(lambda t: (-0.7 + 1.4 * t, 0.7 - 1.4 * t + 0.15 * math.sin(t * math.pi)), 0, 1, 12), 0.05)
    for k in range(7):
        t = 0.2 + k * 0.1
        x, y = -0.7 + 1.4 * t, 0.7 - 1.4 * t + 0.15 * math.sin(t * math.pi)
        p.stroke([(x, y), (x - 0.35, y - 0.25)], 0.04); p.stroke([(x, y), (x + 0.22, y + 0.3)], 0.04)


def bone(p):
    p.stroke([(-0.6, 0.4), (0.6, -0.4)], 0.14)
    for x, y in ((-0.7, 0.3), (-0.55, 0.55), (0.7, -0.3), (0.55, -0.55)):
        p.dot(x, y, 0.15)


def hourglass(p):
    p.stroke([(-0.5, -0.9), (0.5, -0.9)], 0.09); p.stroke([(-0.5, 0.9), (0.5, 0.9)], 0.09)
    for s in (-1, 1):
        p.stroke([(s * 0.4, -0.85), (s * 0.06, 0), (s * 0.4, 0.85)], 0.05)
    p.poly([(-0.25, -0.5), (0.25, -0.5), (0.04, -0.1), (-0.04, -0.1)])
    p.poly([(-0.32, 0.82), (0.32, 0.82), (0, 0.45)])


def pickaxe(p):
    p.stroke([(-0.65, 0.95), (0.35, -0.45)], 0.08)
    # 손잡이에 수직인 굽은 머리 (양끝이 뾰족)
    head = V.curve(lambda t: (0.35 + (t - 0.5) * 1.5 * 0.8 + 0.0, -0.45 + (t - 0.5) * 1.5 * 0.6 - 0.35 * math.sin(t * math.pi) + 0.2), 0, 1, 14)
    head = V.curve(lambda t: (0.35 + (t - 0.5) * 1.3, -0.45 + (t - 0.5) * 0.95 - 0.3 * math.sin(t * math.pi) + 0.15), 0, 1, 14)
    p.taper(head, 0.2)


def coin(p, x=0.0, y=0.0, r=0.4):
    p.ellipse(x, y, r, r * 0.9, 0.06)
    p.ellipse(x, y, r * 0.6, r * 0.55, 0.035)


def fang(p):
    p.poly([(-0.25, -0.8), (0.25, -0.8), (0.05, 0.9), (-0.05, 0.9)])
    p.stroke([(-0.08, -0.6), (-0.02, 0.4)], 0.03, v=0)


def claw(p, n=3):
    for k in range(n):
        dx = (k - (n - 1) / 2) * 0.4
        p.taper(V.curve(lambda t: (0.45 + dx - t * 0.9 + 0.1 * math.sin(t * 3), -0.9 + t * 1.8), 0, 1, 12), 0.18)


def crown(p):
    p.outline([(-0.8, 0.55), (0.8, 0.55), (0.8, 0.2), (-0.8, 0.2)], 0.07)
    p.stroke([(-0.8, 0.2), (-0.95, -0.55), (-0.45, -0.05), (0, -0.75), (0.45, -0.05), (0.95, -0.55), (0.8, 0.2)], 0.07)


def key(p):
    p.ellipse(-0.55, 0, 0.3, 0.3, 0.07)
    p.stroke([(-0.25, 0), (0.9, 0)], 0.08)
    p.stroke([(0.6, 0), (0.6, 0.3)], 0.07); p.stroke([(0.8, 0), (0.8, 0.25)], 0.07)


def lantern(p):
    p.ellipse(0, -0.85, 0.15, 0.12, 0.04)
    p.outline([(-0.35, -0.65), (0.35, -0.65), (0.45, 0.6), (-0.45, 0.6)], 0.06)
    p.stroke([(-0.5, 0.7), (0.5, 0.7)], 0.08)
    flame(p.at(0, 0.05, 0.35))


def book(p):
    for s in (-1, 1):
        p.outline([(0, -0.25), (s * 0.95, -0.4), (s * 0.95, 0.55), (0, 0.7)], 0.06, closed=False)
        for k in range(3):
            y = -0.1 + k * 0.2
            p.stroke([(s * 0.2, y + 0.02), (s * 0.75, y - 0.06)], 0.035)
    p.stroke([(0, 0.7), (0, -0.25)], 0.05)


def bottle(p):
    p.outline([(-0.12, -0.9), (0.12, -0.9), (0.12, -0.5), (0.5, -0.1), (0.5, 0.75), (-0.5, 0.75), (-0.5, -0.1), (-0.12, -0.5)], 0.06)
    p.poly([(-0.45, 0.2), (0.45, 0.2), (0.45, 0.7), (-0.45, 0.7)], 160)


def gear(p, teeth=8, r=0.6):
    pts = []
    for i in range(teeth * 4):
        a = i * 2 * math.pi / (teeth * 4)
        rr = r + 0.18 if (i % 4) in (1, 2) else r
        pts.append((math.cos(a) * rr, math.sin(a) * rr))
    p.outline(pts, 0.06)
    p.ellipse(0, 0, r * 0.4, r * 0.4, 0.05)


def cross(p):
    p.poly([(-0.12, -0.95), (0.12, -0.95), (0.12, -0.35), (0.5, -0.35), (0.5, -0.12), (0.12, -0.12), (0.12, 0.95), (-0.12, 0.95),
            (-0.12, -0.12), (-0.5, -0.12), (-0.5, -0.35), (-0.12, -0.35)])


def cloud(p):
    for x, y, r in ((-0.45, 0.1, 0.32), (0, -0.15, 0.42), (0.45, 0.1, 0.32)):
        p.ellipse(x, y, r, r * 0.85, 0.06, a0=150, a1=390)
    p.stroke([(-0.78, 0.35), (0.78, 0.35)], 0.06)


def scale(p):
    p.stroke([(0, -0.9), (0, 0.8)], 0.06); p.stroke([(-0.4, 0.85), (0.4, 0.85)], 0.08)
    p.stroke([(-0.8, -0.6), (0.8, -0.6)], 0.06)
    for s in (-1, 1):
        p.stroke([(s * 0.8, -0.6), (s * 0.55, 0.0)], 0.03); p.stroke([(s * 0.8, -0.6), (s * 1.05, 0.0)], 0.03)
        p.ellipse(s * 0.8, 0.0, 0.28, 0.1, 0.05, a0=0, a1=180)


def footprint(p, v=255):
    p = p.at(0, 0, 2.2)
    p.outline([(math.cos(t) * 0.17, math.sin(t) * 0.3 + 0.08) for t in [i * math.pi / 10 for i in range(20)]], 0.05, v=v)
    for tx, tr in ((-0.12, 0.05), (-0.03, 0.055), (0.06, 0.05), (0.14, 0.04)):
        p.dot(tx, -0.32 + abs(tx) * 0.45, tr, v)


def target(p):
    for r in (0.9, 0.6, 0.3):
        p.ellipse(0, 0, r, r, 0.05)
    p.dot(0, 0, 0.1)


def chain(p, n=4):
    for i in range(n):
        x = -0.75 + i * 0.5
        p.ellipse(x, 0, 0.3, 0.16 if i % 2 == 0 else 0.06, 0.05)


def tornado(p):
    for k in range(6):
        y = -0.85 + k * 0.32
        r = 0.85 - k * 0.13
        p.ellipse(0.05 * math.sin(k), y, r, 0.1, 0.05, a0=0, a1=330)


def brain(p):
    p.ellipse(0, 0, 0.8, 0.6, 0.07)
    p.stroke([(0, -0.6), (0, 0.6)], 0.04)
    for s in (-1, 1):
        p.stroke(V.curve(lambda t: (s * (0.15 + 0.45 * t), -0.3 + 0.15 * math.sin(t * 6)), 0, 1, 10), 0.035)
        p.stroke(V.curve(lambda t: (s * (0.15 + 0.5 * t), 0.2 + 0.12 * math.sin(t * 7)), 0, 1, 10), 0.035)


def lungs(p):
    for s in (-1, 1):
        p.outline([(s * 0.1, -0.5), (s * 0.55, -0.6), (s * 0.8, 0.1), (s * 0.7, 0.75), (s * 0.15, 0.6)], 0.06)
    p.stroke([(0, -0.95), (0, -0.4)], 0.07)
    p.stroke([(0, -0.4), (-0.2, -0.2)], 0.05); p.stroke([(0, -0.4), (0.2, -0.2)], 0.05)


def bell(p):
    p.outline([(-0.6, 0.55), (-0.45, -0.3), (-0.2, -0.65), (0.2, -0.65), (0.45, -0.3), (0.6, 0.55)], 0.07, closed=False)
    p.stroke([(-0.75, 0.55), (0.75, 0.55)], 0.07)
    p.dot(0, 0.75, 0.12); p.ellipse(0, -0.8, 0.12, 0.1, 0.04)


def mask(p):
    p.outline([(-0.75, -0.6), (0.75, -0.6), (0.65, 0.3), (0, 0.85), (-0.65, 0.3)], 0.07)
    p.ellipse(-0.33, -0.15, 0.18, 0.1, 0.05); p.ellipse(0.33, -0.15, 0.18, 0.1, 0.05)


def candle(p):
    p.outline([(-0.25, -0.2), (0.25, -0.2), (0.25, 0.85), (-0.25, 0.85)], 0.06)
    flame(p.at(0, -0.55, 0.38))


def needle(p):
    p.outline([(-0.6, 0.6), (0.4, -0.4), (0.55, -0.25), (-0.45, 0.75)], 0.05)
    p.stroke([(0.48, -0.32), (0.85, -0.7)], 0.03)
    p.poly([(-0.4, 0.4), (0.25, -0.25), (0.35, -0.15), (-0.3, 0.5)], 140)


def pillar(p):
    p.outline([(-0.35, -0.75), (0.35, -0.75), (0.35, 0.8), (-0.35, 0.8)], 0.06)
    p.stroke([(-0.5, -0.85), (0.5, -0.85)], 0.09); p.stroke([(-0.5, 0.9), (0.5, 0.9)], 0.09)
    for x in (-0.15, 0.05, 0.22):
        p.stroke([(x, -0.65), (x, 0.7)], 0.025)


def boot(p):
    p.outline([(-0.3, -0.85), (0.15, -0.85), (0.15, 0.25), (0.75, 0.45), (0.75, 0.75), (-0.3, 0.75)], 0.07)
    p.stroke([(-0.3, 0.55), (0.75, 0.55)], 0.04)


def spring(p):
    for k in range(6):
        y = -0.8 + k * 0.3
        p.stroke([(-0.5, y), (0.5, y + 0.15)], 0.06)
        if k < 5:
            p.stroke([(0.5, y + 0.15), (-0.5, y + 0.3)], 0.04, v=150)


def fish(p):
    p.ellipse(0, 0, 0.65, 0.32, 0.06)
    p.outline([(0.6, 0), (1.0, -0.35), (1.0, 0.35)], 0.06)
    p.dot(-0.35, -0.05, 0.06)


def bubble(p, x, y, r):
    p.ellipse(x, y, r, r, 0.04)
    p.dot(x - r * 0.35, y - r * 0.35, r * 0.18)


def tree(p):
    p.stroke([(0, 0.95), (0, 0.1)], 0.12)
    for y, r in ((-0.1, 0.65), (-0.55, 0.5), (-0.9, 0.3)):
        p.outline([(-r, y + 0.3), (0, y - 0.35), (r, y + 0.3)], 0.06)


def cup(p):
    p.outline([(-0.6, -0.7), (0.6, -0.7), (0.45, -0.05), (0.12, 0.15), (-0.12, 0.15), (-0.45, -0.05)], 0.07)
    p.stroke([(0, 0.15), (0, 0.6)], 0.08); p.stroke([(-0.4, 0.7), (0.4, 0.7)], 0.09)


def web(p):
    for i in range(8):
        a = i * math.pi / 4
        p.stroke([(0, 0), (math.cos(a) * 0.95, math.sin(a) * 0.95)], 0.03)
    for r in (0.3, 0.6, 0.9):
        p.outline([(math.cos(i * math.pi / 4) * r, math.sin(i * math.pi / 4) * r) for i in range(8)], 0.03)


def rays(p, n=6, r0=0.9, r1=1.2, a0=0.0, a1=2 * math.pi, w=0.06):
    for i in range(n):
        a = a0 + (a1 - a0) * (i + 0.5) / n
        p.taper([(math.cos(a) * r0, math.sin(a) * r0), (math.cos(a) * r1, math.sin(a) * r1)], w)


def speed_lines(p, n=3, x0=-1.0, x1=-0.4, y0=-0.4, dy=0.4):
    for k in range(n):
        p.taper([(x0, y0 + k * dy), (x1, y0 + k * dy)], 0.06)


def drops(p, pts, s=0.25):
    for x, y in pts:
        drop(p.at(x, y, s))


def zz(p, x, y):
    p.stroke([(x, y), (x + 0.2, y), (x, y + 0.2), (x + 0.2, y + 0.2)], 0.035)


# ═════════ 카드별 조합 ═════════
A = {}


def card(name):
    def deco(fn):
        A[name] = fn
        return fn
    return deco


@card('iron_fist')
def _(p): fist(p.at(-0.2, 0, 1.0)); rays(p.at(0.35, -0.05), 5, 0.55, 0.95, -0.9, 0.9)


@card('blade_dancer')
def _(p):
    sword(p.at(-0.35, 0, 0.85, -0.5)); sword(p.at(0.35, 0, 0.85, 0.5))
    p.ellipse(0, 0.05, 1.15, 0.5, 0.035, a0=200, a1=340)


@card('spear_sense')
def _(p): spear(p.at(0, 0, 0.95, 0.6)); rays(p.at(0.55, -0.75), 5, 0.2, 0.42)


@card('heavy_hands')
def _(p): hammer(p.at(-0.15, 0.05, 0.9, -0.35)); star(p.at(0.75, 0.45, 0.28), fill=False)


@card('first_strike')
def _(p): arrow(p.at(0.1, 0, 0.95)); p.stroke([(-1.3, -0.6), (-1.3, 0.6)], 0.06); p.dot(-1.3, 0.85, 0.08)


@card('backstab')
def _(p):
    p.ellipse(0.4, -0.55, 0.25, 0.25, 0.06)
    p.outline([(0.1, -0.25), (0.75, -0.25), (0.85, 0.85), (0.0, 0.85)], 0.06)
    dagger(p.at(-0.5, 0.15, 1.0, 1.2))


@card('night_hunter')
def _(p): moon(p.at(-0.55, -0.2, 0.75)); claw(p.at(0.55, 0.1, 0.65))


@card('sky_strike')
def _(p):
    sword(p.at(0, 0.05, 0.85, math.pi))
    cloud(p.at(0, -0.8, 0.55)); speed_lines(p.at(0, 0), 3, -0.75, -0.35, -0.2, 0.3)


@card('combo_master')
def _(p):
    for k in range(4):
        fist(p.at(-0.9 + k * 0.55, -0.35 + k * 0.22, 0.38))
    p.stroke(V.curve(lambda t: (-1.1 + 2.3 * t, 0.65 - 0.2 * t + 0.08 * math.sin(t * 10)), 0, 1, 20), 0.04)


@card('desperate')
def _(p): heart(p.at(-0.35, 0.05, 0.6)); p.stroke([(-0.38, -0.5), (-0.28, -0.1), (-0.45, 0.2), (-0.32, 0.55)], 0.05, v=0); sword(p.at(0.55, 0, 0.8, 0.25))


@card('calm_mind')
def _(p):
    p.ellipse(0, -0.45, 0.3, 0.3, 0.06)
    p.stroke(V.curve(lambda t: (-0.9 + 1.8 * t, 0.55 - 0.25 * math.sin(t * math.pi)), 0, 1, 16), 0.07)
    p.stroke([(0, -0.15), (0, 0.3)], 0.07)
    wave(p.at(0, 0.85, 0.9), amp=0.06, w=0.04)


@card('giant_slayer')
def _(p):
    p.ellipse(0.55, -0.35, 0.45, 0.45, 0.07); p.dot(0.42, -0.4, 0.06); p.dot(0.68, -0.4, 0.06)
    p.outline([(0.05, 0.1), (1.05, 0.1), (1.15, 0.95), (-0.05, 0.95)], 0.06, closed=False)
    sword(p.at(-0.7, 0.2, 0.6, 0.6))


@card('duelist')
def _(p): sword(p.at(-0.25, 0, 0.9, 0.35)); sword(p.at(0.25, 0, 0.9, -0.35)); p.dot(0, -0.25, 0.08)


@card('exorcist')
def _(p): cross(p.at(-0.45, 0, 0.8)); rays(p.at(-0.45, -0.2), 8, 0.6, 0.85); skull(p.at(0.75, 0.2, 0.5))


@card('bloodthirst')
def _(p):
    p.stroke(V.curve(lambda t: (-1.0 + 2.0 * t, -0.55 + 0.35 * math.sin(t * math.pi)), 0, 1, 16), 0.08)
    for x in (-0.45, 0.45):
        p.poly([(x - 0.2, -0.3), (x + 0.2, -0.3), (x + 0.02, 0.45), (x - 0.02, 0.45)])
    for x in (-0.15, 0.15):
        p.poly([(x - 0.1, -0.22), (x + 0.1, -0.22), (x, 0.0)])
    drops(p, [(-0.45, 0.85), (0.45, 0.95)], 0.22)


@card('crimson_edge')
def _(p):
    sword(p.at(0, 0, 0.95, 0.75))
    drops(p, [(-0.6, 0.55), (-0.85, 0.85), (0.8, -0.65)], 0.22)
    p.ellipse(0, 0, 1.2, 0.85, 0.03, a0=120, a1=300)


@card('executioner')
def _(p): axe(p.at(0.1, 0, 0.95, -0.2)); p.stroke([(-1.2, 0.85), (1.2, 0.85)], 0.06); skull(p.at(-0.85, 0.45, 0.35))


@card('whirl_edge')
def _(p):
    swirl(p.at(0, 0, 1.0), 2.2)
    dagger(p.at(0.85, -0.35, 0.6, 1.2)); dagger(p.at(-0.85, 0.35, 0.6, -1.9))


@card('skill_focus')
def _(p):
    target(p.at(0, 0, 0.8))
    for a in (0, math.pi / 2, math.pi, 1.5 * math.pi):
        p.taper([(math.cos(a) * 1.25, math.sin(a) * 1.0), (math.cos(a) * 0.95, math.sin(a) * 0.75)], 0.08)


@card('skill_flow')
def _(p):
    for k in range(3):
        wave(p.at(0, -0.5 + k * 0.5, 0.9), amp=0.18, w=0.06)
    star(p.at(0.95, -0.75, 0.25))


@card('quick_hands')
def _(p): palm(p.at(-0.2, 0.1, 0.85)); speed_lines(p, 3, 0.45, 1.05, -0.4, 0.4)


@card('parry_master')
def _(p):
    sword(p.at(-0.25, 0, 0.9, 0.6)); sword(p.at(0.3, 0, 0.9, -0.6))
    star(p.at(0.02, -0.5, 0.3), n=4, r0=0.25)
    rays(p.at(0.02, -0.5), 8, 0.4, 0.65)


@card('iron_wall')
def _(p):
    for r in range(3):
        for c in range(4):
            x = -1.0 + c * 0.55 + (0.27 if r % 2 else 0)
            p.outline([(x, -0.55 + r * 0.4), (x + 0.5, -0.55 + r * 0.4), (x + 0.5, -0.2 + r * 0.4), (x, -0.2 + r * 0.4)], 0.05)
    shield(p.at(0, 0.05, 0.45))


@card('steady_guard')
def _(p): shield(p.at(0, 0, 0.95)); p.stroke([(-0.25, 0.0), (0.25, 0.0)], 0.07); p.stroke([(0, -0.25), (0, 0.25)], 0.07)


@card('awaken_soul')
def _(p):
    flame(p.at(0, 0.0, 0.9))
    for a in (-2.6, -1.57, -0.5):
        p.taper([(math.cos(a) * 1.0, math.sin(a) * 1.0), (math.cos(a) * 1.25, math.sin(a) * 1.2)], 0.06)


@card('endless_awaken')
def _(p):
    p.stroke(V.curve(lambda t: (math.sin(t) * 1.0, math.sin(t) * math.cos(t) * 1.1), 0, 2 * math.pi, 40), 0.07)
    flame(p.at(0, 0, 0.3))


@card('kill_rush')
def _(p): skull(p.at(-0.5, 0, 0.6)); boot(p.at(0.6, 0, 0.6)); speed_lines(p, 3, 0.05, 0.25, -0.4, 0.35)


@card('battle_heat')
def _(p): sword(p.at(0, 0.1, 0.85)); flame(p.at(-0.6, 0.35, 0.45)); flame(p.at(0.6, 0.35, 0.45))


@card('reaper')
def _(p):
    p.stroke([(0.3, 1.0), (-0.1, -0.9)], 0.07)
    p.taper(V.curve(lambda t: (-0.1 - 1.0 * t, -0.9 + 0.5 * t * t), 0, 1, 12), 0.2)
    footprint(p.at(0.9, 0.5, 0.6)); footprint(p.at(1.25, -0.1, 0.6, 0.2), v=150)


@card('counter_breath')
def _(p): shield(p.at(-0.35, 0, 0.8)); heart(p.at(0.75, 0, 0.45), fill=True)


@card('battle_trance')
def _(p):
    eye(p.at(0, -0.1, 0.85))
    for s in (-1, 1):
        p.stroke(V.curve(lambda t: (s * (0.3 + t * 0.9), 0.4 + 0.3 * math.sin(t * 8)), 0, 1, 14), 0.04)


@card('sword_saint')
def _(p):
    sword(p.at(0, 0.1, 0.95))
    p.ellipse(0, -0.25, 0.55, 0.18, 0.04)
    for a in (-2.8, -2.2, -0.9, -0.3):
        p.taper([(math.cos(a) * 0.7, -0.2 + math.sin(a) * 0.6), (math.cos(a) * 1.15, -0.2 + math.sin(a) * 0.95)], 0.06)


@card('lancer')
def _(p): spear(p.at(-0.2, 0, 1.0, 1.1)); speed_lines(p, 3, -1.2, -0.65, 0.2, 0.25)


@card('berserker')
def _(p): axe(p.at(-0.45, 0, 0.85, -0.4)); axe(p.at(0.45, 0, 0.85, 0.4)); p.dot(0, 0.75, 0.08)


@card('brawler')
def _(p): fist(p.at(-0.55, 0, 0.7)); fist(p.at(0.65, 0.1, 0.65, math.pi)); star(p.at(0.05, -0.55, 0.22))


@card('open_palm')
def _(p): palm(p.at(0, 0.1, 0.85)); p.ellipse(0, -0.1, 1.05, 0.95, 0.035, a0=200, a1=340); p.ellipse(0, -0.1, 1.3, 1.1, 0.03, a0=210, a1=330)


@card('moon_stalker')
def _(p): moon(p.at(0.65, -0.35, 0.55)); footprint(p.at(-0.7, 0.45, 0.5, -0.4)); footprint(p.at(-0.15, 0.15, 0.5, -0.2))


@card('ambusher')
def _(p):
    for x in (-0.9, -0.3, 0.3, 0.9):
        p.taper([(x, 0.95), (x + 0.1, 0.1), (x - 0.05, -0.6)], 0.12)
    eye(p.at(0, -0.1, 0.45))


@card('tough_body')
def _(p): pillar(p.at(0, 0, 0.95))


@card('steel_body')
def _(p):
    p.outline([(-0.6, -0.8), (0.6, -0.8), (0.75, -0.3), (0.55, 0.85), (-0.55, 0.85), (-0.75, -0.3)], 0.07)
    p.stroke([(0, -0.8), (0, 0.85)], 0.04)
    for y in (-0.2, 0.25):
        p.stroke([(-0.5, y), (0.5, y)], 0.035)


@card('colossus')
def _(p):
    mountain(p.at(0, 0.05, 0.95))
    p.ellipse(0, -0.95, 0.15, 0.15, 0.05)


@card('thick_hide')
def _(p):
    for k in range(4):
        for j in range(3):
            p.ellipse(-0.75 + k * 0.5, -0.55 + j * 0.5, 0.25, 0.2, 0.045, a0=0, a1=180)


@card('regenerator')
def _(p):
    heart(p.at(0, 0.05, 0.75))
    p.stroke(V.curve(lambda t: (math.cos(t) * 1.05, math.sin(t) * 0.95), 0.4, 2 * math.pi - 0.3, 30), 0.04)
    p.poly([(1.0, 0.15), (1.15, 0.45), (0.85, 0.4)])


@card('troll_blood')
def _(p): drop(p.at(0, 0, 0.95)); p.stroke([(0, -0.1), (0, 0.6)], 0.07, v=0); p.stroke([(-0.3, 0.25), (0.3, 0.25)], 0.07, v=0)


@card('good_healer')
def _(p):
    p.poly([(-0.15, -0.7), (0.15, -0.7), (0.15, -0.15), (0.7, -0.15), (0.7, 0.15), (0.15, 0.15), (0.15, 0.7), (-0.15, 0.7), (-0.15, 0.15), (-0.7, 0.15), (-0.7, -0.15), (-0.15, -0.15)])
    p.ellipse(0, 0, 0.95, 0.95, 0.04)


@card('fire_skin')
def _(p): flame(p.at(0, 0.05, 0.8)); shield(p.at(0, 0.1, 1.05), v=160)


@card('cat_landing')
def _(p):
    p.outline([(-0.4, -0.15), (-0.35, -0.65), (-0.15, -0.35), (0.15, -0.35), (0.35, -0.65), (0.4, -0.15), (0.3, 0.35), (-0.3, 0.35)], 0.06)
    p.dot(-0.15, -0.05, 0.05); p.dot(0.15, -0.05, 0.05)
    p.stroke([(-1.0, 0.85), (1.0, 0.85)], 0.06)
    for x in (-0.3, 0.3):
        p.stroke([(x, 0.45), (x, 0.75)], 0.05)


@card('arrow_sense')
def _(p):
    arrow(p.at(0.25, -0.45, 0.6)); arrow(p.at(0.4, 0.4, 0.6, 0.15))
    eye(p.at(-0.85, 0, 0.45))


@card('blast_ward')
def _(p):
    star(p.at(0.4, 0, 0.75), n=8, r0=0.45)
    shield(p.at(-0.65, 0.05, 0.75))


@card('monster_hide')
def _(p):
    claw(p.at(0, 0, 0.8))
    shield(p.at(0, 0, 1.08), v=150)


@card('duel_scars')
def _(p):
    p.ellipse(0, 0, 0.75, 0.85, 0.06)
    p.stroke([(-0.45, -0.5), (0.35, 0.45)], 0.07)
    for k in range(4):
        x, y = -0.3 + k * 0.2, -0.35 + k * 0.24
        p.stroke([(x - 0.12, y + 0.1), (x + 0.12, y - 0.1)], 0.035)


@card('thorn_skin')
def _(p):
    p.ellipse(0, 0, 0.55, 0.55, 0.07)
    for i in range(10):
        a = i * 2 * math.pi / 10
        p.poly([(math.cos(a - 0.15) * 0.55, math.sin(a - 0.15) * 0.55), (math.cos(a) * 1.0, math.sin(a) * 1.0), (math.cos(a + 0.15) * 0.55, math.sin(a + 0.15) * 0.55)])


@card('iron_will')
def _(p):
    for s in (-1, 1):
        p.outline([(s * 0.1, -0.9), (s * 0.4, -0.9), (s * 0.45, 0.6), (s * 0.75, 0.85), (s * 0.1, 0.85)], 0.06)
    p.stroke([(-1.2, 0.95), (1.2, 0.95)], 0.07)
    for x in (-1.0, 1.0):
        p.taper([(x * 1.4, -0.2), (x * 0.9, -0.2)], 0.07)


@card('second_wind')
def _(p):
    lungs(p.at(-0.2, 0.05, 0.75))
    for y in (-0.35, 0.15):
        p.taper(V.curve(lambda t: (0.55 + 0.6 * t, y + 0.1 * math.sin(t * 6)), 0, 1, 10), 0.07)


@card('marathon')
def _(p):
    footprint(p.at(-0.9, 0.45, 0.5, 0.9)); footprint(p.at(-0.3, 0.05, 0.5, 1.2)); footprint(p.at(0.3, 0.35, 0.5, 0.9)); footprint(p.at(0.9, -0.05, 0.5, 1.2))
    p.stroke([(-1.3, 0.95), (1.3, 0.95)], 0.04)


@card('nimble')
def _(p): feather(p.at(0, 0, 0.95)); speed_lines(p, 2, -1.3, -0.75, -0.5, 0.5)


@card('wind_runner')
def _(p):
    boot(p.at(0.15, 0, 0.75))
    for y in (-0.55, -0.1, 0.35):
        p.taper(V.curve(lambda t: (-1.3 + 0.9 * t, y + 0.08 * math.sin(t * 6)), 0, 1, 10), 0.08)


@card('evasive')
def _(p):
    arrow(p.at(0, -0.1, 0.9))
    p.ellipse(0.05, 0.55, 0.3, 0.3, 0.06)
    p.stroke(V.curve(lambda t: (0.05 - 0.6 * t, 0.85 + 0.0 * t), 0, 1, 4), 0.06)


@card('phantom')
def _(p):
    for k, v in ((0, 90), (1, 160), (2, 255)):
        x = -0.75 + k * 0.6
        p.ellipse(x, -0.55, 0.2, 0.2, 0.05, v=v)
        p.outline([(x - 0.3, -0.25), (x + 0.3, -0.25), (x + 0.35, 0.8), (x - 0.35, 0.8)], 0.05, v=v)


@card('firm_stance')
def _(p):
    shield(p.at(0, -0.1, 0.75))
    footprint(p.at(-0.55, 0.75, 0.45, 1.57)); footprint(p.at(0.55, 0.75, 0.45, -1.57))


@card('last_stand')
def _(p):
    p.stroke([(0, 0.95), (0, -0.95)], 0.07)
    p.outline([(0, -0.95), (0.85, -0.7), (0.0, -0.4)], 0.06)
    p.stroke([(-0.6, 0.95), (0.6, 0.95)], 0.08)
    p.stroke([(0.15, -0.7), (0.35, -0.6), (0.2, -0.5)], 0.03)


@card('stone_heart')
def _(p):
    heart(p.at(0, 0, 0.9))
    for (a, b) in (((-0.4, -0.4), (0.0, 0.0)), ((0.0, 0.0), (0.35, -0.3)), ((0.0, 0.0), (0.05, 0.5))):
        p.stroke([a, b], 0.035)


@card('deep_lungs')
def _(p): lungs(p.at(0, 0.05, 0.8)); bubble(p, -0.95, -0.6, 0.12); bubble(p, 1.0, -0.3, 0.16); bubble(p, 0.9, -0.85, 0.09)


@card('seal_swim')
def _(p): fish(p.at(-0.1, -0.15, 0.85)); wave(p.at(0, 0.6, 0.95), amp=0.1, w=0.05); wave(p.at(0, 0.9, 0.8), amp=0.08, w=0.04)


@card('miner_arm')
def _(p): pickaxe(p.at(0, 0, 0.9)); gem(p.at(-0.85, 0.5, 0.35)); rays(p.at(-0.85, 0.5), 4, 0.35, 0.5)


@card('deep_miner')
def _(p):
    pickaxe(p.at(-0.4, -0.1, 0.75))
    for x, y in ((0.55, 0.4), (0.85, -0.1), (0.95, 0.65)):
        gem(p.at(x, y, 0.28))
    p.stroke([(-1.3, 0.95), (1.3, 0.95)], 0.05)


@card('long_arms')
def _(p):
    p.stroke([(-1.2, 0.3), (0.6, -0.2)], 0.09)
    palm(p.at(0.85, -0.3, 0.45, 1.3))
    p.outline([(-1.3, -0.85), (-0.85, -0.85), (-0.85, -0.4), (-1.3, -0.4)], 0.05)


@card('architect')
def _(p):
    for r in range(3):
        for c in range(3 - r):
            x, y = -0.9 + c * 0.5 + r * 0.25, 0.5 - r * 0.45
            p.outline([(x, y), (x + 0.45, y), (x + 0.45, y + 0.4), (x, y + 0.4)], 0.05)
    hammer(p.at(0.9, -0.2, 0.5, 0.6))


@card('lucky')
def _(p):
    for a in range(4):
        r = a * math.pi / 2
        p.ellipse(math.cos(r) * 0.32, math.sin(r) * 0.32 - 0.15, 0.3, 0.3, 0.06)
    p.stroke([(0, -0.15), (0.25, 0.95)], 0.06)


@card('treasure_nose')
def _(p):
    coin(p.at(-0.45, 0.35, 1.0)); coin(p.at(0.25, 0.5, 0.9)); coin(p.at(-0.05, -0.15, 0.8))
    for k in range(3):
        p.stroke(V.curve(lambda t: (0.6 + 0.5 * t, -0.6 + k * 0.25 + 0.05 * math.sin(t * 6)), 0, 1, 8), 0.035)


@card('fortune_child')
def _(p):
    star(p.at(0, -0.1, 0.65))
    for x, y in ((-0.9, 0.55), (0.9, 0.55), (-0.85, -0.6), (0.85, -0.6)):
        star(p.at(x, y, 0.2))
    coin(p.at(0, 0.8, 0.5))


@card('scholar')
def _(p): book(p.at(0, 0.2, 0.85)); p.stroke([(0.6, -0.95), (0.3, -0.35)], 0.05); p.dot(0.6, -0.98, 0.06)


@card('sage')
def _(p): book(p.at(0, 0.45, 0.65)); brain(p.at(0, -0.55, 0.45)); rays(p.at(0, -0.55), 7, 0.45, 0.7, math.pi, 2 * math.pi)


@card('adventurer')
def _(p):
    p.outline([(-1.0, -0.7), (-0.35, -0.85), (0.35, -0.7), (1.0, -0.85), (1.0, 0.75), (0.35, 0.9), (-0.35, 0.75), (-1.0, 0.9)], 0.06)
    p.stroke([(-0.35, -0.85), (-0.35, 0.75)], 0.03); p.stroke([(0.35, -0.7), (0.35, 0.9)], 0.03)
    p.stroke(V.curve(lambda t: (-0.75 + 1.3 * t, 0.4 - 0.7 * t + 0.25 * math.sin(t * 7)), 0, 1, 14), 0.035)
    p.stroke([(0.45, -0.45), (0.7, -0.2)], 0.05); p.stroke([(0.7, -0.45), (0.45, -0.2)], 0.05)


@card('legend_seeker')
def _(p):
    star(p.at(0.55, -0.5, 0.35))
    p.stroke(V.curve(lambda t: (-1.2 + 1.6 * t, 0.85 - 1.2 * t * t), 0, 1, 14), 0.05)
    footprint(p.at(-0.95, 0.7, 0.4, 0.6)); footprint(p.at(-0.45, 0.4, 0.4, 0.8))


@card('mountain_goat')
def _(p):
    mountain(p.at(0, 0.15, 0.85))
    p.stroke(V.curve(lambda t: (0.3 + 0.35 * math.cos(t), -0.85 + 0.35 * math.sin(t)), math.pi, 2.3 * math.pi, 14), 0.06)


@card('high_jumper')
def _(p):
    p.stroke(V.curve(lambda t: (-1.2 + 2.4 * t, 0.8 - 2.6 * t * (1 - t) * 1.2), 0, 1, 20), 0.05)
    boot(p.at(0, -0.6, 0.45))
    p.stroke([(-1.3, 0.9), (1.3, 0.9)], 0.06)


@card('soft_steps')
def _(p):
    footprint(p.at(-0.6, 0.3, 0.6, 0.3), v=130); footprint(p.at(0.1, -0.1, 0.6, 0.3), v=180); footprint(p.at(0.8, -0.45, 0.6, 0.3))
    p.dot(-1.1, -0.6, 0.04); p.dot(1.15, 0.6, 0.04)


@card('night_owl')
def _(p):
    p.ellipse(0, 0.1, 0.7, 0.8, 0.07)
    p.ellipse(-0.28, -0.1, 0.22, 0.22, 0.05); p.ellipse(0.28, -0.1, 0.22, 0.22, 0.05)
    p.dot(-0.28, -0.1, 0.08); p.dot(0.28, -0.1, 0.08)
    p.poly([(-0.08, 0.1), (0.08, 0.1), (0, 0.3)])
    p.stroke([(-0.5, -0.6), (-0.65, -0.95)], 0.06); p.stroke([(0.5, -0.6), (0.65, -0.95)], 0.06)
    moon(p.at(1.25, -0.6, 0.3))


@card('diver')
def _(p):
    p.ellipse(0, -0.1, 0.6, 0.55, 0.07)
    p.ellipse(0, -0.1, 0.35, 0.3, 0.05)
    p.stroke([(0.55, 0.15), (0.95, 0.65)], 0.06)
    bubble(p, 0.95, -0.55, 0.13); bubble(p, 1.2, -0.85, 0.09)
    wave(p.at(0, 0.85, 1.0), amp=0.08, w=0.04)


@card('forest_child')
def _(p): tree(p.at(-0.5, 0.05, 0.85)); tree(p.at(0.4, 0.15, 0.7)); leaf(p.at(1.1, -0.5, 0.3, 0.6))


@card('bookworm')
def _(p):
    for k in range(4):
        y = 0.75 - k * 0.32
        p.outline([(-0.8 + k * 0.08, y - 0.25), (0.8 - k * 0.05, y - 0.25), (0.8 - k * 0.05, y), (-0.8 + k * 0.08, y)], 0.05)
    p.stroke(V.curve(lambda t: (0.3 + 0.6 * t, -0.65 - 0.1 * math.sin(t * 9)), 0, 1, 12), 0.08)


@card('alchemy_genius')
def _(p):
    p.ellipse(0, 0, 0.95, 0.95, 0.05)
    star(p.at(0, 0, 0.9), n=6, r0=0.5, fill=False)
    p.ellipse(0, 0, 0.3, 0.3, 0.04)
    palm(p.at(0, 0.05, 0.25))


@card('truth_seeker')
def _(p):
    p.outline([(-0.7, 0.9), (-0.7, -0.4), (0, -0.95), (0.7, -0.4), (0.7, 0.9)], 0.07)
    eye(p.at(0, 0.0, 0.45))
    p.stroke([(0, 0.4), (0, 0.9)], 0.04)


@card('night_noble')
def _(p): crown(p.at(0, 0.15, 0.7)); moon(p.at(0, -0.75, 0.3))


@card('blood_lord')
def _(p):
    cup(p.at(0, 0.05, 0.85))
    p.poly([(-0.45, -0.55), (0.45, -0.55), (0.35, -0.2), (-0.35, -0.2)], 160)
    drops(p, [(0.85, 0.4), (-0.85, 0.6)], 0.2)
    crown(p.at(0, -0.95, 0.3))


@card('trainee_grit')
def _(p):
    p.outline([(-0.35, -0.6), (0.35, -0.6), (0.5, 0.75), (-0.5, 0.75)], 0.07)
    p.stroke([(0, -0.6), (0, -0.95)], 0.06)
    for y in (-0.2, 0.2):
        p.stroke([(-0.42, y), (0.42, y)], 0.035)
    fist(p.at(0.95, -0.1, 0.4, math.pi))


@card('beast_senses')
def _(p):
    p.outline([(-0.6, 0.4), (-0.75, -0.75), (-0.2, -0.35), (0.2, -0.35), (0.75, -0.75), (0.6, 0.4), (0, 0.85)], 0.07)
    p.ellipse(-0.25, 0.0, 0.12, 0.08, 0.05); p.ellipse(0.25, 0.0, 0.12, 0.08, 0.05)
    p.dot(0, 0.45, 0.07)


@card('blood_awakening')
def _(p):
    drop(p.at(0, 0.1, 0.9))
    p.ellipse(0, 0.25, 0.18, 0.12, 0.04, v=0); p.dot(0, 0.25, 0.06, v=0)
    rays(p.at(0, 0.1), 7, 0.75, 1.0, -math.pi, 0)


@card('human_will')
def _(p):
    p.ellipse(0, -0.55, 0.25, 0.25, 0.06)
    p.stroke([(0, -0.3), (0, 0.4)], 0.07)
    p.stroke([(0, -0.1), (-0.55, -0.6)], 0.06); p.stroke([(0, -0.1), (0.55, -0.6)], 0.06)
    p.stroke([(0, 0.4), (-0.35, 0.9)], 0.06); p.stroke([(0, 0.4), (0.35, 0.9)], 0.06)
    star(p.at(0, -1.0, 0.18))


@card('red_core')
def _(p):
    p.ellipse(0, 0, 0.55, 0.55, 0.07)
    star(p.at(0, 0, 0.45), n=6, r0=0.2)
    for i in range(6):
        a = i * math.pi / 3 + 0.3
        p.stroke(V.curve(lambda t: (math.cos(a + t * 0.5) * (0.65 + t * 0.4), math.sin(a + t * 0.5) * (0.65 + t * 0.4)), 0, 1, 6), 0.035)


@card('holy_mark')
def _(p): palm(p.at(0, 0.15, 0.85)); cross(p.at(0, 0.15, 0.22)); rays(p.at(0, 0.0), 9, 1.0, 1.2, math.pi, 2 * math.pi)


@card('ripple_breath')
def _(p):
    for r in (0.25, 0.5, 0.75, 1.0):
        p.ellipse(0, 0, r * 1.2, r * 0.8, 0.045)
    p.dot(0, 0, 0.12)
    bolt(p.at(0.9, -0.6, 0.25))


@card('piercing_eye')
def _(p): eye(p.at(-0.15, 0, 0.8)); arrow(p.at(0.6, 0, 0.5)); rays(p.at(-0.15, 0), 6, 0.55, 0.75, math.pi * 1.1, math.pi * 1.9)


@card('open_circuit')
def _(p):
    for x, y in ((-0.8, -0.5), (0.8, -0.5), (-0.6, 0.6), (0.6, 0.6), (0, -0.85)):
        p.ellipse(x, y, 0.1, 0.1, 0.04)
        p.stroke([(x * 0.85, y * 0.85), (x * 0.3, y * 0.3)], 0.035)
    p.ellipse(0, 0, 0.3, 0.3, 0.06); p.dot(0, 0, 0.12)
    p.stroke([(-0.8, -0.5), (-0.8, 0.0), (-0.6, 0.6)], 0.035)


@card('wind_mantle')
def _(p):
    p.outline([(-0.25, -0.85), (0.25, -0.85), (0.75, 0.75), (0.3, 0.55), (0, 0.85), (-0.3, 0.55), (-0.75, 0.75)], 0.07)
    for y in (-0.45, 0.05, 0.5):
        p.taper(V.curve(lambda t: (0.85 + 0.5 * t, y + 0.08 * math.sin(t * 6)), 0, 1, 8), 0.07)


@card('vacuum_blade')
def _(p):
    p.taper(V.curve(lambda t: (-1.2 + 2.4 * t, 0.5 - 0.9 * math.sin(t * math.pi)), 0, 1, 20), 0.2)
    p.taper(V.curve(lambda t: (-0.9 + 1.8 * t, 0.75 - 0.8 * math.sin(t * math.pi)), 0, 1, 16), 0.1)
    swirl(p.at(0.95, 0.55, 0.45), 1.3)


@card('storm_heart')
def _(p): tornado(p.at(0, 0, 0.95)); heart(p.at(0, 0.05, 0.3), fill=True)


@card('warrior_pride')
def _(p):
    p.outline([(-0.5, -0.4), (0.5, -0.4), (0.4, 0.4), (-0.4, 0.4)], 0.06)
    p.stroke([(-0.5, -0.4), (-0.75, -0.95), (-0.25, -0.65), (0, -1.0), (0.25, -0.65), (0.75, -0.95), (0.5, -0.4)], 0.06)
    p.ellipse(0, 0.0, 0.15, 0.15, 0.04)
    for s in (-1, 1):
        p.taper(V.curve(lambda t: (s * (0.5 + 0.6 * t), 0.2 + 0.5 * t), 0, 1, 8), 0.08)


# ═════════ 유니크 · 직업 카드 (직접 만든 상징 조합) ═════════
@card('tr_basics')
def _(p): fist(p.at(-0.3, 0, 0.75)); fist(p.at(0.45, 0.05, 0.6, math.pi)); speed_lines(p, 3, -1.1, -0.85, -0.35, 0.35)


@card('tr_sweat')
def _(p): drops(p, [(-0.5, -0.4), (0.0, -0.7), (0.5, -0.35)], 0.3); star(p.at(0, 0.55, 0.3))


@card('tr_breakfall')
def _(p):
    p.stroke(V.curve(lambda t: (-0.9 + 1.8 * t, -0.7 + 1.2 * t ** 2), 0, 1, 12), 0.06)
    p.ellipse(0.55, 0.55, 0.32, 0.2, 0.06)
    p.stroke([(-1.0, 0.85), (1.0, 0.85)], 0.05)


@card('al_exchange')
def _(p): scale(p.at(0, 0, 0.95)); p.ellipse(0, 0, 1.0, 1.0, 0.035, a0=200, a1=340)


@card('al_deconstruct')
def _(p):
    p.ellipse(0, 0, 0.9, 0.9, 0.05)
    p.outline([(0, -0.9), (0.78, 0.45), (-0.78, 0.45)], 0.05)
    for a in (-90, 30, 150):
        r = math.radians(a)
        p.dot(math.cos(r) * 0.9, math.sin(r) * 0.9, 0.1)
    p.dot(0, 0, 0.12)


@card('al_earth')
def _(p): mountain(p.at(0, 0.15, 0.95)); palm(p.at(0, -0.55, 0.32))


@card('al_clap')
def _(p):
    palm(p.at(-0.3, 0.1, 0.7, 0.25)); palm(p.at(0.3, 0.1, 0.7, -0.25))
    rays(p.at(0, -0.6), 7, 0.25, 0.5, -math.pi, 0)


@card('al_toll')
def _(p):
    p.outline([(-0.55, 0.95), (-0.55, -0.45), (0, -0.95), (0.55, -0.45), (0.55, 0.95)], 0.07)
    p.stroke([(0, -0.95), (0, 0.95)], 0.04)
    p.stroke([(0.8, -0.2), (1.05, 0.1), (0.8, 0.4)], 0.05)
    drop(p.at(0.95, 0.7, 0.3))


@card('vm_night_life')
def _(p): moon(p.at(-0.25, -0.1, 0.85)); heart(p.at(0.55, 0.35, 0.4), fill=True)


@card('vm_finger_drink')
def _(p):
    for k, x in enumerate((-0.45, -0.15, 0.15, 0.45)):
        p.taper([(x, 0.9), (x * 0.8, -0.25 - (0.15 if k in (1, 2) else 0))], 0.1)
    drops(p, [(-0.35, -0.65), (0.25, -0.8)], 0.22)


@card('vm_beyond_human')
def _(p): mask(p.at(0, -0.05, 0.85)); fang(p.at(0, 0.75, 0.35))


@card('ph_boiling')
def _(p):
    flame(p.at(0, -0.1, 0.8))
    for x in (-0.6, 0.0, 0.6):
        p.ellipse(x, 0.75, 0.12, 0.12, 0.04)


@card('ph_cool_tears')
def _(p):
    p.ellipse(-0.35, -0.2, 0.22, 0.12, 0.05); p.ellipse(0.35, -0.2, 0.22, 0.12, 0.05)
    drops(p, [(-0.35, 0.3), (-0.4, 0.75), (0.35, 0.35)], 0.22)
    rays(p.at(0, -0.2), 5, 0.75, 1.0, math.pi * 1.15, math.pi * 1.85)


@card('pw_wind_mode')
def _(p): tornado(p.at(0.15, 0, 0.9)); speed_lines(p, 3, -1.1, -0.6, -0.4, 0.4)


@card('pw_wind_eyes')
def _(p):
    p.stroke(V.curve(lambda t: (-0.9 + 1.8 * t, 0.15 * math.sin(t * math.pi)), 0, 1, 16), 0.08)
    for k in range(3):
        p.stroke(V.curve(lambda t: (-0.9 + 1.8 * t, -0.35 - k * 0.22 - 0.1 * math.sin(t * math.pi * 2 + k)), 0, 1, 16), 0.035)


@card('pl_radiant_blade')
def _(p):
    p.poly([(-0.85, 0.75), (0.8, -0.85), (0.95, -0.7), (-0.7, 0.9)])
    rays(p.at(0.85, -0.8), 8, 0.2, 0.45)


@card('pl_schemer')
def _(p): brain(p.at(0, -0.1, 0.8)); star(p.at(0.85, -0.75, 0.22))


@card('ul_perfect')
def _(p): sun(p.at(0, 0, 0.55)); p.ellipse(0, 0, 1.0, 1.0, 0.04)


@card('ul_all_life')
def _(p): wing(p.at(-0.25, -0.15, 0.7)); fish(p.at(0.55, 0.55, 0.35)); leaf(p.at(0.75, -0.45, 0.35))


@card('pr_faith')
def _(p): cross(p.at(0, 0, 0.85)); rays(p.at(0, 0), 10, 1.0, 1.25)


@card('pr_key_drill')
def _(p):
    for a in (-0.35, 0, 0.35):
        sword(p.at(math.sin(a) * 0.4, 0.1, 0.85, a))


@card('pr_discipline')
def _(p): book(p.at(0, 0.25, 0.7)); cross(p.at(0, -0.65, 0.3))


@card('pb_baji')
def _(p): palm(p.at(-0.15, 0, 0.85)); speed_lines(p, 3, 0.55, 1.05, -0.4, 0.4)


@card('pb_command_seals')
def _(p):
    p.outline([(-0.4, 1.0), (-0.45, -0.1), (0.4, -0.1), (0.35, 1.0)], 0.06)
    for k in range(3):
        y = -0.35 - k * 0.25
        p.stroke(V.curve(lambda t: (-0.55 + 1.1 * t, y - 0.12 * math.sin(t * math.pi)), 0, 1, 10), 0.06)


@card('pf_all_evil')
def _(p):
    sun(p.at(0, -0.3, 0.6))
    for x in (-0.6, -0.2, 0.25, 0.65):
        p.taper([(x, 0.25), (x + 0.05, 0.95)], 0.09)


@card('pf_still_heart')
def _(p): heart(p.at(0, 0, 0.85)); p.stroke([(-0.75, 0.05), (0.75, 0.05)], 0.05)


@card('pk_seventh')
def _(p):
    p.outline([(-0.95, -0.25), (0.6, -0.25), (0.95, 0), (0.6, 0.25), (-0.95, 0.25)], 0.07)
    p.stroke([(-0.3, -0.25), (-0.3, 0.25)], 0.05); p.stroke([(0.1, -0.25), (0.1, 0.25)], 0.05)
    cross(p.at(-0.65, -0.65, 0.22))


@card('pk_key_thrower')
def _(p):
    for k in range(5):
        a = -0.8 + k * 0.4
        dagger(p.at(math.sin(a) * 0.55, 0.2 - math.cos(a) * 0.25, 0.7, a))


@card('ps_machine')
def _(p): gear(p.at(0.35, 0.2, 0.85)); fist(p.at(-0.45, -0.35, 0.5))


@card('ps_human_hand')
def _(p): fist(p.at(0, 0.05, 0.95)); cross(p.at(0.65, -0.7, 0.22)); rays(p.at(0.2, 0.05), 6, 0.85, 1.1, -0.9, 0.9)
