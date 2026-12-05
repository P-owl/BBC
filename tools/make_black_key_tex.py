"""흑건 3D 모델 텍스처 (64x64, 16x16 구역 8개) → assets/bbc/textures/entity/black_key.png
구역 = 단색 + 약한 결. 상자 UV 가 어디에 걸려도 같은 재질로 보이게 (client/BlackKey.java 의 구역 번호와 같음)
0 S 칼몸 강철 · 1 E 날 (밝음) · 2 R 가운데 능선 (밝음) · 3 C 붉은 칠 · 4 K 새김 (검붉음) · 5 D 검은 칼몸 · 6 F 붉은 날 (타락) · 7 P 짙은 붉은 끝막이
"""
import os, random
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), '..', 'city-ability', 'src', 'main', 'resources', 'assets', 'bbc', 'textures', 'entity', 'black_key.png')
REG = [  # (색, 결 세기, 결 방향 'v' 세로줄 / 'n' 점)
    ((172, 182, 194), 10, 'v'),
    ((236, 241, 247), 4, 'v'),
    ((222, 230, 238), 6, 'v'),
    ((184, 22, 38), 12, 'n'),
    ((42, 6, 10), 4, 'n'),
    ((30, 24, 30), 6, 'v'),
    ((150, 16, 34), 8, 'v'),
    ((128, 14, 28), 8, 'n'),
]

def main():
    rnd = random.Random(7)
    im = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
    px = im.load()
    for i, (c, amp, mode) in enumerate(REG):
        ox, oy = (i % 4) * 16, (i // 4) * 16
        cols = [rnd.uniform(-1, 1) for _ in range(16)]
        for y in range(16):
            for x in range(16):
                n = cols[x] if mode == 'v' else rnd.uniform(-1, 1)
                k = n * amp
                px[ox + x, oy + y] = tuple(max(0, min(255, int(v + k))) for v in c) + (255,)
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    im.save(OUT)
    print('saved', OUT)

if __name__ == '__main__':
    main()
