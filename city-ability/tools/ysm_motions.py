"""코토네(YSM) 전용 모션 생성기 — assets/bbc/ysm_motions/*.json

받은 YSM 모델 애니메이션에서 가져온 원리 (데이터는 옮기지 않고 구조만):
 1. 필요한 뼈만 키를 넣음. 나머지(머리카락·치마 물리, 모델 대기 흔들림)는 모델이 그대로 돌림
 2. 큰 동작 앞에는 반대 방향 예비동작 0.08~0.2초, 끝에는 살짝 지나쳤다가(오버슛) 0.1~0.2초에 자리잡기
 3. 몸통이 먼저, 팔·머리는 0.04~0.12초 늦게 (따라오는 움직임) — 뼈마다 lag
 4. 빠른 구간은 0.04~0.08초 간격 키, 버티는 자세는 길게 (포즈 → 포즈)
 5. 보간은 Catmull-Rom (모델 이모트 대부분), 끊어 치는 순간만 키를 촘촘히
 6. 비대칭 · 고개 기울기 · 무게 한쪽 다리 — 정면 대칭 자세 피함
 7. 다 쓴 뒤 motion_check 가 모델 1,620개 기준값과 견줘 경고 (큰 동작 수 · 예비동작 · 오버슈트 · 길이 · 튀는 속도)
    — BBC_FK=<로컬 도구 폴더> 를 주면 발 미끄럼 · 소품이 머리 뚫음도 봄
값: Bedrock 약속 (회전 도: 팔 x 음수 = 앞으로 듦, 오른팔 z 양수 = 바깥 / 왼팔 z 음수 = 바깥, 아래팔 x 음수 = 굽힘) · 위치 픽셀
표정: 표정 뼈를 위치 z +0.25 로 앞에 꺼내면 보이고, 기본 입(Mouth5)은 z -0.275 로 숨김 (모델 이모트가 쓰는 방식)
"""
import json, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import motion_check

OUT = os.environ.get('BBC_YSM_OUT') or os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'bbc', 'ysm_motions')
DEV = os.environ.get('BBC_YSM_DEV') == '1'   # 확인용: 5배 느린 판(_s) + 키마다 멈춘 판(_k번호)

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets')
WARN = {}


def motion(name, length, keys, lag=None, blend_in=0.08, blend_out=0.18, hold=False, prop=None, linear=(), _dev=True, outfit=None, kind='emote', allow=()):
    if DEV and _dev:
        k5 = [(t * 5, p) for t, p in keys]
        pr5 = dict(prop, **{'from': prop['from'] * 5, 'to': prop['to'] * 5}) if prop else None
        motion(name + '_s', length * 5, k5, {b: v * 5 for b, v in (lag or {}).items()}, blend_in * 5, blend_out * 5, hold, pr5, linear, False)
        for i in range(1, len(keys)):
            t = keys[i][0]
            pri = dict(prop, **{'to': 999}) if prop else None
            motion(f'{name}_k{i}', 60.0, keys[:i + 1], lag, blend_in, blend_out, True, pri, linear, False)
    """keys: [(시각, {뼈: {'rot':[x,y,z], 'pos':[..], 'scl':[..]}})] — 뼈가 어떤 키에 없으면 바로 앞 값 유지"""
    lag = lag or {}
    bones = {}
    chans = {}
    for t, pose in keys:
        for b, d in pose.items():
            for c, v in d.items():
                chans.setdefault((b, c), {})
    for (b, c) in chans:
        last = None
        out = {}
        for t, pose in keys:
            v = pose.get(b, {}).get(c)
            if v is None:
                if last is None: continue
                v = last
            tt = round(min(length, max(0.0, t + (lag.get(b, 0.0) if t > 0 else 0.0))), 3)
            out[f'{tt:.3f}'] = [round(float(x), 2) for x in v]
            last = v
        if b in FACE:   # 표정은 끊어서 바뀜: 바뀌기 0.02초 전까지 앞 값 유지 + 선형
            step = {}; prev = None
            for tk in sorted(out, key=float):
                v = out[tk]
                if prev is not None and v != prev and float(tk) > 0.02:
                    step[f'{float(tk) - 0.02:.3f}'] = prev
                step[tk] = v; prev = v
            out = step
        bones.setdefault(b, {})[c] = out
        if b in linear or b in FACE: bones[b]['lerp'] = 'linear'
    m = {'length': length, 'blend_in': blend_in, 'blend_out': blend_out, 'hold': hold, 'bones': bones}
    if prop: m['prop'] = prop
    if outfit: m['outfit'] = outfit   # {'spec': '모델:소품=1', 'from', 'to'} — 뼈 이름은 자원 팩 쪽 데이터
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, name + '.json'), 'w', encoding='utf-8') as f:
        json.dump(m, f, ensure_ascii=False, indent=1)
    print(name, length, 'bones', len(bones))
    if _dev:   # 검사는 본판만
        fk = {}
        if prop:
            ns, path = prop['item'].split(':')
            fk['prop'] = os.path.join(RES, ns, 'models', 'item', path + '.json')
        WARN[name] = motion_check.check(name, m, kind, fk, allow)

