"""'제7성전' (흑건 사수 각성 무기) 3D 모델 + 텍스처 — 받은 설정 그림의 네 모습을 블록으로 옮김 (기술마다 바뀜):
  rifle = 총 (긴 나무 몸통 · 뒤에 크고 각진 회색 덮개 · 앞 쇠깃과 원뿔 포구 · 아래 나무에 구멍)      — 포격 · 질주 · 공중 포격, 각성 기본
  pile  = 말뚝 박는 기계 (회색 몸통을 감싼 굵은 나무 통 · 위 삼각 틀 · 앞 톱니 원판 · 말뚝 · 뒤 갈고리 · 나무 개머리) — 내리찍기 · 말뚝 사출
  blade = 큰 칼 (길고 곧은 칼날 · 등을 따라 앞으로 누운 톱니 · 칼날 밑 붉은 줄)                     — 회전 베기
  base  = 합쳐진 본디 모습 (검은 쐐기 몸통 · 붉은 문장 · 누런 깃 · 은빛 말뚝 끝 · 뒤로 펼친 가시 날개) — 각성 컷신 · 각성기 · 안전장치 해제
모델 좌표 (원점 = 주먹): +y = 주먹 너머 (총구 · 말뚝 · 칼끝), -y = 팔을 따라 뒤, -x = 팔 바깥, +z = 팔 뒤 (팔을 내밀면 아래). z=2 면이 '위' (팔에 닿는 쪽).
부품: (이름, 재질, x0, y0, z0, sx, sy, sz[, (pitch, yaw, roll) 도, (피벗 x, y, z)]) — 돌린 부품은 피벗 둘레로 (좌표는 모델 기준).
만드는 것: client/ScriptureModel.java · textures/entity/scripture.png · (인자를 주면) 렌더러 미리보기용 json · 텍스처 확대
"""
import os, sys, random, math, json
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
JAVA = os.path.join(HERE, '..', 'city-ability', 'src', 'main', 'java', 'bbc', 'client', 'ScriptureModel.java')
PNG = os.path.join(HERE, '..', 'city-ability', 'src', 'main', 'resources', 'assets', 'bbc', 'textures', 'entity', 'scripture.png')
TW, TH = 512, 512
U = 2   # 텍셀 밀도: 총 · 말뚝 기계는 픽셀 단위로 짠 뒤 U 배 (텍셀 = 0.5 픽셀 남짓, 모든 모습이 같은 밀도 — 마인크래프트다운 고른 픽셀)
OY = {'rifle': -16, 'pile': -30, 'pileX': -30, 'blade': -15, 'whip': -15, 'base': -22}   # 쥔 곳 (텍셀 단위)
OX = -2.5   # 팔 바깥으로 (픽셀) — 늘어뜨려 세웠을 때 팔 뒤에 숨지 않게
FSCALE = {'rifle': 0.425, 'pile': 0.425, 'pileX': 0.425, 'blade': 0.375, 'whip': 0.375, 'base': 0.375}   # 텍셀 → 픽셀
FLIP = {'rifle': True, 'pile': True, 'pileX': False, 'base': False, 'blade': True, 'whip': True}   # 팔을 늘어뜨리면: 총 · 말뚝 · 칼은 거꾸로 쥐어 어깨 위로 세움, 본디 모습은 송곳이 아래 · 날개가 어깨 위로

FORMS = {}

def _rot(p, y, r, v):
    """ModelPart 회전 (rotationZYX(roll, yaw, pitch)) 을 점에"""
    p, y, r = (math.radians(q) for q in (p, y, r))
    x, yy, z = v
    yy, z = yy * math.cos(p) - z * math.sin(p), yy * math.sin(p) + z * math.cos(p)
    x, z = x * math.cos(y) + z * math.sin(y), -x * math.sin(y) + z * math.cos(y)
    x, yy = x * math.cos(r) - yy * math.sin(r), x * math.sin(r) + yy * math.cos(r)
    return (x, yy, z)

def _rod(name, mat, piv, rot, L, w, t, back=True, start=0.0):
    """피벗에서 (돌린) -y (back) 또는 +y 쪽으로 뻗는 막대. w = x 두께, t = z 두께"""
    y0 = -L - start if back else start
    return (name, mat, -w / 2, y0, -t / 2, w, L, t, rot, piv)

def _end(piv, rot, L, back=True):
    d = _rot(*rot, (0, -L if back else L, 0))
    return (piv[0] + d[0], piv[1] + d[1], piv[2] + d[2])

