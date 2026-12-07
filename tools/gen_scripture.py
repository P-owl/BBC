"""'제7성전' (흑건 사수 각성 무기) 3D 모델 + 텍스처 — 받은 각성 스프라이트 · 설정 그림의 원리만 따라 새로 짠 모양:
팔뚝 아래에 붙여 드는 크고 각진 중화기 (강철 몸통 + 나무 덧판, 앞 깃 · 포구, 아래로 말뚝 · D자 손잡이, 뒤 개머리 블록).
단위 1 = 1 픽셀 (1/16 칸), 텍스처 128x64. 모델 좌표: 원점 = 주먹, +y = 포구 쪽, -z = 팔 쪽, +z = 아래.
만드는 것: client/ScriptureModel.java · textures/entity/scripture.png · 미리보기 (인자로 경로를 주면)
"""
import os, sys, random
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
JAVA = os.path.join(HERE, '..', 'city-ability', 'src', 'main', 'java', 'bbc', 'client', 'ScriptureModel.java')
PNG = os.path.join(HERE, '..', 'city-ability', 'src', 'main', 'resources', 'assets', 'bbc', 'textures', 'entity', 'scripture.png')
TW, TH = 128, 64

# 참고: 받은 각성 스프라이트 · 무기 설정 그림에서 원리만 — 몸통만 한 크고 각진 중화기를 팔뚝 아래에 붙여 듦,
#   짙은 강철 몸통 위아래로 나무 덧판, 앞 깃 · 굵은 포구 · 아래로 말뚝, 아래에 D자 손잡이 · 뒤 개머리 블록, 옆면 흰 십자 새김. 모양 · 비율은 새로.
# 모델 좌표 (원점 = 주먹): +y = 포구 쪽 (팔 아래 = 주먹 너머), -z = 팔 쪽 (팔을 앞으로 내밀면 위), +z = 아래 (말뚝 · 손잡이)
# (이름, 재질, x0, y0, z0, sx, sy, sz) — UV 는 자동으로 깜
PARTS = [
    ('core', 'steel', -2.5, -6, 3, 5, 16, 6),
    ('deck', 'wood', -2, -5, 2, 4, 14, 1),
    ('sideL', 'wood', -3.5, -5, 3, 1, 14, 4),
    ('sideR', 'wood', 2.5, -5, 3, 1, 14, 4),
    ('stock', 'dark', -3, -9, 2.5, 6, 3, 7),
    ('collar', 'hi', -3, 10, 2.5, 6, 2, 7),
    ('nozzle', 'steel', -1.5, 12, 4.5, 3, 5, 3),
    ('ring', 'dark', -2, 17, 4, 4, 1, 4),
    ('pile', 'silver', -1, 8, 9, 2, 9, 2),
    ('pileTip', 'silver', -0.5, 17, 9.5, 1, 2, 1),
    ('postA', 'dark', -1, 0, 9, 2, 1.5, 3),
    ('postB', 'dark', -1, 5, 9, 2, 1.5, 3),
    ('grip', 'wood', -1, 0, 12, 2, 6.5, 1),
] + [('tooth%d' % k, 'dark', -2, -5 + 2.5 * k, 9, 4, 1, 1.5) for k in range(2)]

import math
def _pack():
    out, x, y, row = [], 0, 0, 0
    for p in PARTS:
        sx, sy, sz = (math.ceil(v) for v in p[5:8])
        w, h = 2 * (sx + sz), sz + sy
        if x + w > TW: x, y, row = 0, y + row, 0
        out.append((p[0], p[1], x, y) + tuple(p[2:]))
        x += w; row = max(row, h)
    assert y + row <= TH, 'texture too small'
    return out
TW, TH = 128, 64
BOXES = None

def faces(u, v, sx, sy, sz):
    return {'up': (u + sz, v, sx, sz), 'down': (u + sz + sx, v, sx, sz),
            'west': (u, v + sz, sz, sy), 'north': (u + sz, v + sz, sx, sy),
            'east': (u + sz + sx, v + sz, sz, sy), 'south': (u + 2 * sz + sx, v + sz, sx, sy)}

COL = {'steel': ((58, 60, 66), (86, 90, 98), (40, 42, 48)), 'hi': ((96, 100, 108), (130, 134, 142), (70, 74, 80)),
       'dark': ((34, 35, 40), (58, 60, 66), (24, 25, 28)), 'wood': ((96, 50, 34), (124, 70, 48), (70, 36, 24)),
       'silver': ((176, 182, 192), (226, 230, 236), (140, 146, 156))}
WHITE = (222, 224, 228)

