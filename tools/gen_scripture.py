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
TW, TH = 256, 512
SCALE = 0.85
OY = {'rifle': -8, 'pile': -15, 'blade': 20, 'base': -12}   # 무기를 주먹 앞으로 (픽셀) — 쥔 곳이 뒤쪽이 되게 (늘어뜨려 세우면 대부분이 어깨 위로)
OX = -2.5   # 팔 바깥으로 (픽셀) — 늘어뜨려 세웠을 때 팔 뒤에 숨지 않게
FSCALE = {'rifle': 0.85, 'pile': 0.85, 'blade': 0.22, 'base': 0.85}   # 모습마다 크기 (큰 칼은 텍셀 단위로 짜서 작게)
FLIP = {'rifle': True, 'pile': True, 'base': False, 'blade': True}   # 팔을 늘어뜨리면: 총 · 말뚝 · 칼은 거꾸로 쥐어 어깨 위로 세움, 본디 모습은 송곳이 아래 · 날개가 어깨 위로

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
# ── 큰 칼 (받은 피규어 사진 = 전체 실루엣, '대검' 설정 그림 = 구조 · 스케치에 그려진 분리된 마디): 큰 판 몇 장 + 텍스처 (마인크래프트답게).
#    마디 여덟 — 손잡이 마디 (뾰족한 끝 · 창 둘 뚫린 틀 · 붉은 감은 손잡이 · 크게 솟는 첫 날) · 톱날 마디 다섯 (마디마다 칼끝 쪽으로 누운 톱날 하나) ·
#    긴 톱날 마디 · 칼끝 마디. 마디마다 얇은 판 하나 (옆면 텍스처가 그 마디 모양, 바깥은 투명) + 칼몸 두께 심 상자 + 이음매 마디 고리.
#    손잡이 끝에서 뒤로 긴 붉은 자루 (금띠 셋). 단위 = 텍셀 (BLADE_MASK 한 칸), 크기는 FSCALE 로 맞춤.
BLADE_MASK = [
    '                                                              ######                                                                                                                            ',
    '                                                          #########                                                                                                                             ',
    '                                                      ############                                                                                                                              ',
    '                                                    ############                                                                                                                                ',
    '                                                 ##############                                                                                                                                 ',
    '                                              ###############                                                                                                                                   ',
    '                                            ################                                                                                                                                    ',
    '                                         ################                                                                                                                                       ',
    '                                       ################                                                                                                                                         ',
    '                                     ######## #######                                                                                                                                           ',
    '                                   #################                                                                                                                                            ',
    '                            #       ##############                                                                                                                                              ',
    '                            #       #############                                     #                                                                                                         ',
    '                           ###    #############                  ######           #####                                                                                                         ',
    '                           ###################                ########         #######             ##                                                                                           ',
    '                          ##################               #########        ########          #######                                                                                           ',
    '                          #################             ##########       ########          ########            #####                                                                            ',
    '                         #################         #############    ###########         #########          ########                                                                             ',
    '                        ################      ################    ##########      #############         #########                                                                               ',
    '                        ################     ###############     #########     #############        ###########                                                                                 ',
    '                       #################    ################   ##########     ############      ############                              ###############                                       ',
    '                     ####################  ##############################  ############     #############                          ######################                                       ',
    '                  ####################################################################    ############                      ##########################                                          ',
    '      ##############################################################################################     ########################################                                               ',
    '     #############################################################################################     ###################################                                                      ',
    '     ###############################################################################################################################                                                            ',
    '    ############################################################################################################## ###########                                                                  ',
    '   ######################################################################################################################                                                                       ',
    '  ######              ###                      #######################################################################                                                                          ',
    ' #######              ###                      ####################################################################                                                                             ',
    ' #######              ###                      ###################################################################       ########                                                               ',
    '########rrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrr#####                         ###############################################################                ##################################  ',
    '########rrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrr####                                ############################################################################################################ ',
    ' ######                                                                                #####################################################################################################    ',
    '  ###                                                                                      ########################################################################################             ',
    '                                                                                              #############################################################                                     ',
    '                                                                                                #########################################                                                       ',
    '                                                                                                   ###############################                                                              ',
    '                                                                                                     #########################                                                                  ',
    '                                                                                                      #####################                                                                     ',
    '                                                                                                        ##########                                                                              '
]
BLADE_SEAMS = [0, 42, 60, 74, 89, 104, 124, 150, 192]
ZOFF = 8   # 칼 가운데가 팔 조금 뒤에 오게
BLADE_TEX = {}   # 부품 이름 → (마스크 열 c0, c1, 행 r0, r1, 판인가)
def _blade_parts():
    out = []
    M = BLADE_MASK
    for k in range(len(BLADE_SEAMS) - 1):
        c0, c1 = BLADE_SEAMS[k], BLADE_SEAMS[k + 1]
        rs = [r for r in range(len(M)) if any(M[r][c] != ' ' for c in range(c0, c1))]
        r0, r1 = min(rs), max(rs) + 1
        out.append(('seg%d' % k, 'navy', -1, c0, r0 - ZOFF, 2, c1 - c0, r1 - r0))   # 마디 판 (두께 ≈ 0.6 픽셀)
        BLADE_TEX['seg%d' % k] = (c0, c1, r0, r1, True)
        full = [r for r in range(r0, r1) if sum(M[r][c] != ' ' for c in range(c0, c1)) >= 0.92 * (c1 - c0)]
        if full:   # 칼몸 심 (꽉 찬 줄들) — 두께 1.2 픽셀
            fr0, fr1 = min(full), max(full) + 1
            out.append(('core%d' % k, 'navy', -3, c0 + 0.3, fr0 - ZOFF, 6, c1 - c0 - 0.6, fr1 - fr0))
            BLADE_TEX['core%d' % k] = (c0, c1, fr0, fr1, False)
    pz = 31.5 - ZOFF   # 자루: 붉은 손잡이 높이에서 뒤로
    out += [('pole', 'wine', -3.5, -50, pz - 3.5, 7, 50, 7),
            ('poleCap', 'gray2', -4.5, -54, pz - 4.5, 9, 4, 9)]
    out += [('poleBand%d' % k, 'gold', -4.2, y, pz - 4.2, 8.4, 2, 8.4) for k, y in enumerate((-6, -27, -47))]
    return out
