"""뱀파이어 계열 · 신부 이동기 모션 (job/vampire/VampTravel · job/priest/PriestTravel)
  뱀파이어 · 기둥 속 사내 · 완전생물 공통: 앞으로 빠른 대시 · 위로 큰 도약 · 착지   신부: 질주 (되풀이) · 벽 뛰어넘기
  python tools/remake_vampire_move.py [이름 ...]"""
import sys
WANTED = tuple(sys.argv[1:]); sys.argv = sys.argv[:1] + ['-']
from remake_alchemist_skills import *
def want(n): return not WANTED or n in WANTED
def hold(n, L, keys, **kw):
    m = build(n, L, keys, write=False, **kw); m['hold'] = True; dump(m, n)
def B(yaw, lean, pos=(0, 0, 0), w=3, c=4, head=('look', (0, 20, -40)), hy=1): return dict(hip=hip(lean_to(yaw, lean), pos), waist=(w, yaw * -.3 * hy, 0), chest=(c, yaw * -.6 * hy, 0), head=head)
def swap(m, on, off): return dict(rf=on, lf=off) if m > 0 else dict(rf=off, lf=on)
def arms(m, near, far): return dict(rh=near, lh=far) if m > 0 else dict(rh=far, lh=near)
def S(m, x, y, z, bend=-20, p=(1, -.4, .4)): return sh(x * m, y, z, (p[0] * m, p[1], p[2]), bend)
def loop(n, L, a, b, ts, **kw):
    """a · b = 왼오른 거울 반 바퀴, ts = 반 바퀴 안 시각"""
    ks = [(t, p) for t, p in zip(ts, a)] + [(L / 2 + t, p) for t, p in zip(ts, b)] + [(L, a[0])]
    build(n, L, ks, loop=True, kind='loco', **{'blend_in': .1, **kw})

def ang(p): return p.copy(head=tuple(A.resolve(p)[0]['Head']['rot'])) if isinstance(p.head[0], str) else p      # 고개를 각도로 (깊이 숙인 자세와 이을 때)

# ── 뱀파이어 · 기둥 속 사내 · 완전생물 (참고 영상에서 읽은 원리: 대시 = 0.1초에 푹 꺼지며 몸을 눕힘 · 앞다리는 가슴 밑에 접고 뒷다리만 끝까지 뻗음 ·
#    팔은 뒤로 젖히지 않고 몸 앞에 말아 넣고 한쪽 어깨를 떨어뜨림 → 앞발을 디디며 일어나 두 걸음에 섬) ──
if want('mv_vm_dash'):
    H = lambda x: (x, -16, 0)
    a = Pose(**B(12, 16, (0, -1.8, 0), head=H(-14)), rh=sh(2.0, -7.8, 1.6, E, -40), lh=sh(-2.0, -7.4, -2.6, EL, -46), lf=at((-2.6, .1, -3.6)), rf=at((3.0, .1, 5.0)))
    d = Pose(hip=hip(lean_to(18, 38, 6), (0, -5.0, -1.0)), waist=(6, -3, 0), chest=(8, -6, 0), head=H(-38), rh=sh(1.8, -6.8, -.6, E, -80), lh=sh(1.6, -4.8, -6.0, EL, -84), lf=at((-2.4, .1, -5.6)), rf=at((3.2, .1, 9.0)))
    g = Pose(hip=hip(lean_to(24, 60, 12), (0, -5.4, -3.2)), waist=(6, -4, 0), chest=(8, -8, 0), head=H(-56), rh=sh(.6, -5.6, -3.4, E, -96), lh=sh(3.6, -3.0, -6.4, EL, -92), lf=at((-1.8, 3.2, -7.4)), rf=at((2.6, 1.8, 13.0)))
    f = Pose(hip=hip(lean_to(26, 66, 13), (0, -3.6, -4.4)), waist=(6, -4, 0), chest=(7, -8, 0), head=H(-60), rh=sh(.4, -5.4, -3.6, E, -98), lh=sh(3.8, -2.8, -6.4, EL, -92), lf=at((-1.6, 4.6, -7.0)), rf=at((2.2, 7.0, 14.6)))
    l = Pose(hip=hip(lean_to(8, 42, 4), (0, -4.6, -2.4)), waist=(5, -2, 0), chest=(6, -4, 0), head=H(-40), rh=sh(2.2, -6.6, -2.0, E, -76), lh=sh(-2.0, -6.2, 1.6, EL, -78), lf=at((-2.0, .1, -5.4)), rf=at((2.4, 5.6, 9.4)))
    k = Pose(hip=hip(lean_to(-8, 26), (0, -2.6, -1.4)), waist=(3, 2, 0), chest=(4, 4, 0), head=(-24, 8, 0), rh=sh(1.4, -6.8, -4.4, E, -66), lh=sh(-2.4, -7.0, 3.4, EL, -58), lf=at((-2.2, .3, 3.6)), rf=at((2.4, 2.6, -3.0)))
    e = Pose(hip=hip(lean_to(-10, 14), (0, -2.0, -.4)), waist=(2, 3, 0), chest=(3, 4, 0), head=(-12, 8, 0), rh=sh(2.0, -7.8, -2.4, E, -44), lh=sh(-2.4, -7.8, 1.8, EL, -36), lf=at((-2.6, .1, 4.6)), rf=at((2.8, .1, -4.4)))
    build('mv_vm_dash', 1.0, [(0, a), (.05, d), (.11, g), (.18, f), (.38, f.copy(hip=hip(lean_to(26, 63, 12), (0, -4.0, -4.2)))), (.47, l), (.57, k), (.69, e), (1.0, ang(RELAX))], blend_in=.04, blend_out=.22)