def texture():
    im = Image.new('RGBA', (TW, TH), (0, 0, 0, 0))
    px = im.load()
    rnd = random.Random(7)
    def put(x, y, c):
        if 0 <= x < TW and 0 <= y < TH: px[int(x), int(y)] = tuple(c) + (255,)
    for name, mat, u, v, x0, y0, z0, sx, sy, sz in BOXES:
        sx, sy, sz = (math.ceil(q) for q in (sx, sy, sz))
        base, hi, lo = COL[mat]
        for f, (fu, fv, w, h) in faces(u, v, sx, sy, sz).items():
            for j in range(h):
                for i in range(w):
                    edge = i == 0 or j == 0 or i == w - 1 or j == h - 1
                    c = hi if edge and mat != 'wood' else base
                    if mat == 'wood':   # 나뭇결 (길이 방향 줄)
                        c = lo if (i * 7 + (j // 5) * 3) % 5 == 0 else base
                        if edge: c = lo
                    if name == 'core' and f in ('west', 'east'):
                        cx, cy = w // 2, 4   # 흰 십자 새김 (옆면)
                        if i == cx and 2 <= j <= 7: c = WHITE
                        if j == 4 and cx - 1 <= i <= cx + 1: c = WHITE
                        if j in (h - 3,) : c = lo
                    if name == 'collar' and j == h // 2: c = lo
                    if mat in ('steel', 'dark', 'hi') and c == base and rnd.random() < 0.07: c = lo
                    put(fu + i, fv + j, c)
    return im

def preview(path):
    """간단한 정사영 미리보기 (옆 · 비스듬히 · 위) — 모양 확인용"""
    W = Image.new('RGB', (900, 320), (190, 196, 204)); d = ImageDraw.Draw(W)
    tex = texture().load()
    views = [(0, 0), (math.radians(35), math.radians(25)), (math.radians(90), 0)]
    for vi, (yaw, pit) in enumerate(views):
        def proj(p):
            x, y, z = p
            x, z = x * math.cos(yaw) - z * math.sin(yaw), x * math.sin(yaw) + z * math.cos(yaw)
            y2, z2 = y * math.cos(pit) - z * math.sin(pit), y * math.sin(pit) + z * math.cos(pit)
            return (150 + vi * 300 + y2 * 8, 160 + x * 8 + 0 * z2), z2
        polys = []
        for name, mat, u, v, x0, y0, z0, sx, sy, sz in BOXES:
            X = (x0, x0 + sx); Y = (y0, y0 + sy); Z = (z0, z0 + sz)
            base = COL[mat][0]
            for axis in range(3):
                for side in range(2):
                    pts = []
                    for a, b in ((0, 0), (0, 1), (1, 1), (1, 0)):
                        q = [None] * 3; q[axis] = (X, Y, Z)[axis][side]
                        o = [k for k in range(3) if k != axis]
                        q[o[0]] = (X, Y, Z)[o[0]][a]; q[o[1]] = (X, Y, Z)[o[1]][b]
                        pts.append(q)
                    pr = [proj(q) for q in pts]
                    depth = sum(z for _, z in pr) / 4
                    shade = (0.75, 1.0, 0.88)[axis]
                    polys.append((depth, [p for p, _ in pr], tuple(int(c * shade) for c in base)))
        for _, pts, c in sorted(polys, key=lambda t: -t[0]):
            d.polygon(pts, fill=c, outline=(20, 20, 24))
    W.save(path)

def java():
    rows = ',\n'.join('            {%d, %d, %sf, %sf, %sf, %sf, %sf, %sf}' % (u, v, x0, y0, z0, sx, sy, sz) for _, _m, u, v, x0, y0, z0, sx, sy, sz in BOXES)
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
import java.util.List;
import java.util.Map;

/**
 * '제7성전' (흑건 사수 각성 무기) — tools/gen_scripture.py 가 만듦 (고치지 말고 다시 만들 것).
 * 단위 1 = 1 픽셀. 원점 = 주먹, +y = 포구 쪽 (주먹 너머), -z = 팔 쪽, +z = 아래 (말뚝 · D자 손잡이).
 */
public final class ScriptureModel {{
    private ScriptureModel() {{}}
    public static final Identifier TEX = Identifier.of("bbc", "textures/entity/scripture.png");
    /** {{u, v, x0, y0, z0, sx, sy, sz}} */
    private static final float[][] BOX = {{
{rows}
    }};
    static final ModelPart PART = build();

    private static ModelPart build() {{
        List<ModelPart.Cuboid> c = new ArrayList<>();
        for (float[] r : BOX)
            c.add(new ModelPart.Cuboid((int) r[0], (int) r[1], r[2], r[3], r[4], r[5], r[6], r[7], 0, 0, 0, false, {TW}, {TH}, EnumSet.allOf(Direction.class)));
        return new ModelPart(c, Map.of());
    }}

    public static VertexConsumer buffer(VertexConsumerProvider vcp) {{ return vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(TEX)); }}
    public static void render(MatrixStack ms, VertexConsumer vc, int light) {{
        ms.push();
        ms.scale(1f / 16f, 1f / 16f, 1f / 16f);
        PART.render(ms, vc, light, OverlayTexture.DEFAULT_UV);
        ms.pop();
    }}
}}
'''

if __name__ == '__main__':
    BOXES = _pack()
    im = texture()
    os.makedirs(os.path.dirname(PNG), exist_ok=True)
    im.save(PNG)
    open(JAVA, 'w').write(java())
    if len(sys.argv) > 1:
        im.resize((TW * 6, TH * 6), Image.NEAREST).save(sys.argv[1] + '_tex.png'); preview(sys.argv[1] + '_3d.png')
    print('ok', PNG)
