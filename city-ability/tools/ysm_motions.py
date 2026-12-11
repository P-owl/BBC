"""코토네(YSM) 전용 모션 생성기 — assets/bbc/ysm_motions/*.json

받은 YSM 모델 애니메이션에서 가져온 원리 (데이터는 옮기지 않고 구조만):
 1. 필요한 뼈만 키를 넣음. 나머지(머리카락·치마 물리, 모델 대기 흔들림)는 모델이 그대로 돌림
 2. 큰 동작 앞에는 반대 방향 예비동작 0.08~0.2초, 끝에는 살짝 지나쳤다가(오버슛) 0.1~0.2초에 자리잡기
 3. 몸통이 먼저, 팔·머리는 0.04~0.12초 늦게 (따라오는 움직임) — 뼈마다 lag
 4. 빠른 구간은 0.04~0.08초 간격 키, 버티는 자세는 길게 (포즈 → 포즈)
 5. 보간은 Catmull-Rom (모델 이모트 대부분), 끊어 치는 순간만 키를 촘촘히
 6. 비대칭 · 고개 기울기 · 무게 한쪽 다리 — 정면 대칭 자세 피함
값: Bedrock 약속 (회전 도: 팔 x 음수 = 앞으로 듦, 오른팔 z 양수 = 바깥 / 왼팔 z 음수 = 바깥, 아래팔 x 음수 = 굽힘) · 위치 픽셀
표정: 표정 뼈를 위치 z +0.25 로 앞에 꺼내면 보이고, 기본 입(Mouth5)은 z -0.275 로 숨김 (모델 이모트가 쓰는 방식)
"""
import json, os, sys

OUT = os.environ.get('BBC_YSM_OUT') or os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'bbc', 'ysm_motions')
DEV = os.environ.get('BBC_YSM_DEV') == '1'   # 확인용: 5배 느린 판(_s) + 키마다 멈춘 판(_k번호)

def motion(name, length, keys, lag=None, blend_in=0.08, blend_out=0.18, hold=False, prop=None, linear=(), _dev=True):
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
        bones.setdefault(b, {})[c] = out
        if b in linear: bones[b]['lerp'] = 'linear'
    m = {'length': length, 'blend_in': blend_in, 'blend_out': blend_out, 'hold': hold, 'bones': bones}
    if prop: m['prop'] = prop
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, name + '.json'), 'w', encoding='utf-8') as f:
        json.dump(m, f, ensure_ascii=False, indent=1)
    print(name, length, 'bones', len(bones))

# 표정 조각
EYES_SHUT = {'RightEyelid': {'pos': [0, 0, 0.25]}, 'LeftEyelid': {'pos': [0, 0, 0.25]}}
EYES_OPEN = {'RightEyelid': {'pos': [0, 0, 0]}, 'LeftEyelid': {'pos': [0, 0, 0]}}
MOUTH_OPEN = {'Mouth13': {'pos': [0, 0, 0.25]}, 'Mouth5': {'pos': [0, 0, -0.275]}}
MOUTH_BASE = {'Mouth13': {'pos': [0, 0, 0]}, 'Mouth5': {'pos': [0, 0, 0]}}

def P(*parts):
    out = {}
    for p in parts:
        for k, v in p.items(): out.setdefault(k, {}).update(v)
    return out