# 도약: 넓게 앉았다 → 두 다리를 모아 곧게 → 왼무릎만 접고 오른팔만 어깨 높이로 든 채 뜸 (비대칭) · 내려올 땐 두 다리를 아래로 · 아주 깊게 앉으며 착지
def legs(p, r, l, pr, pl): return p.copy(**feet(dict(hip=p.hip, waist=(0, 0, 0), chest=(0, 0, 0)), r, l, pr, pl))
FLOAT = Pose(hip=hip(lean_to(-14, 16, -5), (0, 1, 0)), waist=(5, -4, 0), chest=(8, -8, 0), head=(-20, 18, 0), rh=sh(7.4, 1.2, -1.6, (1, -.8, .2), -62), lh=sh(-5.0, -7.2, 2.0, EL, -24), rf=(4, 0, 3, 8), lf=(-58, 0, -5, 92))
if want('mv_vm_leap'):
    c = legs(Pose(hip=hip(lean_to(-8, 34), (0, -5.2, .4)), waist=(6, -3, 0), chest=(8, -5, 0), head=(-34, 10, 0), rh=sh(4.8, -7.2, 2.6, E, -22), lh=sh(-4.8, -7.2, 2.6, EL, -22)), (4.4, .1, 3.4), (-4.4, .1, -3.2), (20, 0, 8, 60), (-70, 0, -8, 80))
    u = Pose(hip=hip(lean_to(-6, 3), (0, 1.4, -.4)), waist=(-3, -2, 0), chest=(-6, -3, 0), head=(-14, 8, 0), rh=sh(5.2, -7.2, 2.4, E, -10), lh=sh(-5.2, -7.2, 2.4, EL, -10), rf=(6, 0, 1, 4), lf=(2, 0, -1, 6))
    hold('mv_vm_leap', .8, [(0, c), (.05, c.copy(hip=hip(c.hip['rot'], (0, -6.2, .5)))), (.13, u), (.2, u), (.36, FLOAT), (.8, FLOAT.copy(hip=hip(lean_to(-14, 19, -5), (0, 1, 0))))], blend_in=.05)
if want('mv_vm_fall'):
    v = Pose(hip=hip(lean_to(-8, 20), (0, 1, 0)), waist=(4, -2, 0), chest=(6, -4, 0), head=(-4, 8, 0), rh=sh(7.2, -2.6, 1.8, E, -30), lh=sh(-7.0, -3.4, 2.4, EL, -26), rf=(8, 0, 6, 26), lf=(-30, 0, -6, 38))
    hold('mv_vm_fall', .5, [(0, FLOAT), (.24, v), (.5, v)], blend_in=.05)