FORMS['blade'] = _blade_parts()
# ── 본디 모습 (검은 갑각 쐐기 몸통 (판이 겹침 · 붉은 문장) · 누런 깃 · 마디진 은빛 송곳 · 위로 솟은 붉은 기둥 둘 (회색 마개) · 옆 둥근 톱니바퀴 ·
#    등에서 뒤로 솟는 큰 날개 (굽은 뼈대 + 깃털 가시 열둘) · 아래로 처진 작은 날개) ──
_base = [
    ('core', 'dark', -4.5, -8, 1, 6, 16, 8),
    ('plateTop', 'dark2', -4, -6, 0, 5, 15, 1.2),
    ('plateSideL', 'dark2', -5.2, -6, 2, 0.7, 13, 6),
    ('plateSideR', 'dark2', 1.5, -6, 2, 0.7, 13, 6),
    ('plateLow', 'dark2', -3.8, -5, 9, 4.6, 11, 1.5),
    ('rearPlate', 'dark2', -4, -9.5, 2, 5, 1.5, 6),
    ('taper', 'dark', -4, 8, 2, 5, 3, 6),
    ('collar', 'olive', -3.6, 11, 2.5, 4.2, 2, 5),
    ('drill1', 'silver', -3, 13, 3.5, 3, 3, 3),
    ('drill2', 'silver', -2.6, 16, 3.9, 2.2, 3, 2.2),
    ('drill3', 'silver', -2.25, 19, 4.25, 1.5, 3, 1.5),
    ('drill4', 'silver', -1.95, 22, 4.55, 0.9, 3, 0.9),
    ('postA', 'wood', -3.6, -6, -4, 2, 2, 5),
    ('postABand', 'gray2', -3.8, -6.2, -2, 2.4, 2.4, 0.6),
    ('capA', 'gray', -3.9, -6.4, -5.5, 2.6, 2.8, 1.5),
    ('postB', 'wood', -3.6, -1, -3, 2, 2, 4),
    ('capB', 'gray', -3.9, -1.4, -4.5, 2.6, 2.8, 1.5),
    ('gear', 'light', -6.5, -1, 4, 1.3, 4, 4),
    ('gearHub', 'gray2', -7, 0, 5, 0.5, 2, 2),
]
# 큰 날개: 굽은 뼈대 두 마디 (몸 등에서 뒤 · 위 · 바깥으로) + 마디를 따라 깃털 가시
P0, R1, L1 = (-4, 4, 0.5), (28, 30, 0), 16
P1 = _end(P0, R1, L1); R2, L2 = (48, 34, 0), 13
_base += [_rod('spine1', 'dark2', P0, R1, L1, 1.4, 2), _rod('spine2', 'dark2', P1, R2, L2, 1.2, 1.6)]
k = 0
for P, R, L in ((P0, R1, L1), (P1, R2, L2)):
    for t in (0.15, 0.4, 0.65, 0.9):
        q = _end(P, R, L * t)
        a = R[0] + 34 + 10 * t
        _base += [_rod('feather%d' % k, 'dark', q, (a, R[1] + 6, 0), 13 - k * 0.9, 0.8, 1.2),
                  _rod('featherTip%d' % k, 'dark2', q, (a, R[1] + 6, 0), 2.4, 0.5, 0.6, start=13 - k * 0.9)]
        k += 1