# 표정 조각 (표정 뼈는 끊어서 바뀜 — 보간하면 중간에 반쯤 튀어나와 미리 감긴 눈처럼 보임)
FACE = {'RightEyelid', 'LeftEyelid', 'Mouth13', 'Mouth5'}
EYES_SHUT = {'RightEyelid': {'pos': [0, 0, 0.25]}, 'LeftEyelid': {'pos': [0, 0, 0.25]}}
EYES_OPEN = {'RightEyelid': {'pos': [0, 0, 0]}, 'LeftEyelid': {'pos': [0, 0, 0]}}
MOUTH_OPEN = {'Mouth13': {'pos': [0, 0, 0.25]}, 'Mouth5': {'pos': [0, 0, -0.275]}}
MOUTH_BASE = {'Mouth13': {'pos': [0, 0, 0]}, 'Mouth5': {'pos': [0, 0, 0]}}

def P(*parts):
    out = {}
    for p in parts:
        for k, v in p.items(): out.setdefault(k, {}).update(v)
    return out

# ── P드링크: 왼손은 허리, 오른팔 팔꿈치 들고 고개 젖혀 꿀꺽꿀꺽 → "푸핫" ──────────────────────────────
# 병 입구가 입에 닿고 병이 위로 기울도록 정운동학으로 맞춘 값 (병 표시 회전 x60, 손목 거의 0)
DR = {"30_lift": {"RightArm": [-89.1, 10.7, 30.0], "RightForeArm": [-52.8, 0, 0], "RightHand": [-29.4, -2.3, 0]}, "30_drink": {"RightArm": [-99.8, 30.0, 30.3], "RightForeArm": [-49.2, 0, 0], "RightHand": [-30.0, -7.9, 0]}, "30_gulp_a": {"RightArm": [-94.4, 28.8, 37.1], "RightForeArm": [-49.8, 0, 0], "RightHand": [-30.0, -2.8, 0]}, "30_gulp_b": {"RightArm": [-101.2, 30.0, 30.0], "RightForeArm": [-49.1, 0, 0], "RightHand": [-30.0, -7.5, 0]}, "45_lift": {"RightArm": [-80.4, 10.7, 30.0], "RightForeArm": [-64.7, 0, 0], "RightHand": [-11.4, -2.1, 0]}, "45_drink": {"RightArm": [-95.6, 29.6, 30.0], "RightForeArm": [-55.5, 0, 0], "RightHand": [-17.7, -7.5, 0]}, "45_gulp_a": {"RightArm": [-91.4, 23.6, 30.0], "RightForeArm": [-58.4, 0, 0], "RightHand": [-15.5, -5.4, 0]}, "45_gulp_b": {"RightArm": [-98.6, 30.0, 30.0], "RightForeArm": [-53.1, 0, 0], "RightHand": [-19.8, -7.1, 0]}, "60_lift": {"RightArm": [-72.4, 10.6, 30.0], "RightForeArm": [-76.5, 0, 0], "RightHand": [7.2, -2.1, 0]}, "60_drink": {"RightArm": [-87.0, 29.3, 30.0], "RightForeArm": [-68.4, 0, 0], "RightHand": [1.4, -7.1, 0]}, "60_gulp_a": {"RightArm": [-83.0, 23.4, 30.0], "RightForeArm": [-71.0, 0, 0], "RightHand": [3.4, -5.1, 0]}, "60_gulp_b": {"RightArm": [-89.8, 30.0, 30.0], "RightForeArm": [-66.3, 0, 0], "RightHand": [-0.6, -6.9, 0]}}
HIP = {'LeftArm': {'rot': [48.1, 58.7, 12.4]}, 'LeftForeArm': {'rot': [-73.5, 0, 0]}}
def ra(k): return {b: {'rot': v} for b, v in DR['60_' + k].items()}
def half(a, b, k): return {n: {'rot': [round((x + y) / 2, 2) for x, y in zip(DR['60_' + a][n], DR['60_' + b][n])]} for n in DR['60_' + a]}
# v2 (기준 통계로 고침): 예비동작 14% → 팔·아래팔·왼팔 모두 반대로 살짝 갔다가 감, 꿀꺽 흔들림 절반, 마지막에 한 번 더 젖혔다가 "푸핫"
motion('kt_drink', 1.55, [
    (0.00, P({'RightArm': {'rot': [-7.5, 0, 0]}, 'RightForeArm': {'rot': [-15, 0, 0]}, 'RightHand': {'rot': [0, 0, 0]},
              'LeftArm': {'rot': [-7.5, 0, 0]}, 'LeftForeArm': {'rot': [-15, 0, 0]},
              'UpBody': {'rot': [0, 0, 0]}, 'Head': {'rot': [0, 0, 0]}, 'Root': {'pos': [0, 0, 0]}}, EYES_OPEN, MOUTH_BASE)),
    # 예비동작: 살짝 숙이며 병을 뒤·아래로, 팔꿈치는 오히려 펴짐 / 왼팔은 앞으로 살짝 → 그다음 허리로
    (0.12, P({'RightArm': {'rot': [14, 0, 14]}, 'RightForeArm': {'rot': [-8, 0, 0]}, 'RightHand': {'rot': [0, 0, 0]},
              'LeftArm': {'rot': [-16, -6, 2]}, 'LeftForeArm': {'rot': [-6, 0, 0]},
              'UpBody': {'rot': [5, 3, 0]}, 'Head': {'rot': [7, 0, 0]}, 'Root': {'pos': [0, -0.35, 0]}})),
    # 병을 입으로 (팔꿈치 바깥), 왼손 허리
    (0.32, P(ra('lift'), HIP, {'UpBody': {'rot': [-2, 6, 0]}, 'Head': {'rot': [-8, -4, 3]}, 'Root': {'pos': [0, 0, 0]}})),
    # 고개 젖혀 마심 (눈 감음)
    (0.48, P(ra('drink'), {'UpBody': {'rot': [-9, 6, 0]}, 'Head': {'rot': [-27, -4, 5]}}, EYES_SHUT)),
    # 꿀꺽꿀꺽 — 흔들림은 v1 의 절반
    (0.62, P(half('drink', 'gulp_a', 0), {'Head': {'rot': [-25, -4, 5]}, 'Root': {'pos': [0, -0.08, 0]}})),
    (0.74, P(half('drink', 'gulp_b', 0), {'Head': {'rot': [-29, -4, 5]}, 'UpBody': {'rot': [-10, 6, 0]}, 'Root': {'pos': [0, 0, 0]}})),
    (0.86, P(half('drink', 'gulp_a', 0), {'Head': {'rot': [-25, -4, 5]}, 'Root': {'pos': [0, -0.08, 0]}})),
    # 마지막 한 모금: 한 번 더 젖힘 (아래로 내리는 동작의 예비동작)
    (0.99, P(ra('gulp_b'), {'Head': {'rot': [-33, -4, 5]}, 'UpBody': {'rot': [-12, 6, 0]}, 'Root': {'pos': [0, 0.1, 0]}})),
    # "푸핫": 병 내리며 고개 앞으로 (오버슛) · 입 벌림 · 눈은 만족스럽게 감은 채
    (1.12, P({'RightArm': {'rot': [-40, -6, 18]}, 'RightForeArm': {'rot': [-74, 0, 0]}, 'RightHand': {'rot': [0, 0, 0]},
              'UpBody': {'rot': [6, -2, 0]}, 'Head': {'rot': [9, 6, -4]}, 'Root': {'pos': [0, -0.4, 0]}}, MOUTH_OPEN)),
    (1.26, P({'UpBody': {'rot': [3, -2, 0]}, 'Head': {'rot': [4, 6, -6]}, 'Root': {'pos': [0, 0, 0]}}, EYES_OPEN)),
    (1.55, P({'RightArm': {'rot': [-30, -4, 12]}, 'RightForeArm': {'rot': [-60, 0, 0]}}, MOUTH_BASE)),
], lag={'Head': 0.06, 'RightForeArm': 0.04, 'RightHand': 0.05, 'LeftForeArm': 0.05}, blend_out=0.25, prop={'item': 'bbc:prop_p_drink', 'from': 0.05, 'to': 1.5}, kind='emote',
   allow=('오버슈트 많음',))   # 꿀꺽 되풀이 + 자세 멈출 때 Catmull-Rom 이 살짝 지나침 — 큰 동작이 7개뿐이라 비율이 큼, 느린 판으로 보고 둠