if want('mv_vm_land'):
    d = Pose(hip=hip(lean_to(-16, 46, -4), (.2, -7.0, .8)), waist=(8, -4, 0), chest=(10, -8, 0), head=(-46, 20, 0), rh=sh(6.6, -3.2, 5.2, E, -18), lh=at((-2.6, .9, -10.6), (-1, .2, .5), -12), lf=at((-4.2, .1, -4.4), (-.7, 0, -1)), rf=at((4.2, .1, 5.4), (.7, 0, -.8)))
    r_ = Pose(hip=hip(lean_to(-4, 22), (.2, -3.4, .4)), waist=(4, 0, 0), chest=(5, 0, 0), head=(-20, 8, 0), rh=sh(3.6, -7.4, 2.2, E, -30), lh=sh(-2.6, -7.6, -3.0, EL, -36), lf=at((-3.6, .1, -3.8), (-.5, 0, -1)), rf=at((3.6, .1, 4.0), (.5, 0, -1)))
    build('mv_vm_land', .85, [(0, d), (.06, d.copy(hip=hip(lean_to(-16, 51, -4), (.2, -8.0, .8)))), (.2, d), (.45, r_), (.85, ang(RELAX))], blend_in=.05, blend_out=.22)

# ── 신부 질주 (원리: 몸을 40° 넘게 숙이고 고개만 앞 · 오른팔은 뒤로 흘려 둔 채 거의 안 움직임 · 왼팔만 낮게 저음 · 뒷다리는 끝까지 뻗고 앞무릎은 높이 — 좌우 비대칭) ──
if want('mv_pr_run'):
    def step(m, y, lift, w):   # m 딛는 발 쪽. 왼팔 w: 앞(-1) ~ 뒤(+1)
        F = lambda x, h_, z: at((x * m, h_, z), (.2 * m, 0, -1))
        return lambda on, off, yaw, lean: Pose(hip=hip(lean_to(yaw, lean), (0, y, -.6)), waist=(5, -yaw * .25, 0), chest=(6, -yaw * .45, 0), head=('look', (0, 17, -40)),
            rh=sh(4.4, -3.6 + lift, 7.0, E, -24), lh=sh(-1.2 - .7 * (w + 1), -6.8 - .3 * w, -1.6 + 4.6 * w, EL, -66 + 8 * w), **swap(m, F(*on), F(*off)))
    def h(m):
        s_ = -m   # 오른발을 디딜 때 왼팔이 앞으로
        return (step(m, -3.4, -.3, .1 * s_)((1.9, .1, -2.4), (-1.9, 7.4, 6.0), 14 + 1 * m, 41), step(m, -2.3, .2, .75 * s_)((1.9, .7, 6.8), (-1.9, 6.8, -4.6), 14 + 2 * m, 45), step(m, -1.9, .4, 1.0 * s_)((1.9, 5.4, 10.6), (-1.9, 3.0, -7.8), 14 + 2.5 * m, 42))
    loop('mv_pr_run', .5, h(1), h(-1), (0, .08, .165), blend_in=.12)
OVER = Pose(hip=hip(lean_to(12, 34, 4), (0, 1.2, -.6)), waist=(6, -3, 0), chest=(8, -5, 0), head=(-34, -10, 0), rh=sh(5.6, -4.2, 5.2, E, -26), lh=sh(-1.6, -3.8, -6.6, EL, -66), rf=(-34, 0, 8, 98), lf=(-86, 0, -4, 98))
if want('mv_pr_jump'):   # 달리던 발로 차고 오름: 왼무릎을 가슴까지, 오른다리는 뒤로 곧게 → 두 무릎을 당겨 벽 위를 넘음
    u = Pose(hip=hip(lean_to(10, 10, 3), (0, .8, -.8)), waist=(-2, -3, 0), chest=(-3, -5, 0), head=(-18, -8, 0), rh=sh(3.4, -6.6, 5.4, E, -20), lh=sh(-1.2, 1.4, -7.4, EL, -56), rf=(20, 0, 2, 4), lf=(-92, 0, -3, 96))
    hold('mv_pr_jump', .8, [(0, u), (.08, u.copy(hip=hip(lean_to(10, 6, 3), (0, 1.6, -.8)))), (.22, u), (.46, OVER), (.8, OVER)], blend_in=.07)
if want('mv_pr_fall'):   # 내려옴: 왼발부터 아래로 뻗어 디딜 준비, 두 팔은 옆으로 균형
    v = Pose(hip=hip(lean_to(8, 22), (0, 1, 0)), waist=(4, -2, 0), chest=(4, -4, 0), head=(-10, -6, 0), rh=sh(6.6, -3.4, 4.0, E, -28), lh=sh(-6.2, -4.0, -1.4, EL, -36), rf=(16, 0, 4, 46), lf=(-36, 0, -4, 24))
    hold('mv_pr_fall', .5, [(0, OVER), (.22, v), (.5, v)], blend_in=.06)
print('경고:', {k: v for k, v in A.WARN.items() if v})