# 아래 작은 날개
for j, (y, L, a) in enumerate(((5, 12, -40), (2, 10, -52), (-1, 8, -64), (-4, 6, -76))):
    _base += [_rod('fin%d' % j, 'dark', (-2, y, 9.5), (a, 26, 0), L, 0.8, 1.2)]
FORMS['base'] = _base

COL = {'gray': ((150, 152, 160), (178, 180, 188), (118, 120, 128)), 'gray2': ((112, 114, 122), (140, 142, 150), (86, 88, 96)),
       'light': ((196, 198, 204), (226, 228, 232), (160, 162, 170)), 'wood': ((116, 64, 40), (142, 84, 56), (88, 46, 28)),
       'wood3': ((134, 80, 52), (160, 102, 70), (104, 60, 38)),
       'wood2': ((158, 72, 46), (184, 96, 64), (124, 54, 34)), 'dark': ((58, 58, 64), (84, 84, 92), (40, 40, 46)),
       'gray3': ((132, 134, 142), (160, 162, 170), (104, 106, 114)), 'dark2': ((46, 46, 52), (70, 70, 78), (32, 32, 38)),
       'navy': ((64, 68, 84), (86, 92, 110), (48, 50, 62)), 'navy2': ((76, 82, 100), (98, 106, 126), (58, 62, 76)),
       'seam': ((34, 36, 44), (50, 52, 62), (26, 28, 34)), 'edge': ((150, 160, 180), (184, 194, 212), (126, 136, 156)),
       'wine': ((128, 30, 32), (156, 46, 46), (96, 20, 22)), 'gold': ((196, 164, 80), (226, 196, 110), (160, 130, 60)),
       'red': ((176, 30, 30), (214, 50, 46), (130, 20, 20)), 'olive': ((172, 164, 96), (200, 192, 120), (136, 128, 70)),
       'silver': ((190, 196, 206), (236, 240, 246), (150, 156, 168))}
WHITE_LINE = (40, 30, 26)