# ── 꿀꿀 저금통: 배 앞으로 끌어안고 살짝 앉음 → 머리 위로 번쩍(정점에서 잠깐 멈춤) → 체중 실어 내리찍기 → 반동 ──
# 손 위치는 뼈대 정운동학(tools 밖 kfk/ik2)으로 맞춘 값: 두 손이 저금통 양옆(간격 ≈7px)을 잡도록
#  예비 0.10 / 머리 위 0.28 / 정점 0.36 / 휘두름 0.41 / 닿음 0.45(서버 타격 9틱) / 오버슛 0.51 / 반동 0.66 / 일어남 0.82
LEGS_STAND = {'RightLeg': {'rot': [0, 0, 0]}, 'RightLowerLeg': {'rot': [0, 0, 0]}, 'LeftLeg': {'rot': [0, 0, 0]}, 'LeftLowerLeg': {'rot': [0, 0, 0]}}
def arms(a, wrist):
    d = {k: {'rot': v} for k, v in a.items()}
    d['RightHand'] = {'rot': [wrist, 0, 0]}; d['LeftHand'] = {'rot': [wrist, 0, 0]}
    return d
def legs(l): return {k: {'rot': v} for k, v in l.items()}
PG = {"ready_arms": {"RightArm": [-1.8, -4.4, -7.0], "RightForeArm": [-60.7, 0, 0], "LeftArm": [-1.9, 5.1, 6.4], "LeftForeArm": [-60.7, 0, 0]}, "ready_legs": {"RightLeg": [-26.3, 0, 0], "RightLowerLeg": [46.3, 0, 0], "LeftLeg": [-26.3, 0, 0], "LeftLowerLeg": [46.3, 0, 0]}, "over_arms": {"RightArm": [-142.0, 9.1, -20.7], "RightForeArm": [-30.0, 0, 0], "LeftArm": [-141.8, -12.0, 19.5], "LeftForeArm": [-30.0, 0, 0]}, "apex_arms": {"RightArm": [-151.4, 11.1, -22.1], "RightForeArm": [-30.0, 0, 0], "LeftArm": [-151.4, -11.6, 22.0], "LeftForeArm": [-30.0, 0, 0]}, "mid_arms": {"RightArm": [-114.3, 12.0, -14.0], "RightForeArm": [-20.0, 0, 0], "LeftArm": [-114.3, -12.0, 13.9], "LeftForeArm": [-20.0, 0, 0]}, "mid_legs": {"RightLeg": [-43.2, 0, 0], "RightLowerLeg": [55.0, 0, 0], "LeftLeg": [-19.1, 0, 0], "LeftLowerLeg": [54.5, 0, 0]}, "hit_arms": {"RightArm": [-60.1, -2.5, -3.2], "RightForeArm": [-0.6, 0, 0], "LeftArm": [-60.1, 2.2, 3.6], "LeftForeArm": [-0.6, 0, 0]}, "hit_legs": {"RightLeg": [-69.3, 0, 0], "RightLowerLeg": [76.8, 0, 0], "LeftLeg": [-22.0, 0, 0], "LeftLowerLeg": [78.5, 0, 0]}, "over2_arms": {"RightArm": [-63.5, -1.7, -2.0], "RightForeArm": [-1.4, 0, 0], "LeftArm": [-63.5, 1.5, 2.4], "LeftForeArm": [-1.5, 0, 0]}, "over2_legs": {"RightLeg": [-73.4, 0, 0], "RightLowerLeg": [82.0, 0, 0], "LeftLeg": [-24.2, 0, 0], "LeftLowerLeg": [83.7, 0, 0]}, "reb_arms": {"RightArm": [-54.6, -3.2, -4.6], "RightForeArm": [-0.5, 0, 0], "LeftArm": [-54.6, 3.0, 4.8], "LeftForeArm": [-0.5, 0, 0]}, "reb_legs": {"RightLeg": [-61.6, 0, 0], "RightLowerLeg": [66.4, 0, 0], "LeftLeg": [-17.4, 0, 0], "LeftLowerLeg": [68.3, 0, 0]}, "up_arms": {"RightArm": [-35.5, -3.0, -8.0], "RightForeArm": [-0.7, 0, 0], "LeftArm": [-35.6, 4.9, 6.6], "LeftForeArm": [-0.8, 0, 0]}, "up_legs": {"RightLeg": [-34.3, 0, 0], "RightLowerLeg": [40.5, 0, 0], "LeftLeg": [-17.1, 0, 0], "LeftLowerLeg": [43.5, 0, 0]}}
# v2 (기준 통계로 고침): 1초에 큰 동작 30번 → 다리는 가볍게 앉았다 한 번만 크게 런지(발 미끄럼 없이 오른발만 내딛음),
#  내리찍은 뒤 눌림 0.50 → 튀어오름 0.58 → 자리잡기 0.70 (오버슛), 일어나기를 1.10초까지 늘려 덜 급하게
PG2 = {"hug_arms": {"RightArm": [-8.1, -3.9, -8.0], "RightForeArm": [-36.0, 0, 0], "LeftArm": [-8.1, 4.0, 8.0], "LeftForeArm": [-36.0, 0, 0]}, "hug_legs": {"RightLeg": [-14.1, 0, 0], "RightLowerLeg": [24.9, 0, 0], "LeftLeg": [-14.1, 0, 0], "LeftLowerLeg": [24.9, 0, 0]}, "hit_arms": {"RightArm": [-50.6, -3.4, -4.3], "RightForeArm": [-12.4, 0, 0], "LeftArm": [-50.5, 3.3, 4.4], "LeftForeArm": [-12.4, 0, 0]}, "hit_legs": {"RightLeg": [-56.1, 0, 0], "RightLowerLeg": [68.1, 0, 0], "LeftLeg": [-32.3, 0, 0], "LeftLowerLeg": [73.0, 0, 0]}, "squash_arms": {"RightArm": [-55.5, -3.3, -3.4], "RightForeArm": [-1.5, 0, 0], "LeftArm": [-55.4, 3.0, 3.7], "LeftForeArm": [-1.7, 0, 0]}, "squash_legs": {"RightLeg": [-59.3, 0, 0], "RightLowerLeg": [73.4, 0, 0], "LeftLeg": [-34.2, 0, 0], "LeftLowerLeg": [77.6, 0, 0]}, "rebound_arms": {"RightArm": [-44.0, -2.7, -3.1], "RightForeArm": [-20.0, 0, 0], "LeftArm": [-44.0, 2.6, 3.2], "LeftForeArm": [-20.0, 0, 0]}, "rebound_legs": {"RightLeg": [-49.9, 0, 0], "RightLowerLeg": [58.3, 0, 0], "LeftLeg": [-28.0, 0, 0], "LeftLowerLeg": [64.2, 0, 0]}, "settle_arms": {"RightArm": [-43.1, -2.5, -4.4], "RightForeArm": [-20.0, 0, 0], "LeftArm": [-43.1, 3.5, 3.0], "LeftForeArm": [-20.0, 0, 0]}, "settle_legs": {"RightLeg": [-53.6, 0, 0], "RightLowerLeg": [63.9, 0, 0], "LeftLeg": [-30.8, 0, 0], "LeftLowerLeg": [69.5, 0, 0]}, "recover_arms": {"RightArm": [-13.0, -3.8, -7.9], "RightForeArm": [-30.9, 0, 0], "LeftArm": [-13.0, 3.6, 8.0], "LeftForeArm": [-30.9, 0, 0]}, "recover_legs": {"RightLeg": [-41.4, 0, 0], "RightLowerLeg": [61.2, 0, 0], "LeftLeg": [-17.7, 0, 0], "LeftLowerLeg": [40.6, 0, 0]}, "mid_legs": {"RightLeg": [-48.8, 0, 0], "RightLowerLeg": [63.7, 0, 0], "LeftLeg": [-22.1, 0, 0], "LeftLowerLeg": [48.5, 0, 0]}}
ARMS_IDLE = {'RightArm': [-7.5, 0, 0], 'RightForeArm': [-15, 0, 0], 'LeftArm': [-7.5, 0, 0], 'LeftForeArm': [-15, 0, 0]}
motion('kt_piggy', 1.10, [
    (0.00, P(arms(ARMS_IDLE, 0), {'UpBody': {'rot': [0, 0, 0]}, 'Head': {'rot': [0, 0, 0]}, 'Root': {'pos': [0, 0, 0]}}, LEGS_STAND, EYES_OPEN, MOUTH_BASE)),
    # 예비: 배 앞으로 끌어안고 가볍게 앉음 (v1 보다 얕게)
    (0.10, P(arms(PG2['hug_arms'], 45), legs(PG2['hug_legs']), {'UpBody': {'rot': [8, 0, 0]}, 'Head': {'rot': [6, 0, 0]}, 'Root': {'pos': [0, -0.35, 0]}})),
    # 머리 위로 번쩍 → 정점에서 잠깐 멈춤
    (0.28, P(arms(PG['over_arms'], 70), LEGS_STAND, {'UpBody': {'rot': [-8, 0, 0]}, 'Head': {'rot': [-14, 0, 0]}, 'Root': {'pos': [0, 0.5, 0]}}, MOUTH_OPEN)),
    (0.36, P(arms(PG['apex_arms'], 80), {'UpBody': {'rot': [-12, 0, 0]}, 'Head': {'rot': [-16, 0, 0]}, 'Root': {'pos': [0, 0.7, 0]}})),
    # 휘두르며 오른발 내딛음
    (0.41, P(arms(PG['mid_arms'], 50), legs(PG2['mid_legs']), {'UpBody': {'rot': [18, 0, 0]}, 'Head': {'rot': [4, 0, 0]}, 'Root': {'pos': [0, -1.4, -0.6]}}, EYES_SHUT)),
    # 닿음 (서버 타격 9틱 = 0.45) → 눌림 → 튀어오름 → 자리잡기
    (0.45, P(arms(PG2['hit_arms'], 15), legs(PG2['hit_legs']), {'UpBody': {'rot': [40, 0, 0]}, 'Head': {'rot': [12, 0, 0]}, 'Root': {'pos': [0, -3.2, -1.4]}})),
    (0.50, P(arms(PG2['squash_arms'], 10), legs(PG2['squash_legs']), {'UpBody': {'rot': [44, 0, 0]}, 'Head': {'rot': [16, 0, 0]}, 'Root': {'pos': [0, -3.6, -1.5]}})),
    (0.58, P(arms(PG2['rebound_arms'], 20), legs(PG2['rebound_legs']), {'UpBody': {'rot': [30, 0, 0]}, 'Head': {'rot': [-2, -4, 2]}, 'Root': {'pos': [0, -2.5, -1.3]}}, EYES_OPEN)),
    (0.70, P(arms(PG2['settle_arms'], 15), legs(PG2['settle_legs']), {'UpBody': {'rot': [34, 0, 0]}, 'Head': {'rot': [4, -6, 4]}, 'Root': {'pos': [0, -2.9, -1.3]}})),
    # 일어나며 오른발 거둠
    (0.90, P(arms(PG2['recover_arms'], 30), legs(PG2['recover_legs']), {'UpBody': {'rot': [8, 0, 0]}, 'Head': {'rot': [-4, -10, 6]}, 'Root': {'pos': [0, -1.0, -0.6]}})),
    (1.10, P(arms(ARMS_IDLE, 0), LEGS_STAND, {'UpBody': {'rot': [0, 0, 0]}, 'Head': {'rot': [0, -6, 3]}, 'Root': {'pos': [0, 0, 0]}}, MOUTH_BASE)),
], lag={'Head': 0.04, 'RightForeArm': 0.03, 'LeftForeArm': 0.03, 'RightHand': 0.04, 'LeftHand': 0.04},   # 다리는 시차 없음 (발 붙임)
   blend_in=0.06, blend_out=0.25, prop={'item': 'bbc:prop_piggy_bank', 'from': 0.0, 'to': 1.03},
   outfit={'spec': 'kotone:hat=1', 'from': 0.04, 'to': 1.05}, kind='combat',   # 알바 모자가 뿅 (돈 = 알바)
   allow=('바쁨',                    # 온몸 내리찍기 — 피격 수준(초당 24)까지는 둠
          '소품이 머리를 뚫음 0.2'))    # 머리 큰 체형이라 번쩍 든 저금통이 정수리에 얹힘 (게임에서 보고 둠)