# ── 총 (설정 그림 옆모습을 픽셀로 잰 비율: 길이 36 · 원뿔 포구 3.6 · 앞 쇠뭉치 3 (세로 구멍) · 나무 몸통 위에 가는 쇠줄 ·
#    나무 아랫선이 뒤로 갈수록 내려가며 구멍 셋 · 옆에 가로 홈 판 · 쇠띠 하나 · 뒤 덮개는 위가 뒤로 솟고 아래에 긴 받침판 · 뒤 끝 둥근 마개) ──
FORMS['rifle'] = [
    ('house', 'gray', -4, 0, -1, 6, 13, 10),
    ('houseTop', 'gray', -4, 0, 0, 6, 17, 1.5, (12, 0, 0), (0, 0, -2.6)),
    ('houseFront', 'gray', -3.8, 13, 0.6, 5.6, 3, 4.6),
    ('houseRib', 'gray2', -4.2, 4, 1, 0.4, 8, 6),
    ('houseRibR', 'gray2', 1.8, 4, 1, 0.4, 8, 6),
    ('cap', 'light', -2.6, -1.2, 3, 3.2, 1.2, 3.6),
    ('capRing', 'gray2', -2.9, -0.4, 2.7, 3.8, 0.4, 4.2),
    ('skid', 'gray2', -3.5, 2, 9, 5, 18, 1),
    ('skidLip', 'gray2', -3.2, 18, 8, 4.4, 2, 1),
    ('wood', 'wood3', -3, 14, 0.2, 4, 16, 4),
    ('woodMid', 'wood3', -3, 13, 0.6, 4, 9, 5),
    ('belly', 'wood3', -2.9, -13, 0, 3.8, 13, 2.2, (-10, 0, 0), (0, 22, 3.2)),
    ('band', 'light', -3.15, 21.5, 0, 4.3, 0.4, 4.5),
    ('slotL', 'gray2', -3.3, 14, 2.6, 0.4, 7, 0.9),
    ('slotR', 'gray2', 0.9, 14, 2.6, 0.4, 7, 0.9),
    ('slotTop', 'gray2', -3.25, 16, 1.5, 0.3, 3, 0.4),
    ('rail', 'gray2', -1.6, 13, -0.6, 1.2, 17.5, 0.8),
    ('railPostA', 'gray2', -1.4, 20, 0.1, 0.8, 0.8, 0.4),
    ('railPostB', 'gray2', -1.4, 27, 0.1, 0.8, 0.8, 0.4),
    ('front', 'gray', -3.6, 30, -0.6, 5.2, 3, 5.2),
    ('frontTab', 'gray2', -2, 31, 4.6, 2, 1.6, 1.6),
    ('frontLug', 'gray2', -2.5, 29.2, 4.2, 1, 0.8, 1),
    ('sight', 'gray2', -1.5, 31.3, -1.3, 1, 1, 0.8),
    ('cone1', 'light', -2.7, 33, 0.8, 2.4, 1.5, 2.4),
    ('cone2', 'light', -2.4, 34.5, 1.1, 1.8, 1.5, 1.8),
    ('cone3', 'light', -2.1, 36, 1.4, 1.2, 1.2, 1.2),
    ('muzzle', 'gray2', -2.25, 37.2, 1.25, 1.5, 0.5, 1.5),
]
# ── 말뚝 기계 (설정 그림 옆 · 비스듬한 모습): 앞 = 말뚝이 나오는 쪽 — 크고 각진 머리 뭉치 (입처럼 위아래 턱이 둥근 구멍을 물고, 옆에 W 홈 ·
#    아래로 뾰족한 지느러미), 머리 위로 솟아 뒤로 굽는 갈고리 손잡이 (끝에 둥근 꼭지) · 머리 뒤 위에서 뒤로 비스듬히 솟는 나무 개머리 (끝이 넓음) 와 처진 손잡이 ·
#    가운데 쇠띠 둘 두른 나무 통 · 뒤 = 회색 몸 위 사다리꼴 쇠틀, 아래 뒤로 깊어지는 받침판, 맨 뒤 테두리 톱니 원판 (가운데 둥근 마개) ──
_pile = [
    ('rearBody', 'gray', -3, 0, 3, 4, 9, 4.25),
    ('rearPlateL', 'gray2', -3.2, 0.5, 3.4, 0.3, 8, 3.4),
    ('rearPlateR', 'gray2', 0.9, 0.5, 3.4, 0.3, 8, 3.4),
    ('skirtA', 'gray2', -2.6, 0, 7.25, 3.2, 20, 1),
    ('skirtB', 'gray2', -2.6, 0, 8.25, 3.2, 14, 1.25),
    ('skirtC', 'gray2', -2.6, 0, 9.5, 3.2, 7, 1.25),
    ('disc', 'gray2', -4, -1.2, -0.5, 6, 1.2, 11.25),
    ('discCap', 'light', -2.8, -1.8, 2.6, 3.6, 0.6, 5),
    ('sleeve', 'wood2', -3.4, 9, 2.7, 4.8, 17, 4.6),
    ('sleevePatch', 'gray', -3.5, 9, 5.2, 5, 3, 2.3),
    ('bandA', 'light', -3.6, 13, 2.5, 5.2, 0.4, 5),
    ('bandB', 'light', -3.6, 21, 2.5, 5.2, 0.4, 5),
    # 머리 뭉치: 뒤 몸 + 앞판 (팔각) — 앞판에서 뒤로 뻗은 엄니가 몸과 맞물려 옆에서 W 로 보임 (입 모양), 앞판 가운데 둥근 구멍 (검은 테) 에서
    # 두툼한 둥근 깃이 나오고 그 속에서 마디진 말뚝, 머리 아래 용골과 뾰족한 꼭지, 옆에 세로 창
    ('head', 'gray', -4.2, 26, 1.2, 6.4, 5, 8.6),
    ('headTop', 'gray', -3.8, 25, 0.4, 5.6, 4, 1),
    ('face', 'light', -4.4, 31, 2.2, 6.8, 2, 6.4),
    ('faceTop', 'light', -3.4, 31, 1, 4.8, 2, 1.2),
    ('faceLow', 'light', -3.4, 31, 8.6, 4.8, 2, 1.2),
    ('ringT', 'dark', -3, 33, 3, 4, 0.4, 0.8),
    ('ringB', 'dark', -3, 33, 6.8, 4, 0.4, 0.8),
    ('ringL', 'dark', -3, 33, 3.8, 0.8, 0.4, 3),
    ('ringR', 'dark', 0.2, 33, 3.8, 0.8, 0.4, 3),
    ('collarA', 'light', -2.6, 33.4, 4.1, 3.2, 1.6, 2.4),
    ('collarB', 'light', -2.2, 33.4, 3.7, 2.4, 1.6, 3.2),
    ('collarRing', 'gray2', -2, 35, 4.3, 2, 0.6, 2),
    ('spikeA', 'light', -1.9, 35.6, 4.4, 1.8, 6, 1.8),
    ('spikeB', 'light', -1.6, 35.6, 4.1, 1.2, 6, 2.4),
    ('spikeTip', 'light', -1.5, 41.6, 4.8, 1, 1.5, 1),
    ('spikeTip2', 'light', -1.2, 43.1, 5.1, 0.4, 1, 0.4),
    ('keel', 'gray', -2.6, 27, 9.8, 3.2, 4, 1.2),
    ('keelTip', 'gray2', -1.8, 29, 11, 1.6, 1.5, 1),
    ('hookFoot', 'gray', -2, 26.6, -2, 2, 3.2, 3.2),
    ('hookPost', 'gray', -2, 27.2, -5, 2, 2, 3),
    ('hookArm', 'gray', -1, -5, -0.65, 2, 5, 1.3, (10, 0, 0), (-1, 27.8, -4.6)),
    ('hookEnd', 'light', -1.2, -6.4, -1, 2.4, 1.6, 2, (10, 0, 0), (-1, 27.8, -4.6)),
    ('joint', 'gray2', -2.6, 23, 0.4, 3.2, 3, 2.4),
    ('stock', 'wood2', -1.2, -14, -0.9, 2.4, 14, 1.8, (14.5, 0, 0), (-1, 25, 1.5)),
    ('stockButt', 'wood2', -1.3, -14, -1.9, 2.6, 3, 3.2, (14.5, 0, 0), (-1, 25, 1.5)),
    ('grip', 'wood2', -1, -0.6, 0, 2, 1.2, 2.6, (-25, 0, 0), (-1, 18.5, -0.6)),
]
for side, x in (('L', -3.2), ('R', 0.4)):
    _pile += [('framePost' + side, 'gray2', x, 0, 0, 0.8, 0.8, 3),
              ('frameTop' + side, 'gray2', x, 0.5, -0.2, 0.8, 5.5, 0.8),
              ('frameSlope' + side, 'gray2', x, 0, -0.4, 0.8, 5.3, 0.8, (31, 0, 0), (0, 5.8, 0.2))]