# ── P드링크: 허리에 손 올리고 병을 들어 꿀꺽꿀꺽 → "푸핫" ──────────────────────────────
motion('kt_drink', 1.55, [
    (0.00, P({'RightArm': {'rot': [0, 0, 0]}, 'RightForeArm': {'rot': [0, 0, 0]}, 'RightHand': {'rot': [0, 0, 0]},
              'LeftArm': {'rot': [0, 0, 0]}, 'LeftForeArm': {'rot': [0, 0, 0]},
              'UpBody': {'rot': [0, 0, 0]}, 'Head': {'rot': [0, 0, 0]}, 'Root': {'pos': [0, 0, 0]}}, EYES_OPEN, MOUTH_BASE)),
    # 예비동작: 살짝 숙이며 병을 아래로 당김
    (0.12, P({'RightArm': {'rot': [12, 0, 6]}, 'RightForeArm': {'rot': [-20, 0, 0]}, 'UpBody': {'rot': [4, 3, 0]}, 'Head': {'rot': [6, 0, 0]},
              'LeftArm': {'rot': [6, 0, -18]}, 'LeftForeArm': {'rot': [-40, 0, 0]}, 'Root': {'pos': [0, -0.3, 0]}})),
    # 병을 얼굴 앞으로 (왼손은 허리)
    (0.34, P({'RightArm': {'rot': [-72, -18, 10]}, 'RightForeArm': {'rot': [-108, 0, 0]}, 'RightHand': {'rot': [12, 0, 0]},
              'LeftArm': {'rot': [14, 10, -32]}, 'LeftForeArm': {'rot': [-78, 0, 0]},
              'UpBody': {'rot': [-2, 6, 0]}, 'Head': {'rot': [-4, -4, 3]}, 'Root': {'pos': [0, 0, 0]}})),
    # 고개 젖히고 기울여 마심 (눈 감음)
    (0.50, P({'RightArm': {'rot': [-128, -12, 14]}, 'RightForeArm': {'rot': [-92, 0, 0]}, 'RightHand': {'rot': [-18, 0, 0]},
              'UpBody': {'rot': [-9, 6, 0]}, 'Head': {'rot': [-30, -4, 5]}}, EYES_SHUT)),
    # 꿀꺽 (고개 · 병 함께 작게)
    (0.64, P({'Head': {'rot': [-24, -4, 5]}, 'RightArm': {'rot': [-122, -12, 14]}})),
    (0.76, P({'Head': {'rot': [-31, -4, 5]}, 'RightArm': {'rot': [-130, -12, 14]}})),
    (0.90, P({'Head': {'rot': [-25, -4, 5]}, 'RightArm': {'rot': [-123, -12, 14]}})),
    (1.00, P({'Head': {'rot': [-30, -4, 5]}, 'RightArm': {'rot': [-129, -12, 14]}})),
    # "푸핫": 병 내리며 고개 앞으로 (오버슛) · 입 벌림 · 눈 뜸
    (1.14, P({'RightArm': {'rot': [-38, -6, 16]}, 'RightForeArm': {'rot': [-74, 0, 0]}, 'RightHand': {'rot': [6, 0, 0]},
              'UpBody': {'rot': [6, -2, 0]}, 'Head': {'rot': [9, 6, -4]}, 'Root': {'pos': [0, -0.4, 0]}}, EYES_OPEN, MOUTH_OPEN)),
    (1.26, P({'UpBody': {'rot': [3, -2, 0]}, 'Head': {'rot': [4, 6, -6]}, 'Root': {'pos': [0, 0, 0]}})),
    (1.55, P({'RightArm': {'rot': [-30, -4, 10]}, 'RightForeArm': {'rot': [-60, 0, 0]}}, MOUTH_BASE)),
], lag={'Head': 0.06, 'RightForeArm': 0.04, 'RightHand': 0.06, 'LeftForeArm': 0.05}, blend_out=0.25, prop={'item': 'bbc:prop_p_drink', 'from': 0.05, 'to': 1.5})

