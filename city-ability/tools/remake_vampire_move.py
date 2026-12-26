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

def crouch(yaw, lean, rh, lh, pos=(0, -5.6, .4)): return Pose(**B(yaw, lean, pos, 6, 8), rh=rh, lh=lh, rf=at((3.4, .1, 4.6), (.5, 0, -1)), lf=at((-3.4, .1, -4.4), (-.5, 0, -1)))
def legs(p, r, l, pr, pl): return p.copy(**feet(dict(hip=p.hip, waist=(0, 0, 0), chest=(0, 0, 0)), r, l, pr, pl))
def launch(n, c, up, fl, hd=(-30, 0, 0)):
    """웅크림 → 폄 → 나는 자세에서 멈춤. 다리는 관절값, 고개는 각도"""
    c = legs(c, (3.4, .1, 4.6), (-3.4, .1, -4.4), (20, 0, 8, 60), (-70, 0, -8, 80)).copy(head=(-34, 0, 0))
    hold(n, .7, [(0, c), (.06, c.copy(hip=hip(c.hip['rot'], (0, -6.6, .6)))), (.16, up), (.26, up), (.46, fl), (.7, fl)], blend_in=.06)
if want('mv_vm_leap'):
    launch('mv_vm_leap', crouch(0, 40, sh(3.2, -6.4, 5.6, E, -20), sh(-3.2, -6.4, 5.6, EL, -20)),
           Pose(**B(0, 20, (0, 1, 0), -2, -4, (-20, 0, 0)), rh=sh(3.6, -7.2, 5.0, E, -14), lh=sh(-3.6, -7.2, 5.0, EL, -14), rf=(20, 0, 4, 14), lf=(6, 0, -4, 10)),
           Pose(**B(0, 34, (0, 1, 0), -2, -4, (-34, 0, 0)), rh=sh(7.6, 1.6, 4.0, E, -24), lh=sh(-7.6, 1.6, 4.0, EL, -24), rf=(-30, 0, 8, 88), lf=(-52, 0, -8, 96)))
if want('mv_vm_land'):
    d = crouch(-14, 38, sh(5.8, -4.6, 4.8, E, -22), at((-2.8, .9, -10.4), (-1, .2, .5), -10), (0, -6.0, .8))
    build('mv_vm_land', .55, [(0, d), (.07, d.copy(hip=hip(lean_to(-14, 42), (0, -6.8, .8)))), (.2, d), (.55, RELAX)], blend_in=.06, blend_out=.2)

if want('mv_vm_dash'):   # 앞으로 빠른 대시: 낮게 웅크렸다 몸을 앞으로 눕히며 두 팔을 뒤로
    a = Pose(**B(0, 44, (0, -4.4, 0), 6, 8, (-40, 0, 0)), rh=sh(2.6, -6.6, 5.4, E, -24), lh=sh(-2.6, -6.6, 5.4, EL, -24), rf=(24, 0, 5, 40), lf=(-74, 0, -5, 74))
    b = Pose(**B(0, 58, (0, -3.4, -2.0), 4, 6, (-58, 0, 0)), rh=sh(3.6, -4.2, 7.6, E, -10), lh=sh(-3.6, -4.2, 7.6, EL, -10), rf=(26, 0, 4, 10), lf=(-52, 0, -4, 58))
    hold('mv_vm_dash', .4, [(0, a), (.08, b), (.4, b.copy(hip=hip(lean_to(0, 55), (0, -3.2, -1.8))))], blend_in=.05)

# ── 신부: 앞으로 숙인 전력 질주 (한 걸음 5틱) · 벽을 뛰어넘는 도약 ──
if want('mv_pr_run'):
    def h(m):
        F = lambda x, y, z: at((x * m, y, z), (.25 * m, 0, -1))
        ar = lambda f, b: arms(m, S(m, 1.6, -5.4, f, -84, (.7, -.3, 1)), S(-m, 1.6, -5.4, b, -84, (.7, -.3, 1)))
        return (Pose(**B(6 * m, 28, (0, -2.6, 0)), **swap(m, F(1.9, .1, -3.6), F(-1.9, 6.4, 5.8)), **ar(1.6, -2.8)), Pose(**B(0, 32, (0, -1.6, -.8)), **swap(m, F(1.9, .4, 4.6), F(-1.9, 6.0, -3.4)), **ar(-1.4, .8)),
                Pose(**B(-8 * m, 29, (0, -1.0, -.6)), **swap(m, F(1.9, 5.0, 8.2), F(-1.9, 2.4, -7.0)), **ar(-4.4, 3.6)))
    loop('mv_pr_run', .5, h(1), h(-1), (0, .08, .165))
if want('mv_pr_jump'):   # 앞 무릎을 끌어올리고 뒷다리는 뻗은 채 넘어감
    u = Pose(**B(-6, 14, (0, .8, -.6), 0, -2, (-14, 4, 0)), rh=sh(2.2, -6.2, 4.6, E, -46), lh=sh(-1.0, 1.0, -7.6, EL, -52), rf=(26, 0, 3, 14), lf=(-76, 0, -4, 88))
    v = Pose(**B(-4, 26, (0, .8, -.6), 2, 2, (-28, 4, 0)), rh=sh(5.0, -5.0, 4.6, E, -26), lh=sh(-4.8, -4.0, -3.4, EL, -40), rf=(20, 0, 4, 40), lf=(-58, 0, -5, 70))
    hold('mv_pr_jump', .7, [(0, u), (.2, u), (.45, v), (.7, v)], blend_in=.1)
print('경고:', {k: v for k, v in A.WARN.items() if v})