for side, x in (('L', -4.45), ('R', 2.2)):
    _pile += [('fang%s%d' % (side, k), 'light', x, 28.6, z, 0.25, 2.4, 1.3) for k, z in enumerate((2.6, 6.1))]
for k, z in enumerate((-0.5, 1.5, 3.5, 5.5, 7.5, 9.5)):
    _pile += [('toothL%d' % k, 'gray2', -4.4, -2, z, 0.9, 0.8, 0.9), ('toothR%d' % k, 'gray2', 1.5, -2, z, 0.9, 0.8, 0.9)]
_pile += [('toothT%d' % k, 'gray2', x, -2, -1.3, 0.9, 0.8, 0.9) for k, x in enumerate((-3.5, -1.5, 0.5))]
_pile += [('toothB%d' % k, 'gray2', x, -2, 10.6, 0.9, 0.8, 0.9) for k, x in enumerate((-3.5, -1.5, 0.5))]
FORMS['pile'] = _pile
# ── 큰 칼 (받은 '대검' 설정 그림 · 3D 조형 사진): 손잡이는 하나 — 뾰족한 손잡이 머리 (구멍) 뒤로 긴 틀 창 속을 가로지르는 감은 손잡이 막대 (금테 둘).
#    칼날은 마디 여덟이 깃털처럼 겹침: 손잡이+첫 날 · 톱날 다섯 · 긴 톱날 · 칼끝. 마디 경계는 톱날 사이 골에서 아래 뒤쪽으로 휘어 내려감.
#    마디마다 큰 판 하나 (옆면 텍스처 = 그 마디 모양 · 테두리 빛 · 이음매 그늘 · 가운데 능선), 판 두께 1.3 픽셀. 단위 = 텍셀 (BLADE_MASK 한 칸)
BLADE_MASK = [
    '                                            #                                                                   ',
    '                                       ######                                                                   ',
    '                                   ########                                                                     ',
    '                                 #########                                                                      ',
    '                              ##########                                                                        ',
    '                           ###########                                                                          ',
    '                        ############                                                                            ',
    '                    ##############                                                                              ',
    '                 ###############                                                                                ',
    '                 ##############           ####       ####                                                       ',
    '                #############         #######     ######       ####                                             ',
    '                ############       ########    ######      ######       ######                                  ',
    '               ###########   ############  ########     #######     ########                                    ',
    '              ###########   ###########   ######   #########     ########                      ##########       ',
    '             #############################################  ##########                 ###################      ',
    '      ##################################################  ########    ###      #######################          ',
    '    #############################################################  ##############################               ',
    '  ######################################################################################                        ',
    ' ########################## ####################################################                                ',
    '############################################################################      ##                            ',
    '########              ##############           #########################################                        ',
    '########              ####       #                    #######################################################   ',
    ' ######               ###                                 ######################################################',
    '   ###                                                        ###############################################   ',
    '                                                                ########################                        ',
    '                                                                 #################                              ',
    '                                                                   #####      ##                                '
]
BLADE_VALLEYS = [27, 40, 50, 61, 71, 86]   # 마디 경계 윗점 (톱날 사이 골)
BLADE_BACK = 6   # 경계가 아래로 내려가며 뒤로 물러나는 칸
BLADE_TEX = {}   # 부품 이름 → (마디 번호, 뒤집기)