# ── 꿀꿀 저금통: 움츠렸다가 머리 위로 번쩍 → 체중 실어 내리찍기 ──────────────────────
LEGS_STAND = {'RightLeg': {'rot': [0, 0, 0]}, 'RightLowerLeg': {'rot': [0, 0, 0]}, 'LeftLeg': {'rot': [0, 0, 0]}, 'LeftLowerLeg': {'rot': [0, 0, 0]}}
motion('kt_piggy', 1.05, [
    (0.00, P({'RightArm': {'rot': [0, 0, 0]}, 'RightForeArm': {'rot': [0, 0, 0]}, 'LeftArm': {'rot': [0, 0, 0]}, 'LeftForeArm': {'rot': [0, 0, 0]},
              'UpBody': {'rot': [0, 0, 0]}, 'Head': {'rot': [0, 0, 0]}, 'Root': {'pos': [0, 0, 0]}}, LEGS_STAND, EYES_OPEN, MOUTH_BASE)),
    # 예비동작: 무릎 굽히며 저금통을 몸 앞 아래로 모음
    (0.12, P({'RightArm': {'rot': [-28, -24, 6]}, 'RightForeArm': {'rot': [-30, 0, 0]}, 'LeftArm': {'rot': [-30, 26, -6]}, 'LeftForeArm': {'rot': [-34, 0, 0]},
              'UpBody': {'rot': [12, 0, 0]}, 'Head': {'rot': [6, 0, 0]}, 'Root': {'pos': [0, -1.1, 0]},
              'RightLeg': {'rot': [-14, 0, 2]}, 'RightLowerLeg': {'rot': [26, 0, 0]}, 'LeftLeg': {'rot': [-12, 0, -2]}, 'LeftLowerLeg': {'rot': [24, 0, 0]}})),
    # 머리 위로 번쩍 (허리 뒤로 젖힘, 발끝 들림)
    (0.30, P({'RightArm': {'rot': [-168, -10, 8]}, 'RightForeArm': {'rot': [-26, 0, 0]}, 'LeftArm': {'rot': [-166, 12, -8]}, 'LeftForeArm': {'rot': [-30, 0, 0]},
              'UpBody': {'rot': [-16, 0, 0]}, 'Head': {'rot': [-12, 0, 0]}, 'Root': {'pos': [0, 0.7, 0]}}, LEGS_STAND, MOUTH_OPEN)),
    (0.37, P({'RightArm': {'rot': [-174, -10, 8]}, 'LeftArm': {'rot': [-172, 12, -8]}, 'UpBody': {'rot': [-19, 0, 0]}})),
    # 내리찍기: 상체 접고 오른발 앞으로, 무게 실어 주저앉음 (눈 질끈)
    (0.46, P({'RightArm': {'rot': [-38, -18, 6]}, 'RightForeArm': {'rot': [-6, 0, 0]}, 'LeftArm': {'rot': [-40, 20, -6]}, 'LeftForeArm': {'rot': [-10, 0, 0]},
              'UpBody': {'rot': [30, 0, 0]}, 'Head': {'rot': [14, 0, 0]}, 'Root': {'pos': [0, -2.2, 0]},
              'RightLeg': {'rot': [-46, 0, 4]}, 'RightLowerLeg': {'rot': [40, 0, 0]}, 'LeftLeg': {'rot': [16, 0, -4]}, 'LeftLowerLeg': {'rot': [38, 0, 0]}}, EYES_SHUT)),
    # 오버슛
    (0.53, P({'RightArm': {'rot': [-28, -18, 6]}, 'LeftArm': {'rot': [-30, 20, -6]}, 'UpBody': {'rot': [34, 0, 0]}, 'Root': {'pos': [0, -2.5, 0]}})),
    # 반동 · 자리잡기 (눈 뜨고 '어때!')
    (0.72, P({'RightArm': {'rot': [-46, -14, 8]}, 'RightForeArm': {'rot': [-20, 0, 0]}, 'LeftArm': {'rot': [-44, 16, -8]}, 'LeftForeArm': {'rot': [-22, 0, 0]},
              'UpBody': {'rot': [14, 0, 0]}, 'Head': {'rot': [2, -8, 4]}, 'Root': {'pos': [0, -1.1, 0]},
              'RightLeg': {'rot': [-26, 0, 4]}, 'RightLowerLeg': {'rot': [22, 0, 0]}, 'LeftLeg': {'rot': [8, 0, -4]}, 'LeftLowerLeg': {'rot': [20, 0, 0]}}, EYES_OPEN)),
    (1.05, P({'RightArm': {'rot': [-30, -8, 6]}, 'RightForeArm': {'rot': [-24, 0, 0]}, 'LeftArm': {'rot': [-20, 8, -6]}, 'LeftForeArm': {'rot': [-20, 0, 0]},
              'UpBody': {'rot': [4, 0, 0]}, 'Head': {'rot': [0, -6, 3]}, 'Root': {'pos': [0, 0, 0]}}, LEGS_STAND, MOUTH_BASE)),
], lag={'Head': 0.05, 'RightForeArm': 0.04, 'LeftForeArm': 0.05, 'RightLowerLeg': 0.03, 'LeftLowerLeg': 0.03}, blend_in=0.06, blend_out=0.25,
   prop={'item': 'bbc:prop_piggy_bank', 'from': 0.0, 'to': 1.0})