def parts():
    """(폼, 이름, 재질, u, v, x0, y0, z0, sx, sy, sz, 각, 피벗) — UV 는 선반 채우기로 자동"""
    out, x, y, row = [], 0, 0, 0
    for form, ps in FORMS.items():
        for p in ps:
            rot = p[8] if len(p) > 8 else None; piv = p[9] if len(p) > 9 else None
            sx, sy, sz = (math.ceil(v) for v in p[5:8])
            w, h = 2 * (sx + sz), sz + sy
            if x + w > TW: x, y, row = 0, y + row, 0
            out.append((form, p[0], p[1], x, y) + tuple(p[2:8]) + (rot, piv))
            x += w; row = max(row, h)
    assert y + row <= TH, 'texture too small'
    return out

def faces(u, v, sx, sy, sz):
    return {'up': (u + sz, v, sx, sz), 'down': (u + sz + sx, v, sx, sz),
            'west': (u, v + sz, sz, sy), 'north': (u + sz, v + sz, sx, sy),
            'east': (u + sz + sx, v + sz, sz, sy), 'south': (u + 2 * sz + sx, v + sz, sx, sy)}

def _blade_face(put, px, name, u, v, sx, sy, sz):
    """큰 칼 마디: 옆면 (x 쪽 두 면) 에 마스크 모양을 그림 (바깥 투명) — 서쪽 면은 왼쪽 = z 작은 쪽, 동쪽 면은 거울. 다른 면은 판이면 투명, 심이면 칼몸 색"""
    c0, c1, r0, r1, plane = BLADE_TEX[name]
    M = BLADE_MASK
    NAVY, NAVY2, LIGHT, EDGE, SEAM, RED, RED2 = (60, 64, 80), (72, 78, 96), (96, 104, 124), (176, 190, 214), (38, 40, 50), (132, 30, 30), (92, 18, 20)
    def at(r, c): return 0 <= r < len(M) and 0 <= c < len(M[0]) and M[r][c] != ' '
    def col(r, c):
        ch = M[r][c]
        if ch == 'r': return RED2 if (c % 3 == 0) else RED
        if c == c0 and c0 > 0 and r >= 21: return SEAM   # 마디 이음매 (칼몸에만)
        if c == c0 + 1 and c0 > 0 and r >= 21: return LIGHT   # 이음매 옆 밝은 턱
        if not at(r + 1, c): return EDGE      # 아랫날 (밝게)
        if not at(r - 1, c) or not at(r, c - 1) or not at(r, c + 1): return LIGHT   # 윤곽
        return NAVY2 if r < 22 else NAVY
    f = faces(u, v, sx, sy, sz)
    for fname in ('west', 'east'):
        fu, fv, w, h = f[fname]   # w = z 칸, h = y 칸
        for j in range(h):
            for i in range(w):
                c = c0 + j
                r = r0 + (i if fname == 'west' else w - 1 - i)
                if c < c1 and r < r1 and at(r, c): put(fu + i, fv + j, col(r, c))
    if True:   # 위아래 · 앞뒤 면 (판은 그 줄 · 칸에 칼이 있을 때만)
        for fname in ('up', 'down', 'north', 'south'):
            fu, fv, w, h = f[fname]
            for j in range(h):
                for i in range(w):
                    if not plane: put(fu + i, fv + j, NAVY)