def _seg_of(r, c):
    M = BLADE_MASK
    top = 14
    k = 0
    for v in BLADE_VALLEYS:
        t = max(0.0, min(1.0, (r - top) / 8.0))
        if c >= v - BLADE_BACK * (t ** 0.7): k += 1
    return k

SEG = [[(_seg_of(r, c) if BLADE_MASK[r][c] != ' ' else -1) for c in range(len(BLADE_MASK[0]))] for r in range(len(BLADE_MASK))]
ROD_ROW = 21.5   # 손잡이 막대 가운데 줄 (홈 속)

def _blade_group(prefix, mirror=False, z0=0.0, y0=0.0, rot=None, piv=None, spread=0.0):
    """큰 칼 한 벌 (판 일곱 + 손잡이). mirror = 칼끝이 -y 쪽 (본디 모습에서 뒤로 뻗을 때). spread = 마디마다 벌어지는 칸 (뱀칼처럼 풀린 모습, 사이를 쇠줄로 이음)"""
    out = []
    nseg = len(BLADE_VALLEYS) + 1
    for k in range(nseg):
        cells = [(r, c) for r in range(len(SEG)) for c in range(len(SEG[0])) if SEG[r][c] == k]
        r0 = min(r for r, c in cells); r1 = max(r for r, c in cells) + 1
        c0 = min(c for r, c in cells); c1 = max(c for r, c in cells) + 1
        ya = (-c1 - k * spread if mirror else c0 + k * spread) + y0
        name = '%sseg%d' % (prefix, k)
        out.append((name, 'navy', -1.5, ya, r0 + z0, 3, c1 - c0, r1 - r0) + ((rot, piv) if rot else ()))
        BLADE_TEX[name] = (k, c0, c1, r0, r1, mirror)
        if spread and k > 0:   # 앞 마디와 이어 주는 쇠줄 (칼몸 가운데 높이)
            v0 = BLADE_VALLEYS[k - 1] + (k - 1) * spread
            yy = (-(v0 + spread + 1) if mirror else v0 - 1) + y0
            out.append(('%schain%d' % (prefix, k), 'gun2', -0.6, yy, 17.5 + z0, 1.2, spread + 2, 1.2) + ((rot, piv) if rot else ()))
    # 손잡이 막대 (창 속) · 금테 · 손잡이 머리 구멍 마개
    def Y(a, b): return ((-b if mirror else a) + y0, b - a)
    for nm, mat, a, b, w in (('rod', 'wine', 7, 23, 2.6), ('knobA', 'gun2', 7, 8.5, 3.6), ('ringA', 'gold', 10, 11, 3.2), ('ringB', 'gold', 18.5, 19.5, 3.2), ('knobB', 'gun2', 21.5, 23, 3.6)):
        yy, ln = Y(a, b)
        out.append((prefix + nm, mat, -w / 2, yy, ROD_ROW - w / 2 + z0, w, ln, w) + ((rot, piv) if rot else ()))
    return out

FORMS['blade'] = _blade_group('', z0=-ROD_ROW)
FORMS['whip'] = _blade_group('w', z0=-ROD_ROW, spread=7)   # 풀린 뱀칼 (회전 베기 휘두를 때)

