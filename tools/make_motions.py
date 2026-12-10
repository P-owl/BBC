"""
도시 능력자 모션 생성기 — playerAnimator(Emotecraft JSON 형식 3판) 파일을 만든다.
    python tools/make_motions.py            # JSON 만들기
    python tools/preview_motions.py         # 미리보기 그림 (tools/preview/)
결과: city-ability/src/main/resources/assets/bbc/player_animations/<이름>.json

■ 축 방향 (playerAnimator·마인크래프트 소스에서 확인)
  body(몸 전체)  pitch + = 뒤로 젖힘   yaw + = 왼쪽으로 돎(오른어깨가 앞으로)   축은 발에서 0.7칸 위
  head           pitch + = 아래를 봄   yaw + = 오른쪽을 봄
  팔·다리        pitch - = 앞으로 올림 (-90 = 앞으로 쭉)   yaw + = 내 오른쪽으로 휘두름
                 오른팔 roll + = 바깥(오른쪽)으로 벌림, 왼팔 roll - = 바깥으로 벌림
  torso          가슴 상자만 돈다 (팔·머리는 안 따라감) → 거의 안 씀
  bend           팔꿈치·무릎 (bendy-lib 를 모드에 같이 넣음). 아래 절반이 가운데를 축으로 돈다
                 팔 bend - = 팔꿈치를 앞으로 굽힘, 다리 bend + = 무릎을 뒤로 굽힘 (bendy-lib 소스로 확인)
■ 이징: 키프레임에 적힌 이징은 '그 키프레임으로 들어가는 구간'에 걸린다 (easeBeforeKeyframe)
■ 에픽파이트 맨손 공격을 관절 각도로 재 보고 따른 원칙 (파일을 옮긴 게 아니라 원칙만):
  - 몸 전체를 옆으로 돌린 싸움 자세를 유지, 머리는 정면을 봄
  - 예비 동작은 거의 없음. 판정 틱에 1틱 만에 팔을 뻗고(약 95°) 잠깐 멈췄다가 천천히 자세로
  - 크게 움직이는 건 뻗는 팔 하나와 몸 전체 회전(10~25°)뿐
  - 맞을 때는 1틱 만에 몸이 비틀리며 젖혀지고 팔은 조금만
"""
import json, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

OUT = os.path.join(os.path.dirname(__file__), "..", "city-ability", "src", "main", "resources",
                   "assets", "bbc", "player_animations")
OQ, IQ, IO, LIN, EX, CONST = "EASEOUTQUAD", "EASEINQUAD", "EASEINOUTSINE", "LINEAR", "EASEOUTEXPO", "CONSTANT"
OS = "EASEOUTSINE"

A = {}


def P(t, ease, **parts):
    """한 틱에 여러 부위 자세. 값은 (pitch, yaw, roll[, bend[, axis[, z]]]) 튜플, None 은 건드리지 않음.
    z = 앞뒤 위치(픽셀, - 가 앞). 팔을 돌리지 않고 앞으로 밀 때 (찌르기)
    bend = 팔꿈치·무릎 굽힘 (bendy-lib). 팔은 음수 = 팔꿈치를 앞으로 굽힘, 다리는 양수 = 무릎을 뒤로 굽힘"""
    out = []
    for part, v in parts.items():
        if part == "bodyPos":   # 몸 전체 위치 (블록 단위, x 오른쪽?·y 위·z). 낮은 자세에서 몸을 내림
            ax = {n: val for n, val in zip(("x", "y", "z"), v) if val is not None}
            out.append({"tick": t, "easing": ease, "turn": 0, "body": ax})
            continue
        ax = {n: val for n, val in zip(("pitch", "yaw", "roll", "bend", "axis", "z"), v) if val is not None}
        out.append({"tick": t, "easing": ease, "turn": 0, part: ax})
    return out


def mirror(keys):
    swap = {"rightArm": "leftArm", "leftArm": "rightArm", "rightLeg": "leftLeg", "leftLeg": "rightLeg"}
    out = []
    for m in keys:
        m2 = {"tick": m["tick"], "easing": m["easing"], "turn": 0}
        for p, ax in m.items():
            if p in ("tick", "easing", "turn"): continue
            ax2 = dict(ax)
            for a in ("yaw", "roll"):
                if a in ax2: ax2[a] = -ax2[a]
            m2[swap.get(p, p)] = ax2
        out.append(m2)
    return out


def _fix_euler(moves):
    """팔 키마다 같은 자세의 다른 오일러 표기 중, 앞 키에서 최단 회전에 가장 가깝게 보간되는 것을 고름
    (playerAnimator 는 각을 숫자로 보간하므로 표기에 따라 팔이 엉뚱하게 한 바퀴 돌 수 있음)"""
    import math as _m
    from scipy.spatial.transform import Rotation as _R, Slerp as _S
    def rot(e): return _R.from_euler("ZYX", [e[2], e[1], e[0]], degrees=True)
    for part in ("rightArm", "leftArm"):
        ks = sorted([m for m in moves if part in m], key=lambda m: m["tick"])
        prev = None
        for m in ks:
            a = m[part]
            if "pitch" not in a or "yaw" not in a or "roll" not in a: prev = None; continue
            e = (a["pitch"], a["yaw"], a["roll"])
            if prev is not None:
                Ra, Rb = rot(prev), rot(e)
                sl = _S([0, 1], _R.concatenate([Ra, Rb]))
                cands = []
                for b in (e, (e[0] + 180, 180 - e[1], e[2] + 180)):
                    for dx in (-360, 0, 360):
                        for dy in (-360, 0, 360):
                            for dz in (-360, 0, 360):
                                cands.append((b[0] + dx, b[1] + dy, b[2] + dz))
                def cost(c):
                    w = max((rot(tuple(x + (y - x) * f for x, y in zip(prev, c))) * sl(f).inv()).magnitude() for f in (0.25, 0.5, 0.75))
                    return w + 0.0005 * sum(abs(y - x) for x, y in zip(prev, c))
                e = min(cands, key=cost)
                a["pitch"], a["yaw"], a["roll"] = (round(x, 2) for x in e)
            prev = e
    return moves


def anim(name, end, keys, stop=None, loop=False, ret=0):
    if name.startswith(("vm_", "run_vm", "stance_vm", "guard_vm", "ph_", "run_ph", "stance_ph", "guard_ph", "pw_", "run_pw", "stance_pw", "guard_pw", "pl_", "stance_pl", "guard_pl", "ul_", "stance_ul", "run", "pr_", "stance_pr", "guard_pr", "prb_", "stance_prb", "stance_prf", "guard_prb", "prk_", "stance_prk", "prfb_", "prh_")): keys = _fix_euler(keys)
    A[name] = {"version": 3, "name": name, "author": "bbc", "description": "",
               "emote": {"isLoop": loop, "returnTick": ret, "beginTick": 0, "endTick": end,
                         "stopTick": stop if stop is not None else end + 1, "degrees": True,
                         "easeBeforeKeyframe": True, "nsfw": False, "moves": keys}}


# ── 싸움 자세 (전투 모드 동안 아래층에 계속 깔림) ──
# 왼어깨가 앞(몸을 오른쪽으로 16° 돎), 머리는 정면. 위팔은 앞으로 조금, 팔꿈치를 접어 주먹을 턱 앞에.
# 다리는 건드리지 않아서 걷기는 그대로
STANCE = dict(body=(0, -16, 0), head=(0, -16, 0),
              rightArm=(-38, -18, 8, -100), leftArm=(-50, 14, -6, -88))
anim("stance", 40, P(0, LIN, **STANCE) + P(20, IO, rightArm=(-41, -18, 8, -102), leftArm=(-53, 14, -6, -90))
     + P(40, IO, **STANCE), loop=True, ret=0)


READY_LEGS = dict(rightLeg=(10, 0, 0, 14), leftLeg=(-14, 0, 0, 16))   # 평타 사이 무릎을 굽힌 채 (곧게 섰다 숙였다 하지 않게)
def strike(t_hit, end, hit, prep=None, hold=3, legs=None, prep_legs=None, tail=0):
    """자세 → 판정 1틱 전까지 크게 끌어당김(prep) → 판정 틱에 1틱 만에 hit → hold 틱 유지 → end 에 자세로 (천천히).
    tail > 0 이면 다리는 end 에 굽힌 태세 (READY_LEGS) 로 돌아와 tail 틱 뒤에야 곧게 — 연타 사이 다리가 튀지 않게 (게임 촬영에서 찾음)"""
    keys = P(0, LIN, **STANCE)
    if prep: keys += P(t_hit - 1, IO, **prep)
    keys += P(t_hit, EX, **hit) + P(t_hit + hold, LIN, **hit) + P(end, IO, **STANCE)
    z = dict(rightLeg=(0, 0, 0, 0), leftLeg=(0, 0, 0, 0))
    if legs or prep_legs:  # 다리는 자세에 없으니 0에서 시작해 0으로 돌아옴
        keys += P(0, LIN, **(READY_LEGS if tail else z))
        if prep_legs: keys += P(t_hit - 1, IO, **prep_legs)
        if legs: keys += P(t_hit, EX, **legs) + P(t_hit + hold, LIN, **legs)
        keys += P(end, IO, **(READY_LEGS if tail else z))
        if tail: keys += P(end + tail, IO, **z)
    return keys


# ── 평타 (선딜 4 → 판정 → 후딜 2, 다음 평타까지 7틱) ──
# '툭툭'이 아니라 '제대로 때리는' 느낌: 선딜 동안 주먹을 크게 뒤로 당기고 몸을 반대로 꼬았다가,
# 판정 틱에 몸 전체를 40~60° 돌리며 앞발을 내딛고 상체를 숙여 체중을 싣는다. 판정 뒤 3틱 멈춤
LUNGE_L = dict(leftLeg=(-32, 0, 0, 30), rightLeg=(22, 0, 0, 8))      # 왼발 내딛음
LUNGE_R = dict(rightLeg=(-30, 0, 0, 28), leftLeg=(24, 0, 0, 8))      # 오른발 내딛음
anim("m1_1", 16, strike(4, 10,  # 왼손 잽
    prep=dict(leftArm=(-40, -8, -10, -125), body=(0, -8, 0), head=(0, -8, 0)),
    hit=dict(leftArm=(-92, 8, 0, -2), rightArm=(-30, -20, 10, -115), body=(-10, -34, 0), head=(-8, -34, 0)),
    legs=LUNGE_L, tail=6))
anim("m1_2", 16, strike(4, 10,  # 오른손 스트레이트: 몸을 오른쪽으로 꼬았다가 왼쪽으로 크게 돌리며 뒷손을 꽂음
    prep=dict(rightArm=(-25, -24, 14, -128), body=(0, -38, 0), head=(0, -38, 0)),
    hit=dict(rightArm=(-94, 10, 0, -2), leftArm=(-30, 20, -10, -118), body=(-12, 26, 0), head=(-10, 26, 0)),
    prep_legs=dict(rightLeg=(10, 0, 0, 14), leftLeg=(-10, 0, 0, 10)),
    legs=dict(rightLeg=(18, 0, 0, 10), leftLeg=(-28, 0, 0, 26)), tail=6))
anim("m1_3", 16, strike(4, 10,  # 왼손 훅: 팔꿈치를 90°로 접고 몸통째 크게 휘두름
    prep=dict(leftArm=(-70, -50, -30, -60), body=(0, -40, 0), head=(0, -40, 0)),
    hit=dict(leftArm=(-90, 46, -8, -70), rightArm=(-34, -20, 10, -115), body=(-8, 22, 0), head=(-6, 22, 0)),
    legs=dict(leftLeg=(-20, 0, 0, 22), rightLeg=(14, 0, 0, 8)), tail=6))
anim("m1_4", 16, strike(4, 10,  # 오른손 어퍼: 무릎을 굽혀 낮췄다가 다리를 펴며 엉덩이를 돌려 짧게 감아올림 — 팔꿈치는 아래, 주먹은 턱 높이, 몸은 곧게 · 턱 당김
    prep=dict(rightArm=(-5, -10, 6, -115), body=(-12, -24, 0), head=(-2, -24, 0)),
    hit=dict(rightArm=(-62, -4, 0, -100), leftArm=(-40, 18, -10, -118), body=(-2, 20, 0), head=(6, 18, 0)),
    prep_legs=dict(rightLeg=(12, 0, 0, 30), leftLeg=(-24, 0, 0, 32)),
    legs=dict(rightLeg=(6, 0, 0, 8), leftLeg=(-14, 0, 0, 6)), tail=6))
anim("m1_5", 23, strike(5, 17,  # 넉백: 크게 젖혔다가 한 발 깊게 내딛는 오른손 정권 (선딜 5, 오래 멈춤)
    prep=dict(rightArm=(10, -30, 18, -125), leftArm=(-70, 30, -10, -60), body=(6, -52, 0), head=(0, -44, 0)),
    hit=dict(rightArm=(-96, 8, 0, 0), leftArm=(-20, 24, -14, -120), body=(-18, 34, 0), head=(-14, 30, 0)),
    prep_legs=dict(rightLeg=(14, 0, 0, 30), leftLeg=(-14, 0, 0, 20)),
    legs=dict(rightLeg=(30, 0, 0, 10), leftLeg=(-44, 0, 0, 40)), hold=6, tail=6))
anim("launch", 12, strike(4, 12,  # 올려치기 (뜨기·업 플링·래더): 무릎을 깊게 굽혔다가 온몸을 펴며 팔을 하늘로
    prep=dict(rightArm=(5, -10, 8, -110), leftArm=(-60, 20, -10, -90), body=(-18, -22, 0), head=(-4, -22, 0)),
    hit=dict(rightArm=(-175, -4, 0, -6), leftArm=(-10, 16, -24, -60), body=(4, 14, 0), head=(-14, 14, 0)),
    prep_legs=dict(rightLeg=(14, 0, 0, 34), leftLeg=(-24, 0, 0, 34)),
    legs=dict(rightLeg=(10, 0, 0, 4), leftLeg=(-20, 0, 0, 10)), hold=4))

# 공중 평타: 같은 손놀림 + 무릎을 당긴 다리
AIR_LEGS = dict(rightLeg=(-50, 0, 4, 70), leftLeg=(-20, 0, -4, 50))
def air(hit, prep=None):
    k = strike(4, 10, hit, prep)
    return k + P(0, LIN, **AIR_LEGS) + P(10, LIN, **AIR_LEGS)
anim("air_1", 10, air(dict(leftArm=(-94, 8, 0, -2), rightArm=(-30, -20, 10, -115), body=(-10, -34, 0), head=(-8, -34, 0)),
                      prep=dict(leftArm=(-40, -8, -10, -125), body=(0, -8, 0), head=(0, -8, 0))))
anim("air_2", 10, air(dict(rightArm=(-96, 10, 0, -2), leftArm=(-30, 20, -10, -118), body=(-12, 26, 0), head=(-10, 26, 0)),
                      prep=dict(rightArm=(-25, -24, 14, -128), body=(0, -38, 0), head=(0, -38, 0))))
anim("air_3", 9,  # 공중 앞차기: 무릎을 접었다가 쭉 폄
    P(0, LIN, **STANCE, **AIR_LEGS)
    + P(3, IO, rightLeg=(-60, 0, 0, 100), body=(4, -6, 0))
    + P(4, EX, rightLeg=(-88, 0, 0, 0), leftLeg=(-10, 0, 0, 30), body=(10, 0, 0), head=(-8, 0, 0),
        rightArm=(-30, 0, 24, -60), leftArm=(-30, 0, -24, -60))
    + P(6, LIN, rightLeg=(-86, 0, 0, 0), body=(10, 0, 0))
    + P(9, IO, **STANCE, **AIR_LEGS))

# 다운 슬램: ABA 기본 내려찍기 = 공중에서 몸을 아래로 기울이며 두 손을 머리 위에서 아래로 내리침 (선딜 4)
# 몸을 앞으로 50° 숙이고(body pitch -) 무릎은 뒤로 접어 몸이 거의 눕듯이, 팔은 머리 위 → 아래로
anim("slam", 14,
    P(0, LIN, **STANCE, rightLeg=(-30, 0, 0, 60), leftLeg=(-30, 0, 0, 60))
    + P(3, IO, body=(-12, 0, 0), head=(-20, 0, 0), rightArm=(-175, -12, 8, -60), leftArm=(-175, 12, -8, -60),
        rightLeg=(10, 0, 0, 80), leftLeg=(10, 0, 0, 80))
    + P(4, EX, body=(-52, 0, 0), head=(-30, 0, 0), rightArm=(-50, -6, 4, -8), leftArm=(-50, 6, -4, -8),
        rightLeg=(25, 0, 0, 70), leftLeg=(18, 0, 0, 60))
    + P(9, LIN, body=(-50, 0, 0), head=(-28, 0, 0), rightArm=(-48, -6, 4, -8), leftArm=(-48, 6, -4, -8))
    + P(14, IO, **STANCE, rightLeg=(0, 0, 0, 0), leftLeg=(0, 0, 0, 0)))

# 드롭킥 (ABA): 몸을 살짝 옆으로 틀며 무릎을 가슴까지 당겼다가 → 몸을 완전히 눕혀(수평) 두 발을 앞으로 쭉 뻗고 상대를 따라 날아감. 팔은 머리 뒤로
anim("dropkick", 14,
    P(0, LIN, **STANCE, rightLeg=(-30, 0, 0, 60), leftLeg=(-30, 0, 0, 60))
    + P(1, EX, body=(26, 0, 10), head=(10, 0, 0), rightArm=(-150, 0, 22, -40), leftArm=(-150, 0, -22, -40),
        rightLeg=(-100, 0, 4, 120), leftLeg=(-100, 0, -4, 120))
    + P(3, LIN, body=(32, 0, 14), rightLeg=(-105, 0, 4, 125), leftLeg=(-105, 0, -4, 125))
    + P(4, EX, body=(84, 0, 18), head=(62, 0, -10), rightArm=(-175, 0, 26, -4), leftArm=(-165, 0, -36, -8),
        rightLeg=(-14, 0, 4, 0), leftLeg=(-8, 0, -4, 0))
    + P(10, LIN, body=(80, 0, 16), head=(58, 0, -10), rightLeg=(-16, 0, 4, 4), leftLeg=(-10, 0, -4, 4))
    + P(14, IO, **STANCE, rightLeg=(0, 0, 0, 0), leftLeg=(0, 0, 0, 0)))

# 각성: 웅크렸다가 두 팔을 벌리며 가슴을 펴고 하늘을 봄 (밀어내기와 같이)
anim("awaken", 20,
    P(0, LIN, **STANCE, rightLeg=(0, 0, 0, 0), leftLeg=(0, 0, 0, 0))
    + P(4, IO, body=(-14, 0, 0), head=(20, 0, 0), rightArm=(-20, -30, 10, -110), leftArm=(-20, 30, -10, -110),
        rightLeg=(-10, 0, 0, 40), leftLeg=(-10, 0, 0, 40))
    + P(6, EX, body=(10, 0, 0), head=(-30, 0, 0), rightArm=(-20, 0, 75, -10), leftArm=(-20, 0, -75, -10),
        rightLeg=(0, 0, 8, 0), leftLeg=(0, 0, -8, 0))
    + P(14, LIN, body=(8, 0, 0), head=(-26, 0, 0), rightArm=(-24, 0, 70, -12), leftArm=(-24, 0, -70, -12))
    + P(20, IO, **STANCE, rightLeg=(0, 0, 0, 0), leftLeg=(0, 0, 0, 0)))

# ── 무기 (오른손) ──
# 바닐라 모델에서 손에 든 무기는 항상 '아래팔에 수직'으로 붙는다. 그래서 각도를 손으로 맞추지 않고
# "위팔이 가리킬 방향 u + 칼끝이 가리킬 방향 v" 로 자세를 적고 armsolve 가 (pitch, yaw, roll) 을 푼다 (몸 기준 x=오른쪽, y=위, z=뒤).
#
# ABA 무기 영상(검·대검·창)과 에픽파이트 영상을 프레임 단위로 본 결과:
#  1) 팔을 '어깨 높이까지 쭉 뻗어' 몸 앞을 반원 넘게 쓸어 넘긴다. 팔을 늘어뜨린 채 손목만 도는 게 아님 → 칼끝이 그리는 호가 크다
#  2) 상체가 40~60° 감겼다가 반대로 40~60° 풀린다 (합 90~110°). 발은 매 타 반 발씩 내딛고 무릎을 굽혀 자세가 낮다
#  3) 휘두르기는 2틱: 감긴 자세(칼끝이 등 뒤) → 1틱 만에 칼끝이 앞을 지나며 → 판정 틱에 끝까지. 칼끝이 손보다 늦게 따라옴(채찍)
#  4) 검은 친 자세로 멈춰 버팀, 대검은 친 뒤에도 무게에 끌려 몸이 같은 방향으로 더 돌아감, 창은 봉처럼 비스듬히 휘두르다 마지막에 찌름
#  5) 기본 자세: 검은 오른 허리 아래로 칼끝이 앞 아래, 대검은 날을 앞 오른쪽 땅에 끌듯, 창은 허리에서 창끝이 앞
import armsolve as S


class D:
    """방향으로 적은 팔 자세 (u: 위팔 방향, v: 칼끝 방향, bend: 팔꿈치, z: 앞뒤 위치)"""
    def __init__(self, u, v, bend=0, z=None): self.u, self.v, self.bend, self.z = u, v, bend, z


def seq(frames):
    """frames = [(tick, easing, {부위: 튜플 또는 D})]. D 는 풀어서, 같은 부위의 앞 키와 가장 가까운 오일러 각으로 이어 붙임"""
    keys, last = [], {}
    for t, ease, parts in frames:
        out = {}
        for part, v in parts.items():
            if isinstance(v, D):
                tup = S.arm(v.u, v.v, v.bend, v.z)
                tup = S.near(tup, last.get(part))
            else:
                tup = v
            last[part] = tup
            out[part] = tup
        keys += P(t, ease, **out)
    return keys


def cut(base, t_hit, end, coil, mid, hit, follow, hold_to, coil2=None):
    """감기(1틱 만에) → 버팀 → 휘두름 중간(판정 1틱 전) → 판정(끝까지) → 따라감(hold_to) → 자세로.
    각 단계는 부위 dict. 다리는 base 에 없으면 0 에서 시작해 0 으로 돌아감"""
    z = dict(rightLeg=(0, 0, 0, 0), leftLeg=(0, 0, 0, 0))
    b0 = {**z, **base}
    fr = [(0, LIN, b0), (1, EX, coil)]
    if t_hit - 2 > 1: fr.append((t_hit - 2, LIN, coil2 or coil))
    fr += [(t_hit - 1, IQ, mid), (t_hit, OQ, hit), (hold_to, OS, follow), (end, IO, b0)]
    # 단계마다 빠진 부위는 앞 단계 값을 이어 씀 (팔·몸·다리 모두 같은 틱에 키가 있어야 보간이 같이 감)
    full, cur = [], {}
    for t, e, parts in fr:
        cur = {**cur, **parts}
        full.append((t, e, dict(cur)))
    return seq(full)


def legs(r, l):  # (pitch, roll, bend) 오른다리·왼다리. roll + = 바깥으로 벌림
    return dict(rightLeg=(r[0], 0, r[1], r[2]), leftLeg=(l[0], 0, -l[1], l[2]))

WIDE = legs((10, 6, 20), (-14, 6, 20))          # 무릎 굽혀 넓게 버팀
STEP_L = legs((28, 6, 12), (-42, 4, 40))        # 왼발 깊게 내딛음
STEP_R = legs((-40, 4, 38), (28, 6, 12))        # 오른발 깊게 내딛음
CROUCH = legs((16, 8, 40), (-26, 8, 40))        # 낮게 웅크림
RISE = legs((8, 2, 4), (-16, 2, 8))             # 솟구침

# 기본 자세 (전투 모드 위층: 다리는 건드리지 않아 걷기는 그대로)
SWORD_STANCE = dict(body=(0, -16, 0), head=(0, -16, 0),
                    rightArm=D((0.3, -0.92, -0.2), (0.25, -0.35, -1), -28), leftArm=(-40, 14, -6, -70))
SPEAR_STANCE = dict(body=(0, -28, 0), head=(0, -24, 0),
                    rightArm=D((0.15, -0.97, 0.15), (0.05, 0.05, -1), -20, 1), leftArm=D((0.05, -0.55, -0.8), (0.1, 0.4, -1), -40, -1))
GS_STANCE = dict(body=(0, -18, 0), head=(0, -18, 0),
                 rightArm=D((0.35, -0.93, 0.05), (0.35, -0.45, -0.85), -12), leftArm=(-30, 16, -10, -50))
# 자세 기본값은 seq 로 풀어 둠 (loop 숨쉬기용)
def solved(st): return {k: (tuple(S.arm(v.u, v.v, v.bend, v.z)) if isinstance(v, D) else v) for k, v in st.items()}
anim("stance_sword", 40, seq([(0, LIN, SWORD_STANCE), (20, IO, {"rightArm": D((0.3, -0.92, -0.25), (0.25, -0.3, -1), -32)}), (40, IO, SWORD_STANCE)]), loop=True)
anim("stance_spear", 40, seq([(0, LIN, SPEAR_STANCE), (20, IO, {"body": (0, -30, 0)}), (40, IO, SPEAR_STANCE)]), loop=True)
anim("stance_gs", 40, seq([(0, LIN, GS_STANCE), (20, IO, {"rightArm": D((0.35, -0.93, 0.0), (0.35, -0.5, -0.8), -14)}), (40, IO, GS_STANCE)]), loop=True)

L_BAL = (-10, 30, -40, -40)     # 왼팔: 반대쪽으로 벌려 균형
L_GUARD = (-50, 20, -6, -80)

# ── 검 (판정 4틱, 친 자세로 버팀) ──
anim("sw_1", 11, cut(SWORD_STANCE, 4, 11,  # 오른쪽 뒤 → 왼쪽 앞까지 어깨 높이 가로 베기
    coil=dict(body=(0, -44, 0), head=(0, -28, 0), rightArm=D((0.6, 0.3, 0.75), (0.75, 0.15, -0.6), -30), leftArm=(-70, 40, -10, -80), **WIDE),
    coil2=dict(body=(0, -48, 0), rightArm=D((0.58, 0.32, 0.78), (0.8, 0.15, -0.55), -34)),
    mid=dict(body=(-4, -14, 0), head=(-4, -14, 0), rightArm=D((0.7, 0.12, -0.7), (-0.7, 0.12, -0.7), -6)),
    hit=dict(body=(-8, 26, 0), head=(-6, 12, 0), rightArm=D((-0.35, 0.1, -0.93), (-0.93, 0.15, 0.35)), leftArm=L_BAL, **STEP_L),
    follow=dict(body=(-8, 32, 0), rightArm=D((-0.7, 0.1, -0.7), (-0.7, 0.25, 0.65))), hold_to=8))
anim("sw_2", 11, cut(SWORD_STANCE, 4, 11,  # 되돌려 베기: 팔을 가슴 앞 왼쪽으로 감았다가 오른쪽 끝까지
    coil=dict(body=(0, 20, 0), head=(0, 12, 0), rightArm=D((-0.75, 0.2, -0.4), (-0.4, 0.2, 0.75), -45), leftArm=(-20, 10, -20, -60), **WIDE),
    coil2=dict(body=(0, 24, 0), rightArm=D((-0.77, 0.22, -0.36), (-0.36, 0.2, 0.8), -50)),
    mid=dict(body=(-4, 4, 0), head=(-4, 4, 0), rightArm=D((-0.6, 0.12, -0.8), (0.8, 0.12, -0.6), -6)),
    hit=dict(body=(-8, -28, 0), head=(-6, -16, 0), rightArm=D((0.35, 0.1, -0.93), (0.93, 0.15, 0.35)), leftArm=(-40, 50, -30, -70), **STEP_R),
    follow=dict(body=(-8, -34, 0), rightArm=D((0.7, 0.1, -0.7), (0.7, 0.25, 0.65))), hold_to=8))
anim("sw_3", 11, cut(SWORD_STANCE, 4, 11,  # 오른쪽 위 → 왼쪽 아래 사선 내려베기
    coil=dict(body=(10, -34, 0), head=(-8, -22, 0), rightArm=D((0.4, 0.88, 0.25), (0.15, -0.2, 1), -45), leftArm=(-110, 30, -20, -60), **WIDE),
    coil2=dict(body=(12, -38, 0), rightArm=D((0.38, 0.9, 0.22), (0.1, -0.3, 1), -50)),
    mid=dict(body=(0, -6, 0), head=(-4, -6, 0), rightArm=D((0.3, 0.45, -0.84), (0.25, 0.85, 0.4), -10)),
    hit=dict(body=(-24, 22, 0), head=(-10, 10, 0), rightArm=D((-0.35, -0.85, -0.4), (-0.5, -0.45, -0.75), -10), leftArm=L_BAL, **STEP_R),
    follow=dict(body=(-26, 26, 0), rightArm=D((-0.4, -0.9, -0.15), (-0.45, -0.5, -0.75), -6)), hold_to=8))
anim("sw_4", 11, cut(SWORD_STANCE, 4, 11,  # 왼쪽 아래 → 오른쪽 위 사선 올려베기
    coil=dict(body=(-14, 32, 0), head=(-6, 16, 0), rightArm=D((-0.45, -0.85, -0.25), (-0.45, -0.3, 0.85), -30), leftArm=(-30, 10, -10, -90), **CROUCH),
    mid=dict(body=(-6, 4, 0), head=(-6, 4, 0), rightArm=D((0.05, -0.45, -0.9), (-0.15, -0.9, 0.45), -10)),
    hit=dict(body=(10, -24, 0), head=(-20, -12, 0), rightArm=D((0.45, 0.8, -0.4), (0.75, 0.6, 0.1)), leftArm=(-10, 20, -50, -30), **RISE),
    follow=dict(body=(12, -28, 0), rightArm=D((0.42, 0.9, -0.15), (0.8, 0.55, 0.2))), hold_to=8))
anim("sw_5", 18, cut(SWORD_STANCE, 5, 18,  # 마무리: 두 손으로 머리 위 → 크게 내딛으며 내리쳐 날려보냄
    coil=dict(body=(14, -24, 0), head=(-16, -20, 0), rightArm=D((0.15, 0.95, 0.25), (0.05, -0.1, 1), -50),
              leftArm=D((-0.1, 0.95, 0.25), (0.05, -0.1, 1), -50), **legs((14, 6, 30), (-14, 6, 22))),
    coil2=dict(body=(16, -26, 0), rightArm=D((0.15, 0.95, 0.3), (0.05, -0.2, 1), -55), leftArm=D((-0.1, 0.95, 0.3), (0.05, -0.2, 1), -55)),
    mid=dict(body=(-6, -8, 0), head=(-8, -8, 0), rightArm=D((0.1, 0.3, -0.95), (0, 0.95, 0.3), -10), leftArm=D((-0.05, 0.3, -0.95), (0, 0.95, 0.3), -10)),
    hit=dict(body=(-32, 12, 0), head=(-12, 12, 0), rightArm=D((0.1, -0.8, -0.6), (0, -0.4, -0.95), -6), leftArm=D((-0.05, -0.8, -0.6), (0, -0.4, -0.95), -10),
             **legs((32, 6, 10), (-50, 6, 48))),
    follow=dict(body=(-34, 14, 0), rightArm=D((0.1, -0.88, -0.45), (0, -0.5, -0.9), -6)), hold_to=13))
anim("sw_rise", 12, cut(SWORD_STANCE, 4, 12,  # 올려베기 (띄우기): 웅크렸다가 칼을 하늘로 쳐올림
    coil=dict(body=(-18, 20, 0), head=(-6, 10, 0), rightArm=D((0.1, -0.95, 0.3), (0.05, -0.2, 1), -20), leftArm=(-40, 20, -10, -80), **CROUCH),
    mid=dict(body=(-4, 6, 0), rightArm=D((0.1, -0.2, -0.98), (0, -0.98, 0.2), -6)),
    hit=dict(body=(14, -10, 0), head=(-30, -10, 0), rightArm=D((0.1, 0.97, -0.2), (0.05, 0.2, 0.98)), leftArm=(-10, 0, -60, -30), **RISE),
    follow=dict(body=(16, -12, 0), rightArm=D((0.1, 0.98, 0.05), (0.05, -0.05, 1))), hold_to=9))

# 무기 다운 슬램 (ABA: 공중에서 무기를 머리 위로 세웠다가 그대로 아래로 쪼개듯 내리찍음)
TUCK2 = legs((-40, 4, 70), (-30, 4, 70))
def wslam(base):
    return cut(base, 4, 14,
        coil=dict(body=(14, 0, 0), head=(-18, 0, 0), rightArm=D((0.12, 0.97, 0.15), (0.05, -0.15, 1), -45),
                  leftArm=D((-0.12, 0.97, 0.15), (0.05, -0.15, 1), -45), **TUCK2),
        coil2=dict(body=(16, 0, 0), rightArm=D((0.12, 0.96, 0.25), (0.05, -0.3, 1), -50), leftArm=D((-0.12, 0.96, 0.25), (0.05, -0.3, 1), -50)),
        mid=dict(body=(-10, 0, 0), head=(-6, 0, 0), rightArm=D((0.1, 0.3, -0.95), (0, 0.95, 0.3), -10), leftArm=D((-0.1, 0.3, -0.95), (0, 0.95, 0.3), -10)),
        hit=dict(body=(-40, 0, 0), head=(16, 0, 0), rightArm=D((0.1, -0.75, -0.65), (0, -0.55, -0.85), -4), leftArm=D((-0.1, -0.75, -0.65), (0, -0.55, -0.85), -6),
                 **legs((10, 6, 40), (-10, 6, 30))),
        follow=dict(body=(-44, 0, 0), rightArm=D((0.1, -0.85, -0.5), (0, -0.6, -0.8), -4)), hold_to=10)
anim("sw_slam", 14, wslam(SWORD_STANCE))
anim("sp_slam", 14, wslam(SPEAR_STANCE))
anim("gs_slam", 14, wslam(GS_STANCE))

# ── 창 (판정 4틱): ABA 처럼 봉을 휘두르듯 비스듬히 쳐 내리고·올리고, 3타·4타는 깊게 찌름 ──
def two(r_u, r_v, r_b=-10, l_u=None, l_v=None, l_b=-30):
    """두 손으로 쥔 긴 무기: 왼손은 오른손 앞쪽 자루를 잡음 (왼팔이 오른팔과 비슷한 방향, 조금 더 앞)"""
    return dict(rightArm=D(r_u, r_v, r_b), leftArm=D(l_u or (r_u[0] - 0.35, r_u[1], r_u[2] - 0.3), l_v or r_v, l_b))
# 창은 '휘두르다 마는' 느낌이 나지 않게: 판정 뒤에도 무게에 끌려 몸과 창이 같은 방향으로 계속 돌아가고(관성),
# 다음 타는 앞 타가 끝난 자리에서 이어서 감는다 (1타 끝 = 왼쪽 아래 → 2타 감기, 2타 끝 = 오른 어깨 위 → 3타 감기)
anim("sp_1", 12, cut(SPEAR_STANCE, 4, 12,  # 오른 어깨 위 → 왼쪽 아래로 비스듬히 후려침, 끝까지 따라감
    coil=dict(body=(4, -56, 0), head=(0, -46, 0), **two((0.65, 0.65, 0.4), (0.3, 0.2, 1), -35), **WIDE),
    mid=dict(body=(-4, -16, 0), head=(-4, -14, 0), **two((0.55, 0.45, -0.7), (-0.3, 0.9, 0.3), -15)),
    hit=dict(body=(-14, 26, 0), head=(-8, 18, 0), **two((-0.25, -0.55, -0.8), (-0.75, -0.35, -0.55), -8), **STEP_L),
    follow=dict(body=(-18, 62, 0), head=(-10, 44, 0), **two((-0.6, -0.75, -0.2), (-0.6, -0.4, 0.7), -6)), hold_to=9))
anim("sp_2", 12, cut(SPEAR_STANCE, 4, 12,  # 왼쪽 아래 → 오른쪽 위로 걷어 올려 오른 어깨 너머까지
    coil=dict(body=(-10, 42, 0), head=(-4, 32, 0), **two((-0.5, -0.8, -0.3), (-0.6, -0.4, 0.7), -25), **CROUCH),
    mid=dict(body=(-6, 6, 0), head=(-6, 4, 0), **two((0.05, -0.45, -0.9), (-0.15, -0.9, 0.4), -10)),
    hit=dict(body=(6, -30, 0), head=(-14, -24, 0), **two((0.45, 0.55, -0.7), (0.85, 0.45, 0.2), -6), **RISE),
    follow=dict(body=(8, -56, 0), head=(-12, -44, 0), **two((0.55, 0.8, -0.1), (0.4, 0.3, 0.85), -10)), hold_to=9))
anim("sp_3", 12, cut(SPEAR_STANCE, 4, 12,  # 허리 높이로 오른쪽 → 왼쪽 크게 휩쓸기, 몸이 70° 넘게 따라 돎
    coil=dict(body=(0, -62, 0), head=(0, -50, 0), **two((0.8, 0.1, 0.55), (0.6, 0.05, -0.8), -25), **WIDE),
    mid=dict(body=(-6, -16, 0), head=(-6, -14, 0), **two((0.7, 0.0, -0.7), (-0.7, 0.0, -0.7), -8)),
    hit=dict(body=(-10, 30, 0), head=(-8, 22, 0), **two((-0.35, 0.0, -0.93), (-0.93, 0.05, 0.35), -4), **STEP_L),
    follow=dict(body=(-12, 72, 0), head=(-8, 52, 0), **two((-0.8, 0.0, -0.6), (-0.6, 0.05, 0.8), -4)), hold_to=9))
# 마무리 (판정 5틱): 창을 옆으로 쭉 뻗고 제자리에서 한 바퀴 돌며 후려쳐 날려보냄 → 관성으로 조금 더 돌고 멈춤
SPIN_ARMS = two((0.95, 0.05, -0.2), (0.3, 0.1, -0.95), -4)
anim("sp_4", 18, seq([
    (0, LIN, {**solved(SPEAR_STANCE), "rightLeg": (0, 0, 0, 0), "leftLeg": (0, 0, 0, 0)}),
    (1, EX, dict(body=(-6, -50, 0), head=(0, -40, 0), **SPIN_ARMS, **WIDE)),
    (2, LIN, dict(body=(-6, -56, 0), head=(0, -44, 0))),
    (4, IQ, dict(body=(-8, 150, 0), head=(-4, 120, 0))),
    (5, OQ, dict(body=(-10, 320, 0), head=(-6, 300, 0), **STEP_L)),
    (10, OS, dict(body=(-12, 376, 0), head=(-8, 350, 0))),
    (11, CONST, dict(body=(-12, 16, 0), head=(-8, -10, 0))),
    (18, IO, {**solved(SPEAR_STANCE), "rightLeg": (0, 0, 0, 0), "leftLeg": (0, 0, 0, 0)}),
]))
RP_BACK = D((0.5, -0.85, 0.15), (-0.3, 0, -0.95), -10, 3)      # 오른손: 창을 허리 뒤로 당김 (창끝은 앞)
LP_BACK = D((-0.45, -0.6, -0.65), (0, 1, 0), -30)
RP_OUT = lambda z: D((0.35, -0.2, -0.9), (-0.9, 0, -0.35), -4, z)   # 오른손: 앞으로 쭉 (몸을 옆으로 돌려 창끝이 정면)
LP_OUT = D((-0.6, -0.1, -0.8), (0, 1, 0), -6)
def thrust(t_hit, end, lg, hold_to, push=-3):
    """찌르기 (ABA 창): 몸을 옆으로 돌려 창을 허리 뒤로 당겼다가 → 왼어깨를 앞에 두고 두 팔을 앞으로 쭉 뻗으며 깊게 내딛음"""
    return cut(SPEAR_STANCE, t_hit, end,
        coil=dict(body=(4, -58, 0), head=(0, -50, 0), rightArm=RP_BACK, leftArm=LP_BACK, **WIDE),
        mid=dict(body=(-6, -52, 0), rightArm=D((0.5, -0.45, -0.3), (-0.6, -0.05, -0.8), -12, 0), leftArm=D((-0.55, -0.35, -0.75), (0, 1, 0), -15)),
        hit=dict(body=(-16, -50, 0), head=(-10, -46, 0), rightArm=RP_OUT(push), leftArm=LP_OUT, **lg),
        follow=dict(body=(-17, -50, 0), rightArm=RP_OUT(push - 1)), hold_to=hold_to)
anim("sp_thrust", 13, thrust(5, 13, legs((36, 6, 10), (-54, 6, 50)), 10, push=-5))
anim("sp_rapid", 4,  # 연속 찌르기 (꾹 누르는 동안 4틱마다 반복 재생)
    seq([(0, LIN, dict(body=(0, -56, 0), head=(0, -50, 0), rightArm=RP_BACK, leftArm=LP_BACK)),
         (1, EX, dict(body=(-14, -50, 0), head=(-10, -46, 0), rightArm=RP_OUT(-4), leftArm=LP_OUT)),
         (4, IO, dict(body=(0, -56, 0), head=(0, -50, 0), rightArm=RP_BACK, leftArm=LP_BACK))]), stop=5)
# 창·대검 올려치기 (평타 띄우기·업 플링용): 무기를 아래로 늘어뜨렸다가 하늘로 걷어 올림
anim("sp_rise", 12, cut(SPEAR_STANCE, 4, 12,
    coil=dict(body=(-16, 24, 0), head=(-6, 16, 0), **two((0.1, -0.95, 0.3), (0.05, -0.3, 1), -20), **CROUCH),
    mid=dict(body=(-4, 4, 0), **two((0.1, -0.25, -0.96), (0, -0.96, 0.25), -6)),
    hit=dict(body=(14, -12, 0), head=(-30, -10, 0), **two((0.1, 0.95, -0.3), (0.05, 0.3, 0.95), -6), **RISE),
    follow=dict(body=(16, -14, 0), **two((0.1, 0.98, 0.0), (0.05, 0.0, 1), -6)), hold_to=9))
anim("gs_rise", 16, cut(GS_STANCE, 6, 16,
    coil=dict(body=(-20, 30, 0), head=(-6, 20, 0), rightArm=D((0.2, -0.95, 0.25), (0.1, -0.3, 1), -15), leftArm=(-30, 16, -10, -60), **CROUCH),
    coil2=dict(body=(-22, 34, 0), rightArm=D((0.25, -0.93, 0.3), (0.1, -0.35, 1), -15)),
    mid=dict(body=(-6, 8, 0), rightArm=D((0.15, -0.25, -0.96), (0, -0.96, 0.25), -6)),
    hit=dict(body=(16, -16, 0), head=(-30, -12, 0), rightArm=D((0.15, 0.95, -0.3), (0.05, 0.3, 0.95)), leftArm=(-10, 0, -60, -30), **RISE),
    follow=dict(body=(20, -20, 0), rightArm=D((0.15, 0.98, 0.1), (0.05, -0.1, 1))), hold_to=12))

anim("sp_sweep", 15, cut(SPEAR_STANCE, 5, 15,  # 창을 낮게 들고 몸 전체로 크게 휩쓸기
    coil=dict(body=(0, -60, 0), head=(0, -32, 0), **two((0.85, -0.2, 0.45), (0.25, -0.1, 1), -20), **WIDE),
    mid=dict(body=(-6, -16, 0), **two((0.6, -0.2, -0.75), (-0.6, -0.1, -0.8), -10)),
    hit=dict(body=(-10, 48, 0), head=(-6, 20, 0), **two((-0.75, -0.25, -0.6), (-0.6, -0.1, 0.8), -6), **STEP_R),
    follow=dict(body=(-10, 64, 0), **two((-0.9, -0.2, -0.35), (-0.35, -0.1, 0.93), -6)), hold_to=11))

# ── 대검·도끼 (판정 7틱): ABA 대검처럼 한 손으로 무거운 날을 크게 돌려 후림, 친 뒤 무게에 끌려 몸이 더 돎 ──
anim("gs_1", 20, cut(GS_STANCE, 7, 20,  # 오른쪽 어깨 위로 들어 → 왼쪽 아래까지 사선으로 내려 후림
    coil=dict(body=(10, -46, 0), head=(-6, -26, 0), rightArm=D((0.55, 0.8, 0.25), (0.2, -0.15, 1), -45), leftArm=(-70, 40, -10, -80), **WIDE),
    coil2=dict(body=(12, -52, 0), rightArm=D((0.5, 0.82, 0.3), (0.15, -0.3, 1), -50)),
    mid=dict(body=(-2, -14, 0), head=(-4, -10, 0), rightArm=D((0.45, 0.4, -0.8), (0.2, 0.85, 0.45), -10)),
    hit=dict(body=(-22, 30, 0), head=(-10, 10, 0), rightArm=D((-0.4, -0.8, -0.45), (-0.55, -0.4, -0.75), -6), leftArm=L_BAL, **STEP_L),
    follow=dict(body=(-30, 50, 0), head=(-10, 22, 0), rightArm=D((-0.55, -0.82, -0.15), (-0.6, -0.5, -0.6), -4)), hold_to=15))
anim("gs_2", 20, cut(GS_STANCE, 7, 20,  # 왼쪽 아래에서 몸 전체로 가로 후리기 → 관성으로 더 돎
    coil=dict(body=(0, 30, 0), head=(0, 16, 0), rightArm=D((-0.6, -0.45, -0.6), (-0.8, 0.2, 0.1), -35), leftArm=(-20, 10, -20, -60), **WIDE),
    coil2=dict(body=(0, 34, 0), rightArm=D((-0.62, -0.42, -0.6), (-0.8, 0.2, 0.2), -40)),
    mid=dict(body=(-6, 6, 0), rightArm=D((-0.6, -0.05, -0.8), (0.8, 0.05, -0.6), -8)),
    hit=dict(body=(-12, -22, 0), head=(-6, -12, 0), rightArm=D((0.05, 0.05, -1), (1, 0.1, 0.05)), leftArm=(-30, 50, -40, -60), **STEP_R),
    follow=dict(body=(-14, -58, 0), head=(-6, -28, 0), rightArm=D((0.7, 0.0, -0.7), (0.7, 0.1, 0.7))), hold_to=15))
anim("gs_3", 24, cut(GS_STANCE, 8, 24,  # 마무리: 두 손으로 머리 위 → 크게 내딛으며 땅까지 내리찍음
    coil=dict(body=(14, -24, 0), head=(-16, -20, 0), rightArm=D((0.15, 0.95, 0.25), (0.05, -0.1, 1), -50),
              leftArm=D((-0.1, 0.95, 0.25), (0.05, -0.1, 1), -50), **legs((14, 6, 30), (-14, 6, 22))),
    coil2=dict(body=(18, -26, 0), rightArm=D((0.15, 0.93, 0.35), (0.05, -0.3, 1), -55), leftArm=D((-0.1, 0.93, 0.35), (0.05, -0.3, 1), -55)),
    mid=dict(body=(-8, -8, 0), head=(-8, -8, 0), rightArm=D((0.1, 0.3, -0.95), (0, 0.95, 0.3), -10), leftArm=D((-0.05, 0.3, -0.95), (0, 0.95, 0.3), -10)),
    hit=dict(body=(-36, 8, 0), head=(-12, 8, 0), rightArm=D((0.1, -0.8, -0.6), (0, -0.45, -0.9), -4), leftArm=D((-0.05, -0.8, -0.6), (0, -0.45, -0.9), -8),
             **legs((34, 6, 12), (-54, 6, 52))),
    follow=dict(body=(-44, 10, 0), head=(-10, 10, 0), rightArm=D((0.1, -0.9, -0.4), (0, -0.65, -0.75), -4)), hold_to=18))
anim("gs_cleave", 26, cut(GS_STANCE, 10, 26,  # 가르기 (가드 브레이크): 등 뒤까지 크게 젖혔다가 쪼갬
    coil=dict(body=(20, -30, 0), head=(-20, -24, 0), rightArm=D((0.15, 0.9, 0.4), (0.05, -0.4, 1), -55),
              leftArm=D((-0.1, 0.9, 0.4), (0.05, -0.4, 1), -55), **legs((16, 6, 34), (-16, 6, 26))),
    coil2=dict(body=(24, -32, 0), rightArm=D((0.15, 0.85, 0.5), (0.05, -0.5, 0.9), -60), leftArm=D((-0.1, 0.85, 0.5), (0.05, -0.5, 0.9), -60)),
    mid=dict(body=(-8, -8, 0), head=(-8, -8, 0), rightArm=D((0.1, 0.3, -0.95), (0, 0.95, 0.3), -10), leftArm=D((-0.05, 0.3, -0.95), (0, 0.95, 0.3), -10)),
    hit=dict(body=(-40, 6, 0), head=(-12, 6, 0), rightArm=D((0.1, -0.8, -0.6), (0, -0.5, -0.87), -4), leftArm=D((-0.05, -0.8, -0.6), (0, -0.5, -0.87), -8),
             **legs((36, 6, 12), (-58, 6, 56))),
    follow=dict(body=(-46, 8, 0), rightArm=D((0.1, -0.9, -0.4), (0, -0.7, -0.7), -4)), hold_to=20))
anim("gs_whirl", 8,  # 휠윈드 (꾹 누르는 동안 반복): 대검을 옆으로 쭉 뻗고 몸 전체가 한 바퀴
    seq([(0, LIN, dict(body=(-8, 0, 0), head=(0, 0, 0), rightArm=D((0.95, 0.05, -0.2), (0.3, 0.1, -0.95)), leftArm=(-20, 0, -60, -30), **WIDE)),
         (7, LIN, dict(body=(-8, -360, 0))), (8, CONST, dict(body=(-8, 0, 0)))]), loop=True, ret=0)


# ── 연타 (각성기 ‘난무’): 2틱마다 좌우 번갈아 힘껏 지름. 몸이 크게 비틀리고 상체가 앞으로 쏠린 채 ──
# 지르는 손은 1틱 만에 끝까지 뻗고(팔꿈치 완전히 폄), 반대 손은 그 틱에 허리까지 당김. 가끔 훅·어퍼를 섞어 '마구' 때리는 느낌
BARRAGE_LEGS = dict(rightLeg=(26, 0, 4, 14), leftLeg=(-36, 0, -4, 36))
def barrage():
    keys = P(0, LIN, **STANCE, **{k: (0, 0, 0, 0) for k in ("rightLeg", "leftLeg")})
    keys += P(1, EX, body=(-16, -10, 0), head=(-10, -10, 0), **BARRAGE_LEGS)
    kinds = ["str", "str", "hook", "str", "upper", "str", "str", "hook"]
    for i in range(8):
        t = 2 + i * 2
        right = i % 2 == 0
        side = 1 if right else -1
        k = kinds[i]
        if k == "str":
            punch = (-96, 6 * side, 0, 0)
        elif k == "hook":
            punch = (-88, 30 * side, -10 * side, -60)
        else:
            punch = (-150, 0, 0, -40)
        pull = (-20, -10 * side, 6 * side, -120)
        arms = dict(rightArm=punch, leftArm=(-20, 10, -6, -120)) if right else dict(leftArm=(punch[0], -punch[1], -punch[2], punch[3]), rightArm=pull)
        keys += P(t, EX, **arms, body=(-18, 30 * side, 0), head=(-10, 16 * side, 0))
        keys += P(t + 1, OS, body=(-17, 24 * side, 0))
    keys += P(18, IO, body=(-14, 0, 0), head=(-8, 0, 0), rightArm=(-40, -10, 8, -100), leftArm=(-50, 14, -6, -88))
    return keys
anim("barrage", 18, barrage(), stop=19)
anim("barrage_end", 18, strike(4, 18,  # 마지막 일격: 몸을 끝까지 꼬았다가 내딛으며 정권
    prep=dict(rightArm=(15, -30, 20, -125), leftArm=(-80, 30, -10, -50), body=(8, -60, 0), head=(0, -50, 0)),
    hit=dict(rightArm=(-95, 8, 0, 0), leftArm=(-15, 26, -16, -120), body=(-22, 40, 0), head=(-16, 34, 0)),
    prep_legs=dict(rightLeg=(14, 0, 0, 34), leftLeg=(-14, 0, 0, 24)),
    legs=dict(rightLeg=(34, 0, 0, 10), leftLeg=(-52, 0, 0, 46)), hold=8))

# ── 방어·이동 ──
# 가드: 몸을 조금 낮추고(무릎 굽혀 넓게) 턱을 당긴 채 막음. 무기별로 다른 자세, 숨 쉬듯 살짝 들썩임
GUARD_LEGS = legs((8, 6, 20), (-12, 6, 20))
GUARD = dict(body=(-8, -14, 0), head=(10, -14, 0), rightArm=(-78, -32, 8, -118), leftArm=(-88, 30, -6, -124), **GUARD_LEGS)  # 두 팔뚝을 얼굴 앞에 세운 하이 가드
def guard_loop(name, pose, breathe):
    anim(name, 20, seq([(0, OS, pose), (10, IO, breathe), (20, IO, pose)]), loop=True, ret=1)
guard_loop("guard", GUARD, dict(body=(-9, -14, 0), rightArm=(-80, -32, 8, -120), leftArm=(-90, 30, -6, -126)))
# 검: 칼을 가로로 눕혀 얼굴 앞에, 왼손으로 칼등을 받침
SW_GUARD = dict(body=(-6, -22, 0), head=(6, -22, 0), rightArm=D((0.35, 0.15, -0.9), (-0.95, 0.2, -0.25), -35),
                leftArm=D((-0.15, 0.25, -0.95), (0, 1, 0), -60), **GUARD_LEGS)
guard_loop("guard_sword", SW_GUARD, dict(body=(-7, -22, 0), rightArm=D((0.35, 0.13, -0.9), (-0.95, 0.2, -0.25), -36)))
# 대검: 넓은 날을 몸 앞에 세워 방패처럼, 왼손으로 날을 밀어 받침
GS_GUARD = dict(body=(-4, -12, 0), head=(8, -12, 0), rightArm=D((0.25, -0.35, -0.9), (0, 0.95, -0.3), -20),
                leftArm=D((-0.05, -0.1, -1), (0, 1, 0), -50), **legs((10, 8, 26), (-16, 8, 26)))
guard_loop("guard_gs", GS_GUARD, dict(body=(-5, -12, 0), rightArm=D((0.25, -0.37, -0.9), (0, 0.95, -0.3), -21)))
# 창: 두 손으로 자루를 가로로 들어 앞을 막음 (봉 막기)
SP_GUARD = dict(body=(-6, -8, 0), head=(6, -8, 0), rightArm=D((0.45, -0.45, -0.75), (-0.95, 0.2, 0.1), -45),
                leftArm=D((-0.45, -0.45, -0.75), (0, 1, 0), -45), **GUARD_LEGS)
guard_loop("guard_spear", SP_GUARD, dict(body=(-7, -8, 0), rightArm=D((0.45, -0.47, -0.75), (-0.95, 0.2, 0.1), -46)))
anim("parry", 8,
    P(0, LIN, **GUARD)
    + P(2, EX, rightArm=(-130, 30, 10), leftArm=(-70, 20, -8), body=(0, 14, 0), head=(0, 14, 0))
    + P(4, LIN, rightArm=(-128, 28, 10))
    + P(8, IO, **STANCE))
anim("dash_f", 6,
    P(1, OQ, body=(-18, 0, 0), head=(-14, 0, 0), rightArm=(30, 0, 8), leftArm=(30, 0, -8), rightLeg=(-30, 0, 0), leftLeg=(28, 0, 0))
    + P(6, IO, body=(-8, 0, 0), head=(-6, 0, 0)))
anim("dash_b", 6,
    P(1, OQ, body=(12, 0, 0), head=(10, 0, 0), rightArm=(-40, 0, 6), leftArm=(-40, 0, -6), rightLeg=(18, 0, 0), leftLeg=(-12, 0, 0))
    + P(6, IO, body=(5, 0, 0)))
anim("dash_l", 6, P(1, OQ, body=(0, 0, -12), rightArm=(-20, 0, 30), leftArm=(-20, 0, -10)) + P(6, IO, body=(0, 0, -5)))
anim("dash_r", 6, P(1, OQ, body=(0, 0, 12), leftArm=(-20, 0, -30), rightArm=(-20, 0, 10)) + P(6, IO, body=(0, 0, 5)))
anim("evade", 9,  # 뒤로 공중제비 (body pitch +)
    P(0, LIN, body=(0, 0, 0)) + P(2, OQ, rightLeg=(-70, 0, 0), leftLeg=(-70, 0, 0), rightArm=(-60, 0, 0), leftArm=(-60, 0, 0))
    + P(8, LIN, body=(360, 0, 0)) + P(9, CONST, body=(0, 0, 0)), stop=10)

# ── 맞을 때·다운·일어나기 → 아래 '기본 모션 2' 에서 새로 (G·_low_full 이 필요해서 뒤에 둠) ──

# ── 기술 ──
anim("dash_attack", 9,
    P(0, LIN, **STANCE)
    + P(2, IO, body=(-12, -24, 0), head=(-8, -24, 0), rightArm=(-50, -30, 10))
    + P(3, EX, body=(-14, 18, 0), head=(-10, 18, 0), rightArm=(-92, 30, 0), leftArm=(30, 0, -10), rightLeg=(-30, 0, 0), leftLeg=(28, 0, 0))
    + P(5, LIN, body=(-14, 16, 0))
    + P(9, IO, **STANCE, rightLeg=(0, 0, 0), leftLeg=(0, 0, 0)))
anim("spin", 8,
    P(0, LIN, body=(0, 0, 0)) + P(1, OQ, rightArm=(-90, 0, 80), leftArm=(-90, 0, -80))
    + P(6, LIN, body=(0, 360, 0)) + P(7, CONST, body=(0, 0, 0)), stop=9)
anim("jump_air", 8,
    P(1, OQ, rightArm=(-160, 0, 20), leftArm=(-160, 0, -20), rightLeg=(-60, 0, 0), leftLeg=(-20, 0, 0)))
anim("heal", 20,
    P(3, OQ, body=(-8, 0, 0), rightArm=(-20, 0, 10), leftArm=(-20, 0, -10), head=(20, 0, 0)) + P(17, IO, body=(-6, 0, 0)))
anim("focus", 12,
    P(2, OQ, rightArm=(-70, -40, 0), leftArm=(-70, 40, 0)) + P(10, IO, rightArm=(-70, -40, 0), leftArm=(-70, 40, 0)))

# ═════════ 연금술사 (참고: 다른 게임의 에드워드 평타·대기·연출 영상, ABA 에드워드 기술·각성) ═════════
# 각도 확인 (preview 로 손·발 위치를 재서 맞춤):
#   몸 yaw - = 오른쪽으로 돎(왼어깨가 앞). 이때 '정면(상대)'은 몸 기준 왼쪽 → 팔이 상대를 가리키려면 팔 yaw 도 같은 만큼 -
#   머리 yaw 는 몸 yaw 와 같은 값이면 정면을 봄. 다리 roll: 오른다리 + / 왼다리 - = 바깥으로 벌림
#   bodyPos y = 몸 전체를 내림 (블록). 무릎을 굽힌 낮은 자세에선 그만큼 내려야 발이 땅에 붙음
# ABA 원칙 (기둥·가시·창조의 기둥 프레임): 다리를 오므리지 않고 옆으로 넓게 벌려 낮게 버팀 — 깊은 런지·한쪽 무릎 꿇기·넓은 기마 자세.
#   땅을 짚는 기술은 몸 전체가 1/3 가까이 내려가고, 공중 기술은 몸 전체 각도(앞뒤로 눕기·뒤집기)를 크게 씀
ALZ = dict(rightLeg=(0, 0, 0, 0), leftLeg=(0, 0, 0, 0), bodyPos=(0, 0, 0))
AL_ARMS = dict(body=(0, -34, 0), head=(0, -34, 0), leftArm=(-78, -30, -4, -26), rightArm=(-34, -10, 14, -112))
AL_LEGS = dict(leftLeg=(-20, 0, -16, 24), rightLeg=(16, 0, 16, 18), bodyPos=(0, -0.07, 0))   # 넓게 벌린 옆 자세
AL_STANCE = dict(**AL_ARMS, **AL_LEGS)
anim("stance_al", 60, P(0, LIN, **AL_STANCE)
     + P(30, IO, body=(2, -35, 0), leftArm=(-74, -30, -4, -32), rightArm=(-37, -10, 14, -116),
         leftLeg=(-21, 0, -16, 28), rightLeg=(16, 0, 16, 22), bodyPos=(0, -0.09, 0))
     + P(60, IO, **AL_STANCE), loop=True, ret=0)
anim("stance_al_arms", 60, P(0, LIN, **AL_ARMS)
     + P(30, IO, body=(2, -35, 0), leftArm=(-74, -30, -4, -32), rightArm=(-37, -10, 14, -116))
     + P(60, IO, **AL_ARMS), loop=True, ret=0)


def al(t_hit, end, frames, hold=3, base=None):
    """연금술사 틀. frames = [(틱, 이징, 부위들)]. 판정 자세를 hold 틱 버티고 end 에 대기 자세로"""
    b = base or AL_STANCE
    keys = P(0, LIN, **b)
    hit = None
    for t, e, parts in frames:
        keys += P(t, e, **parts)
        if t == t_hit: hit = parts
    if hit and hold: keys += P(t_hit + hold, LIN, **hit)
    keys += P(end, IO, **b)
    return keys


# 다리 자세 (모두 옆으로 벌림)
DEEP_L = dict(leftLeg=(-52, 0, -18, 66), rightLeg=(40, 0, 18, 10), bodyPos=(0, -0.2, 0))     # 왼발을 깊게 내딛은 런지
DEEP_R = dict(rightLeg=(-52, 0, 18, 66), leftLeg=(40, 0, -18, 10), bodyPos=(0, -0.2, 0))
KNEEL = dict(leftLeg=(-74, 0, -22, 100), rightLeg=(24, 0, 24, 96), bodyPos=(0, -0.36, 0))    # 한쪽 무릎 꿇기 (ABA 땅 짚기)
SUMO = dict(leftLeg=(-36, 0, -30, 64), rightLeg=(-36, 0, 30, 64), bodyPos=(0, -0.26, 0))     # 넓은 기마 자세
COIL = dict(leftLeg=(-24, 0, -18, 36), rightLeg=(22, 0, 18, 30), bodyPos=(0, -0.12, 0))      # 감을 때 살짝 낮춤
AIRL = dict(rightLeg=(-34, 0, 22, 56), leftLeg=(14, 0, -20, 34), bodyPos=(0, 0, 0))          # 공중: 벌린 다리
TUCK = dict(rightLeg=(-84, 0, 24, 110), leftLeg=(-70, 0, -24, 100), bodyPos=(0, 0, 0))       # 공중에서 무릎 당김 (벌린 채)

# 손뼉: 두 손바닥이 가슴 가운데에서 만나고 팔꿈치는 바깥 아래 (preview IK 로 손끝 위치를 맞춤 — 예전엔 팔꿈치끼리 모였음)
CLAP = dict(rightArm=(-44, -43, 26, -84), leftArm=(-44, 43, -26, -84), body=(-4, -8, 0), head=(4, -8, 0))
PRAY = dict(rightArm=(-80, -28, 48, -90), leftArm=(-80, 28, -48, -90), body=(0, 0, 0), head=(8, 0, 0))     # 얼굴 앞 합장
CLAP_UP = dict(rightArm=(-170, -14, -6, -20), leftArm=(-170, 14, 6, -20))                                  # 머리 위로 손뼉
# 땅 짚기: 한쪽 무릎을 꿇고 몸을 숙여 두 손바닥(또는 오른손)으로 땅을 짚음
PLANT2 = dict(rightArm=(-30, -14, 10, -4), leftArm=(-30, 14, -10, -4), body=(-40, -14, 0), head=(-24, -14, 0), **KNEEL)
PLANT1 = dict(rightArm=(-30, -18, 8, -4), leftArm=(-56, 20, -30, -70), body=(-38, -18, 0), head=(-24, -18, 0), **KNEEL)

# 1타 (3~7프레임): 오토메일 칼날 사선 베기 — 오른팔을 머리 위로 들고 몸을 감았다가 왼무릎 앞까지 내려 벰, 깊은 런지
anim("al_1", 10, al(4, 10, [
    (2, IO, dict(rightArm=(-168, 18, 26, -36), leftArm=(-50, -20, -12, -80), body=(4, -52, 0), head=(0, -44, 0), **COIL)),
    (3, IQ, dict(rightArm=(-120, 0, 10, -10), body=(-4, -20, 0), head=(-2, -14, 0))),
    (4, EX, dict(rightArm=(-34, -8, -6, 0), leftArm=(-36, 30, -16, -96), body=(-20, 26, 0), head=(-12, 22, 0), **DEEP_L)),
]))
# 2타: 왼손 올려 훅 — 왼주먹을 내렸다가 팔꿈치를 접은 채 턱 높이로 휘둘러 올림
anim("al_2", 10, al(4, 10, [
    (2, IO, dict(leftArm=(-18, -40, -34, -70), rightArm=(-30, -14, 12, -116), body=(-6, -56, 0), head=(0, -46, 0), **COIL)),
    (4, EX, dict(leftArm=(-112, 26, -14, -84), rightArm=(-26, 10, 16, -118), body=(-12, 18, 0), head=(-8, 16, 0), **DEEP_L)),
]))
# 3타: 오른 스트레이트 — 주먹을 허리로 당겼다가 몸을 왼쪽으로 크게 틀며 상대 가슴으로 쭉
anim("al_3", 10, al(4, 10, [
    (2, IO, dict(rightArm=(18, 4, 18, -124), leftArm=(-82, -40, -6, -30), body=(4, -54, 0), head=(0, -46, 0), **COIL)),
    (4, EX, dict(rightArm=(-94, 32, 0, -2), leftArm=(-30, 26, -14, -112), body=(-16, 32, 0), head=(-12, 30, 0), **DEEP_L)),
]))
# 4타: 돌며 올려차기 — 몸을 감고 오른무릎을 당겼다가 머리 높이까지 차올림. 몸 전체가 뒤로 젖혀지며 왼쪽으로 크게 돎
anim("al_4", 11, al(4, 11, [
    (1, IO, dict(body=(0, -64, 0), head=(0, -50, 0), rightArm=(-30, -10, 30, -60), leftArm=(-60, -20, -30, -60),
                 rightLeg=(-40, 0, 14, 90), leftLeg=(-8, 0, -14, 30), bodyPos=(0, -0.1, 0))),
    (3, IQ, dict(body=(14, -20, -10), head=(-4, -14, 0), rightLeg=(-80, 0, 20, 50))),
    (4, EX, dict(body=(22, 30, -16), head=(-16, 28, 0), rightArm=(-24, 0, 70, -16), leftArm=(-50, 0, -60, -24),
                 rightLeg=(-120, 0, 26, 0), leftLeg=(6, 0, -12, 20), bodyPos=(0, 0.05, 0))),
    (6, OQ, dict(body=(16, 54, -12), head=(-10, 48, 0), rightLeg=(-98, 0, 22, 12))),
], hold=0))
# 5타 마무리 (선딜 6): 손뼉 → 한쪽 무릎 꿇고 오른손바닥으로 땅을 짚음(연성진) → 일어서며 오른팔을 하늘로 쳐올림 (바위 기둥)
anim("al_5", 17, al(6, 17, [
    (2, OQ, dict(**CLAP, **COIL)),
    (3, LIN, CLAP),
    (5, IO, PLANT1),
    (6, EX, dict(rightArm=(-172, -14, 12, -10), leftArm=(-30, 20, -40, -40), body=(4, 18, 0), head=(-12, 16, 0),
                 rightLeg=(16, 0, 18, 6), leftLeg=(-28, 0, -18, 16), bodyPos=(0, 0, 0))),
], hold=6))
# 띄우기: 땅을 짚었다가 올려치기 (5타의 빠른 판)
anim("al_rise", 12, al(4, 12, [
    (3, IQ, PLANT1),
    (4, EX, dict(rightArm=(-174, -10, 8, -8), leftArm=(-24, 18, -30, -50), body=(4, 16, 0), head=(-12, 16, 0),
                 rightLeg=(14, 0, 18, 6), leftLeg=(-26, 0, -18, 16), bodyPos=(0, 0, 0))),
], hold=4))
# 다운 슬램: 공중에서 손뼉 → 오른손에 칼을 연성(칼날이 솟음) → 몸 전체를 뒤로 젖혀 칼을 머리 위로 크게 들었다가
#   앞으로 고꾸라지듯 몸 전체를 70° 숙이며 내리찍음 (다리는 뒤로 벌려 끌려옴)
anim("al_slam", 15, P(0, LIN, **AL_ARMS, **AIRL)
     + P(1, OQ, **CLAP)
     + P(3, IO, rightArm=(-176, 10, 20, -30), leftArm=(-120, 10, -30, -40), body=(26, -10, 0), head=(-26, -10, 0),
         rightLeg=(-50, 0, 20, 90), leftLeg=(-36, 0, -20, 80))
     + P(4, EX, rightArm=(-60, 4, 6, 0), leftArm=(-10, 20, -50, -30), body=(-72, -6, 0), head=(-34, -6, 0),
         rightLeg=(34, 0, 22, 40), leftLeg=(20, 0, -22, 30))
     + P(9, LIN, rightArm=(-58, 4, 6, 0), body=(-68, -6, 0))
     + P(15, IO, **AL_STANCE))

# ── 연금술사 기술 ──
# 손뼉 연성: 가슴 앞 손뼉 → 한쪽 무릎 꿇고 몸을 숙여 두 손바닥으로 땅을 짚음 (판정 6틱) → 일어남
anim("al_clap", 18, al(6, 18, [(2, OQ, dict(**CLAP, **COIL)), (4, LIN, CLAP), (6, EX, PLANT2)], hold=5))
# 무기 연성: 손뼉 → 한쪽 무릎 꿇고 땅에서 창을 뽑아 올림
anim("al_forge", 20, al(11, 20, [
    (3, EX, dict(**CLAP, **COIL)), (5, LIN, CLAP),
    (8, IO, PLANT1),
    (11, EX, dict(rightArm=(-150, -10, 10, -10), leftArm=(-30, 20, -20, -60), body=(-6, -24, 0), head=(-14, -24, 0), **DEEP_L)),
], hold=3))
# 손바닥 내밀기 (돌 산탄 · 공중 신의 손): 손뼉 → 깊게 내딛으며 오른손바닥을 앞으로
anim("al_creation", 18, al(6, 18, [
    (3, EX, dict(**CLAP, **COIL)), (4, LIN, CLAP),
    (6, EX, dict(rightArm=(-92, 26, 0, 0), leftArm=(-40, 20, -20, -90), body=(-18, 30, 0), head=(-12, 28, 0), **DEEP_L)),
], hold=8))
# 신의 손 (각성 2) · 연성 방벽: 손뼉 → 넓은 기마 자세로 두 팔을 양옆으로 크게 벌렸다가 → 가슴 앞에서 세게 맞부딪침 (판정 10틱)
anim("al_godhand", 20, al(10, 20, [
    (3, EX, dict(**CLAP, **COIL)),
    (7, IO, dict(rightArm=(-100, 0, 70, -10), leftArm=(-100, 0, -70, -10), body=(8, -10, 0), head=(-10, -10, 0), **SUMO)),
    (10, EX, dict(CLAP, body=(-12, -10, 0), head=(-6, -10, 0), **SUMO)),
], hold=5))
# 최후의 일격 (각성 4, 선딜 8): 오토메일 주먹을 끝까지 뒤로 당겨 몸을 꼬고 낮게 버팀(떨림) → 깊게 내딛으며 꽂음
FP_COIL = dict(rightArm=(26, 10, 26, -120), leftArm=(-86, -44, -6, -24), body=(6, -70, 0), head=(0, -56, 0),
               rightLeg=(20, 0, 20, 40), leftLeg=(-26, 0, -20, 40), bodyPos=(0, -0.16, 0))
anim("al_punch", 24, al(8, 24, [
    (4, IO, FP_COIL),
    (6, LIN, dict(FP_COIL, body=(8, -73, 0))),
    (7, LIN, dict(FP_COIL, body=(6, -71, 0))),
    (8, EX, dict(rightArm=(-96, 38, 0, 0), leftArm=(-14, 30, -18, -120), body=(-26, 38, 0), head=(-18, 36, 0),
                 rightLeg=(42, 0, 18, 8), leftLeg=(-62, 0, -18, 70), bodyPos=(0, -0.24, 0))),
], hold=8))

# 각성 (컷신 170틱 ≈ 8.5초, 참고: 다른 게임의 에드워드 연출 + 각성 음성 길이)
#   먼지 속에 가만히 서 있음 → 얼굴 앞에서 합장(손뼉) → 두 팔을 머리 위로 → 한쪽 무릎 꿇고 땅을 내리침(거대한 연성진)
#   → 가시 숲이 솟는 동안 엎드려 버팀 → 천천히 일어섬 → 한 발 내딛으며 오토메일 손바닥을 앞(카메라)으로 쭉
STAND = dict(body=(0, 0, 0), head=(0, 0, 0), rightArm=(0, 0, 6, -8), leftArm=(0, 0, -6, -8),
             rightLeg=(0, 0, 8, 2), leftLeg=(0, 0, -8, 2), bodyPos=(0, 0, 0))
anim("al_awaken", 170, P(0, LIN, **STAND) + P(30, LIN, **STAND)
     + P(36, IO, **PRAY) + P(40, EX, rightArm=(-80, -28, 48, -92), leftArm=(-80, 28, -48, -92))   # 손뼉 (짝)
     + P(58, LIN, **PRAY, bodyPos=(0, 0, 0))
     + P(62, IO, body=(8, 0, 0), head=(-20, 0, 0), **CLAP_UP, rightLeg=(0, 0, 10, 4), leftLeg=(0, 0, -10, 4), bodyPos=(0, 0, 0))
     + P(66, EX, **PLANT2) + P(100, LIN, **dict(PLANT2, body=(-44, -14, 0)))
     + P(114, IO, **STAND)
     + P(130, LIN, body=(0, 4, 0), head=(0, 4, 0))
     + P(138, EX, rightArm=(-92, -14, 0, 0), leftArm=(-12, 0, -12, -24), body=(-4, 22, 0), head=(-2, 22, 0), **DEEP_R)
     + P(160, LIN, rightArm=(-92, -14, 0, -2), body=(-4, 22, 0), head=(-2, 22, 0))
     + P(170, IO, **AL_STANCE))
# 각성기 '대지의 심판' (컷신 100틱, 대사에 맞춤): 가슴 앞에 손을 모으고 낮게 버팀(연성 에너지가 모임) → 크게 손뼉(50) →
#   한쪽 무릎 꿇고 두 손바닥으로 땅을 내리침(60) → 버팀 → 일어섬
anim("al_ult", 100, al(60, 100, [
    (6, IO, dict(CLAP, body=(-4, -6, 0), head=(2, -6, 0), **SUMO)),                 # 가슴 앞에 손을 모으고 낮게 버팀 (에너지가 모임)
    (44, LIN, dict(rightArm=(-46, -43, 26, -86), leftArm=(-46, 43, -26, -86), body=(-6, -6, 0), head=(2, -6, 0))),
    (47, IO, dict(rightArm=(-60, -10, 50, -70), leftArm=(-60, 10, -50, -70), body=(4, -6, 0))),   # 손을 살짝 벌렸다가
    (50, EX, dict(CLAP, body=(-8, -6, 0), head=(0, -6, 0), **SUMO)),               # 크게 손뼉
    (57, LIN, dict(CLAP, body=(-10, -6, 0))),
    (60, EX, PLANT2),
    (88, LIN, dict(PLANT2, body=(-46, -14, 0))),
], hold=0))
# 백덤블링 (기둥 벽 · 창조의 기둥, ABA Spike·Pillars of Creation): 낮게 웅크렸다(3) 뒤로 솟구쳐 → 다리를 벌린 채 무릎을 당기고
#   몸 전체가 뒤로 한 바퀴(12틱에 걸쳐 천천히) → 공중에서 손뼉 → 착지하며 한쪽 무릎 꿇고 땅을 짚음 (판정 16틱: 기둥들이 솟음)
anim("al_backflip", 28, P(0, LIN, **AL_STANCE)
     + P(3, IO, body=(-14, -10, 0), head=(-8, -10, 0), rightArm=(30, 0, 24, -20), leftArm=(30, 0, -24, -20), **SUMO)
     + P(5, OQ, body=(40, 0, 0), head=(-20, 0, 0), rightArm=(-160, 0, 24, -30), leftArm=(-160, 0, -24, -30),
         rightLeg=(-30, 0, 22, 40), leftLeg=(-10, 0, -22, 30), bodyPos=(0, 0, 0))
     + P(8, IO, body=(130, 0, 0), rightArm=(-120, -10, 30, -40), leftArm=(-120, 10, -30, -40), **TUCK)
     + P(11, LIN, body=(220, 0, 0))
     + P(13, IO, body=(300, 0, 0), rightArm=CLAP['rightArm'], leftArm=CLAP['leftArm'])
     + P(15, OQ, body=(360, 0, 0), rightLeg=(-40, 0, 24, 60), leftLeg=(-20, 0, -24, 50))
     + P(16, CONST, body=(0, 0, 0))
     + P(16, EX, **PLANT1)
     + P(22, LIN, **dict(PLANT1, body=(-36, -18, 0)))
     + P(28, IO, **AL_STANCE))

# ── 오토메일 칼날 평타 (무기 연성을 공중에서: 오른 아래팔 바깥에서 칼날이 솟음, 맨팔이면 장갑에) ──
anim("ab_1", 9, al(3, 9, [   # 오른 어깨 위 → 왼무릎 앞 사선 베기
    (1, IO, dict(rightArm=(-166, 18, 26, -20), body=(4, -50, 0), head=(0, -42, 0), **COIL)),
    (2, IQ, dict(rightArm=(-120, 0, 10, -6), body=(-4, -20, 0), head=(-2, -14, 0))),
    (3, EX, dict(rightArm=(-36, -12, -6, 0), leftArm=(-36, 30, -16, -96), body=(-20, 26, 0), head=(-12, 22, 0), **DEEP_L)),
]))
anim("ab_2", 9, al(3, 9, [   # 왼쪽 아래 → 오른쪽 위로 걷어 올려 베기
    (1, IO, dict(rightArm=(-30, -56, -20, -30), body=(-8, 30, 0), head=(-6, 26, 0), **COIL)),
    (3, EX, dict(rightArm=(-150, 34, 30, 0), leftArm=(-40, 20, -20, -90), body=(6, -40, 0), head=(0, -36, 0), **DEEP_R)),
]))
anim("ab_3", 9, al(3, 9, [   # 가슴 높이 오른쪽 → 왼쪽 크게 휩쓸기 (기마 자세로 낮게)
    (1, IO, dict(rightArm=(-90, 70, 24, -10), body=(0, -56, 0), head=(0, -46, 0), **COIL)),
    (3, EX, dict(rightArm=(-92, -44, 0, 0), leftArm=(-30, 30, -20, -100), body=(-10, 44, 0), head=(-8, 40, 0), **SUMO)),
], hold=2))
anim("ab_4", 15, al(5, 15, [   # 마무리: 칼날을 끝까지 당겼다가 깊게 내딛으며 찌르기
    (3, IO, dict(rightArm=(22, 6, 20, -124), leftArm=(-84, -40, -6, -28), body=(6, -60, 0), head=(0, -50, 0), **COIL)),
    (5, EX, dict(rightArm=(-92, 34, 0, 0), leftArm=(-20, 30, -16, -110), body=(-22, 36, 0), head=(-14, 34, 0),
                 rightLeg=(42, 0, 18, 8), leftLeg=(-62, 0, -18, 70), bodyPos=(0, -0.24, 0))),
], hold=5))
anim("ab_rise", 10, al(3, 10, [   # 띄우기: 낮게 무릎 꿇었다가 아래에서 위로 올려 베기
    (1, IO, dict(rightArm=(-10, -10, 10, -10), body=(-30, -20, 0), head=(-16, -20, 0), **KNEEL)),
    (3, EX, dict(rightArm=(-176, -10, 8, 0), leftArm=(-24, 18, -30, -50), body=(12, 16, 0), head=(-24, 16, 0),
                 rightLeg=(14, 0, 18, 6), leftLeg=(-26, 0, -18, 16), bodyPos=(0, 0, 0))),
], hold=3))
anim("ab_slam", 15, [dict(m) for m in A["al_slam"]["emote"]["moves"]])
# 칼날 연성 (공중): 손뼉 → 오른 아래팔을 얼굴 앞에 세움 (칼날이 솟음)
anim("al_bladeforge", 12, al(6, 12, [
    (3, EX, dict(**CLAP, **AIRL)),
    (6, EX, dict(rightArm=(-100, -20, 0, -110), leftArm=(-30, 10, -20, -60), body=(0, -30, 0), head=(0, -30, 0), **AIRL)),
], hold=3))
# 기둥 낙하: 낮게 웅크림 → 발밑 기둥에 튕겨 솟구치며 몸을 뒤로 젖힘 → 공중에서 칼날을 머리 위로 →
#   몸 전체를 앞으로 75° 고꾸라뜨리며 칼날을 아래로 꽂은 채 낙하 (다리는 뒤로 벌려 끌려옴)
anim("ab_plunge", 30, P(0, LIN, **AL_STANCE)
     + P(3, IO, body=(-18, -20, 0), head=(-8, -20, 0), rightArm=(10, 0, 14, -30), leftArm=(10, 0, -14, -30), **SUMO)
     + P(5, OQ, body=(14, 0, 0), head=(-16, 0, 0), rightArm=(-170, 0, 14, -10), leftArm=(-40, 0, -30, -30), **AIRL)
     + P(9, IO, body=(24, 0, 0), head=(-24, 0, 0), rightArm=(-178, -10, 10, -40), leftArm=(-60, 20, -40, -40), **TUCK)
     + P(11, EX, body=(-76, 0, 0), head=(-34, 0, 0), rightArm=(-26, -6, 4, 0), leftArm=(30, 0, -40, -20),
         rightLeg=(36, 0, 24, 40), leftLeg=(18, 0, -24, 60))
     + P(24, LIN, body=(-72, 0, 0), rightArm=(-26, -6, 4, 0))
     + P(30, IO, **AL_STANCE))

# 창조의 기둥 (각성 1, ABA Pillars of Creation 99.2~101.2초 프레임): 웅크렸다 뛰어오르며 빠르게 뒤로 반 바퀴 →
#   머리가 아래로 거꾸로 뜬 채(두 손은 땅 쪽, 다리는 하늘로 벌림) 잠깐 멈춰 연성 — 이때 1차 기둥 →
#   나머지 반 바퀴 돌아 착지하며 한쪽 무릎 꿇고 땅을 짚음 — 2차 기둥 (판정 8 · 20틱)
FLIP_INV = dict(rightArm=(-168, -8, 14, -10), leftArm=(-168, 8, -14, -10), head=(-30, 0, 0),
                rightLeg=(-14, 0, 22, 30), leftLeg=(10, 0, -22, 20))
anim("al_flip", 34, P(0, LIN, **AL_STANCE)
     + P(2, IO, body=(-16, -10, 0), head=(-8, -10, 0), rightArm=(24, 0, 20, -20), leftArm=(24, 0, -20, -20), **SUMO)
     + P(3, LIN, body=(0, 0, 0), bodyPos=(0, 0, 0))
     + P(6, OQ, body=(180, 0, 0), **FLIP_INV)
     + P(12, LIN, body=(186, 0, 6))
     + P(16, IO, body=(182, 0, 0), rightArm=(-160, -10, 20, -20), leftArm=(-160, 10, -20, -20))
     + P(19, IQ, body=(352, 0, 0), rightLeg=(-40, 0, 24, 60), leftLeg=(-24, 0, -24, 50))
     + P(20, CONST, body=(0, 0, 0))
     + P(20, EX, **PLANT1)
     + P(27, LIN, **dict(PLANT1, body=(-36, -18, 0)))
     + P(34, IO, **AL_STANCE))

# ── 의족(왼다리 오토메일)이면 평타가 발차기 위주 (alk_*). 칼날은 왼다리(의족)에 → 마무리는 왼발 ──
LK_ARMS = dict(rightArm=(-60, -20, 20, -100), leftArm=(-40, 30, -40, -60))   # 차는 동안 팔은 균형 (가드)
anim("alk_1", 10, al(4, 10, [   # 왼발 앞차기: 무릎을 당겼다가 쭉 뻗음
    (2, IO, dict(body=(4, -30, 0), head=(0, -30, 0), leftLeg=(-70, 0, -10, 100), rightLeg=(10, 0, 16, 26), bodyPos=(0, -0.08, 0), **LK_ARMS)),
    (4, EX, dict(body=(14, -28, 0), head=(-6, -28, 0), leftLeg=(-96, 0, -6, 0), rightLeg=(12, 0, 16, 22), bodyPos=(0, -0.05, 0))),
]))
anim("alk_2", 10, al(4, 10, [   # 오른발 돌려차기 (옆구리 높이): 몸을 감았다가 왼쪽으로 크게 돌며 정강이로 후림
    (2, IO, dict(body=(0, -60, 0), head=(0, -50, 0), rightLeg=(-30, 0, 40, 80), leftLeg=(-6, 0, -16, 30), bodyPos=(0, -0.08, 0), **LK_ARMS)),
    (4, EX, dict(body=(10, 40, -16), head=(-4, 36, 0), rightLeg=(-78, 0, 58, 6), leftLeg=(6, 0, -14, 24), bodyPos=(0, -0.04, 0),
                 rightArm=(-20, 0, 60, -20), leftArm=(-60, 20, -50, -40))),
]))
anim("alk_3", 10, al(4, 10, [   # 왼발 옆차기: 몸을 옆으로 눕히듯 기울이며 발바닥으로 밀어 참
    (2, IO, dict(body=(0, -70, 10), head=(0, -60, 0), leftLeg=(-60, 0, -30, 110), rightLeg=(8, 0, 18, 30), bodyPos=(0, -0.1, 0), **LK_ARMS)),
    (4, EX, dict(body=(0, -78, 26), head=(0, -64, -14), leftLeg=(-84, 0, -46, 0), rightLeg=(10, 0, 20, 20), bodyPos=(0, -0.08, 0))),
]))
anim("alk_4", 11, al(4, 11, [   # 뒤돌려차기: 등을 보이며 한 바퀴 가까이 돌고 오른발 뒤꿈치로 머리 높이를 후림
    (1, IO, dict(body=(0, -40, 0), head=(0, -30, 0), rightLeg=(-20, 0, 20, 60), leftLeg=(-10, 0, -16, 30), bodyPos=(0, -0.1, 0), **LK_ARMS)),
    (3, IQ, dict(body=(10, 100, -10), head=(0, 60, 0))),
    (4, EX, dict(body=(18, 150, -20), head=(-10, 90, 0), rightLeg=(-110, 0, 40, 0), leftLeg=(6, 0, -14, 20), bodyPos=(0, 0, 0),
                 rightArm=(-30, 0, 70, -20), leftArm=(-40, 0, -70, -20))),
    (6, OQ, dict(body=(14, 180, -10), head=(-6, 100, 0))),
    (7, CONST, dict(body=(14, -180, -10), head=(-6, -100, 0))),
], hold=0))
anim("alk_5", 17, al(6, 17, [   # 마무리 (선딜 6): 손뼉 → 왼발을 머리 위까지 차올렸다가 발뒤꿈치로 내리찍음 (찍은 자리에 연성진 + 기둥)
    (2, OQ, dict(**CLAP, **COIL)),
    (4, IO, dict(body=(16, -30, 0), head=(-10, -30, 0), leftLeg=(-160, 0, -10, 10), rightLeg=(14, 0, 18, 30), bodyPos=(0, -0.06, 0),
                 rightArm=(-40, 0, 50, -40), leftArm=(-40, 0, -50, -40))),
    (6, EX, dict(body=(-24, -30, 0), head=(-20, -30, 0), leftLeg=(-50, 0, -16, 20), rightLeg=(30, 0, 20, 40), bodyPos=(0, -0.22, 0))),
], hold=6))
anim("alk_rise", 11, al(4, 11, [   # 띄우기: 몸을 숙였다가 왼발로 하늘 높이 올려참 (초승달 차기)
    (2, IO, dict(body=(-16, -20, 0), head=(-10, -20, 0), leftLeg=(10, 0, -24, 40), rightLeg=(-30, 0, 20, 60), bodyPos=(0, -0.2, 0), **LK_ARMS)),
    (4, EX, dict(body=(26, -20, -10), head=(-20, -20, 0), leftLeg=(-170, 0, -20, 0), rightLeg=(14, 0, 16, 20), bodyPos=(0, 0, 0),
                 rightArm=(-30, 0, 60, -20), leftArm=(-30, 0, -60, -20))),
], hold=3))
# 다운 슬램 (의족): 공중에서 손뼉 → 왼다리에 칼날 연성 → 몸 전체를 뒤로 젖혀 왼다리를 머리 위로 → 고꾸라지며 발뒤꿈치 칼날로 내리찍음
anim("alk_slam", 15, P(0, LIN, **AL_ARMS, **AIRL)
     + P(1, OQ, **CLAP)
     + P(3, IO, body=(30, -20, 0), head=(-24, -20, 0), leftLeg=(-170, 0, -14, 10), rightLeg=(10, 0, 20, 50),
         rightArm=(-30, 0, 60, -30), leftArm=(-30, 0, -60, -30))
     + P(4, EX, body=(-40, -20, 0), head=(-30, -20, 0), leftLeg=(-40, 0, -16, 6), rightLeg=(40, 0, 22, 60))
     + P(9, LIN, body=(-38, -20, 0))
     + P(15, IO, **AL_STANCE))
# 칼날 연성 (의족·공중): 손뼉 → 왼무릎을 가슴까지 당겨 세움 (정강이에서 칼날이 솟음)
anim("alk_bladeforge", 12, al(6, 12, [
    (3, EX, dict(**CLAP, **AIRL)),
    (6, EX, dict(rightArm=(-40, 0, 50, -40), leftArm=(-40, 0, -50, -40), body=(6, -30, 0), head=(0, -30, 0),
                 leftLeg=(-110, 0, -16, 120), rightLeg=(10, 0, 20, 40))),
], hold=3))
# 기둥 낙하 (의족): 발밑 기둥에 튕겨 솟구침 → 공중에서 몸을 웅크렸다가 → 몸 전체를 앞으로 기울이며 칼날 단 왼발을 앞·아래로 쭉 뻗고 내리꽂힘 (드롭킥)
anim("alk_plunge", 30, P(0, LIN, **AL_STANCE)
     + P(3, IO, body=(-18, -20, 0), head=(-8, -20, 0), rightArm=(10, 0, 14, -30), leftArm=(10, 0, -14, -30), **SUMO)
     + P(5, OQ, body=(14, 0, 0), head=(-16, 0, 0), rightArm=(-150, 0, 20, -20), leftArm=(-150, 0, -20, -20), **AIRL)
     + P(9, IO, body=(20, 0, 0), head=(-20, 0, 0), **TUCK)
     + P(11, EX, body=(-40, -20, 0), head=(-36, -20, 0), leftLeg=(-60, 0, -8, 0), rightLeg=(-20, 0, 24, 100),
         rightArm=(-150, 0, 30, -20), leftArm=(-150, 0, -30, -20))
     + P(24, LIN, body=(-38, -20, 0))
     + P(30, IO, **AL_STANCE))

# ── 강철 심장 ──
# 심장 펌핑 (공중 무기 연성): 오른 주먹으로 왼가슴을 쾅 — 심장이 뛰며 붉은 파동 (20초 과부하)
PUMP = dict(rightArm=(-70, -60, -10, -110), leftArm=(-30, 20, -40, -40), body=(-10, -10, 0), head=(10, -10, 0))
anim("al_pump", 14, al(5, 14, [
    (3, IO, dict(rightArm=(-60, -10, 40, -100), body=(6, -20, 0), head=(-6, -20, 0), **AIRL)),
    (5, EX, dict(**PUMP, **AIRL)),
    (8, LIN, dict(PUMP, body=(-14, -10, 0))),
], hold=0))
# 심장 폭주 (마무리): 몸을 웅크려 심장을 두 번 펌핑 → 두 팔을 벌리고 가슴을 펴며 붉은 충격파를 터뜨림 (판정 10틱)
anim("al_pump_burst", 22, al(10, 22, [
    (3, IO, dict(**PUMP, **COIL)),
    (5, EX, dict(PUMP, body=(-20, -10, 0))),
    (7, IO, dict(PUMP, body=(-8, -10, 0))),
    (8, EX, dict(PUMP, body=(-24, -10, 0), **SUMO)),
    (10, EX, dict(rightArm=(-40, 0, 80, -10), leftArm=(-40, 0, -80, -10), body=(16, 0, 0), head=(-24, 0, 0),
                  rightLeg=(-10, 0, 24, 20), leftLeg=(-10, 0, -24, 20), bodyPos=(0, -0.1, 0))),
], hold=5))

# ═════════ 뱀파이어 (석가면, 죠죠 1부 참고 — 올스타 배틀 R 1부 디오 필살기·아이즈 오브 헤븐 디오 플레이 영상의 기술·자세 원칙만) ═════════
# 3차 (모션 렌더러로 보며 다시 만듦). 에픽파이트 바이패드 애니메이션을 뼈대 계산으로 재서 얻은 원칙 (수치만 재고 파일은 옮기지 않음):
#   ① 판정 자세까지는 1틱 만에 튀어나감(EX), 예비 동작은 짧고 작게. 판정 자세를 2~3틱 버틴 뒤 '조금만' 풀린 자세로 오래 머물다 대기로
#   ② 힘은 엉덩이·몸통 회전에서: 한 방에 몸 전체가 40~60° 돌고(연타는 좌우 ±70~80°) 팔은 그 회전 끝에 뻗음. 상체는 판정 1~2틱 뒤에 가장 앞으로 숙여짐(+10~20°)
#   ③ 체중: 때릴 때마다 반 칸쯤 내딛고(엉덩이가 앞으로 0.3~0.4) 엉덩이를 0.05~0.1 낮춘 채 유지 — 몸을 통째로 기울이지 않음
#   ④ 다리는 땅에 붙어 있음: 앞다리 30~50° 앞으로, 뒷다리 20° 뒤로, 무릎을 굽혀 버팀. 몸을 기울이면 다리를 반대로 돌려 발이 그대로 땅에
#   ⑤ 시선 고정: 몸이 돌아도 머리는 상대를 봄 / 안 쓰는 손은 턱 앞 가드
#   ⑥ 달리기: 상체만 30~40° 숙이고 다리는 따로 ±50° 휘두름, 손은 엉덩이 높이에서 작게, 가슴이 다리와 반대로 ±15° 비틀림, 걸음마다 엉덩이가 들썩
# playerAnimator 의 body 는 다리까지 통째로 돌리므로, 땅을 딛는 자세는 G() 로 다리 각을 '세계 기준'으로 적고 몸 기울기만큼 되돌려 발을 땅에 붙임
#   (엉덩이 높이 bodyPos y 도 발끝이 땅에 닿게 자동 계산)


def DF(u, f, bend=None, z=None):
    """맨손용: 위팔 방향 u, 아래팔(손) 방향 f 로 팔 자세 (팔꿈치 각은 u·f 사이 각으로 자동)"""
    import numpy as _np, math as _m
    u = _np.array(u, float); u /= _np.linalg.norm(u)
    f = _np.array(f, float); f /= _np.linalg.norm(f)
    th = _m.acos(max(-1, min(1, float(u @ f))))
    # 거의 편 팔은 굽는 면이 정해지지 않아 키마다 팔이 제멋대로 비틀림 → 팔꿈치가 늘 뒤·아래를 향하는 기준 면을 씀
    r = _np.array([0, 0.5, -1.0]); nr = r - (r @ u) * u
    if _np.linalg.norm(nr) < 1e-3: nr = _np.array([1.0, 0, 0]) - u[0] * u
    nr /= _np.linalg.norm(nr)
    if th < _m.radians(20): n = nr
    else:
        na = f - (f @ u) * u; na /= _np.linalg.norm(na)
        k = min(1.0, (_m.degrees(th) - 20) / 15)
        n = (1 - k) * nr + k * na; n /= _np.linalg.norm(n)
    v = -_m.sin(th) * u + _m.cos(th) * n
    return D(tuple(u), tuple(v), -round(_m.degrees(th), 1), z)


SH_R, SH_L = (0.31, 1.375, 0.0), (-0.31, 1.375, 0.0)   # 어깨 (몸 기준 블록: x 오른쪽, y 발에서 위, -z 앞)


def HT(sh, u, hand, z=None):
    """손 위치로 팔 자세: 위팔 방향 u 로 4픽셀 뻗은 팔꿈치에서 손(hand, 몸 기준 블록 좌표)을 향해 아래팔"""
    import numpy as _np
    u = _np.array(u, float); u /= _np.linalg.norm(u)
    elbow = _np.array(sh) + 0.25 * u
    d = DF(tuple(u), tuple(_np.array(hand) - elbow), z=z)
    d._sh, d._u, d._hand = tuple(sh), tuple(u), tuple(hand)   # aimed() 가 다시 겨눌 때 씀
    return d


def HR(u, hand, z=None): return HT(SH_R, u, hand, z)
def HL(u, hand, z=None): return HT(SH_L, u, hand, z)


def _leg_low(body, leg, piv_x):
    """다리 한쪽의 가장 낮은 점 높이 (bodyPos 0 기준). playerAnimator·렌더러와 같은 계산"""
    import numpy as _np, math as _m
    def R3(p, y, r):
        p, y, r = _m.radians(p), _m.radians(y), _m.radians(r)
        Rx = _np.array([[1, 0, 0], [0, _m.cos(p), -_m.sin(p)], [0, _m.sin(p), _m.cos(p)]])
        Ry = _np.array([[_m.cos(y), 0, _m.sin(y)], [0, 1, 0], [-_m.sin(y), 0, _m.cos(y)]])
        Rz = _np.array([[_m.cos(r), -_m.sin(r), 0], [_m.sin(r), _m.cos(r), 0], [0, 0, 1]])
        return Rz @ Ry @ Rx
    W = R3(*body)
    R = R3(leg[0], leg[1], leg[2])
    b = _m.radians(leg[3] if len(leg) > 3 else 0)
    RB = _np.array([[1, 0, 0], [0, _m.cos(b), -_m.sin(b)], [0, _m.sin(b), _m.cos(b)]])
    mid = _np.array([0, 6, 0.0])
    low = 9.9
    for x in (-2, 2):
        for zz in (-2, 2):
            for yy in (6, 12):
                v = _np.array([x, yy, zz], float)
                if yy > 6: v = RB @ (v - mid) + mid
                v = R @ v + _np.array([piv_x, 12, 0])
                w = _np.array([-v[0], -v[1], v[2]]) / 16 + _np.array([0, 1.501, 0])
                w = W @ (w - _np.array([0, 0.7, 0])) + _np.array([0, 0.7, 0])
                low = min(low, w[1])
    return low


def G(body=(0, 0, 0), rl=(0, 0, 0), ll=(0, 0, 0), look=(0, 0), sink=0.0, z=0.0, **arms):
    """땅을 딛는 자세. rl·ll = 다리 (세계 기준 앞뒤 각, 바깥 벌림, 무릎 굽힘): 몸 기울기만큼 되돌려 발이 땅에 붙게.
    look = 머리 (위아래, 좌우) — 0 이면 몸이 돌거나 기울어도 정면 수평을 봄. sink = 더 주저앉음, z = 몸을 앞으로 내밈(블록)"""
    import math as _m
    bp = body[0]
    ly = round(-0.7 * body[1], 1)   # 엉덩이만 돌고 발끝은 대체로 앞을 향함 (원칙 ②④)
    # 다리 각으로 적은 걸 '발 위치'로 바꾼 뒤 두 발이 같은 높이(땅)에 닿게 다시 풂 (2마디 IK, 마디 0.375)
    L = 0.375
    def _fk(w):
        p, b = _m.radians(w[0]), _m.radians(w[2])
        return -L * (_m.sin(p) + _m.sin(p + b)), L * (_m.cos(p) + _m.cos(p + b))   # (앞으로, 아래로)
    fr, fl = _fk(rl), _fk(ll)
    h = max(0.5, min(fr[1], fl[1]) - 0.3 * sink)   # 다리 각이 이미 낮춘 높이를 정함, sink 는 조금만 더
    h = min(h, 0.985 * _m.sqrt(max(0.0, (2 * L) ** 2 - max(fr[0] ** 2, fl[0] ** 2))))
    def _ik(f, w, sgn):
        d = min(2 * L * 0.999, _m.hypot(f[0], h))
        bend = 2 * _m.degrees(_m.acos(d / (2 * L)))
        phi = _m.degrees(_m.atan2(f[0], h))   # 발 쪽 방향 (앞 +)
        wp = -(phi + bend / 2)
        return (round(wp + bp, 1), ly, sgn * w[1], round(bend, 1))
    r = _ik(fr, rl, 1); l = _ik(fl, ll, -1)
    low = min(_leg_low(body, r, -1.9), _leg_low(body, l, 1.9))
    out = dict(body=body, head=(bp + look[0], body[1] + look[1], 0), rightLeg=r, leftLeg=l, bodyPos=(0, round(-low, 3), z))
    out.update(arms)
    return out


def _Wb(body):
    """몸 회전 (렌더러·playerAnimator 와 같음: Rz·Ry·Rx). 몸 기준 블록 좌표 → 세계 (x 오른쪽, -z 앞)"""
    import numpy as _np, math as _m
    p, y, r = (_m.radians(a) for a in body)
    X = _np.array([[1, 0, 0], [0, _m.cos(p), -_m.sin(p)], [0, _m.sin(p), _m.cos(p)]])
    Y = _np.array([[_m.cos(y), 0, _m.sin(y)], [0, 1, 0], [-_m.sin(y), 0, _m.cos(y)]])
    Z = _np.array([[_m.cos(r), -_m.sin(r), 0], [_m.sin(r), _m.cos(r), 0], [0, 0, 1]])
    return Z @ Y @ X


def _tip(pose, arm):
    """손 끝 세계 좌표 — 렌더러(index.html worldVerts)와 똑같은 계산 (팔 상자 바닥 가운데)"""
    import numpy as _np
    d = pose[arm]
    t = S.arm(d.u, d.v, d.bend, d.z) if isinstance(d, D) else d
    R = _Wb(t[:3]); B = _Wb((t[3] if len(t) > 3 else 0, 0, 0))
    sx = -1 if arm == "rightArm" else 1
    mid = _np.array([sx, 4.0, 0]); v = B @ (_np.array([sx, 10.0, 0]) - mid) + mid
    v = R @ v + _np.array([-5.0 if arm == "rightArm" else 5.0, 2.0, (t[5] if len(t) > 5 and t[5] is not None else 0)])
    w = _np.array([-v[0] / 16, -v[1] / 16 + 1.501, v[2] / 16])
    bp = pose.get("bodyPos", (0, 0, 0))
    return _Wb(pose["body"]) @ (w - [0, 0.7, 0]) + [0, 0.7, 0] + _np.array([bp[0], bp[1], -bp[2]])


def aimed(pose, arm="rightArm", xc=0.0, y=None):
    """주먹이 상대(정면 중심선 xc)를 향하게 팔을 세로축으로 돌려 겨눔 — 팔 모양(굽힘·뻗은 길이)은 그대로.
    게임 촬영·위에서 본 렌더로 찾은 문제: 몸을 40° 비틀면서 팔을 '몸 기준 앞'으로 뻗으면 주먹이 상대 옆 40° 허공으로 나감.
    권투에서 몸통 회전은 주먹에 체중을 '싣는' 것이지 주먹 방향을 바꾸는 게 아님 → 친 순간 주먹은 상대 중심에.
    y 를 주면 손 높이도 맞춤 (아래팔을 위아래로). 렌더러와 같은 계산(_tip)으로 재며 맞춤"""
    import numpy as _np, math as _m
    d = pose[arm]
    if not isinstance(d, D) or not hasattr(d, "_hand"): return pose
    W = _Wb(pose["body"])
    sh = _np.array(d._sh); u0 = _np.array(d._u); e0 = sh + 0.25 * u0
    f0 = _np.array(d._hand) - e0; f0 = f0 / _np.linalg.norm(f0)
    def build(phi, el):
        c, s = _m.cos(phi), _m.sin(phi)
        Ry = _np.array([[c, 0, -s], [0, 1, 0], [s, 0, c]])      # 앞(-z)을 오른쪽(+x)으로 phi
        nu = W.T @ (Ry @ (W @ u0)); wf = Ry @ (W @ f0)
        if el:   # 아래팔을 세계 기준 위아래로 el 만큼
            h = _m.hypot(wf[0], wf[2]); a = _m.atan2(wf[1], h) + el; a = max(-1.5, min(1.5, a))
            wf = _np.array([wf[0] / h * _m.cos(a), _m.sin(a), wf[2] / h * _m.cos(a)])
        nf = W.T @ wf
        return dict(pose, **{arm: HT(tuple(sh), tuple(nu), tuple(sh + 0.25 * nu + 0.375 * nf), d.z)})
    yt = _tip(pose, arm)[1] if y is None else y          # 높이는 그대로 (또는 y)
    def cost(ph, e):
        t = _tip(build(ph, e), arm); return (t[0] - xc) ** 2 + (t[1] - yt) ** 2
    # S.arm 이 0.1° 로 반올림하고 팔꿈치 면을 다시 고르므로 매끈하지 않음 → 격자로 찾고 좁혀감
    R = _m.radians
    best = min(((cost(R(ph), R(e)), ph, e) for ph in range(-90, 91, 6) for e in range(-60, 61, 6)))
    for st in (2, 0.5):
        _, p0, e0_ = best
        best = min([best] + [(cost(R(p0 + i * st), R(e0_ + j * st)), p0 + i * st, e0_ + j * st) for i in range(-3, 4) for j in range(-3, 4)])
    phi, el = R(best[1]), R(best[2])
    return build(phi, el)


def HW(arm, body, u, f, reach=0.42):
    """세계 방향으로 팔 자세: u = 위팔, f = 아래팔(= 성전·무기가 뻗는 쪽) — 몸을 숙이거나 비틀어도 무기가 그 방향을 향함
    (세계: x 오른쪽, y 위, -z 앞). 몸 기울기를 빼고 몸 기준으로 바꿔 HT 로"""
    import numpy as _np
    W = _Wb(body); uu = W.T @ _np.array(u, float); ff = W.T @ _np.array(f, float)
    uu /= _np.linalg.norm(uu); ff /= _np.linalg.norm(ff)
    sh = _np.array(SH_R if arm == "R" else SH_L)
    return HT(tuple(sh), tuple(uu), tuple(sh + 0.25 * uu + reach * ff))


def AIR(body=(0, 0, 0), rl=(-34, 22, 56), ll=(14, 20, 34), look=(0, 0), **arms):
    """공중 자세 (다리는 몸 기준, 땅에 안 붙임)"""
    out = dict(body=body, head=(body[0] + look[0], body[1] + look[1], 0), rightLeg=(rl[0], 0, rl[1], rl[2]), leftLeg=(ll[0], 0, -ll[1], ll[2]), bodyPos=(0, 0, 0))
    out.update(arms)
    return out


# ── 손 위치 모음 (몸 기준 블록) ──
R_HIP = HR((0.55, -0.65, 0.5), (0.27, 0.93, 0.02))          # 오른손 허리에 짚기
L_HIP = HL((-0.55, -0.65, 0.5), (-0.27, 0.93, 0.02))
L_LOOSE = HL((-0.15, -0.97, 0.12), (-0.37, 0.8, -0.12))      # 왼팔 힘 빼고 늘어뜨림
R_LOOSE = HR((0.15, -0.97, 0.12), (0.37, 0.8, -0.12))
VR_GUARD = HR((0.35, -0.55, -0.75), (0.16, 1.32, -0.42))      # 턱 앞 가드
VL_GUARD = HL((-0.35, -0.55, -0.75), (-0.16, 1.32, -0.42))
R_NECK_HI = HR((0.1, 0.78, -0.62), (0.1, 2.3, -0.5))     # 상대 목을 쥐어 머리 위로 (팔을 거의 곧게 위 앞으로)
R_NECK_HI2 = HR((0.1, 0.82, -0.57), (0.1, 2.34, -0.48))
L_BACK_LO = HL((-0.5, -0.6, 0.6), (-0.5, 1.0, 0.38))        # 팔을 뒤로 낮게 펼침
R_BACK_LO = HR((0.5, -0.6, 0.6), (0.5, 1.0, 0.38))
R_THRUST = HR((0.06, -0.12, -1), (0.12, 1.3, -0.6))          # 펼친 손끝을 곧게 앞으로
L_THRUST = HL((-0.06, -0.12, -1), (-0.12, 1.3, -0.6))
R_CHAMBER = HR((0.4, -0.65, 0.65), (0.28, 1.02, -0.18))      # 허리로 당김
L_CHAMBER = HL((-0.4, -0.65, 0.65), (-0.28, 1.02, -0.18))
R_TEMPLE = HR((0.85, 0.15, -0.5), (0.19, 1.76, -0.13))       # 관자놀이
L_TEMPLE = HL((-0.85, 0.15, -0.5), (-0.19, 1.76, -0.13))
R_CLAW_FRONT = HR((0.6, -0.45, -0.65), (0.42, 1.25, -0.45))  # 갈고리 손을 가슴 앞 바깥에
L_CLAW_FRONT = HL((-0.6, -0.45, -0.65), (-0.42, 1.3, -0.42))
R_UP_HIGH = HR((0.3, 0.95, -0.1), (0.3, 2.05, -0.15))        # 팔을 머리 위로
R_CHOP_UP = HR((0.6, 0.6, 0.5), (0.45, 1.85, 0.05))          # 수도: 손날을 오른어깨 위로
R_CHOP_DOWN = HR((-0.05, -0.3, -0.95), (-0.25, 0.95, -0.55))
L_BACKHAND_IN = HL((0.6, -0.2, -0.75), (0.3, 1.45, -0.3))    # 손등: 오른어깨 앞까지 감음
L_BACKHAND_OUT = HL((-0.6, 0.0, -0.8), (-0.75, 1.35, -0.4))
L_COLLAR = HL((-0.05, -0.1, -1), (-0.05, 1.45, -0.62))       # 멱살 잡기

# 다리 자세 (세계 기준 앞뒤 각, 벌림, 무릎)
STAND_RL, STAND_LL = (4, 4, 4), (-10, 3, 18)                 # 오른다리에 체중, 왼무릎을 살짝
FIGHT_RL, FIGHT_LL = (18, 8, 22), (-22, 8, 26)               # 낮춘 엇갈린 자세
LUNGE_RL, LUNGE_LL = (24, 8, 12), (-38, 8, 46)               # 왼발 내딛음
LUNGE_RL2, LUNGE_LL2 = (-38, 8, 46), (24, 8, 12)             # 오른발 내딛음
DEEP_RL, DEEP_LL = (32, 8, 10), (-50, 8, 66)                 # 깊게 내딛음
WIDE_RL, WIDE_LL = (8, 20, 34), (-8, 20, 34)                 # 넓게 벌려 주저앉음
KNEEL_RL, KNEEL_LL = (30, 22, 100), (-70, 22, 100)           # 한쪽 무릎

# ═════════ 달리기 공용 (모든 직업) ═════════
# 원리 (Epic Fight 기본 달리기 run.json 을 관절 위치로 풀어 잰 값 — 자료는 안 옮기고 원리만):
#   · 두 걸음에 약 10.7틱 (전력질주 5.6칸/초 기준). 우리는 10틱 고리로 만들고, 실제 이동 속도에 맞춰 재생 속도를 바꿈 (client/Anim, 발이 안 미끄러짐)
#   · 발을 디딜 때 허리가 내려앉고 (엉덩이 0.55칸) 공중에서 솟음 (0.70칸) — 한 걸음마다 크게 출렁임
#   · 상체는 디딜 때 30°, 공중에서 40°까지 앞으로 숙임. 고개는 들어 앞을 봄
#   · 공중에서 앞발은 엉덩이 앞 0.55칸까지 무릎을 들어 뻗고, 뒷발은 뒤로 0.53칸 (뒤꿈치가 올라감)
#   · 팔은 팔꿈치를 40~70° 굽힌 채 작게: 앞으로 48°, 뒤로 34° (몸 기준). 어깨선이 앞으로 가는 팔 쪽으로 20° 가까이 돎
#   · 무기를 든 팔은 옆으로 벌려 허리 뒤쪽 낮게, 거의 안 흔듦
def run_cycle(lean=16, thigh=(35, -42), knee=(18, 117), arm=(-8, 21), forearm=(-96, -34), arm_yaw=16, twist=4, weapon=False, n=12,
              bob=0.0, lean_osc=2, sway=0, leg_roll=4, head_k=0.85, arms=None, **_):
    """각도 기반 달리기. 원리 (YSM 모델팩 달리기 6종·TaCZ·Epic Fight 를 같은 렌더러에 올려 잰 공통점 — 값은 우리 곡선으로 새로 만듦):
    · 허벅지: 뒤 +35° → 앞 −42° 로 빠르게 차 올리고 (걸음의 3/8), 디딘 채 천천히 뒤로 밀어냄 (5/8). 뒤로도 충분히 뻗음
    · 무릎: 뒤에서 앞으로 넘어올 때 뒤꿈치를 엉덩이까지 차올림 (117°), 앞으로 뻗어 디딜 땐 거의 폄 (18°)
    · 팔: 위팔은 작게 (앞 −8° ~ 뒤 21°), 아래팔을 크게 펌프 — 팔이 앞일 때 주먹이 가슴까지 (96°), 뒤일 때 펴짐 (34°). 앞으로 갈 때 몸 안쪽으로 모임
    · 비틀림은 4°만. YSM 의 비틀림은 윗몸(UpBody)만 도는 값인데, 마크 몸통은 어깨~엉덩이가 한 덩어리라 그대로 옮기면
      엉덩이째 ±15° 씰룩이고 앞으로 든 다리가 옆으로 쓸려 보임 (게임 정면 영상으로 확인). 어깨가 도는 느낌은 팔 흔들기로만
    · 숙임 16°, 허리 출렁임은 발이 땅에 붙는 만큼만 (따로 안 줌)
    직업별 성격 (아래 인자):
    · bob = 두 발이 다 뜨는 순간(차고 나갈 때) 몸이 떠오르는 높이(블록) — 무겁게 쿵쿵 / 0 이면 미끄러지듯
    · lean_osc = 걸음마다 숙임이 출렁이는 양, sway = 디딘 발 쪽으로 몸이 기우는 각 (다리는 되돌려 발은 그대로)
    · head_k = 숙인 만큼 고개를 드는 비율 (1 = 시선 수평), arms(cc, side, p) = 팔을 통째로 바꿀 때 (cc +1 = 그 팔이 앞)"""
    import math as _m
    def sm(x): x = max(0.0, min(1.0, x)); return x * x * (3 - 2 * x)
    def th(p):
        p %= 1.0
        return thigh[0] + (thigh[1] - thigh[0]) * sm(p / 0.375) if p < 0.375 else thigh[1] + (thigh[0] - thigh[1]) * sm((p - 0.375) / 0.625)
    def kn(p):
        p %= 1.0
        d = min(abs(p - 0.1), abs(p - 1.1), abs(p + 0.9))
        return knee[0] + (knee[1] - knee[0]) * _m.exp(-(d / 0.16) ** 2)
    keys = []
    for t in range(n + 1):
        p = t / n
        c = _m.cos(2 * _m.pi * p)                     # +1 = 오른팔 앞·오른다리 뒤
        bp = -(lean + lean_osc * _m.cos(4 * _m.pi * p))
        yaw = round(twist * c, 1)
        roll = round(sway * _m.sin(2 * _m.pi * p), 1)    # 디딘 발 쪽으로 기욺 (렌더러 정면으로 확인)
        rl = (round(th(p) + bp, 1), -yaw, leg_roll - roll, round(kn(p), 1))
        ll = (round(th(p + 0.5) + bp, 1), -yaw, -leg_roll - roll, round(kn(p + 0.5), 1))
        body = (round(bp, 1), yaw, roll)
        low = min(_leg_low(body, rl, -1.9), _leg_low(body, ll, 1.9))
        hop = bob * max(0.0, _m.cos(4 * _m.pi * p)) ** 1.5    # p=0·0.5 = 뒷발이 차고 나가 두 발이 다 뜬 때
        def armv(cc, side):
            if arms: return arms(cc, side, p)
            pitch = (arm[0] + arm[1]) / 2 - (arm[1] - arm[0]) / 2 * cc
            bend = (forearm[0] + forearm[1]) / 2 + (forearm[0] - forearm[1]) / 2 * cc
            return (round(pitch, 1), round(side * arm_yaw * max(0.0, cc), 1), side * 6, round(bend, 1))
        ra = (round(18 - 6 * c, 1), 0, 26, -28) if weapon else armv(c, 1)
        la = armv(-c, -1)
        keys.append((t, LIN, dict(body=body, head=(round(bp + head_k * -bp, 1), -yaw, -roll), rightLeg=rl, leftLeg=ll,
                                  bodyPos=(0, round(-low + hop, 3), 0), rightArm=ra, leftArm=la)))
    return seq(keys)


def _r(*v): return tuple(round(x, 1) for x in v)

# 직업별 팔 (cc +1 = 그 팔이 앞, side +1 = 오른팔)
def ARMS_AL(cc, side, p):
    """연금술사: 맞붙기 직전 복서처럼 주먹을 가슴 앞에 모아 짧게 펌프. 오른팔(기계 의수)은 무거워 덜 흔들고 팔꿈치 고정"""
    if side > 0: return _r(-22 - 9 * cc, 8 * max(0, cc), 8, -100)
    return _r(-14 - 20 * cc, -14 * max(0, cc), -8, -92 - 22 * cc)
def ARMS_VM(cc, side, p):
    """뱀파이어: 팔을 뒤로 쭉 늘어뜨려 펼친 채 거의 안 흔듦 — 숙인 몸만 앞으로 미끄러지는 포식자 질주. 손끝은 살짝 갈고리"""
    return _r(32 - 4 * cc, 0, side * 20, -12 - 4 * cc)

# ── 대기: 키를 다 펴고 선 자세 — 오른손 허리, 왼팔 늘어뜨림, 오른다리에 체중, 턱을 살짝 듦 (참고: 대전 중 선 자세) ──
VM_STANCE = solved(G(body=(3, -14, 0), rl=STAND_RL, ll=STAND_LL, look=(-8, 2), rightArm=R_HIP, leftArm=L_LOOSE))
anim("stance_vm", 100, seq([(0, LIN, VM_STANCE),
                            (25, IO, dict(body=(4, -14, 0), leftArm=HL((-0.17, -0.97, 0.1), (-0.38, 0.81, -0.1)))),
                            (50, IO, dict(body=(3, -14, 0), head=(-7, -18, 4))),
                            (75, IO, dict(body=(4, -14, 0), head=(-6, -14, 2))),
                            (100, IO, VM_STANCE)]), loop=True, ret=0)
# 걷기: 다리·왼팔은 바닐라, 오른손만 허리. 상체를 살짝 젖히고 느긋하게
VM_WALK = dict(body=(5, -8, 0), head=(-3, -8, 0), rightArm=R_HIP)
anim("stance_vm_arms", 40, seq([(0, LIN, VM_WALK), (20, IO, dict(body=(6, -8, 0))), (40, IO, VM_WALK)]), loop=True, ret=0)

# 달리기 (참고: 아이즈 오브 헤븐 디오의 달리기 — 뒤에서 본 장면을 0.067초 간격으로 다시 떼어 봄. 앞선 판은 앞뒤를 거꾸로 읽어 팔을 앞으로 내민 좀비 같았음):
#   상체를 40° 앞으로 숙여 어깨·등이 보이고 고개는 숙인 채 앞을 봄, 두 팔은 몸 뒤 아래로 비스듬히 벌려(날개처럼) 거의 편 채 조금만 흔듦,
#   뒷발은 차고 나서 뒤꿈치를 엉덩이 쪽으로 높이 접어 올림, 앞 무릎을 끌어올려 성큼 내딛음. 20틱에 두 걸음씩, 걸음마다 살짝 뜸
RUN_LEG = [(0, (-42, 20)), (2, (-12, 24)), (4, (32, 10)), (5, (40, 60)), (6, (26, 128)), (8, (-46, 104)), (9, (-52, 46)), (10, (-42, 20))]   # (세계 앞뒤 각, 무릎) 6틱에 뒤꿈치를 높이 접음
def _run_leg(t):
    t %= 10
    for (t0, a), (t1, b) in zip(RUN_LEG, RUN_LEG[1:]):
        if t0 <= t <= t1:
            f = (t - t0) / (t1 - t0)
            return tuple(a[i] + (b[i] - a[i]) * f for i in range(2))
    return RUN_LEG[0][1]
_run = []
RUN_BP = -40
for t in range(0, 21):
    rw, lw = _run_leg(t), _run_leg(t + 5)
    sw = max(-1.0, min(1.0, -(rw[0] - lw[0]) / 90.0))   # 오른다리가 앞이면 +
    body = (RUN_BP, round(-8 * sw, 1), 0)
    rl = (round(rw[0] + RUN_BP, 1), round(5 * sw, 1), 4, round(rw[1], 1)); ll = (round(lw[0] + RUN_BP, 1), round(5 * sw, 1), -4, round(lw[1], 1))
    low = min(_leg_low(body, rl, -1.9), _leg_low(body, ll, 1.9))
    fly = 0.07 if t % 5 == 0 else 0.04 if t % 5 in (1, 4) else 0.0   # 걸음마다 살짝 뜸
    _run.append((t, LIN, dict(body=body, head=(RUN_BP - 6, round(8 * sw, 1), 0), rightLeg=rl, leftLeg=ll, bodyPos=(0, round(-low + fly, 3), 0),
                              rightArm=(round(8 + 8 * sw, 1), 0, 18, -10), leftArm=(round(8 - 8 * sw, 1), 0, -18, -10))))
anim("run_vm", 12, run_cycle(lean=24, thigh=(40, -52), knee=(14, 122), twist=0, lean_osc=0.5, head_k=1.0, arms=ARMS_VM), loop=True, ret=0)   # 숙이고 팔을 뒤로 펼친 질주 — 보폭 크고 출렁임 없음

# 가드: 상체를 젖힌 채 왼팔뚝을 얼굴 앞에 세워 받아냄, 오른손은 허리 높이에서 받아칠 준비
VM_GUARD = G(body=(4, -20, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(-6, 0), sink=0.02, leftArm=HL((0.25, -0.4, -0.88), (-0.05, 1.62, -0.32)),
             rightArm=HR((0.45, -0.7, 0.4), (0.28, 1.0, -0.32)))
guard_loop("guard_vm", VM_GUARD, dict(body=(5, -20, 0)))


def vstrike(end, frames, hold_to=None, settle=None):
    """원칙 ①: 대기 → (짧은 예비) → 판정 1틱 만에 → hold_to 까지 버팀 → settle(조금 풀린 자세) → end 에 대기"""
    fr = [(0, LIN, VM_STANCE)] + frames
    t_hit, _, hit = frames[-1]
    if hold_to: fr.append((hold_to, LIN, hit))
    if settle: fr.append(settle)
    fr.append((end, IO, VM_STANCE))
    return seq(fr)


# ── 평타 (참고: KUA! '갈비뼈 대여섯은 부러졌구나' 파생 — 0.17초 간격으로 떼어 봄). 판정 4틱 ──
#   뛰어들며 무릎 → 몸을 던지듯 기울여 오른팔을 크게 가로로 휘두름 → 반대로 왼팔을 바깥으로 후려침 → 두 갈고리 손으로 내려 할큄 →
#   막타: 무릎을 끌어올렸다가 몸을 젖히며 곧게 내지르는 앞차기(날려보냄)
def _hop(pose, dy, dz=None):
    bp = pose["bodyPos"]
    return dict(pose, bodyPos=(bp[0], round(bp[1] + dy, 3), bp[2] if dz is None else dz))
VM_KNEE = _hop(dict(G(body=(6, -12, 0), rl=(-6, 10, 18), ll=(-6, 10, 18), look=(-4, 0), leftArm=L_COLLAR, rightArm=R_CHAMBER), rightLeg=(-100, 0, 10, 106)), 0.12, 0.18)
anim("vm_1", 10, vstrike(10, [   # 뛰어들며 무릎: 왼손으로 멱살을 당기며 오른 무릎을 명치에
    (2, IO, G(body=(-12, -20, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(8, 4), sink=0.12, rightArm=R_CHAMBER, leftArm=L_COLLAR)),
    (4, EX, VM_KNEE),
], hold_to=6, settle=(8, IO, G(body=(2, -14, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(0, 0), sink=0.05, z=0.1, leftArm=L_COLLAR, rightArm=R_CHAMBER))))
anim("vm_2", 10, vstrike(10, [   # 오른팔 가로 휘두르기: 몸을 오른쪽으로 감았다가 앞으로 던지듯 기울이며 오른팔을 크게 가로질러 휘두름
    (2, IO, G(body=(0, -50, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(0, 10), sink=0.06, rightArm=HR((0.85, 0.0, 0.5), (0.7, 1.4, 0.45)), leftArm=VL_GUARD)),
    (4, EX, G(body=(-24, 40, 0), rl=DEEP_RL, ll=DEEP_LL, look=(10, -10), sink=0.12, z=0.22, rightArm=HR((-0.3, 0.05, -0.95), (-0.55, 1.35, -0.55)), leftArm=L_BACK_LO)),
], hold_to=6, settle=(8, IO, G(body=(-18, 32, 0), rl=DEEP_RL, ll=DEEP_LL, look=(8, -8), sink=0.1, z=0.16, rightArm=HR((-0.3, 0.05, -0.95), (-0.55, 1.35, -0.55)), leftArm=L_BACK_LO))))
anim("vm_3", 10, vstrike(10, [   # 왼팔 되받아치기: 왼손을 오른어깨 앞까지 감았다가 몸을 반대로 크게 틀며 바깥으로 후려침
    (2, IO, G(body=(-10, 34, 0), rl=DEEP_RL, ll=DEEP_LL, look=(6, -10), sink=0.1, z=0.12, leftArm=L_BACKHAND_IN, rightArm=R_CHAMBER)),
    (4, EX, G(body=(-22, -42, 0), rl=LUNGE_RL2, ll=LUNGE_LL2, look=(8, 12), sink=0.12, z=0.22, leftArm=HL((-0.85, 0.05, -0.55), (-0.9, 1.4, -0.3)), rightArm=R_CHAMBER)),
], hold_to=6, settle=(8, IO, G(body=(-16, -34, 0), rl=LUNGE_RL2, ll=LUNGE_LL2, look=(6, 10), sink=0.1, z=0.16, leftArm=HL((-0.85, 0.05, -0.55), (-0.9, 1.4, -0.3)), rightArm=VR_GUARD))))
anim("vm_4", 10, vstrike(10, [   # 두 갈고리 손 내려 할퀴기: 몸을 펴며 두 손을 머리 위로 들었다가 숙이며 가슴을 할퀴어 내림
    (2, IO, G(body=(10, 0, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(-12, 0), sink=0.02, rightArm=HR((0.5, 0.85, -0.2), (0.5, 2.0, -0.3)), leftArm=HL((-0.5, 0.85, -0.2), (-0.5, 2.0, -0.3)))),
    (4, EX, G(body=(-28, 4, 0), rl=WIDE_RL, ll=WIDE_LL, look=(14, 0), sink=0.16, z=0.15, rightArm=HR((0.2, -0.4, -0.9), (0.25, 0.85, -0.62)), leftArm=HL((-0.2, -0.4, -0.9), (-0.25, 0.85, -0.62)))),
], hold_to=6, settle=(8, IO, G(body=(-22, 4, 0), rl=WIDE_RL, ll=WIDE_LL, look=(10, 0), sink=0.14, z=0.12, rightArm=HR((0.25, -0.5, -0.83), (0.3, 0.8, -0.55)), leftArm=HL((-0.25, -0.5, -0.83), (-0.3, 0.8, -0.55))))))
VM_KICK_CH = dict(G(body=(8, -10, 0), rl=(-4, 8, 14), ll=(-4, 8, 14), look=(-6, 0), rightArm=HR((0.6, -0.6, 0.5), (0.65, 0.95, 0.3)), leftArm=VL_GUARD), rightLeg=(-87, 0, 6, 112))
VM_KICK = dict(G(body=(20, -6, 0), rl=(-8, 8, 16), ll=(-8, 8, 16), look=(-14, 0), z=0.1, rightArm=HR((0.65, -0.55, 0.52), (0.75, 0.95, 0.35)), leftArm=HL((-0.65, -0.55, 0.52), (-0.75, 0.95, 0.35))), rightLeg=(-78, 0, 6, 0))
anim("vm_5", 17, vstrike(17, [   # 막타 앞차기: 무릎을 가슴까지 끌어올렸다가(3) 몸을 젖히며 발바닥을 곧게 내질러 날려보냄(6)
    (3, IO, VM_KICK_CH),
    (6, EX, VM_KICK),
], hold_to=10, settle=(13, IO, dict(G(body=(12, -8, 0), rl=(-6, 8, 14), ll=(-6, 8, 14), look=(-8, 0), rightArm=HR((0.6, -0.6, 0.5), (0.65, 0.95, 0.3)), leftArm=VL_GUARD), rightLeg=(-60, 0, 6, 70)))))
anim("vm_rise", 11, vstrike(11, [   # 띄우기 (참고: '이 디오를 쓰러트릴 수 있겠느냐' — 손바닥을 대 얼리고 → 깊게 웅크렸다가 → 솟구치며 팔을 곧게 위로)
    (1, IO, G(body=(-6, 22, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(2, -6), sink=0.06, z=0.1, rightArm=HR((0.1, -0.2, -0.97), (0.12, 1.3, -0.62)), leftArm=VL_GUARD)),
    (2, IO, G(body=(-26, -30, 0), rl=WIDE_RL, ll=WIDE_LL, look=(16, 10), sink=0.24, rightArm=HR((0.4, -0.8, 0.45), (0.45, 0.7, 0.1)), leftArm=VL_GUARD)),
    (4, EX, _hop(G(body=(12, 20, 0), rl=(6, 6, 2), ll=(-24, 6, 8), look=(-30, -6), rightArm=HR((0.1, 0.98, -0.15), (0.12, 2.2, -0.2)), leftArm=L_BACK_LO), 0.22)),
], hold_to=7))
# 공중 평타: 벌린 다리 + 손톱 (오른손 가로 → 왼손 가로 → 두 손 엑스자로 내려 할큄)
VM_AIR0 = solved(AIR(body=(0, -12, 0), look=(0, 0), rightArm=R_CLAW_FRONT, leftArm=VL_GUARD))


def vma(t_hit, end, frames, hold=2):
    fr = [(0, LIN, VM_AIR0)] + frames
    hit = next((p for t, e, p in frames if t == t_hit), None)
    if hit and hold: fr.append((t_hit + hold, LIN, hit))
    fr.append((end, IO, VM_AIR0))
    return seq(fr)


anim("vm_a1", 10, vma(4, 10, [
    (2, IO, AIR(body=(0, -40, 0), look=(0, 10), rightArm=HR((0.8, 0.2, 0.55), (0.75, 1.5, 0.3)), leftArm=VL_GUARD)),
    (4, EX, AIR(body=(-10, 26, 0), rl=(-50, 20, 80), look=(4, -8), rightArm=HR((-0.2, -0.05, -0.97), (-0.45, 1.35, -0.45)), leftArm=VL_GUARD)),
]))
anim("vm_a2", 10, vma(4, 10, [
    (2, IO, AIR(body=(0, 28, 0), look=(0, -8), leftArm=HL((-0.8, 0.2, 0.55), (-0.75, 1.5, 0.3)), rightArm=VR_GUARD)),
    (4, EX, AIR(body=(-10, -30, 0), ll=(-40, 20, 70), look=(4, 10), leftArm=HL((0.2, -0.05, -0.97), (0.45, 1.35, -0.45)), rightArm=VR_GUARD)),
]))
anim("vm_a3", 10, vma(4, 10, [
    (2, IO, AIR(body=(18, 0, 0), look=(-6, 0), rightArm=HR((0.5, 0.85, 0.0), (0.45, 2.0, -0.2)), leftArm=HL((-0.5, 0.85, 0.0), (-0.45, 2.0, -0.2)))),
    (4, EX, AIR(body=(-24, 0, 0), rl=(10, 20, 40), ll=(20, 20, 30), look=(14, 0), rightArm=HR((-0.25, -0.35, -0.9), (-0.15, 0.85, -0.55)), leftArm=HL((0.25, -0.35, -0.9), (0.15, 0.85, -0.55)))),
]))
# 다운 슬램 (참고: 'URYYY!!' — 상대 머리를 움켜쥐고 몸을 웅크려 덮쳤다가 온몸으로 바닥에 처박음): 두 손을 머리 위 앞으로 뻗어 움켜쥐고
#   무릎을 당겨 웅크림(2) → 상체를 앞으로 고꾸라뜨리며 두 손으로 아래 앞을 내리꽂음(4) → 그대로 버팀
anim("vm_slam", 15, seq([(0, LIN, VM_AIR0),
     (2, OQ, AIR(body=(14, 0, 0), rl=(-72, 15, 112), ll=(-62, 15, 104), look=(-12, 0), rightArm=HR((0.2, 0.75, -0.62), (0.15, 1.95, -0.58)), leftArm=HL((-0.2, 0.75, -0.62), (-0.15, 1.95, -0.58)))),
     (4, EX, AIR(body=(-56, 0, 0), rl=(18, 15, 64), ll=(8, 15, 52), look=(32, 0), rightArm=HR((0.15, -0.2, -0.96), (0.13, 0.8, -0.76)), leftArm=HL((-0.15, -0.2, -0.96), (-0.13, 0.8, -0.76)))),
     (9, LIN, dict(body=(-52, 0, 0))),
     (15, IO, VM_STANCE)]))

# ── 잡아 들어 올리는 공용 자세 (무다 연타·흡혈 돌진, 참고: '무다무다'·'빈약하다' — 목을 쥐어 머리 위로, 왼팔은 뒤로 낮게) ──
VM_DASH = G(body=(-30, -4, 0), rl=(-40, 4, 30), ll=(30, 4, 40), look=(-10, 0), sink=0.1, rightArm=HR((0.3, -0.9, 0.2), (0.3, 0.88, 0.2)), leftArm=HL((-0.3, -0.9, 0.2), (-0.3, 0.88, 0.2)))
VM_RAM = G(body=(-26, -8, 0), rl=(30, 8, 20), ll=(-44, 8, 60), look=(-6, 4), sink=0.18, z=0.25,
           rightArm=HR((0.3, -0.5, -0.8), (0.15, 1.0, -0.62)), leftArm=HL((-0.3, -0.5, -0.8), (-0.15, 1.0, -0.62)))   # 어깨로 들이받음
VM_LIFT = G(body=(4, -6, 0), rl=(22, 12, 18), ll=(-30, 12, 40), look=(-20, 4), sink=0.08, z=0.1, rightArm=R_NECK_HI, leftArm=L_BACK_LO)
VM_LIFT2 = G(body=(7, -6, 0), rl=(22, 12, 18), ll=(-30, 12, 40), look=(-22, 4), sink=0.1, z=0.1, rightArm=R_NECK_HI2, leftArm=L_BACK_LO)
VM_SLAMDOWN = G(body=(-34, -6, 0), rl=(34, 10, 14), ll=(-48, 10, 70), look=(16, 4), sink=0.2, z=0.3,
                rightArm=HR((0.1, -0.5, -0.86), (0.1, 0.45, -0.6)), leftArm=L_BACK_LO)   # 땅에 내리꽂음


def lift_hold(t0, t1, every=3):
    """들어 올린 채 every 틱마다 들썩 (손가락을 꽂아 흡혈)"""
    out = []
    for k, t in enumerate(range(t0, t1 + 1, every)):
        out.append((t, EX if k % 2 else IO, VM_LIFT2 if k % 2 else VM_LIFT))
    return out


# 흡혈 돌진: 낮게 달려들어 들이받고 → 목을 쥐어 들어 올린 채 다섯 번 흡혈 → 옆으로 내던짐 (들이받기 6, 들기 9, 던짐 35)
anim("vm_lunge", 42, seq([(0, LIN, VM_STANCE), (3, OQ, VM_DASH), (6, EX, VM_RAM), (9, OQ, VM_LIFT)] + lift_hold(11, 30, 4)
     + [(33, IO, G(body=(10, 28, 0), rl=(22, 12, 18), ll=(-30, 12, 40), look=(-16, -10), sink=0.08, rightArm=HR((-0.3, 0.75, -0.6), (-0.4, 1.95, -0.25)), leftArm=L_BACK_LO)),
        (35, EX, G(body=(-6, -46, 0), rl=(30, 12, 18), ll=(-36, 12, 46), look=(4, 20), sink=0.12, rightArm=HR((0.8, 0.2, 0.55), (0.85, 1.2, 0.25)), leftArm=VL_GUARD)),
        (38, LIN, dict(body=(-4, -44, 0))),
        (42, IO, VM_STANCE)]))
# 내리꽂기 흡혈 (공중): 머리부터 고꾸라져 내리꽂히며 상대를 깔아뭉개고, 한쪽 무릎을 꿇은 채 손가락을 꽂아 흡혈
VM_PIN = G(body=(-30, -6, 0), rl=KNEEL_RL, ll=KNEEL_LL, look=(20, 4), sink=0.0, rightArm=HR((0.1, -0.7, -0.7), (0.1, 0.55, -0.62)), leftArm=HL((-0.4, -0.7, -0.55), (-0.3, 0.75, -0.5)))
anim("vm_dive", 32, seq([(0, LIN, VM_AIR0),
     (3, OQ, AIR(body=(-76, 0, 0), rl=(30, 14, 20), ll=(24, 14, 16), look=(30, 0), rightArm=HR((0.15, -0.3, -0.94), (0.2, 1.1, -0.6)), leftArm=HL((-0.15, -0.3, -0.94), (-0.2, 1.1, -0.6)))),
     (8, EX, VM_PIN),
     (14, IO, dict(body=(-26, -6, 0))), (19, EX, dict(body=(-32, -6, 0))), (24, IO, dict(body=(-26, -6, 0))),
     (32, IO, VM_STANCE)]))
# 손끝 찌르기 (평타 중): 허리로 당겼다가 손끝을 창처럼 쭉 (판정 3)
anim("vm_stab", 10, vstrike(10, [
    (1, IO, G(body=(2, -44, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(0, 8), sink=0.06, rightArm=R_CHAMBER, leftArm=HL((-0.1, -0.1, -1), (-0.1, 1.35, -0.6)))),
    (3, EX, G(body=(-12, 28, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(4, -6), sink=0.1, z=0.2, rightArm=R_THRUST, leftArm=L_BACK_LO)),
], hold_to=6, settle=(8, IO, G(body=(-8, 20, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(2, -4), sink=0.08, z=0.12, rightArm=R_THRUST, leftArm=VL_GUARD))))

# 기화냉동법 (참고: 낮게 파고들어 오른손바닥을 대면 상대가 하얗게 얼어 떠오름 → 손을 들어 올렸다가 내던짐) 판정 4, 들어올림 8~18, 던짐 21
anim("vm_freeze", 32, seq([(0, LIN, VM_STANCE),
     (2, IO, G(body=(-4, -36, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(2, 6), sink=0.1, rightArm=R_CHAMBER, leftArm=VL_GUARD)),
     (4, EX, G(body=(-20, 22, 0), rl=DEEP_RL, ll=DEEP_LL, look=(10, -4), sink=0.18, z=0.3, rightArm=HR((0.1, -0.35, -0.93), (0.1, 1.05, -0.62)), leftArm=L_BACK_LO)),
     (8, IO, G(body=(-12, 18, 0), rl=DEEP_RL, ll=DEEP_LL, look=(4, -4), sink=0.16, z=0.26, rightArm=HR((0.1, -0.15, -0.98), (0.1, 1.25, -0.62)), leftArm=L_BACK_LO)),
     (14, IO, G(body=(12, 10, 0), rl=(20, 14, 20), ll=(-26, 14, 36), look=(-26, -2), sink=0.06, z=0.12, rightArm=HR((0.12, 0.6, -0.8), (0.12, 2.05, -0.45)), leftArm=L_BACK_LO)),
     (18, LIN, dict(body=(14, 10, 0))),
     (21, EX, G(body=(-10, -30, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(6, 12), sink=0.1, z=0.15, rightArm=HR((0.5, -0.2, -0.85), (0.6, 1.0, -0.4)), leftArm=VL_GUARD)),
     (25, LIN, dict(body=(-8, -30, 0))),
     (32, IO, VM_STANCE)]))
# 얼음 손톱 (평타 중): 오른손을 왼어깨 위로 감았다가 손등 쪽으로 사선 할퀴기
anim("vm_iceclaw", 12, vstrike(12, [
    (2, IO, G(body=(0, 28, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(0, -8), sink=0.06, rightArm=HR((-0.4, 0.55, -0.7), (-0.35, 1.8, -0.2)), leftArm=VL_GUARD)),
    (4, EX, G(body=(-10, -36, 0), rl=LUNGE_RL2, ll=LUNGE_LL2, look=(4, 10), sink=0.1, z=0.15, rightArm=HR((0.6, -0.4, -0.7), (0.62, 0.95, -0.35)), leftArm=VL_GUARD)),
], hold_to=6, settle=(9, IO, G(body=(-6, -26, 0), rl=LUNGE_RL2, ll=LUNGE_LL2, look=(2, 8), sink=0.08, z=0.1, rightArm=HR((0.6, -0.4, -0.7), (0.62, 0.95, -0.35)), leftArm=VL_GUARD))))
# 얼려 내리꽂기 (공중): 두 손으로 붙잡아 얼린 뒤 머리 위로 들었다가 내리꽂음
anim("vm_icedrop", 18, seq([(0, LIN, VM_AIR0),
     (2, OQ, AIR(body=(-10, 0, 0), look=(6, 0), rightArm=HR((0.1, 0.0, -1), (0.12, 1.5, -0.6)), leftArm=HL((-0.1, 0.0, -1), (-0.12, 1.5, -0.6)))),
     (6, IO, AIR(body=(22, 0, 0), look=(-20, 0), rightArm=HR((0.25, 0.95, 0.1), (0.15, 2.05, 0.05)), leftArm=HL((-0.25, 0.95, 0.1), (-0.15, 2.05, 0.05)))),
     (8, EX, AIR(body=(-56, 0, 0), rl=(30, 20, 40), ll=(20, 20, 30), look=(24, 0), rightArm=HR((0.15, -0.4, -0.9), (0.12, 0.85, -0.55)), leftArm=HL((-0.15, -0.4, -0.9), (-0.12, 0.85, -0.55)))),
     (12, LIN, dict(body=(-52, 0, 0))),
     (18, IO, VM_STANCE)]))

# 냉동 반격 (참고: '순식간에 얼린 것이다'): 상체를 젖힌 채 오른손바닥을 앞으로 내밀고 1.5초 기다림
VM_COUNTER = G(body=(8, -16, 0), rl=STAND_RL, ll=STAND_LL, look=(-8, 0), rightArm=HR((0.12, -0.2, -0.97), (0.14, 1.42, -0.6)), leftArm=L_HIP)
anim("vm_counter", 32, seq([(0, LIN, VM_STANCE), (3, OQ, VM_COUNTER), (16, IO, dict(body=(10, -16, 0))), (30, IO, dict(body=(8, -16, 0))), (32, IO, VM_STANCE)]))
anim("vm_counter_hit", 22, seq([(0, LIN, VM_COUNTER),
     (2, EX, G(body=(-12, 24, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(6, -4), sink=0.1, z=0.25, rightArm=R_THRUST, leftArm=L_BACK_LO)),
     (10, LIN, dict(body=(-10, 24, 0))),
     (14, IO, VM_COUNTER),
     (22, IO, VM_STANCE)]))

# 괴력 연격 (참고: KUA! — 짧게 뛰어들며 무릎). 맞으면 1.5초 동안 기술 카드가 선택지 넷으로 바뀌고(ABA 식) 1~4 로 고름
#   무릎 5 → 10~34 갈고리 손을 펼친 채 고르기를 기다림 (살짝 숨 쉼) → 40 대기
VM_KUA = dict(G(body=(8, -16, 0), rl=(0, 0, 0), ll=(-6, 10, 18), look=(-4, 0), leftArm=L_COLLAR, rightArm=R_CHAMBER), rightLeg=(-100, 0, 10, 106))
VM_KUA_WAIT = G(body=(4, -16, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(-4, 0), sink=0.06, rightArm=R_CLAW_FRONT, leftArm=L_CLAW_FRONT)   # 파생 대기
VM_KUA_WAIT2 = G(body=(6, -16, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(-6, 0), sink=0.06, rightArm=R_CLAW_FRONT, leftArm=L_CLAW_FRONT)
anim("vm_kua", 40, seq([(0, LIN, VM_STANCE),
     (2, IO, G(body=(-12, -18, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(8, 0), sink=0.12, rightArm=R_CHAMBER, leftArm=L_CHAMBER)),
     (5, EX, VM_KUA), (8, LIN, dict(body=(6, -16, 0))),
     (11, IO, VM_KUA_WAIT), (20, IO, VM_KUA_WAIT2), (28, IO, VM_KUA_WAIT), (34, LIN, VM_KUA_WAIT),
     (40, IO, VM_STANCE)]))
# ④ 목 물어 흡혈: 목을 움켜쥐고(3) 들어 올려(6) 세 번 손가락을 꽂아 빨아들임(9·13·17) → 옆으로 내던짐(22)
anim("vm_kua_d", 28, seq([(0, LIN, VM_KUA_WAIT),
     (3, EX, G(body=(-8, -8, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(2, 2), sink=0.08, z=0.15, rightArm=HR((0.1, 0.0, -1), (0.1, 1.5, -0.62)), leftArm=L_BACK_LO)),
     (6, OQ, VM_LIFT)] + lift_hold(9, 17, 4)
     + [(20, IO, G(body=(8, 20, 0), rl=(22, 12, 18), ll=(-30, 12, 40), look=(-16, -10), sink=0.08, rightArm=HR((0.0, 0.85, -0.5), (-0.1, 2.0, -0.35)), leftArm=L_BACK_LO)),
        (22, EX, G(body=(-6, -40, 0), rl=(30, 12, 18), ll=(-36, 12, 46), look=(4, 20), sink=0.12, rightArm=HR((0.75, 0.1, -0.65), (0.85, 1.25, -0.2)), leftArm=VL_GUARD)),
        (28, IO, VM_STANCE)]))
anim("vm_kua_l", 18, seq([(0, LIN, VM_KUA_WAIT),   # 약: 수도(3) → 손등(8)
     (2, IO, G(body=(2, -42, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(0, 6), sink=0.05, rightArm=R_CHOP_UP, leftArm=VL_GUARD)),
     (3, EX, G(body=(-12, 20, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(4, -4), sink=0.08, z=0.15, rightArm=R_CHOP_DOWN, leftArm=VL_GUARD)),
     (6, IO, G(body=(0, 26, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(0, -8), sink=0.06, z=0.1, leftArm=L_BACKHAND_IN, rightArm=VR_GUARD)),
     (8, EX, G(body=(-12, -36, 0), rl=LUNGE_RL2, ll=LUNGE_LL2, look=(4, 10), sink=0.1, z=0.22, leftArm=L_BACKHAND_OUT, rightArm=VR_GUARD)),
     (12, LIN, dict(body=(-10, -32, 0))), (18, IO, VM_STANCE)]))
anim("vm_kua_m", 24, seq([(0, LIN, VM_KUA_WAIT),   # 중: 무릎(3) → 얼리는 손바닥(9) → 올려치기(14)
     (3, EX, VM_KUA),
     (7, IO, G(body=(-4, -30, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(2, 4), sink=0.08, rightArm=R_CHAMBER, leftArm=L_CHAMBER)),
     (9, EX, G(body=(-14, -36, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(6, 8), sink=0.1, z=0.15, leftArm=HL((-0.1, -0.1, -1), (-0.1, 1.4, -0.62)), rightArm=R_CHAMBER)),
     (12, IO, G(body=(-18, -10, 0), rl=WIDE_RL, ll=WIDE_LL, look=(10, 2), sink=0.12, rightArm=HR((0.3, -0.85, 0.4), (0.38, 0.75, -0.25)), leftArm=VL_GUARD)),
     (14, EX, G(body=(14, 8, 0), rl=(8, 6, 4), ll=(-18, 6, 10), look=(-26, -2), rightArm=R_UP_HIGH, leftArm=L_BACK_LO)),
     (18, LIN, dict(body=(16, 8, 0))), (24, IO, VM_STANCE)]))
anim("vm_kua_h", 28, seq([(0, LIN, VM_KUA_WAIT),   # 강: 머리를 움켜쥐고(3) 들어 올렸다가(8~12) 땅에 내리꽂음(14)
     (3, EX, G(body=(-6, -10, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(2, 2), sink=0.08, z=0.15, rightArm=HR((0.1, 0.0, -1), (0.1, 1.55, -0.62)), leftArm=L_BACK_LO)),
     (8, IO, G(body=(20, -6, 0), rl=(22, 12, 18), ll=(-30, 12, 40), look=(-30, 2), sink=0.06, z=0.1, rightArm=HR((0.25, 0.9, -0.35), (0.2, 2.1, -0.15)), leftArm=L_BACK_LO)),
     (12, LIN, dict(body=(22, -6, 0))),
     (14, EX, VM_SLAMDOWN),
     (20, LIN, dict(body=(-30, -6, 0))), (28, IO, VM_STANCE)]))

# 재생: 상처 난 가슴에 오른손을 대고 고개를 젖힘
anim("vm_regen", 20, seq([(0, LIN, VM_STANCE),
     (5, IO, G(body=(12, -8, 0), rl=STAND_RL, ll=STAND_LL, look=(-30, 0), rightArm=HR((0.3, -0.75, -0.55), (-0.08, 1.22, -0.2)), leftArm=L_LOOSE)),
     (14, LIN, dict(body=(14, -8, 0))),
     (20, IO, VM_STANCE)]))
# 피의 하인: 손바닥을 위로 펼친 오른손을 천천히 들어 올리며 '일어나라' (상체를 젖히고 내려다봄)
anim("vm_thrall", 24, seq([(0, LIN, VM_STANCE),
     (5, IO, G(body=(6, 10, 0), rl=STAND_RL, ll=STAND_LL, look=(-6, -4), rightArm=HR((0.3, -0.6, -0.75), (0.32, 1.1, -0.6)), leftArm=L_HIP)),
     (12, IO, G(body=(10, 10, 0), rl=STAND_RL, ll=STAND_LL, look=(-14, -4), rightArm=HR((0.3, -0.1, -0.95), (0.35, 1.6, -0.55)), leftArm=L_HIP)),
     (18, LIN, dict(body=(11, 10, 0))),
     (24, IO, VM_STANCE)]))
# 육아 지배: 오른손을 이마에 댔다가(육아를 떼어 냄) 두 손가락으로 상대를 향해 튕겨 날림 (7)
anim("vm_budshot", 18, seq([(0, LIN, VM_STANCE),
     (3, IO, G(body=(4, -10, 0), rl=STAND_RL, ll=STAND_LL, look=(6, 0), rightArm=HR((0.6, 0.05, -0.8), (0.05, 1.82, -0.22)), leftArm=L_LOOSE)),
     (7, EX, G(body=(-6, 20, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(0, -8), sink=0.06, z=0.12, rightArm=HR((0.05, 0.1, -1), (0.08, 1.48, -0.62)), leftArm=L_LOOSE)),
     (12, LIN, dict(body=(-4, 20, 0))),
     (18, IO, VM_STANCE)]))

# 혈안 광선 (참고: 공열안자경 · 아이즈 오브 헤븐 눈빛 광선 — 프레임을 0.17초 간격으로 떼어 봄)
#   0~2 몸을 틀며 낮춤, 오른 갈고리 손을 앞 아래로 · 4 손을 얼굴 옆으로 올리고 고개를 숙임(모음) · 7 고개를 확 들어 노려봄 ·
#   8 두 팔을 머리 위 양옆으로 활짝 · 9 확 웅크리며 두 팔을 아래로 벌림 · 10 발사: 깊게 내딛고 상체를 낮게 숙여 고개만 들고 두 팔을 뒤로 뿌림 →
#   20까지 낮게 버팀 → 26 대기. (서버: 4~10 모음, 10 발사)
R_FACE_CLAW = HR((0.75, -0.2, -0.65), (0.22, 1.72, -0.3))
VM_BEAM_TURN = G(body=(-8, 34, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(6, -20), sink=0.1, rightArm=HR((0.55, -0.6, -0.6), (0.55, 0.92, -0.5)), leftArm=VL_GUARD)
VM_BEAM_CHARGE = G(body=(-4, 22, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(30, -18), sink=0.08, rightArm=R_FACE_CLAW, leftArm=L_CHAMBER)
VM_BEAM_GLARE = G(body=(-2, 16, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(-6, -14), sink=0.08, rightArm=R_FACE_CLAW, leftArm=L_CHAMBER)
VM_BEAM_SPREAD = G(body=(10, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-8, 0), sink=0.04, rightArm=HR((0.8, 0.55, 0.1), (0.7, 2.0, 0.0)), leftArm=HL((-0.8, 0.55, 0.1), (-0.7, 2.0, 0.0)))
VM_BEAM_CROUCH = G(body=(-26, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(14, 0), sink=0.2, rightArm=HR((0.75, -0.6, 0.2), (0.8, 0.8, 0.0)), leftArm=HL((-0.75, -0.6, 0.2), (-0.8, 0.8, 0.0)))
VM_BEAM_FIRE = G(body=(-42, -4, 0), rl=(36, 8, 6), ll=(-54, 8, 74), look=(-4, 0), sink=0.16, z=0.25, rightArm=HR((0.45, -0.45, 0.77), (0.55, 1.05, 0.62)), leftArm=HL((-0.45, -0.45, 0.77), (-0.55, 1.05, 0.62)))
anim("vm_beam", 26, seq([(0, LIN, VM_STANCE), (2, IO, VM_BEAM_TURN), (4, IO, VM_BEAM_CHARGE), (6, LIN, dict(body=(-5, 22, 0))),
                         (7, EX, VM_BEAM_GLARE), (8, EX, VM_BEAM_SPREAD), (9, EX, VM_BEAM_CROUCH),
                         (10, EX, VM_BEAM_FIRE), (14, LIN, dict(body=(-40, -4, 0))), (20, LIN, dict(body=(-38, -4, 0))), (26, IO, VM_STANCE)]))
# 공중: 고개를 젖혔다가(3, 모음) 확 숙이며 아래를 내려다보고 두 팔을 뒤로 뿌리며 쏨(8)
VM_BEAM_AIR = AIR(body=(-44, -6, 0), look=(40, 0), rightArm=HR((0.45, -0.45, 0.77), (0.55, 1.05, 0.62)), leftArm=HL((-0.45, -0.45, 0.77), (-0.55, 1.05, 0.62)))
anim("vm_beam_air", 24, seq([(0, LIN, VM_AIR0), (3, IO, AIR(body=(12, -6, 0), look=(-30, 0), rightArm=R_FACE_CLAW, leftArm=L_CHAMBER)),
                             (6, LIN, dict(body=(14, -6, 0))),
                             (8, EX, VM_BEAM_AIR), (18, LIN, dict(body=(-42, -6, 0))), (24, IO, VM_STANCE)]))
anim("vm_beam_quick", 11, vstrike(11, [   # 단발 (평타 중): 오른손을 관자놀이에 대며 고개를 앞으로 확 내밀어 쏨 (4)
    (2, IO, G(body=(2, -14, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(18, 0), sink=0.04, rightArm=R_TEMPLE, leftArm=VL_GUARD)),
    (4, EX, G(body=(-10, -12, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(2, 0), sink=0.08, z=0.12, rightArm=R_TEMPLE, leftArm=L_BACK_LO)),
], hold_to=7))

# 무다 연타: 낮게 달려들어(1~3) 어깨로 들이받아 띄우고(4) → 목을 쥐어 머리 위로(7) → 3틱마다 손가락을 꽂음(9~30) → 머리 위로 휘둘러(36) 땅에 내리꽂음(39)
anim("vm_muda", 50, seq([(0, LIN, VM_STANCE), (2, OQ, VM_DASH), (4, EX, VM_RAM), (7, OQ, VM_LIFT)] + lift_hold(9, 32, 3)
     + [(36, IO, G(body=(24, -4, 0), rl=(22, 12, 18), ll=(-30, 12, 40), look=(-34, 0), sink=0.04, z=0.1, rightArm=HR((0.2, 0.9, 0.38), (0.15, 2.1, 0.25)), leftArm=L_BACK_LO)),
        (39, EX, VM_SLAMDOWN),
        (44, LIN, dict(body=(-30, -6, 0))),
        (50, IO, VM_STANCE)]))

# ── 각성 '혈광 해방' (116틱 = 자료 영상 첫 등장 장면 5.8초, 0.29초 간격으로 떼어 봄. 구도는 컷신 vm_awaken) ──
#   0~17 만화 칸 속 전신: 등을 반쯤 돌린 채 서 있다가 어깨 너머로 천천히 고개를 돌림 →
#   18~33 얼굴 옆 클로즈업: 고개를 뒤로 젖히고 외침 ("해는 저물었다. 네놈의 생명도 저물 때다!") →
#   34~39 오른손으로 가슴을 쓸어내림 → 40~112 발밑에서 올려다보는 구도: 키를 다 펴고 상체를 조금 앞으로 숙여 내려다봄,
#   두 팔은 힘을 빼고 몸에서 조금 떨어뜨려 늘어뜨린 채 손가락을 벌림, 고개를 비스듬히 기울임 (아주 천천히 숨 쉬듯)
VM_AW_BACK = dict(G(body=(4, -8, 0), rl=STAND_RL, ll=STAND_LL, look=(-4, 0), rightArm=R_LOOSE, leftArm=L_LOOSE))
VM_AW_TURN = dict(VM_AW_BACK); VM_AW_TURN["head"] = (VM_AW_BACK["head"][0] - 4, VM_AW_BACK["head"][1] - 55, 0)   # 오른어깨 너머로 (뒤쪽 카메라를) 돌아봄
VM_AW_ROAR = G(body=(16, -6, 0), rl=(6, 9, 8), ll=(-6, 9, 8), look=(-58, 0), rightArm=HR((0.35, -0.9, 0.2), (0.55, 0.74, 0.1)), leftArm=HL((-0.35, -0.9, 0.2), (-0.55, 0.74, 0.1)))
VM_AW_HANG = dict(G(body=(-8, 0, 0), rl=(4, 9, 4), ll=(-6, 9, 8), look=(24, 0), rightArm=HR((0.45, -0.88, 0.08), (0.66, 0.74, -0.08)), leftArm=HL((-0.45, -0.88, 0.08), (-0.66, 0.74, -0.08))))
VM_AW_HANG["head"] = (VM_AW_HANG["head"][0], 6, -12)
VM_AW_HANG2 = dict(VM_AW_HANG); VM_AW_HANG2["body"] = (-9, 0, 0); VM_AW_HANG2["head"] = (VM_AW_HANG["head"][0] - 1, 6, -13)
anim("vm_awaken", 116, seq([(0, LIN, VM_STANCE),
     (3, IO, VM_AW_BACK),
     (10, IO, VM_AW_TURN),
     (17, LIN, VM_AW_TURN),
     (20, EX, VM_AW_ROAR),
     (33, LIN, dict(body=(18, -6, 0))),
     (36, IO, G(body=(6, -4, 0), rl=STAND_RL, ll=STAND_LL, look=(6, 0), rightArm=HR((0.0, -0.3, -0.95), (-0.28, 1.5, -0.3)), leftArm=L_LOOSE)),
     (39, IO, G(body=(0, -2, 0), rl=STAND_RL, ll=STAND_LL, look=(14, 0), rightArm=HR((0.2, -0.85, -0.45), (-0.2, 0.98, -0.25)), leftArm=L_LOOSE)),
     (43, IO, VM_AW_HANG),
     (70, IO, VM_AW_HANG2),
     (96, IO, VM_AW_HANG),
     (110, LIN, VM_AW_HANG),
     (116, IO, VM_STANCE)]))

# ── 각성기 '피의 만찬' (290틱 ≈ 자료 영상 1부 디오 GHA 14.5초, 0.4초 간격으로 떼어 봄. 대사는 우리 것) ──
#   0 기운을 터뜨리며 웅크림 → 6~20 씩 웃는 얼굴 → 22~34 손을 뒤로 당겼다가 카메라 쪽으로 손끝을 내지름 → 37~44 몸을 눕혀 낮게 날아듦 →
#   46 손끝을 가슴에 꽂아 얼림 → 52 꽂은 손으로 들어 올림 → 60~85 웅크려 올려다보며 씩 웃음 ("조금이라도 내게 이길 줄 알았더냐! 머저리!") →
#   88 폭발하듯 위로 한 방 → 96·100·104 번갈아 올려침 → 110~132 고개를 젖히고 웃음 ("빈약하다 빈약해...") →
#   136~166 떠 있는 얼음 덩어리를 두 손으로 번갈아 3틱마다 위로 꽂음(11번) → 168 두 손 모아 한 방 → 173 뛰어오르며 올려침 → 182 착지 →
#   190~228 웅크린 채 올려다보며 씩 웃음 ("죽음의 망각을 맞이해라!") → 230 손을 당겼다가 236 손끝을 내지르고 →
#   244 떨어져 내려오는 덩어리를 손끝으로 곧게 위로 찔러 250 산산조각 → 258 팔을 든 채 섬 → 274 두 팔을 펴고 웃음 → 290
L_UP_HIGH = HL((-0.3, 0.95, -0.1), (-0.3, 2.05, -0.15))
R_UPTHRUST = HR((0.1, 0.72, -0.69), (0.14, 2.1, -0.46))
L_UPTHRUST = HL((-0.1, 0.72, -0.69), (-0.14, 2.1, -0.46))
R_COCK = HR((0.5, -0.75, 0.2), (0.24, 1.3, -0.32))      # 연타 사이: 팔꿈치를 뒤로 당겨 손끝을 가슴 옆에
L_COCK = HL((-0.5, -0.75, 0.2), (-0.24, 1.3, -0.32))
R_LOW_CLAW = HR((0.5, -0.8, -0.3), (0.45, 0.78, -0.45))
L_LOW_CLAW = HL((-0.5, -0.8, -0.3), (-0.45, 0.78, -0.45))
U_HUNCH = G(body=(-22, -10, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-26, 6), sink=0.22, rightArm=R_LOW_CLAW, leftArm=L_LOW_CLAW)
U_GRIN = G(body=(-8, -10, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-34, -6), sink=0.2, rightArm=R_CLAW_FRONT, leftArm=L_CLAW_FRONT)
U_LAUGH = G(body=(16, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-46, 0), sink=0.06, rightArm=HR((0.6, -0.7, 0.2), (0.72, 0.95, -0.05)), leftArm=HL((-0.6, -0.7, 0.2), (-0.72, 0.95, -0.05)))
U_UPR = G(body=(2, 28, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-42, -12), sink=0.14, rightArm=R_UPTHRUST, leftArm=L_COCK)
U_UPL = G(body=(2, -28, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-42, 12), sink=0.14, leftArm=L_UPTHRUST, rightArm=R_COCK)
_ult = [(0, LIN, VM_STANCE),
        (3, EX, G(body=(-12, -10, 0), rl=WIDE_RL, ll=WIDE_LL, look=(12, 0), sink=0.12, rightArm=R_LOW_CLAW, leftArm=L_LOW_CLAW)),
        (8, IO, G(body=(-16, -14, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(-12, 6), sink=0.1, rightArm=R_COCK, leftArm=L_COCK)),
        (19, LIN, G(body=(-17, -14, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(-13, 6), sink=0.1, rightArm=R_COCK, leftArm=L_COCK)),
        (23, IO, G(body=(-4, -34, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(0, 10), sink=0.1, rightArm=R_CHAMBER, leftArm=HL((-0.1, -0.1, -1), (-0.1, 1.35, -0.6)))),
        (26, EX, G(body=(-20, 26, 0), rl=DEEP_RL, ll=DEEP_LL, look=(6, -8), sink=0.14, z=0.2, rightArm=R_THRUST, leftArm=L_BACK_LO)),
        (34, LIN, G(body=(-18, 24, 0), rl=DEEP_RL, ll=DEEP_LL, look=(5, -8), sink=0.14, z=0.2, rightArm=R_THRUST, leftArm=L_BACK_LO)),
        (37, OQ, AIR(body=(-64, 0, 0), rl=(34, 8, 16), ll=(52, 8, 30), look=(46, 0), rightArm=HR((0.1, 0.12, -0.99), (0.12, 1.55, -0.62)), leftArm=L_BACK_LO)),
        (44, LIN, dict(body=(-60, 0, 0))),
        (46, EX, G(body=(-22, 24, 0), rl=DEEP_RL, ll=DEEP_LL, look=(-8, -8), sink=0.14, z=0.25, rightArm=HR((0.1, 0.3, -0.95), (0.12, 1.7, -0.58)), leftArm=L_BACK_LO)),
        (52, IO, G(body=(-14, 8, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-30, -4), sink=0.2, rightArm=R_UPTHRUST, leftArm=L_CHAMBER)),
        (60, IO, U_HUNCH),
        (72, IO, dict(body=(-20, -10, 0))),
        (84, IO, dict(body=(-22, -10, 0))),
        (86, IO, G(body=(-10, -22, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-20, 8), sink=0.2, rightArm=R_COCK, leftArm=L_COCK)),
        (88, EX, G(body=(0, 26, 0), rl=DEEP_RL, ll=DEEP_LL, look=(-40, -6), sink=0.1, z=0.1, rightArm=R_UPTHRUST, leftArm=L_COCK)),
        (93, LIN, dict(body=(0, 22, 0))),
        (96, EX, U_UPL), (100, EX, U_UPR), (104, EX, U_UPL),
        (110, IO, U_LAUGH),
        (120, IO, dict(body=(18, 0, 0))),
        (131, IO, dict(body=(16, 0, 0))),
        (134, IO, G(body=(-6, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-36, 0), sink=0.18, rightArm=R_COCK, leftArm=L_COCK))]
for i in range(11):
    t = 136 + i * 3
    pose = U_UPR if i % 2 == 0 else U_UPL
    _ult.append((t, EX, pose))
_ult += [(168, EX, G(body=(14, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-46, 0), sink=0.08, rightArm=HR((0.12, 0.97, -0.2), (0.06, 2.2, -0.3)), leftArm=HL((-0.12, 0.97, -0.2), (-0.06, 2.2, -0.3)))),
         (171, IO, G(body=(-24, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(10, 0), sink=0.22, rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
         (173, OQ, AIR(body=(10, 12, 0), rl=(-62, 18, 92), ll=(8, 12, 24), look=(-44, -6), rightArm=R_UP_HIGH, leftArm=L_BACK_LO)),
         (178, LIN, dict(body=(12, 12, 0))),
         (182, EX, G(body=(-10, -6, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-28, 0), sink=0.2, rightArm=R_CLAW_FRONT, leftArm=L_CLAW_FRONT)),
         (190, IO, U_GRIN),
         (210, IO, dict(body=(-9, -10, 0))),
         (227, IO, dict(body=(-8, -10, 0))),
         (231, IO, G(body=(-6, -26, 0), rl=DEEP_RL, ll=DEEP_LL, look=(-30, 8), sink=0.12, rightArm=R_COCK, leftArm=L_CHAMBER)),
         (236, EX, G(body=(-10, 20, 0), rl=DEEP_RL, ll=DEEP_LL, look=(-24, -6), sink=0.12, z=0.1, rightArm=HR((0.05, 0.5, -0.86), (0.08, 2.0, -0.6)), leftArm=L_BACK_LO)),
         (241, LIN, dict(body=(-9, 20, 0))),
         (244, EX, G(body=(-2, 22, 0), rl=DEEP_RL, ll=DEEP_LL, look=(-42, -4), sink=0.12, z=0.15, rightArm=HR((0.05, 0.96, -0.28), (0.08, 2.25, -0.25)), leftArm=L_BACK_LO)),
         (252, LIN, dict(body=(0, 22, 0))),
         (258, IO, G(body=(6, 10, 0), rl=STAND_RL, ll=STAND_LL, look=(-36, 0), rightArm=HR((0.2, 0.97, -0.1), (0.25, 2.05, -0.15)), leftArm=L_LOOSE)),
         (268, LIN, dict(body=(7, 10, 0))),
         (274, IO, G(body=(16, 0, 0), rl=(8, 14, 12), ll=(-8, 14, 12), look=(-44, 0), rightArm=HR((0.8, 0.5, 0.3), (0.8, 1.95, -0.05)), leftArm=HL((-0.8, 0.5, 0.3), (-0.8, 1.95, -0.05)))),
         (284, LIN, dict(body=(18, 0, 0))),
         (290, IO, VM_STANCE)]
anim("vm_ult", 290, seq(_ult))


# ═════════ 기둥 속 사내 · 열 루트 (참고: 올스타 배틀 R 1부 '열의 기둥 속 사내' 플레이 영상 — 0.17~0.25초 간격으로 떼어 봄. 이름·연출은 우리 것) ═════════
# 영상에서 잰 자세:
#   대기 = 키를 다 편 채 가슴을 내밀고 두 주먹을 턱·얼굴 앞으로 높이 (복서처럼 팔꿈치를 벌림), 왼발을 앞으로 넓게, 고개를 숙여 노려봄
#   달리기 = 상체를 25° 숙이고 주먹 쥔 두 팔을 크게 앞뒤로 흔드는 힘찬 질주
#   평타 = 왼 잽 → 오른 훅(혈관이 따라 휘어짐) → 왼 올려치기 → 몸을 크게 돌리는 오른 손등 후려치기 → 낮게 쓸어 차는 발차기(다운)
#   기술 = 혈관 채찍(몸을 크게 틀며 팔을 휘두르면 붉은 혈관 여러 가닥이 둥글게 휘감김) · 끓는 피를 손끝으로 뿌림 · 주먹을 꽂아 혈관으로 끓임 →
#          폭발 · 두 손으로 얼굴을 감싸고 울다가 고개를 젖혀 울부짖음 · 웅크려 손바닥을 땅에 짚고 열을 끌어올림(ゴゴゴ)
#   각성기 = 만화 칸 속 얼굴 → 가슴·등에서 혈관이 사방으로 터져 나옴(팔을 위로 활짝) → 혈관이 상대에게 꽂힘 → 웅크려 혈관을 움켜쥐고
#           끓는 피를 펌프질 → 상대가 거듭 폭발 (약 12.5초)
R_CHIN = HR((0.22, -0.8, -0.56), (0.17, 1.48, -0.4))        # 오른주먹 턱 앞 (팔꿈치를 몸에 붙임 — 벌리면 마크 몸에선 팔이 W 자로 꺾여 보임)
L_FACE = HL((-0.18, -0.62, -0.77), (-0.12, 1.55, -0.52))     # 왼주먹 얼굴 앞 (조금 더 앞)
R_PUNCH = HR((0.05, -0.05, -1), (0.08, 1.38, -0.62))          # 곧게 뻗은 주먹
L_PUNCH = HL((-0.05, -0.05, -1), (-0.08, 1.38, -0.62))
R_HOOK = HR((0.8, 0.05, -0.6), (-0.05, 1.45, -0.52))          # 팔꿈치를 옆으로 든 훅 (주먹이 가운데로)
L_UPPER = HL((-0.2, -0.45, -0.87), (-0.05, 1.62, -0.48))       # 올려치기: 팔꿈치는 아래, 주먹만 턱 높이로 짧게
R_SWING_IN = HR((-0.5, -0.1, -0.85), (-0.45, 1.4, -0.35))     # 손등 치기 전: 오른팔을 왼어깨 앞까지 감음
R_SWING_OUT = HR((0.85, 0.1, -0.5), (0.85, 1.42, -0.3))       # 손등 치기: 팔을 오른쪽 바깥으로 쭉
R_FLEX = HR((0.8, -0.35, 0.2), (0.45, 1.12, -0.28))           # 힘을 준 주먹 (엉덩이 앞)
L_FLEX = HL((-0.8, -0.35, 0.2), (-0.45, 1.12, -0.28))
R_FACE_COVER = HR((0.45, -0.2, -0.87), (0.07, 1.62, -0.3))    # 두 손으로 얼굴을 감쌈
L_FACE_COVER = HL((-0.45, -0.2, -0.87), (-0.07, 1.62, -0.3))
R_WAIL = HR((0.85, -0.35, -0.4), (0.95, 1.05, -0.4))          # 울부짖으며 팔을 벌림
L_WAIL = HL((-0.85, -0.35, -0.4), (-0.95, 1.05, -0.4))
R_SPREAD_UP = HR((0.6, 0.75, 0.25), (0.75, 1.95, 0.1))        # 팔을 위로 활짝 (혈관이 터져 나옴)
L_SPREAD_UP = HL((-0.6, 0.75, 0.25), (-0.75, 1.95, 0.1))
R_GROUND = HR((0.15, -0.75, -0.65), (0.2, 0.62, -0.62))       # 손바닥을 앞 땅에
L_KNEE = HL((-0.2, -0.85, -0.45), (-0.25, 0.85, -0.45))       # 무릎 위에 팔
R_PUMP = HR((0.35, -0.7, -0.6), (0.18, 1.0, -0.52))           # 혈관을 움켜쥐고 가슴 쪽으로 당김
L_PUMP = HL((-0.35, -0.7, -0.6), (-0.18, 1.05, -0.5))
PH_RL, PH_LL = (20, 9, 12), (-22, 9, 20)                     # 왼발 앞, 넓게

PH_STANCE = solved(G(body=(2, -18, 0), rl=PH_RL, ll=PH_LL, look=(10, 4), rightArm=R_CHIN, leftArm=L_FACE))
anim("stance_ph", 40, seq([(0, LIN, PH_STANCE), (20, IO, dict(body=(3, -18, 0), rightArm=HR((0.22, -0.82, -0.53), (0.17, 1.46, -0.4)))), (40, IO, PH_STANCE)]), loop=True, ret=0)
PH_WALK = dict(body=(4, -10, 0), head=(10, -10, 0), rightArm=R_CHIN, leftArm=L_FACE)
anim("stance_ph_arms", 40, seq([(0, LIN, PH_WALK), (20, IO, dict(body=(5, -10, 0))), (40, IO, PH_WALK)]), loop=True, ret=0)

# 달리기: 상체 25°, 주먹 쥔 두 팔을 다리와 반대로 크게 흔듦 (팔꿈치 90°), 걸음마다 살짝 뜸. 20틱에 두 걸음
PH_RUN_LEG = [(0, (-40, 18)), (2, (-12, 24)), (4, (30, 10)), (5, (38, 56)), (6, (24, 120)), (8, (-44, 100)), (9, (-50, 44)), (10, (-40, 18))]
def _ph_leg(t):
    t %= 10
    for (t0, a), (t1, b) in zip(PH_RUN_LEG, PH_RUN_LEG[1:]):
        if t0 <= t <= t1:
            f = (t - t0) / (t1 - t0)
            return tuple(a[i] + (b[i] - a[i]) * f for i in range(2))
    return PH_RUN_LEG[0][1]
_prun = []
for t in range(0, 21):
    rw, lw = _ph_leg(t), _ph_leg(t + 5)
    sw = max(-1.0, min(1.0, -(rw[0] - lw[0]) / 90.0))   # 오른다리가 앞이면 +
    BP = -22
    body = (BP, round(-10 * sw, 1), 0)
    rl = (round(rw[0] + BP, 1), round(5 * sw, 1), 4, round(rw[1], 1)); ll = (round(lw[0] + BP, 1), round(5 * sw, 1), -4, round(lw[1], 1))
    low = min(_leg_low(body, rl, -1.9), _leg_low(body, ll, 1.9))
    fly = 0.07 if t % 5 == 0 else 0.04 if t % 5 in (1, 4) else 0.0
    # 팔: 오른다리가 앞(sw>0)이면 왼팔이 앞. 팔꿈치 90°로 굽혀 주먹을 크게 흔듦
    _prun.append((t, LIN, dict(body=body, head=(BP + 18, round(10 * sw, 1), 0), rightLeg=rl, leftLeg=ll, bodyPos=(0, round(-low + fly, 3), 0),
                               rightArm=(round(-15 + 45 * sw, 1), 0, 6, round(-95 + 25 * sw, 1)), leftArm=(round(-15 - 45 * sw, 1), 0, -6, round(-95 - 25 * sw, 1)))))

# 가드: 두 팔뚝을 얼굴 앞에 세로로 붙여 세움
PH_GUARD = G(body=(-4, -14, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(10, 0), sink=0.04,
             rightArm=HR((0.35, -0.45, -0.82), (0.08, 1.7, -0.42)), leftArm=HL((-0.35, -0.45, -0.82), (-0.08, 1.7, -0.45)))
guard_loop("guard_ph", PH_GUARD, dict(body=(-5, -14, 0)))


def pstrike(end, frames, hold_to=None, settle=None):
    fr = [(0, LIN, PH_STANCE)] + frames
    t_hit, _, hit = frames[-1]
    if hold_to: fr.append((hold_to, LIN, hit))
    if settle: fr.append(settle)
    fr.append((end, IO, PH_STANCE))
    return seq(fr)


# ── 평타 (판정 4, 막타 6) ──
anim("ph_1", 10, pstrike(10, [   # 왼 잽
    (2, IO, G(body=(0, -24, 0), rl=PH_RL, ll=PH_LL, look=(10, 6), sink=0.04, rightArm=R_CHIN, leftArm=HL((-0.5, -0.5, -0.7), (-0.15, 1.45, -0.38)))),
    (4, EX, aimed(G(body=(-10, -30, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(10, 14), sink=0.1, z=0.15, rightArm=R_CHIN, leftArm=L_PUNCH), "leftArm", 0.05)),
], hold_to=6, settle=(8, IO, G(body=(-5, -32, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(10, 12), sink=0.07, z=0.1, rightArm=R_CHIN, leftArm=L_PUNCH))))
anim("ph_2", 10, pstrike(10, [   # 오른 훅: 몸을 오른쪽으로 감았다가 크게 돌려 (혈관이 따라 휘어짐)
    (2, IO, G(body=(0, -46, 0), rl=PH_RL, ll=PH_LL, look=(8, 10), sink=0.06, rightArm=R_CHAMBER, leftArm=L_FACE)),
    (4, EX, G(body=(-12, 34, 0), rl=DEEP_RL, ll=DEEP_LL, look=(10, -10), sink=0.12, z=0.2, rightArm=R_HOOK, leftArm=L_CHAMBER)),
], hold_to=6, settle=(8, IO, G(body=(-8, 26, 0), rl=DEEP_RL, ll=DEEP_LL, look=(10, -8), sink=0.1, z=0.14, rightArm=R_HOOK, leftArm=L_FACE))))
anim("ph_3", 10, pstrike(10, [   # 왼 올려치기: 무릎을 굽혀 낮췄다가 몸을 펴며
    (2, IO, G(body=(-16, 20, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(14, -4), sink=0.16, rightArm=R_CHIN, leftArm=L_CHAMBER)),
    (4, EX, aimed(G(body=(-4, -30, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(6, 18), sink=0.04, z=0.12, rightArm=R_CHIN, leftArm=L_UPPER), "leftArm", 0.05, 1.62)),   # 어퍼: 몸을 젖히지 않고 턱을 당김
], hold_to=6, settle=(8, IO, aimed(G(body=(-2, -24, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(4, 14), sink=0.05, z=0.1, rightArm=R_CHIN, leftArm=L_UPPER), "leftArm", 0.05, 1.6))))
anim("ph_4", 10, pstrike(10, [   # 오른 손등 후려치기: 오른팔을 왼어깨 앞까지 감고 몸을 왼쪽으로 돌렸다가 반대로 크게 휘둘러
    (2, IO, G(body=(0, 46, 0), rl=PH_RL, ll=PH_LL, look=(6, -14), sink=0.06, rightArm=R_SWING_IN, leftArm=L_CHAMBER)),
    (4, EX, aimed(G(body=(-10, -26, 0), rl=LUNGE_RL2, ll=LUNGE_LL2, look=(10, 12), sink=0.1, z=0.18, rightArm=R_SWING_OUT, leftArm=L_FACE), "rightArm", 0.12)),   # 손등이 상대 얼굴에 닿는 순간 (전엔 몸을 50° 돌려 팔이 옆 허공으로) → 뒤 키에서 더 휘돌아감
], hold_to=6, settle=(8, IO, aimed(G(body=(-6, -34, 0), rl=LUNGE_RL2, ll=LUNGE_LL2, look=(8, 14), sink=0.08, z=0.12, rightArm=R_SWING_OUT, leftArm=L_FACE), "rightArm", 0.5))))
PH_SWEEP_CH = dict(G(body=(-14, 34, 0), rl=(0, 0, 0), ll=(-10, 12, 36), look=(18, -10), sink=0.14, rightArm=R_CHIN, leftArm=L_BACK_LO), rightLeg=(-40, 0, 30, 70))
PH_SWEEP = dict(G(body=(-18, -46, 0), rl=(0, 0, 0), ll=(-14, 14, 50), look=(22, 20), sink=0.22, rightArm=R_CHAMBER, leftArm=L_BACK_LO), rightLeg=(-62, 0, 40, 4))
anim("ph_5", 17, pstrike(17, [   # 막타: 무릎을 굽혀 낮추며 오른다리를 감았다가 몸을 크게 돌려 낮게 쓸어 참 (다운)
    (3, IO, PH_SWEEP_CH),
    (6, EX, PH_SWEEP),
], hold_to=10, settle=(13, IO, dict(G(body=(-12, -38, 0), rl=(0, 0, 0), ll=(-12, 14, 44), look=(18, 16), sink=0.18, rightArm=R_CHAMBER, leftArm=L_FACE), rightLeg=(-40, 0, 30, 20)))))
anim("ph_rise", 11, pstrike(11, [   # 띄우기: 깊게 웅크렸다가 몸을 펴며 오른주먹을 하늘로
    (2, IO, G(body=(-22, -20, 0), rl=WIDE_RL, ll=WIDE_LL, look=(20, 6), sink=0.22, rightArm=R_CHAMBER, leftArm=L_FACE)),
    (4, EX, _hop(G(body=(5, 16, 0), rl=(6, 6, 2), ll=(-24, 6, 8), look=(-16, -6), rightArm=HR((0.15, 0.96, -0.2), (0.18, 2.2, -0.26)), leftArm=L_CHAMBER), 0.2)),
], hold_to=7))
PH_AIR0 = solved(AIR(body=(0, -14, 0), rightArm=R_CHIN, leftArm=L_FACE))


def pma(t_hit, end, frames, hold=2):
    fr = [(0, LIN, PH_AIR0)] + frames
    hit = next((p for t, e, p in frames if t == t_hit), None)
    if hit and hold: fr.append((t_hit + hold, LIN, hit))
    fr.append((end, IO, PH_AIR0))
    return seq(fr)


anim("ph_a1", 10, pma(4, 10, [(2, IO, AIR(body=(0, -26, 0), rightArm=R_CHIN, leftArm=L_CHAMBER)), (4, EX, aimed(AIR(body=(-8, -30, 0), look=(6, 12), rightArm=R_CHIN, leftArm=L_PUNCH), "leftArm", 0.05))]))
anim("ph_a2", 10, pma(4, 10, [(2, IO, AIR(body=(0, -40, 0), rightArm=R_CHAMBER, leftArm=L_FACE)), (4, EX, AIR(body=(-10, 30, 0), look=(8, -10), rightArm=R_HOOK, leftArm=L_CHAMBER))]))
anim("ph_a3", 10, pma(4, 10, [(2, IO, AIR(body=(18, 0, 0), look=(-8, 0), rightArm=R_SPREAD_UP, leftArm=L_SPREAD_UP)),
                              (4, EX, AIR(body=(-26, 0, 0), rl=(10, 20, 40), ll=(20, 20, 30), look=(16, 0), rightArm=HR((0.12, -0.25, -0.96), (0.08, 0.95, -0.6)), leftArm=HL((-0.12, -0.25, -0.96), (-0.08, 0.95, -0.6))))]))
# 다운 슬램: 깍지 낀 두 주먹을 머리 위로 들었다가 몸을 고꾸라뜨리며 내리찍음
anim("ph_slam", 15, seq([(0, LIN, PH_AIR0),
     (2, OQ, AIR(body=(24, 0, 0), rl=(-60, 18, 90), ll=(-40, 18, 80), look=(-14, 0), rightArm=HR((0.1, 0.95, 0.25), (0.05, 2.15, 0.12)), leftArm=HL((-0.1, 0.95, 0.25), (-0.05, 2.15, 0.12)))),
     (4, EX, AIR(body=(-56, 0, 0), rl=(30, 18, 30), ll=(22, 18, 24), look=(30, 0), rightArm=HR((0.06, -0.15, -0.98), (0.03, 0.85, -0.7)), leftArm=HL((-0.06, -0.15, -0.98), (-0.03, 0.85, -0.7)))),
     (9, LIN, dict(body=(-52, 0, 0))),
     (15, IO, PH_STANCE)]))

# ── 기술 ──
# ① 끓는 혈관 (땅, 참고: '대차옥' 혈관 채찍 59.5~61초): 몸을 왼쪽으로 감아 오른팔을 왼어깨 앞에 → 6틱에 몸을 크게 돌리며 팔을 바깥으로 휘두름
#    (혈관 여러 가닥이 둥글게 휘감김, 6·10·14 판정) → 10에 되감아 왼팔로 한 번 더 → 26 대기
anim("ph_veins", 26, seq([(0, LIN, PH_STANCE),
     (3, IO, G(body=(0, 50, 0), rl=PH_RL, ll=PH_LL, look=(8, -16), sink=0.06, rightArm=R_SWING_IN, leftArm=L_CHAMBER)),
     (6, EX, G(body=(-10, -50, 0), rl=WIDE_RL, ll=WIDE_LL, look=(10, 18), sink=0.14, rightArm=R_SWING_OUT, leftArm=L_CHAMBER)),
     (9, IO, G(body=(-8, -30, 0), rl=WIDE_RL, ll=WIDE_LL, look=(10, 12), sink=0.14, rightArm=R_FLEX, leftArm=HL((0.5, -0.1, -0.85), (0.45, 1.4, -0.35)))),
     (11, EX, G(body=(-10, 44, 0), rl=WIDE_RL, ll=WIDE_LL, look=(10, -16), sink=0.14, rightArm=R_FLEX, leftArm=HL((-0.85, 0.1, -0.5), (-0.85, 1.42, -0.3)))),
     (14, LIN, dict(body=(-8, 40, 0))),
     (20, IO, G(body=(-4, 10, 0), rl=WIDE_RL, ll=WIDE_LL, look=(10, 0), sink=0.1, rightArm=R_FLEX, leftArm=L_FLEX)),
     (26, IO, PH_STANCE)]))
anim("ph_veins_q", 11, pstrike(11, [   # 평타 중: 손끝을 곧게 찔러 혈관 한 가닥을 꽂음 (4)
    (2, IO, G(body=(0, -38, 0), rl=PH_RL, ll=PH_LL, look=(8, 8), sink=0.05, rightArm=R_CHAMBER, leftArm=L_FACE)),
    (4, EX, G(body=(-10, 26, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(10, -6), sink=0.1, z=0.18, rightArm=R_THRUST, leftArm=L_CHAMBER)),
], hold_to=7))
anim("ph_veins_air", 20, seq([(0, LIN, PH_AIR0),   # 공중: 팔을 위로 활짝 → 아래로 내리쳐 혈관을 땅으로 (6)
     (3, OQ, AIR(body=(14, 0, 0), look=(-10, 0), rightArm=R_SPREAD_UP, leftArm=L_SPREAD_UP)),
     (6, EX, AIR(body=(-40, 0, 0), rl=(30, 18, 30), ll=(20, 18, 24), look=(26, 0), rightArm=HR((0.45, -0.6, -0.65), (0.5, 0.75, -0.55)), leftArm=HL((-0.45, -0.6, -0.65), (-0.5, 0.75, -0.55)))),
     (12, LIN, dict(body=(-36, 0, 0))), (20, IO, PH_STANCE)]))
# ② 열사 방벽 (참고: '간파했다' 반격): 가슴을 내밀고 두 팔을 낮게 벌린 채 열을 뿜음 (받아내는 창 3~17) → 맞으면 손끝을 꽂아 혈관으로 끓임
PH_COUNTER = G(body=(8, -10, 0), rl=PH_RL, ll=PH_LL, look=(-6, 4), rightArm=HR((0.75, -0.6, -0.25), (0.7, 0.95, -0.38)), leftArm=HL((-0.75, -0.6, -0.25), (-0.7, 0.95, -0.38)))
anim("ph_counter", 32, seq([(0, LIN, PH_STANCE), (3, OQ, PH_COUNTER), (16, IO, dict(body=(10, -10, 0))), (30, IO, dict(body=(8, -10, 0))), (32, IO, PH_STANCE)]))
anim("ph_counter_hit", 22, seq([(0, LIN, PH_COUNTER),
     (2, EX, G(body=(-14, 26, 0), rl=DEEP_RL, ll=DEEP_LL, look=(8, -6), sink=0.12, z=0.25, rightArm=R_THRUST, leftArm=L_CHAMBER)),
     (10, LIN, dict(body=(-12, 26, 0))),
     (14, IO, G(body=(4, -6, 0), rl=PH_RL, ll=PH_LL, look=(0, 0), rightArm=R_FLEX, leftArm=L_FLEX)),
     (22, IO, PH_STANCE)]))
# ③ 끓는 피탄 (참고: '용암탄 같은 혈액' 77.5~80초): 오른팔을 왼어깨 쪽으로 감았다가 앞으로 뿌려 끓는 피 세 덩이 (6)
anim("ph_bullet", 18, pstrike(18, [
    (3, IO, G(body=(0, 40, 0), rl=PH_RL, ll=PH_LL, look=(8, -12), sink=0.05, rightArm=R_SWING_IN, leftArm=L_FACE)),
    (6, EX, aimed(G(body=(-12, -20, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(10, 10), sink=0.1, z=0.18, rightArm=HR((0.28, 0.05, -0.96), (0.4, 1.43, -0.85)), leftArm=L_CHAMBER), "rightArm", 0.1)),   # 뿌린 손이 상대 쪽으로 (전엔 몸을 돌린 만큼 오른쪽 50° 허공으로 나갔음)   # 팔을 끝까지 뿌려 뻗음 (게임 촬영: 가슴 앞에서 멈춰 보였음)
], hold_to=10))
# ④ 눈 깜짝할 사이의 일격 (참고 1:40~1:44): 주먹을 낮게 쥐고 버텨 선 채 노려봄(3~9, 컷인) → 몸을 눕혀 낮게 쏘아 나감(11) → 오른손 찌르기(14)
PH_GLARE = G(body=(4, -12, 0), rl=PH_RL, ll=PH_LL, look=(-4, 6), sink=0.06, rightArm=R_FLEX, leftArm=L_FLEX)
anim("ph_blink", 26, seq([(0, LIN, PH_STANCE), (3, IO, PH_GLARE), (9, LIN, dict(PH_GLARE, body=(5, -12, 0))),
     (11, OQ, G(body=(-40, -4, 0), rl=(-30, 4, 40), ll=(36, 4, 30), look=(-6, 0), sink=0.08, rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
     (14, EX, G(body=(-16, 24, 0), rl=DEEP_RL, ll=DEEP_LL, look=(10, -6), sink=0.12, z=0.25, rightArm=R_THRUST, leftArm=L_CHAMBER)),
     (18, LIN, dict(body=(-14, 24, 0))), (26, IO, PH_STANCE)]))
#    맞으면: 왼손으로 멱살을 잡고(0) 무릎·주먹 넷(4·10·16·22, '놓치지 않는다!') → 두 손으로 머리 위로 들어 올렸다가(28) 앞으로 내던짐(32) → 폭발(34)
PH_HOLD = G(body=(-6, 10, 0), rl=PH_RL, ll=PH_LL, look=(6, -4), sink=0.06, z=0.1, rightArm=R_CHAMBER, leftArm=L_COLLAR)
PH_HKNEE = dict(G(body=(8, 6, 0), rl=(0, 0, 0), ll=(-6, 10, 18), look=(-2, -2), leftArm=L_COLLAR, rightArm=R_CHAMBER), rightLeg=(-100, 0, 10, 106))
PH_HPUNCH = G(body=(-12, -24, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(10, 8), sink=0.1, z=0.15, rightArm=HR((0.3, -0.05, -0.95), (0.15, 1.4, -0.62)), leftArm=L_COLLAR)
_bh = [(0, LIN, PH_HOLD)]
for k, t in enumerate((4, 10, 16, 22)):
    _bh += [(t - 2, IO, PH_HOLD), (t, EX, PH_HKNEE if k % 2 == 0 else PH_HPUNCH)]
_bh += [(28, OQ, G(body=(12, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-34, 0), sink=0.06, rightArm=HR((0.25, 0.95, -0.1), (0.25, 2.25, -0.2)), leftArm=HL((-0.25, 0.95, -0.1), (-0.25, 2.25, -0.2)))),
        (32, EX, G(body=(-28, 0, 0), rl=DEEP_RL, ll=DEEP_LL, look=(16, 0), sink=0.14, z=0.2, rightArm=HR((0.2, 0.2, -0.96), (0.25, 1.6, -0.6)), leftArm=HL((-0.2, 0.2, -0.96), (-0.25, 1.6, -0.6)))),
        (38, LIN, dict(body=(-26, 0, 0))), (44, IO, PH_STANCE)]
anim("ph_blink_hit", 44, seq(_bh))
#    각성: 노려보지 않고 바로 쏘아 나감 (2~7) → 찌르기(8)
anim("ph_blink_aw", 18, seq([(0, LIN, PH_STANCE),
     (2, OQ, G(body=(-40, -4, 0), rl=(-30, 4, 40), ll=(36, 4, 30), look=(-6, 0), sink=0.08, rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
     (8, EX, G(body=(-16, 24, 0), rl=DEEP_RL, ll=DEEP_LL, look=(10, -6), sink=0.12, z=0.25, rightArm=R_THRUST, leftArm=L_CHAMBER)),
     (11, LIN, dict(body=(-14, 24, 0))), (18, IO, PH_STANCE)]))
#    공중: 몸을 앞으로 눕혀 오른손을 내지르며 대각선 아래로 내리꽂음 (2~) → 착지 18
anim("ph_blink_air", 18, seq([(0, LIN, PH_AIR0),
     (2, OQ, AIR(body=(-50, 10, 0), rl=(10, 10, 20), ll=(30, 10, 10), look=(36, -4), rightArm=R_THRUST, leftArm=L_BACK_LO)),
     (12, LIN, AIR(body=(-54, 10, 0), rl=(10, 10, 20), ll=(30, 10, 10), look=(38, -4), rightArm=R_THRUST, leftArm=L_BACK_LO)),
     (18, IO, PH_STANCE)]))
# ⑤ 용암 분출 (참고: 모드 발동 클로즈업 — 웅크려 손바닥을 땅에 짚고 ゴゴゴ): 무릎을 꿇듯 깊게 웅크려 오른손바닥을 땅에 짚음 (8) → 18까지 누름
PH_PRESS = G(body=(-34, -10, 0), rl=KNEEL_RL, ll=KNEEL_LL, look=(-10, 6), rightArm=R_GROUND, leftArm=L_KNEE)
# ⑤ 이미 오래전에 간파했다 (참고 1:08~1:11): 한 무릎을 꿇을 듯 깊게 주저앉아 손바닥을 땅에 꽂음(5) — 혈관이 땅을 타고 달려가 상대 발밑에서
#    터져 불붙임(≈12) → 손을 꽂은 채 버팀 → 24 일어섬 → 32
R_SEE = HR((0.2, -0.85, -0.5), (0.24, 0.3, -0.72))   # 손바닥을 땅에 꽂음
PH_SEE = G(body=(-36, -14, 0), rl=KNEEL_RL, ll=KNEEL_LL, look=(-16, 8), rightArm=R_SEE, leftArm=L_KNEE)
anim("ph_see", 32, seq([(0, LIN, PH_STANCE), (3, IO, G(body=(-12, -14, 0), rl=WIDE_RL, ll=WIDE_LL, look=(6, 6), sink=0.12, rightArm=R_UP_HIGH, leftArm=L_FLEX)),
                        (5, EX, PH_SEE), (20, LIN, dict(PH_SEE, body=(-34, -14, 0))), (26, IO, G(body=(-8, -14, 0), rl=WIDE_RL, ll=WIDE_LL, look=(6, 6), sink=0.1, rightArm=R_FLEX, leftArm=L_FLEX)), (32, IO, PH_STANCE)]))
#    평타 중: 반쯤 숙여 손바닥으로 땅을 탁 내리침(4) — 가까운 상대 발밑에서 바로 터짐
anim("ph_see_q", 16, seq([(0, LIN, PH_STANCE), (2, IO, G(body=(-10, -14, 0), rl=WIDE_RL, ll=WIDE_LL, look=(6, 6), sink=0.1, rightArm=R_UP_HIGH, leftArm=L_FLEX)),
                          (4, EX, G(body=(-34, -14, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-14, 8), sink=0.3, rightArm=R_SEE, leftArm=L_KNEE)),
                          (9, LIN, G(body=(-32, -14, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-14, 8), sink=0.3, rightArm=R_SEE, leftArm=L_KNEE)), (16, IO, PH_STANCE)]))
# ⑥ 분노의 열 (모드, 참고: '괴염왕의 모드'): 웅크려 두 주먹에 힘을 줬다가(5) 몸을 펴며 가슴을 내밀고 포효 — 온몸에서 김이 터짐 (14)
anim("ph_rage", 30, seq([(0, LIN, PH_STANCE),
     (5, IO, G(body=(-18, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(16, 0), sink=0.16, rightArm=R_FLEX, leftArm=L_FLEX)),
     (12, LIN, G(body=(-20, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(18, 0), sink=0.16, rightArm=R_FLEX, leftArm=L_FLEX)),
     (14, EX, G(body=(14, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-40, 0), sink=0.06, rightArm=HR((0.85, -0.2, 0.3), (0.6, 1.25, -0.15)), leftArm=HL((-0.85, -0.2, 0.3), (-0.6, 1.25, -0.15)))),
     (24, LIN, dict(body=(15, 0, 0))),
     (30, IO, PH_STANCE)]))
# ⑦ 전신 비등 (참고: '눈 깜짝할 사이의 일격' 1:40~1:45): 웅크렸다(3) 낮게 달려들어(6) 무릎을 꽂고(10) 손바닥을 갖다 대 쌓인 열을 터뜨림(18)
PH_KNEE = dict(G(body=(6, -12, 0), rl=(0, 0, 0), ll=(-6, 10, 18), look=(-4, 0), leftArm=L_COLLAR, rightArm=R_CHAMBER), rightLeg=(-100, 0, 10, 106))
anim("ph_boil", 40, seq([(0, LIN, PH_STANCE),
     (3, IO, G(body=(-24, -14, 0), rl=WIDE_RL, ll=WIDE_LL, look=(20, 6), sink=0.2, rightArm=R_CHAMBER, leftArm=L_CHAMBER)),
     (6, OQ, G(body=(-34, -4, 0), rl=(-40, 4, 30), ll=(30, 4, 40), look=(-8, 0), sink=0.1, rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
     (10, EX, PH_KNEE),
     (14, IO, G(body=(-4, -30, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(6, 8), sink=0.08, rightArm=R_CHAMBER, leftArm=L_COLLAR)),
     (18, EX, G(body=(-14, 30, 0), rl=DEEP_RL, ll=DEEP_LL, look=(8, -8), sink=0.14, z=0.28, rightArm=HR((0.1, 0.0, -1), (0.12, 1.42, -0.62)), leftArm=L_BACK_LO)),
     (28, LIN, dict(body=(-12, 28, 0))),
     (40, IO, PH_STANCE)]))
# ①' 부글부글 끓는 스튜 (모드 중 끓는 혈관, 참고 1:29.5~1:31.5): 주먹을 상대 가슴에 꽂고(4) 웅크려 왼손으로 받쳐 혈관으로 펌프질(10~28) → 두 손바닥으로 밀어 터뜨림(34)
PH_PLUNGE = G(body=(-14, 18, 0), rl=DEEP_RL, ll=DEEP_LL, look=(6, -4), sink=0.14, z=0.25, rightArm=R_THRUST, leftArm=L_PUMP)
PH_PLUNGE2 = G(body=(-20, 18, 0), rl=DEEP_RL, ll=DEEP_LL, look=(10, -4), sink=0.18, z=0.25, rightArm=R_THRUST, leftArm=L_PUMP)
anim("ph_stew", 50, seq([(0, LIN, PH_STANCE), (2, IO, G(body=(0, -34, 0), rl=PH_RL, ll=PH_LL, look=(8, 8), sink=0.06, rightArm=R_CHAMBER, leftArm=L_FACE)),
     (4, EX, PH_PLUNGE)] + [(10 + 6 * k, IO if k % 2 else EX, PH_PLUNGE if k % 2 else PH_PLUNGE2) for k in range(4)]
     + [(31, IO, G(body=(-4, 0, 0), rl=DEEP_RL, ll=DEEP_LL, look=(4, 0), sink=0.1, z=0.15, rightArm=R_CHAMBER, leftArm=L_CHAMBER)),
        (34, EX, G(body=(-16, 0, 0), rl=DEEP_RL, ll=DEEP_LL, look=(8, 0), sink=0.14, z=0.3, rightArm=HR((0.2, 0.0, -0.98), (0.2, 1.4, -0.62)), leftArm=HL((-0.2, 0.0, -0.98), (-0.2, 1.4, -0.62)))),
        (42, LIN, dict(body=(-14, 0, 0))), (50, IO, PH_STANCE)]))

# ── 각성(비등점) 중 바뀌는 기술 · 공중/평타 중 변형 ──
L_SWING_IN = HL((0.5, -0.1, -0.85), (0.45, 1.4, -0.35))
L_SWING_OUT = HL((-0.85, 0.1, -0.5), (-0.85, 1.42, -0.3))
R_PALM = HR((0.2, 0.0, -0.98), (0.2, 1.4, -0.62))
L_PALM = HL((-0.2, 0.0, -0.98), (-0.2, 1.4, -0.62))
# 증기 분사: 웅크렸다(2) 등에서 김을 뿜으며 몸을 눕혀 쏘아 나감(4~10) → 12 버팀 → 16
anim("ph_dash", 16, seq([(0, LIN, PH_STANCE),
     (2, IO, G(body=(-24, -8, 0), rl=WIDE_RL, ll=WIDE_LL, look=(18, 4), sink=0.18, rightArm=R_CHAMBER, leftArm=L_CHAMBER)),
     (4, EX, G(body=(-42, 0, 0), rl=(-30, 4, 40), ll=(36, 4, 30), look=(-6, 0), sink=0.08, rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
     (10, LIN, G(body=(-40, 0, 0), rl=(-30, 4, 40), ll=(36, 4, 30), look=(-6, 0), sink=0.08, rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
     (12, IO, G(body=(-12, -10, 0), rl=DEEP_RL, ll=DEEP_LL, look=(10, 4), sink=0.12, rightArm=R_CHIN, leftArm=L_FACE)),
     (16, IO, PH_STANCE)]))
# 용암탄 난사: 오른팔(5) → 왼팔(11) → 오른팔(17)로 번갈아 뿌림
_bar = [(0, LIN, PH_STANCE)]
for k, t in enumerate((5, 11, 17)):
    right = k % 2 == 0
    _bar.append((t - 2, IO, G(body=(0, 38 if right else -38, 0), rl=PH_RL, ll=PH_LL, look=(8, -10 if right else 10), sink=0.05,
                             rightArm=R_SWING_IN if right else R_CHIN, leftArm=L_FACE if right else L_SWING_IN)))
    _bar.append((t, EX, aimed(G(body=(-8, -18 if right else 18, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(8, 10 if right else -10), sink=0.08, z=0.1,
                         rightArm=HR((0.4, 0.0, -0.92), (0.55, 1.4, -0.55)) if right else R_CHAMBER, leftArm=L_CHAMBER if right else HL((-0.4, 0.0, -0.92), (-0.55, 1.4, -0.55))),
                         "rightArm" if right else "leftArm", 0.18 if right else -0.18)))   # 뿌린 손이 상대 쪽으로 (전엔 옆 60° 허공)
_bar.append((24, IO, PH_STANCE))
anim("ph_barrage", 24, seq(_bar))
# 손바닥 폭발 (평타 중 열사 방벽·전신 비등): 두 손을 허리로 당겼다가(2) 앞으로 밀어 터뜨림(4)
anim("ph_palm", 11, pstrike(11, [
    (2, IO, G(body=(-4, -10, 0), rl=PH_RL, ll=PH_LL, look=(8, 4), sink=0.08, rightArm=R_CHAMBER, leftArm=L_CHAMBER)),
    (4, EX, G(body=(-16, 0, 0), rl=DEEP_RL, ll=DEEP_LL, look=(8, 0), sink=0.14, z=0.25, rightArm=R_PALM, leftArm=L_PALM)),
], hold_to=7))

# ── 각성 '비등점' (84틱, 참고 0:29.8~0:34.3 '너어어무해에에에~!'): 움찔(3) → 고개를 뒤로 젖히고 두 팔을 늘어뜨려 울부짖음(6~18, 얼굴 클로즈업) →
#   선 채로 두 팔뚝을 얼굴 앞에 올려 엉엉 욺 (8틱마다 어깨가 들썩, 팔을 번갈아 비빔, 22~72) → 팔을 내리고 열이 다시 오름(76) → 84
R_SOB_HI = HR((0.85, 0.15, -0.5), (-0.08, 1.66, -0.36))     # 오른팔뚝을 눈앞에 가로로
L_SOB_LO = HL((-0.45, -0.45, -0.77), (-0.12, 1.6, -0.34))    # 왼주먹을 눈가에
R_SOB_LO = HR((0.45, -0.45, -0.77), (0.12, 1.6, -0.34))
L_SOB_HI = HL((-0.85, 0.15, -0.5), (0.08, 1.66, -0.36))
PH_SOB_A = G(body=(8, -8, 0), rl=STAND_RL, ll=STAND_LL, look=(-24, 12), sink=0.02, rightArm=R_SOB_HI, leftArm=L_SOB_LO)
PH_SOB_B = G(body=(4, 8, 0), rl=STAND_RL, ll=STAND_LL, look=(-18, -10), sink=0.05, rightArm=R_SOB_LO, leftArm=L_SOB_HI)
_aw = [(0, LIN, PH_STANCE),
       (3, EX, G(body=(-6, 0, 0), rl=PH_RL, ll=PH_LL, look=(10, 0), sink=0.06, rightArm=R_FLEX, leftArm=L_FLEX)),
       (6, EX, G(body=(16, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(-56, 8), rightArm=R_WAIL, leftArm=L_WAIL)),
       (12, LIN, G(body=(18, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(-58, 6), rightArm=R_WAIL, leftArm=L_WAIL)),
       (18, LIN, G(body=(17, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(-56, 10), rightArm=R_WAIL, leftArm=L_WAIL))]
for k, t in enumerate(range(22, 72, 8)):
    _aw.append((t, IO, PH_SOB_A if k % 2 == 0 else PH_SOB_B))
    _aw.append((t + 3, EX, dict(PH_SOB_A if k % 2 == 0 else PH_SOB_B, body=(12, -8 if k % 2 == 0 else 8, 0))))   # 흐느낄 때 어깨가 들썩
_aw += [(76, IO, G(body=(-4, -14, 0), rl=WIDE_RL, ll=WIDE_LL, look=(8, 6), sink=0.1, rightArm=R_FLEX, leftArm=L_FLEX)),
        (84, IO, PH_STANCE)]
anim("ph_awaken", 84, seq(_aw))

# ── 각성기 '증기 폭발' (256틱) — 참고: ASBR 에시디시 트레일러 45.6~58.4초 (GHA) 를 1틱(0.05초) 단위로 떼어 봄. 우리 틱 = (영상 초 − 45.6) × 20
#   (카메라 구도는 Cutscene "ph_ult" 에 같은 틱으로. 상대는 서버가 앞 1.4칸에 붙였다가 66~72 에 4.5칸으로 밀어냄)
#   0~8   [어깨 너머 뒤] 상대 코앞에서 오른손으로 가슴팍을 움켜쥠
#   9~16  [만화 칸: 옆얼굴] 상대에게 몸을 붙여 고개를 숙이고 두 팔로 끌어안듯
#   17~33 [만화 칸: 앞 아래] 가슴을 젖히고 두 팔을 V 로 활짝, 고개가 뒤로 — 23 몸에서 혈관이 사방으로 터짐 → 30 두 손을 머리 옆으로
#   34~49 [만화 칸: 얼굴 앞] 왼손을 갈고리처럼 카메라 쪽으로 뻗고 오른손은 머리 옆 (대사)
#   50~56 [옆] 두 팔을 다시 V 로 → 58 두 팔을 앞으로 내질러 혈관이 꽂힘 → 64 팔을 옆으로 벌려 당김
#   74~108 [상대 어깨 너머] 두 팔을 상대 쪽 앞 위로 뻗어 손가락으로 혈관을 붙듦
#   110~118 [옆 멀리 낮게] 숙여 당김 → 120~134 [앞 아래 가까이] 웅크려 팔뚝으로 머리를 감싸고 펌프질 (112·128 크게)
#   136~153 [위에서 얼굴] 몸을 젖혀 고개를 뒤로 떨구고 오른손을 카메라 쪽 위로 뻗어 움켜쥠 (144 크게)
#   154~189 [혈관 따라] 서서 당김 → 190~234 [상대 어깨 너머] 낮게 웅크려 팔을 낮게 벌리고 버팀 (상대가 타며 터짐) → 236 팔을 V 로 뿌리며 대폭발
R_GRAB = HR((0.15, -0.1, -0.98), (0.15, 1.35, -0.62))           # 오른손이 앞으로 뻗어 움켜쥠
L_LOW_BACK = HL((-0.3, -0.9, 0.2), (-0.4, 0.85, 0.1))
R_HUG = HR((0.25, -0.2, -0.95), (0.05, 1.3, -0.55))             # 두 팔로 끌어안듯 앞으로
L_HUG = HL((-0.25, -0.2, -0.95), (-0.05, 1.32, -0.55))
R_HEADSIDE = HR((0.85, 0.35, -0.4), (0.33, 1.9, -0.18))         # 손을 머리 옆으로
L_HEADSIDE = HL((-0.85, 0.35, -0.4), (-0.33, 1.9, -0.18))
L_CLAW_FWD = HL((-0.35, 0.15, -0.92), (-0.33, 1.56, -0.72))     # 왼손을 갈고리처럼 앞으로
R_THRUST = HR((0.2, 0.05, -0.98), (0.22, 1.42, -0.62))          # 두 팔을 앞으로 내지름
L_THRUST = HL((-0.2, 0.05, -0.98), (-0.22, 1.42, -0.62))
R_SPREAD_PULL = HR((0.75, -0.2, -0.62), (0.62, 1.2, -0.42))     # 팔을 옆으로 벌려 당김
L_SPREAD_PULL = HL((-0.75, -0.2, -0.62), (-0.62, 1.2, -0.42))
R_HOLD_UP = HR((0.25, 0.35, -0.9), (0.3, 1.72, -0.62))          # 앞 위로 뻗어 손가락으로 붙듦
L_HOLD_UP = HL((-0.25, 0.35, -0.9), (-0.3, 1.72, -0.62))
R_GUARD_HEAD = HR((0.75, 0.45, -0.5), (-0.05, 1.88, -0.36))     # 팔뚝으로 머리를 감쌈
L_GUARD_HEAD = HL((-0.75, 0.4, -0.5), (0.05, 1.78, -0.4))
R_CLUTCH_UP = HR((0.2, 0.55, -0.82), (0.24, 1.98, -0.6))        # 위로 뻗어 움켜쥠
R_SPREAD_LO = HR((0.8, -0.5, -0.3), (0.75, 1.0, -0.4))          # 팔을 낮게 벌림
L_SPREAD_LO = HL((-0.8, -0.5, -0.3), (-0.75, 1.0, -0.4))
PH_HUNCH = G(body=(-28, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(14, 0), sink=0.22, rightArm=R_GUARD_HEAD, leftArm=L_GUARD_HEAD)
PH_PULL = G(body=(4, 0, 0), rl=DEEP_RL, ll=DEEP_LL, look=(-2, 0), sink=0.1, rightArm=R_SPREAD_PULL, leftArm=L_SPREAD_PULL)
PH_HOLD = G(body=(4, 0, 0), rl=PH_RL, ll=PH_LL, look=(-6, 0), sink=0.06, rightArm=R_HOLD_UP, leftArm=L_HOLD_UP)
PH_LOWHOLD = G(body=(-20, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(10, 0), sink=0.22, rightArm=R_SPREAD_LO, leftArm=L_SPREAD_LO)
_pu = [(0, LIN, G(body=(-10, -14, 0), rl=PH_RL, ll=PH_LL, look=(4, 6), z=0.1, rightArm=R_GRAB, leftArm=L_LOW_BACK)),
       (8, LIN, G(body=(-12, -14, 0), rl=PH_RL, ll=PH_LL, look=(6, 6), z=0.12, rightArm=R_GRAB, leftArm=L_LOW_BACK)),
       (11, IO, G(body=(-22, -8, 0), rl=DEEP_RL, ll=DEEP_LL, look=(16, 10), sink=0.08, z=0.18, rightArm=R_HUG, leftArm=L_HUG)),
       (16, LIN, G(body=(-24, -8, 0), rl=DEEP_RL, ll=DEEP_LL, look=(18, 10), sink=0.08, z=0.18, rightArm=R_HUG, leftArm=L_HUG)),
       (20, IO, G(body=(10, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-30, 0), sink=0.06, rightArm=R_SPREAD_UP, leftArm=L_SPREAD_UP)),
       (23, EX, G(body=(18, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-50, 0), sink=0.04, rightArm=R_SPREAD_UP, leftArm=L_SPREAD_UP)),
       (28, LIN, G(body=(19, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-48, 0), sink=0.04, rightArm=R_SPREAD_UP, leftArm=L_SPREAD_UP)),
       (31, IO, G(body=(6, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-10, 0), sink=0.06, rightArm=R_HEADSIDE, leftArm=L_HEADSIDE)),
       (35, IO, G(body=(-6, -12, 0), rl=PH_RL, ll=PH_LL, look=(4, 8), sink=0.06, rightArm=R_HEADSIDE, leftArm=L_CLAW_FWD)),
       (48, LIN, G(body=(-8, -14, 0), rl=PH_RL, ll=PH_LL, look=(6, 10), sink=0.06, rightArm=R_HEADSIDE, leftArm=L_CLAW_FWD)),
       (53, IO, G(body=(12, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-24, 0), sink=0.05, rightArm=R_SPREAD_UP, leftArm=L_SPREAD_UP)),
       (56, LIN, G(body=(14, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-26, 0), sink=0.05, rightArm=R_SPREAD_UP, leftArm=L_SPREAD_UP)),
       (58, EX, G(body=(-14, 0, 0), rl=DEEP_RL, ll=DEEP_LL, look=(6, 0), sink=0.14, z=0.15, rightArm=R_THRUST, leftArm=L_THRUST)),
       (62, LIN, G(body=(-12, 0, 0), rl=DEEP_RL, ll=DEEP_LL, look=(6, 0), sink=0.14, z=0.15, rightArm=R_THRUST, leftArm=L_THRUST)),
       (66, IO, PH_PULL), (72, LIN, PH_PULL),
       (76, IO, PH_HOLD)]
for k, t in enumerate(range(82, 109, 6)):   # 붙든 채 몸이 조금씩 흔들림
    _pu.append((t, IO, dict(PH_HOLD, body=(4 + (k % 2) * 2, (k % 3 - 1) * 3, 0))))
_pu += [(112, EX, G(body=(-20, 0, 0), rl=DEEP_RL, ll=DEEP_LL, look=(12, 0), sink=0.14, rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
        (118, LIN, G(body=(-22, 0, 0), rl=DEEP_RL, ll=DEEP_LL, look=(14, 0), sink=0.14, rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
        (121, IO, PH_HUNCH)]
for t in (128,):   # 펌프: 몸을 들썩
    _pu += [(t - 3, IO, PH_HUNCH), (t, EX, dict(PH_HUNCH, body=(-18, 0, 0))), (t + 5, IO, PH_HUNCH)]
_pu += [(138, IO, G(body=(18, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-40, 6), sink=0.08, rightArm=R_CLUTCH_UP, leftArm=L_LOW_BACK)),
        (144, EX, G(body=(22, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-46, 8), sink=0.08, rightArm=R_CLUTCH_UP, leftArm=L_LOW_BACK)),
        (152, LIN, G(body=(20, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-44, 8), sink=0.08, rightArm=R_CLUTCH_UP, leftArm=L_LOW_BACK)),
        (158, IO, PH_PULL), (188, LIN, dict(PH_PULL, body=(6, 0, 0))),
        (192, IO, PH_LOWHOLD)]
for k, t in enumerate(range(198, 233, 6)):   # 상대가 타는 동안 버티며 떨림
    _pu.append((t, IO, dict(PH_LOWHOLD, body=(-20 + (k % 2) * 3, (k % 3 - 1) * 3, 0))))
_pu += [(236, EX, G(body=(20, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-50, 0), sink=0.04, rightArm=R_SPREAD_UP, leftArm=L_SPREAD_UP)),
        (246, LIN, G(body=(18, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-46, 0), sink=0.04, rightArm=R_SPREAD_UP, leftArm=L_SPREAD_UP)),
        (256, IO, PH_STANCE)]
anim("ph_ult", 256, seq(_pu))


# ═════════ 기둥 속 사내 · 바람 루트 (참고: 올스타 배틀 R '바람의 기둥 속 사내' 플레이 영상 + 아이즈 오브 헤븐 캐릭터 영상 — 0.3~0.4초 간격으로 떼어 봄. 이름·연출은 우리 것) ═════════
# 대기 (참고 0:33~0:37): 키를 다 펴고 버텨 섬 — 오른팔을 들어 아래팔을 머리 위에 가로로 얹고, 왼팔은 배 앞에 낮게. 다리는 넓게
R_CROWN = HR((0.55, 0.8, 0.2), (0.02, 1.86, 0.14))           # 오른팔을 들어 손을 뒷머리에 (팔꿈치는 위로 — 마크 몸에선 정수리 위까지 안 닿음)
L_BELLY = HL((-0.35, -0.85, -0.35), (0.02, 1.0, -0.36))       # 왼팔을 배 앞에 낮게 가로질러
R_EYES = HR((0.55, -0.35, -0.76), (0.07, 1.7, -0.3))          # 손가락을 두 눈에
L_OUT = HL((-0.9, -0.3, -0.3), (-1.0, 1.05, -0.3))            # 왼팔을 옆으로 비스듬히 뻗음
R_DOWN_X = HR((-0.25, -0.5, -0.83), (-0.45, 0.85, -0.5))      # 오른팔을 대각선 아래로 휘둘러 내림 (왼쪽 무릎 앞까지)
R_TEMPLE_HI = HR((0.85, 0.3, -0.42), (0.17, 1.86, -0.1))      # 머리 장식을 쥠
L_TEMPLE_HI = HL((-0.85, 0.3, -0.42), (-0.17, 1.86, -0.1))
R_FRAME = HR((0.6, -0.3, -0.74), (0.2, 1.72, -0.36))          # 손바닥으로 얼굴 양옆을 감쌈 (만화 칸)
L_FRAME = HL((-0.6, -0.3, -0.74), (-0.2, 1.72, -0.36))
R_ROT_A = HR((0.35, -0.3, -0.89), (0.15, 1.5, -0.6))          # 신사폭풍: 두 팔을 앞에서 반대로 돌림
R_ROT_B = HR((0.6, -0.1, -0.79), (0.3, 1.32, -0.5))
L_ROT_A = HL((-0.6, -0.1, -0.79), (-0.3, 1.32, -0.5))
L_ROT_B = HL((-0.35, -0.3, -0.89), (-0.15, 1.5, -0.6))
R_FOREARM_FWD = HR((0.25, -0.35, -0.9), (0.2, 1.38, -0.68))   # 아래팔을 앞으로 나란히 (회오리를 쏨)
L_FOREARM_FWD = HL((-0.25, -0.35, -0.9), (-0.2, 1.38, -0.68))
PW_RL, PW_LL = (12, 12, 8), (-14, 12, 12)                    # 넓게 버텨 섬

PW_STANCE = solved(G(body=(4, -10, 0), rl=PW_RL, ll=PW_LL, look=(-4, 6), rightArm=R_CROWN, leftArm=L_BELLY))
anim("stance_pw", 40, seq([(0, LIN, PW_STANCE), (20, IO, dict(body=(5, -10, 0), leftArm=HL((-0.35, -0.85, -0.38), (0.02, 0.98, -0.36)))), (40, IO, PW_STANCE)]), loop=True, ret=0)
PW_WALK = dict(body=(4, -6, 0), head=(0, -2, 0), rightArm=R_CROWN, leftArm=L_BELLY)
anim("stance_pw_arms", 40, seq([(0, LIN, PW_WALK), (20, IO, dict(body=(5, -6, 0))), (40, IO, PW_WALK)]), loop=True, ret=0)

# 달리기 (참고: 아이즈 오브 헤븐 영상 1:01.8~1:03.4 옆에서 본 질주, 1/15초씩 떼어 봄): 상체를 40° 가까이 앞으로 숙이고 고개는 들어 앞을 봄,
#   허리를 낮춘 채 보폭을 크게 (앞발을 멀리 뻗고 뒷발을 뒤로 쭉), 두 팔은 팔꿈치를 조금만 굽혀 다리와 반대로 크게 앞뒤로 휘두름 (뒤로 갈 땐 높이),
#   어깨가 팔을 따라 비틀림. 20틱에 두 걸음
_wrun = []
for t in range(0, 21):
    rw, lw = _ph_leg(t), _ph_leg(t + 5)
    sw = max(-1.0, min(1.0, -(rw[0] - lw[0]) / 90.0))   # 오른다리가 앞이면 +
    BP = -38
    body = (BP, round(-14 * sw, 1), round(3 * sw, 1))
    rl = (round(rw[0] * 1.3 + BP, 1), round(5 * sw, 1), 6, round(min(130, rw[1] * 1.1), 1)); ll = (round(lw[0] * 1.3 + BP, 1), round(5 * sw, 1), -6, round(min(130, lw[1] * 1.1), 1))
    low = min(_leg_low(body, rl, -1.9), _leg_low(body, ll, 1.9))
    fly = 0.06 if t % 5 == 0 else 0.03 if t % 5 in (1, 4) else 0.0
    _wrun.append((t, LIN, dict(body=body, head=(BP + 34, round(14 * sw, 1), 0), rightLeg=rl, leftLeg=ll, bodyPos=(0, round(-low + fly, 3), 0),
                               rightArm=(round(5 + 62 * sw, 1), 0, 12, round(-30 + 12 * sw, 1)), leftArm=(round(5 - 62 * sw, 1), 0, -12, round(-30 - 12 * sw, 1)))))
anim("run_pw", 12, run_cycle(lean=26, arm=(-50, 60), forearm=(-110, -40), thigh=(40, -54), lean_osc=0, leg_roll=3, head_k=0.9), loop=True, ret=0)   # 더 숙이고 팔을 크게 — 출렁임 없이 바람 타듯 미끄러짐 (참고 영상 질주)

# 가드: 두 아래팔을 얼굴 앞에서 X 자로 겹침
PW_GUARD = G(body=(-4, -8, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(8, 0), sink=0.05,
             rightArm=HR((0.45, -0.4, -0.8), (-0.06, 1.66, -0.44)), leftArm=HL((-0.45, -0.4, -0.8), (0.06, 1.58, -0.46)))
guard_loop("guard_pw", PW_GUARD, dict(body=(-5, -8, 0)))


def wstrike(end, frames, hold_to=None, settle=None):
    fr = [(0, LIN, PW_STANCE)] + frames
    t_hit, _, hit = frames[-1]
    if hold_to: fr.append((hold_to, LIN, hit))
    if settle: fr.append(settle)
    fr.append((end, IO, PW_STANCE))
    return seq(fr)


# ── 평타 (판정 4, 막타 6): 무겁게 한 방씩 — 왼 잽 → 머리 위 오른팔을 대각선으로 내리찍음 → 왼 올려치기 → 몸을 돌려 오른 손등 → 바람을 실은 두 손바닥 밀치기 ──
anim("pw_1", 10, wstrike(10, [
    (2, IO, G(body=(0, -20, 0), rl=PW_RL, ll=PW_LL, look=(6, 6), sink=0.04, rightArm=R_CROWN, leftArm=HL((-0.5, -0.5, -0.7), (-0.15, 1.45, -0.38)))),
    (4, EX, aimed(G(body=(-10, -30, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(8, 12), sink=0.1, z=0.15, rightArm=R_CROWN, leftArm=L_PUNCH), "leftArm", 0.05)),
], hold_to=6, settle=(8, IO, G(body=(-5, -28, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(8, 10), sink=0.07, z=0.1, rightArm=R_CROWN, leftArm=L_PUNCH))))
anim("pw_2", 10, wstrike(10, [   # 머리 위 오른팔을 그대로 대각선 아래로 내리찍음
    (2, IO, G(body=(6, -30, 0), rl=PW_RL, ll=PW_LL, look=(-4, 10), sink=0.04, rightArm=R_UP_HIGH, leftArm=L_BELLY)),
    (4, EX, G(body=(-20, 30, 0), rl=DEEP_RL, ll=DEEP_LL, look=(14, -10), sink=0.14, z=0.2, rightArm=R_DOWN_X, leftArm=L_BACK_LO)),
], hold_to=6, settle=(8, IO, G(body=(-14, 24, 0), rl=DEEP_RL, ll=DEEP_LL, look=(10, -8), sink=0.1, z=0.14, rightArm=R_DOWN_X, leftArm=L_BACK_LO))))
anim("pw_3", 10, wstrike(10, [
    (2, IO, G(body=(-16, 20, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(14, -4), sink=0.16, rightArm=R_CHIN, leftArm=L_CHAMBER)),
    (4, EX, aimed(G(body=(-4, -30, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(6, 18), sink=0.04, z=0.12, rightArm=R_CHIN, leftArm=L_UPPER), "leftArm", 0.05, 1.62)),   # 어퍼: 몸을 젖히지 않고 턱을 당김
], hold_to=6, settle=(8, IO, aimed(G(body=(-2, -24, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(4, 14), sink=0.05, z=0.1, rightArm=R_CHIN, leftArm=L_UPPER), "leftArm", 0.05, 1.6))))
anim("pw_4", 10, wstrike(10, [
    (2, IO, G(body=(0, 46, 0), rl=PW_RL, ll=PW_LL, look=(6, -14), sink=0.06, rightArm=R_SWING_IN, leftArm=L_CHAMBER)),
    (4, EX, aimed(G(body=(-10, -26, 0), rl=LUNGE_RL2, ll=LUNGE_LL2, look=(10, 12), sink=0.1, z=0.18, rightArm=R_SWING_OUT, leftArm=L_BELLY), "rightArm", 0.12)),   # 손등이 상대 얼굴에 닿는 순간 (전엔 몸을 50° 돌려 팔이 옆 허공으로) → 뒤 키에서 더 휘돌아감
], hold_to=6, settle=(8, IO, aimed(G(body=(-6, -34, 0), rl=LUNGE_RL2, ll=LUNGE_LL2, look=(8, 14), sink=0.08, z=0.12, rightArm=R_SWING_OUT, leftArm=L_BELLY), "rightArm", 0.5))))
PW_PALMS = G(body=(-16, 0, 0), rl=DEEP_RL, ll=DEEP_LL, look=(12, 0), sink=0.14, z=0.25, rightArm=R_PALM, leftArm=L_PALM)
anim("pw_5", 17, wstrike(17, [   # 막타: 허리로 두 손을 당겼다가 바람을 실어 두 손바닥으로 밀쳐 날림
    (3, IO, G(body=(4, 0, 0), rl=PW_RL, ll=PW_LL, look=(-4, 0), sink=0.1, rightArm=R_CHAMBER, leftArm=L_CHAMBER)),
    (6, EX, PW_PALMS),
], hold_to=10, settle=(13, IO, dict(PW_PALMS, body=(-12, 0, 0)))))
anim("pw_rise", 11, wstrike(11, [   # 띄우기: 깊게 웅크렸다가 몸을 펴며 오른팔을 하늘로 휘둘러 올림 (바람이 감겨 올라감)
    (2, IO, G(body=(-24, -16, 0), rl=WIDE_RL, ll=WIDE_LL, look=(20, 6), sink=0.24, rightArm=R_DOWN_X, leftArm=L_BELLY)),
    (4, EX, _hop(G(body=(14, 18, 0), rl=(6, 6, 2), ll=(-24, 6, 8), look=(-30, -6), rightArm=HR((0.15, 0.96, -0.2), (0.18, 2.2, -0.26)), leftArm=L_BACK_LO), 0.2)),
], hold_to=7))
PW_AIR0 = solved(AIR(body=(0, -10, 0), rightArm=R_CROWN, leftArm=L_BELLY))


def wma(t_hit, end, frames, hold=2):
    fr = [(0, LIN, PW_AIR0)] + frames
    hit = next((p for t, e, p in frames if t == t_hit), None)
    if hit and hold: fr.append((t_hit + hold, LIN, hit))
    fr.append((end, IO, PW_AIR0))
    return seq(fr)


anim("pw_a1", 10, wma(4, 10, [(2, IO, AIR(body=(0, -26, 0), rightArm=R_CROWN, leftArm=L_CHAMBER)), (4, EX, aimed(AIR(body=(-8, -30, 0), look=(6, 12), rightArm=R_CROWN, leftArm=L_PUNCH), "leftArm", 0.05))]))
anim("pw_a2", 10, wma(4, 10, [(2, IO, AIR(body=(6, -30, 0), rightArm=R_UP_HIGH, leftArm=L_BELLY)), (4, EX, AIR(body=(-20, 30, 0), look=(10, -10), rightArm=R_DOWN_X, leftArm=L_BACK_LO))]))
anim("pw_a3", 10, wma(4, 10, [(2, IO, AIR(body=(18, 0, 0), look=(-8, 0), rightArm=R_SPREAD_UP, leftArm=L_SPREAD_UP)),
                              (4, EX, AIR(body=(-26, 0, 0), rl=(10, 20, 40), ll=(20, 20, 30), look=(16, 0), rightArm=HR((0.12, -0.25, -0.96), (0.08, 0.95, -0.6)), leftArm=HL((-0.12, -0.25, -0.96), (-0.08, 0.95, -0.6))))]))
PW_SLAM_UP = AIR(body=(24, 0, 0), rl=(-60, 18, 90), ll=(-40, 18, 80), look=(-14, 0), rightArm=HR((0.1, 0.95, 0.25), (0.05, 2.15, 0.12)), leftArm=HL((-0.1, 0.95, 0.25), (-0.05, 2.15, 0.12)))
PW_SLAM_DN = AIR(body=(-56, 0, 0), rl=(30, 18, 30), ll=(22, 18, 24), look=(30, 0), rightArm=HR((0.06, -0.15, -0.98), (0.03, 0.85, -0.7)), leftArm=HL((-0.06, -0.15, -0.98), (-0.03, 0.85, -0.7)))
anim("pw_slam", 15, seq([(0, LIN, PW_AIR0), (2, OQ, PW_SLAM_UP), (4, EX, PW_SLAM_DN), (9, LIN, dict(body=(-52, 0, 0))), (15, IO, PW_STANCE)]))

# ── 기술 ──
# ① 진공 소용돌이 (참고 '진공파문의 여파다' 0:52~0:58): 머리 위 오른팔을 든 채 반쯤 돌며 무릎을 굽혔다가 → 대각선 아래로 크게 휘둘러 내림 (진공 칼바람이 감김)
#    → 다시 들어 올려 왼손등으로 → 마지막에 오른팔로 크게 한 번 더 (6·14·22 판정)
PW_VAC_CH = G(body=(2, 40, 0), rl=WIDE_RL, ll=WIDE_LL, look=(6, -20), sink=0.16, rightArm=R_UP_HIGH, leftArm=L_BELLY)
PW_VAC_R = G(body=(-22, -30, 0), rl=DEEP_RL, ll=DEEP_LL, look=(14, 14), sink=0.16, z=0.22, rightArm=R_DOWN_X, leftArm=L_BACK_LO)
PW_VAC_L = G(body=(-14, 44, 0), rl=LUNGE_RL2, ll=LUNGE_LL2, look=(10, -16), sink=0.12, z=0.18, rightArm=R_CHAMBER, leftArm=L_BACKHAND_OUT)
anim("pw_vac", 32, seq([(0, LIN, PW_STANCE), (3, OQ, PW_VAC_CH), (6, EX, PW_VAC_R), (9, LIN, dict(PW_VAC_R, body=(-20, -26, 0))),
                        (11, IO, G(body=(0, -30, 0), rl=PW_RL, ll=PW_LL, look=(0, 10), sink=0.1, rightArm=R_CHAMBER, leftArm=L_BACKHAND_IN)), (14, EX, PW_VAC_L),
                        (17, LIN, dict(PW_VAC_L, body=(-12, 40, 0))), (19, IO, PW_VAC_CH), (22, EX, dict(PW_VAC_R, body=(-26, -36, 0))),
                        (26, LIN, dict(PW_VAC_R, body=(-24, -32, 0))), (32, IO, PW_STANCE)]))
anim("pw_vac_q", 12, wstrike(12, [(2, OQ, PW_VAC_CH), (4, EX, PW_VAC_R)], hold_to=7))
anim("pw_vac_air", 16, seq([(0, LIN, PW_AIR0), (2, OQ, AIR(body=(10, 40, 0), look=(0, -20), rightArm=R_UP_HIGH, leftArm=L_BELLY)),
                            (6, EX, AIR(body=(-40, -30, 0), rl=(10, 20, 40), ll=(20, 20, 30), look=(24, 14), rightArm=R_DOWN_X, leftArm=L_BACK_LO)),
                            (10, LIN, dict(body=(-36, -26, 0))), (16, IO, PW_STANCE)]))
# ② 바람의 프로텍터 (참고 아이즈 오브 헤븐 1:20~1:24): 넓게 주저앉아 두 팔에 힘을 줌 → 몸의 관에서 바람을 뿜으며 몸을 폄 (빛이 굴절돼 사라짐)
PW_PROT_CH = G(body=(-8, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(6, 0), sink=0.3, rightArm=R_FLEX, leftArm=L_FLEX)
anim("pw_protect", 24, seq([(0, LIN, PW_STANCE), (4, IO, PW_PROT_CH), (7, LIN, dict(PW_PROT_CH, body=(-9, 0, 0))),
                            (9, EX, G(body=(8, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-12, 0), sink=0.12, rightArm=R_WAIL, leftArm=L_WAIL)),
                            (16, LIN, G(body=(6, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-8, 0), sink=0.12, rightArm=R_WAIL, leftArm=L_WAIL)), (24, IO, PW_STANCE)]))
#    평타 중·공중: 바람을 타고 옆으로 미끄러지듯 빠짐 (회피)
anim("pw_slip", 10, seq([(0, LIN, PW_STANCE), (2, OQ, G(body=(-20, 30, 0), rl=WIDE_RL, ll=WIDE_LL, look=(10, -20), sink=0.2, rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
                         (6, LIN, G(body=(-18, 28, 0), rl=WIDE_RL, ll=WIDE_LL, look=(10, -18), sink=0.2, rightArm=R_BACK_LO, leftArm=L_BACK_LO)), (10, IO, PW_STANCE)]))
# ③ 그림자 일격 (참고 '그림자에 들어간 네 잘못이다' 0:30.1~0:30.5): 땅에 붙을 만큼 납작 엎드렸다가 (그림자 속으로) → 몸을 펴며 오른팔로 바람을 감아 올려침 (띄움)
PW_DUCK = G(body=(-46, -10, 0), rl=KNEEL_RL, ll=KNEEL_LL, look=(30, 4), sink=0.3, rightArm=R_LOW_CLAW, leftArm=L_LOW_CLAW)
PW_RISE = _hop(G(body=(16, 24, 0), rl=(6, 6, 2), ll=(-24, 6, 8), look=(-32, -8), rightArm=HR((0.15, 0.96, -0.2), (0.18, 2.2, -0.26)), leftArm=L_BACK_LO), 0.25)
anim("pw_shadow", 24, seq([(0, LIN, PW_STANCE), (4, OQ, PW_DUCK), (8, LIN, dict(PW_DUCK, body=(-48, -10, 0))), (10, EX, PW_RISE), (15, LIN, dict(PW_RISE, body=(14, 22, 0))), (24, IO, PW_STANCE)]))
anim("pw_shadow_q", 14, seq([(0, LIN, PW_STANCE), (2, OQ, dict(PW_DUCK, body=(-30, -10, 0))), (5, EX, PW_RISE), (9, LIN, dict(PW_RISE, body=(14, 22, 0))), (14, IO, PW_STANCE)]))
# ④ 비틀어 치기 (참고 '힘껏 뒤로 젖힌다' 0:16.4~0:18.1): 몸을 뒤로 한껏 비틀며 오른팔을 등 뒤 멀리 당김 → 온몸을 던져 앞으로 곧게 내지름 (10) →
#    그대로 한 바퀴 돌며 오른팔로 바람을 실어 가로로 후려침 (22)
PW_COIL = G(body=(10, 62, 0), rl=PW_RL, ll=PW_LL, look=(-6, -40), sink=0.1, rightArm=HR((0.55, -0.2, 0.81), (0.55, 1.4, 0.62)), leftArm=L_PUNCH)
PW_LUNGE = G(body=(-26, -34, 0), rl=DEEP_RL, ll=DEEP_LL, look=(18, 20), sink=0.16, z=0.4, rightArm=R_PUNCH, leftArm=L_BACK_LO)
PW_SPIN = G(body=(-8, 70, 0), rl=LUNGE_RL2, ll=LUNGE_LL2, look=(6, -36), sink=0.1, z=0.2, rightArm=HR((-0.4, 0.1, -0.91), (-0.6, 1.42, -0.5)), leftArm=L_BELLY)
PW_SWEEP = G(body=(-12, -60, 0), rl=LUNGE_RL2, ll=LUNGE_LL2, look=(8, 30), sink=0.12, z=0.24, rightArm=R_SWING_OUT, leftArm=L_BACK_LO)
anim("pw_twist", 34, seq([(0, LIN, PW_STANCE), (6, OQ, PW_COIL), (8, LIN, dict(PW_COIL, body=(11, 64, 0))), (10, EX, PW_LUNGE), (15, LIN, dict(PW_LUNGE, body=(-24, -30, 0))),
                          (19, IO, PW_SPIN), (22, EX, PW_SWEEP), (26, LIN, dict(PW_SWEEP, body=(-10, -54, 0))), (34, IO, PW_STANCE)]))
anim("pw_twist_q", 14, wstrike(14, [(3, OQ, dict(PW_COIL, body=(6, 40, 0))), (5, EX, PW_LUNGE)], hold_to=9))
anim("pw_twist_air", 16, seq([(0, LIN, PW_AIR0), (2, OQ, AIR(body=(10, 50, 0), look=(0, -30), rightArm=HR((0.55, -0.2, 0.81), (0.55, 1.4, 0.62)), leftArm=L_PUNCH)),
                              (6, EX, AIR(body=(-46, -20, 0), rl=(10, 20, 40), ll=(20, 20, 30), look=(30, 10), rightArm=R_PUNCH, leftArm=L_BACK_LO)),
                              (10, LIN, dict(body=(-44, -18, 0))), (16, IO, PW_STANCE)]))
# ⑤ 하늘 내려찍기 (참고 '목숨을 내놓을 자격은 있겠구나' 0:21~0:25): 웅크렸다 높이 뛰어 몸을 웅크려 돌며 → 두 주먹을 머리 위에서 내리찍으며 떨어짐 (19) →
#    맞고 다시 튀어 오름 → 한 번 더 내리찍음 (34)
PW_TUCK = AIR(body=(-40, 0, 0), rl=(-80, 18, 120), ll=(-70, 18, 110), look=(20, 0), rightArm=R_FLEX, leftArm=L_FLEX)
anim("pw_leap", 44, seq([(0, LIN, PW_STANCE), (3, IO, G(body=(-14, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(6, 0), sink=0.26, rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
                         (6, OQ, PW_TUCK), (12, LIN, dict(PW_TUCK, body=(-60, 0, 0))), (16, IO, PW_SLAM_UP), (19, EX, PW_SLAM_DN),
                         (22, OQ, PW_TUCK), (28, LIN, dict(PW_TUCK, body=(-55, 0, 0))), (31, IO, PW_SLAM_UP), (34, EX, PW_SLAM_DN),
                         (38, LIN, dict(PW_SLAM_DN, body=(-52, 0, 0))), (44, IO, PW_STANCE)]))
anim("pw_leap_air", 30, seq([(0, LIN, PW_AIR0), (3, IO, PW_SLAM_UP), (6, EX, PW_SLAM_DN), (9, OQ, PW_TUCK), (14, LIN, dict(PW_TUCK, body=(-55, 0, 0))),
                             (17, IO, PW_SLAM_UP), (20, EX, PW_SLAM_DN), (24, LIN, dict(PW_SLAM_DN, body=(-52, 0, 0))), (30, IO, PW_STANCE)]))
# ⑥ 바람의 유법 (참고 아이즈 오브 헤븐 1:12~1:16·2:07): 두 팔을 가슴 앞에 X 자로 웅크렸다가 → 활짝 펴며 몸에 바람을 두름
anim("pw_mode", 28, seq([(0, LIN, PW_STANCE), (4, IO, G(body=(-10, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(10, 0), sink=0.18,
                                                         rightArm=HR((0.45, -0.4, -0.8), (-0.12, 1.3, -0.4)), leftArm=HL((-0.45, -0.4, -0.8), (0.12, 1.24, -0.42)))),
                         (10, EX, G(body=(12, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-20, 0), sink=0.06, rightArm=R_SPREAD_UP, leftArm=L_SPREAD_UP)),
                         (20, LIN, G(body=(10, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-16, 0), sink=0.06, rightArm=R_SPREAD_UP, leftArm=L_SPREAD_UP)), (28, IO, PW_STANCE)]))
# ⑦ 신사폭풍 (참고 '투기! 신사폭풍!!' 1:02.4~1:06.5, 66틱): 땅을 짚을 만큼 낮게 웅크림 (4~10) → 일어서며 왼주먹을 앞에, 오른팔을 당겨
#    두 팔을 반대로 돌림 (12~30, 3틱마다 번갈아) → 32에 두 아래팔을 앞으로 나란히 내지르면 가로 회오리가 앞으로 뻗어 나감 → 56까지 버팀 (2틱마다 떨림)
_sd = [(0, LIN, PW_STANCE), (4, IO, G(body=(-40, -10, 0), rl=KNEEL_RL, ll=KNEEL_LL, look=(28, 4), sink=0.3, rightArm=R_GROUND, leftArm=L_KNEE)),
       (10, LIN, G(body=(-42, -10, 0), rl=KNEEL_RL, ll=KNEEL_LL, look=(28, 4), sink=0.3, rightArm=R_GROUND, leftArm=L_KNEE))]
for k, t in enumerate(range(12, 31, 3)):
    _sd.append((t, IO, G(body=(-6, -14 + (k % 2) * 6, 0), rl=DEEP_RL, ll=DEEP_LL, look=(6, 10), sink=0.14, rightArm=R_ROT_A if k % 2 == 0 else R_ROT_B, leftArm=L_ROT_A if k % 2 == 0 else L_ROT_B)))
PW_SAND = G(body=(-14, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(10, 0), sink=0.2, z=0.2, rightArm=R_FOREARM_FWD, leftArm=L_FOREARM_FWD)
_sd.append((32, EX, PW_SAND))
for k, t in enumerate(range(34, 57, 2)):
    _sd.append((t, LIN, dict(PW_SAND, body=(-14 + (k % 2) * 2, (k % 2) * 2 - 1, 0))))
_sd += [(60, IO, G(body=(-6, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(4, 0), sink=0.1, rightArm=R_FLEX, leftArm=L_FLEX)), (66, IO, PW_STANCE)]
anim("pw_sand", 66, seq(_sd))
anim("pw_sand_q", 18, wstrike(18, [(2, IO, G(body=(4, -30, 0), rl=PW_RL, ll=PW_LL, look=(0, 10), sink=0.1, rightArm=R_CHAMBER, leftArm=L_BELLY)),
                                    (5, EX, G(body=(-14, 10, 0), rl=DEEP_RL, ll=DEEP_LL, look=(10, -4), sink=0.14, z=0.22, rightArm=R_FOREARM_FWD, leftArm=L_BACK_LO))], hold_to=13))
anim("pw_sand_air", 22, seq([(0, LIN, PW_AIR0), (3, IO, AIR(body=(10, 0, 0), rightArm=R_ROT_A, leftArm=L_ROT_A)), (6, IO, AIR(body=(10, 0, 0), rightArm=R_ROT_B, leftArm=L_ROT_B)),
                             (8, EX, AIR(body=(-40, 0, 0), rl=(10, 20, 40), ll=(20, 20, 30), look=(26, 0), rightArm=R_FOREARM_FWD, leftArm=L_FOREARM_FWD)),
                             (16, LIN, dict(body=(-38, 0, 0))), (22, IO, PW_STANCE)]))

# ── 각성(바람만을 느낌) 중 기술 ──
# 바람 드릴 (참고 0:45.6~0:46.4 'ドルルル'): 몸을 앞으로 깊게 숙여 왼손바닥으로 바람 고리를 쏨 (6) → 오른주먹에 회오리를 감아 깊게 찔러 넣음 (15~23 드릴)
anim("pw_drill", 30, seq([(0, LIN, PW_STANCE), (3, IO, G(body=(-30, -20, 0), rl=DEEP_RL, ll=DEEP_LL, look=(24, 10), sink=0.16, rightArm=R_CHAMBER, leftArm=L_CHAMBER)),
                          (6, EX, G(body=(-28, -30, 0), rl=DEEP_RL, ll=DEEP_LL, look=(22, 14), sink=0.16, z=0.15, rightArm=R_CHAMBER, leftArm=L_PALM)),
                          (12, IO, G(body=(-20, 30, 0), rl=DEEP_RL, ll=DEEP_LL, look=(16, -12), sink=0.14, rightArm=HR((0.4, -0.65, 0.65), (0.3, 1.1, 0.0)), leftArm=L_BELLY)),
                          (15, EX, G(body=(-30, -26, 0), rl=DEEP_RL, ll=DEEP_LL, look=(24, 12), sink=0.18, z=0.4, rightArm=R_PUNCH, leftArm=L_BACK_LO)),
                          (23, LIN, G(body=(-28, -24, 0), rl=DEEP_RL, ll=DEEP_LL, look=(22, 12), sink=0.18, z=0.4, rightArm=R_PUNCH, leftArm=L_BACK_LO)), (30, IO, PW_STANCE)]))
# 바람 감지 (반격): 두 팔을 낮게 벌리고 고개를 기울여 바람 소리를 들음 → 맞으면 상대 등 뒤로 돌아 손등으로 (pw_sense_hit)
PW_SENSE = G(body=(2, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-6, 0), sink=0.08, rightArm=R_WAIL, leftArm=L_WAIL)
anim("pw_sense", 30, seq([(0, LIN, PW_STANCE), (3, OQ, PW_SENSE), (16, IO, dict(PW_SENSE, head=(-6, 14, 0))), (28, IO, PW_SENSE), (30, IO, PW_STANCE)]))
anim("pw_sense_hit", 18, seq([(0, LIN, PW_SPIN), (4, EX, PW_SWEEP), (10, LIN, dict(PW_SWEEP, body=(-10, -54, 0))), (18, IO, PW_STANCE)]))

# ── 각성 '바람만을 느껴 사물을 보겠다' (64틱, 참고 0:42.8~0:45.2 · 아이즈 오브 헤븐 0:58~1:02): 오른손가락을 두 눈에 대고 왼팔은 옆으로 뻗음 (4) →
#   손가락을 찔러 넣으며 고개가 뒤로 젖혀짐 (10) → 손을 떼고 고개를 듦 (24, 감긴 눈) → 머리 뿔에 바람이 감겨 돌다 (30~44) → 위로 뿜어 오름 (46) → 54 자세
_aw = [(0, LIN, PW_STANCE),
       (4, IO, G(body=(4, -6, 0), rl=PW_RL, ll=PW_LL, look=(8, 4), rightArm=R_EYES, leftArm=L_OUT)),
       (10, EX, G(body=(10, -6, 0), rl=PW_RL, ll=PW_LL, look=(-24, 4), rightArm=R_EYES, leftArm=L_OUT)),
       (22, LIN, G(body=(11, -6, 0), rl=PW_RL, ll=PW_LL, look=(-26, 4), rightArm=R_EYES, leftArm=L_OUT)),
       (26, IO, G(body=(2, 0, 0), rl=PW_RL, ll=PW_LL, look=(-6, 0), rightArm=R_LOOSE, leftArm=L_LOOSE)),
       (44, LIN, G(body=(4, 0, 0), rl=PW_RL, ll=PW_LL, look=(-14, 0), rightArm=R_LOOSE, leftArm=L_LOOSE)),
       (47, EX, G(body=(10, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-30, 0), sink=0.04, rightArm=R_WAIL, leftArm=L_WAIL)),
       (54, IO, PW_STANCE), (64, LIN, PW_STANCE)]
anim("pw_awaken", 64, seq(_aw))

# ── 각성기 '최종 유법' (170틱) — 참고: ASBR '파이널 모드(최종유법)「혼설삽」' 79.3~87.8초를 0.05초(1틱) 단위로 떼어 봄. 우리 틱 = (영상 초 − 79.3) × 20
#   (카메라 구도는 Cutscene "pw_ult" 에 같은 틱으로)
#   0~14  [옆 멀리, 둘 다 보임] 선 채 오른손을 들어 머리 장식 옆을 쥠, 왼팔은 앞으로 늘어뜨림
#   16~20 바람이 머리에 감기며 허리를 40° 숙이고 두 손을 머리에
#   22~30 [만화 칸: 얼굴 앞 아래 왼쪽] 고개를 숙이고 두 손바닥으로 얼굴 양옆을 감쌈
#   30~37 고개를 오른쪽으로 돌리며 오른손이 뿔을 뽑아 쥠 (36 번쩍)
#   40~49 [만화 칸: 앞 아래에서 올려봄] 가슴을 젖히고 턱을 들어 고개가 뒤로 넘어감, 오른팔꿈치를 높이 들어 손은 뒷머리에
#   50    [옆 멀리] 꼿꼿이 서서 오른팔을 머리 위 뒤로 크게 젖혀 뿔 칼날을 던짐 (왼팔은 상대 쪽으로)
#   52    두 팔을 머리 위로 → 54 허리를 깊이 숙이며 → 56~60 머리부터 상대에게 몸을 거의 수평으로 날림 (뿔로 찌름, 왼다리는 뒤로 쭉)
#   62~76 [뒤 낮은 곳에서 떠오른 상대를 올려봄] 바닥에 웅크려 좌우로 틀며 고개로 칼날을 휘두름
#   78~104 일어서서 두 팔을 낮게 벌린 채 고개로 8 자 → 106~118 다시 낮게 웅크려 8 자
#   120   일어섬 → 122~125 [뿔 클로즈업] 고개를 숙여 뿔을 앞으로 (외침) → 126~128 [앞 왼쪽 가까이] 숙인 채 왼팔을 앞으로 뻗고 고개를 오른쪽으로
#   130~138 [상대 쪽 낮은 곳] 꼿꼿이 서서 오른팔꿈치를 머리 위로, 왼주먹은 뒤로 낮게 — 몸을 크게 틀며 두 번 휘두름 (132·138)
#   140~143 [바로 앞 낮게] 다리를 넓게 벌려 깊이 주저앉고 주먹을 무릎에, 고개를 숙여 노려봄
#   144~154 [상대 어깨 너머 높은 곳] 낮게 웅크려 팔을 뒤로 → 156 가슴을 펴고 두 팔을 벌리며 회오리 → 170 자세
R_FIST_SIDE = HR((0.85, -0.45, 0.25), (0.48, 1.0, -0.12))    # 팔꿈치를 바깥으로 벌려 주먹을 허리 옆에
L_FIST_SIDE = HL((-0.85, -0.45, 0.25), (-0.48, 1.0, -0.12))
L_REACH = HL((-0.1, 0.1, -0.99), (-0.12, 1.5, -0.7))           # 왼팔을 앞으로 쭉
L_REACH_LO = HL((-0.1, -0.3, -0.95), (-0.15, 1.15, -0.72))      # 왼팔을 앞 아래로 쭉
R_SWING_WIDE = HR((0.95, 0.15, -0.25), (1.0, 1.45, -0.2))      # 오른팔을 옆으로 크게 휘두름
L_SWING_WIDE = HL((-0.95, 0.15, -0.25), (-1.0, 1.45, -0.2))
L_HANG_FWD = HL((-0.15, -0.95, -0.25), (-0.3, 0.82, -0.3))     # 왼팔을 앞으로 늘어뜨림
R_FRAME2 = HR((0.75, -0.25, -0.6), (0.31, 1.7, -0.2))         # 손바닥을 얼굴 양옆에 (얼굴은 가리지 않게)
L_FRAME2 = HL((-0.75, -0.25, -0.6), (-0.31, 1.7, -0.2))
R_THROW = HR((0.3, 0.85, 0.42), (0.38, 2.2, 0.5))              # 오른팔을 머리 위 뒤로 크게 젖힘 (던지기)
L_POINT = HL((-0.2, -0.45, -0.87), (-0.26, 1.08, -0.6))        # 왼팔을 상대 쪽으로 낮게
R_HORN = HR((0.75, 0.55, -0.35), (0.12, 1.98, -0.08))          # 오른손이 정수리 뿔을 쥠
R_OVER = HR((0.45, 0.75, -0.48), (0.05, 2.02, -0.12))          # 오른팔꿈치를 앞 위로 들어 주먹이 머리 위
R_KNEE = HR((0.6, -0.75, -0.3), (0.42, 0.72, -0.32))           # 주먹을 무릎에
L_KNEE = HL((-0.6, -0.75, -0.3), (-0.42, 0.72, -0.32))
SQUAT_RL, SQUAT_LL = (10, 28, 74), (-10, 28, 74)               # 넓게 벌려 깊이 주저앉음
DIVE_RL, DIVE_LL = (-46, 12, 84), (58, 6, 4)                   # 몸을 날림: 오른무릎을 앞으로 깊게 굽히고 왼다리는 뒤로 쭉 (낮은 런지)
_ul = [(0, LIN, PW_STANCE),
       (4, IO, G(body=(2, -8, 0), rl=PW_RL, ll=PW_LL, look=(6, 4), rightArm=R_TEMPLE_HI, leftArm=L_HANG_FWD)),
       (14, LIN, G(body=(3, -6, 0), rl=PW_RL, ll=PW_LL, look=(10, 2), rightArm=R_TEMPLE_HI, leftArm=L_HANG_FWD)),
       (17, IO, G(body=(-20, -4, 0), rl=PW_RL, ll=PW_LL, look=(14, 0), sink=0.05, rightArm=R_TEMPLE_HI, leftArm=L_TEMPLE_HI)),
       (20, OQ, G(body=(-42, 0, 0), rl=(16, 14, 34), ll=(-16, 14, 34), look=(18, 0), sink=0.16, rightArm=R_TEMPLE_HI, leftArm=L_TEMPLE_HI)),
       (22, IO, G(body=(-8, 0, 0), rl=PW_RL, ll=PW_LL, look=(22, 6), sink=0.08, rightArm=R_FRAME2, leftArm=L_FRAME2)),
       (30, LIN, G(body=(-9, 2, 0), rl=PW_RL, ll=PW_LL, look=(24, 8), sink=0.08, rightArm=R_FRAME2, leftArm=L_FRAME2)),
       (34, IO, G(body=(-6, -8, 0), rl=PW_RL, ll=PW_LL, look=(14, -34), sink=0.08, rightArm=R_HORN, leftArm=L_FRAME2)),
       (37, EX, G(body=(-4, -12, 0), rl=PW_RL, ll=PW_LL, look=(8, -40), sink=0.08, rightArm=R_HORN, leftArm=L_FRAME2)),
       (41, EX, G(body=(8, -14, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-54, -8), sink=0.06, rightArm=R_CROWN, leftArm=L_BELLY)),
       (48, LIN, G(body=(10, -14, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-58, -10), sink=0.06, rightArm=R_CROWN, leftArm=L_BELLY)),
       (50, EX, G(body=(6, -10, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-4, 4), sink=0.05, rightArm=R_THROW, leftArm=L_POINT)),
       (52, IO, G(body=(4, 8, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-14, 0), sink=0.05, rightArm=R_UP_HIGH, leftArm=L_UP_HIGH)),
       (54, IQ, G(body=(-52, -4, 0), rl=LUNGE_RL2, ll=LUNGE_LL2, look=(40, 0), sink=0.2, z=0.35, rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
       (57, OQ, G(body=(-50, -4, 0), rl=DIVE_RL, ll=DIVE_LL, look=(42, 0), sink=0.1, z=0.9, rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
       (61, LIN, G(body=(-54, -2, 0), rl=DIVE_RL, ll=DIVE_LL, look=(46, 0), sink=0.12, z=1.0, rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
       (63, IO, G(body=(-40, 30, 6), rl=KNEEL_RL, ll=KNEEL_LL, look=(30, 36), sink=0.3, rightArm=R_BACK_LO, leftArm=L_SWING_WIDE))]
for k, t in enumerate(range(67, 79, 4)):   # 웅크려 좌우로 틀며 고개로 휘두름
    sg = -1 if k % 2 == 0 else 1
    _ul.append((t, IO, G(body=(-40, 36 * sg, 6 * sg), rl=KNEEL_RL, ll=KNEEL_LL, look=(30, 40 * sg), sink=0.3,
                         rightArm=R_SWING_WIDE if sg < 0 else R_BACK_LO, leftArm=L_BACK_LO if sg < 0 else L_SWING_WIDE)))
_ul.append((82, IO, G(body=(2, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(0, 0), sink=0.1, rightArm=R_WAIL, leftArm=L_WAIL)))
import math as _m
for t in range(85, 119, 3):   # 8 자: 고개 좌우 sin, 위아래 sin 2배 (12틱 주기). 106 부터 다시 낮게 웅크림
    th = (t - 85) / 12.0 * 2 * _m.pi
    low = 0 if t < 104 else min(1.0, (t - 103) / 4)
    yaw, pit = 40 * _m.sin(th), 18 * _m.sin(2 * th)
    _ul.append((t, IO, G(body=(round(2 - 26 * low + 4 * _m.sin(2 * th), 1), round(14 * _m.sin(th), 1), round(-5 * _m.sin(th), 1)), rl=WIDE_RL, ll=WIDE_LL,
                         look=(round(pit + 20 * low, 1), round(yaw - 14 * _m.sin(th), 1)), sink=round(0.1 + 0.2 * low + 0.05 * abs(_m.sin(th)), 3),
                         rightArm=R_WAIL if low < 0.5 else R_BACK_LO, leftArm=L_WAIL if low < 0.5 else L_BACK_LO)))
_ul += [(120, IO, G(body=(2, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-4, 0), sink=0.08, rightArm=R_WAIL, leftArm=L_WAIL)),
        (122, EX, G(body=(-20, -6, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(34, 4), sink=0.12, rightArm=R_CROWN, leftArm=L_BELLY)),
        (125, LIN, G(body=(-22, -6, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(36, 4), sink=0.12, rightArm=R_CROWN, leftArm=L_BELLY)),
        (126, EX, G(body=(-50, -16, 0), rl=DEEP_RL, ll=DEEP_LL, look=(36, -30), sink=0.16, z=0.2, rightArm=R_CROWN, leftArm=L_REACH_LO)),
        (129, LIN, G(body=(-52, -16, 0), rl=DEEP_RL, ll=DEEP_LL, look=(38, -32), sink=0.16, z=0.2, rightArm=R_CROWN, leftArm=L_REACH_LO)),
        (131, IO, G(body=(2, -30, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-8, -20), sink=0.08, rightArm=R_OVER, leftArm=L_BACK_LO)),
        (132, EX, G(body=(0, 34, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-10, 34), sink=0.1, rightArm=R_OVER, leftArm=L_BACK_LO)),
        (135, IO, G(body=(2, 20, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-6, 20), sink=0.08, rightArm=R_OVER, leftArm=L_BACK_LO)),
        (138, EX, G(body=(-4, -46, 0), rl=WIDE_RL, ll=WIDE_LL, look=(8, -34), sink=0.1, rightArm=R_OVER, leftArm=L_SWING_WIDE)),
        (140, OQ, G(body=(-6, 0, 0), rl=SQUAT_RL, ll=SQUAT_LL, look=(14, 0), sink=0.05, rightArm=R_KNEE, leftArm=L_KNEE)),
        (143, LIN, G(body=(-8, 0, 0), rl=SQUAT_RL, ll=SQUAT_LL, look=(16, 0), sink=0.06, rightArm=R_KNEE, leftArm=L_KNEE)),
        (147, IO, G(body=(-30, 0, 0), rl=SQUAT_RL, ll=SQUAT_LL, look=(24, 0), sink=0.04, rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
        (153, LIN, G(body=(-32, 2, 0), rl=SQUAT_RL, ll=SQUAT_LL, look=(26, -2), sink=0.05, rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
        (156, EX, G(body=(12, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-24, 0), sink=0.06, rightArm=R_WAIL, leftArm=L_WAIL)),
        (162, LIN, G(body=(10, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-20, 0), sink=0.06, rightArm=R_WAIL, leftArm=L_WAIL)),
        (170, IO, PW_STANCE)]
anim("pw_ult", 170, seq(_ul))


# ═════════ 기둥 속 사내 · 빛 루트 (참고: 올스타 배틀 R '빛의 기둥 속 사내' 플레이 영상 2:04~3:52 — 자세·기술 원칙만, 이름·연출은 우리 것) ═════════
# 두 아래팔에서 빛나는 칼날이 돋은 검사. 대기 (참고 2:53·3:39): 꼿꼿이 서서 왼손은 허리에, 오른 아래팔(칼날)을 가슴 앞에 비스듬히 세움
R_BLADE = HR((0.35, -0.6, -0.72), (0.12, 1.38, -0.5))          # 오른 아래팔을 가슴 앞에 비스듬히 (칼날이 위로)
L_BLADE = HL((-0.35, -0.6, -0.72), (-0.12, 1.36, -0.5))
R_BLADE_UP = HR((0.55, -0.35, -0.76), (0.18, 1.62, -0.45))      # 아래팔을 세워 얼굴 앞으로 (칼날 자랑)
R_LICK = HR((0.75, -0.2, -0.62), (-0.18, 1.56, -0.42))         # 칼날을 입 앞에 가로로 (혀로 핥음)
R_CUT_IN = HR((-0.45, 0.25, -0.86), (-0.5, 1.62, -0.25))       # 베기 전: 오른팔을 왼어깨 위로 감음
R_CUT_OUT = HR((0.9, -0.25, -0.35), (0.98, 1.05, -0.35))       # 베기 끝: 오른팔을 오른쪽 아래로 쭉
L_CUT_IN = HL((0.45, 0.25, -0.86), (0.5, 1.62, -0.25))
L_CUT_OUT = HL((-0.9, -0.25, -0.35), (-0.98, 1.05, -0.35))
R_CUT_BACK = HR((0.6, 0.3, 0.74), (0.62, 1.68, 0.55))          # 칼날을 뒤로 높이 젖힘 (돌진 전)
R_SKY = HR((0.05, 0.99, -0.1), (0.06, 2.25, -0.12))           # 오른팔을 하늘로 곧게 (칼날이 번쩍)
L_SKY = HL((-0.05, 0.99, -0.1), (-0.06, 2.25, -0.12))
R_LOW_SWEEP = HR((0.75, -0.55, 0.35), (0.85, 0.7, 0.45))       # 낮게 휘둘러 뒤로 쓸고 지나감
L_LOW_SWEEP = HL((-0.75, -0.55, 0.35), (-0.85, 0.7, 0.45))
R_X = HR((-0.3, -0.1, -0.95), (-0.25, 1.45, -0.55))            # 두 팔을 몸 앞에서 X 로 겹침
L_X = HL((0.3, -0.1, -0.95), (0.25, 1.38, -0.55))
R_SPREAD_HI = HR((0.9, 0.35, -0.25), (1.0, 1.65, -0.2))        # 두 팔을 옆 위로 활짝
L_SPREAD_HI = HL((-0.9, 0.35, -0.25), (-1.0, 1.65, -0.2))
R_HAND_FACE = HR((0.45, -0.3, -0.84), (0.05, 1.68, -0.5))      # 손가락을 펴 얼굴 앞에 (등장)
PL_RL, PL_LL = (8, 6, 4), (-10, 6, 8)                          # 꼿꼿이, 다리는 조금만 벌림
PL_STANCE = solved(G(body=(2, -14, 0), rl=PL_RL, ll=PL_LL, look=(-2, 6), rightArm=R_BLADE, leftArm=L_HIP))
anim("stance_pl", 40, seq([(0, LIN, PL_STANCE), (20, IO, dict(body=(3, -14, 0), rightArm=HR((0.35, -0.62, -0.7), (0.12, 1.36, -0.5)))), (40, IO, PL_STANCE)]), loop=True, ret=0)
PL_WALK = dict(body=(2, -8, 0), head=(0, -4, 0), rightArm=R_BLADE, leftArm=L_HIP)
anim("stance_pl_arms", 40, seq([(0, LIN, PL_WALK), (20, IO, dict(body=(3, -8, 0))), (40, IO, PL_WALK)]), loop=True, ret=0)
# 가드: 두 아래팔 칼날을 세워 얼굴 앞에서 X
guard_loop("guard_pl", G(body=(-4, -6, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(6, 0), sink=0.04,
                          rightArm=HR((0.4, -0.35, -0.85), (-0.08, 1.7, -0.45)), leftArm=HL((-0.4, -0.35, -0.85), (0.08, 1.62, -0.47))), dict(body=(-5, -6, 0)))


def lstrike(end, frames, hold_to=None, settle=None):
    fr = [(0, LIN, PL_STANCE)] + frames
    t_hit, _, hit = frames[-1]
    if hold_to: fr.append((hold_to, LIN, hit))
    if settle: fr.append(settle)
    fr.append((end, IO, PL_STANCE))
    return seq(fr)


# ── 평타 (판정 4, 막타 6): 칼날로 베어 나감 — 오른 가로베기 → 왼 되베기 → 머리 위에서 내리베기 → 발의 칼날로 낮게 차 벰 → 두 팔 X 를 펼쳐 벰 (날림) ──
PL_C1 = G(body=(-10, 30, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(8, -16), sink=0.08, z=0.15, rightArm=R_CUT_OUT, leftArm=L_HIP)
anim("pl_1", 10, lstrike(10, [(2, IO, G(body=(0, -30, 0), rl=PL_RL, ll=PL_LL, look=(4, 14), sink=0.04, rightArm=R_CUT_IN, leftArm=L_HIP)), (4, EX, PL_C1)],
                         hold_to=6, settle=(8, IO, dict(PL_C1, body=(-6, 24, 0)))))
PL_C2 = G(body=(-10, -34, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(8, 16), sink=0.08, z=0.15, rightArm=R_BLADE, leftArm=L_CUT_OUT)
anim("pl_2", 10, lstrike(10, [(2, IO, G(body=(-4, 26, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(4, -12), sink=0.06, rightArm=R_BLADE, leftArm=L_CUT_IN)), (4, EX, PL_C2)],
                         hold_to=6, settle=(8, IO, dict(PL_C2, body=(-6, -28, 0)))))
PL_C3 = G(body=(-26, -6, 0), rl=DEEP_RL, ll=DEEP_LL, look=(18, 4), sink=0.14, z=0.2, rightArm=R_DOWN_X, leftArm=L_BACK_LO)
anim("pl_3", 10, lstrike(10, [(2, OQ, G(body=(8, -16, 0), rl=PL_RL, ll=PL_LL, look=(-8, 8), sink=0.04, rightArm=R_UP_HIGH, leftArm=L_HIP)), (4, EX, PL_C3)],
                         hold_to=6, settle=(8, IO, dict(PL_C3, body=(-20, -6, 0)))))
PL_KICK = dict(G(body=(10, 40, 4), rl=(-4, 10, 18), ll=(-4, 10, 18), look=(-10, -30), rightArm=R_BACK_LO, leftArm=L_BACK_LO), rightLeg=(-74, -30, 30, 4))
anim("pl_4", 10, lstrike(10, [(2, IO, dict(G(body=(4, -20, 0), rl=(-4, 10, 18), ll=(-4, 10, 18), look=(0, 10), rightArm=R_BLADE, leftArm=L_HIP), rightLeg=(-50, 0, 8, 90))), (4, EX, PL_KICK)],
                         hold_to=6, settle=(8, IO, dict(PL_KICK, body=(6, 34, 3)))))
PL_XOUT = G(body=(-14, 0, 0), rl=DEEP_RL, ll=DEEP_LL, look=(10, 0), sink=0.14, z=0.25, rightArm=R_CUT_OUT, leftArm=L_CUT_OUT)
anim("pl_5", 17, lstrike(17, [(3, IO, G(body=(6, 0, 0), rl=PL_RL, ll=PL_LL, look=(-4, 0), sink=0.1, rightArm=R_X, leftArm=L_X)), (6, EX, PL_XOUT)],
                         hold_to=10, settle=(13, IO, dict(PL_XOUT, body=(-10, 0, 0)))))
anim("pl_rise", 11, lstrike(11, [   # 띄우기: 낮게 웅크렸다 몸을 펴며 칼날을 아래에서 하늘로 올려 벰
    (2, IO, G(body=(-26, -14, 0), rl=WIDE_RL, ll=WIDE_LL, look=(20, 6), sink=0.24, rightArm=R_LOW_SWEEP, leftArm=L_HIP)),
    (4, EX, _hop(G(body=(5, 16, 0), rl=(6, 6, 2), ll=(-24, 6, 8), look=(-16, -6), rightArm=R_SKY, leftArm=L_BACK_LO), 0.2))], hold_to=7))
PL_AIR0 = solved(AIR(body=(0, -10, 0), rightArm=R_BLADE, leftArm=L_HIP))


def lma(t_hit, end, frames, hold=2):
    fr = [(0, LIN, PL_AIR0)] + frames
    hit = next((p for t, e, p in frames if t == t_hit), None)
    if hit and hold: fr.append((t_hit + hold, LIN, hit))
    fr.append((end, IO, PL_AIR0))
    return seq(fr)


anim("pl_a1", 10, lma(4, 10, [(2, IO, AIR(body=(0, -30, 0), look=(0, 14), rightArm=R_CUT_IN, leftArm=L_HIP)), (4, EX, AIR(body=(-8, 30, 0), look=(6, -14), rightArm=R_CUT_OUT, leftArm=L_HIP))]))
anim("pl_a2", 10, lma(4, 10, [(2, IO, AIR(body=(0, 26, 0), look=(0, -12), rightArm=R_BLADE, leftArm=L_CUT_IN)), (4, EX, AIR(body=(-8, -30, 0), look=(6, 14), rightArm=R_BLADE, leftArm=L_CUT_OUT))]))
anim("pl_a3", 10, lma(4, 10, [(2, IO, AIR(body=(18, 0, 0), look=(-8, 0), rightArm=R_UP_HIGH, leftArm=L_UP_HIGH)),
                              (4, EX, AIR(body=(-26, 0, 0), rl=(10, 20, 40), ll=(20, 20, 30), look=(16, 0), rightArm=R_DOWN_X, leftArm=HL((0.25, -0.5, -0.83), (0.45, 0.85, -0.5))))]))
PL_SLAM_UP = AIR(body=(24, 0, 0), rl=(-60, 18, 90), ll=(-40, 18, 80), look=(-14, 0), rightArm=R_SKY, leftArm=L_SKY)
PL_SLAM_DN = AIR(body=(-56, 0, 0), rl=(30, 18, 30), ll=(22, 18, 24), look=(30, 0), rightArm=R_DOWN_X, leftArm=HL((0.25, -0.5, -0.83), (0.45, 0.85, -0.5)))
anim("pl_slam", 15, seq([(0, LIN, PL_AIR0), (2, OQ, PL_SLAM_UP), (4, EX, PL_SLAM_DN), (9, LIN, dict(body=(-52, 0, 0))), (15, IO, PL_STANCE)]))

# ── 기술 ──
# ① 빛 칼날 베기 (참고 2:24~2:25 '切断'): 오른팔을 왼어깨 위로 감고 → 5 대각선으로 크게 내리벰 → 왼팔로 감아 → 11 반대로 올려벰
PL_CUT_A = G(body=(-18, 34, 0), rl=DEEP_RL, ll=DEEP_LL, look=(14, -16), sink=0.14, z=0.25, rightArm=R_DOWN_X, leftArm=L_HIP)
PL_CUT_B = G(body=(-6, -40, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(4, 18), sink=0.08, z=0.3, rightArm=R_BACK_LO, leftArm=HL((-0.75, 0.45, -0.48), (-0.85, 1.85, -0.35)))
anim("pl_cut", 24, seq([(0, LIN, PL_STANCE), (3, OQ, G(body=(4, -34, 0), rl=PL_RL, ll=PL_LL, look=(-2, 16), sink=0.06, rightArm=R_CUT_IN, leftArm=L_HIP)), (5, EX, PL_CUT_A),
                        (8, LIN, dict(PL_CUT_A, body=(-16, 30, 0))), (9, IO, G(body=(-12, 20, 0), rl=DEEP_RL, ll=DEEP_LL, look=(10, -8), sink=0.12, z=0.25, rightArm=R_BACK_LO, leftArm=L_CUT_IN)),
                        (11, EX, PL_CUT_B), (16, LIN, dict(PL_CUT_B, body=(-4, -36, 0))), (24, IO, PL_STANCE)]))
anim("pl_cut_q", 10, lstrike(10, [(2, OQ, G(body=(4, -34, 0), rl=PL_RL, ll=PL_LL, look=(-2, 16), sink=0.06, rightArm=R_CUT_IN, leftArm=L_HIP)), (4, EX, PL_CUT_A)], hold_to=7))
anim("pl_cut_air", 14, seq([(0, LIN, PL_AIR0), (2, OQ, AIR(body=(10, -30, 0), look=(0, 14), rightArm=R_CUT_IN, leftArm=L_HIP)),
                            (5, EX, AIR(body=(-40, 30, 0), rl=(10, 20, 40), ll=(20, 20, 30), look=(24, -14), rightArm=R_DOWN_X, leftArm=L_BACK_LO)),
                            (9, LIN, dict(body=(-36, 26, 0))), (14, IO, PL_STANCE)]))
# ② 칼날 받아치기: 칼날을 가로로 눕혀 들고 노려봄 (0.8초) → 맞으면 상대를 꿰뚫듯 지나가 등 뒤에서 벰 (pl_counter_hit)
PL_CTR = G(body=(-2, -30, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(4, 22), sink=0.06, rightArm=R_LICK, leftArm=L_HIP)
anim("pl_counter", 24, seq([(0, LIN, PL_STANCE), (3, OQ, PL_CTR), (18, LIN, dict(PL_CTR, body=(-3, -32, 0))), (24, IO, PL_STANCE)]))
PL_THRU = G(body=(-24, 30, 0), rl=DEEP_RL, ll=DEEP_LL, look=(16, -20), sink=0.18, z=0.3, rightArm=R_LOW_SWEEP, leftArm=L_BACK_LO)
anim("pl_counter_hit", 16, seq([(0, LIN, PL_CTR), (2, IO, G(body=(-20, -20, 0), rl=DEEP_RL, ll=DEEP_LL, look=(14, 10), sink=0.16, rightArm=R_CUT_IN, leftArm=L_BACK_LO)),
                                (4, EX, PL_THRU), (10, LIN, dict(PL_THRU, body=(-20, 26, 0))), (16, IO, PL_STANCE)]))
anim("pl_slip", 10, seq([(0, LIN, PL_STANCE), (2, OQ, G(body=(10, -20, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-6, 10), sink=0.14, rightArm=R_BLADE_UP, leftArm=L_BACK_LO)),
                         (6, LIN, G(body=(8, -18, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-4, 8), sink=0.12, rightArm=R_BLADE_UP, leftArm=L_BACK_LO)), (10, IO, PL_STANCE)]))
# ③ 발의 칼날 (참고 2:44 · 3:00 '足のサーベル'): 낮게 웅크려 손을 짚고 → 8 몸을 돌리며 칼날 돋은 다리로 낮게 휘둘러 띄움
PL_LEG_CH = dict(G(body=(-30, -40, 0), rl=WIDE_RL, ll=WIDE_LL, look=(22, 20), sink=0.3, rightArm=R_LOW_SWEEP, leftArm=HL((-0.3, -0.85, -0.42), (-0.3, 0.6, -0.55))))
PL_LEG = dict(G(body=(-20, 60, -10), rl=(-4, 14, 40), ll=(-4, 14, 40), look=(16, -40), sink=0.2, rightArm=R_BACK_LO, leftArm=HL((-0.3, -0.85, -0.42), (-0.3, 0.6, -0.55))), rightLeg=(-62, -40, 40, 2))
anim("pl_leg", 20, seq([(0, LIN, PL_STANCE), (4, IO, PL_LEG_CH), (8, EX, PL_LEG), (12, LIN, dict(PL_LEG, body=(-18, 70, -8))), (20, IO, PL_STANCE)]))
anim("pl_leg_q", 10, lstrike(10, [(2, IO, PL_LEG_CH), (4, EX, PL_LEG)], hold_to=6))
anim("pl_leg_air", 14, seq([(0, LIN, PL_AIR0), (2, OQ, AIR(body=(20, 0, 0), rl=(-100, 10, 10), ll=(10, 10, 40), look=(-12, 0), rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
                            (5, EX, AIR(body=(-30, 0, 0), rl=(-10, 10, 0), ll=(20, 10, 50), look=(20, 0), rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
                            (9, LIN, dict(body=(-26, 0, 0))), (14, IO, PL_STANCE)]))
# ④ 두 동강 (참고 2:42 '真っ二つ'): 낮게 파고들어 왼손으로 멱살 (pl_grab, 6) → 오른 칼날로 두 번 (6·12) → 칼날을 하늘로 올렸다 20 내리그어 날림 (pl_grab_hit)
PL_GRAB = G(body=(-22, -10, 0), rl=DEEP_RL, ll=DEEP_LL, look=(16, 4), sink=0.16, z=0.25, rightArm=R_BACK_LO, leftArm=HL((-0.1, -0.1, -0.99), (-0.05, 1.4, -0.66)))
anim("pl_grab", 14, seq([(0, LIN, PL_STANCE), (2, OQ, G(body=(-30, -10, 0), rl=DEEP_RL, ll=DEEP_LL, look=(22, 4), sink=0.2, rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
                         (6, EX, PL_GRAB), (10, LIN, PL_GRAB), (14, IO, PL_STANCE)]))
L_HOLD = HL((-0.1, -0.1, -0.99), (-0.05, 1.4, -0.66))
_gh = [(0, LIN, PL_GRAB)]
for k, t in enumerate((6, 12)):
    _gh += [(t - 3, IO, G(body=(-4, -30, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(0, 14), sink=0.06, rightArm=R_CUT_IN if k == 0 else R_CUT_OUT, leftArm=L_HOLD)),
            (t, EX, G(body=(-12, 30, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(8, -14), sink=0.08, z=0.1, rightArm=R_CUT_OUT if k == 0 else R_CUT_IN, leftArm=L_HOLD))]
_gh += [(16, IO, G(body=(10, -8, 0), rl=PL_RL, ll=PL_LL, look=(-16, 4), sink=0.04, rightArm=R_SKY, leftArm=L_HOLD)),
        (20, EX, G(body=(-34, -4, 0), rl=DEEP_RL, ll=DEEP_LL, look=(24, 2), sink=0.18, z=0.3, rightArm=R_DOWN_X, leftArm=L_BACK_LO)),
        (25, LIN, G(body=(-30, -4, 0), rl=DEEP_RL, ll=DEEP_LL, look=(22, 2), sink=0.18, z=0.3, rightArm=R_DOWN_X, leftArm=L_BACK_LO)), (30, IO, PL_STANCE)]
anim("pl_grab_hit", 30, seq(_gh))
anim("pl_grab_air", 14, seq([(0, LIN, PL_AIR0), (2, OQ, AIR(body=(20, 0, 0), look=(-10, 0), rightArm=R_SKY, leftArm=L_BACK_LO)),
                             (6, EX, AIR(body=(-60, 0, 0), rl=(20, 18, 30), ll=(30, 18, 20), look=(40, 0), rightArm=R_DOWN_X, leftArm=L_HOLD)),
                             (10, LIN, dict(body=(-56, 0, 0))), (14, IO, PL_STANCE)]))
# ⑤ 내리꽂기 (참고 3:02 '地面に叩きつけてやろう'): 웅크렸다 높이 뛰어 → 정점에서 두 칼날을 머리 위로 → 14 내리꽂아 땅을 가름
anim("pl_drop", 26, seq([(0, LIN, PL_STANCE), (2, IO, G(body=(-20, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(14, 0), sink=0.24, rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
                         (5, OQ, AIR(body=(10, 0, 0), rl=(-60, 14, 90), ll=(-30, 14, 70), look=(-10, 0), rightArm=R_BACK_LO, leftArm=L_BACK_LO)),
                         (10, IO, PL_SLAM_UP), (14, EX, PL_SLAM_DN), (16, LIN, G(body=(-40, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(28, 0), sink=0.3, rightArm=R_DOWN_X, leftArm=HL((0.25, -0.5, -0.83), (0.45, 0.85, -0.5)))),
                         (21, LIN, G(body=(-38, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(26, 0), sink=0.3, rightArm=R_DOWN_X, leftArm=HL((0.25, -0.5, -0.83), (0.45, 0.85, -0.5)))), (26, IO, PL_STANCE)]))
anim("pl_drop_air", 14, seq([(0, LIN, PL_AIR0), (2, OQ, PL_SLAM_UP), (6, EX, PL_SLAM_DN), (10, LIN, dict(body=(-52, 0, 0))), (14, IO, PL_STANCE)]))
# ⑥ 빛의 유법 (참고 3:39 '我がモードは光'): 두 칼날을 가슴 앞에서 X 로 겹쳤다가 → 10 활짝 펼치며 칼날이 빛남
anim("pl_mode", 20, seq([(0, LIN, PL_STANCE), (4, IO, G(body=(-6, 0, 0), rl=PL_RL, ll=PL_LL, look=(6, 0), sink=0.06, rightArm=R_X, leftArm=L_X)),
                         (8, LIN, G(body=(-8, 0, 0), rl=PL_RL, ll=PL_LL, look=(8, 0), sink=0.08, rightArm=R_X, leftArm=L_X)),
                         (10, EX, G(body=(10, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-14, 0), sink=0.06, rightArm=R_SPREAD_HI, leftArm=L_SPREAD_HI)),
                         (15, LIN, G(body=(9, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-12, 0), sink=0.06, rightArm=R_SPREAD_HI, leftArm=L_SPREAD_HI)), (20, IO, PL_STANCE)]))
# ⑦ 빛 칼날 질주 (참고 3:41~3:43): 칼날을 뒤로 높이 젖히고 몸을 낮춤 → 6~12 땅을 박차 앞으로 내달리며 (팔은 뒤로) → 14 지나치며 크게 가로 벰
PL_RUSH_CH = G(body=(-30, -20, 0), rl=DEEP_RL, ll=DEEP_LL, look=(24, 10), sink=0.2, rightArm=R_CUT_BACK, leftArm=L_BACK_LO)
PL_RUSH_GO = G(body=(-44, -10, 0), rl=(-40, 8, 50), ll=(40, 8, 10), look=(36, 4), sink=0.1, z=0.2, rightArm=R_CUT_BACK, leftArm=L_BACK_LO)
PL_RUSH_CUT = G(body=(-22, 40, 0), rl=DEEP_RL, ll=DEEP_LL, look=(16, -24), sink=0.2, z=0.3, rightArm=R_LOW_SWEEP, leftArm=L_BACK_LO)
anim("pl_rush", 24, seq([(0, LIN, PL_STANCE), (4, IO, PL_RUSH_CH), (6, OQ, PL_RUSH_GO), (12, LIN, PL_RUSH_GO), (14, EX, PL_RUSH_CUT),
                         (18, LIN, dict(PL_RUSH_CUT, body=(-20, 36, 0))), (24, IO, PL_STANCE)]))
anim("pl_rush_q", 12, seq([(0, LIN, PL_STANCE), (2, OQ, PL_RUSH_GO), (6, EX, PL_RUSH_CUT), (8, LIN, PL_RUSH_CUT), (12, IO, PL_STANCE)]))
anim("pl_rush_air", 14, seq([(0, LIN, PL_AIR0), (2, OQ, AIR(body=(-30, -10, 0), look=(24, 4), rightArm=R_CUT_BACK, leftArm=L_BACK_LO)),
                             (6, EX, AIR(body=(-40, 40, 0), rl=(10, 20, 40), ll=(20, 20, 30), look=(24, -24), rightArm=R_LOW_SWEEP, leftArm=L_BACK_LO)),
                             (10, LIN, dict(body=(-36, 36, 0))), (14, IO, PL_STANCE)]))
# 각성 ⑥ 빛의 반사 (참고 2:43.5): 두 칼날을 머리 위로 모아 들어 빛을 모았다가 → 8 번쩍 (둘레가 눈이 멂)
anim("pl_flash", 20, seq([(0, LIN, PL_STANCE), (4, IO, G(body=(10, 0, 0), rl=PL_RL, ll=PL_LL, look=(-20, 0), sink=0.02, rightArm=R_SKY, leftArm=L_SKY)),
                          (8, EX, G(body=(14, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-24, 0), sink=0.04, rightArm=R_SPREAD_HI, leftArm=L_SPREAD_HI)),
                          (14, LIN, G(body=(12, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-20, 0), sink=0.04, rightArm=R_SPREAD_HI, leftArm=L_SPREAD_HI)), (20, IO, PL_STANCE)]))

# ── 각성 '빛 칼날' (64틱, 참고 2:10~2:12.5 등장 + 3:39 칼날 클로즈업): 고개를 숙이며 오른손을 펴 얼굴 앞에 (6~24) → 26 손을 거두며 두 팔을 아래로 내뻗음 —
#    아래팔에서 칼날이 번쩍 돋음 → 32~50 오른 칼날을 세워 얼굴 앞에 비춰 봄 → 56 자세
_la = [(0, LIN, PL_STANCE),
       (6, IO, G(body=(-4, -10, 0), rl=PL_RL, ll=PL_LL, look=(14, 6), rightArm=R_HAND_FACE, leftArm=L_HIP)),
       (24, LIN, G(body=(-5, -10, 0), rl=PL_RL, ll=PL_LL, look=(16, 6), rightArm=R_HAND_FACE, leftArm=L_HIP)),
       (27, EX, G(body=(8, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-16, 0), sink=0.06, rightArm=R_LOW_SWEEP, leftArm=L_LOW_SWEEP)),
       (31, LIN, G(body=(9, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-18, 0), sink=0.06, rightArm=R_LOW_SWEEP, leftArm=L_LOW_SWEEP)),
       (36, IO, G(body=(0, -16, 0), rl=PL_RL, ll=PL_LL, look=(4, 10), rightArm=R_BLADE_UP, leftArm=L_HIP)),
       (50, LIN, G(body=(1, -18, 0), rl=PL_RL, ll=PL_LL, look=(6, 12), rightArm=R_BLADE_UP, leftArm=L_HIP)),
       (56, IO, PL_STANCE), (64, LIN, PL_STANCE)]
anim("pl_awaken", 64, seq(_la))

# ── 각성기 '섬광 난도' (100틱) — 참고: ASBR 카즈 '모드「휘채활도」' 3:39.6~3:44.6 을 1틱(0.05초) 단위로 떼어 봄. 우리 틱 = (영상 초 − 219.6) × 20
#   (카메라 구도는 Cutscene "pl_ult". 서버가 상대를 앞 3칸에 세우고, 28~31 에 2칸 앞으로 파고들고 52~66 에 상대를 꿰뚫고 지나가 상대 뒤 2칸에 섬)
#   0~4   [옆] 자세에서 살짝 몸을 낮춤
#   6~10  [가슴 앞 아래] 오른 아래팔을 세워 칼날을 보임
#   11~25 [얼굴 아주 가까이] 칼날을 입 앞에 가로로 들고 혀로 핥음 (반짝)
#   26~31 [옆 멀리] 칼날을 뒤로 젖히고 숙여 내달림
#   32~48 [옆] 거대한 빛의 호로 좌우 번갈아 4틱마다 벰
#   52~62 [낮게 앞] 깊게 웅크려 낮게 쓸어 벰 → 66 낮게 꿰뚫고 지나감
#   70~78 [앞 아래] 상대를 등지고 꼿꼿이 서서 오른 칼날을 하늘로 → 80 내림
#   82~94 [앞] 천천히 걸어 나오는 등 뒤에서 상대가 늦게 베임 (82·86·90, 94 날림)
PL_ULT_SLASH = lambda sg: G(body=(-14, 34 * sg, 4 * sg), rl=DEEP_RL, ll=DEEP_LL, look=(8, -20 * sg), sink=0.12, z=0.2,
                            rightArm=R_CUT_OUT if sg > 0 else R_CUT_IN, leftArm=L_CUT_IN if sg > 0 else L_CUT_OUT)
_lu = [(0, LIN, PL_STANCE),
       (3, IO, G(body=(-10, -16, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(8, 8), sink=0.1, rightArm=R_BLADE, leftArm=L_HIP)),
       (7, IO, G(body=(-2, -18, 0), rl=PL_RL, ll=PL_LL, look=(-4, 10), rightArm=R_BLADE_UP, leftArm=L_HIP)),
       (11, IO, G(body=(2, -14, 0), rl=PL_RL, ll=PL_LL, look=(6, 10), rightArm=R_LICK, leftArm=L_HIP)),
       (25, LIN, G(body=(3, -14, 0), rl=PL_RL, ll=PL_LL, look=(8, 12), rightArm=R_LICK, leftArm=L_HIP)),
       (28, OQ, PL_RUSH_GO), (31, LIN, PL_RUSH_GO)]
for k, t in enumerate(range(32, 49, 4)):   # 좌우 번갈아 크게 벰
    sg = 1 if k % 2 == 0 else -1
    _lu += [(t, EX, PL_ULT_SLASH(sg)), (t + 2, LIN, PL_ULT_SLASH(sg))]
_lu += [(53, IO, G(body=(-30, -30, 0), rl=WIDE_RL, ll=WIDE_LL, look=(22, 16), sink=0.3, rightArm=R_CUT_BACK, leftArm=L_BACK_LO)),
        (56, EX, G(body=(-34, 40, 0), rl=WIDE_RL, ll=WIDE_LL, look=(26, -24), sink=0.34, z=0.2, rightArm=R_LOW_SWEEP, leftArm=L_LOW_SWEEP)),
        (62, LIN, G(body=(-32, 36, 0), rl=WIDE_RL, ll=WIDE_LL, look=(24, -22), sink=0.34, z=0.2, rightArm=R_LOW_SWEEP, leftArm=L_LOW_SWEEP)),
        (66, OQ, PL_RUSH_GO),
        (70, IO, G(body=(4, 0, 0), rl=PL_RL, ll=PL_LL, look=(-14, 0), rightArm=R_SKY, leftArm=L_LOOSE)),
        (78, LIN, G(body=(5, 0, 0), rl=PL_RL, ll=PL_LL, look=(-16, 0), rightArm=R_SKY, leftArm=L_LOOSE)),
        (82, IO, G(body=(2, 0, 0), rl=PL_RL, ll=PL_LL, look=(0, 0), rightArm=R_LOOSE, leftArm=L_LOOSE)),
        (94, LIN, G(body=(2, 0, 0), rl=PL_RL, ll=PL_LL, look=(-2, 0), rightArm=R_LOOSE, leftArm=L_LOOSE)),
        (100, IO, PL_STANCE)]
anim("pl_ult", 100, seq(_lu))

def _low_full(d):
    """자세 전체(몸·머리·팔·다리)의 가장 낮은 점 높이 (bodyPos 0 기준, 블록). 렌더러 worldVerts 와 같은 계산 — 누운 자세를 땅에 붙일 때"""
    import numpy as _np, math as _m
    def R3(p, y, r):
        p, y, r = _m.radians(p), _m.radians(y), _m.radians(r)
        Rx = _np.array([[1, 0, 0], [0, _m.cos(p), -_m.sin(p)], [0, _m.sin(p), _m.cos(p)]])
        Ry = _np.array([[_m.cos(y), 0, _m.sin(y)], [0, 1, 0], [-_m.sin(y), 0, _m.cos(y)]])
        Rz = _np.array([[_m.cos(r), -_m.sin(r), 0], [_m.sin(r), _m.cos(r), 0], [0, 0, 1]])
        return Rz @ Ry @ Rx
    MODEL = dict(head=((0, 0, 0), (-4, -8, -4), (8, 8, 8)), body=((0, 0, 0), (-4, 0, -2), (8, 12, 4)),
                 rightArm=((-5, 2, 0), (-3, -2, -2), (4, 12, 4)), leftArm=((5, 2, 0), (-1, -2, -2), (4, 12, 4)),
                 rightLeg=((-1.9, 12, 0), (-2, 0, -2), (4, 12, 4)), leftLeg=((1.9, 12, 0), (-2, 0, -2), (4, 12, 4)))
    W = R3(*d["body"][:3])
    low = 9.9
    for part, (piv, o, sz) in MODEL.items():
        v = d.get(part, (0, 0, 0, 0)) if part != "body" else (0, 0, 0)
        R = R3(v[0], v[1], v[2])
        b = _m.radians(v[3]) if part not in ("head", "body") and len(v) > 3 else 0
        RB = _np.array([[1, 0, 0], [0, _m.cos(b), -_m.sin(b)], [0, _m.sin(b), _m.cos(b)]])
        mid = _np.array([o[0] + sz[0] / 2, o[1] + sz[1] / 2, o[2] + sz[2] / 2])
        for x in (o[0], o[0] + sz[0]):
            for y in (o[1], o[1] + sz[1] / 2, o[1] + sz[1]):
                for zz in (o[2], o[2] + sz[2]):
                    q = _np.array([x, y, zz], float)
                    if b and y > mid[1] - 1e-6 and part not in ("head", "body"): q = RB @ (q - mid) + mid
                    q = R @ q + _np.array(piv)
                    w = _np.array([-q[0], -q[1], q[2]]) / 16 + _np.array([0, 1.501, 0])
                    w = W @ (w - _np.array([0, 0.7, 0])) + _np.array([0, 0.7, 0])
                    low = min(low, w[1])
    return low


def ground(d, lift=0.0):
    """자세 전체를 땅에 붙임 (가장 낮은 점 = 땅 + lift)"""
    out = dict(d)
    bp = out.get("bodyPos", (0, 0, 0))
    out["bodyPos"] = (bp[0], round(-_low_full(out) + lift, 3), bp[2])
    return out


# ═════════ 완전생물 (뱀파이어 4단계, 참고: 올스타 배틀 R 카즈 플레이 영상 2:53~3:51 — 변신·날개·파문·생물 창조·변형 팔. 자세·기술 원칙만, 이름·연출은 우리 것) ═════════
# 대기 (참고 3:24 · 3:51): 가슴을 펴고 꼿꼿이, 왼손은 허리에 얹고 오른손은 힘을 빼 앞으로 살짝 — 거만하게 내려다봄
R_EASY = HR((0.22, -0.95, -0.2), (0.32, 0.78, -0.3))            # 오른팔 힘 빼고 조금 앞으로
R_SIDE = HR((0.98, 0.05, -0.15), (1.32, 1.42, -0.2))            # 오른팔을 옆으로 곧게 (변형 팔이 뻗음)
R_SIDE_BACK = HR((0.75, 0.05, 0.65), (1.0, 1.4, 0.5))           # 오른팔을 뒤로 젖힘 (휘두르기 전)
R_ACROSS = HR((-0.6, 0.0, -0.8), (-0.85, 1.35, -0.5))           # 오른팔이 몸 앞을 가로질러 왼쪽으로
R_GROUND = HR((0.25, -0.75, -0.62), (0.3, 0.12, -0.62))         # 손바닥을 땅에
L_GROUND = HL((-0.25, -0.75, -0.62), (-0.3, 0.12, -0.62))
R_PALM = HR((0.08, -0.05, -1), (0.1, 1.38, -0.68))              # 손바닥 장타 (곧게)
L_PALM = HL((-0.08, -0.05, -1), (-0.1, 1.38, -0.68))
R_FACE = HR((0.35, -0.45, -0.82), (0.06, 1.62, -0.36))          # 두 손을 얼굴(가면)에
L_FACE = HL((-0.35, -0.45, -0.82), (-0.06, 1.62, -0.36))
R_WIDE_LO = HR((0.85, -0.5, 0.15), (1.0, 0.85, 0.1))            # 두 팔을 아래로 벌림 (바-앙)
L_WIDE_LO = HL((-0.85, -0.5, 0.15), (-1.0, 0.85, 0.1))
R_CHEST = HR((0.3, -0.7, -0.65), (-0.05, 1.15, -0.35))          # 웅크려 가슴을 감쌈
L_CHEST = HL((-0.3, -0.7, -0.65), (0.05, 1.15, -0.35))
UL_RL, UL_LL = (6, 8, 4), (-12, 8, 8)
UL_STANCE = solved(G(body=(4, -10, 0), rl=UL_RL, ll=UL_LL, look=(-6, 4), rightArm=R_EASY, leftArm=L_HIP))
anim("stance_ul", 40, seq([(0, LIN, UL_STANCE), (20, IO, dict(body=(5, -10, 0), rightArm=HR((0.22, -0.95, -0.24), (0.3, 0.8, -0.34)))), (40, IO, UL_STANCE)]), loop=True, ret=0)
UL_WALK = dict(body=(4, -6, 0), head=(-4, -2, 0), rightArm=R_EASY, leftArm=L_HIP)
anim("stance_ul_arms", 40, seq([(0, LIN, UL_WALK), (20, IO, dict(body=(5, -6, 0))), (40, IO, UL_WALK)]), loop=True, ret=0)
UL_AIR0 = solved(AIR(body=(0, -8, 0), rightArm=R_EASY, leftArm=L_HIP))


def ustrike(end, frames, hold_to=None, settle=None):
    fr = [(0, LIN, UL_STANCE)] + frames
    t_hit, _, hit = frames[-1]
    if hold_to: fr.append((hold_to, LIN, hit))
    if settle: fr.append(settle)
    fr.append((end, IO, UL_STANCE))
    return seq(fr)


# ② 날개 강습 (참고 3:03 이륙 · 3:33.5 날아드는 발차기): 웅크려 날개를 펼침 (3) → 6 비스듬히 날아오름 → 12~16 정점에서 몸을 뒤집어 →
#    18 두 발을 모아 비스듬히 내리꽂음 (24 착지)
UL_CROUCH = G(body=(-24, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(18, 0), sink=0.26, rightArm=R_BACK_LO, leftArm=L_BACK_LO)
UL_RISE = AIR(body=(-20, 0, 0), rl=(30, 10, 10), ll=(24, 10, 20), look=(10, 0), rightArm=R_WIDE_LO, leftArm=L_WIDE_LO)
UL_DIVE = AIR(body=(-62, 0, 0), rl=(40, 8, 4), ll=(34, 8, 10), look=(40, 0), rightArm=R_BACK_LO, leftArm=L_BACK_LO)
UL_KICK = AIR(body=(30, 0, 0), rl=(-80, 6, 0), ll=(-60, 6, 30), look=(-30, 0), rightArm=R_WIDE_LO, leftArm=L_WIDE_LO)
anim("ul_wing", 30, seq([(0, LIN, UL_STANCE), (3, IO, UL_CROUCH), (6, OQ, UL_RISE), (12, LIN, dict(UL_RISE, body=(-26, 0, 0))),
                         (15, IO, UL_DIVE), (18, EX, UL_KICK), (23, LIN, UL_KICK),
                         (26, IO, G(body=(-16, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(12, 0), sink=0.2, rightArm=R_WIDE_LO, leftArm=L_WIDE_LO)), (30, IO, UL_STANCE)]))
anim("ul_wing_air", 16, seq([(0, LIN, UL_AIR0), (2, IO, UL_DIVE), (5, EX, UL_KICK), (11, LIN, UL_KICK), (16, IO, UL_STANCE)]))
# 평타 중: 날개로 양옆을 후려침 (몸을 숙였다 두 팔을 펴며)
anim("ul_wing_q", 12, ustrike(12, [(2, IO, G(body=(-14, 0, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(10, 0), sink=0.1, rightArm=R_CHEST, leftArm=L_CHEST)),
                                   (4, EX, G(body=(12, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-12, 0), sink=0.06, rightArm=R_SPREAD_HI, leftArm=L_SPREAD_HI))], hold_to=7))
# ③ 파문 역류 (참고 3:21 · 3:24.5 · 3:27.5 파랗게 튀는 불꽃): 파고들어 좌우 잽 넷 (4·7·10·13) → 18 깊게 내딛으며 손바닥 장타
UL_JAB_R = G(body=(-10, 26, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(6, -20), sink=0.1, z=0.2, rightArm=R_THRUST, leftArm=L_CHAMBER)
UL_JAB_L = G(body=(-10, -26, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(6, 20), sink=0.1, z=0.2, rightArm=R_CHAMBER, leftArm=L_THRUST)
UL_PALM = G(body=(-18, 20, 0), rl=DEEP_RL, ll=DEEP_LL, look=(12, -16), sink=0.16, z=0.3, rightArm=R_PALM, leftArm=L_BACK_LO)
_ur = [(0, LIN, UL_STANCE), (2, IO, G(body=(-16, 0, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(12, 0), sink=0.12, rightArm=R_CHAMBER, leftArm=L_CHAMBER))]
for k, t in enumerate((4, 7, 10, 13)):
    _ur += [(t, EX, UL_JAB_R if k % 2 == 0 else UL_JAB_L)]
_ur += [(16, IO, G(body=(-6, -30, 0), rl=DEEP_RL, ll=DEEP_LL, look=(4, 20), sink=0.14, rightArm=R_CHAMBER, leftArm=L_BACK_LO)), (18, EX, UL_PALM),
        (24, LIN, dict(UL_PALM, body=(-16, 18, 0))), (30, IO, UL_STANCE)]
anim("ul_ripple", 30, seq(_ur))
anim("ul_ripple_q", 10, ustrike(10, [(2, IO, G(body=(-8, -20, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(4, 14), sink=0.08, rightArm=R_CHAMBER, leftArm=L_HIP)), (4, EX, UL_JAB_R)], hold_to=7))
anim("ul_ripple_air", 14, seq([(0, LIN, UL_AIR0), (2, OQ, AIR(body=(16, 0, 0), rl=(-110, 8, 0), ll=(10, 8, 40), look=(-10, 0), rightArm=R_UP_HIGH, leftArm=L_BACK_LO)),
                               (5, EX, AIR(body=(-30, 0, 0), rl=(-10, 8, 0), ll=(20, 8, 50), look=(20, 0), rightArm=R_PALM, leftArm=L_BACK_LO)),
                               (9, LIN, dict(body=(-26, 0, 0))), (14, IO, UL_STANCE)]))
# ④ 생명 창조 · 무리 (참고 3:09 · 3:14~3:19 상대 발밑에서 생물이 솟고 기어 붙음): 웅크려 오른손바닥을 땅에 꽂음 (6) → 버팀 → 일어섬
UL_SWARM = G(body=(-40, -10, 0), rl=WIDE_RL, ll=WIDE_LL, look=(30, 6), sink=0.32, rightArm=R_GROUND, leftArm=L_BACK_LO)
anim("ul_swarm", 24, seq([(0, LIN, UL_STANCE), (3, OQ, G(body=(6, -16, 0), rl=UL_RL, ll=UL_LL, look=(-8, 8), rightArm=R_UP_HIGH, leftArm=L_HIP)),
                          (6, EX, UL_SWARM), (16, LIN, dict(UL_SWARM, body=(-38, -10, 0))), (24, IO, UL_STANCE)]))
anim("ul_swarm_q", 10, ustrike(10, [(2, IO, G(body=(4, -16, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(-6, 8), rightArm=R_UP_HIGH, leftArm=L_HIP)), (4, EX, UL_SWARM)], hold_to=7))
anim("ul_swarm_air", 14, seq([(0, LIN, UL_AIR0), (2, OQ, AIR(body=(10, 0, 0), look=(-8, 0), rightArm=R_SPREAD_HI, leftArm=L_SPREAD_HI)),
                              (5, EX, AIR(body=(-24, 0, 0), look=(26, 0), rightArm=R_WIDE_LO, leftArm=L_WIDE_LO)), (10, LIN, dict(body=(-20, 0, 0))), (14, IO, UL_STANCE)]))
# ⑤ 변형 팔 (참고 3:30.5~3:34 오른팔이 가시 돋은 붉은 거대한 팔로 늘어나 땅을 쓸며 후림): 몸을 왼쪽으로 감아 오른팔을 뒤로 (4) →
#    8 팔이 늘어나며 크게 가로로 후림 → 14 몸 앞을 지나 왼쪽까지 → 20 거둠
UL_ARM_WIND = G(body=(-6, -46, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(4, 30), sink=0.1, rightArm=R_SIDE_BACK, leftArm=L_HIP)
UL_ARM_SWEEP = G(body=(-14, 10, 0), rl=DEEP_RL, ll=DEEP_LL, look=(8, -6), sink=0.16, z=0.2, rightArm=R_SIDE, leftArm=L_BACK_LO)
UL_ARM_END = G(body=(-12, 56, 0), rl=DEEP_RL, ll=DEEP_LL, look=(8, -40), sink=0.16, z=0.2, rightArm=R_ACROSS, leftArm=L_BACK_LO)
anim("ul_arm", 26, seq([(0, LIN, UL_STANCE), (4, IO, UL_ARM_WIND), (8, OQ, UL_ARM_SWEEP), (13, IO, UL_ARM_END), (18, LIN, dict(UL_ARM_END, body=(-10, 52, 0))), (26, IO, UL_STANCE)]))
# 평타 중: 오른팔을 곧게 내질러 팔이 6칸 찌르듯 뻗었다 상대를 끌고 돌아옴
UL_ARM_POKE = G(body=(-12, 20, 0), rl=DEEP_RL, ll=DEEP_LL, look=(8, -16), sink=0.14, z=0.25, rightArm=R_THRUST, leftArm=L_BACK_LO)
anim("ul_arm_q", 14, ustrike(14, [(2, IO, G(body=(-4, -24, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(2, 16), sink=0.08, rightArm=R_CHAMBER, leftArm=L_HIP)), (4, EX, UL_ARM_POKE)], hold_to=9))
# 공중: 오른팔을 머리 위로 들었다 늘어난 팔로 앞쪽 땅을 내리침
anim("ul_arm_air", 16, seq([(0, LIN, UL_AIR0), (3, OQ, AIR(body=(20, 0, 0), look=(-12, 0), rightArm=R_SKY, leftArm=L_BACK_LO)),
                            (7, EX, AIR(body=(-34, 0, 0), look=(24, 0), rightArm=R_THRUST, leftArm=L_BACK_LO)), (12, LIN, dict(body=(-30, 0, 0))), (16, IO, UL_STANCE)]))
# ⑥ 생명 창조 · 날개 (비행 켜기/끄기): 등을 펴며 두 팔을 벌림
anim("ul_fly", 14, seq([(0, LIN, UL_STANCE), (4, IO, G(body=(-10, 0, 0), rl=UL_RL, ll=UL_LL, look=(8, 0), sink=0.06, rightArm=R_CHEST, leftArm=L_CHEST)),
                        (8, EX, G(body=(10, 0, 0), rl=UL_RL, ll=UL_LL, look=(-14, 0), rightArm=R_WIDE_LO, leftArm=L_WIDE_LO)), (14, IO, UL_STANCE)]))
# 각성 ⑥ 깃털 폭풍: 날개를 몸 앞으로 감쌌다가 (참고 3:08.5) → 8 활짝 펴며 깃털을 쏘아 보냄
anim("ul_feather", 20, seq([(0, LIN, UL_STANCE), (4, IO, G(body=(-16, 0, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(12, 0), sink=0.1, rightArm=R_X, leftArm=L_X)),
                            (8, EX, G(body=(14, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-16, 0), sink=0.06, rightArm=R_SPREAD_HI, leftArm=L_SPREAD_HI)),
                            (14, LIN, G(body=(12, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-14, 0), sink=0.06, rightArm=R_SPREAD_HI, leftArm=L_SPREAD_HI)), (20, IO, UL_STANCE)]))
# ⑦ 포식 (참고 3:30 파고들어 움켜쥠): 낮게 파고들며 오른손으로 움켜쥠 (6) → ul_eat_hit: 손바닥으로 몸을 파고들어 빨아들임 (4~24, 몸이 들썩) → 28 내던짐
UL_EAT = G(body=(-24, -6, 0), rl=DEEP_RL, ll=DEEP_LL, look=(18, 4), sink=0.18, z=0.25, rightArm=R_PALM, leftArm=L_BACK_LO)
anim("ul_eat", 14, seq([(0, LIN, UL_STANCE), (2, OQ, G(body=(-30, -6, 0), rl=DEEP_RL, ll=DEEP_LL, look=(22, 4), sink=0.2, rightArm=R_CHAMBER, leftArm=L_BACK_LO)),
                        (6, EX, UL_EAT), (10, LIN, UL_EAT), (14, IO, UL_STANCE)]))
_ue = [(0, LIN, UL_EAT)]
for t in range(4, 25, 4):
    _ue += [(t, IO, G(body=(-8 - (t % 8), -6, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(6, 4), sink=0.08, rightArm=R_PALM, leftArm=L_CHEST if t % 8 else L_BACK_LO))]
_ue += [(26, IO, G(body=(-6, -40, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(4, 26), sink=0.08, rightArm=R_ACROSS, leftArm=L_BACK_LO)),
        (29, EX, G(body=(-14, 40, 0), rl=DEEP_RL, ll=DEEP_LL, look=(10, -26), sink=0.14, z=0.2, rightArm=R_SIDE, leftArm=L_BACK_LO)),
        (34, LIN, G(body=(-12, 36, 0), rl=DEEP_RL, ll=DEEP_LL, look=(8, -24), sink=0.14, z=0.2, rightArm=R_SIDE, leftArm=L_BACK_LO)), (40, IO, UL_STANCE)]
anim("ul_eat_hit", 40, seq(_ue))

# ── 비행 (날개를 펴고 떠 있을 때 자세 층에 깔림 — client/Anim 이 고름) ──
# 제자리 (참고 3:03.5·3:13.5): 꼿꼿이 조금 앞으로, 다리는 힘을 빼 늘어뜨려 뒤로 살짝 굽힘, 두 팔은 옆 아래로 벌려 균형 — 날갯짓에 맞춰 위아래로 출렁 (12틱)
UL_HOV = AIR(body=(-6, 0, 0), rl=(12, 6, 24), ll=(26, 6, 42), look=(10, 0), rightArm=R_WIDE_LO, leftArm=L_WIDE_LO)
anim("ul_fly_hover", 12, seq([(0, LIN, dict(UL_HOV, bodyPos=(0, 0.04, 0))), (6, IO, dict(UL_HOV, body=(-8, 0, 0), bodyPos=(0, -0.05, 0), rightLeg=(18, 0, 6, 30), leftLeg=(30, 0, -6, 48))),
                             (12, IO, dict(UL_HOV, bodyPos=(0, 0.04, 0)))]), loop=True, ret=0)
# 활공 (참고 3:33~3:36 날아듦): 몸을 거의 눕혀 머리부터 나아감, 고개를 들어 앞을 봄, 다리는 곧게 뒤로 모으고 두 팔은 몸 옆 뒤로 — 좌우로 조금 기울며 (30틱)
R_ALONG = HR((0.32, -0.92, 0.22), (0.44, 0.76, 0.3))           # 몸 옆을 따라 발 쪽으로 (몸 기준 아래 = 누우면 뒤)
L_ALONG = HL((-0.32, -0.92, 0.22), (-0.44, 0.76, 0.3))
UL_GO = AIR(body=(-68, 0, 0), rl=(8, 4, 6), ll=(14, 4, 12), look=(58, 0), rightArm=R_ALONG, leftArm=L_ALONG)
anim("ul_fly_go", 30, seq([(0, LIN, UL_GO), (15, IO, dict(UL_GO, body=(-66, 0, 8))), (30, IO, UL_GO)]), loop=True, ret=0)

# ── 의식 (60초, 서버가 2초마다 다시 틂): 무릎을 꿇고 두 손으로 얼굴(가면)을 감쌈, 몸이 떨림 ──
UL_KNEEL = G(body=(-30, 0, 0), rl=SQUAT_RL, ll=SQUAT_LL, look=(22, 0), sink=0.1, rightArm=R_FACE, leftArm=L_FACE)   # 웅크려 두 손으로 가면을 감쌈
anim("ul_ritual", 40, seq([(0, LIN, UL_KNEEL), (2, IO, dict(UL_KNEEL, body=(-33, 3, 0))), (4, IO, dict(UL_KNEEL, body=(-28, -3, 0))),
                           (20, IO, dict(UL_KNEEL, body=(-34, 0, 0))), (22, IO, dict(UL_KNEEL, body=(-29, 3, 0))), (40, IO, UL_KNEEL)]), loop=True, ret=0)

# ── 탄생 (의식이 끝날 때 554틱 = 27.7초) — 참고: TV 애니 카즈 변신(밤, 자외선 속 가면) + 탄생(새벽 일출) 장면의 컷 순서 · 구도 · 자세를 다시 뜯어봄.
#    서버가 몸을 서쪽으로 세우고 해를 보는 컷(170~220 · 286~464)에선 플레이어 자체를 동쪽으로 돌림 (모션의 몸 yaw 로 돌리면 게임에선 머리가 안 따라와 목이 비틀렸음).
#    밤 → 일출로 시간을 돌림. 컷 경계에서 자세가 바뀌므로 바뀌는 순간은 화면에 안 걸림
#   0~28 한쪽 무릎을 꿇고 두 손으로 가면을 누름 (떨림) → 28~46 섬광에 손을 떼며 고개를 듦 (얼굴에 빛) → 46~70 몸을 숙여 오른손으로 땅을 움켜쥠 (몸부림) →
#   70~130 주저앉아 왼팔로 뒤를 짚고 오른무릎을 세운 채 등을 젖히고 고개를 뒤로 (경련 — 빛 속 뼈가 비치는 장면) → 130~170 일어서 정면 (분홍 우주 속 눈 클로즈업) →
#   170~220 해 쪽으로 서서 오른주먹을 가슴 앞에 쥐고 떠오르는 해를 봄 → 220~250 해를 등지고 다리를 벌리고 서서 두 팔을 아래로 펼침 (빛 · 수정) →
#   250~286 '바-앙': 왼손 허리, 가슴을 내밀고 몸을 틀어 내려다봄 → 286~364 해 쪽으로 서서 올려다봄 (머리 너머 해) → 364~464 해를 향해 오른손을 펴 뻗음 →
#   464~486 해를 등지고 고개를 숙여 치뜸 (어둠 속 눈) → 486~554 팔짱을 끼고 고개를 기울여 내려다봄 (반짝이 속 상반신)
UL_SHUDDER = lambda base, k, a=2: dict(base, body=(base["body"][0] + (a if k % 2 else -a), base["body"][1] + (k % 3 - 1) * a * 1.5, base["body"][2]))
# 가면 · 자외선 · 할큄 (참고: 쓰러져 엎드린 채 옆으로 돌린 얼굴에 가면 → 자외선에 고개를 들며 몸을 젖힘 → 손으로 땅을 움켜쥠)
UL_MASK = ground(dict(body=(-86, 0, 0), head=(0, 70, 0), rightArm=(-160, 0, 20, -30), leftArm=(-10, 0, -12, -10), rightLeg=(0, 0, 4, 4), leftLeg=(0, 0, -6, 10)))
UL_JOLT = ground(dict(body=(-70, 0, 0), head=(-30, 30, 0), rightArm=(-150, 0, 30, -60), leftArm=(-40, 0, -30, -40), rightLeg=(0, 0, 4, 4), leftLeg=(0, 0, -6, 10)))
UL_CLAW = ground(dict(body=(-80, 8, 0), head=(-10, 50, 0), rightArm=(-120, 0, 16, -40), leftArm=(-30, 0, -20, -30), rightLeg=(-10, 0, 4, 20), leftLeg=(0, 0, -6, 10)))
# 몸 기울기(+ = 뒤로)만큼 팔다리의 '아래'도 앞으로 돌아가므로 세계 각 = 부위 각 − 몸 각 (허벅지를 땅과 나란히 = −90 + 46)
UL_SPRAWL = ground(dict(body=(46, 8, -6), head=(-40, 14, 10),
                        rightArm=(-30, 0, 78, -24), leftArm=(80, 0, -16, -6),
                        rightLeg=(-16, 0, 10, 112), leftLeg=(-46, 0, -12, 6)))
UL_SPRAWL2 = ground(dict(body=(50, 4, -4), head=(-52, 10, 6),
                         rightArm=(-48, 0, 84, -10), leftArm=(84, 0, -14, -6),
                         rightLeg=(-12, 0, 12, 116), leftLeg=(-42, 0, -12, 6)))
UL_FRONT = G(body=(2, 0, 0), rl=UL_RL, ll=UL_LL, look=(0, 0), rightArm=R_LOOSE, leftArm=L_LOOSE)
R_FIST_CHEST = HR((0.45, -0.55, -0.7), (0.1, 1.3, -0.42))          # 오른주먹을 가슴 앞에 쥠
UL_WATCH = (G(body=(2, -8, 0), rl=(6, 8, 4), ll=(-14, 8, 10), look=(-10, 8), rightArm=R_FIST_CHEST, leftArm=L_LOOSE))
R_OPEN_LO = HR((0.8, -0.58, -0.1), (0.95, 0.72, -0.18))            # 팔을 아래로 벌려 손바닥을 앞으로
L_OPEN_LO = HL((-0.8, -0.58, -0.1), (-0.95, 0.72, -0.18))
UL_BLAST = G(body=(8, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-14, 0), sink=0.0, rightArm=R_OPEN_LO, leftArm=L_OPEN_LO)
UL_BAAN3 = G(body=(7, 14, -3), rl=(8, 10, 6), ll=(-16, 10, 12), look=(6, -18), rightArm=HR((0.35, -0.9, 0.1), (0.5, 0.72, -0.05)), leftArm=L_HIP)
UL_GAZE = (G(body=(3, 0, 0), rl=UL_RL, ll=UL_LL, look=(-22, 0), rightArm=R_LOOSE, leftArm=L_LOOSE))
R_SUN0 = HR((0.35, -0.2, -0.9), (0.3, 1.55, -0.68))                # 가슴 앞으로 들어 올리는 중
R_SUN = HR((0.05, 0.55, -0.83), (0.33, 1.85, -0.62))               # 손을 펴 해 쪽 위로 곧게 뻗음
UL_REACH0 = (G(body=(4, 0, 0), rl=(6, 8, 4), ll=(-14, 8, 10), look=(-18, 0), rightArm=R_SUN0, leftArm=L_LOOSE))
UL_REACH = (G(body=(6, 4, 0), rl=(8, 8, 4), ll=(-16, 8, 12), look=(-24, -4), rightArm=R_SUN, leftArm=L_LOOSE))
UL_DARK = G(body=(-4, 0, 0), rl=UL_RL, ll=UL_LL, look=(16, 0), rightArm=R_LOOSE, leftArm=L_LOOSE)
R_CROSS = HR((0.2, -0.55, -0.8), (-0.18, 1.06, -0.3))              # 팔짱 (오른팔이 아래)
L_CROSS = HL((-0.2, -0.5, -0.82), (0.2, 1.13, -0.33))
UL_CROSSED = G(body=(6, -12, 0), rl=UL_RL, ll=UL_LL, look=(-4, 8), rightArm=R_CROSS, leftArm=L_CROSS)
UL_SMUG = dict(G(body=(8, -14, 0), rl=UL_RL, ll=UL_LL, look=(-8, 12), rightArm=R_CROSS, leftArm=L_CROSS))
UL_SMUG["head"] = (UL_SMUG["head"][0], UL_SMUG["head"][1], 10)
# 의식 · 각성 등에서도 쓰는 자세
UL_COCOON = G(body=(-44, 0, 0), rl=SQUAT_RL, ll=SQUAT_LL, look=(30, 0), sink=0.1, rightArm=R_CHEST, leftArm=L_CHEST)
UL_BAAN = G(body=(8, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-10, 0), sink=0.02, rightArm=R_WIDE_LO, leftArm=L_WIDE_LO)
UL_HOVER = AIR(body=(6, 0, 0), rl=(10, 8, 14), ll=(20, 8, 30), look=(14, 0), rightArm=R_SPREAD_HI, leftArm=L_SPREAD_HI)

_ut = [(0, LIN, UL_MASK)]
for k, t in enumerate(range(3, 27, 3)): _ut.append((t, IO, UL_SHUDDER(UL_MASK, k)))
_ut += [(28, CONST, UL_MASK), (32, EX, UL_JOLT), (46, LIN, dict(UL_JOLT, body=(-68, 0, 0))),
        (47, CONST, UL_CLAW)]
for k, t in enumerate(range(49, 70, 2)): _ut.append((t, IO, UL_SHUDDER(UL_CLAW, k, 3)))
_ut += [(71, CONST, UL_SPRAWL)]
for k, t in enumerate(range(74, 130, 3)): _ut.append((t, IO, UL_SHUDDER(UL_SPRAWL if k % 4 < 2 else UL_SPRAWL2, k, 3)))
_ut += [(131, CONST, UL_FRONT), (170, LIN, UL_FRONT),
        (171, CONST, UL_WATCH), (220, LIN, dict(UL_WATCH, head=(UL_WATCH["head"][0] - 4, UL_WATCH["head"][1], 0))),
        (221, CONST, dict(UL_BLAST, body=(-6, 0, 0))), (224, EX, UL_BLAST), (250, LIN, dict(UL_BLAST, body=(10, 0, 0))),
        (251, CONST, UL_BAAN3), (286, LIN, dict(UL_BAAN3, body=(8, 14, -3))),
        (287, CONST, UL_GAZE), (364, LIN, UL_GAZE),
        (365, CONST, UL_REACH0), (382, IO, UL_REACH), (464, LIN, dict(UL_REACH, body=(7, 4, 0))),
        (465, CONST, UL_DARK), (486, LIN, UL_DARK),
        (487, CONST, UL_CROSSED), (510, IO, UL_SMUG), (554, LIN, UL_SMUG)]
anim("ul_transform", 554, seq(_ut))

# ── 각성 '궁극 생명' (64틱): 금빛에 싸여 웅크림 (4~18) → 22 '바-앙' 하고 가슴을 폄 → 36 날개를 활짝 펴며 두 팔을 벌림 → 56 자세 ──
_ua = [(0, LIN, UL_STANCE), (4, IO, UL_COCOON), (18, LIN, dict(UL_COCOON, body=(-46, 0, 0))), (22, EX, UL_BAAN), (32, LIN, UL_BAAN),
       (36, EX, G(body=(12, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-16, 0), sink=0.04, rightArm=R_SPREAD_HI, leftArm=L_SPREAD_HI)),
       (50, LIN, G(body=(11, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-14, 0), sink=0.04, rightArm=R_SPREAD_HI, leftArm=L_SPREAD_HI)), (56, IO, UL_STANCE), (64, LIN, UL_STANCE)]
anim("ul_awaken", 64, seq(_ua))

# ── 각성기 '생명의 정점' (120틱) — 컷신 "ul_ult". 서버가 상대를 앞 3칸에 세움:
#   0~10 날개를 펴며 웅크림 → 12~18 낮게 날아들어 20 상대를 움켜쥠 → 22~44 상대를 붙든 채 하늘로 8칸 (서버가 같이 올림) →
#   48·54·60·66 공중에서 파문이 실린 칼날로 크게 네 번 → 72 몸을 한 바퀴 → 76~88 상대를 거꾸로 쥐고 머리부터 내리꽂음 → 90 땅에 처박음 →
#   92~108 땅에서 생물이 솟아 덮침 (일어서 내려다봄) → 112 손을 거두며 등을 돌림
UL_ULT_SL = lambda sg: AIR(body=(-10, 34 * sg, 6 * sg), rl=(10, 10, 30), ll=(24, 10, 40), look=(6, -20 * sg), rightArm=R_CUT_OUT if sg > 0 else R_CUT_IN, leftArm=L_CUT_IN if sg > 0 else L_CUT_OUT)
UL_CARRY = AIR(body=(-6, 0, 0), rl=(20, 8, 30), ll=(30, 8, 40), look=(10, 0), rightArm=R_NECK_HI, leftArm=L_BACK_LO)
_uu = [(0, LIN, UL_STANCE), (6, IO, UL_CROUCH), (10, LIN, UL_CROUCH), (13, OQ, UL_DIVE),
       (20, EX, AIR(body=(-30, 0, 0), rl=(30, 8, 20), ll=(40, 8, 30), look=(20, 0), rightArm=R_PALM, leftArm=L_COLLAR)),
       (26, IO, UL_CARRY), (44, LIN, dict(UL_CARRY, body=(-4, 0, 0)))]
for k, t in enumerate((48, 54, 60, 66)):
    sg = 1 if k % 2 == 0 else -1
    _uu += [(t - 3, IO, UL_ULT_SL(-sg)), (t, EX, UL_ULT_SL(sg))]
_uu += [(72, IO, AIR(body=(-20, 180, 0), look=(10, 0), rightArm=R_SPREAD_HI, leftArm=L_SPREAD_HI)),
        (76, IO, AIR(body=(-150, 0, 0), rl=(10, 8, 10), ll=(16, 8, 20), look=(30, 0), rightArm=R_UP_HIGH, leftArm=L_UP_HIGH)),
        (88, LIN, AIR(body=(-160, 0, 0), rl=(8, 8, 8), ll=(14, 8, 16), look=(30, 0), rightArm=R_UP_HIGH, leftArm=L_UP_HIGH)),
        (90, EX, G(body=(-50, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(34, 0), sink=0.32, rightArm=R_GROUND, leftArm=L_GROUND)),
        (96, LIN, G(body=(-46, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(32, 0), sink=0.3, rightArm=R_GROUND, leftArm=L_GROUND)),
        (102, IO, UL_BAAN), (112, LIN, dict(UL_BAAN, body=(9, 0, 0))), (120, IO, UL_STANCE)]
anim("ul_ult", 120, seq(_uu))

# ── 달리기 (전투 모드 중 달릴 때 자세 층에 깔림) ──
# 다리·팔 흔들기는 바닐라(걸음 속도에 맞춰 흔들림)를 그대로 두고, 몸만 앞으로 숙이고 팔꿈치를 굽혀 달리는 모양만 잡음
# (예전엔 10틱 고정 주기로 다리를 따로 움직여서 실제 속도와 안 맞아 미끄러지듯 어색했음)
RUN = dict(body=(-12, None, None), rightArm=(None, None, 7, -78), leftArm=(None, None, -7, -78),
           rightLeg=(None, None, None, 18), leftLeg=(None, None, None, 18))
anim("run", 12, run_cycle(bob=0.03), loop=True, ret=0)
anim("run_al", 12, run_cycle(lean=20, thigh=(32, -44), knee=(20, 120), twist=5, bob=0.05, lean_osc=2.5, arms=ARMS_AL), loop=True, ret=0)   # 연금술사: 가볍고 통통 튀는 잔걸음 + 주먹 모은 펌프
RUN_W = dict(RUN, rightArm=(28, 4, 16, -24))   # 오른손 무기는 허리 뒤로 낮게
anim("run_w", 12, run_cycle(weapon=True), loop=True, ret=0)

# ═════════ 기본 모션 2: 걷기 · 공중 · 맞기 · 다운 · 일어나기 ═════════
# 참고: YSM 모델팩 걷기·점프·맞기 5종과 Epic Fight walk·jump·fall·landing·hit_short·hit_long·knockdown 을 같은 렌더러에 올려
# 같은 위상으로 비교하고 원리만 뽑음 (키프레임 값은 안 옮김)

def _pose0(name):
    """만들어 둔 모션의 0틱 자세 (부위 → 튜플)"""
    out = {}
    for m in A[name]["emote"]["moves"]:
        if m["tick"] != 0: continue
        for part, ax in m.items():
            if part in ("tick", "easing", "turn"): continue
            if part == "body" and "pitch" not in ax: continue
            keys = ("pitch", "yaw", "roll", "bend") if part not in ("body", "head") else ("pitch", "yaw", "roll")
            out[part] = tuple(ax.get(k, 0) for k in keys)
    return out


def walk_cycle(base, n=16, thigh=(25, -33), knee=(4, 46, 16), yaw_k=0.6, lean=0.0, sway=3, twist=2, leg_roll=3, arm=(15, 13, 6)):
    """걷기 (다리까지). 원리 (YSM 걷기 5종 · Epic Fight walk):
    · 허벅지: 뒤 +25° ↔ 앞 −33° 를 거의 사인으로 (YSM 보다 조금 크게 — 마크 걷기가 빨라서) (뒤로 밀어낼 때 조금 느리게)
    · 무릎: 뒷발이 떨어져 앞으로 넘어올 때 크게 (46°, 걸음의 17% 지점), 디딜 땐 거의 폄 (4°), 디딘 직후 체중 받으며 살짝 (16°)
    · 몸: 거의 꼿꼿, 걸음마다 2° 비틀림, 허리는 디딘 직후 가장 낮고 다리가 몸 밑을 지날 때 가장 높음 (발이 땅에 붙게 풀면 저절로)
    · 팔: 빈 팔은 위팔 ±15°, 앞일 때 아래팔이 더 굽음. 자세에서 잡은 팔은 그대로 두고 ±3° 만 흔들림
    · 싸움 자세의 몸 돌림(yaw)은 걸을 땐 yaw_k 만큼만 — 발은 늘 진행 방향을 향함 (다리 yaw 로 되돌림, 고정값이라 옆으로 쓸리지 않음)"""
    import math as _m
    by = base.get("body", (0, 0, 0)); hd = base.get("head", (by[0], by[1], 0))
    yaw0 = by[1] * yaw_k
    def kn(p):
        def g(c, w): d = min(abs(p - c), abs(p - c - 1), abs(p - c + 1)); return _m.exp(-(d / w) ** 2)
        return knee[0] + (knee[1] - knee[0]) * g(0.17, 0.11) + (knee[2] - knee[0]) * g(0.64, 0.1)
    mid, amp = (thigh[0] + thigh[1]) / 2, (thigh[0] - thigh[1]) / 2
    keys = []
    for t in range(n + 1):
        p = t / n
        c = _m.cos(2 * _m.pi * p)             # +1 = 오른다리 뒤·오른팔 앞
        th_r = mid + amp * _m.cos(2 * _m.pi * p - 0.12 * _m.sin(2 * _m.pi * p))
        th_l = mid + amp * _m.cos(2 * _m.pi * (p + 0.5) - 0.12 * _m.sin(2 * _m.pi * (p + 0.5)))
        bp = by[0] - lean
        yaw = yaw0 + twist * _m.sin(2 * _m.pi * p)
        body = (round(bp, 1), round(yaw, 1), by[2])
        rl = (round(th_r + bp, 1), round(-yaw, 1), leg_roll, round(kn(p), 1))
        ll = (round(th_l + bp, 1), round(-yaw, 1), -leg_roll, round(kn((p + 0.5) % 1), 1))
        low = min(_leg_low(body, rl, -1.9), _leg_low(body, ll, 1.9))
        def armv(side, cc):
            v = base.get("rightArm" if side > 0 else "leftArm")
            if v is None:   # 빈 팔: 다리와 반대로 흔듦
                return (round(-arm[0] * cc, 1), 0, side * 5, round(-arm[1] - arm[2] * cc, 1))
            v = list(v) + [0] * (4 - len(v))
            return (round(v[0] - sway * cc, 1), v[1], v[2], v[3])
        dy = yaw - by[1]
        fr = dict(body=body, head=(round(hd[0] - lean, 1), round(hd[1] + dy - 1.6 * twist * _m.sin(2 * _m.pi * p), 1), hd[2]),
                  rightLeg=rl, leftLeg=ll, bodyPos=(0, round(-low, 3), 0),
                  rightArm=armv(1, c), leftArm=armv(-1, -c))
        keys.append((t, LIN, fr))
    return seq(keys)


# 직업·무기 자세별 걷기 — 위몸은 그 자세 그대로, 성격만 조금씩
for _base, _name, _kw in [
        ("stance", "stance_walk", {}),
        ("stance_sword", "stance_sword_walk", {}),
        ("stance_spear", "stance_spear_walk", dict(yaw_k=0.5)),
        ("stance_gs", "stance_gs_walk", dict(thigh=(20, -26), knee=(6, 44, 20))),             # 대검: 무거워 보폭 짧고 무릎 더 굽힘
        ("stance_al_arms", "stance_al_walk", dict(yaw_k=0.45, knee=(4, 52, 16))),              # 연금술사: 옆 자세를 반쯤 풀고 가볍게
        ("stance_vm_arms", "stance_vm_walk", dict(thigh=(24, -34), knee=(2, 40, 12), twist=4, sway=0)),   # 뱀파이어: 젖힌 채 큰 보폭, 어깨를 거들먹
        ("stance_ph_arms", "stance_ph_walk", dict(thigh=(22, -28), knee=(6, 44, 22), leg_roll=6)),          # 열: 다리 넓게, 디딜 때 무게
        ("stance_pw_arms", "stance_pw_walk", dict(lean=4, knee=(4, 48, 14), twist=1)),
        ("stance_pl_arms", "stance_pl_walk", dict(thigh=(24, -32), knee=(3, 44, 14), twist=3)),
        ("stance_ul_arms", "stance_ul_walk", dict(thigh=(26, -34), knee=(2, 42, 12), twist=4, sway=0))]:                # 빛: 꼿꼿이 큰 보폭, 어깨를 조금 거들먹                   # 바람: 살짝 숙여 매끈하게
    anim(_name, 16, walk_cycle(_pose0(_base), **_kw), loop=True, ret=0)

# 공중 (다리만 — 자세 층 아래 '다리 층'에 깔림. 팔은 싸움 자세 그대로)
# 원리 (YSM jump · Epic Fight jump/fall): 뛰어오를 땐 한쪽 무릎을 높이 접어 들고 (허벅지 −65°, 무릎 115°) 다른 다리는 살짝 뒤로 굽혀 매달림,
# 떨어질 땐 두 다리를 내려 땅을 찾음 (무릎 반쯤 펴고 조금 벌림). 공중에 떠 있는 동안 아주 조금씩 흔들림
anim("air_up", 20, P(0, LIN, rightLeg=(-62, 0, 4, 112), leftLeg=(-6, 0, -5, 30))
     + P(10, IO, rightLeg=(-66, 0, 4, 118), leftLeg=(-9, 0, -5, 26))
     + P(20, IO, rightLeg=(-62, 0, 4, 112), leftLeg=(-6, 0, -5, 30)), loop=True, ret=0)
anim("air_fall", 20, P(0, LIN, rightLeg=(-28, 0, 7, 46), leftLeg=(8, 0, -7, 24))
     + P(10, IO, rightLeg=(-24, 0, 7, 40), leftLeg=(4, 0, -7, 30))
     + P(20, IO, rightLeg=(-28, 0, 7, 46), leftLeg=(8, 0, -7, 24)), loop=True, ret=0)

# ── 맞기 ── 원리 (Epic Fight hit_short/hit_long · YSM attacked):
# · 1틱 만에 충격 자세 → 2~5틱 버팀 → 7~8틱에 걸쳐 천천히 회복 (빠르게 들어가고 느리게 나옴)
# · 몸이 판자처럼 통째로 넘어가지 않음: 엉덩이가 뒤로 빠지고 무릎이 꺾여 충격을 받고, 상체가 맞은 곳을 감싸며 굽음
# · 고개가 몸보다 한 박자 늦게 휘청 (채찍), 팔은 힘이 빠져 앞으로 흔들림
# hit = 몸통 (배를 맞아 꺾임), hit_2 = 얼굴 (옆에서 맞아 고개가 돌아가고 젖혀짐) — 연타 때 번갈아
_NEUT = G(body=(0, 0, 0), rl=(3, 4, 3), ll=(-3, 4, 3), rightArm=(0, 0, 0, 0), leftArm=(0, 0, 0, 0))
anim("hit", 12, seq([
    (0, EX, G(body=(-18, 6, 2), rl=(9, 6, 14), ll=(-4, 6, 14), look=(14, 4), sink=0.25, z=-0.1,
              rightArm=(-46, 18, 12, -62), leftArm=(-40, -16, -10, -58))),
    (2, OQ, G(body=(-24, 8, 3), rl=(10, 6, 18), ll=(-5, 6, 18), look=(18, 6), sink=0.35, z=-0.14,
              rightArm=(-54, 20, 14, -74), leftArm=(-50, -18, -12, -70))),
    (5, LIN, G(body=(-21, 6, 2), rl=(10, 6, 16), ll=(-5, 6, 16), look=(2, 4), sink=0.3, z=-0.12,
               rightArm=(-48, 18, 12, -66), leftArm=(-44, -16, -10, -62))),
    (12, IO, _NEUT)]))
anim("hit_2", 12, seq([
    (0, EX, G(body=(8, 26, -6), rl=(18, 8, 22), ll=(-12, 6, 12), look=(-20, 18), sink=0.35, z=-0.08,
              rightArm=(26, 0, 38, -18), leftArm=(-56, -12, -22, -72))),
    (2, OQ, G(body=(11, 32, -8), rl=(20, 8, 26), ll=(-14, 6, 14), look=(-26, 26), sink=0.45, z=-0.12,
              rightArm=(34, 0, 46, -22), leftArm=(-64, -14, -24, -80))),
    (5, LIN, G(body=(8, 27, -6), rl=(19, 8, 24), ll=(-13, 6, 13), look=(-12, 16), sink=0.4, z=-0.1,
               rightArm=(28, 0, 40, -20), leftArm=(-58, -12, -22, -74))),
    (12, IO, _NEUT)]))
# 공중 경직: 젖혀진 채 팔이 위로 들리고 다리는 무릎 굽혀 매달림, 천천히 흔들림
_HA = lambda k: AIR(body=(20 + 4 * k, 0, 2 * k), rl=(-14 - 6 * k, 8, 52 + 8 * k), ll=(14 + 4 * k, 10, 30 + 6 * k), look=(-18 - 4 * k, 0),
                    rightArm=(-78 - 8 * k, 0, 40, -34), leftArm=(-66 - 6 * k, 0, -46, -28))
anim("hit_air", 14, seq([(0, EX, _HA(1)), (3, OQ, _HA(1.2)), (14, IO, _HA(0))]), stop=16)

# ── 다운 ── 원리 (Epic Fight knockdown): 2틱 만에 등이 젖혀지며 다리가 들림 → 6~7틱에 등으로 바닥에 떨어짐 → 살짝 튕김 → 누움
# (몸 전체를 땅에 붙여 계산: 누운 몸·머리·팔다리 중 가장 낮은 점 = 땅)
_LIE = ground(dict(body=(88, 0, 0), head=(78, 6, 0), rightArm=(-18, 0, 64, -12), leftArm=(-24, 0, -58, -16),
                   rightLeg=(-6, 0, 8, 8), leftLeg=(-34, 0, -10, 62)))
_LIE2 = ground(dict(body=(87, 0, 0), head=(76, 6, 0), rightArm=(-16, 0, 62, -12), leftArm=(-22, 0, -56, -16),
                    rightLeg=(-6, 0, 8, 8), leftLeg=(-36, 0, -10, 66)))
anim("knock", 30, seq([
    (0, EX, dict(body=(26, 0, 0), head=(4, 0, 0), rightArm=(-82, 0, 26, -30), leftArm=(-74, 0, -26, -26),
                 rightLeg=(-34, 0, 6, 22), leftLeg=(-18, 0, -6, 40), bodyPos=(0, 0.08, 0))),
    (3, OQ, dict(body=(56, 0, 0), head=(30, 0, 0), rightArm=(-128, 0, 36, -20), leftArm=(-118, 0, -36, -18),
                 rightLeg=(-58, 0, 8, 30), leftLeg=(-44, 0, -8, 56), bodyPos=(0, 0.02, 0))),
    (7, IQ, _LIE),
    (9, OQ, {**_LIE, "bodyPos": (0, _LIE["bodyPos"][1] + 0.12, 0), "body": (84, 0, 0)}),
    (12, IQ, _LIE), (30, IO, _LIE2)]), stop=31)
# 날아가다 떨어졌을 때: 등으로 쿵 → 튕김 → 누움 (이미 누운 자세에서 이어짐)
anim("down", 30, seq([(0, LIN, {**_LIE, "bodyPos": (0, _LIE["bodyPos"][1] + 0.18, 0), "body": (80, 0, 0)}),
                      (3, IQ, _LIE), (5, OQ, {**_LIE, "bodyPos": (0, _LIE["bodyPos"][1] + 0.07, 0)}), (7, IQ, _LIE), (30, IO, _LIE2)]), stop=31)
# 일어나기 (무적 10틱): 상체를 일으켜 앉고 → 한쪽 무릎을 세워 짚고 → 일어섬 (판자처럼 세워지지 않게)
_SIT = ground(dict(body=(18, 0, 0), head=(8, 0, 0), rightArm=(30, 0, 30, -10), leftArm=(24, 0, -30, -10),
                   rightLeg=(-62, 0, 8, 70), leftLeg=(-84, 0, -8, 24)))
_KNEEL = G(body=(-22, 0, 0), rl=KNEEL_RL, ll=KNEEL_LL, look=(6, 0), rightArm=(-30, 0, 14, -30), leftArm=(-50, 0, -10, -60))
anim("getup", 10, seq([(0, LIN, _LIE), (3, OQ, _SIT), (6, IO, _KNEEL), (10, OS, _NEUT)]))


# ═════════ 신부 (성당교회 — 흑건 · 세례영창 · 성역 결계 · 대행자 스타일. 원작 기술 이름 · 모션을 옮기지 않고 우리 원칙으로 새로 짬) ═════════
# 자세: 곧게 선 채 상체를 살짝 숙이고, 오른손은 허리 옆에서 손가락 사이에 끼운 흑건(가는 검 세 자루)을 아래로 늘어뜨림,
#   왼손은 가슴 앞에서 묵주를 쥠. 싸울 땐 흑건을 쥔 손등으로 베고 · 던지고, 빈손은 손바닥으로 밀침
PR_R_KEYS = HR((0.3, -0.95, 0.05), (0.46, 0.82, -0.08))       # 흑건을 아래로 늘어뜨림
PR_L_BEAD = HL((-0.35, -0.75, -0.55), (-0.04, 1.16, -0.3))    # 가슴 앞 묵주
PR_R_BACK = HR((0.75, 0.1, 0.65), (0.75, 1.35, 0.45))         # 흑건을 오른어깨 뒤로 감음
PR_R_FRONT = HR((-0.25, -0.05, -0.97), (-0.5, 1.32, -0.6))    # 가로로 벤 끝 (왼쪽 앞)
PR_L_FRONT = HL((0.25, -0.05, -0.97), (0.5, 1.32, -0.6))
PR_R_UP = HR((0.2, 0.9, -0.35), (0.25, 2.05, -0.45))          # 위로 올려 벤 끝
PR_L_PALM = HL((-0.08, -0.05, -1), (-0.06, 1.3, -0.68))       # 왼손바닥을 곧게 밀침
PR_R_PALM = HR((0.08, -0.05, -1), (0.06, 1.3, -0.68))
PR_PRAY_R = HR((0.4, -0.7, -0.6), (0.03, 1.25, -0.32))        # 두 손을 가슴 앞에 모음
PR_PRAY_L = HL((-0.4, -0.7, -0.6), (-0.03, 1.25, -0.32))
PR_STANCE = solved(G(body=(-4, -10, 0), rl=STAND_RL, ll=STAND_LL, look=(2, 0), rightArm=PR_R_KEYS, leftArm=PR_L_BEAD))
anim("stance_pr", 80, seq([(0, LIN, PR_STANCE),
                           (40, IO, dict(body=(-5, -10, 0), leftArm=HL((-0.35, -0.73, -0.58), (-0.04, 1.18, -0.3)))),
                           (80, IO, PR_STANCE)]), loop=True, ret=0)
PR_WALK = dict(body=(-3, -6, 0), head=(0, -6, 0), leftArm=PR_L_BEAD)
anim("stance_pr_arms", 40, seq([(0, LIN, PR_WALK), (20, IO, dict(body=(-4, -6, 0))), (40, IO, PR_WALK)]), loop=True, ret=0)
def ARMS_PR(cc, side, p):
    """신부: 흑건 쥔 오른손은 몸 옆에서 작게, 왼손은 가슴 앞 묵주를 쥔 채 거의 안 흔듦"""
    if side > 0: return _r(-6 - 14 * cc, 0, 10, -30 - 10 * max(0, cc))
    return _r(-40, 10, -8, -95)
anim("run_pr", 12, run_cycle(lean=20, thigh=(38, -46), knee=(16, 118), twist=2, arms=ARMS_PR), loop=True, ret=0)
PR_GUARD = G(body=(-6, -6, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(4, 0), sink=0.03,      # 두 팔뚝을 얼굴 앞에서 엑스자로
             rightArm=HR((0.05, -0.45, -0.9), (-0.22, 1.6, -0.42)), leftArm=HL((-0.05, -0.45, -0.9), (0.22, 1.6, -0.4)))
guard_loop("guard_pr", PR_GUARD, dict(body=(-7, -6, 0)))


def prstrike(end, frames, hold_to=None, settle=None):
    fr = [(0, LIN, PR_STANCE)] + frames
    t_hit, _, hit = frames[-1]
    if hold_to: fr.append((hold_to, LIN, hit))
    if settle: fr.append(settle)
    fr.append((end, IO, PR_STANCE))
    return seq(fr)


# 평타: 왼손바닥 밀침 → 흑건 가로 베기 → 되돌려 베기 → 올려 베기 → 두 손 엑스자 베기(날려보냄)
anim("pr_1", 10, prstrike(10, [
    (2, IO, G(body=(-4, -24, 0), rl=FIGHT_RL, ll=FIGHT_LL, sink=0.05, rightArm=PR_R_KEYS, leftArm=L_CHAMBER)),
    (4, EX, G(body=(-14, 22, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(6, -6), sink=0.1, z=0.2, rightArm=PR_R_KEYS, leftArm=PR_L_PALM)),
], hold_to=6, settle=(8, IO, G(body=(-10, 14, 0), rl=LUNGE_RL, ll=LUNGE_LL, sink=0.08, z=0.14, rightArm=PR_R_KEYS, leftArm=PR_L_PALM))))
anim("pr_2", 10, prstrike(10, [
    (2, IO, G(body=(-4, -46, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(0, 10), sink=0.06, rightArm=PR_R_BACK, leftArm=PR_L_BEAD)),
    (4, EX, G(body=(-18, 38, 0), rl=DEEP_RL, ll=DEEP_LL, look=(8, -10), sink=0.12, z=0.22, rightArm=PR_R_FRONT, leftArm=L_BACK_LO)),
], hold_to=6, settle=(8, IO, G(body=(-14, 30, 0), rl=DEEP_RL, ll=DEEP_LL, sink=0.1, z=0.16, rightArm=PR_R_FRONT, leftArm=L_BACK_LO))))
anim("pr_3", 10, prstrike(10, [
    (2, IO, G(body=(-10, 36, 0), rl=DEEP_RL, ll=DEEP_LL, sink=0.1, z=0.12, rightArm=PR_R_FRONT, leftArm=PR_L_BEAD)),
    (4, EX, G(body=(-18, -40, 0), rl=LUNGE_RL2, ll=LUNGE_LL2, look=(8, 12), sink=0.12, z=0.22, rightArm=HR((0.85, 0.05, -0.5), (0.95, 1.35, -0.3)), leftArm=PR_L_BEAD)),
], hold_to=6, settle=(8, IO, G(body=(-14, -32, 0), rl=LUNGE_RL2, ll=LUNGE_LL2, sink=0.1, z=0.16, rightArm=HR((0.85, 0.05, -0.5), (0.95, 1.35, -0.3)), leftArm=PR_L_BEAD))))
anim("pr_4", 10, prstrike(10, [
    (2, IO, G(body=(-22, -16, 0), rl=WIDE_RL, ll=WIDE_LL, look=(14, 0), sink=0.2, rightArm=HR((0.45, -0.85, 0.25), (0.4, 0.55, -0.25)), leftArm=PR_L_BEAD)),
    (4, EX, G(body=(10, 10, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(-16, -4), sink=0.04, z=0.15, rightArm=PR_R_UP, leftArm=L_BACK_LO)),
], hold_to=6, settle=(8, IO, G(body=(6, 8, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(-10, 0), z=0.1, rightArm=PR_R_UP, leftArm=L_BACK_LO))))
anim("pr_5", 15, prstrike(15, [
    (3, IO, G(body=(6, 0, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(-6, 0), sink=0.04,
              rightArm=HR((0.55, 0.75, -0.3), (0.65, 1.95, -0.25)), leftArm=HL((-0.55, 0.75, -0.3), (-0.65, 1.95, -0.25)))),
    (6, EX, G(body=(-30, 0, 0), rl=DEEP_RL, ll=DEEP_LL, look=(18, 0), sink=0.18, z=0.3,
              rightArm=HR((-0.35, -0.3, -0.88), (-0.6, 0.85, -0.62)), leftArm=HL((0.35, -0.3, -0.88), (0.6, 0.85, -0.62)))),
], hold_to=9, settle=(12, IO, G(body=(-22, 0, 0), rl=DEEP_RL, ll=DEEP_LL, sink=0.14, z=0.22,
              rightArm=HR((-0.35, -0.35, -0.86), (-0.6, 0.8, -0.6)), leftArm=HL((0.35, -0.35, -0.86), (0.6, 0.8, -0.6))))))
anim("pr_rise", 11, prstrike(11, [   # 띄우기: 깊게 웅크렸다 흑건을 위로 걷어 올리며 솟구침
    (2, IO, G(body=(-26, -24, 0), rl=WIDE_RL, ll=WIDE_LL, look=(16, 8), sink=0.24, rightArm=HR((0.4, -0.8, 0.45), (0.45, 0.7, 0.1)), leftArm=PR_L_BEAD)),
    (4, EX, _hop(G(body=(5, 16, 0), rl=(6, 6, 2), ll=(-24, 6, 8), look=(-16, -6), rightArm=HR((0.1, 0.98, -0.15), (0.12, 2.2, -0.2)), leftArm=L_BACK_LO), 0.22)),
], hold_to=7))
PR_AIR0 = solved(AIR(body=(0, -10, 0), rightArm=PR_R_BACK, leftArm=PR_L_BEAD))
def prma(t_hit, end, frames, hold=2):
    fr = [(0, LIN, PR_AIR0)] + frames
    hit = next((p for t, e, p in frames if t == t_hit), None)
    if hit and hold: fr.append((t_hit + hold, LIN, hit))
    fr.append((end, IO, PR_AIR0))
    return seq(fr)
anim("pr_a1", 10, prma(4, 10, [(2, IO, AIR(body=(0, -40, 0), look=(0, 10), rightArm=PR_R_BACK, leftArm=PR_L_BEAD)),
                               (4, EX, AIR(body=(-10, 28, 0), rl=(-50, 20, 80), look=(4, -8), rightArm=PR_R_FRONT, leftArm=PR_L_BEAD))]))
anim("pr_a2", 10, prma(4, 10, [(2, IO, AIR(body=(0, 30, 0), look=(0, -8), rightArm=PR_R_FRONT, leftArm=PR_L_BEAD)),
                               (4, EX, AIR(body=(-10, -34, 0), ll=(-40, 20, 70), look=(4, 10), rightArm=HR((0.85, 0.05, -0.5), (0.95, 1.35, -0.3)), leftArm=PR_L_BEAD))]))
anim("pr_a3", 10, prma(4, 10, [(2, IO, AIR(body=(16, 0, 0), look=(-6, 0), rightArm=PR_R_UP, leftArm=HL((-0.5, 0.85, 0.0), (-0.45, 2.0, -0.2)))),
                               (4, EX, AIR(body=(-24, 0, 0), rl=(10, 20, 40), ll=(20, 20, 30), look=(14, 0), rightArm=HR((-0.25, -0.35, -0.9), (-0.15, 0.85, -0.55)), leftArm=HL((0.25, -0.35, -0.9), (0.15, 0.85, -0.55))))]))
anim("pr_slam", 15, seq([(0, LIN, PR_AIR0),
     (2, OQ, AIR(body=(14, 0, 0), rl=(-72, 15, 112), ll=(-62, 15, 104), look=(-12, 0), rightArm=PR_R_UP, leftArm=HL((-0.2, 0.75, -0.62), (-0.15, 1.95, -0.58)))),
     (4, EX, AIR(body=(-52, 0, 0), rl=(18, 15, 64), ll=(8, 15, 52), look=(30, 0), rightArm=HR((0.15, -0.2, -0.96), (0.13, 0.8, -0.76)), leftArm=HL((-0.15, -0.2, -0.96), (-0.13, 0.8, -0.76)))),
     (9, LIN, dict(body=(-48, 0, 0))), (15, IO, PR_STANCE)]))

# ── 기술 ──
# 흑건 투척: 왼어깨 앞까지 오른손을 감았다가(3) 몸을 펴며 손등으로 가로로 뿌림(5)
anim("pr_throw", 14, prstrike(14, [
    (3, IO, G(body=(-6, 40, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(0, -14), sink=0.06, rightArm=HR((-0.6, -0.2, -0.75), (-0.35, 1.45, -0.3)), leftArm=PR_L_BEAD)),
    (5, EX, G(body=(-10, -34, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(4, 12), sink=0.08, z=0.12, rightArm=HR((0.95, 0.1, -0.25), (1.05, 1.42, -0.35)), leftArm=PR_L_BEAD)),
], hold_to=8))
# 연속 투척 (흑건 사수): 좌우로 번갈아 세 번 뿌림
anim("pr_volley", 18, seq([(0, LIN, PR_STANCE)] + [
    (t, EX if k % 2 else IO, G(body=(-8, (-34 if k % 2 else 34) * (1 if (k // 2) % 2 == 0 else -1), 0), rl=FIGHT_RL, ll=FIGHT_LL, sink=0.08,
                                rightArm=HR((0.95, 0.1, -0.25), (1.05, 1.42, -0.35)) if k % 2 else HR((-0.6, -0.2, -0.75), (-0.35, 1.45, -0.3)),
                                leftArm=HL((-0.95, 0.1, -0.25), (-1.05, 1.42, -0.35)) if not k % 2 else HL((0.6, -0.2, -0.75), (0.35, 1.45, -0.3))))
    for k, t in enumerate((2, 4, 7, 9, 12, 14))] + [(18, IO, PR_STANCE)]))
# 세례영창: 무릎을 굽히지 않고 곧게 서서 두 손을 가슴 앞에 모으고 고개를 숙임 (길게 버팀 · 루프)
PR_PRAY = G(body=(-6, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(22, 0), rightArm=PR_PRAY_R, leftArm=PR_PRAY_L)
anim("pr_chant", 40, seq([(0, LIN, PR_STANCE), (4, IO, PR_PRAY), (20, IO, dict(body=(-7, 0, 0), head=(-29, 0, 0))), (40, IO, PR_PRAY)]), loop=True, ret=4)
# 영창 끝: 모은 손을 앞으로 활짝 펼침
anim("pr_amen", 14, seq([(0, LIN, PR_PRAY),
     (3, EX, G(body=(8, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(-14, 0), rightArm=HR((0.7, 0.35, -0.6), (0.95, 1.75, -0.5)), leftArm=HL((-0.7, 0.35, -0.6), (-0.95, 1.75, -0.5)))),
     (8, LIN, dict(body=(8, 0, 0))), (14, IO, PR_STANCE)]))
# 성역 결계: 한쪽 무릎을 꿇고 오른손바닥을 땅에 댐
PR_KNEEL = G(body=(-18, 0, 0), rl=KNEEL_RL, ll=KNEEL_LL, look=(14, 0), rightArm=HR((0.1, -0.9, -0.4), (0.25, 0.1, -0.55)), leftArm=PR_L_BEAD)
anim("pr_sanct", 22, seq([(0, LIN, PR_STANCE), (4, OQ, PR_KNEEL), (6, EX, dict(PR_KNEEL, body=(-22, 0, 0))), (16, LIN, PR_KNEEL), (22, IO, PR_STANCE)]))
# 말뚝 박기: 낮게 파고들며 흑건 셋을 한 손에 모아 곧게 찔러 넣음
anim("pr_stake", 14, prstrike(14, [
    (2, IO, G(body=(-20, -18, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(10, 6), sink=0.12, rightArm=R_CHAMBER, leftArm=PR_L_BEAD)),
    (4, EX, G(body=(-28, 14, 0), rl=DEEP_RL, ll=DEEP_LL, look=(18, -6), sink=0.18, z=0.35, rightArm=PR_R_PALM, leftArm=L_BACK_LO)),
], hold_to=8))
# 성수 뿌리기: 왼손 병을 가슴에서 바깥으로 두 번 뿌림
anim("pr_water", 14, seq([(0, LIN, PR_STANCE),
     (2, IO, G(body=(-4, 28, 0), rl=FIGHT_RL, ll=FIGHT_LL, rightArm=PR_R_KEYS, leftArm=HL((0.5, -0.4, -0.75), (0.25, 1.35, -0.35)))),
     (4, EX, G(body=(-8, -26, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(0, 10), rightArm=PR_R_KEYS, leftArm=HL((-0.9, 0.15, -0.4), (-1.0, 1.45, -0.4)))),
     (7, IO, G(body=(-4, 20, 0), rl=FIGHT_RL, ll=FIGHT_LL, rightArm=PR_R_KEYS, leftArm=HL((0.5, -0.4, -0.75), (0.25, 1.35, -0.35)))),
     (9, EX, G(body=(-8, -30, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(0, 12), rightArm=PR_R_KEYS, leftArm=HL((-0.9, 0.15, -0.4), (-1.0, 1.45, -0.4)))),
     (14, IO, PR_STANCE)]))
# 체술: 장타(두 손바닥 겹쳐 곧게) · 무릎 올려치기
anim("pr_palm", 14, prstrike(14, [
    (2, IO, G(body=(-8, -30, 0), rl=FIGHT_RL, ll=FIGHT_LL, sink=0.14, rightArm=R_CHAMBER, leftArm=L_CHAMBER)),
    (4, EX, G(body=(-20, 6, 0), rl=DEEP_RL, ll=DEEP_LL, look=(12, -2), sink=0.2, z=0.32, rightArm=PR_R_PALM, leftArm=PR_L_PALM)),
], hold_to=8))
anim("pr_knee", 12, prstrike(12, [
    (2, IO, G(body=(-14, -10, 0), rl=FIGHT_RL, ll=FIGHT_LL, sink=0.14, rightArm=L_COLLAR and HR((0.05, -0.1, -1), (0.05, 1.45, -0.62)), leftArm=L_COLLAR)),
    (4, EX, _hop(dict(G(body=(10, -8, 0), rl=(-6, 10, 18), ll=(-6, 10, 18), look=(-10, 0), rightArm=R_CHAMBER, leftArm=L_COLLAR), rightLeg=(-110, 0, 10, 100)), 0.2, 0.15)),
], hold_to=7))
# 봉인 수녀: 붉은 성의 묶기 — 두 팔을 앞으로 내던졌다가(4) 끌어당김(9)
anim("pr_bind", 16, seq([(0, LIN, PR_STANCE),
     (2, IO, G(body=(4, -20, 0), rl=FIGHT_RL, ll=FIGHT_LL, rightArm=R_CHAMBER, leftArm=L_CHAMBER)),
     (4, EX, G(body=(-18, 4, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(8, 0), sink=0.08, z=0.15, rightArm=PR_R_PALM, leftArm=PR_L_PALM)),
     (9, OQ, G(body=(10, -6, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(-6, 0), sink=0.06, rightArm=R_CHAMBER, leftArm=L_CHAMBER)),
     (16, IO, PR_STANCE)]))
# 각성 '성령 강림': 두 팔을 하늘로 활짝 펼치고 고개를 젖힘
PR_SKY = G(body=(14, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(-36, 0), rightArm=HR((0.6, 0.75, -0.2), (0.9, 2.05, -0.3)), leftArm=HL((-0.6, 0.75, -0.2), (-0.9, 2.05, -0.3)))
anim("pr_awaken", 30, seq([(0, LIN, PR_STANCE), (6, IO, PR_PRAY), (10, EX, PR_SKY), (24, LIN, dict(PR_SKY, body=(16, 0, 0))), (30, IO, PR_STANCE)]))
# 각성기 '최후의 세례': 오른손을 하늘로 들어(8) 빛기둥을 내리꽂듯 땅까지 내려침(14)
anim("pr_ult", 40, seq([(0, LIN, PR_STANCE), (8, IO, G(body=(10, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(-30, 0), rightArm=R_UP_HIGH, leftArm=PR_L_BEAD)),
     (14, EX, G(body=(-24, 0, 0), rl=KNEEL_RL, ll=KNEEL_LL, look=(18, 0), rightArm=HR((0.1, -0.9, -0.4), (0.25, 0.1, -0.55)), leftArm=PR_L_BEAD)),
     (32, LIN, dict(body=(-22, 0, 0))), (40, IO, PR_STANCE)]))


# ═════════ 체술 대행자 · 타락 (참고: 2D 격투 도트 — 팔극 계열의 낮고 넓은 자세, 손바닥 위주의 짧고 무거운 타격.
#   2D 는 옆에서만 보이니 몸통 비틀기(yaw)를 크게 줘 3인칭 뒤에서도 '어깨로 미는' 게 보이게 옮김. 손바닥 끝 정지 2틱으로 묵직함) ═════════
PRB_R_FIST = HR((0.45, -0.7, 0.55), (0.3, 1.0, -0.12))          # 오른주먹 허리
PRB_L_OPEN = HL((-0.12, -0.35, -0.93), (-0.12, 1.36, -0.62))    # 왼손바닥을 가슴 높이 앞으로 세움
# 체술 기본 자세 (받은 그림 1): 곧게 서서 오른팔은 편히 늘어뜨리고, 왼팔은 팔꿈치를 굽혀 주먹을 가슴 높이 옆에 듦 · 고개를 살짝 기울임
PRB_R_HANG = HR((0.1, -1, 0.1), (0.37, 0.66, 0.08))
PRB_L_RAISE = HL((-0.1, -1, 0.1), (-0.37, 0.66, 0.08))   # 손을 올리지 않고 두 팔 모두 편히 늘어뜨림
PRB_STANCE = solved(G(body=(0, 6, 0), rl=(2, 6, 4), ll=(-6, 8, 8), look=(4, -8), rightArm=PRB_R_HANG, leftArm=PRB_L_RAISE))
anim("stance_prb", 60, seq([(0, LIN, PRB_STANCE), (30, IO, dict(body=(-1, 6, 0), leftArm=HL((-0.1, -1, 0.12), (-0.37, 0.67, 0.1)))), (60, IO, PRB_STANCE)]), loop=True, ret=0)
anim("stance_prb_arms", 40, seq([(0, LIN, dict(body=(0, 6, 0), head=(4, -8, 0), rightArm=PRB_R_HANG, leftArm=PRB_L_RAISE)), (40, IO, dict(body=(0, 6, 0)))]), loop=True, ret=0)
# 타락: 같은 자세에서 두 팔을 조금 벌리고 손바닥을 아래로 — 여유 있게 내려다보는 자세
# 타락 기본 자세 (받은 그림 2): 두 팔을 양옆으로 벌려 팔꿈치를 굽히고 손바닥을 위로 (맞아들이듯), 한 발을 비스듬히 내딛고 몸을 살짝 젖힘
PRF_R_OPEN = HR((0.68, -0.72, -0.05), (0.86, 1.16, -0.26))
PRF_L_OPEN = HL((-0.68, -0.72, -0.05), (-0.86, 1.16, -0.26))
PRF_STANCE = solved(G(body=(4, 8, 0), rl=(4, 4, 4), ll=(-16, 14, 14), look=(-4, -6), rightArm=PRF_R_OPEN, leftArm=PRF_L_OPEN))
anim("stance_prf", 60, seq([(0, LIN, PRF_STANCE), (30, IO, dict(body=(5, 8, 0))), (60, IO, PRF_STANCE)]), loop=True, ret=0)
anim("stance_prf_arms", 40, seq([(0, LIN, dict(body=(4, 8, 0), head=(-4, -6, 0), rightArm=PRF_R_OPEN, leftArm=PRF_L_OPEN)), (40, IO, dict(body=(4, 8, 0)))]), loop=True, ret=0)
PRB_GUARD = G(body=(-10, -20, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(6, 16), sink=0.1, rightArm=HR((0.2, -0.55, -0.8), (0.0, 1.55, -0.45)), leftArm=HL((-0.1, -0.35, -0.93), (-0.08, 1.5, -0.6)))
guard_loop("guard_prb", PRB_GUARD, dict(body=(-11, 20, 0)))

def prbstrike(end, frames, hold_to=None, settle=None, base=None, ready=None, tail=0):
    """ready 가 있으면: 싸울 태세에서 시작해 태세로 돌아온 뒤 (end), tail 틱 동안 천천히 대기 자세로 (연타 사이에 곧게 섰다 숙였다 하지 않게 — 게임 촬영에서 찾음)"""
    b = base or PRB_STANCE
    r = ready or b
    fr = [(0, LIN, r)] + frames
    t_hit, _, hit = frames[-1]
    if hold_to: fr.append((hold_to, LIN, hit))
    if settle: fr.append(settle)
    fr.append((end, IO, r))
    if ready is not None and tail: fr.append((end + tail, IO, b))
    return seq(fr)

# 체술 평타 사이 태세: 낮게 반쯤 앉아 왼손바닥을 앞에 세우고 오른주먹은 허리 (팔극 기본 손)
PRB_READY = G(body=(-8, -22, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(6, 16), sink=0.1, rightArm=PRB_R_FIST, leftArm=HL((-0.25, -0.55, -0.8), (-0.2, 1.22, -0.5)))

PRB_R_PALM = HR((0.06, -0.08, -1), (0.1, 1.32, -0.66))
PRB_L_PALM = HL((-0.06, -0.08, -1), (-0.1, 1.32, -0.66))
# 1 앞손 장타 (짧게 찔러 넣음) · 2 뒷손 훅 장타 (어깨를 크게 돌려 옆으로 쓸어침 — 영상의 팔 잔상) · 3 낮게 앉으며 몸통 장타 ·
# 4 팔꿈치 올려치기 · 5 발을 구르며 두 손바닥 (쌍장, 날려보냄)
anim("prb_1", 15, prbstrike(9, [
    (2, IO, G(body=(-8, 16, 0), rl=(20, 16, 34), ll=(-26, 16, 40), look=(4, -12), sink=0.08, rightArm=PRB_R_FIST, leftArm=HL((-0.4, -0.6, -0.3), (-0.3, 1.2, -0.2)))),
    (3, EX, aimed(G(body=(-12, -22, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(6, 18), sink=0.14, z=0.22, rightArm=PRB_R_FIST, leftArm=PRB_L_PALM), "leftArm", 0.04)),
], hold_to=5, ready=PRB_READY, tail=6))
anim("prb_2", 17, prbstrike(11, [
    (2, IO, G(body=(-6, -52, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(0, 30), sink=0.1, rightArm=HR((0.85, -0.15, 0.4), (0.8, 1.25, 0.3)), leftArm=L_CHAMBER)),
    (4, EX, aimed(G(body=(-14, 34, 0), rl=DEEP_RL, ll=DEEP_LL, look=(8, -26), sink=0.16, z=0.24, rightArm=HR((-0.45, -0.1, -0.88), (-0.4, 1.36, -0.5)), leftArm=L_BACK_LO), "rightArm", -0.05)),
], hold_to=6, settle=(8, IO, G(body=(-12, 26, 0), rl=DEEP_RL, ll=DEEP_LL, sink=0.12, z=0.18, rightArm=HR((-0.45, -0.1, -0.88), (-0.4, 1.36, -0.5)), leftArm=L_BACK_LO)), ready=PRB_READY, tail=6))
anim("prb_3", 17, prbstrike(11, [
    (2, IO, G(body=(-8, 24, 0), rl=WIDE_RL, ll=WIDE_LL, look=(8, -18), sink=0.18, rightArm=PRB_R_FIST, leftArm=L_CHAMBER)),
    (4, EX, aimed(G(body=(-16, -18, 0), rl=(30, 20, 60), ll=(-30, 20, 70), look=(14, 14), sink=0.32, z=0.25, rightArm=PRB_R_FIST, leftArm=HL((-0.08, -0.45, -0.89), (-0.1, 0.95, -0.7))), "leftArm", 0.04)),
], hold_to=7, ready=PRB_READY, tail=6))
anim("prb_4", 17, prbstrike(11, [
    (2, IO, G(body=(-20, 14, 0), rl=WIDE_RL, ll=WIDE_LL, look=(14, -6), sink=0.2, rightArm=HR((0.4, -0.8, 0.4), (0.35, 0.65, -0.2)), leftArm=PRB_L_OPEN)),
    (4, EX, _hop(G(body=(-4, 22, 0), rl=LUNGE_RL2, ll=LUNGE_LL2, look=(6, -18), z=0.18, rightArm=HR((-0.05, 0.6, -0.8), (0.22, 1.82, -0.12)), leftArm=PRB_L_OPEN), 0.06)),   # 팔꿈치 끝으로 턱을 올려침: 팔을 접어 주먹은 귀 옆, 몸은 곧게 (전엔 몸을 젖히고 팔을 하늘로 — 게임 촬영에서 뒤로 넘어지는 듯 보였음)
], hold_to=6, ready=PRB_READY, tail=6))
anim("prb_5", 22, prbstrike(16, [
    (3, IO, G(body=(-4, -40, 0), rl=(20, 16, 50), ll=(-60, 16, 90), look=(0, 20), sink=0.04, rightArm=R_CHAMBER, leftArm=L_CHAMBER)),
    (6, EX, G(body=(-10, 0, 0), rl=(30, 14, 30), ll=(-46, 14, 78), look=(6, 0), sink=0.36, z=0.3, rightArm=PRB_R_PALM, leftArm=PRB_L_PALM)),   # 팔극: 상체는 곧게 세우고 다리로 깊게 앉으며 몸이 통째로 '떨어지듯' (전엔 상체를 22° 숙여 달려드는 듯 보였음)
], hold_to=10, settle=(13, IO, G(body=(-8, 0, 0), rl=(30, 14, 30), ll=(-46, 14, 78), look=(4, 0), sink=0.32, z=0.26, rightArm=PRB_R_PALM, leftArm=PRB_L_PALM)), ready=PRB_READY, tail=6))
anim("prb_rise", 17, prbstrike(11, [
    (2, IO, G(body=(-26, -20, 0), rl=WIDE_RL, ll=WIDE_LL, look=(16, 8), sink=0.28, rightArm=HR((0.35, -0.9, 0.25), (0.3, 0.5, -0.25)), leftArm=PRB_L_OPEN)),
    (4, EX, _hop(G(body=(5, 10, 0), rl=(6, 6, 2), ll=(-30, 6, 20), look=(-16, -6), rightArm=R_UPTHRUST, leftArm=L_BACK_LO), 0.25)),
], hold_to=7, ready=PRB_READY, tail=6))
PRB_AIR0 = solved(AIR(body=(0, 20, 0), rightArm=PRB_R_FIST, leftArm=PRB_L_OPEN))
def prbma(t_hit, end, frames, hold=2):
    fr = [(0, LIN, PRB_AIR0)] + frames
    hit = next((p for t, e, p in frames if t == t_hit), None)
    if hit and hold: fr.append((t_hit + hold, LIN, hit))
    fr.append((end, IO, PRB_AIR0))
    return seq(fr)
anim("prb_a1", 10, prbma(3, 10, [(1, IO, AIR(body=(0, -34, 0), rightArm=PRB_R_FIST, leftArm=L_CHAMBER)), (3, EX, aimed(AIR(body=(-10, -20, 0), look=(6, 16), rightArm=PRB_R_FIST, leftArm=PRB_L_PALM), "leftArm", 0.04))]))
anim("prb_a2", 10, prbma(4, 10, [(2, IO, AIR(body=(-4, -20, 0), rl=(-70, 10, 100), rightArm=R_CHAMBER, leftArm=L_CHAMBER)),
                                 (4, EX, AIR(body=(-8, -10, 0), rl=(-95, 10, 10), ll=(20, 15, 40), look=(4, 4), rightArm=R_BACK_LO, leftArm=L_BACK_LO))]))
anim("prb_a3", 10, prbma(4, 10, [(2, IO, AIR(body=(14, 0, 0), look=(-8, 0), rightArm=R_UP_HIGH, leftArm=L_UP_HIGH)),
                                 (4, EX, AIR(body=(-24, 0, 0), rl=(10, 20, 40), ll=(20, 20, 30), look=(14, 0), rightArm=HR((0.1, -0.4, -0.9), (0.08, 0.85, -0.55)), leftArm=HL((-0.1, -0.4, -0.9), (-0.08, 0.85, -0.55))))]))
anim("prb_slam", 15, seq([(0, LIN, PRB_AIR0),
     (2, OQ, AIR(body=(14, 0, 0), rl=(-72, 15, 112), ll=(-62, 15, 104), look=(-12, 0), rightArm=R_UP_HIGH, leftArm=L_UP_HIGH)),
     (4, EX, AIR(body=(-52, 0, 0), rl=(18, 15, 64), ll=(8, 15, 52), look=(30, 0), rightArm=HR((0.12, -0.2, -0.96), (0.13, 0.8, -0.76)), leftArm=HL((-0.12, -0.2, -0.96), (-0.13, 0.8, -0.76)))),
     (9, LIN, dict(body=(-48, 0, 0))), (15, IO, PRB_STANCE)]))

# ── 체술 기술 ──
# 섬광 장타: 낮게 몸을 숙이고 왼손바닥을 내민 채 미끄러짐 (돌진 내내 유지) → 끝에서 쌍장
PRB_LUNGE = G(body=(-30, -10, 0), rl=(36, 8, 14), ll=(-60, 8, 50), look=(20, 6), sink=0.22, z=0.2, rightArm=R_BACK_LO, leftArm=PRB_L_PALM)
anim("prb_flash", 16, seq([(0, LIN, PRB_STANCE), (2, OQ, PRB_LUNGE), (9, LIN, PRB_LUNGE),
     (11, EX, G(body=(-22, 0, 0), rl=DEEP_RL, ll=DEEP_LL, look=(12, 0), sink=0.26, z=0.35, rightArm=PRB_R_PALM, leftArm=PRB_L_PALM)),
     (13, LIN, dict(body=(-20, 0, 0))), (16, IO, PRB_STANCE)]))
# 흑건 올려베기: 쪼그려 앉아 양손 흑건을 앞으로 겨눔(6) → 솟구치며 오른손을 위로 걷어 올림(9)
PRB_CROUCH = G(body=(-18, 16, 0), rl=(40, 18, 120), ll=(-40, 18, 110), look=(14, -10), sink=0.55,
               rightArm=HR((0.15, -0.5, -0.85), (0.12, 0.95, -0.6)), leftArm=HL((-0.15, -0.45, -0.88), (-0.12, 1.0, -0.62)))
anim("prb_keyrise", 18, seq([(0, LIN, PRB_STANCE), (3, OQ, PRB_CROUCH), (6, LIN, PRB_CROUCH),
     (9, EX, _hop(G(body=(18, -6, 0), rl=(6, 6, 4), ll=(-36, 6, 30), look=(-34, 0), rightArm=HR((0.12, 0.98, -0.15), (0.12, 2.2, -0.2)), leftArm=L_BACK_LO), 0.35)),
     (12, LIN, dict(body=(18, -6, 0))), (18, IO, PRB_STANCE)]))
# 메치기: 앞으로 손을 뻗어 잡고(3) → 몸을 돌려 어깨 위로 들어(9) → 땅에 내리꽂음(13)
anim("prb_throw", 26, seq([(0, LIN, PRB_STANCE),
     (3, EX, G(body=(-14, 6, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(6, 0), z=0.2, rightArm=HR((0.05, -0.1, -1), (0.05, 1.42, -0.66)), leftArm=L_COLLAR)),
     (9, IO, G(body=(14, -60, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-20, 30), sink=0.12, rightArm=R_UP_HIGH, leftArm=L_UP_HIGH)),
     (13, EX, G(body=(-48, -100, 0), rl=DEEP_RL, ll=DEEP_LL, look=(30, 40), sink=0.35, rightArm=HR((0.1, -0.5, -0.86), (0.1, 0.55, -0.7)), leftArm=HL((-0.1, -0.5, -0.86), (-0.1, 0.55, -0.7)))),
     (20, LIN, dict(body=(-44, -100, 0))), (26, IO, PRB_STANCE)]))
# 나선 장타: 오른손바닥을 곧게 박아 넣고 손목을 비틀어 그대로 버팀 (상대가 붉은 나선에 감김)
anim("prb_helix", 22, seq([(0, LIN, PRB_STANCE),
     (2, IO, G(body=(-6, -46, 0), rl=FIGHT_RL, ll=FIGHT_LL, sink=0.1, rightArm=R_CHAMBER, leftArm=PRB_L_OPEN)),
     (4, EX, aimed(G(body=(-14, 24, 0), rl=DEEP_RL, ll=DEEP_LL, look=(10, -20), sink=0.2, z=0.3, rightArm=PRB_R_PALM, leftArm=L_BACK_LO), "rightArm", 0.0)),
     (16, LIN, dict(body=(-16, 26, 0))), (22, IO, PRB_STANCE)]))
# 각성기 '섬광 연무' 돌진: 섬광 장타 자세를 길게
anim("prb_rush", 30, seq([(0, LIN, PRB_STANCE), (3, OQ, PRB_LUNGE), (30, LIN, PRB_LUNGE)]))
# 체술 각성 '성령 강림': 숨을 들이쉬며 두 손을 허리로 → 진각(발을 내리찍음)과 함께 두 손바닥을 양옆으로 내밀어 기를 터뜨림 → 천천히 거둠
PRBA_IN = G(body=(4, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(-6, 0), rightArm=R_CHAMBER, leftArm=L_CHAMBER)
PRBA_OUT = G(body=(-6, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(6, 0), sink=0.22, rightArm=HR((0.97, -0.1, -0.2), (1.18, 1.3, -0.25)), leftArm=HL((-0.97, -0.1, -0.2), (-1.18, 1.3, -0.25)))
anim("prb_awaken", 40, seq([(0, LIN, PRB_STANCE), (10, IO, PRBA_IN), (16, LIN, dict(PRBA_IN, body=(6, 0, 0))), (18, EX, PRBA_OUT), (32, LIN, dict(PRBA_OUT, body=(-7, 0, 0))), (40, IO, PRB_STANCE)]))
# 타락 각성 '진흙의 축복': 몸을 웅크려 감싸 쥐었다가 → 고개를 젖히고 두 팔을 활짝 벌려 웃음 (어깨가 들썩임)
PRFA_CURL = G(body=(-36, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(26, 0), sink=0.25, rightArm=HR((-0.3, -0.6, -0.74), (-0.1, 1.05, -0.35)), leftArm=HL((0.3, -0.6, -0.74), (0.1, 1.0, -0.35)))
PRFA_OPEN = G(body=(18, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(-34, 0), rightArm=HR((0.95, 0.15, -0.1), (1.15, 1.55, -0.1)), leftArm=HL((-0.95, 0.15, -0.1), (-1.15, 1.55, -0.1)))
# 타락 각성 (382틱 = 참고 보구 장면 39.9~59.0초): 두 팔을 벌리고 섬 → 더 활짝 → 검은 진흙에 잠김 (고개를 숙임) → 세 머리 뱀 · 붉은 고리 → 검은 해 아래 두 팔을 옆으로 펼침 (등)
PRFA_WIDE = G(body=(6, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(-6, 0), rightArm=HR((0.9, -0.42, -0.1), (1.0, 0.95, -0.25)), leftArm=HL((-0.9, -0.42, -0.1), (-1.0, 0.95, -0.25)))
PRFA_HIGH = G(body=(14, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(-24, 0), rightArm=HR((0.92, 0.15, -0.2), (1.08, 1.5, -0.3)), leftArm=HL((-0.92, 0.15, -0.2), (-1.08, 1.5, -0.3)))
PRFA_SINK = G(body=(-14, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(30, 0), rightArm=HR((0.85, -0.5, -0.1), (0.95, 0.8, -0.2)), leftArm=HL((-0.85, -0.5, -0.1), (-0.95, 0.8, -0.2)))
PRFA_SPAN = G(body=(4, 0, 0), rl=(2, 6, 6), ll=(-4, 6, 8), look=(-18, 0), rightArm=HR((0.98, -0.12, 0.05), (1.1, 1.28, 0.02)), leftArm=HL((-0.98, -0.12, 0.05), (-1.1, 1.28, 0.02)))
# 마지막 자세 (받은 그림): 왼팔을 옆으로 들어 팔꿈치를 꺾고 손바닥을 펴 머리 위로 · 오른팔은 옆으로 비스듬히 내려 뻗음 · 몸을 살짝 젖히고 비틀어 고개를 숙여 내려다봄
PRFA_RAISE = G(body=(7, 12, 0), rl=(2, 6, 4), ll=(-6, 8, 10), look=(14, -8), rightArm=HR((0.72, -0.62, 0.3), (0.95, 0.74, 0.32)), leftArm=HL((-0.85, 0.5, 0.12), (-0.66, 2.28, -0.04)))
anim("prf_awaken", 382, seq([(0, LIN, PRF_STANCE), (22, IO, PRFA_WIDE), (42, LIN, dict(PRFA_WIDE, body=(8, 0, 0))), (70, IO, PRFA_HIGH), (84, LIN, PRFA_HIGH),
     (100, IO, PRFA_SINK), (122, LIN, PRFA_SINK), (150, IO, PRFA_HIGH), (250, LIN, dict(PRFA_HIGH, body=(18, 0, 0))), (270, IO, PRFA_SPAN), (290, LIN, dict(PRFA_SPAN, body=(8, 0, 0))),
     (306, IO, PRFA_RAISE), (346, LIN, dict(PRFA_RAISE, body=(9, 14, 0))), (382, IO, PRFA_RAISE)]))
# 체술 각성기 '진각 붕권' (150틱, 참고 영상의 흐름 · 컷신 prb_ult 와 같은 틱):
#   0~14 곧게 서서 노려봄 → 15~23 왼무릎을 높이 들어 → 24 진각 (발을 내리찍으며 깊게 주저앉음) → 33~48 낮게 숙여 내달림 →
#   49~86 상대 가슴에 오른주먹을 붙이고 힘을 모음 → 87 허리를 비틀며 깊게 내딛어 주먹을 내지름 (붕권) → 끝까지 그 자세로 버팀 → 제자리로
PRBU_READY = G(body=(-2, -6, 0), rl=STAND_RL, ll=STAND_LL, look=(4, 6), rightArm=R_CHAMBER, leftArm=L_CHAMBER)
PRBU_KNEE = dict(G(body=(4, -10, 0), rl=STAND_RL, ll=STAND_LL, look=(10, 8), rightArm=R_CHAMBER, leftArm=HL((-0.3, -0.4, -0.85), (-0.2, 1.25, -0.5))), leftLeg=(-108, -6, -6, 122))
PRBU_STOMP = G(body=(-8, -16, 0), rl=WIDE_RL, ll=(-30, 18, 40), look=(14, 12), sink=0.28, rightArm=R_CHAMBER, leftArm=HL((-0.25, -0.35, -0.9), (-0.2, 1.15, -0.6)))
PRBU_DASH = G(body=(-34, 0, 0), rl=DEEP_RL, ll=DEEP_LL, look=(28, 0), sink=0.22, z=0.15, rightArm=R_CHAMBER, leftArm=HL((-0.2, -0.3, -0.93), (-0.15, 1.0, -0.65)))
PRBU_PRESS = G(body=(-6, 10, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(8, -10), sink=0.1, rightArm=HR((0.25, -0.5, -0.83), (0.12, 1.3, -0.55)), leftArm=HL((-0.3, -0.55, -0.78), (-0.05, 1.2, -0.42)))
PRBU_STRIKE = aimed(G(body=(-14, 34, 0), rl=DEEP_RL, ll=DEEP_LL, look=(10, -30), sink=0.24, z=0.18, rightArm=HR((0.08, 0.05, -1.0), (0.1, 1.36, -0.98)), leftArm=HL((-0.45, -0.7, 0.55), (-0.32, 1.0, 0.05))), "rightArm", 0.0)
anim("prb_ult", 150, seq([(0, LIN, PRB_STANCE), (6, IO, PRBU_READY), (14, LIN, dict(PRBU_READY, body=(-2, -8, 0))),
     (20, IO, PRBU_KNEE), (23, LIN, PRBU_KNEE), (24, EX, PRBU_STOMP), (32, LIN, PRBU_STOMP),
     (35, IO, PRBU_DASH), (48, LIN, PRBU_DASH), (52, IO, PRBU_PRESS), (70, LIN, dict(PRBU_PRESS, body=(-7, 12, 0))), (86, LIN, dict(PRBU_PRESS, body=(-6, 6, 0))),
     (88, EX, PRBU_STRIKE), (140, LIN, dict(PRBU_STRIKE, body=(-12, 34, 0))), (150, IO, PRB_STANCE)]))

# ── 타락 기술 ──
PRF_PUSH = G(body=(-16, 0, 0), rl=DEEP_RL, ll=DEEP_LL, look=(10, 0), sink=0.2, z=0.2,
             rightArm=HR((0.15, -0.35, -0.92), (0.2, 1.0, -0.66)), leftArm=HL((-0.15, -0.35, -0.92), (-0.2, 1.0, -0.66)))
anim("prf_mud", 16, seq([(0, LIN, PRF_STANCE), (3, IO, G(body=(6, 30, 0), rl=FIGHT_RL, ll=FIGHT_LL, rightArm=R_CHAMBER, leftArm=L_CHAMBER)), (6, EX, PRF_PUSH), (11, LIN, PRF_PUSH), (16, IO, PRF_STANCE)]))
# 검은 포옹: 두 팔을 활짝 벌렸다가(4) 앞으로 끌어안음(8) — 버팀
PRF_OPEN = G(body=(10, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(-8, 0), rightArm=HR((0.9, 0.2, -0.3), (1.0, 1.55, -0.35)), leftArm=HL((-0.9, 0.2, -0.3), (-1.0, 1.55, -0.35)))
PRF_HUG = G(body=(-10, 0, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(6, 0), z=0.18, rightArm=HR((-0.3, -0.2, -0.93), (-0.25, 1.3, -0.6)), leftArm=HL((0.3, -0.2, -0.93), (0.25, 1.3, -0.6)))
anim("prf_embrace", 36, seq([(0, LIN, PRF_STANCE), (4, IO, PRF_OPEN), (8, EX, PRF_HUG), (30, LIN, PRF_HUG), (36, IO, PRF_STANCE)]))
# 저주의 소용돌이: 두 팔을 옆으로 내리고 손바닥을 펼친 채 고개를 숙임
PRF_SPREAD = G(body=(0, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(16, 0), rightArm=HR((0.85, -0.5, -0.1), (0.95, 0.8, -0.2)), leftArm=HL((-0.85, -0.5, -0.1), (-0.95, 0.8, -0.2)))
anim("prf_vortex", 20, seq([(0, LIN, PRF_STANCE), (5, IO, PRF_SPREAD), (20, LIN, PRF_SPREAD)]))
# 붉은 낙인: 오른손 손끝으로 허공에 엑스자를 그음 (4: 오른위→왼아래, 8: 왼위→오른아래)
anim("prf_x", 16, seq([(0, LIN, PRF_STANCE),
     (2, IO, G(body=(-4, 20, 0), rl=STAND_RL, ll=STAND_LL, rightArm=HR((0.6, 0.6, -0.5), (0.75, 1.9, -0.45)), leftArm=L_CHAMBER)),
     (4, EX, G(body=(-8, -16, 0), rl=STAND_RL, ll=STAND_LL, rightArm=HR((-0.4, -0.5, -0.76), (-0.45, 0.95, -0.5)), leftArm=L_CHAMBER)),
     (6, IO, G(body=(-4, -20, 0), rl=STAND_RL, ll=STAND_LL, rightArm=HR((-0.4, 0.6, -0.65), (-0.5, 1.9, -0.45)), leftArm=L_CHAMBER)),
     (8, EX, G(body=(-8, 16, 0), rl=STAND_RL, ll=STAND_LL, rightArm=HR((0.6, -0.5, -0.6), (0.6, 0.95, -0.5)), leftArm=L_CHAMBER)),
     (16, IO, PRF_STANCE)]))
# 타락 변신: 몸을 웅크려 가슴을 움켜쥐었다가(10~30) 두 팔을 벌리며 일어섬(36)
PRF_HUNCH = G(body=(-40, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(30, 0), sink=0.3, rightArm=HR((-0.3, -0.6, -0.74), (-0.05, 1.15, -0.35)), leftArm=HL((0.3, -0.6, -0.74), (0.05, 1.1, -0.35)))
anim("prf_fall", 60, seq([(0, LIN, PRB_STANCE), (10, IO, PRF_HUNCH), (30, LIN, dict(PRF_HUNCH, body=(-44, 0, 0))), (36, EX, PRF_OPEN), (52, LIN, PRF_OPEN), (60, IO, PRF_STANCE)]))
# 각성기 '흑심 범람': 두 팔을 활짝 벌려 손바닥을 위로, 고개를 젖힘 (길게)
PRF_HEART = G(body=(12, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(-30, 0), rightArm=HR((0.9, 0.25, -0.2), (1.05, 1.6, -0.25)), leftArm=HL((-0.9, 0.25, -0.2), (-1.05, 1.6, -0.25)))
# 걷기 (신부 · 체술 · 타락 — 위몸은 자세 그대로)
for _base, _name, _kw in [("stance_pr_arms", "stance_pr_walk", dict(thigh=(22, -28), knee=(4, 46, 14), twist=2)),
                          ("stance_prb_arms", "stance_prb_walk", dict(thigh=(20, -26), knee=(8, 50, 24), leg_roll=6)),
                          ("stance_prf_arms", "stance_prf_walk", dict(thigh=(24, -32), knee=(2, 42, 12), twist=3, sway=0))]:
    anim(_name, 16, walk_cycle(_pose0(_base), **_kw), loop=True, ret=0)
anim("prf_ult", 120, seq([(0, LIN, PRF_STANCE), (10, IO, PRF_HEART), (110, LIN, dict(PRF_HEART, body=(14, 0, 0))), (120, IO, PRF_STANCE)]))
# ── 체술 각성 '주먹뿐' (참고: 받은 마지막 싸움 장면 — 모든 걸 내려놓고 맨주먹으로 치고받음) ──
# 자세: 몸을 조금 숙이고 두 주먹을 턱 앞에 (상대를 노려봄)
PRK_STANCE = solved(G(body=(-8, -12, 0), rl=(10, 8, 12), ll=(-16, 8, 14), look=(8, 10), sink=0.04, rightArm=HR((0.2, -0.95, -0.2), (0.16, 1.3, -0.4)), leftArm=HL((-0.15, -0.9, -0.4), (-0.1, 1.4, -0.48))))
anim("stance_prk", 40, seq([(0, LIN, PRK_STANCE), (20, IO, dict(body=(-10, -12, 0))), (40, IO, PRK_STANCE)]), loop=True, ret=0)
anim("stance_prk_arms", 40, seq([(0, LIN, dict(body=(-8, -12, 0), head=(8, 10, 0), rightArm=HR((0.2, -0.95, -0.2), (0.16, 1.3, -0.4)), leftArm=HL((-0.15, -0.9, -0.4), (-0.1, 1.4, -0.48)))), (40, IO, dict(body=(-8, -12, 0)))]), loop=True, ret=0)
anim("stance_prk_walk", 16, walk_cycle(_pose0("stance_prk_arms"), thigh=(22, -28), knee=(6, 48, 18), twist=3), loop=True, ret=0)
PRK_R = HR((0.2, -0.95, -0.2), (0.16, 1.3, -0.4)); PRK_L = HL((-0.15, -0.9, -0.4), (-0.1, 1.4, -0.48))
# 평타 (한 방 한 방 무겁게 — 영상처럼 크게 당겼다가 온몸을 실어 내지르고, 맞은 자세로 잠깐 버팀):
#   1 왼 잽 · 2 오른 스트레이트 · 3 왼 훅 · 4 오른 어퍼 · 5 크게 휘둘러 내리치는 오른 주먹
# (12월 8일 다시 잡음 — 권투 자료 원리: 발이 밀고 → 엉덩이가 돌고 → 어깨가 돌며 → 팔이 뻗음. 치는 쪽 어깨가 '앞으로' 나오고,
#  주먹은 몸이 돌아간 쪽이 아니라 상대 중심으로 (aimed). 안 치는 손은 턱 가드. 어퍼는 몸을 젖히지 않고 턱을 당긴 채 짧게 감아올림)
anim("prk_1", 12, prbstrike(12, [   # 왼 잽: 앞무릎을 굽혀 살짝 내려앉으며 왼어깨를 내밀어 곧게
    (2, IO, G(body=(-8, 8, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(6, -6), sink=0.1, rightArm=PRK_R, leftArm=HL((-0.3, -0.6, -0.4), (-0.15, 1.42, -0.45)))),
    (4, EX, aimed(G(body=(-16, -30, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(10, 24), sink=0.14, z=0.26, rightArm=PRK_R, leftArm=HL((-0.05, 0.12, -1), (-0.1, 1.5, -1.0))), "leftArm", 0.05)),
], hold_to=7, base=PRK_STANCE))
anim("prk_2", 14, prbstrike(14, [   # 오른 스트레이트: 오른어깨를 뒤로 당겨 싣고(장전) → 뒷발을 돌리며 오른어깨가 앞으로
    (3, IO, G(body=(-4, -34, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(2, 28), sink=0.08, rightArm=HR((0.6, -0.3, 0.75), (0.45, 1.45, 0.32)), leftArm=PRK_L)),
    (5, EX, aimed(G(body=(-18, 38, 0), rl=DEEP_RL, ll=DEEP_LL, look=(10, -32), sink=0.16, z=0.32, rightArm=HR((0.05, 0.1, -1), (0.06, 1.42, -1.02)), leftArm=PRK_L), "rightArm", -0.03)),
], hold_to=9, base=PRK_STANCE))
anim("prk_3", 14, prbstrike(14, [   # 왼 훅: 팔꿈치를 90° 로 접은 채 왼어깨를 뒤로 감았다가(팔을 옆으로 펴지 않음) 엉덩이째 돌려 팔꿈치·주먹을 어깨 높이로 수평 휘둘러
    (3, IO, G(body=(-6, 40, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(6, -32), sink=0.12, rightArm=PRK_R, leftArm=HL((-0.85, -0.25, 0.3), (-0.55, 1.42, -0.2)))),
    (5, EX, aimed(G(body=(-16, -44, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(10, 36), sink=0.14, z=0.24, rightArm=PRK_R, leftArm=HL((-0.75, 0.05, -0.65), (0.15, 1.42, -0.8))), "leftArm", 0.08, 1.45)),
], hold_to=9, base=PRK_STANCE))
anim("prk_4", 14, prbstrike(14, [   # 오른 어퍼: 오른어깨를 낮게 당겨 무릎을 굽혔다가 → 뒷발로 밀며 엉덩이를 돌려 짧게 감아올림. 팔꿈치는 아래, 주먹은 턱 높이, 몸은 곧게 · 턱 당김
    (3, IO, G(body=(-18, -20, 0), rl=WIDE_RL, ll=WIDE_LL, look=(14, 16), sink=0.26, rightArm=HR((0.4, -0.85, 0.3), (0.3, 0.95, -0.25)), leftArm=PRK_L)),
    (5, EX, aimed(_hop(G(body=(-4, 26, 0), rl=LUNGE_RL2, ll=LUNGE_LL2, look=(8, -20), z=0.18, rightArm=HR((0.1, -0.4, -0.91), (0.05, 1.62, -0.5)), leftArm=PRK_L), 0.06), "rightArm", 0.0, 1.62)),
], hold_to=9, base=PRK_STANCE))
anim("prk_5", 20, prbstrike(20, [   # 크게 내리치는 오른 주먹: 팔을 굽혀 머리 뒤로 젖혀 감았다가(던지기처럼) → 깊게 내딛으며 위에서 아래로 상대 얼굴에
    (5, IO, G(body=(8, -46, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(-8, 36), sink=0.04, rightArm=HR((0.55, 0.62, 0.55), (0.3, 1.95, 0.4)), leftArm=HL((-0.3, -0.5, -0.8), (-0.2, 1.35, -0.62)))),
    (8, EX, aimed(G(body=(-26, 40, 0), rl=DEEP_RL, ll=DEEP_LL, look=(18, -30), sink=0.26, z=0.38, rightArm=HR((-0.25, -0.15, -0.96), (-0.3, 1.05, -0.92)), leftArm=L_BACK_LO), "rightArm", 0.0, 1.2)),
], hold_to=13, settle=(16, IO, G(body=(-20, 30, 0), rl=DEEP_RL, ll=DEEP_LL, look=(14, -24), sink=0.2, z=0.3, rightArm=HR((-0.3, -0.5, -0.8), (-0.25, 0.95, -0.6)), leftArm=PRK_L)), base=PRK_STANCE))
# 연계 기술 '멱살 난타': 왼손으로 멱살을 잡고(3) 오른 주먹 셋(5·11·17 → 각 +2틱 판정) → 크게 휘둘러 내리침(prk_5 와 같은 결)
PRK_HOLD = aimed(G(body=(-10, -10, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(8, 8), sink=0.06, z=0.12, leftArm=HL((-0.05, 0.0, -1), (-0.05, 1.4, -0.72)), rightArm=HR((0.6, -0.5, 0.6), (0.45, 1.3, 0.15))), "leftArm", 0.0)
PRK_PUNCH = aimed(dict(PRK_HOLD, body=(-14, 22, 0), rightArm=HR((0.05, 0.1, -1), (0.06, 1.42, -0.78))), "rightArm", 0.0)
anim("prk_grab", 30, seq([(0, LIN, PRK_STANCE), (3, EX, PRK_HOLD)] + [x for k in range(3) for x in ((3 + k * 6 + 2, IO, PRK_HOLD), (3 + k * 6 + 4, EX, PRK_PUNCH))] + [(26, LIN, PRK_PUNCH), (30, IO, PRK_HOLD)]))
anim("prk_hay", 18, prbstrike(18, [
    (5, IO, aimed(G(body=(6, -46, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(-8, 36), rightArm=HR((0.55, 0.62, 0.55), (0.3, 1.95, 0.4)), leftArm=HL((-0.05, 0.0, -1), (-0.05, 1.4, -0.72))), "leftArm", 0.0)),
    (8, EX, aimed(G(body=(-24, 40, 0), rl=DEEP_RL, ll=DEEP_LL, look=(16, -30), sink=0.24, z=0.32, rightArm=HR((-0.25, -0.2, -0.95), (-0.3, 1.0, -0.85)), leftArm=L_BACK_LO), "rightArm", 0.0, 1.2)),
], hold_to=13, base=PRK_STANCE))
# 평타 중: 맞받아치기 (몸을 비켜 숙이며 상대 주먹 너머로 오른 주먹 — 서로 엇갈리는 주먹)
anim("prk_counter", 14, prbstrike(14, [
    (2, IO, G(body=(-12, -20, 14), rl=FIGHT_RL, ll=FIGHT_LL, look=(10, 16), sink=0.14, rightArm=PRK_R, leftArm=PRK_L)),
    (4, EX, aimed(G(body=(-18, 28, 10), rl=DEEP_RL, ll=DEEP_LL, look=(10, -22), sink=0.16, z=0.25, rightArm=HR((-0.1, 0.25, -0.96), (-0.12, 1.55, -0.95)), leftArm=HL((-0.4, 0.2, -0.85), (0.0, 1.55, -0.6))), "rightArm", 0.0)),
], hold_to=9, base=PRK_STANCE))
# 공중: 두 주먹을 모아 내려침
anim("prk_hammer", 14, seq([(0, LIN, solved(AIR(body=(0, 0, 0), rightArm=PRK_R, leftArm=PRK_L))),
     (3, IO, AIR(body=(16, 0, 0), look=(-10, 0), rightArm=R_UP_HIGH, leftArm=L_UP_HIGH)),
     (6, EX, AIR(body=(-30, 0, 0), rl=(10, 20, 40), ll=(20, 20, 30), look=(18, 0), rightArm=HR((0.1, -0.3, -0.95), (0.06, 0.95, -0.6)), leftArm=HL((-0.1, -0.3, -0.95), (-0.06, 0.95, -0.6)))),
     (11, LIN, dict(body=(-28, 0, 0))), (14, IO, PRK_STANCE)]))
# ── 주먹뿐 기술 (타락 쪽 기술의 결을 맨주먹으로) ──
# 엇갈린 주먹 (← 엇갈린 붉은 선 · 낙인의 X): 왼 훅(4) → 오른 훅(9) — 두 주먹이 X 를 그림 → 두 주먹을 머리 위로 모아 내리침(16)
PRKX_LHOOK = G(body=(-12, -34, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(8, 24), sink=0.1, z=0.15, leftArm=HL((-0.6, -0.1, -0.79), (0.05, 1.42, -0.72)), rightArm=PRK_R)
PRKX_RHOOK = G(body=(-14, 34, 0), rl=LUNGE_RL2, ll=LUNGE_LL2, look=(8, -24), sink=0.1, z=0.2, rightArm=HR((0.6, -0.1, -0.79), (-0.05, 1.42, -0.72)), leftArm=PRK_L)
PRKX_UP = G(body=(10, 0, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(-12, 0), rightArm=R_UP_HIGH, leftArm=L_UP_HIGH)
PRKX_DOWN = G(body=(-32, 0, 0), rl=DEEP_RL, ll=DEEP_LL, look=(20, 0), sink=0.3, z=0.3, rightArm=HR((0.1, -0.3, -0.95), (0.06, 0.95, -0.62)), leftArm=HL((-0.1, -0.3, -0.95), (-0.06, 0.95, -0.62)))
anim("prk_x", 26, seq([(0, LIN, PRK_STANCE), (2, IO, dict(PRK_STANCE, body=(-8, 20, 0))), (4, EX, PRKX_LHOOK), (7, IO, dict(PRKX_LHOOK, body=(-12, -40, 0))), (9, EX, PRKX_RHOOK),
     (12, IO, PRKX_UP), (16, EX, PRKX_DOWN), (21, LIN, PRKX_DOWN), (26, IO, PRK_STANCE)]))
anim("prk_x2", 14, seq([(0, LIN, PRK_STANCE), (3, EX, PRKX_LHOOK), (5, IO, dict(PRKX_LHOOK, body=(-12, -40, 0))), (7, EX, PRKX_RHOOK), (10, LIN, PRKX_RHOOK), (14, IO, PRK_STANCE)]))
# 낚아채기 (← 붉은 채찍의 낚아채기): 팔을 뻗어 붙잡고(5) 끌어당겨(10) 무릎(14) → 머리로 받음(20)
PRKP_REACH = G(body=(-18, -10, 0), rl=DEEP_RL, ll=DEEP_LL, look=(14, 8), sink=0.16, z=0.35, leftArm=HL((-0.05, 0.05, -1), (-0.06, 1.45, -0.95)), rightArm=PRK_R)
PRKP_PULL = G(body=(4, 14, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(0, -8), sink=0.04, leftArm=HL((-0.2, -0.5, -0.84), (-0.05, 1.3, -0.35)), rightArm=PRK_R)
PRKP_KNEE = G(body=(-10, 6, 0), rl=(-80, 0, 0), ll=(6, 6, 6), look=(16, 0), z=0.1, leftArm=HL((-0.2, -0.4, -0.9), (-0.05, 1.32, -0.45)), rightArm=HR((0.2, -0.4, -0.9), (0.05, 1.32, -0.45)))
PRKP_HEAD = G(body=(-34, 0, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(30, 0), sink=0.12, z=0.3, leftArm=HL((-0.2, -0.4, -0.9), (-0.05, 1.25, -0.5)), rightArm=HR((0.2, -0.4, -0.9), (0.05, 1.25, -0.5)))
anim("prk_pull", 28, seq([(0, LIN, PRK_STANCE), (5, EX, PRKP_REACH), (8, LIN, PRKP_REACH), (11, IO, PRKP_PULL), (14, EX, PRKP_KNEE), (17, IO, dict(PRKP_PULL, body=(6, 0, 0))),
     (20, EX, PRKP_HEAD), (24, LIN, PRKP_HEAD), (28, IO, PRK_STANCE)]))
# 축제의 연타 (← 악심 축제): 좌우 주먹을 쏟아붓고(2~22, 2틱마다) → 두 손바닥으로 밀어 날림(28)
# 연타 한 방씩: 뻗는 팔은 끝까지 곧게 · 반대 팔은 허리로 당김 · 몸을 ±28° 꼬며 반 발 내딛음 (게임 촬영에서 두 주먹이 늘 가슴 앞에 머물러 보여 고침)
PRKF_L = aimed(G(body=(-14, -28, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(8, 24), sink=0.12, z=0.15, leftArm=HL((-0.03, 0.08, -1), (-0.04, 1.43, -0.83)), rightArm=PRB_R_FIST), "leftArm", 0.06)
PRKF_R = aimed(G(body=(-14, 28, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(8, -24), sink=0.12, z=0.15, rightArm=HR((0.03, 0.08, -1), (0.04, 1.43, -0.83)), leftArm=HL((-0.45, -0.7, 0.55), (-0.3, 1.0, -0.12))), "rightArm", -0.06)
PRKF_PALM = G(body=(-24, 0, 0), rl=DEEP_RL, ll=DEEP_LL, look=(16, 0), sink=0.26, z=0.35, rightArm=HR((0.12, -0.05, -0.99), (0.14, 1.25, -0.82)), leftArm=HL((-0.12, -0.05, -0.99), (-0.14, 1.25, -0.82)))
anim("prk_flurry", 36, seq([(0, LIN, PRK_STANCE)] + [x for k in range(11) for x in ((2 + k * 2, EX, PRKF_L if k % 2 == 0 else PRKF_R), (3 + k * 2, LIN, PRKF_L if k % 2 == 0 else PRKF_R))] + [(25, IO, dict(PRK_STANCE, body=(4, 0, 0))), (28, EX, PRKF_PALM), (32, LIN, PRKF_PALM), (36, IO, PRK_STANCE)]))
anim("prk_flurry_s", 22, seq([(0, LIN, PRK_STANCE)] + [x for k in range(5) for x in ((2 + k * 2, EX, PRKF_L if k % 2 == 0 else PRKF_R), (3 + k * 2, LIN, PRKF_L if k % 2 == 0 else PRKF_R))] + [(13, IO, dict(PRK_STANCE, body=(4, 0, 0))), (15, EX, PRKF_PALM), (18, LIN, PRKF_PALM), (22, IO, PRK_STANCE)]))
# 각성 '주먹뿐' (참고 영상 처음): 오른손으로 가슴의 십자가를 움켜쥐고(8~14) 뜯어내(16) 옆으로 내밀어 쥔 채 → 손을 펴 떨어뜨림(36) → 두 주먹을 들어 자세
PRK_CROSS = G(body=(-2, 4, 0), rl=STAND_RL, ll=STAND_LL, look=(16, -4), rightArm=HR((0.25, -0.75, -0.6), (0.02, 1.33, -0.3)), leftArm=PRB_R_HANG if False else HL((-0.1, -0.99, 0.05), (-0.3, 0.74, 0.02)))
PRK_TEAR = G(body=(2, -10, 0), rl=STAND_RL, ll=STAND_LL, look=(-4, 20), rightArm=HR((0.9, -0.2, -0.3), (0.95, 1.3, -0.35)), leftArm=HL((-0.1, -0.99, 0.05), (-0.3, 0.74, 0.02)))
# ── 주먹뿐 각성 (712틱, 참고: 받은 각성 장면 — 가슴의 십자가를 쥠 → 등을 돌린 채 웃옷을 벗어 던짐 → 십자가를 건 채 똑바로 섬 →
#    다시 앞: 대사 · 십자가를 움켜쥐어 뜯음 → 옆으로 내밀어 쥔 채 → 손을 펴 떨어뜨림 → 두 주먹)
PRKA_HANG = G(body=(0, 2, 0), rl=STAND_RL, ll=STAND_LL, look=(12, 0), rightArm=HR((0.12, -1, 0.08), (0.37, 0.66, 0.06)), leftArm=HL((-0.12, -1, 0.08), (-0.37, 0.66, 0.06)))
PRKA_GRIP = G(body=(-2, 2, 0), rl=STAND_RL, ll=STAND_LL, look=(18, -2), rightArm=HR((0.2, -0.85, 0.3), (0.06, 1.22, -0.3)), leftArm=HL((-0.12, -1, 0.08), (-0.37, 0.66, 0.06)))
PRKA_COLLAR = G(body=(-4, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(10, 0), rightArm=HR((0.3, -0.88, -0.35), (0.14, 1.28, -0.22)), leftArm=HL((-0.3, -0.88, -0.35), (-0.14, 1.28, -0.22)))
PRKA_PEEL = G(body=(5, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(-4, 0), rightArm=HR((0.45, -0.88, 0.15), (0.44, 1.36, 0.06)), leftArm=HL((-0.45, -0.88, 0.15), (-0.44, 1.36, 0.06)))
PRKA_SHED = G(body=(5, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(-2, 0), rightArm=HR((0.12, -0.92, 0.38), (0.3, 0.8, 0.32)), leftArm=HL((-0.12, -0.92, 0.38), (-0.3, 0.8, 0.32)))
PRKA_TALL = G(body=(3, 0, 0), rl=(2, 6, 4), ll=(-4, 6, 6), look=(-4, 0), rightArm=HR((0.15, -0.98, 0.1), (0.36, 0.68, 0.05)), leftArm=HL((-0.15, -0.98, 0.1), (-0.36, 0.68, 0.05)))
PRKA_OUT = G(body=(0, -6, 0), rl=STAND_RL, ll=STAND_LL, look=(10, 14), rightArm=HR((0.95, -0.25, -0.1), (0.95, 1.15, -0.25)), leftArm=HL((-0.12, -1, 0.08), (-0.37, 0.66, 0.06)))
# 주먹뿐 패시브 '버팀' (200틱, 참고 영상 2:31~2:40): 쓰러질 듯 웅크렸다 비틀거리며 일어섬 → 손으로 입을 막고 피를 토함 → 선 채로 입가를 훔침 → 손을 내리고 가슴(검은 상처)을 펴고 노려봄
PRKR_HUNCH = G(body=(-42, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(30, 0), sink=0.3, rightArm=HR((0.2, -0.9, -0.3), (0.3, 0.55, -0.45)), leftArm=HL((-0.2, -0.9, -0.3), (-0.3, 0.6, -0.4)))
PRKR_RISE = G(body=(-18, 8, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(14, -6), sink=0.12, rightArm=HR((0.2, -0.95, -0.1), (0.35, 0.7, -0.2)), leftArm=HL((-0.3, -0.9, -0.2), (-0.35, 0.75, -0.25)))
PRKR_COVER = G(body=(-14, 4, 0), rl=STAND_RL, ll=STAND_LL, look=(18, 0), rightArm=HR((0.2, -0.45, -0.87), (0.02, 1.55, -0.22)), leftArm=HL((-0.15, -0.95, -0.2), (-0.3, 0.8, -0.2)))
PRKR_WIPE = G(body=(-4, 4, 0), rl=STAND_RL, ll=STAND_LL, look=(8, 0), rightArm=HR((0.25, -0.55, -0.8), (0.05, 1.5, -0.25)), leftArm=HL((-0.1, -0.99, 0.05), (-0.3, 0.76, -0.02)))
PRKR_TALL = G(body=(6, 0, 0), rl=(2, 6, 4), ll=(-4, 6, 6), look=(-6, 0), rightArm=HR((0.15, -0.98, 0.1), (0.35, 0.76, 0.05)), leftArm=HL((-0.15, -0.98, 0.1), (-0.35, 0.76, 0.05)))
anim("prk_revive", 200, seq([(0, LIN, PRKR_HUNCH), (20, LIN, dict(PRKR_HUNCH, body=(-44, 0, 0))), (40, IO, PRKR_RISE), (52, IO, dict(PRKR_RISE, body=(-14, -6, 0))), (60, IO, PRKR_RISE),
     (66, IO, PRKR_COVER), (80, IO, dict(PRKR_COVER, body=(-18, 4, 0))), (88, IO, PRKR_COVER), (96, IO, dict(PRKR_COVER, body=(-20, 4, 0))), (110, LIN, PRKR_COVER),
     (120, IO, PRKR_WIPE), (150, LIN, dict(PRKR_WIPE, body=(-3, 2, 0))), (160, IO, PRKR_TALL), (192, LIN, dict(PRKR_TALL, body=(8, 0, 0))), (200, IO, PRK_STANCE)]))
# 최후의 일격 (110틱, 참고 영상 2:56): 발을 내리찍으며 파고듦(0~14) → 오른 주먹을 꽂음(20) → 고개를 들어 울부짖음(35~60, 두 팔을 뒤로) → 온몸을 실은 마지막 주먹(62) → 내지른 채 버팀
PRKF_STOMP = G(body=(-16, -20, 0), rl=WIDE_RL, ll=(-30, 18, 40), look=(14, 14), sink=0.26, rightArm=HR((0.6, -0.3, 0.75), (0.45, 1.4, 0.3)), leftArm=PRK_L)
PRKF_HIT = aimed(G(body=(-20, 36, 0), rl=DEEP_RL, ll=DEEP_LL, look=(12, -28), sink=0.18, z=0.3, rightArm=HR((0.05, 0.1, -1), (0.06, 1.42, -1.02)), leftArm=L_CHAMBER), "rightArm", 0.0)
PRKF_ROAR = G(body=(-22, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-10, 0), sink=0.2, rightArm=HR((0.35, -0.85, 0.4), (0.45, 0.78, 0.38)), leftArm=HL((-0.35, -0.85, 0.4), (-0.45, 0.78, 0.38)))
PRKF_FINAL = aimed(G(body=(-30, 46, 0), rl=DEEP_RL, ll=DEEP_LL, look=(18, -34), sink=0.28, z=0.42, rightArm=HR((0.02, 0.05, -1), (0.02, 1.36, -1.08)), leftArm=L_BACK_LO), "rightArm", 0.0)
# 각성 '주먹뿐' 1484틱 = 받은 각성 장면 1.6~77.45초 ('에미야 시로' 49.0~50.6 만 뺌, 50.6초 뒤는 틱 = (초-3.3)×20). 상대는 앞 4칸, 주먹다짐 전에서 끝
PRKA_HOOK = dict(PRK_STANCE, body=(-12, 30, 0), head=(6, -20, 0), leftArm=HL((-0.55, -0.15, -0.8), (-0.02, 1.42, -0.72)))
PRKA_WIND = G(body=(-8, 42, 0), rl=DEEP_RL, ll=DEEP_LL, look=(8, -30), sink=0.16, rightArm=HR((0.55, 0.1, 0.8), (0.5, 1.45, 0.5)), leftArm=PRK_L)
PRKA_UPPER = dict(PRK_HOLD, body=(-6, -18, 0), rightArm=HR((0.2, -0.3, -0.93), (0.1, 1.62, -0.6)))
anim("prk_awaken", 1484, seq([(0, LIN, PRKA_HANG), (52, LIN, dict(PRKA_HANG, body=(-1, 2, 0))), (74, IO, PRKA_GRIP), (98, LIN, dict(PRKA_GRIP, body=(-3, 2, 0))),
     (112, IO, PRKA_HANG), (150, IO, PRKA_COLLAR), (162, LIN, dict(PRKA_COLLAR, body=(-5, 0, 0))), (180, IO, PRKA_PEEL), (192, LIN, PRKA_PEEL), (210, IO, PRKA_SHED), (232, IO, PRKA_TALL),
     (420, LIN, dict(PRKA_TALL, body=(4, 0, 0))), (700, IO, PRKA_TALL), (830, LIN, dict(PRKA_TALL, head=(4, 14, 0))), (980, IO, PRKA_TALL), (1066, IO, dict(PRKA_HANG, head=(10, 0, 0))),
     (1146, LIN, dict(PRKA_HANG, head=(12, 0, 0))), (1164, IO, PRKA_GRIP), (1204, LIN, dict(PRKA_GRIP, body=(-4, 4, 0))), (1210, EX, dict(PRKA_GRIP, body=(2, -10, 0), head=(-4, 20, 0))), (1224, IO, PRKA_OUT),
     (1342, LIN, dict(PRKA_OUT, body=(1, -6, 0))), (1346, EX, dict(PRKA_OUT, rightArm=HR((0.95, -0.3, -0.05), (0.97, 1.08, -0.2)))), (1406, LIN, dict(PRKA_OUT, rightArm=HR((0.95, -0.3, -0.05), (0.97, 1.08, -0.2)))),
     (1430, IO, dict(PRKA_HANG, head=(6, 0, 0))), (1456, IO, dict(PRK_STANCE, body=(-4, 14, 0), head=(-6, -12, 0))), (1484, LIN, PRK_STANCE)]))
# 상대 (플레이어일 때): 서서 듣다가 → 끝에 주먹을 쥠
FOE_STAND = G(body=(0, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(6, 0), rightArm=HR((0.15, -0.98, 0.05), (0.36, 0.68, 0.02)), leftArm=HL((-0.15, -0.98, 0.05), (-0.36, 0.68, 0.02)))
FOE_HURT = dict(PRK_STANCE, body=(16, -14, 0), head=(-22, 10, 0))
FOE_HURT2 = dict(PRK_STANCE, body=(14, 18, 0), head=(-18, -16, 0))
anim("prk_awaken_foe", 1484, seq([(0, LIN, FOE_STAND), (800, LIN, dict(FOE_STAND, head=(0, 0, 0))), (850, IO, dict(FOE_STAND, body=(-6, 0, 0), head=(-8, 0, 0))), (900, IO, FOE_STAND),
     (1426, LIN, FOE_STAND), (1446, IO, dict(PRK_STANCE, body=(-10, 6, 0))), (1484, LIN, PRK_STANCE)]))
anim("prk_final", 182, seq([(0, LIN, PRK_STANCE), (9, IO, PRKF_STOMP), (13, EX, dict(PRKF_STOMP, body=(-20, -20, 0))), (24, EX, PRKF_HIT), (46, LIN, PRKF_HIT),
     (56, IO, PRKF_ROAR), (84, LIN, dict(PRKF_ROAR, body=(-25, 0, 0))), (87, IO, dict(PRKF_STOMP, body=(-6, -40, 0))), (90, EX, PRKF_FINAL), (160, LIN, dict(PRKF_FINAL, body=(-28, 46, 0))), (182, IO, PRK_STANCE)]))
# 각성이 끝남: 무릎이 꺾이며 쓰러짐 (모든 걸 쏟아냄)
anim("prk_end", 128, seq([(0, LIN, PRK_STANCE), (24, IO, dict(PRK_STANCE, body=(-16, 6, 0))), (74, LIN, dict(PRK_STANCE, body=(-20, 6, 0))),
     (98, IO, G(body=(-30, 0, 0), rl=KNEEL_RL, ll=KNEEL_LL, look=(30, 0), rightArm=HR((0.1, -0.99, 0.05), (0.25, 0.4, -0.1)), leftArm=HL((-0.1, -0.99, 0.05), (-0.25, 0.4, -0.1)))), (128, LIN, G(body=(-34, 0, 0), rl=KNEEL_RL, ll=KNEEL_LL, look=(34, 0), rightArm=HR((0.1, -0.99, 0.05), (0.25, 0.4, -0.1)), leftArm=HL((-0.1, -0.99, 0.05), (-0.25, 0.4, -0.1))))]))


# ── 체술 · 타락 2차 (공중 · 평타 중 파생, 각성 기술) ──
# 등판 박치기: 몸을 옆으로 돌려 등과 어깨로 들이받음 (팔극의 몸통 박치기 원리 — 발을 깊게 디디며 등 전체로)
anim("prb_back", 16, prbstrike(16, [
    (3, IO, G(body=(-6, 70, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(0, -60), sink=0.14, rightArm=R_CHAMBER, leftArm=HL((-0.3, -0.7, -0.6), (-0.2, 1.0, -0.4)))),
    (5, EX, G(body=(-8, 96, -10), rl=DEEP_RL, ll=DEEP_LL, look=(4, -86), sink=0.24, z=0.4, rightArm=HR((0.5, -0.8, 0.3), (0.4, 0.8, 0.1)), leftArm=HL((-0.7, -0.5, -0.4), (-0.6, 1.0, -0.4)))),
], hold_to=9))
# 공중 회전 베기: 공중에서 몸을 가로로 한 바퀴 (흑건을 쥔 두 팔을 벌림)
PRB_SPIN_ARMS = dict(rightArm=HR((0.95, 0.1, -0.2), (1.05, 1.42, -0.2)), leftArm=HL((-0.95, 0.1, 0.2), (-1.05, 1.42, 0.2)))
anim("prb_aspin", 12, seq([(0, LIN, PRB_AIR0), (2, IO, AIR(body=(0, 60, 0), **PRB_SPIN_ARMS)), (5, LIN, AIR(body=(0, 200, 0), **PRB_SPIN_ARMS)),
     (8, LIN, AIR(body=(0, 360, 0), **PRB_SPIN_ARMS)), (12, IO, PRB_AIR0)]))
# 내리꽂는 장타: 공중에서 몸을 앞으로 숙여 손바닥을 아래로 (떨어지는 동안 버팀)
PRB_DIVE = AIR(body=(-60, 0, 0), rl=(10, 10, 30), ll=(30, 10, 50), look=(34, 0), rightArm=HR((0.1, -0.55, -0.83), (0.08, 0.7, -0.75)), leftArm=L_BACK_LO)
anim("prb_dive", 20, seq([(0, LIN, PRB_AIR0), (3, OQ, PRB_DIVE), (20, LIN, PRB_DIVE)]))
# 진흙 늪: 한쪽 무릎을 꿇고 손바닥으로 땅을 침
anim("prf_pool", 20, seq([(0, LIN, PRF_STANCE), (3, IO, G(body=(6, 0, 0), rl=STAND_RL, ll=STAND_LL, rightArm=R_UP_HIGH, leftArm=L_CHAMBER)),
     (6, EX, G(body=(-24, 0, 0), rl=KNEEL_RL, ll=KNEEL_LL, look=(16, 0), rightArm=HR((0.1, -0.9, -0.4), (0.25, 0.1, -0.55)), leftArm=L_CHAMBER)),
     (14, LIN, dict(body=(-22, 0, 0))), (20, IO, PRF_STANCE)]))
# 진흙 팔: 오른팔을 하늘로 쳐들었다(6) 주먹을 땅으로 내려침(10) — 그 손짓을 따라 검은 팔이 내려옴
anim("prf_arm", 24, seq([(0, LIN, PRF_STANCE), (6, IO, G(body=(12, -10, 0), rl=STAND_RL, ll=STAND_LL, look=(-24, 0), rightArm=R_UP_HIGH, leftArm=L_BACK_LO)),
     (10, EX, G(body=(-22, 10, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(14, 0), sink=0.12, rightArm=HR((0.1, -0.6, -0.78), (0.15, 0.6, -0.7)), leftArm=L_BACK_LO)),
     (16, LIN, dict(body=(-20, 10, 0))), (24, IO, PRF_STANCE)]))
# 진흙 손 (평타 중 · 공중): 손끝을 앞으로 내밀었다 홱 당김
anim("prf_yank", 12, seq([(0, LIN, PRF_STANCE), (3, EX, G(body=(-10, 0, 0), rl=LUNGE_RL, ll=LUNGE_LL, z=0.12, rightArm=PRB_R_PALM, leftArm=L_CHAMBER)),
     (7, OQ, G(body=(8, -20, 0), rl=FIGHT_RL, ll=FIGHT_LL, rightArm=R_CHAMBER, leftArm=L_CHAMBER)), (12, IO, PRF_STANCE)]))
# ── 타락 (참고 영상의 기술로 다시) ──
# 붉은 채찍: 오른팔을 왼쪽 어깨 너머로 감았다가(4) 몸을 틀며 바깥으로 크게 휩쓸어 뻗음(8)
PRF_WIND = G(body=(-6, 42, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(0, -20), rightArm=HR((-0.7, 0.1, -0.7), (-0.55, 1.55, -0.45)), leftArm=HL((-0.5, -0.6, -0.6), (-0.4, 1.0, -0.2)))
PRF_SWEEP = G(body=(-8, -46, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(4, 24), sink=0.06, rightArm=HR((0.95, 0.15, -0.25), (1.1, 1.45, -0.2)), leftArm=HL((-0.6, -0.5, -0.6), (-0.5, 1.0, -0.15)))
anim("prf_whip", 16, seq([(0, LIN, PRF_STANCE), (4, IO, PRF_WIND), (8, EX, PRF_SWEEP), (12, LIN, dict(PRF_SWEEP, body=(-8, -50, 0))), (16, IO, PRF_STANCE)]))
# 악심 축제 · 붉은 기운: 두 팔을 벌려 손바닥을 위로, 고개를 젖힘
PRF_FEAST = G(body=(14, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(-26, 0), rightArm=HR((0.85, 0.35, -0.3), (1.0, 1.75, -0.4)), leftArm=HL((-0.85, 0.35, -0.3), (-1.0, 1.75, -0.4)))
anim("prf_buff", 26, seq([(0, LIN, PRF_STANCE), (5, IO, dict(PRF_HEART)), (8, EX, PRF_FEAST), (20, LIN, dict(PRF_FEAST, body=(16, 0, 0))), (26, IO, PRF_STANCE)]))
# 붉은 광선: 두 손을 가슴 앞에 모아 모았다가(0~10) 앞으로 내뻗어 버팀
PRF_GATHER = G(body=(-4, 10, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(6, -10), sink=0.05, rightArm=HR((0.4, -0.7, -0.6), (0.05, 1.2, -0.45)), leftArm=HL((-0.4, -0.7, -0.6), (-0.05, 1.2, -0.45)))
PRF_FIRE = G(body=(-10, 0, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(6, 0), sink=0.08, z=0.12, rightArm=HR((0.25, 0.05, -0.97), (0.12, 1.45, -1.0)), leftArm=HL((-0.25, 0.05, -0.97), (-0.12, 1.45, -1.0)))
anim("prf_beam", 30, seq([(0, LIN, PRF_STANCE), (4, IO, PRF_GATHER), (10, LIN, dict(PRF_GATHER, body=(-6, 10, 0))), (12, EX, PRF_FIRE), (26, LIN, dict(PRF_FIRE, body=(-12, 0, 0))), (30, IO, PRF_STANCE)]))

# ── 타락 기본 기술 (참고: FGO 라스푸틴 — 붉은 잔상을 끌고 파고드는 팔극 손바닥 · 엇갈려 지나가며 베는 X · 손끝 핏방울 · 뛰어올라 내리찍음) ──
PRFB_DASH = G(body=(-26, 0, 0), rl=DEEP_RL, ll=DEEP_LL, look=(20, 0), sink=0.2, z=0.25, rightArm=R_BACK_LO, leftArm=L_BACK_LO)
PRFB_DRAW = G(body=(-6, -34, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(6, 20), sink=0.1, rightArm=R_CHAMBER, leftArm=HL((-0.3, -0.5, -0.8), (-0.12, 1.3, -0.5)))
PRFB_PALM = aimed(G(body=(-18, 30, 0), rl=DEEP_RL, ll=DEEP_LL, look=(12, -24), sink=0.24, z=0.3, rightArm=HR((0.06, -0.05, -1), (0.1, 1.3, -0.82)), leftArm=L_BACK_LO), "rightArm", 0.0)
anim("prfb_dash", 12, seq([(0, LIN, PRF_STANCE), (2, IO, PRFB_DASH), (12, LIN, PRFB_DASH)]))
anim("prfb_palm", 14, seq([(0, LIN, PRFB_DASH), (2, IO, PRFB_DRAW), (4, EX, PRFB_PALM), (9, LIN, PRFB_PALM), (14, IO, PRF_STANCE)]))
PRFB_PASS = G(body=(-14, -50, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(6, 30), sink=0.12, z=0.15, rightArm=HR((0.95, 0.05, 0.3), (1.05, 1.35, 0.3)), leftArm=L_BACK_LO)
anim("prfb_pass", 18, seq([(0, LIN, PRF_STANCE), (2, IO, PRFB_DASH), (6, LIN, PRFB_DASH), (8, EX, PRFB_PASS), (14, LIN, PRFB_PASS), (18, IO, PRF_STANCE)]))
PRFB_POINT = aimed(G(body=(-4, 20, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(4, -16), rightArm=HR((0.12, 0.08, -0.99), (0.14, 1.48, -0.8)), leftArm=PRF_L_OPEN), "rightArm", 0.0)
PRFB_FLICK = aimed(dict(PRFB_POINT, rightArm=HR((0.12, 0.22, -0.97), (0.16, 1.6, -0.74))), "rightArm", 0.0)
anim("prfb_shot", 16, seq([(0, LIN, PRF_STANCE), (2, IO, PRFB_POINT)] + [x for k in range(3) for x in ((3 + k * 3, EX, PRFB_FLICK), (5 + k * 3, IO, PRFB_POINT))] + [(12, LIN, PRFB_POINT), (16, IO, PRF_STANCE)]))
PRFB_CROUCH = G(body=(-20, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(10, 0), sink=0.3, rightArm=R_BACK_LO, leftArm=L_BACK_LO)
anim("prfb_leap", 28, seq([(0, LIN, PRF_STANCE), (3, IO, PRFB_CROUCH), (6, EX, AIR(body=(10, 0, 0), look=(-14, 0), rightArm=R_UP_HIGH, leftArm=L_UP_HIGH)), (14, LIN, AIR(body=(14, 0, 0), look=(-16, 0), rightArm=R_UP_HIGH, leftArm=L_UP_HIGH)),
     (18, EX, G(body=(-36, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(26, 0), sink=0.4, rightArm=HR((0.2, -0.5, -0.84), (0.25, 0.55, -0.55)), leftArm=HL((-0.2, -0.5, -0.84), (-0.25, 0.55, -0.55)))),
     (23, LIN, G(body=(-34, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(24, 0), sink=0.38, rightArm=HR((0.2, -0.5, -0.84), (0.25, 0.55, -0.55)), leftArm=HL((-0.2, -0.5, -0.84), (-0.25, 0.55, -0.55)))), (28, IO, PRF_STANCE)]))
anim("prfb_burst", 16, seq([(0, LIN, PRF_STANCE), (3, IO, PRF_GATHER), (6, EX, PRF_PUSH), (12, LIN, PRF_PUSH), (16, IO, PRF_STANCE)]))
PRFB_LP = aimed(dict(PRFB_PALM, body=(-18, -30, 0), rightArm=R_CHAMBER, leftArm=HL((-0.06, -0.05, -1), (-0.1, 1.3, -0.82))), "leftArm", 0.0)
PRFB_KICK = G(body=(10, 60, 0), rl=(-95, 0, -10), ll=(8, 8, 8), look=(-6, -40), rightArm=R_BACK_LO, leftArm=L_BACK_LO)
anim("prfb_flurry", 28, seq([(0, LIN, PRF_STANCE)] + [(3 + k * 4, EX, PRFB_PALM if k % 2 == 0 else PRFB_LP) for k in range(5)] + [(21, IO, dict(PRF_STANCE, body=(0, -40, 0))), (23, EX, PRFB_KICK), (26, LIN, PRFB_KICK), (28, IO, PRF_STANCE)]))
anim("prfb_flurry_s", 18, seq([(0, LIN, PRF_STANCE)] + [(3 + k * 4, EX, PRFB_PALM if k % 2 == 0 else PRFB_LP) for k in range(3)] + [(18, IO, PRF_STANCE)]))
# ── 흑건 사수 (참고: 받은 영상 — 손가락 사이 흑건을 부채꼴로 던짐 · 낮게 미끄러져 걷어참 · 초승달로 올려벰 · 흑건을 내밀고 돌진 · 뛰어올라 내리꽂는 빛기둥 · 공중에서 비처럼) ──
PRH_X = G(body=(-8, 20, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(6, -14), sink=0.06,   # 두 팔을 가슴 앞에서 엇갈려 흑건을 모음
          rightArm=HR((-0.3, -0.5, -0.8), (-0.3, 1.38, -0.42)), leftArm=HL((0.3, -0.45, -0.84), (0.3, 1.45, -0.4)))
# 받은 스프라이트: 두 팔을 양옆으로 활짝 벌려 흑건을 펼침 → 낮게 깊이 내딛으며 오른팔을 앞으로 곧게 내던짐 (왼팔은 뒤로 뻗어 균형)
PRH_SPREAD = G(body=(-4, -8, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(2, 6), sink=0.04,
          rightArm=HR((1, -0.12, 0.05), (0.92, 1.3, 0.04)), leftArm=HL((-1, -0.12, 0.05), (-0.92, 1.3, 0.04)))
PRH_FAN = G(body=(-22, 40, 0), rl=DEEP_RL, ll=DEEP_LL, look=(14, -36), sink=0.3, z=0.25,
          rightArm=HR((0.62, -0.02, -0.78), (0.72, 1.34, -0.45)), leftArm=HL((-0.75, -0.1, 0.62), (-0.8, 1.22, 0.5)))
anim("prh_fan", 14, seq([(0, LIN, PR_STANCE), (3, IO, PRH_SPREAD), (5, EX, PRH_FAN), (10, LIN, PRH_FAN), (14, IO, PR_STANCE)]))
PRH_FAN_DOWN = AIR(body=(-18, 20, 0), rl=(-70, 12, 95), ll=(-30, 10, 110), look=(30, -14),   # 받은 스프라이트: 다리를 접고 두 팔을 비스듬히 엇갈려 펼침
          rightArm=HR((0.55, -0.45, -0.7), (0.72, 0.95, -0.55)), leftArm=HL((-0.7, 0.55, 0.45), (-0.95, 1.9, 0.35)))
anim("prh_fan_air", 14, seq([(0, LIN, AIR(body=(0, 0, 0))), (3, IO, AIR(body=(4, 20, 0), rightArm=PRH_X['rightArm'], leftArm=PRH_X['leftArm'])), (5, EX, PRH_FAN_DOWN), (14, LIN, PRH_FAN_DOWN)]))
PRH_SLIDE = G(body=(30, 0, 0), rl=(-70, 0, 0), ll=(-20, 0, 0), look=(-24, 0), sink=0.7, z=0.0,   # 뒤로 누워 한 다리를 내밀고 미끄러짐
          rightArm=HR((0.5, -0.4, 0.75), (0.6, 0.6, 0.5)), leftArm=HL((-0.3, -0.85, 0.4), (-0.35, 0.4, 0.3)))
anim("prh_slide", 16, seq([(0, LIN, PR_STANCE), (3, IO, PRH_SLIDE), (13, LIN, PRH_SLIDE), (16, IO, PR_STANCE)]))
PRH_RISE0 = G(body=(-14, 30, 0), rl=DEEP_RL, ll=DEEP_LL, look=(10, -20), sink=0.3, rightArm=HR((0.4, -0.75, 0.5), (0.5, 0.55, 0.45)), leftArm=PR_L_BEAD)
PRH_RISE1 = AIR(body=(16, -30, 0), look=(-24, 16), rightArm=PR_R_UP, leftArm=HL((-0.6, -0.3, -0.7), (-0.7, 1.1, -0.5)))
anim("prh_rise", 18, seq([(0, LIN, PR_STANCE), (3, IO, PRH_RISE0), (7, EX, PRH_RISE1), (14, LIN, PRH_RISE1), (18, IO, AIR(body=(4, 0, 0)))]))
PRH_LUNGE = G(body=(-24, -20, 0), rl=DEEP_RL, ll=DEEP_LL, look=(16, 14), sink=0.24, z=0.4,   # 흑건을 쥔 오른팔을 곧게 내밀고 몸을 던짐
          rightArm=HR((0.08, -0.02, -1), (0.12, 1.36, -0.85)), leftArm=HL((-0.5, -0.3, 0.8), (-0.6, 1.0, 0.6)))
anim("prh_lunge", 16, seq([(0, LIN, PR_STANCE), (3, IO, dict(PRH_X, body=(-10, 30, 0))), (6, EX, PRH_LUNGE), (12, LIN, PRH_LUNGE), (16, IO, PR_STANCE)]))
PRH_HIGH = AIR(body=(10, 0, 0), look=(-20, 0), rightArm=R_UP_HIGH, leftArm=L_UP_HIGH)
PRH_DOWN = G(body=(-34, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(26, 0), sink=0.42, rightArm=HR((0.12, -0.3, -0.95), (0.08, 0.6, -0.7)), leftArm=HL((-0.12, -0.3, -0.95), (-0.08, 0.6, -0.7)))
anim("prh_pillar", 26, seq([(0, LIN, PR_STANCE), (3, IO, PRH_RISE0), (6, EX, PRH_HIGH), (15, LIN, PRH_HIGH), (18, EX, PRH_DOWN), (23, LIN, PRH_DOWN), (26, IO, PR_STANCE)]))
PRH_SKYTHROW = G(body=(6, 0, 0), rl=WIDE_RL, ll=WIDE_LL, look=(-30, 0), rightArm=HR((0.4, 0.88, -0.25), (0.5, 2.1, -0.4)), leftArm=HL((-0.4, 0.88, -0.25), (-0.5, 2.1, -0.4)))
anim("prh_rain", 18, seq([(0, LIN, PR_STANCE), (3, IO, PRH_X), (6, EX, PRH_SKYTHROW), (13, LIN, PRH_SKYTHROW), (18, IO, PR_STANCE)]))

# ── 흑건 사수 각성 (오른손에 '제7성전': 팔을 내밀면 포신이 앞을 겨눔) ──
PRH_GUN_R = HR((0.4, -0.88, 0.25), (0.42, 0.78, 0.16))           # 오른손을 허리 옆에 (앞 뭉치를 쥐면 말뚝은 땅 쪽 · 판은 어깨 뒤로 머리 위까지 — 받은 그림처럼)
# 받은 각성 스프라이트 대기: 다리를 넓게 벌려 서고 성전은 오른쪽 등 뒤로 세움 · 왼팔은 굽혀 손을 허리 앞에
PRH_STANCE = solved(G(body=(-4, -20, 0), rl=(14, 16, 22), ll=(-14, 16, 24), look=(2, 16), sink=0.04, rightArm=PRH_GUN_R, leftArm=HL((-0.5, -0.75, -0.3), (-0.36, 1.0, -0.3))))
anim("stance_prh", 60, seq([(0, LIN, PRH_STANCE), (30, IO, dict(body=(-7, -18, 0))), (60, IO, PRH_STANCE)]), loop=True, ret=0)
# 포격 (받은 영상 4.5~5.0초 · 스프라이트 268~269): 다리를 넓게 버티고 성전을 오른 허리에 끼고 앞을 겨눔, 왼손은 앞 손잡이를 받침 (두 손)
#   전엔 오른팔 하나로 내밀고 왼팔은 뒤로 쭉 뻗어 — 게임 촬영에서 한 팔로 'T' 자처럼 보였음
_B_AIM = (2, -16, 0)
PRH_AIM = G(body=_B_AIM, rl=(22, 16, 18), ll=(-26, 16, 30), look=(2, 16), sink=0.16,
          rightArm=HW("R", _B_AIM, (0.15, -0.95, 0.15), (0.0, 0.0, -1.0)), leftArm=HW("L", _B_AIM, (0.35, -0.65, -0.65), (0.6, -0.1, -0.8), 0.36))
_B_REC = (10, -16, 0)
PRH_RECOIL = dict(G(body=_B_REC, rl=(22, 16, 18), ll=(-26, 16, 30), look=(-4, 16), sink=0.14, z=-0.12,
          rightArm=HW("R", _B_REC, (0.15, -0.9, 0.3), (0.0, 0.26, -0.97)), leftArm=HW("L", _B_REC, (0.35, -0.6, -0.65), (0.6, 0.15, -0.8), 0.36)))
anim("prh_fire", 18, seq([(0, LIN, PRH_STANCE), (4, IO, PRH_AIM), (7, LIN, PRH_AIM), (8, EX, PRH_RECOIL), (13, IO, PRH_AIM), (18, IO, PRH_STANCE)]))
# 내리찍기 (받은 영상 32.0~32.5초): 성전을 몸 앞에 곧게 세워 들었다가 → 다리를 넓게 낮추며 앞으로 내리쳐 성전이 앞 아래로 비스듬히 땅에 박힘
#   전엔 몸을 38° 숙여 성전을 발 앞에 세로로 꽂고 껴안은 듯 보였음
_B_OVER = (6, 0, 0)
PRH_OVER = G(body=_B_OVER, rl=(14, 16, 16), ll=(-16, 16, 20), look=(-10, 0), rightArm=HW("R", _B_OVER, (0.25, 0.5, -0.83), (0.0, 1.0, 0.1)), leftArm=HW("L", _B_OVER, (0.3, 0.2, -0.93), (0.15, 0.95, 0.2), 0.3))
_B_SLAM = (-18, 0, 0)
PRH_SLAM = G(body=_B_SLAM, rl=(28, 18, 40), ll=(-36, 18, 58), look=(14, 0), sink=0.34, rightArm=HW("R", _B_SLAM, (0.1, -0.35, -0.93), (0.0, -0.5, -0.87)), leftArm=HW("L", _B_SLAM, (0.3, -0.45, -0.84), (0.25, -0.45, -0.86), 0.32))
anim("prh_smash", 22, seq([(0, LIN, PRH_STANCE), (6, IO, PRH_OVER), (10, EX, PRH_SLAM), (17, LIN, PRH_SLAM), (22, IO, PRH_STANCE)]))
PRH_THRUST = G(body=(-30, -30, 0), rl=DEEP_RL, ll=DEEP_LL, look=(18, 26), sink=0.3, z=0.5, rightArm=HR((0.04, -0.05, -1), (0.08, 1.25, -0.88)), leftArm=HL((-0.45, -0.3, 0.84), (-0.55, 1.0, 0.65)))
# 받은 스프라이트 (보통 시엘 마지막 기술): 낮게 주저앉아 두 손으로 성전을 허리 앞에 가로로 받침 → 일어서며 비스듬히 위로 밀어 올림 (말뚝이 튀어나옴)
PRH_PCROUCH = G(body=(-26, 30, 0), rl=(40, 10, 20), ll=(-70, 10, 110), look=(16, -26), sink=0.6,
          rightArm=HR((0.3, -0.35, -0.89), (0.32, 1.42, -0.9)), leftArm=HL((-0.55, 0.55, 0.62), (-0.75, 1.75, 0.6)))
PRH_PUP = G(body=(-20, 36, 0), rl=(36, 10, 18), ll=(-60, 10, 90), look=(12, -32), sink=0.45, z=0.35,
          rightArm=HR((0.3, -0.25, -0.92), (0.32, 1.48, -1.05)), leftArm=HL((-0.55, 0.55, 0.62), (-0.75, 1.75, 0.6)))
PRH_PRISE = G(body=(-4, -10, 0), rl=(16, 16, 22), ll=(-16, 16, 26), look=(2, 10), sink=0.08,
          rightArm=HR((0.45, -0.85, -0.25), (0.42, 1.05, -0.32)), leftArm=HL((-0.55, -0.6, -0.5), (-0.4, 1.0, -0.4)))
anim("prh_pile", 24, seq([(0, LIN, PRH_STANCE), (4, IO, PRH_PCROUCH), (7, LIN, dict(PRH_PCROUCH, body=(-32, 30, 0))), (8, EX, PRH_PUP), (12, LIN, PRH_PUP), (13, EX, dict(PRH_PUP, body=(-22, 36, 0))), (17, LIN, PRH_PUP), (21, IO, PRH_PRISE), (24, IO, PRH_STANCE)]))
# 질주 (받은 영상 1.25·15.5초 · 스프라이트 72~80): 땅에 붙어 낮게 미끄러짐 — 앞무릎을 깊게 굽히고 뒷다리는 뒤로 곧게, 상체는 앞으로 눕힘,
#   성전은 몸 아래로 끼고 앞을 겨눔 · 왼팔은 뒤 위로 뻗음. 전엔 공중에 수평으로 떠서 성전이 등 위로 솟아 '날아가는' 듯 보였음
_B_GL = (-52, -6, 0)
PRH_GLIDE = G(body=_B_GL, rl=(58, 8, 6), ll=(-38, 8, 100), look=(44, 6), sink=0.5,
          rightArm=HW("R", _B_GL, (0.25, -0.55, -0.8), (0.0, -0.18, -0.98)), leftArm=HW("L", _B_GL, (-0.35, 0.35, 0.87), (-0.25, 0.5, 0.83)))
anim("prh_glide", 16, seq([(0, LIN, PRH_STANCE), (3, IO, PRH_GLIDE), (13, LIN, PRH_GLIDE), (16, IO, PRH_STANCE)]))
# 회전 베기 (받은 영상 16.0~16.75초 · 29.0~30.5초): 오른어깨를 뒤로 감아 칼을 오른 뒤로 → 몸통째 돌며 어깨 높이로 가로 휘둘러 왼 앞까지 →
#   머리 위로 치켜 올려 → 깊게 주저앉으며 무릎 높이로 낮게 쓸어 벰. 전엔 꼿꼿이 선 채 팔만 좌우로 흔들고 칼이 머리 위로 곧게 솟았음
_B_W = (-6, -50, 0); _B_S1 = (-14, 48, 0); _B_UP = (4, 20, 0); _B_LOW = (-26, 40, 0)
PRH_SPIN_W = G(body=_B_W, rl=(16, 18, 26), ll=(-20, 18, 30), look=(4, 40), sink=0.16, rightArm=HW("R", _B_W, (0.9, 0.1, 0.4), (0.75, 0.15, 0.65)), leftArm=HW("L", _B_W, (-0.3, -0.4, -0.87), (0.1, 0.2, -0.97), 0.32))
PRH_SPIN_1 = G(body=_B_S1, rl=(22, 18, 30), ll=(-30, 18, 44), look=(8, -38), sink=0.22, rightArm=HW("R", _B_S1, (-0.35, 0.05, -0.94), (-0.8, 0.05, -0.6)), leftArm=HW("L", _B_S1, (-0.85, -0.2, 0.5), (-0.6, -0.3, 0.75), 0.32))
PRH_SPIN_UP = G(body=_B_UP, rl=(14, 16, 16), ll=(-18, 16, 22), look=(-8, -16), sink=0.06, rightArm=HW("R", _B_UP, (0.35, 0.85, -0.4), (0.1, 0.9, 0.42)), leftArm=HW("L", _B_UP, (-0.7, -0.4, -0.6), (-0.3, 0.3, -0.9), 0.32))
PRH_SPIN_LOW = G(body=_B_LOW, rl=(32, 20, 60), ll=(-40, 20, 90), look=(16, -34), sink=0.5, rightArm=HW("R", _B_LOW, (-0.3, -0.55, -0.78), (-0.75, -0.35, -0.56)), leftArm=HW("L", _B_LOW, (-0.9, 0.0, 0.42), (-0.7, 0.2, 0.68), 0.32))
anim("prh_spin", 24, seq([(0, LIN, PRH_STANCE), (3, IO, PRH_SPIN_W), (6, EX, PRH_SPIN_1), (8, LIN, dict(PRH_SPIN_1, body=(-14, 54, 0))), (11, IO, PRH_SPIN_UP),
     (14, EX, PRH_SPIN_LOW), (19, LIN, dict(PRH_SPIN_LOW, body=(-24, 44, 0))), (24, IO, PRH_STANCE)]))
# 공중 포격 (받은 영상 45.6~46.0초): 공중에서 무릎을 당기고 두 손으로 성전을 발밑으로 곧게 겨눠 쏨 (빛줄기가 수직으로) → 반동으로 몸이 젖혀짐
#   전엔 몸을 엎드리듯 눕히고 총이 늘어뜨린 팔로 여겨져 위로 뒤집혀 뒤 아래를 겨눴음
_B_AD = (-14, 0, 0); _B_AD2 = (-2, 0, 0)
PRH_AIRDOWN = AIR(body=_B_AD, rl=(-62, 12, 96), ll=(-30, 10, 104), look=(30, 0), rightArm=HW("R", _B_AD, (0.15, -0.6, -0.78), (0.0, -0.96, -0.28)), leftArm=HW("L", _B_AD, (0.3, -0.55, -0.78), (0.45, -0.75, -0.48), 0.34))
PRH_AIRREC = AIR(body=_B_AD2, rl=(-56, 12, 90), ll=(-24, 10, 96), look=(20, 0), rightArm=HW("R", _B_AD2, (0.15, -0.5, -0.85), (0.0, -0.85, -0.52)), leftArm=HW("L", _B_AD2, (0.3, -0.5, -0.8), (0.45, -0.65, -0.6), 0.34))
anim("prh_airfire", 18, seq([(0, LIN, AIR(body=(0, 0, 0))), (4, IO, PRH_AIRDOWN), (7, LIN, PRH_AIRDOWN), (8, EX, PRH_AIRREC), (12, IO, PRH_AIRDOWN), (18, LIN, PRH_AIRDOWN)]))
# 받은 각성 스프라이트: 오른 무릎을 높이 들고 성전을 머리 위로 곧게 세움
PRH_LIFT = dict(G(body=(4, -20, 0), rl=STAND_RL, ll=STAND_LL, look=(-6, 20), rightArm=HR((0.4, -0.86, -0.3), (0.47, 1.52, -0.14)), leftArm=HL((-0.55, -0.7, -0.4), (-0.3, 0.95, -0.25))),
          rightLeg=(-85, 0, 8, 100))
anim("prh_buff", 26, seq([(0, LIN, PRH_STANCE), (6, IO, PRH_LIFT), (10, EX, dict(PRH_LIFT, body=(10, 0, 0))), (18, LIN, PRH_LIFT), (26, IO, PRH_STANCE)]))
# 각성 (120틱): 오른손을 들어 푸른 빛을 모음 → 빛 속에서 성전을 쥠 → 휘둘러 땅에 내리꽂음 → 성전을 든 자세
PRH_REACH = G(body=(6, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(-16, 0), rightArm=HR((0.35, 0.88, -0.3), (0.42, 2.12, -0.4)), leftArm=PR_L_BEAD)
# 받은 스프라이트 (각성 등장): 합쳐진 성전이 나타남 → 오른팔을 옆으로 곧게 뻗어 총으로 바뀐 성전을 가로로 듦 → 어깨에 세워 멤 → 자세
PRH_SUMMON_OUT = G(body=(0, -28, 0), rl=STAND_RL, ll=STAND_LL, look=(0, 28), rightArm=HR((0.72, 0.0, -0.69), (0.76, 1.37, -0.46)), leftArm=HL((-0.5, -0.75, -0.3), (-0.36, 1.0, -0.3)))
PRH_SHOULDER = G(body=(0, -12, 0), rl=STAND_RL, ll=STAND_LL, look=(0, 12), rightArm=HR((0.3, -0.95, 0.1), (0.36, 1.48, -0.06)), leftArm=HL((-0.45, -0.8, -0.3), (-0.3, 1.05, -0.32)))
anim("prh_awaken", 120, seq([(0, LIN, PR_STANCE), (14, IO, PRH_REACH), (34, LIN, dict(PRH_REACH, body=(8, 0, 0))), (40, EX, dict(PRH_REACH, rightArm=HR((0.6, 0.6, -0.5), (0.85, 1.85, -0.6)))),
     (56, IO, PRH_OVER), (64, EX, PRH_SLAM), (78, LIN, PRH_SLAM), (86, IO, PRH_SUMMON_OUT), (96, LIN, PRH_SUMMON_OUT), (104, IO, PRH_SHOULDER), (112, LIN, PRH_SHOULDER), (120, IO, PRH_STANCE)]))
# 각성기 '하늘의 탄두' (252틱, 받은 각성 영상 65.8~78.4초를 다시 맞춤 — 서버 쪽 틱: 56~70 뛰어오름 · 66 하늘로 쏨 · 80~108 별 · 110 하얗게 · 188 빛기둥 · 190~206 내려섬 · 232 마지막 폭발)
#   0~26 (영상 66.0~67.0초): 성전을 한쪽 팔로 뻗어 들고 몸째 두 바퀴 돌며 베어 회오리를 만듦 — 전엔 두 팔을 T 자로 벌린 채 떠 있었음
#   26~54 (67.5초): 한 팔을 하늘로 곧게 뻗고 눈을 감듯 고개를 듦 · 성전(총)은 다른 손에 늘어뜨림 — 전엔 총을 하늘로 세우고 무릎을 든 채 섰음
#   56~70 (68.0초): 뛰어오르며 총을 하늘로 곧게 겨눠 쏨 (반동)
#   70~150 (69.0~69.5초): 앞으로 뒤집혀 머리를 땅으로 — 거꾸로 매달린 채 두 손으로 총을 땅(상대)으로 겨눔 · 탄두가 쏟아짐 — 전엔 90틱 동안 같은 자세로 하늘만 겨눴음
#   150~190 (73.5~74.5초): 한 바퀴 마저 돌아 바로 서며 상대 쪽으로 손바닥을 내뻗음
#   206~232 (78.5초): 한 무릎을 꿇고 내려앉음 → 일어나 자세
_SPB = (-10, 0, 0)
PRHU_SPIN = G(body=_SPB, rl=(16, 18, 30), ll=(-18, 18, 34), look=(8, 0), sink=0.2,
          rightArm=HW("R", _SPB, (0.97, 0.15, 0.1), (0.95, 0.25, -0.15)), leftArm=HL((0.3, -0.5, -0.8), (0.15, 1.25, -0.4)))
def _spin(y): return dict(PRHU_SPIN, body=(-10, y, 0), head=(-2, y, 0))
_WB = (-14, -60, 0)
PRHU_WIND = G(body=_WB, rl=(18, 18, 34), ll=(-22, 18, 40), look=(10, 46), sink=0.24, rightArm=HW("R", _WB, (0.85, 0.0, 0.52), (0.7, 0.1, 0.7)), leftArm=HL((0.3, -0.5, -0.8), (0.15, 1.25, -0.4)))
_RB = (4, -10, 0)
PRHU_RAISE = G(body=_RB, rl=STAND_RL, ll=STAND_LL, look=(-22, 10), rightArm=PRH_GUN_R, leftArm=HL((-0.12, 1.0, -0.05), (-0.14, 2.3, -0.1)))
_SB = (6, 0, 0)
PRHU_SKY = AIR(body=_SB, rl=(-12, 4, 24), ll=(-2, 4, 34), look=(-34, 0), rightArm=HW("R", _SB, (0.1, 0.98, -0.15), (0.0, 1.0, 0.05)), leftArm=HL((-0.4, -0.85, 0.2), (-0.45, 0.75, 0.1)))
PRHU_SKYREC = dict(PRHU_SKY, body=(14, 0, 0), head=(-14, 0, 0))
_DB = (-160, 0, 0)
PRHU_DOWN = AIR(body=_DB, rl=(4, 4, 16), ll=(14, 4, 40), look=(160, 0), rightArm=HW("R", _DB, (0.1, -0.95, -0.25), (0.0, -1.0, -0.08)), leftArm=HW("L", _DB, (0.3, -0.9, -0.3), (0.3, -0.9, -0.3), 0.34))
_RO = (-8, -10, 0)
PRHU_REACH = AIR(body=_RO, rl=(-30, 10, 40), ll=(-6, 8, 30), look=(8, 8), rightArm=PRH_GUN_R, leftArm=HW("L", _RO, (0.05, 0.05, -1), (0.0, 0.05, -1.0)))
_KB = (-12, 10, 0)
PRHU_KNEEL = G(body=_KB, rl=KNEEL_RL, ll=KNEEL_LL, look=(10, -10), sink=0.0, rightArm=PRH_GUN_R, leftArm=HL((-0.3, -0.7, -0.6), (-0.2, 0.85, -0.45)))
anim("prh_ult", 252, seq([(0, LIN, PRH_STANCE), (6, IO, PRHU_WIND),
     (9, LIN, _spin(30)), (12, LIN, _spin(150)), (15, LIN, _spin(270)), (16, CONST, _spin(-50)), (19, LIN, _spin(70)), (22, LIN, _spin(190)), (25, LIN, _spin(330)), (26, CONST, _spin(-30)),
     (30, IO, PRHU_RAISE), (54, LIN, dict(PRHU_RAISE, body=(5, -10, 0))),
     (60, IO, PRHU_SKY), (65, LIN, PRHU_SKY), (66, EX, PRHU_SKYREC), (70, IO, PRHU_SKY),
     (82, IO, PRHU_DOWN), (148, LIN, dict(PRHU_DOWN, body=(-165, 0, 0), head=(0, 0, 0))),
     (158, IO, dict(PRHU_REACH, body=(-368, -10, 0))), (159, CONST, PRHU_REACH), (190, LIN, dict(PRHU_REACH, body=(-6, -10, 0))),
     (204, IO, AIR(body=(-6, 0, 0), rl=(-40, 10, 70), ll=(-20, 10, 60), rightArm=PRH_GUN_R, leftArm=HL((-0.6, 0.2, -0.75), (-0.75, 1.5, -0.6)))),
     (207, EX, PRHU_KNEEL), (232, LIN, dict(PRHU_KNEEL, body=(-14, 10, 0))), (244, IO, PRH_STANCE), (252, LIN, PRH_STANCE)]))

# ── 세례영창: 스타일마다 다른 자세 ──
# 흑건 사수: 양손의 흑건을 가슴 앞에서 X 자로 엇갈려 듦 → 끝에 두 팔을 활짝 펼쳐 사방으로 뿌림
PR_CHANT_KEYS = G(body=(-6, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(18, 0), rightArm=HR((-0.1, -0.6, -0.8), (-0.22, 1.34, -0.4)), leftArm=HL((0.1, -0.6, -0.8), (0.22, 1.24, -0.38)))
anim("pr_chant_keys", 40, seq([(0, LIN, PR_STANCE), (4, IO, PR_CHANT_KEYS), (20, IO, dict(PR_CHANT_KEYS, body=(-8, 0, 0), head=(-26, 0, 0))), (40, IO, PR_CHANT_KEYS)]), loop=True, ret=4)
anim("pr_chant_keys_end", 16, seq([(0, LIN, PR_CHANT_KEYS),
     (3, EX, G(body=(6, 0, 0), rl=FIGHT_RL, ll=FIGHT_LL, look=(-8, 0), rightArm=HR((0.95, 0.2, -0.1), (1.15, 1.42, -0.1)), leftArm=HL((-0.95, 0.2, -0.1), (-1.15, 1.42, -0.1)))),
     (9, LIN, dict(body=(6, 0, 0))), (16, IO, PR_STANCE)]))
# 봉인 수녀: 오른손을 하늘로 높이 들고(성의를 펼침) 왼손바닥은 앞으로 → 끝에 오른손을 앞으로 내리쳐 묶음
PR_CHANT_SEAL = G(body=(4, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(-12, 0), rightArm=HR((0.3, 0.9, -0.2), (0.32, 2.18, -0.25)), leftArm=HL((-0.15, -0.45, -0.88), (-0.15, 1.32, -0.6)))
anim("pr_chant_seal", 40, seq([(0, LIN, PR_STANCE), (5, IO, PR_CHANT_SEAL), (20, IO, dict(PR_CHANT_SEAL, body=(6, 0, 0))), (40, IO, PR_CHANT_SEAL)]), loop=True, ret=5)
anim("pr_chant_seal_end", 16, seq([(0, LIN, PR_CHANT_SEAL),
     (4, EX, G(body=(-16, 0, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(10, 0), sink=0.06, rightArm=HR((0.2, -0.2, -0.95), (0.2, 1.0, -0.85)), leftArm=PR_L_BEAD)),
     (10, LIN, dict(body=(-16, 0, 0))), (16, IO, PR_STANCE)]))
# 체술 대행자 (참고 영상 · 컷신 prb_chant 와 같은 틱): 낮게 내달림(0~10) → 오른손으로 상대의 얼굴을 움켜쥠(10) → 그대로 땅에 내리꽂으며 한쪽 무릎을 꿇음(13~16) →
#   영창 내내 무릎을 꿇은 채 오른손은 상대의 얼굴을 누르고 왼손은 가슴 앞에 세움 (고개를 숙임) → 키리에: 일어서며 두 팔을 하늘로
PRB_CDASH = G(body=(-32, 0, 0), rl=DEEP_RL, ll=DEEP_LL, look=(26, 0), sink=0.2, z=0.15, rightArm=HR((0.2, -0.2, -0.95), (0.15, 1.15, -0.75)), leftArm=L_CHAMBER)
PRB_GRAB = G(body=(-14, -6, 0), rl=LUNGE_RL, ll=LUNGE_LL, look=(10, 6), sink=0.08, z=0.2, rightArm=HR((0.12, 0.25, -0.96), (0.12, 1.55, -0.9)), leftArm=L_CHAMBER)
PRB_PIN = G(body=(-30, 0, 0), rl=KNEEL_RL, ll=KNEEL_LL, look=(34, 0), rightArm=HR((0.12, -0.45, -0.88), (0.12, 0.3, -0.7)), leftArm=L_CHAMBER)
PRB_PIN_PRAY = G(body=(-24, 0, 0), rl=KNEEL_RL, ll=KNEEL_LL, look=(30, 0), rightArm=HR((0.12, -0.45, -0.88), (0.12, 0.3, -0.7)), leftArm=HL((-0.3, -0.55, -0.78), (-0.06, 1.0, -0.42)))
anim("prb_chant_grab", 40, seq([(0, LIN, PRB_STANCE), (3, IO, PRB_CDASH), (10, OQ, PRB_GRAB), (13, LIN, PRB_GRAB), (16, EX, PRB_PIN), (40, LIN, dict(PRB_PIN, body=(-28, 0, 0)))]))
anim("prb_chant", 60, seq([(0, LIN, PRB_PIN), (10, IO, PRB_PIN_PRAY), (30, IO, dict(PRB_PIN_PRAY, body=(-26, 0, 0), head=(-4, 0, 0))), (60, IO, PRB_PIN_PRAY)]), loop=True, ret=10)
PRB_KYRIE = G(body=(16, 0, 0), rl=STAND_RL, ll=STAND_LL, look=(-30, 0), rightArm=HR((0.6, 0.75, -0.2), (0.7, 2.15, -0.3)), leftArm=HL((-0.6, 0.75, -0.2), (-0.7, 2.15, -0.3)))
anim("prb_kyrie", 40, seq([(0, LIN, PRB_PIN_PRAY), (8, IO, dict(PRB_PIN_PRAY, body=(-10, 0, 0))), (12, EX, PRB_KYRIE), (32, LIN, dict(PRB_KYRIE, body=(18, 0, 0))), (40, IO, PRB_STANCE)]))


# ══════════ 대행자 · 의체 집행자 (받은 3화 전투 영상 — 근거 시간은 각 모션 주석, 구간표 work/hansa/scenes.md) ══════════
# 대기 자세 (받은 그림): 한 다리에 체중을 싣고 비스듬히 섬, 왼손은 바지 주머니, 오른팔은 힘을 빼고 떨군 채 앞으로 조금 내밂 (손바닥이 앞 위로), 고개를 살짝 기울임
_XB = (0, 16, -3)
PEX_STANCE = G(body=_XB, rl=(4, 6, 6), ll=(-10, 16, 22), look=(4, -10), sink=0.02,
               rightArm=HW("R", _XB, (0.22, -0.95, -0.2), (0.25, -0.62, -0.74), 0.4),
               leftArm=HL((-0.42, -0.86, 0.3), (-0.3, 0.86, -0.06)))
PEX_STANCE["head"] = (PEX_STANCE["head"][0], PEX_STANCE["head"][1], -7)
_XB2 = (1, 14, -3.6)
anim("stance_pex", 60, seq([(0, LIN, PEX_STANCE), (30, IO, dict(PEX_STANCE, body=_XB2, head=(PEX_STANCE["head"][0] + 1, PEX_STANCE["head"][1], -8))), (60, IO, PEX_STANCE)]), loop=True, ret=0)

_K1 = (24, -10, 0)
PEX_KICK = dict(G(body=_K1, rl=STAND_RL, ll=(-6, 8, 12), look=(-22, 8), rightArm=HW("R", _K1, (0.6, -0.6, 0.53), (0.4, -0.4, 0.82)), leftArm=HW("L", _K1, (-0.8, -0.4, 0.45), (-0.6, -0.3, 0.74), 0.36)),
                rightLeg=(-122, 0, 4, 2))
# 흑건 연격 (1:56.3~1:58.1 → 2:02): 다리를 넓게 벌려 낮게 버티고 서서, 양손 흑건으로 사방을 잇달아 크게 베며 날아드는 잔해를 가루로 (9번, 4틱마다)
#   몸통을 좌우로 크게 틀며 두 손이 번갈아 대각선·가로·세로·올려베기 → 두 팔을 양옆으로 펼쳐 둥글게 → 2:02 오른발을 곧게 차올려 마무리
_RL_W, _LL_W = (16, 30, 34), (-16, 30, 38)
def _rend(body, ru, rf, lu, lf, sink=0.2):
    return G(body=body, rl=_RL_W, ll=_LL_W, look=(8 - body[0] * 0.5, round(-body[1] * 0.75, 1)), sink=sink,
             rightArm=HW("R", body, ru, rf), leftArm=HW("L", body, lu, lf, 0.4))
PEX_C_READY = _rend((-6, -12, 0), (0.7, 0.5, 0.25), (0.4, 0.9, 0.15), (-0.4, -0.6, -0.6), (-0.5, -0.3, -0.8), 0.14)
PEX_REND = [
    _rend((-12, 30, 0), (-0.35, -0.45, -0.82), (-0.7, -0.6, -0.38), (-0.55, -0.3, 0.78), (-0.45, 0.1, 0.89)),     # ① 오른손 오른 위 → 왼 아래
    _rend((-6, -32, 0), (0.5, -0.6, 0.62), (0.4, -0.3, 0.87), (0.35, 0.45, -0.82), (0.65, 0.7, -0.3)),           # ② 왼손 왼 아래 → 오른 위로 올려벰
    _rend((-10, 38, 0), (-0.25, -0.2, -0.95), (-0.92, -0.05, -0.38), (-0.45, 0.55, 0.7), (-0.25, 0.9, 0.35)),    # ③ 오른손 허리 높이 가로
    _rend((-18, -12, 0), (0.75, -0.3, 0.58), (0.6, 0.1, 0.8), (-0.1, -0.25, -0.96), (0.05, -0.85, -0.52), 0.26), # ④ 왼손 머리 위에서 곧게 내리벰
    _rend((-4, 26, 0), (-0.15, 0.55, -0.82), (-0.55, 0.75, -0.37), (-0.4, -0.7, 0.6), (-0.3, -0.5, 0.81)),       # ⑤ 오른손 오른 아래 → 왼 위로 올려벰
    _rend((-8, -40, 0), (0.55, 0.55, 0.62), (0.3, 0.9, 0.3), (0.3, -0.05, -0.95), (0.95, 0.05, -0.3)),           # ⑥ 왼손 가슴 높이 가로 (왼 → 오른)
    _rend((-20, 30, 0), (-0.2, -0.5, -0.84), (-0.6, -0.72, -0.35), (-0.6, -0.2, 0.77), (-0.5, 0.2, 0.84), 0.28),  # ⑦ 오른손 크게 내리벰
    _rend((-6, -28, 0), (0.6, 0.4, 0.69), (0.4, 0.8, 0.45), (0.4, -0.4, -0.82), (0.7, -0.55, -0.45)),            # ⑧ 왼손 왼 위 → 오른 아래
    _rend((-10, 0, 0), (0.7, -0.25, -0.67), (0.92, -0.05, -0.2), (-0.7, -0.25, -0.67), (-0.92, -0.05, -0.2), 0.22),  # ⑨ 두 팔을 양옆으로 펼쳐 둥글게
]
REND_T = [5, 9, 13, 17, 21, 25, 29, 33, 37]
_kc = (-4, -10, 0)
PEX_C_CHAMBER = dict(G(body=_kc, rl=STAND_RL, ll=(-6, 8, 14), look=(-6, 10), sink=0.06,
                       rightArm=HW("R", _kc, (0.7, -0.5, 0.5), (0.5, -0.2, 0.84)), leftArm=HW("L", _kc, (-0.8, -0.4, 0.45), (-0.6, -0.3, 0.74), 0.36)),
                     rightLeg=(-70, 0, 4, 90))
_cs = [(0, LIN, PEX_STANCE), (3, IO, PEX_C_READY)]
for _t, _p in zip(REND_T, PEX_REND): _cs += [(_t, EX, _p), (_t + 1, LIN, _p)]
_cs += [(41, IO, PEX_C_CHAMBER), (43, EX, PEX_KICK), (48, LIN, PEX_KICK), (58, IO, PEX_STANCE)]
anim("pex_combo", 58, seq(_cs))
anim("pex_combo_kick", 16, seq([(0, LIN, PEX_STANCE), (2, IO, PEX_C_CHAMBER), (4, EX, PEX_KICK), (8, LIN, PEX_KICK), (16, IO, PEX_STANCE)]))
_C4 = (-14, 36, 0)
PEX_C_PUNCH = aimed(G(body=_C4, rl=DEEP_RL, ll=DEEP_LL, look=(10, -30), sink=0.16, z=0.3,
                      rightArm=HR((0.05, 0.1, -1), (0.06, 1.42, -1.02)), leftArm=HW("L", _C4, (-0.2, -0.6, -0.77), (0.2, 0.8, -0.55), 0.3)), "rightArm", 0.0)
anim("pex_punch", 14, seq([(0, LIN, PEX_STANCE), (2, IO, dict(PEX_C_PUNCH, body=(-6, -10, 0))), (4, EX, PEX_C_PUNCH), (8, LIN, PEX_C_PUNCH), (14, IO, PEX_STANCE)]))
_AC = (-10, 0, 0)
PEX_AIR1 = AIR(body=(-10, -30, 0), look=(8, 24), rightArm=HW("R", (-10, -30, 0), (-0.4, -0.3, -0.87), (-0.65, -0.5, -0.57)), leftArm=HW("L", (-10, -30, 0), (-0.6, 0.3, 0.74), (-0.5, 0.6, 0.6), 0.34))
PEX_AIR2 = AIR(body=(-10, 30, 0), look=(8, -24), rightArm=HW("R", (-10, 30, 0), (0.6, 0.3, 0.74), (0.5, 0.6, 0.6)), leftArm=HW("L", (-10, 30, 0), (0.4, -0.3, -0.87), (0.65, -0.5, -0.57), 0.34))
anim("pex_aircut", 16, seq([(0, LIN, AIR(body=(0, 0, 0))), (3, EX, PEX_AIR1), (6, LIN, PEX_AIR1), (8, EX, PEX_AIR2), (12, LIN, PEX_AIR2), (16, IO, AIR(body=(0, 0, 0)))]))

# 잔해 가르기 (1:49~1:50): 오른팔을 머리 위 뒤로 치켜들었다가 → 몸째 왼 아래로 크게 내리그음 (끝: 흑건 끝이 왼 아래, 1:50)
_V1 = (6, 34, 0); _V2 = (-22, -30, 0)
PEX_V_UP = G(body=_V1, rl=FIGHT_RL, ll=FIGHT_LL, look=(-8, -26), sink=0.06, rightArm=HW("R", _V1, (0.45, 0.85, 0.27), (0.1, 0.95, 0.3)), leftArm=HW("L", _V1, (-0.3, -0.4, -0.87), (0.1, 0.4, -0.9), 0.3))
PEX_V_DOWN = G(body=_V2, rl=DEEP_RL, ll=DEEP_LL, look=(12, 22), sink=0.2, z=0.25, rightArm=HW("R", _V2, (-0.4, -0.5, -0.77), (-0.55, -0.7, -0.45)), leftArm=HW("L", _V2, (-0.5, -0.8, 0.3), (-0.3, -0.85, 0.4), 0.34))
anim("pex_cleave", 26, seq([(0, LIN, PEX_STANCE), (5, IO, PEX_V_UP), (8, LIN, PEX_V_UP), (10, EX, PEX_V_DOWN), (17, LIN, PEX_V_DOWN), (26, IO, PEX_STANCE)]))   # 치켜든 채 잠깐 멈춤 (전엔 2틱이라 게임에서 안 보였음)

# 원호 베기 (1:56~1:58): 낮게 앉아 두 팔에 흑건을 펼쳐 들고 몸째 두 바퀴 — 푸른 흰 원호
_A0 = (-12, 0, 0)
PEX_A = G(body=_A0, rl=(26, 20, 44), ll=(-26, 20, 50), look=(8, 0), sink=0.26,
          rightArm=HW("R", _A0, (0.97, -0.1, -0.2), (0.85, -0.1, -0.5)), leftArm=HW("L", _A0, (-0.97, -0.1, 0.2), (-0.85, -0.1, 0.5), 0.36))
def _arcy(y): return dict(PEX_A, body=(-12, y, 0), head=(-4, y, 0))
anim("pex_arc", 22, seq([(0, LIN, PEX_STANCE), (3, IO, _arcy(-40)), (5, LIN, _arcy(60)), (7, LIN, _arcy(180)), (9, LIN, _arcy(300)), (10, CONST, _arcy(-60)),
                         (12, LIN, _arcy(60)), (14, LIN, _arcy(180)), (16, LIN, _arcy(300)), (17, CONST, _arcy(-60)), (22, IO, PEX_STANCE)]))

# 돌진 강타 (1:59~2:01): 깊게 숙여 왼어깨부터 달려들다 → 흑건 쥔 오른 주먹을 몸째 내뻗음, 왼팔은 뒤로
_R1 = (-30, -20, 0); _R2 = (-24, 34, 0)
PEX_R_RUN = G(body=_R1, rl=DEEP_RL, ll=DEEP_LL, look=(22, 16), sink=0.2, z=0.3, rightArm=HW("R", _R1, (0.3, -0.5, 0.8), (0.3, 0.6, 0.74)), leftArm=HW("L", _R1, (-0.2, -0.5, -0.84), (0.1, 0.6, -0.8), 0.3))
PEX_R_HIT = aimed(G(body=_R2, rl=DEEP_RL, ll=DEEP_LL, look=(16, -30), sink=0.2, z=0.4, rightArm=HR((0.05, 0.05, -1), (0.06, 1.36, -1.02)), leftArm=HW("L", _R2, (-0.4, -0.3, 0.87), (-0.3, -0.2, 0.93), 0.36)), "rightArm", 0.0)
anim("pex_ram", 20, seq([(0, LIN, PEX_STANCE), (3, IO, PEX_R_RUN), (9, LIN, PEX_R_RUN), (11, EX, PEX_R_HIT), (15, LIN, PEX_R_HIT), (20, IO, PEX_STANCE)]))

# 차올리기 (2:02): 오른발을 머리 높이까지 곧게 차올림 — 몸은 뒤로 젖히고 흑건 쥔 팔은 뒤 아래로 펼침
anim("pex_kick", 18, seq([(0, LIN, PEX_STANCE), (2, IO, dict(PEX_STANCE, body=(-6, 10, 0))), (4, EX, PEX_KICK), (8, LIN, PEX_KICK), (18, IO, PEX_STANCE)]))

# 흑건 투척 (3:51~3:52 · 4:14): 왼팔을 앞으로 곧게 겨누고 오른팔을 머리 뒤로 젖혔다가 → 몸째 돌며 던짐 (창 던지듯)
_T1 = (10, 50, 0); _T2 = (-16, -30, 0)
PEX_T_BACK = G(body=_T1, rl=(14, 12, 18), ll=(-24, 12, 20), look=(-4, -44), rightArm=HW("R", _T1, (0.55, 0.5, 0.67), (0.1, 0.8, 0.6)), leftArm=HW("L", _T1, (0.1, 0.05, -1.0), (0.1, 0.1, -1.0), 0.4))
PEX_T_REL = G(body=_T2, rl=LUNGE_RL, ll=LUNGE_LL, look=(10, 26), sink=0.14, z=0.25, rightArm=HW("R", _T2, (0.1, 0.25, -0.96), (0.0, 0.1, -1.0)), leftArm=HW("L", _T2, (-0.5, -0.6, 0.6), (-0.3, -0.5, 0.8), 0.34))
anim("pex_throw", 20, seq([(0, LIN, PEX_STANCE), (5, IO, PEX_T_BACK), (7, EX, PEX_T_REL), (12, LIN, PEX_T_REL), (20, IO, PEX_STANCE)]))

# 십자 받아내기 (2:09~2:13): 무릎을 굽혀 버티고 두 팔을 얼굴 앞에 X 자로 엇갈려 듦 — 손가락 사이 흑건이 위로 부채꼴 (올려다봄)
_X1 = (-4, 0, 0)
PEX_CROSS = G(body=_X1, rl=WIDE_RL, ll=WIDE_LL, look=(-16, 0), sink=0.22,
              rightArm=HW("R", _X1, (0.3, 0.2, -0.93), (-0.75, 0.55, -0.35)), leftArm=HW("L", _X1, (-0.3, 0.2, -0.93), (0.75, 0.55, -0.35)))
_X2 = (-14, 0, 0)
PEX_CROSS_CUT = G(body=_X2, rl=DEEP_RL, ll=DEEP_LL, look=(6, 0), sink=0.2, z=0.3,
                  rightArm=HW("R", _X2, (0.75, -0.1, -0.65), (0.9, -0.2, -0.38)), leftArm=HW("L", _X2, (-0.75, -0.1, -0.65), (-0.9, -0.2, -0.38)))
anim("pex_cross", 24, seq([(0, LIN, PEX_STANCE), (3, EX, PEX_CROSS), (20, LIN, dict(PEX_CROSS, body=(-6, 0, 0))), (24, IO, PEX_STANCE)]))
anim("pex_cross_cut", 14, seq([(0, LIN, PEX_CROSS), (3, EX, PEX_CROSS_CUT), (8, LIN, PEX_CROSS_CUT), (14, IO, PEX_STANCE)]))

# 팔뚝 칼날 (5:20~5:25): 붙잡힌 오른팔을 앞으로 곧게 뻗은 채 팔뚝 칼날이 펼쳐짐 → 몸째 비틀어 둘레를 벰
_B1 = (-8, 30, 0); _B2 = (-12, -40, 0)
PEX_B_OUT = G(body=_B1, rl=FIGHT_RL, ll=FIGHT_LL, look=(6, -26), sink=0.12, rightArm=HW("R", _B1, (0.1, 0.0, -1.0), (0.05, 0.0, -1.0)), leftArm=HW("L", _B1, (-0.3, -0.6, -0.74), (0.2, 0.7, -0.68), 0.3))
PEX_B_CUT = G(body=_B2, rl=WIDE_RL, ll=WIDE_LL, look=(8, 32), sink=0.2, rightArm=HW("R", _B2, (-0.5, -0.1, -0.86), (-0.9, -0.1, -0.42)), leftArm=HW("L", _B2, (-0.5, -0.7, 0.5), (-0.3, -0.7, 0.65), 0.34))
anim("pex_blade", 18, seq([(0, LIN, PEX_STANCE), (3, IO, PEX_B_OUT), (6, EX, PEX_B_CUT), (11, LIN, PEX_B_CUT), (18, IO, PEX_STANCE)]))

# 발판 도약 (3:44~3:47): 다리를 접고 뛰어올라 → 공중에서 두 팔을 아래 옆으로 내뿌려 흑건을 흩뿌림
PEX_L_TUCK = AIR(body=(-20, 0, 0), rl=(-80, 10, 110), ll=(-40, 10, 120), look=(16, 0), rightArm=HW("R", (-20, 0, 0), (0.4, -0.4, -0.82), (-0.2, 0.6, -0.77)), leftArm=HW("L", (-20, 0, 0), (-0.4, -0.4, -0.82), (0.2, 0.6, -0.77)))
_LS = (-6, 0, 0)
PEX_L_SPREAD = AIR(body=_LS, rl=(-30, 14, 30), ll=(10, 14, 50), look=(34, 0), rightArm=HW("R", _LS, (0.85, -0.45, -0.25), (0.7, -0.65, -0.3)), leftArm=HW("L", _LS, (-0.85, -0.45, -0.25), (-0.7, -0.65, -0.3)))
anim("pex_leap", 24, seq([(0, LIN, PEX_STANCE), (3, IO, PEX_L_TUCK), (9, LIN, PEX_L_TUCK), (11, EX, PEX_L_SPREAD), (19, LIN, PEX_L_SPREAD), (24, IO, AIR(body=(0, 0, 0)))]))

# 불붙는 흑건 (4:37.5~4:41): 몸을 옆으로 틀고 서서 오른팔을 어깨 높이로 곧게 뻗어 부채꼴 흑건으로 겨눔 → 던짐
_F1 = (0, 40, 0); _F2 = (-10, 20, 0)
PEX_F_AIM = aimed(G(body=_F1, rl=(10, 12, 12), ll=(-14, 12, 14), look=(0, -36), rightArm=HR((0.05, 0.0, -1), (0.06, 1.37, -1.02)), leftArm=HW("L", _F1, (-0.1, -0.98, 0.1), (0.0, -0.98, 0.15), 0.36)), "rightArm", 0.0)
PEX_F_THROW = aimed(G(body=_F2, rl=LUNGE_RL, ll=LUNGE_LL, look=(6, -14), sink=0.08, z=0.15, rightArm=HR((0.05, 0.05, -1), (0.06, 1.28, -1.02)), leftArm=HW("L", _F2, (-0.1, -0.98, 0.1), (0.0, -0.98, 0.15), 0.36)), "rightArm", 0.0)
anim("pex_fire", 24, seq([(0, LIN, PEX_STANCE), (5, IO, PEX_F_AIM), (11, LIN, PEX_F_AIM), (13, EX, PEX_F_THROW), (18, LIN, PEX_F_THROW), (24, IO, PEX_STANCE)]))

# 총탄 피하기 (6:04): 몸을 옆으로 크게 기울여 낮게 미끄러짐 — 한 다리를 길게 뻗음
def _dodge(s):
    b = (-10, 0, -24 * s)
    return G(body=b, rl=(10, 14 + (34 if s > 0 else 0), 40), ll=(-10, 14 + (34 if s < 0 else 0), 40), look=(6, 0), sink=0.3,
             rightArm=HW("R", b, (0.5 * s + 0.3, -0.7, -0.5), (0.2, 0.7, -0.68)), leftArm=HW("L", b, (0.5 * s - 0.3, -0.7, -0.5), (-0.2, 0.7, -0.68)))
anim("pex_dodge_r", 12, seq([(0, LIN, PEX_STANCE), (2, EX, _dodge(1)), (7, LIN, _dodge(1)), (12, IO, PEX_STANCE)]))
anim("pex_dodge_l", 12, seq([(0, LIN, PEX_STANCE), (2, EX, _dodge(-1)), (7, LIN, _dodge(-1)), (12, IO, PEX_STANCE)]))

# 의수 주먹 (6:49~7:00): 의수 주먹을 쥐어 뒤로 당겼다가 → 깊게 내딛으며 앞 아래로 내리꽂음
_I1 = (4, 40, 0); _I2 = (-30, 30, 0)
PEX_I_BACK = G(body=_I1, rl=FIGHT_RL, ll=FIGHT_LL, look=(-2, -34), sink=0.1, rightArm=HW("R", _I1, (0.4, 0.2, 0.9), (0.2, 0.85, -0.48)), leftArm=HW("L", _I1, (-0.2, -0.3, -0.93), (0.1, 0.5, -0.86), 0.3))
PEX_I_HIT = G(body=_I2, rl=DEEP_RL, ll=DEEP_LL, look=(22, -24), sink=0.34, z=0.35, rightArm=HW("R", _I2, (0.05, -0.45, -0.89), (0.0, -0.75, -0.66)), leftArm=HW("L", _I2, (-0.4, -0.5, 0.77), (-0.3, -0.4, 0.87), 0.34))
anim("pex_iron", 24, seq([(0, LIN, PEX_STANCE), (5, IO, PEX_I_BACK), (9, EX, PEX_I_HIT), (16, LIN, PEX_I_HIT), (24, IO, PEX_STANCE)]))

# 각성 '의수 해방' (120틱, 영상 6:37~7:08)
#   0~18 (6:37~6:41): 곧게 서서 의수 쪽 오른손을 허리 옆에 늘어뜨리고 고개를 숙임
#   18~46 (6:49~6:51): 오른 주먹을 앞으로 들어 쥐었다가 → 손을 펼침 (고개를 들며)
#   56~66 (6:59): 오른발로 땅을 밟음
#   66~96 (7:01~7:03): 넓게 낮게 웅크려 의수를 무릎 앞 땅 가까이
#   96~120 (7:04~7:07): 일어서며 오른손을 얼굴 옆으로 들어 올림 → 자세
_W0 = (8, 0, 0)
PEX_W_STAND = G(body=_W0, rl=STAND_RL, ll=STAND_LL, look=(22, 0), rightArm=HW("R", _W0, (0.12, -0.99, 0.05), (0.15, -0.97, -0.1)), leftArm=HW("L", _W0, (-0.12, -0.99, 0.05), (-0.1, -0.97, 0.15), 0.36))
_W1 = (2, 10, 0)
PEX_W_FIST = G(body=_W1, rl=STAND_RL, ll=STAND_LL, look=(6, -6), rightArm=HW("R", _W1, (0.2, -0.75, -0.62), (0.0, 0.2, -0.98)), leftArm=HW("L", _W1, (-0.12, -0.99, 0.05), (-0.1, -0.97, 0.15), 0.36))
PEX_W_OPEN = dict(PEX_W_FIST, rightArm=HW("R", _W1, (0.25, -0.7, -0.66), (0.1, 0.05, -0.99)), head=(-4, 4, 0))
_W2 = (-6, 0, 0)
PEX_W_STOMP = dict(G(body=_W2, rl=STAND_RL, ll=(-8, 10, 20), look=(12, 0), sink=0.06, rightArm=HW("R", _W2, (0.4, -0.85, -0.3), (0.3, -0.5, -0.8)), leftArm=HW("L", _W2, (-0.4, -0.85, 0.3), (-0.2, -0.6, 0.77), 0.36)), rightLeg=(-40, 0, 14, 70))
_W3 = (-28, 0, 0)
PEX_W_CROUCH = G(body=_W3, rl=(30, 26, 100), ll=(-40, 26, 110), look=(18, 0), sink=0.5, rightArm=HW("R", _W3, (0.25, -0.75, -0.6), (-0.1, -0.85, -0.5)), leftArm=HW("L", _W3, (-0.35, -0.8, -0.45), (0.1, -0.7, -0.7), 0.34))
_W4 = (-6, 16, 0)
PEX_W_RISE = G(body=_W4, rl=FIGHT_RL, ll=FIGHT_LL, look=(4, -12), sink=0.12, rightArm=HW("R", _W4, (0.6, -0.3, -0.74), (-0.2, 0.95, -0.2)), leftArm=HW("L", _W4, (-0.2, -0.8, 0.5), (-0.1, -0.9, 0.4), 0.36))
anim("pex_awaken", 120, seq([(0, LIN, PEX_STANCE), (10, IO, PEX_W_STAND), (18, LIN, PEX_W_STAND), (26, IO, PEX_W_FIST), (40, LIN, PEX_W_FIST), (46, IO, PEX_W_OPEN), (54, LIN, PEX_W_OPEN),
     (60, IO, dict(PEX_W_STOMP, rightLeg=(-20, 0, 14, 60))), (64, EX, PEX_W_STOMP), (68, IO, PEX_W_CROUCH), (94, LIN, dict(PEX_W_CROUCH, body=(-26, 0, 0))),
     (104, IO, PEX_W_RISE), (112, LIN, PEX_W_RISE), (120, IO, PEX_STANCE)]))

# 각성기 '철완 사출' (150틱, 영상 7:21~7:37 — 서버 쪽: 0~12 뛰어오름 · 8 던짐 · 12~26 내려섬 · 40 팔뚝 발사 · 78 하늘 폭발 · 96 팔이 돌아옴)
#   0~14 (7:21~7:22): 앞으로 몸을 날리며 오른팔로 흑건을 내던짐 · 왼 주먹은 뒤로 (거의 수평으로 날아감)
#   14~26: 내려섬
#   30~96 (7:28~7:30): 몸을 뒤로 젖혀 버티고 오른 의수를 하늘 쪽 상대로 곧게 겨눔 (팔뚝이 사슬로 날아감)
#   100~150 (7:36~7:37): 의수를 머리 위로 곧게 치켜든 채 섬
_U1 = (-60, 20, 0)
PEX_U_FLY = AIR(body=_U1, rl=(10, 8, 30), ll=(30, 8, 40), look=(50, -14), rightArm=HW("R", _U1, (0.1, 0.1, -0.99), (0.05, 0.05, -1.0)), leftArm=HW("L", _U1, (-0.3, 0.2, 0.93), (-0.2, 0.3, 0.93), 0.3))
_U2 = (-10, 10, 0)
PEX_U_LAND = G(body=_U2, rl=(28, 20, 70), ll=(-40, 20, 80), look=(4, -8), sink=0.36, rightArm=HW("R", _U2, (0.5, -0.6, -0.6), (0.3, -0.7, -0.64)), leftArm=HW("L", _U2, (-0.5, -0.7, 0.5), (-0.3, -0.8, 0.5), 0.34))
_U3 = (14, 10, 0)
PEX_U_AIM = G(body=_U3, rl=(-6, 14, 10), ll=(-30, 14, 20), look=(-30, -8), rightArm=HW("R", _U3, (0.2, 0.72, -0.66), (0.15, 0.75, -0.64)), leftArm=HW("L", _U3, (-0.5, -0.7, 0.5), (-0.3, -0.85, 0.42), 0.36))
_U4 = (4, 0, 0)
PEX_U_RAISE = G(body=_U4, rl=STAND_RL, ll=STAND_LL, look=(-24, 0), rightArm=HW("R", _U4, (0.12, 0.99, 0.0), (0.05, 1.0, 0.0)), leftArm=HW("L", _U4, (-0.12, -0.99, 0.05), (-0.1, -0.97, 0.15), 0.36))
anim("pex_ult", 150, seq([(0, LIN, PEX_STANCE), (4, IO, PEX_U_FLY), (12, LIN, PEX_U_FLY), (20, IO, PEX_U_LAND), (28, LIN, PEX_U_LAND),
     (36, IO, PEX_U_AIM), (40, EX, dict(PEX_U_AIM, body=(18, 10, 0), head=(-14, 2, 0))), (90, LIN, dict(PEX_U_AIM, body=(16, 10, 0))),
     (100, IO, PEX_U_RAISE), (150, LIN, dict(PEX_U_RAISE, body=(3, 0, 0)))]))
# 철완 사출 (각성 기술, 56틱): 낮게 웅크렸다 흑건을 던짐 → 의수를 상대에게 겨눔 → 팔뚝 발사 반동 → 의수를 치켜듦
_LA = dict(PEX_U_AIM, body=(18, 10, 0), head=(-14, 2, 0))
anim("pex_launch", 56, seq([(0, LIN, PEX_STANCE), (4, IO, PEX_U_LAND), (8, EX, PEX_U_AIM), (13, LIN, PEX_U_AIM), (15, EX, _LA), (38, LIN, dict(_LA, body=(16, 10, 0))),
     (46, IO, PEX_U_RAISE), (56, IO, PEX_STANCE)]))



# 톱날 질주 (5:52~5:56): 두 팔을 옆으로 펼치고 무릎을 당겨 뛰어오름 (5:52.5~5:53.25) → 정강이 톱날 · 몸을 앞으로 숙여 내달림 (벽을 타고, 5:54.75~5:55.5)
_S0 = (-8, 0, 0)
PEX_S_TUCK = AIR(body=_S0, rl=(-70, 16, 110), ll=(-50, 16, 120), look=(10, 0), rightArm=HW("R", _S0, (0.9, 0.3, 0.3), (0.8, 0.55, 0.2)), leftArm=HW("L", _S0, (-0.9, 0.3, 0.3), (-0.8, 0.55, 0.2)))
# 미끄러짐 (5:54.9~5:55.65): 앞무릎(왼)을 깊게 굽혀 낮게, 오른다리는 뒤로 길게 뻗어 정강이 톱날을 바닥에 박고 끔 (그 발에서 불꽃),
# 몸은 앞으로 숙여 오른 주먹을 앞으로, 왼팔은 뒤 위로 펼쳐 균형 · 머리는 앞을 봄
_S1 = (-34, 20, 0)
PEX_S_SLIDE = G(body=_S1, rl=(62, 8, 6), ll=(-48, 10, 110), look=(28, -16), sink=0.45, z=0.15,
                rightArm=HW("R", _S1, (0.1, -0.35, -0.93), (0.05, -0.05, -1.0), 0.36),
                leftArm=HW("L", _S1, (-0.6, 0.35, 0.72), (-0.45, 0.55, 0.7), 0.4))
def _sl(d):   # 톱날이 떨려 몸이 잘게 흔들림
    return dict(PEX_S_SLIDE, body=(_S1[0] + d, _S1[1], d * 0.8), bodyPos=(PEX_S_SLIDE["bodyPos"][0], PEX_S_SLIDE["bodyPos"][1] + 0.015 * d, PEX_S_SLIDE["bodyPos"][2]))
anim("pex_saw", 8, seq([(0, LIN, PEX_STANCE), (3, IO, PEX_S_TUCK), (5, LIN, PEX_S_TUCK), (7, EX, PEX_S_SLIDE), (8, LIN, PEX_S_SLIDE)]))
anim("pex_saw_go", 8, seq([(0, LIN, PEX_S_SLIDE), (2, IO, _sl(1.5)), (4, IO, PEX_S_SLIDE), (6, IO, _sl(-1.2)), (8, IO, PEX_S_SLIDE)]), loop=True, ret=0)
anim("pex_saw_end", 10, seq([(0, LIN, PEX_S_SLIDE), (10, IO, PEX_STANCE)]))

# 처단 선고 (1102틱, 영상 6:14.8~7:09.9) — 같은 구간의 각성 자세를 이어서 씀
_VB = (0, 0, 0)
PEX_D_TALK = G(body=_VB, rl=STAND_RL, ll=STAND_LL, look=(2, 0), rightArm=HW("R", _VB, (0.12, -0.99, 0.05), (0.15, -0.97, -0.1)), leftArm=HW("L", _VB, (-0.12, -0.99, 0.05), (-0.1, -0.97, 0.15), 0.36))
PEX_D_BOW = dict(PEX_W_STAND, body=(10, 0, 0), head=(36, 0, 0))   # 6:41~6:47 고개를 깊이 숙임
PEX_D_GLARE = dict(PEX_W_STAND, body=(4, 0, 0), head=(-2, 0, 0))  # 6:48 고개를 들어 노려봄
_LF = (2, -14, 0)
PEX_D_LFIST = G(body=_LF, rl=STAND_RL, ll=STAND_LL, look=(4, 12), rightArm=HW("R", _LF, (0.12, -0.99, 0.05), (0.15, -0.97, -0.1)), leftArm=HW("L", _LF, (-0.35, -0.4, -0.85), (0.1, 0.97, -0.2), 0.32))   # 6:53~6:57 왼 주먹을 얼굴 옆에 쥠
_SW = (-8, -30, 0)
PEX_D_SWING = G(body=_SW, rl=FIGHT_RL, ll=FIGHT_LL, look=(4, 30), sink=0.1, rightArm=HW("R", _SW, (0.9, -0.3, -0.3), (0.85, -0.4, -0.35)), leftArm=HW("L", _SW, (-0.3, -0.8, 0.5), (-0.2, -0.9, 0.4), 0.36))   # 7:07~7:08 흑건을 옆으로 휘두름
anim("pex_verdict", 1102, seq([(0, LIN, PEX_STANCE), (12, IO, PEX_D_TALK), (442, LIN, PEX_D_TALK), (454, IO, PEX_W_STAND), (522, LIN, PEX_W_STAND),
     (536, IO, PEX_D_BOW), (660, LIN, PEX_D_BOW), (668, EX, PEX_D_GLARE), (682, LIN, PEX_D_GLARE), (692, IO, PEX_W_FIST), (716, LIN, PEX_W_FIST), (728, IO, PEX_W_OPEN), (762, LIN, PEX_W_OPEN),
     (774, IO, PEX_D_LFIST), (856, LIN, PEX_D_LFIST), (866, IO, dict(PEX_W_STOMP, rightLeg=(-20, 0, 14, 60))), (870, EX, PEX_W_STOMP), (880, LIN, PEX_W_STOMP),
     (924, IO, PEX_W_CROUCH), (964, LIN, dict(PEX_W_CROUCH, body=(-26, 0, 0))), (984, IO, PEX_W_RISE), (1046, LIN, PEX_W_RISE), (1054, EX, PEX_D_SWING), (1084, LIN, PEX_D_SWING), (1102, LIN, PEX_D_SWING)]))

if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for name, data in A.items():
        with open(os.path.join(OUT, name + ".json"), "w", encoding="utf-8") as f:
            json.dump(data, f, ensure_ascii=False, indent=1)
    print(len(A), "motions ->", os.path.normpath(OUT))
