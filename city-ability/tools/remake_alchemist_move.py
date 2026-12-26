"""연금술사 이동기 모션 (job/alchemy/AlchemyTravel). 땅을 짚어 연성 → 기둥이 몸을 옮김 — 몸은 버티기만 하고 크게 휘젓지 않음
  mv_al_start 손뼉 → 한 손 짚기 (5틱, 그 뒤로 멈춤) · mv_al_leap 쏘아 올려짐 (착지까지 멈춤) · mv_al_land 착지 · mv_al_ride 기둥에서 기둥으로 뛰어 딛기 (되풀이) · mv_al_rise 솟는 기둥 위 한쪽 무릎 (되풀이)
  python tools/remake_alchemist_move.py [이름 ...]"""
import sys
WANTED = tuple(sys.argv[1:]); sys.argv = sys.argv[:1] + ['-']      # 기술 모션은 만들지 않고 자세만 가져옴
from remake_alchemist_skills import *
def want(n): return not WANTED or n in WANTED
def hold(n, L, keys, **kw):
    m = build(n, L, keys, write=False, **kw); m['hold'] = True; dump(m, n)
if want('mv_al_start'):
    hold('mv_al_start', .45, [(0, OPEN), (.07, CLAP), (.12, CLAP2), (.22, plant1()), (.27, plant1(1)), (.45, plant1())], blend_in=.06)

# 발은 공중에서도 이어지게 관절값으로
def legs(p, r, l, pr=(20, 0, 8, 60), pl=(-70, 0, -8, 80)): return p.copy(**feet(dict(hip=p.hip, waist=(0, 0, 0), chest=(0, 0, 0)), r, l, pr, pl))
G0 = legs(plant1(1), (3.4, .1, 6.6), (-3.8, .1, -4.0)).copy(head=(-40, 20, 0), rh=sh(.4, -7.2, -6.2, E, -10))
if want('mv_al_leap'):   # 짚은 손을 떼며 온몸을 폄 → 두 팔은 뒤로 흘리고 앞 무릎을 접어 날아감
    up = Pose(hip=hip(lean_to(-10, 22), (0, 1.2, -1.0)), waist=(-3, -2, 0), chest=(-6, -3, 0), head=(-24, 8, 0), rh=sh(2.6, -7.6, 5.0, E, -14), lh=sh(-3.2, -7.0, 5.4, EL, -14), rf=(26, 0, 5, 14), lf=(4, 0, -5, 22))
    fl = Pose(hip=hip(lean_to(-14, 30), (0, 1.0, -.6)), waist=(-2, -3, 0), chest=(-4, -4, 0), head=(-34, 12, 0), rh=sh(4.4, -5.8, 5.8, E, -22), lh=sh(-5.0, -5.0, 5.6, EL, -22), rf=(24, 0, 6, 44), lf=(-58, 0, -6, 78))
    hold('mv_al_leap', .7, [(0, G0), (.07, G0.copy(hip=hip(lean_to(-18, 34), (.2, -4.6, .2)))), (.16, up), (.24, up), (.46, fl), (.7, fl)], blend_in=.05)
if want('mv_al_land'):
    build('mv_al_land', .6, [(0, plant1(.2)), (.07, plant1(1.6)), (.2, plant1()), (.6, RELAX)], blend_in=.07, blend_out=.2)
if want('mv_al_ride'):   # 기둥에서 기둥으로 뛰어 딛는 큰 걸음 (6틱마다 한 발: 0.0 오른발 · 0.3 왼발이 기둥에 닿음)
    def half(m):   # m = 1 오른발이 딛는 쪽, -1 거울
        FT = lambda x, y, z: at((x * m, y, z), (.25 * m, 0, -1)); two = lambda on, off: dict(rf=on, lf=off) if m > 0 else dict(rf=off, lf=on)
        def arms(f, b):   # f = 딛는 발 쪽 팔의 앞뒤 (-앞 +뒤)
            near = sh(1.6 * m, -5.6, f, (.7 * m, -.3, 1), -78); far = sh(-1.6 * m, -5.6, b, (-.7 * m, -.3, 1), -78); return dict(rh=near, lh=far) if m > 0 else dict(rh=far, lh=near)
        B = lambda yaw, lean, y, z=0: dict(hip=hip(lean_to(yaw * m, lean), (0, y, z)), waist=(3, yaw * -.4 * m, 0), chest=(4, yaw * -.9 * m, 0), head=('look', (0, 20, -40)))
        touch = Pose(**B(6, 20, -2.4), **two(FT(1.9, .1, -3.4), FT(-1.9, 6.4, 6.0)), **arms(1.6, -2.6))
        push = Pose(**B(0, 24, -.9, -.6), **two(FT(1.9, .5, 4.6), FT(-1.9, 6.0, -3.6)), **arms(-1.6, .8))
        fly = Pose(**B(-8, 18, .2, -.4), **two(FT(1.9, 5.6, 8.6), FT(-1.9, 3.6, -7.4)), **arms(-4.4, 3.4))
        return touch, push, fly
    a, b = half(1), half(-1)
    build('mv_al_ride', .6, [(0, a[0]), (.09, a[1]), (.2, a[2]), (.3, b[0]), (.39, b[1]), (.5, b[2]), (.6, a[0])], loop=True, kind='loco', blend_in=.1)
if want('mv_al_rise'):   # 한쪽 무릎 · 한 손을 발판에 댄 채 위를 봄
    def rise(k):
        return Pose(hip=hip(lean_to(-16, 26 + k), (.3, -6.0 - .15 * k, .8)), waist=(6, -4, 0), chest=(8, -6, 0), head=(-52, 14, 0),
                    rh=at((3.6, .9, -8.6), (1, .2, .5), -14), lh=sh(-1.4, -6.2, -4.6, EL, -50), lf=at((-3.6, .1, -4.6), (-.5, 0, -1)), rf=at((3.0, .1, 6.4), (.3, -.4, -1)))
    build('mv_al_rise', 2.0, [(0, rise(0)), (1.0, rise(1)), (2.0, rise(0))], loop=True, kind='loco', blend_in=.15)
print('경고:', {k: v for k, v in A.WARN.items() if v})
