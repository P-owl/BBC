"""모션 소품 아이템 텍스처 · 모델 (꿀꿀 저금통, P드링크) — 큰 덩어리 몇 개 + 텍스처로 디테일"""
import json, os
from PIL import Image
R = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'bbc')
def hexc(h): h = h.lstrip('#'); return tuple(int(h[i:i+2], 16) for i in (0, 2, 4)) + (255,)

# ── 저금통 텍스처 16x16 ──
im = Image.new('RGBA', (16, 16), (0, 0, 0, 0)); px = im.load()
pink, light, dark, snout, nost, ear, black = map(hexc, ['#F4A3BD', '#FBC6D6', '#D97C9A', '#E8809F', '#8A3A55', '#EE92B1', '#3B2630'])
for x in range(16):
    for y in range(6): px[x, y] = light if y == 0 else dark if y == 5 else pink          # 몸통 옆 · 위 (0~8) / 앞 (8~16)
px[9, 1] = black; px[14, 1] = black; px[9, 2] = black; px[14, 2] = black                   # 앞 얼굴 눈
px[8, 3] = (255, 150, 170, 255); px[15, 3] = (255, 150, 170, 255)                           # 볼터치
for x in range(4):
    for y in range(6, 9): px[x, y] = snout
px[1, 7] = nost; px[2, 7] = nost                                                           # 콧구멍
for x in range(4, 6):
    for y in range(6, 8): px[x, y] = ear
for x in range(6, 8):
    for y in range(6, 8): px[x, y] = black                                                 # 동전 구멍 · 발굽
for x in range(8, 10):
    for y in range(6, 8): px[x, y] = dark                                                  # 다리
for x in range(10, 16):                                                                    # 반짝이는 동전 (위에 살짝)
    for y in range(6, 8): px[x, y] = hexc('#FFD34E') if (x + y) % 3 else hexc('#FFF2B0')
os.makedirs(os.path.join(R, 'textures', 'item'), exist_ok=True)
im.save(os.path.join(R, 'textures', 'item', 'prop_piggy_bank.png'))

def face(uv, tex='#t'): return {'uv': uv, 'texture': tex}
def el(fr, to, uvs):
    return {'from': fr, 'to': to, 'faces': {k: face(v) for k, v in uvs.items()}}
SIDE = [0, 0, 8, 6]
piggy = {
    'texture_size': [16, 16],
    'textures': {'t': 'bbc:item/prop_piggy_bank', 'particle': 'bbc:item/prop_piggy_bank'},
    'elements': [
        el([4, 3, 3], [12, 9, 13], {'north': [8, 0, 16, 6], 'south': SIDE, 'east': SIDE, 'west': SIDE, 'up': SIDE, 'down': [0, 5, 8, 6]}),
        el([6, 4, 1.5], [10, 7, 3], {'north': [0, 6, 4, 9], 'east': [0, 6, 1, 9], 'west': [3, 6, 4, 9], 'up': [0, 6, 4, 7], 'down': [0, 8, 4, 9]}),
        el([4.5, 9, 4.5], [6.5, 10.5, 6], {'north': [4, 6, 6, 8], 'south': [4, 6, 6, 8], 'east': [4, 6, 5, 8], 'west': [4, 6, 5, 8], 'up': [4, 6, 6, 7]}),
        el([9.5, 9, 4.5], [11.5, 10.5, 6], {'north': [4, 6, 6, 8], 'south': [4, 6, 6, 8], 'east': [4, 6, 5, 8], 'west': [4, 6, 5, 8], 'up': [4, 6, 6, 7]}),
        el([7, 9, 6.5], [9, 9.2, 10.5], {'up': [6, 6, 8, 8]}),                                       # 동전 구멍
        el([7.25, 9.2, 8], [8.75, 10.6, 8.4], {'north': [10, 6, 12, 8], 'south': [10, 6, 12, 8], 'east': [10, 6, 11, 8], 'west': [10, 6, 11, 8], 'up': [10, 6, 12, 7]}),  # 들어가는 동전
        el([5, 1, 4], [6.5, 3, 5.5], {'north': [8, 6, 10, 8], 'south': [8, 6, 10, 8], 'east': [8, 6, 10, 8], 'west': [8, 6, 10, 8], 'down': [6, 6, 8, 8]}),
        el([9.5, 1, 4], [11, 3, 5.5], {'north': [8, 6, 10, 8], 'south': [8, 6, 10, 8], 'east': [8, 6, 10, 8], 'west': [8, 6, 10, 8], 'down': [6, 6, 8, 8]}),
        el([5, 1, 10.5], [6.5, 3, 12], {'north': [8, 6, 10, 8], 'south': [8, 6, 10, 8], 'east': [8, 6, 10, 8], 'west': [8, 6, 10, 8], 'down': [6, 6, 8, 8]}),
        el([9.5, 1, 10.5], [11, 3, 12], {'north': [8, 6, 10, 8], 'south': [8, 6, 10, 8], 'east': [8, 6, 10, 8], 'west': [8, 6, 10, 8], 'down': [6, 6, 8, 8]}),
        el([7.5, 6.5, 13], [8.5, 7.5, 14], {'south': [4, 6, 5, 7], 'east': [4, 6, 5, 7], 'west': [4, 6, 5, 7], 'up': [4, 6, 5, 7]}),
    ],
    'display': {
        'thirdperson_righthand': {'rotation': [0, 180, 0], 'translation': [0, 3, 2], 'scale': [1.0, 1.0, 1.0]},
        'thirdperson_lefthand': {'rotation': [0, 180, 0], 'translation': [0, 3, 2], 'scale': [1.0, 1.0, 1.0]},
        'firstperson_righthand': {'rotation': [0, 200, 0], 'translation': [1, 4, 0], 'scale': [0.7, 0.7, 0.7]},
        'firstperson_lefthand': {'rotation': [0, 160, 0], 'translation': [1, 4, 0], 'scale': [0.7, 0.7, 0.7]},
        'gui': {'rotation': [25, 225, 0], 'translation': [0, 1, 0], 'scale': [0.9, 0.9, 0.9]},
        'ground': {'translation': [0, 2, 0], 'scale': [0.6, 0.6, 0.6]},
        'fixed': {'rotation': [0, 180, 0], 'scale': [0.9, 0.9, 0.9]},
    },
}
json.dump(piggy, open(os.path.join(R, 'models', 'item', 'prop_piggy_bank.json'), 'w'), indent=1)