# ── 본디 모습 = 합체 상태 (받은 설정 그림 '合体状態'): 앞 = 겹겹 갑각 머리 (붉은 문장 · 구멍 줄 · 옆 둥근 장치) 와 장식 깃을 지난 긴 부리 송곳,
#    머리 위에 말뚝 기계 (회색 몸 · 나무 개머리 · 앞으로 굽은 갈고리), 뒤로 큰 칼이 꼬리처럼 비스듬히 솟아 뻗음 (톱날이 위). 단위 = 텍셀
_base = [
    ('shell', 'navy', -12, -4, 8, 24, 46, 22),
    ('shellTop', 'navy2', -11, 0, 5, 22, 40, 3),
    ('shellTop2', 'navy', -10, 8, 3, 20, 26, 2),
    ('mount', 'gun2', -5, 6, -2, 10, 22, 5),
    ('shellRear', 'navy2', -11, -10, 6, 22, 6, 20),
    ('plateL', 'navy2', -14, 6, 6, 2, 30, 20),
    ('plateR', 'navy2', 12, 6, 6, 2, 30, 20),
    ('plateLowL', 'navy', -13, 12, 30, 9, 26, 5),
    ('plateLowR', 'navy', 4, 12, 30, 9, 26, 5),
    ('jaw', 'navy2', -8, 30, 24, 16, 14, 9),
    ('collar', 'brass', -9, 40, 14, 18, 5, 16),
    ('collarRing', 'brass2', -7, 45, 16, 14, 2, 12),
    ('beak1', 'navy', -5, 47, 17, 10, 9, 9),
    ('beak2', 'navy2', -3.5, 56, 18.5, 7, 9, 6),
    ('beak3', 'navy', -2, 65, 19.5, 4, 8, 4),
    ('beakEdge', 'silver', -1, 65, 23.5, 2, 12, 1.5),
    ('beakTip', 'silver', -1, 73, 20.5, 2, 6, 2),
    ('gear', 'gun', -16, 22, 12, 3, 14, 14),
    ('gearHub', 'gun2', -18, 26, 16, 2, 6, 6),
    ('gearR', 'gun', 13, 22, 12, 3, 14, 14),
    # 위: 말뚝 기계
    ('pileBody', 'gun', -6, 2, -14, 12, 30, 12),
    ('pileWood', 'wood2', -6.5, 8, -15, 13, 16, 11),
    ('pileBand', 'brass2', -7, 13, -15.5, 14, 1.5, 12),
    ('hookPost', 'gun', -2.5, 30, -30, 5, 5, 16),
    ('hookArm', 'gun', -2.5, 16, -33, 5, 16, 4),
    ('hookTip', 'gun2', -2.5, 14, -33, 5, 3, 9),
    ('stock', 'wood2', -3, 0, -3, 6, 26, 6, (-20, 0, 0), (0, 4, -14)),
    ('stockButt', 'wood2', -3.5, 20, -5, 7, 7, 10, (-20, 0, 0), (0, 4, -14)),
]
_base += _blade_group('t', mirror=True, z0=-ROD_ROW, y0=0, rot=(16, 0, 0), piv=(0, 6, 20))   # 칼은 머리 아래 뒤쪽에 손잡이를 꽂고 꼬리처럼 비스듬히 솟음
FORMS['base'] = _base

# 총 · 말뚝 기계: 픽셀 단위로 짠 것을 텍셀 단위로 (U 배)
def _scale(ps, k):
    out = []
    for p in ps:
        q = list(p[:2]) + [v * k for v in p[2:8]]
        if len(p) > 8: q += [p[8], tuple(v * k for v in p[9])]
        out.append(tuple(q))
    return out
FORMS['rifle'] = _scale(FORMS['rifle'], U)
FORMS['pile'] = _scale(FORMS['pile'], U)
def _pile_out(ps, d):
    """말뚝을 앞으로 d 텍셀 뽑은 모습 (박을 때)"""
    out = []
    for p in ps:
        q = list(p)
        if p[0] in ('spikeA', 'spikeB'): q[6] = p[6] + d
        if p[0] in ('spikeTip', 'spikeTip2'): q[3] = p[3] + d
        q[0] = 'x' + p[0]
        out.append(tuple(q))
    return out
FORMS['pileX'] = _pile_out(FORMS['pile'], 26)

# ── 색 · 텍스처 (마인크래프트다운 픽셀 그림: 면마다 밝기 · 테두리 빛과 그늘 · 고른 잡티 · 판 이음 · 리벳 · 나뭇결) ──
COL = {'gun': (92, 95, 102), 'gun2': (70, 72, 78), 'gray': (150, 152, 160), 'gray2': (112, 114, 122), 'gray3': (132, 134, 142),
       'light': (196, 198, 204), 'wood': (116, 64, 40), 'wood2': (132, 60, 40), 'wood3': (134, 80, 52), 'wine': (120, 28, 30),
       'gold': (198, 164, 78), 'brass': (150, 132, 82), 'brass2': (120, 104, 62), 'navy': (58, 62, 78), 'navy2': (70, 75, 94),
       'dark': (52, 52, 58), 'dark2': (42, 42, 48), 'red': (176, 30, 30), 'olive': (168, 160, 96), 'silver': (196, 202, 212)}
# 총 · 말뚝 기계 재질을 피규어 · 합체 그림처럼 짙은 쇳빛으로
REMAP = {('rifle', 'gray'): 'gun', ('rifle', 'gray2'): 'gun2', ('rifle', 'light'): 'gray', ('pile', 'gray'): 'gun', ('pile', 'gray2'): 'gun2', ('pile', 'light'): 'gray',
         ('pileX', 'gray'): 'gun', ('pileX', 'gray2'): 'gun2', ('pileX', 'light'): 'gray', ('pileX', 'wood2'): 'wood3',
         ('pile', 'wood2'): 'wood3'}

