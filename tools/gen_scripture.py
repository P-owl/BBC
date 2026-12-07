"""'제7성전' (흑건 사수 각성 무기) 3D 모델 + 텍스처 — 받은 그림 · 스프라이트의 생김새를 블록으로 옮김:
뒤 넓적한 판 (톱니 · 십자) → 나무 통 → 앞 기계 뭉치 (C자 갈고리 · 나무 손잡이) → 말뚝.
텍스처 128x128. 모델 좌표: 원점 = 주먹, +y = 말뚝 쪽, -x = 팔 바깥, +z = 팔 뒤.
만드는 것: client/ScriptureModel.java · textures/entity/scripture.png · 미리보기 (인자로 경로를 주면)
"""
import os, sys, random
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
JAVA = os.path.join(HERE, '..', 'city-ability', 'src', 'main', 'java', 'bbc', 'client', 'ScriptureModel.java')
PNG = os.path.join(HERE, '..', 'city-ability', 'src', 'main', 'resources', 'assets', 'bbc', 'textures', 'entity', 'scripture.png')
TW, TH = 128, 64

# 참고: 받은 서 있는 그림 · 각성 스프라이트 · 설정 그림 — 끝에서 끝까지 세 부분:
#   뒤 = 넓적한 판 두 겹 (바깥 모서리 · 끝에 톱니, 흰 십자 새김) → 가운데 = 굵은 나무 통 (쇠띠 둘) → 앞 = 큼직한 기계 뭉치 (계단진 아래 · 바깥으로 튀어나와
#   뒤로 굽은 C자 갈고리 + 나무 손잡이로 닫힌 고리) · 끝에 말뚝. 주먹은 앞 뭉치 (C자 고리) 를 쥠 → 팔을 늘어뜨리면 말뚝이 땅 쪽, 판이 어깨 뒤로 머리 위까지.
# 모델 좌표 (원점 = 주먹): +y = 말뚝 쪽, -y = 판 쪽 (팔을 따라 어깨 너머), -x = 팔 바깥, +z = 팔 뒤 (팔을 내밀면 아래). 렌더할 때 SCALE 배.
SCALE = 0.75
PARTS = [
    ('front', 'dark', -5, -5, 2, 7, 10, 6),
    ('step', 'steel', -4, 5, 3, 5, 2, 4),
    ('pile', 'pile', -1.5, 7, 4, 2, 4, 2),
    ('pileTip', 'pile', -1, 11, 4.5, 1, 1.5, 1),
    ('clawOut', 'dark', -9, 1, 3, 4, 3, 4),
    ('clawBack', 'dark', -9, -5, 3, 2, 6, 4),
    ('clawBar', 'wood', -7, -6, 3.5, 2, 2, 3),
    ('barrel', 'wood', -3.5, -21, 3, 4, 16, 4),
    ('bandA', 'hi', -4, -12, 2.5, 5, 1, 5),
    ('bandB', 'hi', -4, -7, 2.5, 5, 1, 5),
    ('plateA', 'dark', -7, -32, 2, 10, 13, 3),
    ('plateB', 'steel', -6, -31, 5, 8, 10, 2),
] + [('toothS%d' % k, 'dark', -8, -31 + 3 * k, 2, 1, 1.5, 3) for k in range(4)] \
  + [('toothE%d' % k, 'dark', -6 + 3 * k, -33, 2, 1.5, 1, 3) for k in range(3)]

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
TW, TH = 128, 128
BOXES = None

def faces(u, v, sx, sy, sz):
    return {'up': (u + sz, v, sx, sz), 'down': (u + sz + sx, v, sx, sz),
            'west': (u, v + sz, sz, sy), 'north': (u + sz, v + sz, sx, sy),
            'east': (u + sz + sx, v + sz, sz, sy), 'south': (u + 2 * sz + sx, v + sz, sx, sy)}

COL = {'steel': ((52, 54, 60), (78, 82, 90), (38, 40, 46)), 'hi': ((92, 96, 104), (124, 128, 136), (66, 70, 76)),
       'dark': ((30, 31, 35), (52, 54, 60), (20, 21, 24)), 'wood': ((86, 42, 28), (112, 60, 40), (62, 30, 20)),
       'pile': ((70, 72, 78), (120, 124, 132), (46, 48, 54))}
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
                    if name in ('plateA', 'plateB') and f in ('north', 'south'):   # 판 앞뒤 면: 흰 십자 새김 둘 · 홈
                        for cx, cy in ((w // 2 - 2, 3), (w // 2 + 1, h - 5)):
                            if i == cx and cy - 1 <= j <= cy + 2: c = WHITE
                            if j == cy and cx - 1 <= i <= cx + 1: c = WHITE
                        if i == w - 2 and 1 < j < h - 1: c = lo
                    if name == 'front' and f in ('west', 'east', 'north', 'south') and j in (3, 7): c = lo   # 뭉치 이음매
                    if name.startswith('band') and j == 0: c = hi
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
 * 단위 1 = 1 픽셀 (× SCALE). 원점 = 주먹 (앞 뭉치), +y = 말뚝 쪽, -y = 나무 통 · 넓적한 판 (팔을 따라 어깨 너머), +z = 팔 뒤.
 */
public final class ScriptureModel {{
    private ScriptureModel() {{}}
    public static final Identifier TEX = Identifier.of("bbc", "textures/entity/scripture.png");
    static final float SCALE = {SCALE}f;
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
        ms.scale(SCALE / 16f, SCALE / 16f, SCALE / 16f);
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
        im.resize((TW * 4, TH * 4), Image.NEAREST).save(sys.argv[1] + '_tex.png'); preview(sys.argv[1] + '_3d.png')
    import json   # 렌더러 미리보기용 상자 (팔 좌표, 주먹 = (-1, 10), SCALE 반영)
    js = [{'c': [(x0 + sx / 2) * SCALE - 1, (y0 + sy / 2) * SCALE + 10, (z0 + sz / 2) * SCALE], 's': [sx * SCALE, sy * SCALE, sz * SCALE],
           'col': (COL[m][0][0] << 16) | (COL[m][0][1] << 8) | COL[m][0][2]} for _, m, x0, y0, z0, sx, sy, sz in PARTS]
    open(sys.argv[1] + '.json', 'w').write(json.dumps(js))
    print('ok', PNG)