def texture(P):
    im = Image.new('RGBA', (TW, TH), (0, 0, 0, 0))
    px = im.load(); rnd = random.Random(7)
    def put(x, y, c):
        if 0 <= x < TW and 0 <= y < TH: px[int(x), int(y)] = tuple(c) + (255,)
    for form, name, mat, u, v, x0, y0, z0, sx, sy, sz, rot, piv in P:
        sx, sy, sz = (math.ceil(q) for q in (sx, sy, sz))
        base, hi, lo = COL[mat]
        if form == 'blade' and name in BLADE_TEX:
            _blade_face(put, px, name, u, v, sx, sy, sz); continue
        for f, (fu, fv, w, h) in faces(u, v, sx, sy, sz).items():
            for j in range(h):
                for i in range(w):
                    edge = i == 0 or j == 0 or i == w - 1 or j == h - 1
                    c = hi if (edge and j == 0) else lo if edge else base
                    if mat.startswith('wood'):
                        c = lo if (i * 5 + (j // 4) * 3) % 7 == 0 or edge and i in (0, w - 1) else base
                    side = f in ('west', 'east')   # 옆면 (x 쪽) = 그림에서 보이는 면
                    D = (30, 24, 20)
                    if form == 'rifle':
                        if name == 'wood' and side:   # 십자 새김 · 글씨 줄
                            cx = w // 2
                            for cy in (5, 10):
                                if i == cx and cy - 2 <= j <= cy + 2: c = WHITE_LINE
                                if j == cy - 1 and cx - 1 <= i <= cx + 1: c = WHITE_LINE
                            if j in (3, 4) and i in (cx - 1,) : c = WHITE_LINE
                        if name == 'belly' and side and (j in (1, 2) or j in (5, 6) or j in (9, 10)) and i >= w - 2: c = D   # 아래 구멍 셋
                        if name == 'front' and side and 1 <= j <= 2 and 1 <= i <= 3: c = (120, 60, 40)   # 세로 구멍 (안에 나무)
                        if name == 'house' and side and (i, j) in ((1, 2), (w - 2, 2), (1, h - 2), (w - 2, h - 2), (w // 2, 6)): c = (60, 62, 68)   # 리벳
                        if name == 'house' and side and j == 9 and 2 <= i < w - 2: c = lo
                        if name == 'cap' and f == 'north' and (i, j) == (w // 2, h // 2): c = D
                    if form == 'pile':
                        if name == 'head' and side and (abs((j % 4) - 2) == abs(i - w // 2) - 1 and 2 <= j <= 5): c = lo   # 옆 W 홈
                        if name == 'head' and side and (i, j) in ((1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2)): c = (70, 72, 78)
                        if name == 'bore' and f == 'south' : c = D
                        if name in ('rearBody', 'sleeve') and side and (i, j) in ((1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2)): c = (70, 72, 78)
                        if name == 'discCap' and f == 'north' and (i, j) == (w // 2, h // 2): c = D
                        if name.startswith('skirt') and side and i == w // 2 and j % 4 == 1: c = D
                        if name == 'hookEnd' and side and (i, j) == (w // 2, h // 2): c = D
                    if form == 'base':
                        if name in ('plateSideL', 'plateSideR') and side:   # 붉은 문장 (날개 달린 십자)
                            cx, cy = w // 2, h // 2
                            if (abs(i - cx) == abs(j - cy) and abs(i - cx) <= 2) or (j == cy and abs(i - cx) <= 3) or (i == cx and abs(j - cy) <= 3): c = (190, 30, 30)
                        if name.startswith('drill') and j % 2 == 1: c = (110, 116, 126)   # 송곳 마디 줄
                        if name == 'core' and (i + j) % 5 == 0: c = lo   # 갑각 무늬
                    if form == 'blade':
                        if name.startswith('seg') or name.startswith('tip'):
                            if side and i == w - 1: c = (226, 230, 236)   # 날 (아래)
                            if side and i == 1 and j % 4 == 2: c = (236, 240, 244)   # 톱날 밑 흰 점
                        if name == 'frame' and side and 2 <= i <= w - 2 and (1 <= j <= 6 or 8 <= j <= 12): c = (24, 22, 24)   # 긴 창 둘
                        if name == 'frame' and side and i == w - 2 and j in (2, 7, 12): c = (90, 92, 98)
                    if form == 'blade' and name.startswith('b'): c = hi if (f in ('west', 'east') and rnd.random() < 0.04) else base
                    if form == 'blade' and name == 'pole' and side and j % 3 == 0: c = lo   # 감은 끈   # 칸 상자 사이 줄무늬 없게
                    if mat in ('gray', 'gray2', 'dark') and c == base and rnd.random() < 0.05: c = lo
                    put(fu + i, fv + j, c)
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
        c = COL[mat][0]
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
