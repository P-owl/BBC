"""공통 모션 리메이크 (YSM 표준 뼈대 Alex/Steve) — 수련생 · 직업 없는 사람 · 모든 직업이 같이 쓰는 것.

옛 모션(tools/make_motions.py)의 설계(자세 · 판정 틱 · 길이)는 그대로 두고, 실행을 YSM 모델 원리로 다시:
  · 주먹은 상대 쪽 목표점으로 IK (몸을 돌려도 빗나가지 않음), 팔꿈치는 아래 · 바깥
  · 디딘 발은 땅에 붙임 (앞발만 반 발 내딛고 뒷발은 그 자리) — 옛 판은 몸 전체를 돌려서 발이 미끄러졌음
  · 허리 · 가슴이 따로 돎 (엉덩이 몫은 작게), 머리는 상대를 봄 + 한 박자 늦게
  · 예비동작(반대로 살짝) → 판정 틱에 뻗음 → 2~3프레임 지나쳤다 자리잡기 → 가드로 빠르게 회수 (잽) / 천천히 (마무리)
  · 판정 틱 · 모션 길이는 옛 판과 같음 (서버 판정 · 기술 잠금이 그대로 맞게)
  python tools/remake_common.py [이름 ...]
"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import alex_author as A
from alex_author import Pose, hip

T = lambda tick: tick / 20.0
TARGET = (0, 25, -40)          # 상대 얼굴 쪽 (머리가 봄)

# ── 싸움 자세 (정통파: 왼발 · 왼어깨가 앞, 오른 주먹은 턱, 왼 주먹은 앞) ──
LF, RF = (-2.4, 0.1, -3.8), (3.4, 0.1, 2.6)
R_CHIN, L_LEAD = (4.4, 23.4, -4.6), (-2.6, 22.6, -10.0)      # 얼굴을 가리지 않게 (게임 확인): 오른 주먹은 얼굴 폭 바깥 턱 옆, 왼 주먹은 턱보다 아래 앞
POLE_R, POLE_L = (0.55, -1, 0.35), (-0.55, -1, 0.2)
STANCE = Pose(hip=hip((0, 12, 0), (0, -1.0, 0.3)), waist=(2, 2, 0), chest=(3, 2, 0), head=('look', TARGET),
              rh=('chest', R_CHIN, POLE_R), lh=('at', L_LEAD, POLE_L), rf=('at', RF), lf=('at', LF))   # 뒷손은 가슴 기준 (몸을 돌려도 턱 옆)


def sp(p=STANCE, **kw): return p.copy(**kw)
def cz(pt, pole=None, bend=None): return ('chest', pt, pole, bend) if bend is not None else (('chest', pt, pole) if pole else ('chest', pt))   # 가슴 기준 자리
def at(pt, pole=None, bend=None): return ('at', pt, pole, bend) if bend is not None else (('at', pt, pole) if pole else ('at', pt))
def add(a, b): return tuple(x + y for x, y in zip(a, b))


ONLY = set(sys.argv[1:])
def want(n): return not ONLY or n in ONLY


# ═══════════ 자세 (되풀이 2초: 숨 들이쉼 1초 — 가슴이 펴지며 살짝 솟고 주먹이 따라 듦, 무게가 앞뒤로 아주 조금) ═══════════
if want('stance'):
    inhale = sp(hip=hip((0, 12, 0), (0, -0.6, 0.15)), chest=(1.6, 2, 0), waist=(1.6, 2, 0),
                rh=('chest', add(R_CHIN, (0, 0.35, 0)), POLE_R), lh=at(add(L_LEAD, (0, 0.45, 0.1)), POLE_L))
    A.build('stance', 2.0, [(0.0, STANCE), (1.0, inhale), (2.0, STANCE)], loop=True, kind='loco',
            lag={'Head': 0.12, 'RightForeArm': 0.06, 'LeftForeArm': 0.06}, blend_in=0.2, blend_out=0.2)

# 걸을 땐 다리는 YSM 모델 걷기에 맡김 (발이 실제 이동과 맞음) — 위몸만: 엉덩이는 진행 방향, 돌림은 허리 · 가슴이
if want('stance_walk'):
    W0 = Pose(hip=None, waist=(3, 7, 0), chest=(3, 6, 0), head=('look', TARGET), rh=('chest', R_CHIN, POLE_R), lh=at(add(L_LEAD, (0.6, 0, 1.2)), POLE_L))
    W0.hip = hip((0, 0, 0), (0, 0, 0))
    W1 = W0.copy(chest=(2, 7, 0), rh=('chest', add(R_CHIN, (0, 0.3, 0)), POLE_R), lh=at(add(L_LEAD, (0.6, 0.4, 1.2)), POLE_L))
    m = A.build('stance_walk', 1.0, [(0.0, W0), (0.5, W1), (1.0, W0)], loop=True, kind='loco', blend_in=0.2, blend_out=0.2, write=False)
    m['bones'].pop('AllBody', None)          # 엉덩이 · 다리 · 몸 높이는 YSM 걷기 그대로
    A.json.dump(m, open(A.os.path.join(A.OUT, 'stance_walk.json'), 'w'), separators=(',', ':'))


# ═══════════ 평타 5타 (판정 4틱 = 0.20초, 마무리 5틱) ═══════════
def jab_like(name, end, keys, lag=None, plant=(), allow=()):
    lg = {'RightForeArm': 0.017, 'LeftForeArm': 0.017}      # 머리는 상대를 봄(look) — 늦추면 오히려 몸 따라 휘청
    lg.update(lag or {})
    A.build(name, end, keys, lag=lg, plant=plant, allow=allow)


if want('m1_1'):   # 왼손 잽: 앞발 반 발 내딛으며 왼어깨를 밀어 넣고 쭉 → 바로 가드로 (잽은 빨리 회수)
    pre = sp(hip=hip((0, 9, 0), (0, -1.3, 0.6)), chest=(4, -2, 0), lh=at(add(L_LEAD, (-0.4, -0.3, 1.6)), POLE_L))
    hit_ = sp(hip=hip((5, 18, 0), (0, -1.6, -1.2)), waist=(3, 6, 0), chest=(6, 10, 0), head=('look', (0, 24, -40)),
              lh=at((0.8, 24.2, -20), POLE_L), rh=('chest', R_CHIN, POLE_R), lf=at(add(LF, (0, 0, -2.6))))
    over = sp(hit_, chest=(7, 13, 0), lh=at((1.0, 24.0, -21), POLE_L))
    rec = sp(hip=hip((2, 14, 0), (0, -1.4, -0.4)), chest=(4, 5, 0), lh=at(add(L_LEAD, (0.3, 0.2, -1.5)), POLE_L), lf=at(add(LF, (0, 0, -1.6))))
    step = sp(pre, hip=hip((2, 13, 0), (0, -1.4, -0.2)), lf=at(add(LF, (0, 0.9, -1.4))))
    back = sp(rec, lf=at(add(LF, (0, 0.6, -0.8))))
    jab_like('m1_1', 0.8, [(0, STANCE), (0.09, pre), (0.15, step), (0.20, hit_), (0.25, over), (0.32, hit_.copy(lh=at((0.6, 24.2, -18), POLE_L))),
                           (0.45, rec), (0.6, back), (0.8, STANCE)], plant=[(0, 0.8, 'R')])

if want('m1_2'):   # 오른손 스트레이트: 오른쪽으로 꼬았다가(예비) 엉덩이 → 가슴 순으로 풀며 뒷손을 꽂음, 왼손은 턱으로
    pre = sp(hip=hip((0, 22, 0), (0, -1.4, 1.0)), waist=(2, 6, 0), chest=(3, 8, 0), rh=('chest', add(R_CHIN, (0.6, -0.5, 1.4)), POLE_R))
    hit_ = sp(hip=hip((8, -10, 0), (0, -1.8, -1.8)), waist=(4, -8, 0), chest=(6, -12, 0), head=('look', (0, 24, -40)),
              rh=at((0.4, 23.6, -20), POLE_R), lh=at((-1.6, 25.6, -5.4), (-0.6, -1, 0.3)), lf=at(add(LF, (0, 0, -1.2))))
    over = sp(hit_, chest=(7, -16, 0), rh=at((0.2, 23.4, -21), POLE_R))
    rec = sp(hip=hip((3, 4, 0), (0, -1.4, -0.6)), chest=(4, -2, 0), rh=('chest', add(R_CHIN, (-0.6, -0.3, -2.0)), POLE_R))
    jab_like('m1_2', 0.8, [(0, STANCE), (0.10, pre), (0.20, hit_), (0.25, over), (0.33, hit_), (0.48, rec), (0.8, STANCE)],
             lag={'AllBody': 0.0, 'UpperBody': 0.017}, plant=[(0, 0.8, 'L')])

if want('m1_3'):   # 왼손 훅: 왼 팔꿈치를 어깨 높이로 들어 90° 로 접고, 몸통째 가로로 휘둘러 중심선을 지나감
    pre = sp(hip=hip((0, 26, 0), (0, -1.6, 0.6)), waist=(2, 8, 0), chest=(3, 12, 0),
             lh=at((-6.8, 23.5, -5.5), (-1, 0.3, 0.3), -95))
    mid = sp(hip=hip((2, 10, 0), (0, -1.8, 0)), chest=(4, 2, 0), lh=at((-4.5, 24.0, -9.5), (-1, 0.5, 0.3), -95))
    hit_ = sp(hip=hip((4, -10, 0), (0, -1.8, -0.6)), waist=(3, -8, 0), chest=(5, -14, 0), head=('look', (0, 24, -40)),
              lh=at((0.5, 24.2, -9.0), (-1, 0.5, 0.4), -90), rh=('chest', R_CHIN, POLE_R))
    over = sp(hit_, chest=(5, -18, 0), lh=at((1.8, 24.1, -8.6), (-1, 0.5, 0.5), -90))
    rec = sp(hip=hip((2, 6, 0), (0, -1.3, 0)), chest=(4, 0, 0), lh=at(add(L_LEAD, (1.0, 0.4, 1.0)), POLE_L))
    jab_like('m1_3', 0.8, [(0, STANCE), (0.09, pre), (0.15, mid), (0.20, hit_), (0.25, over), (0.33, hit_), (0.48, rec), (0.8, STANCE)],
             plant=[(0, 0.8, 'R'), (0, 0.8, 'L')])

if want('m1_4'):   # 오른손 어퍼: 무릎을 굽혀 낮췄다가 다리를 펴며 엉덩이를 돌려 짧게 감아올림 (팔꿈치 아래, 주먹 턱 높이, 턱 당김)
    pre = sp(hip=hip((6, 20, 0), (0, -3.4, 0.2)), waist=(4, 6, 0), chest=(6, 6, 0), rh=at((3.2, 17.5, -5.5), (0.4, -1, 0.5)),
             head=('look', (0, 22, -40)))
    hit_ = sp(hip=hip((-3, -10, 0), (0, -0.6, -1.0)), waist=(-2, -6, 0), chest=(-2, -8, 0), head=(8, -6, 0),
              rh=at((0.8, 27.0, -10.5), (0.2, -1, 0.6)), lh=at((-1.6, 25.6, -5.4), (-0.6, -1, 0.3)))
    over = sp(hit_, hip=hip((-4, -12, 0), (0, -0.4, -1.0)), rh=at((0.6, 27.8, -10.8), (0.2, -1, 0.6)))
    rec = sp(hip=hip((2, 4, 0), (0, -1.4, -0.2)), rh=('chest', add(R_CHIN, (0, 0.6, -1.5)), POLE_R))
    jab_like('m1_4', 0.8, [(0, STANCE), (0.10, pre), (0.20, hit_), (0.25, over), (0.33, hit_), (0.48, rec), (0.8, STANCE)],
             plant=[(0, 0.8, 'R'), (0, 0.8, 'L')], allow=('얼굴을 가림',))

if want('m1_5'):   # 마무리 정권 (넉백): 크게 젖히며 끝까지 꼬았다가 → 한 발 깊게 내딛고 체중을 실어 꽂음 → 오래 버팀
    pre = sp(hip=hip((-5, 36, 0), (0, -1.8, 2.0)), waist=(-2, 10, 0), chest=(-4, 14, 0), head=('look', TARGET),
             rh=at((5.2, 22, 3.0), (0.7, -1, 0.6)), lh=at((-1.5, 24.0, -12), POLE_L))
    hit_ = sp(hip=hip((12, -18, 0), (0, -3.0, -3.6)), waist=(6, -10, 0), chest=(8, -14, 0), head=('look', (0, 22, -40)),
              rh=at((0.0, 23.0, -22), POLE_R), lh=at((-3.5, 23.5, -1.5), (-0.6, -1, 0.5)), lf=at(add(LF, (0.4, 0, -4.4))))
    over = sp(hit_, hip=hip((14, -22, 0), (0, -3.2, -4.0)), chest=(9, -16, 0), rh=at((-0.2, 22.8, -23), POLE_R))
    hold_ = sp(hit_, hip=hip((12, -19, 0), (0, -3.0, -3.7)))
    rec = sp(hip=hip((4, 2, 0), (0, -1.6, -1.2)), chest=(4, 0, 0), lf=at(add(LF, (0.2, 0, -2.0))))
    step = sp(pre, lf=at(add(LF, (0.2, 1.2, -2.4))), hip=hip((2, 10, 0), (0, -2.2, -0.6)))
    back = sp(rec, lf=at(add(LF, (0.1, 0.7, -1.0))))
    jab_like('m1_5', 1.15, [(0, STANCE), (0.11, pre), (0.18, step), (0.25, hit_), (0.30, over), (0.40, hold_), (0.55, hold_), (0.80, rec), (0.95, back), (1.15, STANCE)],
             plant=[(0, 1.15, 'R')])

if want('launch'):   # 올려치기: 무릎을 깊게 굽혀 웅크렸다가 → 온몸을 펴 발끝으로 서며 오른팔을 하늘로, 시선은 상대를 따라 위로
    pre = sp(hip=hip((10, 18, 0), (0, -4.2, 0.6)), waist=(6, 4, 0), chest=(8, 2, 0), rh=at((3.6, 15.5, -4), (0.5, -1, 0.6)),
             lh=at((-3, 22, -8), POLE_L), head=('look', (0, 20, -40)))
    hit_ = sp(hip=hip((-6, -8, 0), (0, 0.6, -0.8)), waist=(-4, -4, 0), chest=(-6, -6, 0), head=(-24, -4, 0),
              rh=at((1.6, 37.5, -6.5), (1, -0.2, 0.4)), lh=at((-7.5, 15, -2), (-1, 0, 0.3)))
    over = sp(hit_, chest=(-8, -8, 0), hip=hip((-7, -9, 0), (0, 0.9, -0.8)), rh=at((1.2, 38.2, -6.0), (1, -0.2, 0.4)))
    A.build('launch', 0.6, [(0, STANCE), (0.10, pre), (0.20, hit_), (0.25, over), (0.36, hit_), (0.6, STANCE)],
            lag={'Head': 0.06, 'RightForeArm': 0.017, 'LeftForeArm': 0.03}, plant=[(0, 0.6, 'R'), (0, 0.6, 'L')])


# ═══════════ 가드 · 패링 ═══════════
# 하이 가드: 무릎을 굽혀 낮추고 턱을 당긴 채 두 팔뚝을 얼굴 앞에 세움 (막는 자세라 얼굴을 가리는 게 맞음)
G_R, G_L = (1.8, 28.4, -8.0), (-1.8, 28.6, -8.4)       # 가슴 기준: 얼굴 앞 4px 에 두 팔뚝을 세움
GUARD = Pose(hip=hip((6, 8, 0), (0, -2.0, 0.6)), waist=(4, 2, 0), chest=(6, 2, 0), head=(12, -4, 0),
             rh=cz(G_R, (0.25, -1, -0.2)), lh=cz(G_L, (-0.25, -1, -0.2)), rf=at(add(RF, (0.4, 0, 0))), lf=at(add(LF, (-0.3, 0, 0))))
if want('guard'):
    g2 = GUARD.copy(hip=hip((6.5, 8, 0), (0, -2.2, 0.6)), rh=cz(add(G_R, (0, -0.25, 0)), (0.25, -1, -0.2)), lh=cz(add(G_L, (0, -0.3, 0)), (-0.25, -1, -0.2)))
    A.build('guard', 1.0, [(0, GUARD), (0.5, g2), (1.0, GUARD)], loop=True, kind='loco', blend_in=0.1, blend_out=0.15,
            lag={'Head': 0.1}, allow=('얼굴을 가림',))
if want('parry'):   # 패링: 가드에서 오른 팔뚝으로 바깥 위로 걷어냄 (2틱) → 버팀 → 자세
    hit_ = GUARD.copy(hip=hip((2, -10, 0), (0, -1.6, 0.2)), chest=(2, -10, 0), head=('look', TARGET),
                      rh=at((-3.0, 31.5, -10), (1, -0.4, 0.2)), lh=at((-3.0, 23.5, -7), (-0.6, -1, 0.2)))
    over = hit_.copy(rh=at((-4.0, 32.2, -9.5), (1, -0.4, 0.2)))
    A.build('parry', 0.4, [(0, GUARD), (0.1, hit_), (0.14, over), (0.2, hit_), (0.4, STANCE)],
            lag={'Head': 0.05, 'RightForeArm': 0.017}, plant=[(0, 0.4, 'R'), (0, 0.4, 'L')], allow=('얼굴을 가림',))


# ═══════════ 맞기 ═══════════
# 1틱 만에 충격 → 버팀 → 천천히 회복. 엉덩이가 빠지고 무릎이 꺾이며 상체가 맞은 곳을 감쌈, 고개는 한 박자 늦게 휘청 (채찍)
NEUT = Pose(hip=hip((0, 0, 0), (0, -0.3, 0)), head=(0, 0, 0), rh=at((5.8, 12.6, -0.8)), lh=at((-5.8, 12.6, -0.8)), rf=at((2.2, 0.1, 0.6)), lf=at((-2.2, 0.1, -0.6)))
if want('hit'):     # 몸통: 배를 맞아 상체가 앞으로 꺾이고 두 팔이 배를 감쌈
    k1 = Pose(hip=hip((-6, -4, 0), (0, -2.2, 1.6)), waist=(12, 2, 0), chest=(14, 2, 2), head=(16, 4, 0),
              rh=at((2.5, 16.5, -5.5), (0.6, -1, 0.3)), lh=at((-2.5, 16.0, -5.5), (-0.6, -1, 0.3)), rf=at((2.4, 0.1, 0.8)), lf=at((-2.2, 0.1, -0.8)))
    k2 = k1.copy(hip=hip((-8, -5, 0), (0, -2.8, 2.2)), waist=(15, 2, 0), chest=(18, 3, 2), head=(22, 6, 0),
                 rh=at((2.2, 15.5, -5.0), (0.6, -1, 0.3)), lh=at((-2.2, 15.0, -5.0), (-0.6, -1, 0.3)))
    k3 = k1.copy(head=(6, 4, 0))
    A.build('hit', 0.6, [(0, k1), (0.1, k2), (0.25, k3), (0.6, NEUT)], kind='react',
            lag={'Head': 0.07, 'RightForeArm': 0.03, 'LeftForeArm': 0.03}, plant=[(0, 0.6, 'R'), (0, 0.6, 'L')])
if want('hit_2'):   # 얼굴: 옆에서 맞아 고개가 돌아가며 젖혀지고 몸이 비틀림, 오른팔은 힘이 빠져 뒤로 흔들림
    k1 = Pose(hip=hip((-3, -14, 4), (0, -2.0, 1.0)), waist=(-4, -8, 3), chest=(-6, -10, 4), head=(-14, -24, -8),
              rh=at((7.5, 14, 3.5), (1, -0.4, 0.4)), lh=at((-3.5, 22, -6), (-0.6, -1, 0.2)), rf=at((2.6, 0.1, 0.9)), lf=at((-2.0, 0.1, -0.6)))
    k2 = k1.copy(hip=hip((-4, -18, 5), (0, -2.6, 1.3)), chest=(-8, -14, 5), head=(-22, -32, -10), rh=at((8.0, 15, 4.5), (1, -0.4, 0.4)))
    k3 = k1.copy(head=(-8, -18, -6))
    A.build('hit_2', 0.6, [(0, k1), (0.1, k2), (0.25, k3), (0.6, NEUT)], kind='react',
            lag={'Head': 0.07, 'RightForeArm': 0.04, 'RightArm': 0.02}, plant=[(0, 0.6, 'R'), (0, 0.6, 'L')])
if want('hit_air'):   # 공중 경직: 젖혀진 채 팔이 위로 들리고 다리는 무릎 굽혀 매달림, 천천히 흔들림
    def HA(k):
        return Pose(hip=hip((-20 - 4 * k, 0, 2 * k), (0, 0, 0)), waist=(-4, 0, 0), chest=(-4 - k, 0, 0), head=(-18 - 4 * k, 0, 0),
                    rh=(-78 - 8 * k, 0, 40, -34), lh=(-66 - 6 * k, 0, -46, -28), rf=(-14 - 6 * k, 0, 8, 52 + 8 * k), lf=(14 + 4 * k, 0, -10, 30 + 6 * k))
    A.build('hit_air', 0.7, [(0, HA(1)), (0.15, HA(1.25)), (0.7, HA(0))], kind='react', lag={'Head': 0.08, 'RightForeArm': 0.05, 'LeftForeArm': 0.05})

if want('air_up') or want('air_fall'):
    # 공중 다리 (다리 층): 오를 땐 한쪽 무릎을 높이 접어 듦, 떨어질 땐 다리를 내려 땅을 찾음. 천천히 흔들림
    up0 = Pose(hip=None, head=None, rf=(-62, 0, 4, 112), lf=(-6, 0, -5, 30)); up1 = up0.copy(rf=(-66, 0, 4, 118), lf=(-9, 0, -5, 26))
    fa0 = Pose(hip=None, head=None, rf=(-28, 0, 7, 46), lf=(8, 0, -7, 24)); fa1 = fa0.copy(rf=(-24, 0, 7, 40), lf=(4, 0, -7, 30))
    for nm, a, b in (('air_up', up0, up1), ('air_fall', fa0, fa1)):
        m = A.build(nm, 1.0, [(0, a), (0.5, b), (1.0, a)], loop=True, kind='loco', blend_in=0.15, blend_out=0.15, write=False,
                    lag={'RightLowerLeg': 0.05, 'LeftLowerLeg': 0.05})
        for k in ('AllBody', 'UpBody', 'UpperBody', 'Head'): m['bones'].pop(k, None)
        A.json.dump(m, open(A.os.path.join(A.OUT, nm + '.json'), 'w'), separators=(',', ':'))

print('경고:', {k: v for k, v in A.WARN.items() if v})