def parts():
    out, x, y, row = [], 0, 0, 0
    allp = []
    for form, ps in FORMS.items():
        for p in ps: allp.append((form, p))
    allp.sort(key=lambda fp: -(math.ceil(fp[1][6]) + math.ceil(fp[1][7])))   # 큰 것부터 (선반 채우기)
    for form, p in allp:
        rot = p[8] if len(p) > 8 else None; piv = p[9] if len(p) > 9 else None
        sx, sy, sz = (math.ceil(v) for v in p[5:8])
        w, h = 2 * (sx + sz), sz + sy
        if x + w > TW: x, y, row = 0, y + row, 0
        mat = REMAP.get((form, p[1]), p[1])
        out.append((form, p[0], mat, x, y) + tuple(p[2:8]) + (rot, piv))
        x += w; row = max(row, h)
    assert y + row <= TH, 'texture too small %d' % (y + row)
    return out

def faces(u, v, sx, sy, sz):
    return {'up': (u + sz, v, sx, sz), 'down': (u + sz + sx, v, sx, sz),
            'west': (u, v + sz, sz, sy), 'north': (u + sz, v + sz, sx, sy),
            'east': (u + sz + sx, v + sz, sz, sy), 'south': (u + 2 * sz + sx, v + sz, sx, sy)}

def _cl(c, d): return tuple(max(0, min(255, int(v + d))) for v in c)
def _mul(c, k): return tuple(max(0, min(255, int(v * k))) for v in c)
SHADE = {'north': 1.12, 'south': 0.78, 'west': 1.0, 'east': 0.94, 'up': 0.9, 'down': 0.86}   # north = 위 (팔 쪽), south = 아래

def _blade_face(put, name, u, v, sx, sy, sz, rnd):
    """큰 칼 마디 판: 옆면에 그 마디 모양 (바깥 투명) · 테두리 빛 · 다른 마디와 닿는 곳 그늘 · 톱날 가운데 능선 · 판 가장자리 면은 모양이 닿는 곳만"""
    k, c0, c1, r0, r1, mirror = BLADE_TEX[name]
    def mine(r, c): return 0 <= r < len(SEG) and 0 <= c < len(SEG[0]) and SEG[r][c] == k
    def any_(r, c): return 0 <= r < len(SEG) and 0 <= c < len(SEG[0]) and SEG[r][c] >= 0
    def col(r, c, side):
        base = COL['navy2'] if r < 13 else COL['navy']
        if not any_(r - 1, c) or not any_(r, c - 1): cc = _cl(base, 46)      # 위 · 앞 테두리 빛
        elif not any_(r + 1, c): cc = (172, 186, 210)                         # 아랫날 (밝은 날)
        elif not any_(r, c + 1): cc = _cl(base, 30)
        elif not mine(r, c - 1) or not mine(r - 1, c): cc = _cl(base, -26)     # 앞 마디가 덮는 이음매 그늘
        elif not mine(r, c + 1) or not mine(r + 1, c): cc = _cl(base, 18)      # 이음매 턱 빛
        else:
            cc = _cl(base, rnd.randint(-4, 4))
            if r < 13 and (r + c) % 5 == 0: cc = _cl(base, 10)                # 톱날 결 (비스듬한 능선)
            if k == 0 and r in (19, 20) and c in (2, 3, 5, 6) and SEG[r][c] == 0 and c < 8: cc = (24, 24, 30)   # 손잡이 머리 구멍 둘
        return _mul(cc, side)
    f = faces(u, v, sx, sy, sz)
    for fname in ('west', 'east'):
        fu, fv, w, h = f[fname]
        for j in range(h):
            for i in range(w):
                c = (c1 - 1 - j) if mirror else (c0 + j)
                r = (r1 - 1 - i) if fname == 'west' else (r0 + i)   # MC: 서쪽 면은 왼쪽 = z 큰 쪽, 동쪽 면은 왼쪽 = z 작은 쪽
                if mine(r, c): put(fu + i, fv + j, col(r, c, SHADE[fname]))
    # 위 · 아래 가장자리 (north = z 작은 쪽 = 위 줄, south = 아래 줄): 그 줄에 모양이 있을 때만
    for fname, rr in (('north', r0), ('south', r1 - 1)):
        fu, fv, w, h = f[fname]
        for j in range(h):
            c = (c1 - 1 - j) if mirror else (c0 + j)
            if mine(rr, c):
                for i in range(w): put(fu + i, fv + j, _mul(_cl(COL['navy'], 20 if fname == 'north' else -10), SHADE[fname]))

