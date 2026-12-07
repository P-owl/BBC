"""'제7성전' (흑건 사수 각성 무기) 3D 모델 + 텍스처 — 새로 짠 모양: 팔뚝을 따라 붙는 길고 각진 포신 상자, 앞쪽 깃 + 은빛 말뚝 (파일 벙커),
양옆 지느러미 날, 뒤 꼬리. 색: 짙은 남철 · 흰 띠 · 은 십자 새김 · 푸른 빛줄 (참고 그림의 원리만 — 크고 무거운 중화기를 한 팔로 든 실루엣).

단위 1 = 1 픽셀 (1/16 칸), 텍스처 128x64 (1 텍셀 = 1 픽셀). 모델 좌표: y + 가 팔 아래 (= 주먹 앞으로 뻗는 쪽), 원점 = 주먹 (손잡이).
만드는 것: client/ScriptureModel.java · textures/entity/scripture.png · 미리보기 (인자로 경로를 주면)
"""
import os, sys, random
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
JAVA = os.path.join(HERE, '..', 'city-ability', 'src', 'main', 'java', 'bbc', 'client', 'ScriptureModel.java')
PNG = os.path.join(HERE, '..', 'city-ability', 'src', 'main', 'resources', 'assets', 'bbc', 'textures', 'entity', 'scripture.png')
TW, TH = 128, 64

# (이름, u, v, x0, y0, z0, sx, sy, sz)
BOXES = [
    ('body', 0, 0, -2, -4, -3, 4, 26, 6),
    ('collar', 24, 0, -3, 22, -4, 6, 3, 8),
    ('tail', 24, 12, -2.5, -7, -3.5, 5, 3, 7),
    ('pile', 56, 0, -1, 25, -1, 2, 10, 2),
    ('tip', 66, 0, -0.5, 35, -0.5, 1, 3, 1),
    ('finL', 72, 0, -3, 2, -1.5, 1, 14, 3),
    ('finR', 82, 0, 2, 2, -1.5, 1, 14, 3),
]

def faces(u, v, sx, sy, sz):
    return {'up': (u + sz, v, sx, sz), 'down': (u + sz + sx, v, sx, sz),
            'west': (u, v + sz, sz, sy), 'north': (u + sz, v + sz, sx, sy),
            'east': (u + sz + sx, v + sz, sz, sy), 'south': (u + 2 * sz + sx, v + sz, sx, sy)}

STEEL = (44, 50, 64); STEEL_HI = (78, 88, 108); STEEL_LO = (26, 30, 40)
WHITE = (226, 230, 238); SILVER = (196, 204, 216); SILVER_HI = (240, 244, 250); GLOW = (92, 176, 255)

def texture():
    im = Image.new('RGBA', (TW, TH), (0, 0, 0, 0))
    px = im.load()
    rnd = random.Random(7)
    def put(x, y, c):
        if 0 <= x < TW and 0 <= y < TH: px[int(x), int(y)] = tuple(c) + (255,)
    for name, u, v, x0, y0, z0, sx, sy, sz in BOXES:
        sx, sy, sz = int(round(sx)), int(round(sy)), int(round(sz))
        for f, (fu, fv, w, h) in faces(u, v, sx, sy, sz).items():
            for j in range(h):
                for i in range(w):
                    edge = i == 0 or j == 0 or i == w - 1 or j == h - 1
                    if name in ('pile', 'tip'):
                        c = SILVER_HI if (i == 0 or edge and f in ('north', 'up')) else SILVER
                    elif name.startswith('fin'):
                        c = SILVER if edge else STEEL_HI
                    else:
                        c = STEEL_HI if edge else STEEL
                        if name == 'collar' and j in (1, h - 2): c = WHITE
                        if name == 'tail' and j == h - 2: c = GLOW
                        if name == 'body' and f in ('west', 'east', 'north', 'south'):
                            if j in (3, 4) or j in (h - 4, h - 5): c = WHITE              # 흰 띠 둘
                            if f in ('west', 'east') and i == w // 2 and 6 <= j < h - 6: c = GLOW   # 옆면 푸른 빛줄
                            if f in ('north', 'south'):                                 # 앞뒤 면: 은 십자 새김
                                cx, cy = w // 2, 11
                                if (i == cx or i == cx - 1 + (w % 2)) and cy - 3 <= j <= cy + 5: c = SILVER
                                if cy - 1 <= j <= cy and 0 < i < w - 1: c = SILVER
                        if c == STEEL and rnd.random() < 0.08: c = STEEL_LO
                    put(fu + i, fv + j, c)
    return im

def java():
    rows = ',\n'.join('            {%d, %d, %sf, %sf, %sf, %sf, %sf, %sf}' % (u, v, x0, y0, z0, sx, sy, sz) for _, u, v, x0, y0, z0, sx, sy, sz in BOXES)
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
 * 단위 1 = 1 픽셀. 원점 = 주먹 (손잡이), +y = 팔 아래 (주먹 앞으로 뻗는 쪽, 끝에 말뚝).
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
    im = texture()
    os.makedirs(os.path.dirname(PNG), exist_ok=True)
    im.save(PNG)
    open(JAVA, 'w').write(java())
    if len(sys.argv) > 1:
        im.resize((TW * 6, TH * 6), Image.NEAREST).save(sys.argv[1])
    print('ok', PNG)
