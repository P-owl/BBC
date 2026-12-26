"""뱀파이어 계열 이동기 모션 (job/vampire/VampTravel). 되풀이 모션의 길이는 두 걸음 = 클라이언트 한 걸음 틱 × 2 (client/TravelClient KINDS)
  뱀파이어: 낮게 엎드려 뛰는 큰 걸음 · 벽에 발을 박고 수직으로 달림 · 열: 등에서 김을 뿜어 웅크렸다 몸을 폄 · 바람: 두 팔을 늘어뜨리고 허공을 한 발씩 디딤 ·
  빛: 칼날 팔을 앞세워 한 번에 미끄러짐 (좌우 번갈아) · 완전생물: 엎드려 날며 날갯짓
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

if want('mv_vm_run'):   # 0.6초: 짐승처럼 낮게, 두 팔은 뒤로 흘리고 보폭만 크게
    def h(m):
        F = lambda x, y, z: at((x * m, y, z), (.3 * m, 0, -1)); tr = arms(m, S(m, 3.4, -5.6, 6.6), S(-m, 3.4, -5.2, 6.8))
        return (Pose(**B(8 * m, 40, (0, -4.0, 0)), **swap(m, F(2, .1, -4.2), F(-2, 6.0, 6.4)), **tr), Pose(**B(0, 44, (0, -2.6, -.8)), **swap(m, F(2, .5, 5.2), F(-2, 5.4, -4.6)), **tr),
                Pose(**B(-8 * m, 38, (0, -1.0, -.6)), **swap(m, F(2, 5.2, 9.4), F(-2, 3.0, -8.4)), **tr))
    loop('mv_vm_run', .6, h(1), h(-1), (0, .09, .2))
if want('mv_vm_wall'):   # 0.6초: 몸을 뒤로 눕혀 벽과 직각으로, 발을 벽에 박으며 위로 달림 (발 = 앞 7px 벽면)
    WB = lambda y, r: dict(hip=hip((-76, 0, r), (0, -9.0 + y, 6.4)), waist=(6, 0, 0), chest=(8, 0, 0), head=(20, 0, 0))
    def h(m):
        tr = arms(m, S(m, 3.8, -5.8, 5.0), S(-m, 3.8, -4.6, 6.0)); W = lambda x, y, z: at((x * m, y, z), (.3 * m, 1, .2))
        return (Pose(**WB(0, 3 * m), **swap(m, W(2, 5.4, -6.6), W(-2, -3.6, -1.6)), **tr), Pose(**WB(.8, 0), **swap(m, W(2, -1.6, -6.4), W(-2, 4.4, -1.4)), **tr), Pose(**WB(1.0, -3 * m), **swap(m, W(2, -5.6, -3.0), W(-2, 8.6, -4.6)), **tr))
    loop('mv_vm_wall', .6, h(1), h(-1), (0, .1, .2))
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

if want('mv_ph_jet'):   # 1.0초 (한 번 뿜기 0.5초): 웅크림 → 뿜으며 가슴을 내밀고 두 주먹을 뒤로 → 떠감
    def h(m):
        tuck = Pose(**B(12 * m, 34, (0, -2.0, .6), 8, 10, (-40, 0, 0)), **arms(m, S(m, 1.6, -4.4, -4.2, -96, (.6, -.6, .6)), S(-m, 1.6, -4.2, -3.6, -96, (.6, -.6, .6))), **swap(m, (-46, 0, 6 * m, 92), (-30, 0, -6 * m, 84)))
        blow = Pose(**B(0, 44, (0, .8, -1.4), -6, -10, (-52, 0, 0)), **arms(m, S(m, 3.2, -6.6, 5.6), S(-m, 3.2, -6.6, 5.6)), **swap(m, (24, 0, 4 * m, 14), (10, 0, -4 * m, 20)))
        drift = Pose(**B(-4 * m, 38, (0, .4, -.6), -3, -6, (-44, 0, 0)), **arms(m, S(m, 4.4, -5.4, 5.4, -28), S(-m, 4.4, -5.4, 5.4, -28)), **swap(m, (18, 0, 5 * m, 36), (-14, 0, -5 * m, 46)))
        return tuck, blow, drift
    loop('mv_ph_jet', 1.0, h(1), h(-1), (0, .12, .32))
if want('mv_ph_leap'):
    launch('mv_ph_leap', crouch(0, 42, sh(1.8, -4.4, -4.2, (.6, -.6, .6), -96), sh(-1.8, -4.4, -4.2, (-.6, -.6, .6), -96)),
           Pose(**B(0, 24, (0, 1, 0), -6, -10, (-22, 0, 0)), rh=sh(4.4, -6.6, 5.2, E, -14), lh=sh(-4.4, -6.6, 5.2, EL, -14), rf=(18, 0, 4, 10), lf=(12, 0, -4, 14)),
           Pose(**B(0, 36, (0, 1, 0), -4, -8, (-38, 0, 0)), rh=sh(6.4, -4.4, 5.0, E, -28), lh=sh(-6.4, -4.4, 5.0, EL, -28), rf=(20, 0, 6, 40), lf=(-24, 0, -6, 60)))

if want('mv_pw_step'):   # 0.8초 (한 걸음 0.4초): 몸을 세운 채 허공을 디딤. 두 팔은 몸 옆에서 벌려 흐르게
    def h(m):
        F = lambda x, y, z: at((x * m, y, z), (.2 * m, 0, -1))
        ar = lambda f, b: arms(m, S(m, 5.6, -6.8, f, -18, (1, -.2, .6)), S(-m, 5.6, -6.8, b, -18, (1, -.2, .6)))
        return (Pose(**B(14 * m, 8, (0, -.8, 0), 0, -3), **swap(m, F(1.6, .1, -4.6), F(-1.6, 3.4, 5.4)), **ar(1.8, -.6)), Pose(**B(4 * m, 11, (0, -.2, -.4), 0, -3), **swap(m, F(1.6, .1, 1.6), F(-1.6, 6.2, .6)), **ar(.8, .8)),
                Pose(**B(-10 * m, 9, (0, .2, -.2), 0, -3), **swap(m, F(1.6, 2.6, 6.4), F(-1.6, 3.6, -5.4)), **ar(-.4, 1.8)))
    loop('mv_pw_step', .8, h(1), h(-1), (0, .15, .29), blend_in=.15)
if want('mv_pw_leap'):   # 회오리에 실려 떠오름: 몸을 감았다 풀며 곧게 섬
    wind = Pose(**B(40, 16, (0, -3.2, 0), 4, 6), rh=sh(-1.2, -4.8, -4.8, (.7, -.6, .4), -84), lh=sh(1.4, -3.4, -5.6, (-.7, -.6, .2), -84), rf=at((3.0, .1, 3.4), (.4, 0, -1)), lf=at((-3.0, .1, -3.0), (-.4, 0, -1)))
    launch('mv_pw_leap', wind, Pose(**B(-20, -4, (0, 1, 0), -4, -8, (10, 14, 0)), rh=sh(8.2, -2.0, 1.6, E, -12), lh=sh(-8.2, -2.0, 1.6, EL, -12), rf=(6, 0, 4, 12), lf=(-6, 0, -4, 16)),
           Pose(**B(-10, 6, (0, 1, 0), -2, -5, (-2, 8, 0)), rh=sh(7.0, -5.6, 1.8, E, -16), lh=sh(-7.0, -5.6, 1.8, EL, -16), rf=(10, 0, 4, 22), lf=(-28, 0, -4, 54)))
if want('mv_pw_land'):   # 사뿐히 섬
    a = Pose(**B(10, 14, (0, -3.0, .2)), rh=sh(6.4, -6.0, 1.8, E, -18), lh=sh(-6.4, -6.0, 1.8, EL, -18), rf=at((3.0, .1, 3.0), (.3, 0, -1)), lf=at((-3.0, .1, -3.2), (-.3, 0, -1)))
    build('mv_pw_land', .5, [(0, a), (.1, a.copy(hip=hip(lean_to(10, 16), (0, -3.8, .2)))), (.5, RELAX)], blend_in=.08, blend_out=.2)

if want('mv_pl_dash'):   # 0.7초 (한 번 0.35초): 칼날 팔을 얼굴 앞에 눕히고 낮은 런지로 미끄러짐 → 다음 쪽으로 바꿔 섬
    def h(m):
        F = lambda x, y, z: at((x * m, y, z), (.3 * m, 0, -1)); G_ = lambda y, z, p: S(-m, -1.4, y, z, -70, p)
        far = S(m, 4.6, -5.2, 6.4, -14); near = sh(3.4 * m, 1.0, -8.0, (-1 * m, -.3, .2), -46)
        cut = lambda k: Pose(**B(-34 * m, 34 + k, (0, -4.6 - .2 * k, -1.6), 4, 5, ('look', (0, 18, -40))), **arms(-m, near, far), **swap(m, F(2.6, .1, 6.8), F(-2.6, .1, -7.6)))
        chg = Pose(**B(0, 26, (0, -3.0, 0), 4, 5, ('look', (0, 19, -40))), **arms(-m, sh(2.4 * m, -3.8, -6.0, (-1 * m, -.4, .3), -76), S(m, 3.2, -5.0, 2.4, -60)), **swap(m, F(2.2, 3.4, 1.2), F(-2.2, .1, .6)))
        return cut(0), cut(1), chg
    loop('mv_pl_dash', .7, h(1), h(-1), (.0, .2, .28), blend_in=.06)
if want('mv_pl_leap'):   # 긴 섬광 돌진: 한 줄로 뻗은 채
    a = crouch(38, 36, sh(3.4, -4.6, 5.4, E, -34), sh(2.0, -3.2, -6.6, EL, -58))
    b = Pose(**B(-26, 48, (0, -1.0, -2.0), 4, 5, ('look', (0, 20, -40))), rh=sh(-1.0, 3.0, -8.8, E, -8), lh=sh(-4.0, -5.0, 6.8, EL, -10), rf=(26, 0, 4, 12), lf=(-20, 0, -4, 50))
    b = b.copy(head=tuple(A.resolve(b)[0]['Head']['rot']))
    launch('mv_pl_leap', a, b, b.copy(hip=hip(lean_to(-28, 51), (0, -1.0, -2.2))))

if want('mv_ul_fly'):   # 1.0초 (날갯짓 0.5초): 엎드려 두 팔을 뒤로 펴고, 날개를 내리칠 때마다 가슴이 들림
    def f(l, y, a, k): return Pose(hip=hip((l, 0, 0), (0, y, 0)), waist=(-4, 0, 0), chest=(-6 - k, 0, 0), head=(-56 + k, 0, 0), rh=sh(4.6 + a, -6.4, 4.4 + a * .4, E, -14), lh=sh(-4.6 - a, -6.4, 4.4 + a * .4, EL, -14), rf=(12 + k, 0, 3, 12), lf=(4 + k, 0, -3, 22))
    a = [f(70, 0, 0, 0), f(62, 1.6, 2.0, 5), f(68, .8, .8, 2)]
    loop('mv_ul_fly', 1.0, a, a, (0, .16, .34), blend_in=.18)
if want('mv_ul_leap'):
    launch('mv_ul_leap', crouch(0, 38, sh(4.4, -5.6, 4.6, E, -30), sh(-4.4, -5.6, 4.6, EL, -30)),
           Pose(**B(0, 6, (0, 1.4, 0), -4, -8, (-8, 0, 0)), rh=sh(5.4, -6.8, 4.0, E, -12), lh=sh(-5.4, -6.8, 4.0, EL, -12), rf=(10, 0, 3, 8), lf=(8, 0, -3, 14)),
           Pose(**B(0, 20, (0, 1.4, 0), -4, -6, (-20, 0, 0)), rh=sh(7.0, -5.0, 3.6, E, -18), lh=sh(-7.0, -5.0, 3.6, EL, -18), rf=(12, 0, 4, 26), lf=(-12, 0, -4, 42)))
print('경고:', {k: v for k, v in A.WARN.items() if v})