# ── P드링크 텍스처 ──
im = Image.new('RGBA', (16, 16), (0, 0, 0, 0)); px = im.load()
glass, liquid, label, red, cap, white = map(hexc, ['#D5F2F8', '#FFC93C', '#FFFFFF', '#E8414F', '#FF7A2E', '#FFFFFF'])
for x in range(4):
    for y in range(8):
        px[x, y] = glass if y < 2 else label if y in (3, 4) else liquid
    px[x, 2] = liquid
px[1, 3] = red; px[2, 3] = red; px[1, 4] = red                                             # 라벨 'P'
for x in range(4, 6):
    for y in range(0, 2): px[x, y] = cap
    for y in range(2, 4): px[x, y] = glass
for x in range(6, 8):
    for y in range(0, 2): px[x, y] = hexc('#FFA060')
im.save(os.path.join(R, 'textures', 'item', 'prop_p_drink.png'))
BODY = [0, 0, 4, 8]
drink = {
    'texture_size': [16, 16],
    'textures': {'t': 'bbc:item/prop_p_drink', 'particle': 'bbc:item/prop_p_drink'},
    'elements': [
        el([6.5, 0, 6.5], [9.5, 8, 9.5], {k: BODY for k in ('north', 'south', 'east', 'west')} | {'down': [0, 7, 3, 8]}),
        el([7.25, 8, 7.25], [8.75, 9.5, 8.75], {k: [4, 2, 6, 4] for k in ('north', 'south', 'east', 'west')}),
        el([7, 9.5, 7], [9, 10.75, 9], {k: [4, 0, 6, 2] for k in ('north', 'south', 'east', 'west')} | {'up': [6, 0, 8, 2]}),
    ],
    'display': {
        'thirdperson_righthand': {'rotation': [0, 0, 0], 'translation': [0, 2.5, 0.5], 'scale': [0.75, 0.75, 0.75]},
        'thirdperson_lefthand': {'rotation': [0, 0, 0], 'translation': [0, 2.5, 0.5], 'scale': [0.75, 0.75, 0.75]},
        'firstperson_righthand': {'rotation': [0, -20, 0], 'translation': [1, 3, 0], 'scale': [0.6, 0.6, 0.6]},
        'firstperson_lefthand': {'rotation': [0, 20, 0], 'translation': [1, 3, 0], 'scale': [0.6, 0.6, 0.6]},
        'gui': {'rotation': [20, 30, 0], 'translation': [0, 1, 0], 'scale': [1.2, 1.2, 1.2]},
        'ground': {'translation': [0, 2, 0], 'scale': [0.6, 0.6, 0.6]},
    },
}
json.dump(drink, open(os.path.join(R, 'models', 'item', 'prop_p_drink.json'), 'w'), indent=1)
print('props ok')