def _deco(form, name, mat, fname, i, j, w, h, c, base):
    """부품별 그림 (텍셀 단위)"""
    side = fname in ('west', 'east')
    D = (26, 24, 26)
    if form == 'rifle':
        if name == 'wood' and side:
            for cy in (h // 3, 2 * h // 3):   # 십자 새김 둘 + 글씨 줄
                if i == w // 2 and abs(j - cy) <= 4: return (58, 30, 20)
                if j == cy - 2 and abs(i - w // 2) <= 2: return (58, 30, 20)
            if i == w // 2 - 2 and h // 3 - 3 <= j <= h // 3 + 3 and j % 2 == 0: return (70, 38, 26)
        if name == 'belly' and side and i >= w - 3 and (j // 3) % 3 == 1: return D   # 구멍
        if name == 'front' and side and 2 <= j <= 4 and 2 <= i <= w - 3: return (110, 56, 36)
        if name in ('house', 'houseTop') and side and (i, j) in ((2, 2), (w - 3, 2), (2, h - 3), (w - 3, h - 3)): return (40, 42, 46)
        if name == 'house' and side and j in (h // 2, h // 2 + 1) and 3 < i < w - 3: return _cl(base, -22)
    if form == 'pile':
        if name == 'head' and side:
            t = (j % 8); a = abs(t - 4)
            if 4 <= i <= w - 5 and abs((i - w // 2)) == a + 1: return D   # W 홈
        if name in ('rearBody', 'frontBody', 'sleeve', 'head') and side and (i, j) in ((2, 2), (w - 3, 2), (2, h - 3), (w - 3, h - 3)): return (40, 42, 46)
        if name == 'rearBody' and side and (i == j or i == j - 4): return _cl(base, -18)
        if name.startswith('skirt') and side and j % 6 == 2 and i == w // 2: return D
        if name == 'bore' and fname == 'south': return D
    if form == 'base':
        if name in ('plateL', 'plateR') and side:   # 붉은 문장 (날개 펼친 십자)
            cx, cy = w // 2, h // 2
            dx, dy = i - cx, j - cy
            if (abs(dx) == abs(dy) // 2 and abs(dy) <= 10) or (dy == 0 and abs(dx) <= 9) or (dx == 0 and abs(dy) <= 6) or (abs(dy) == 3 and abs(dx) <= 4): return (196, 36, 34)
        if name in ('shell', 'plateLowL', 'plateLowR', 'jaw') and side and j % 5 == 2 and (i * 3 + j) % 7 == 0: return (36, 38, 48)   # 구멍 줄
        if name.startswith('gear') and side:
            cx, cy = w / 2 - 0.5, h / 2 - 0.5
            d = math.hypot(i - cx, j - cy)
            if abs(d - min(w, h) / 2 + 2) < 0.8: return (150, 152, 160)
            if d < 2: return D
        if name.startswith('beak') and side and j % 3 == 0: return _cl(base, -12)
    return None

def texture(P):
    im = Image.new('RGBA', (TW, TH), (0, 0, 0, 0))
    px = im.load(); rnd = random.Random(7)
    def put(x, y, c):
        if 0 <= x < TW and 0 <= y < TH: px[int(x), int(y)] = tuple(c) + (255,)
    for form, name, mat, u, v, x0, y0, z0, sx, sy, sz, rot, piv in P:
        sx, sy, sz = (math.ceil(q) for q in (sx, sy, sz))
        if name in BLADE_TEX:
            _blade_face(put, name, u, v, sx, sy, sz, rnd); continue
        base0 = COL[mat]
        wood = mat.startswith('wood') or mat == 'wine'
        for fname, (fu, fv, w, h) in faces(u, v, sx, sy, sz).items():
            base = _mul(base0, SHADE[fname])
            along_j = h >= w   # 결 방향 = 면의 긴 쪽
            for j in range(h):
                for i in range(w):
                    c = _cl(base, rnd.randint(-5, 5))
                    if wood:   # 나뭇결: 긴 쪽을 따라 물결치는 어두운 줄 · 옹이
                        a, b = (i, j) if along_j else (j, i)
                        if (a + int(1.5 * math.sin(b / 4.0 + a))) % 3 == 0: c = _cl(base, -16)
                        if mat == 'wine' and (a + b) % 4 == 0: c = _cl(base, -26)   # 감은 끈
                    else:
                        if rnd.random() < 0.025: c = _cl(base, 22)   # 긁힘
                        if along_j and h > 14 and j % 12 == 0 and 0 < j < h - 1: c = _cl(base, -20)   # 판 이음
                    # 테두리: 위 · 왼쪽 빛, 아래 · 오른쪽 그늘
                    if j == 0 or i == 0: c = _cl(c, 26)
                    elif j == h - 1 or i == w - 1: c = _cl(c, -24)
                    d = _deco('pile' if form == 'pileX' else form, name[1:] if form == 'pileX' else name, mat, fname, i, j, w, h, c, base)
                    put(fu + i, fv + j, d if d else c)
    return im

def java(P):
    rows = []
    for form, name, mat, u, v, x0, y0, z0, sx, sy, sz, rot, piv in P:
        r = rot or (0, 0, 0); pv = piv or (0, 0, 0)
        rows.append('            {%d, %d, %d, %sf, %sf, %sf, %sf, %sf, %sf, %sf, %sf, %sf, %sf, %sf, %sf}' % (
            list(FORMS).index(form), u, v, x0, y0, z0, sx, sy, sz, pv[0], pv[1], pv[2], r[0], r[1], r[2]))
    names = ', '.join('"%s"' % f for f in FORMS)
    flips = ', '.join('true' if FLIP[f] else 'false' for f in FORMS)
    return f'''package bbc.client;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * '제7성전' (흑건 사수 각성 무기) — tools/gen_scripture.py 가 만듦 (고치지 말고 다시 만들 것).
 * 모습 넷: {names}. 단위 1 = 1 픽셀 (× FSCALE[모습]). 원점 = 주먹, +y = 주먹 너머, +z = 팔 뒤 (팔을 내밀면 아래).
 */
public final class ScriptureModel {{
    private ScriptureModel() {{}}
    public static final Identifier TEX = Identifier.of("bbc", "textures/entity/scripture.png");
    static final float[] FSCALE = {{{', '.join(str(FSCALE[f]) + 'f' for f in FORMS)}}};
    /** 팔 바깥으로 (픽셀, 뒤집기 전에) */
    static final float OX = {OX}f;
    public static final String[] FORMS = {{{names}}};
    /** 팔을 늘어뜨리면 거꾸로 쥐어 세우는 모습 */
    static final boolean[] FLIP = {{{flips}}};
    static final float[] OY = {{{', '.join(str(OY[f]) + 'f' for f in FORMS)}}};
    /** {{폼, u, v, x0, y0, z0, sx, sy, sz, 피벗 x, y, z, pitch, yaw, roll (도)}} — 돌린 부품은 피벗 둘레로 */
    private static final float[][] BOX = {{
{',\n'.join(rows)}
    }};
    static final ModelPart[] PART = build();

    private static ModelPart[] build() {{
        ModelPart[] out = new ModelPart[FORMS.length];
        for (int f = 0; f < FORMS.length; f++) {{
            List<ModelPart.Cuboid> c = new ArrayList<>();
            Map<String, ModelPart> kids = new HashMap<>();
            for (float[] r : BOX) {{
                if ((int) r[0] != f) continue;
                if (r[12] == 0 && r[13] == 0 && r[14] == 0) {{
                    c.add(new ModelPart.Cuboid((int) r[1], (int) r[2], r[3], r[4], r[5], r[6], r[7], r[8], 0, 0, 0, false, {TW}, {TH}, EnumSet.allOf(Direction.class)));
                }} else {{
                    ModelPart k = new ModelPart(List.of(new ModelPart.Cuboid((int) r[1], (int) r[2], r[3], r[4], r[5], r[6], r[7], r[8], 0, 0, 0, false, {TW}, {TH}, EnumSet.allOf(Direction.class))), Map.of());
                    k.setPivot(r[9], r[10], r[11]);
                    k.setAngles((float) Math.toRadians(r[12]), (float) Math.toRadians(r[13]), (float) Math.toRadians(r[14]));
                    kids.put("k" + kids.size(), k);
                }}
            }}
            out[f] = new ModelPart(c, kids);
        }}
        return out;
    }}

    public static int form(String name) {{ for (int i = 0; i < FORMS.length; i++) if (FORMS[i].equals(name)) return i; return -1; }}
    public static VertexConsumer buffer(VertexConsumerProvider vcp) {{ return vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(TEX)); }}
    public static void render(MatrixStack ms, VertexConsumer vc, int light, int form) {{
        ms.push();
        form = Math.max(0, Math.min(PART.length - 1, form));
        ms.scale(FSCALE[form], FSCALE[form], FSCALE[form]);   // ModelPart 는 픽셀 단위 (안에서 /16)
        ms.translate(0, OY[form] / 16f, 0);
        PART[form].render(ms, vc, light, OverlayTexture.DEFAULT_UV);
        ms.pop();
    }}
}}
'''

def preview_json(P, form):
    """렌더러 (팔 좌표: 주먹 = (-1, 10)) 미리보기용 상자 — 돌린 부품은 꼭짓점째"""
    out = []
    for f, name, mat, u, v, x0, y0, z0, sx, sy, sz, rot, piv in P:
        if f != form: continue
        cs = []
        pv = piv or (0, 0, 0)
        p, yw, rl = (math.radians(a) for a in (rot or (0, 0, 0)))
        # ModelPart: 피벗으로 옮긴 뒤 rotationZYX(roll, yaw, pitch) — 상자 좌표는 피벗 기준
        def R(q):
            x, y, z = q
            y, z = y * math.cos(p) - z * math.sin(p), y * math.sin(p) + z * math.cos(p)
            x, z = x * math.cos(yw) + z * math.sin(yw), -x * math.sin(yw) + z * math.cos(yw)
            x, y = x * math.cos(rl) - y * math.sin(rl), x * math.sin(rl) + y * math.cos(rl)
            return x, y, z
        for dx in (0, sx):
            for dy in (0, sy):
                for dz in (0, sz):
                    q = R((x0 + dx, y0 + dy, z0 + dz))
                    q = (q[0] + pv[0], q[1] + pv[1], q[2] + pv[2])
                    S = FSCALE[form]; cs.append([q[0] * S + OX - 1, (q[1] + OY[form]) * S + 10, q[2] * S])
        c = COL[mat]
        out.append({'v': cs, 'col': (c[0] << 16) | (c[1] << 8) | c[2]})
    return {'flip': FLIP[form], 'fx': OX - 1, 'boxes': out}

if __name__ == '__main__':
    P = parts()
    im = texture(P)
    os.makedirs(os.path.dirname(PNG), exist_ok=True)
    im.save(PNG)
    open(JAVA, 'w').write(java(P))
    if len(sys.argv) > 1:
        im.resize((TW * 3, TH * 3), Image.NEAREST).save(sys.argv[1] + '_tex.png')
        for f in FORMS: open('%s_%s.json' % (sys.argv[1], f), 'w').write(json.dumps(preview_json(P, f)))
    print('ok', PNG)
