"""연금술사(에드워드) 모션 — 처음부터 새로 (YSM 표준 뼈대 Alex/Steve)

근거
  · 캐릭터: 맨손 무술 + 작은 체구의 민첩함, 오른팔 오토메일(짧고 빠르게 벰), 손뼉 연성 뒤 땅 짚기. 다혈질 · 자신만만
  · 동작 원리 (무기 액션 모션들을 재서 얻은 통계. 곡선 값은 옮기지 않음)
      1. 첫 프레임이 이미 '감은 자세' — 예비동작은 엔진의 섞기(0.1초)가 맡음
      2. 앞 타의 멈춤 자세 = 다음 타의 첫 자세 → 콤보가 한 동작으로 이어짐
      3. 한 타에 큰 자세는 둘(감음 → 침)뿐, 친 뒤 0.3초쯤 멈춰 읽히게, 대기 복귀는 느긋하게 (전체 1초 안팎)
      4. 몸통이 한 덩어리로 100° 넘게 돌고 팔은 거의 편 채 같이 감 (몸통 · 손 속도 피크가 동시). 고개만 앞을 봄
      5. 보폭 9~11px, 숙임 20~35° — 과한 런지 · 허리 꺾기 금지
      6. 대기는 가드가 아니라 힘 뺀 선 자세
  · 서버 판정: 평타 1~4타 0.20초(4틱), 5타 0.30초(6틱) — 그 시각에 '친 자세'
"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import alex_author as A
from alex_author import Pose, hip

ONLY = set(sys.argv[1:])
def want(n): return not ONLY or n in ONLY
def at(pt, pole=None, bend=None): return ('at', pt, pole, bend)
def cz(pt, pole=None, bend=None): return ('chest', pt, pole, bend)
def sh(dx, dy, dz, pole=None, bend=None): return ('sh', (dx, dy, dz), pole, bend)   # 어깨에서 가슴 방향 기준 (팔 길이 ≈ 9.5px)
def add(a, b): return tuple(x + y for x, y in zip(a, b))
LOOK = ('look', (0, 24, -40))

# ═══════════ 대기: 힘 빼고 비스듬히 선 자세 ═══════════
LF, RF = (-2.8, 0.1, -3.0), (3.0, 0.1, 2.6)
def stance(dy=0.0, br=0.0, sw=0.0):
    return Pose(hip=hip((1, 22, 0), (0.5, -0.55 + dy, 0.3)), waist=(1, 3, 1), chest=(2 + br, 4, 1.5), head=('look', (0, 23, -40)),
                lh=sh(-2.2, -8.4 + 0.3 * sw, -2.6 - 0.5 * sw, (-0.4, 0, 1), -28), rh=sh(2.4, -8.8, -0.6 + 0.4 * sw, (0.4, 0, 1), -18), lf=at(LF), rf=at(RF))
STANCE = stance()
def dump(m, n): A.json.dump(m, open(A.os.path.join(A.OUT, n + '.json'), 'w'), separators=(',', ':'))

if want('stance_al'):
    keys = [(0.0, stance()), (1.35, stance(-0.25, 2.2, 1.0)), (2.7, stance())]
    LG = {'LeftForeArm': 0.12, 'RightForeArm': 0.1}
    A.build('stance_al', 2.7, keys, loop=True, kind='loco', lag=LG, blend_in=0.25, blend_out=0.25)
    m = A.build('stance_al_arms', 2.7, keys, loop=True, kind='loco', lag=LG, write=False)
    for b in ('RightLeg', 'LeftLeg', 'RightLowerLeg', 'LeftLowerLeg'): m['bones'].pop(b, None)
    m['bones'].get('AllBody', {}).pop('pos', None); dump(m, 'stance_al_arms')

def gait(name, L, lean, amp, bend, tw):
    """다리 · 엉덩이는 YSM, 위몸만: 팔을 반대로 흔듦 (오토메일 오른팔은 무거워 덜)"""
    def G(s):
        return Pose(hip=hip((0, 0, 0), (0, 0, 0)), waist=(lean * .5, tw * .5 * s, 0), chest=(lean * .5, tw * .5 * s, 0), head=(-lean * .8, -tw * s, 0),
                    lh=sh(-1.6, -8.0, -amp * s - .8, (-0.3, 0, 1), bend), rh=sh(1.8, -8.2, .75 * amp * s - .6, (0.3, 0, 1), bend + 8))
    m = A.build(name, L, [(0, G(1)), (L / 2, G(-1)), (L, G(1))], loop=True, kind='loco', lag={'LeftForeArm': .05, 'RightForeArm': .05}, write=False)
    m['bones'].pop('AllBody', None); dump(m, name)
if want('stance_al_walk'): gait('stance_al_walk', 1.0, 4, 3.2, -22, 8)
if want('run_al'): gait('run_al', 0.6667, 18, 5.5, -60, 16)


# ═══════════ 평타 5타 — 멈춤 자세 H1~H4 가 다음 타의 첫 자세 ═══════════
def lean_to(yaw, lean, roll=0.0):
    """돈 각도와 상관없이 '상대 쪽(-z)' 으로 숙인 회전 (그냥 x 로 숙이면 비튼 방향으로 기울어 머리가 옆으로 꺾임)"""
    return tuple(A.to_bedrock(A.Rb((lean, 0, 0)) @ A.Rb((0, yaw, roll)), (0, yaw, roll)))
def body(yaw, lean, roll=0, pos=(0, 0, 0)):
    """몸통은 한 덩어리: 엉덩이가 대부분 돌고 허리 · 가슴은 조금만 보탬"""
    return dict(hip=hip(lean_to(yaw * .72, lean, roll), pos), waist=(0, yaw * .11, 0), chest=(0, yaw * .17, 0))
CL, CR = (-2.6, 0.1, -6.0), (3.0, 0.1, 3.6)          # 내디딘 발
E, EL = (1, -0.4, 0.4), (-1, -0.4, 0.4)              # 팔꿈치: 바깥 · 뒤
# 치지 않는 팔: 주먹을 옆구리에 붙이고 팔꿈치를 뒤로 (당기는 손). 뒤로 뻗어 두면 힘없이 떠 보임
PR, PL = sh(0.9, -4.6, -1.6, (0.25, -0.2, 1), -112), sh(-0.9, -4.6, -1.6, (-0.25, -0.2, 1), -112)
PR2, PL2 = sh(0.9, -4.4, -0.8, (0.25, -0.1, 1), -116), sh(-0.9, -4.4, -0.8, (-0.25, -0.1, 1), -116)   # 더 당김

def aim(b, side, target, pole, bend, reach=9.4):
    """월드 자리(상대 쪽)를 겨눈 손 → 어깨 기준 값. 팔이 안 닿으면 그 방향으로 reach 까지 (다 편 길이 9.7)"""
    W = A.trunk({'AllBody': {'rot': list(b['hip']['rot']), 'pos': list(b['hip']['pos'])}, 'UpBody': {'rot': list(b['waist'])}, 'UpperBody': {'rot': list(b['chest'])}})
    v = W['UpperBody'][:3, :3].T @ (A.np.array(target, float) - A.shoulder(W, side)); n = float(A.np.linalg.norm(v))
    return sh(*(v * min(1.0, reach / n)), pole, bend)
B1, B1o = body(-58, 26, 0, (0, -2.4, -2.2)), body(-66, 28, 0, (0, -2.7, -2.4))
B2, B2o = body(56, 8, 0, (0.2, -1.2, -1.8)), body(64, 6, 0, (0.2, -1.0, -1.8))
B3, B3o = body(-62, 20, 0, (0, -2.2, -3.4)), body(-68, 21, 0, (0, -2.3, -3.8))
# 감음 0: 오른쪽으로 크게 돌아 칼날 팔을 뒤 위로
W1 = Pose(**body(62, 6, 0, (0.4, -1.4, 1.2)), head=LOOK, rh=sh(6.2, 5.0, 4.8, E, -22), lh=sh(-3.2, -2.2, -8.2, EL, -16), lf=at(LF), rf=at(CR))
# 침 1: 칼날이 오른쪽 위 → 왼쪽 아래. 왼팔은 뒤로 → 그대로 훅의 장전
H1 = Pose(**body(-58, 26, 0, (0, -2.4, -2.2)), head=LOOK, rh=aim(B1, 'R', (-6.0, 12.0, -14.5), E, -8), lh=PL, lf=at(CL), rf=at(CR))
# 침 2: 왼손 훅 — 몸이 반대로 돌며 왼팔이 바깥 → 앞 → 오른쪽 위. 오른팔은 뒤로 → 스트레이트 장전
H2 = Pose(**body(56, 8, 0, (0.2, -1.2, -1.8)), head=LOOK, lh=aim(B2, 'L', (1.0, 22.5, -13.5), EL, -42), rh=PR, lf=at(CL), rf=at(CR))
# 침 3: 오른 스트레이트 — 어깨까지 밀어 넣음
H3 = Pose(**body(-62, 20, 0, (0, -2.2, -3.4)), head=LOOK, rh=aim(B3, 'R', (-0.6, 20.0, -24.0), E, -4, 9.68), lh=PL, lf=at((-2.6, 0.1, -7.0)), rf=at(CR))

def hitset(name, first, hit_, over, L, plant, mids=(), hold=0.42):
    keys = [(0, first)] + list(mids) + [(0.20, hit_), (0.25, over), (hold, hit_), (L, STANCE)]
    A.build(name, L, keys, plant=plant, blend_in=0.08, blend_out=0.25, allow=('얼굴을 가림', '미끄럼', '바쁨', '예비'))

if want('al_1'):
    a = W1.copy(**body(70, 4, 0, (0.4, -1.7, 1.6)), rh=sh(5.6, 5.8, 5.2, E, -24))
    m_ = Pose(**body(6, 18, 0, (0.2, -2.0, -0.6)), head=LOOK, rh=sh(4.6, 2.6, -7.8, E, -8), lh=sh(-1.8, -3.8, -4.8, (-0.4, -0.6, 1), -84), lf=at((-2.8, 1.2, -4.8)), rf=at(CR))
    o = H1.copy(**body(-66, 28, 0, (0, -2.7, -2.4)), rh=aim(B1o, 'R', (-8.0, 11.0, -13.0), E, -8))
    hitset('al_1', W1, H1, o, 1.0, [(0, 0.5, 'R')], [(0.08, a), (0.145, m_)])
if want('al_2'):
    a = H1.copy(**body(-66, 24, 0, (0, -2.8, -1.8)), lh=PL2)
    m_ = Pose(**body(0, 16, 0, (0.1, -2.0, -2.0)), head=LOOK, lh=sh(-5.6, -1.8, -5.0, (-1, -0.2, 0.5), -66), rh=sh(0.6, -5.4, -4.4, (0.4, -0.6, 1), -84), lf=at(CL), rf=at(CR))
    o = H2.copy(**body(64, 6, 0, (0.2, -1.0, -1.8)), lh=aim(B2o, 'L', (2.6, 23.0, -12.8), EL, -42))
    hitset('al_2', H1, H2, o, 1.0, [(0, 0.5, 'R'), (0, 0.5, 'L')], [(0.07, a), (0.14, m_)])
if want('al_3'):
    a = H2.copy(**body(66, 4, 0, (0.2, -1.8, -0.8)), rh=PR2)
    m_ = Pose(**body(6, 14, 0, (0.1, -2.1, -2.4)), head=LOOK, rh=sh(1.0, -2.8, -5.2, (0.5, -0.6, 0.8), -88), lh=sh(0.2, -2.6, -5.8, (-0.5, -0.7, 0.8), -84), lf=at((-2.6, 1.0, -6.6)), rf=at(CR))
    o = H3.copy(**body(-68, 21, 0, (0, -2.3, -3.8)), rh=aim(B3o, 'R', (-1.0, 20.0, -24.0), E, -2, 9.69))
    hitset('al_3', H2, H3, o, 1.0, [(0, 0.5, 'R')], [(0.08, a), (0.14, m_)])

# 침 4: 왼쪽으로 한 바퀴 도는 뛰어차기 — 몸을 옆으로 눕혀 오른발이 앞을 가로지름. 착지는 낮게
def spin(yaw, lean, roll, pos): return dict(hip=hip((lean, yaw, roll), pos), waist=(0, 0, 0), chest=(0, 0, 0))
def feet(b, rt, lt, pr, pl):
    """월드 발 자리 → 다리 각도 (앞 키 각도 pr · pl 에서 가까운 풀이)"""
    W = A.trunk({'AllBody': {'rot': list(b['rot']), 'pos': list(b['pos'])}, 'UpBody': {'rot': [0, 0, 0]}, 'UpperBody': {'rot': [0, 0, 0]}})
    return dict(rf=tuple(A.solve_leg(W['DownBody'], 'R', A.np.array(rt, float), None, prev=list(pr))), lf=tuple(A.solve_leg(W['DownBody'], 'L', A.np.array(lt, float), None, prev=list(pl))))
if want('al_4'):
    LB, EB = hip(lean_to(-398, 20), (0, -2.4, -2.0)), hip((1, -338, 0), (0.5, -0.55, 0.3))
    LFT = feet(LB, (3.0, 0.1, -5.4), (-3.0, 0.1, 3.2), (-40, 0, 12, 40), (0, 0, -10, 30))
    EFT = feet(EB, RF, LF, LFT['rf'], LFT['lf'])
    # 다리는 각도로 (공중이라 발 자리가 없음): (앞으로 −, 비틀기, 바깥 +/−, 무릎)
    s0 = H3.copy(head=(0, 40, 0), rf=(18, 0, 6, 14), lf=(-26, 0, -4, 24))
    t1 = Pose(**spin(-190, 8, 0, (0, 1.0, -2.4)), head=(4, -24, 0), rh=sh(-3.0, -4.4, -6.4, E, -70), lh=sh(3.0, -4.4, -6.4, EL, -70), rf=(-20, 0, 8, 70), lf=(-6, 0, -4, 30))
    k = Pose(**spin(-375, -16, -20, (0, 4.2, -3.6)), head=(10, 14, 14), rh=sh(5.4, -6.4, 2.6, (0.5, 0, 1), -34), lh=sh(1.0, -3.0, -5.2, (-0.7, -0.6, 0.5), -92), rf=(-92, 0, 14, 4), lf=(8, 0, -4, 52))
    o = k.copy(**spin(-402, -18, -22, (0, 4.4, -3.8)), rf=(-96, 0, 6, 2))
    land = Pose(hip=LB, waist=(0, -6, 0), chest=(0, -8, 0), head=(-10, 44, 0), rh=PR, lh=sh(-1.0, -4.0, -5.8, (-0.5, -0.6, 0.8), -72), **LFT)
    end = Pose(hip=EB, waist=(1, 3, 1), chest=(2, 4, 1.5), head=STANCE.head and tuple(A.resolve(STANCE)[0]['Head']['rot']), rh=STANCE.rh, lh=STANCE.lh, **EFT)
    A.build('al_4', 1.1, [(0, s0), (0.10, t1), (0.20, k), (0.27, o), (0.38, land), (0.55, land), (1.1, end)], blend_in=0.08, blend_out=0.25, allow=('얼굴을 가림', '미끄럼', '바쁨', '예비'))

# 침 5: 손뼉 → 땅 짚기. 짚은 채로 버팀 (기둥은 이펙트가 솟음)
if want('al_5'):
    clap = Pose(hip=hip((-6, 4, 0), (0, -0.6, 0.4)), waist=(-3, 0, 0), chest=(-4, 0, 0), head=LOOK, rh=sh(-4.6, -2.8, -6.0, E, -62), lh=sh(4.6, -2.8, -6.0, EL, -62), lf=at(LF), rf=at(RF))
    clap2 = clap.copy(hip=hip((-9, 4, 0), (0, 0.2, 0.8)), rh=sh(-4.6, -1.6, -6.0, E, -62), lh=sh(4.6, -1.6, -6.0, EL, -62))
    slam = Pose(hip=hip((44, 0, 0), (0, -5.8, 1.6)), waist=(12, 0, 0), chest=(12, 0, 0), head=('look', (0, 12, -40)),
                rh=at((2.6, 0.9, -11.0), (1, 0.2, 0.5), -12), lh=at((-2.6, 0.9, -11.0), (-1, 0.2, 0.5), -12), lf=at((-3.8, 0.1, -4.2), (-0.5, 0, -1)), rf=at((3.2, 0.1, 6.0), (0.2, -0.4, -1)))
    o = slam.copy(hip=hip((46, 0, 0), (0, -6.2, 1.6)))
    A.build('al_5', 1.3, [(0, clap), (0.06, clap), (0.16, clap2), (0.30, slam), (0.35, o), (0.72, slam), (1.3, STANCE)], blend_in=0.08, blend_out=0.3, allow=('얼굴을 가림', '미끄럼', '바쁨', '예비'))

print('경고:', {k: v for k, v in A.WARN.items() if v})
