"""흑건 3D 모델 + 텍스처 (참고: 받은 그림 — 길고 곧은 은빛 칼날 · 가운데 능선 / 붉은 날밑과 검은 새김 / 붉은 손잡이와 가로 홈).
비율만 맞춤 (칼날 ≈ 손잡이 7배, 날밑 폭 ≈ 칼날 폭 5배). 원통 대신 각진 막대 (마크 느낌). 새김 무늬는 그림을 베끼지 않고 새로 짠 물결 · 고리 무늬.

단위 u = 1/16 픽셀 = 1/256 칸 (상자 UV 가 텍스처 1칸 = 1u 로 맞도록). 모델 좌표: y 아래 +, 칼날은 -y, 원점 = 날밑 가운데.
만드는 것: client/BlackKeyModel.java · textures/entity/black_key.png (256x256) · 미리보기 그림 (인자로 경로를 주면)
"""
import math, os, random, sys
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
JAVA = os.path.join(HERE, '..', 'city-ability', 'src', 'main', 'java', 'bbc', 'client', 'BlackKeyModel.java')
PNG = os.path.join(HERE, '..', 'city-ability', 'src', 'main', 'resources', 'assets', 'bbc', 'textures', 'entity', 'black_key.png')
TW = TH = 256

# ───────── 치수 (u) ─────────
GH = 6            # 날밑 반 굵기 (정사각 단면 12u)
GW = 26           # 날밑 반 길이
BW, BT = 11, 3    # 칼날 폭 · 두께
BLADE_END = -218  # 칼날 본체 끝 (그 뒤로 끝마디 다섯)
TIPS = [(9, 3), (7, 3), (5, 2), (3, 2), (1.5, 1)]   # 끝마디 (폭, 두께), 길이 7u 씩
GRIP_W, GRIP_L = 10, 30
CAP_W, CAP_L = 12, 4

# (이름, u, v, x0, y0, z0, sx, sy, sz)
def boxes():
    b = [('guard', 0, 0, -GW, -GH, -GH, 2 * GW, 2 * GH, 2 * GH),
         ('grip', 0, 32, -GRIP_W / 2, GH, -GRIP_W / 2, GRIP_W, GRIP_L, GRIP_W),
         ('cap', 48, 32, -CAP_W / 2, GH + GRIP_L, -CAP_W / 2, CAP_W, CAP_L, CAP_W),
         ('blade', 128, 0, -BW / 2, BLADE_END, -BT / 2, BW, -GH - BLADE_END, BT)]
    y = BLADE_END
    for i, (w, t) in enumerate(TIPS):
        b.append((f'tip{i}', 168, i * 16, -w / 2, y - 7, -t / 2, w, 7, t))
        y -= 7
    return b
TIP_U = -(BLADE_END - 7 * len(TIPS))   # 원점 → 칼끝 (u)

def faces(u, v, sx, sy, sz):
    """마크 상자 UV: 면 이름 → (u0, v0, w, h)"""
    return {'up': (u + sz, v, sx, sz), 'down': (u + sz + sx, v, sx, sz),
            'west': (u, v + sz, sz, sy), 'north': (u + sz, v + sz, sx, sy),
            'east': (u + sz + sx, v + sz, sz, sy), 'south': (u + 2 * sz + sx, v + sz, sx, sy)}

# ───────── 색 ─────────
RED = (190, 24, 40); RED_HI = (226, 62, 74); RED_LO = (132, 12, 26); RED_EDGE = (96, 8, 20)
INK = (24, 4, 8)
STEEL_HI = (232, 238, 244); STEEL = (186, 195, 206); STEEL_LO = (132, 142, 156); EDGE = (246, 249, 252)

def shade(c, k): return tuple(max(0, min(255, int(x * k))) for x in c)

def texture():
    im = Image.new('RGBA', (TW, TH), (0, 0, 0, 0))
    px = im.load()
    rnd = random.Random(3)
    def put(x, y, c):
        if 0 <= x < TW and 0 <= y < TH: px[int(x), int(y)] = tuple(c) + (255,)
    def fill(rect, fn):
        u0, v0, w, h = rect
        for j in range(int(math.ceil(h))):
            for i in range(int(math.ceil(w))):
                put(u0 + i, v0 + j, fn(i, j, w, h))
    def painted(i, j, w, h, base=RED):
        """붉은 칠: 위가 밝고 아래가 어두움 + 가장자리 테 + 아주 약한 결"""
        if i == 0 or j == 0 or i >= math.ceil(w) - 1 or j >= math.ceil(h) - 1: return RED_EDGE
        k = 1.12 - 0.3 * (j / max(1, h - 1)) + rnd.uniform(-0.025, 0.025)
        return shade(base, k)

    # 날밑: 모든 면 붉은 칠, 앞뒤에 새김
    gf = faces(0, 0, 2 * GW, 2 * GH, 2 * GH)
    for n, r in gf.items(): fill(r, painted)
    for side in ('north', 'south'):
        u0, v0, w, h = gf[side]
        carve(put, u0, v0, int(w), int(h), mirror=side == 'south')
    # 윗면 · 아랫면: 모서리를 따라 도는 끊긴 줄
    for side in ('up', 'down'):
        u0, v0, w, h = gf[side]
        for i in range(3, int(w) - 3):
            if (i // 4) % 2 == 0: put(u0 + i, v0 + 2, INK); put(u0 + i, v0 + h - 3, INK)

    # 손잡이: 붉은 칠 + 가로 홈 다섯 (어두운 줄 + 아래 밝은 줄 = 파인 느낌), 세로로 옅은 빛줄기
    pf = faces(0, 32, GRIP_W, GRIP_L, GRIP_W)
    grooves = [4, 9, 14, 19, 24]
    for n, r in pf.items():
        if n in ('up', 'down'):
            fill(r, lambda i, j, w, h: RED_LO if (i in (0, w - 1) or j in (0, h - 1)) else RED); continue
        def gripfn(i, j, w, h):
            if i == 0 or i == w - 1: return RED_EDGE
            k = 1.0 + 0.16 * math.cos((i - w * 0.35) / w * math.pi * 1.2) + rnd.uniform(-0.02, 0.02)   # 세로 빛줄기
            if j in grooves: return INK if 2 <= i <= w - 3 else RED_EDGE
            if j - 1 in grooves: return shade(RED_HI, k)
            if j + 1 in grooves: return shade(RED_LO, k)
            return shade(RED, k)
        fill(r, gripfn)
    # 끝막이: 짙은 칠 + 테
    for n, r in faces(48, 32, CAP_W, CAP_L, CAP_W).items():
        fill(r, lambda i, j, w, h: RED_EDGE if (i in (0, math.ceil(w) - 1) or j in (0, math.ceil(h) - 1)) else shade(RED, 0.82))

    # 칼날: 앞뒤 = 밝은 쪽 반 · 가운데 능선 · 어두운 쪽 반 · 양쪽 날 / 옆 = 날
    def bladefn(i, j, w, h):
        W = math.ceil(w); mid = W // 2
        if i == 0 or i == W - 1: return EDGE
        if i == mid: return STEEL_HI
        base = STEEL if i < mid else STEEL_LO
        k = 1 + 0.05 * math.sin(j * 0.08) + rnd.uniform(-0.015, 0.015)
        return shade(base, k)
    for (name, u, v, x0, y0, z0, sx, sy, sz) in boxes():
        if not (name == 'blade' or name.startswith('tip')): continue
        for n, r in faces(u, v, sx, sy, sz).items():
            fill(r, bladefn if n in ('north', 'south') else (lambda i, j, w, h: EDGE))
    os.makedirs(os.path.dirname(PNG), exist_ok=True)
    im.save(PNG)
    return im

def carve(put, u0, v0, w, h, mirror):
    """날밑 앞뒤 새김 (새로 짠 무늬): 꼬인 끈처럼 엇갈리는 물결 두 줄 → 사슬 고리가 이어지고, 고리마다 가운데 점 하나.
    가운데(칼날 자리 아래)엔 작은 마름모, 양 끝엔 세로 두 줄. 좌우 대칭"""
    pts = set()
    half = w // 2
    mid = (h - 1) / 2
    P = 11.0
    def wy(x, s): return mid + s * 2.7 * math.sin((half - 3.5 - x) / P * math.pi * 2)
    for s in (1, -1):
        for x in range(5, half - 3):
            y, y2 = int(round(wy(x, s))), int(round(wy(x + 1, s)))
            for yy in range(min(y, y2), max(y, y2) + 1): pts.add((x, yy))
    # 고리 가운데 점 (두 줄이 가장 벌어진 자리)
    for k in range(4):
        x = int(round(half - 3.5 - (k + 0.25) * P / 2 * 2 / 2 * 2)) if False else int(round(half - 3.5 - P / 4 - k * P / 2))
        if x >= 6: pts.add((x, int(round(mid))))
    # 양 끝 세로 두 줄
    for y in range(2, h - 2): pts.add((2, y)); pts.add((4, y))
    # 가운데 마름모
    for dx, dy in ((0, -3), (-1, -2), (1, -2), (-2, -1), (2, -1), (-2, 1), (2, 1), (-1, 2), (1, 2), (0, 3)):
        pts.add((half + dx, int(round(mid)) + dy))
    for (x, y) in pts:
        if not (1 <= y <= h - 2): continue
        for xx in (x, w - 1 - x):
            if 1 <= xx <= w - 2:
                put(u0 + (w - 1 - xx if mirror else xx), v0 + y, INK)

def java():
    rows = ',\n'.join('            {%d, %d, %sf, %sf, %sf, %sf, %sf, %sf}' % (u, v, float(x0), float(y0), float(z0), float(sx), float(sy), float(sz))
                      for (_, u, v, x0, y0, z0, sx, sy, sz) in boxes())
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
 * 흑건 3D 모델 (tools/gen_black_key.py 가 만듦 — 고칠 땐 스크립트를 고침).
 * 길고 곧은 은빛 칼날 (밝은 반 · 능선 · 어두운 반) · 각진 붉은 날밑과 검은 새김 · 붉은 손잡이와 파인 가로 홈 다섯 · 끝막이.
 * 상자 단위 1u = 1/256 칸 (텍스처 1칸 = 1u 라서 무늬가 정확히 붙음). 원점 = 날밑 가운데, 칼날은 -y.
 */
public final class BlackKeyModel {{
    private BlackKeyModel() {{}}
    public static final Identifier TEX = Identifier.of("bbc", "textures/entity/black_key.png");
    /** 원점 → 칼끝 (픽셀, 1/16 칸) */
    public static final float TIP = {TIP_U / 16}f;
    /** {{u, v, x0, y0, z0, sx, sy, sz}} (단위 u) */
    private static final float[][] BOX = {{
{rows}
    }};
    static final ModelPart KEY = build();

    private static ModelPart build() {{
        List<ModelPart.Cuboid> c = new ArrayList<>();
        for (float[] r : BOX)
            c.add(new ModelPart.Cuboid((int) r[0], (int) r[1], r[2], r[3], r[4], r[5], r[6], r[7], 0, 0, 0, false, {TW}, {TH}, EnumSet.allOf(Direction.class)));
        return new ModelPart(c, Map.of());
    }}

    public static VertexConsumer buffer(VertexConsumerProvider vcp) {{ return vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(TEX)); }}
    /** 지금 행렬 자리에 그림 (원점 = 날밑 가운데, 칼날 = -y, 크기 1 이면 칼끝까지 TIP 픽셀) */
    public static void render(MatrixStack ms, VertexConsumer vc, int light) {{
        ms.push();
        ms.scale(1f / 16f, 1f / 16f, 1f / 16f);
        KEY.render(ms, vc, light, OverlayTexture.DEFAULT_UV);
        ms.pop();
    }}
}}
'''

# ───────── 미리보기 (텍스처 칸마다 사각형으로 그려 깊이순 정렬) ─────────
def preview(tex, path):
    def rot(p, yaw, pitch):
        x, y, z = p
        cy, sy_ = math.cos(yaw), math.sin(yaw)
        x, z = x * cy + z * sy_, -x * sy_ + z * cy
        cp, sp = math.cos(pitch), math.sin(pitch)
        y, z = y * cp - z * sp, y * sp + z * cp
        return x, y, z
    def scene(yaw, pitch, scale, clip=None):
        polys = []
        for (name, u, v, x0, y0, z0, sx, sy, sz) in boxes():
            if clip is not None and y0 + sy < clip: continue
            F = faces(u, v, sx, sy, sz)
            defs = {
                'north': ((x0, y0, z0), (1, 0, 0), (0, 1, 0), sx, sy, (0, 0, -1)),
                'south': ((x0 + sx, y0, z0 + sz), (-1, 0, 0), (0, 1, 0), sx, sy, (0, 0, 1)),
                'west': ((x0, y0, z0 + sz), (0, 0, -1), (0, 1, 0), sz, sy, (-1, 0, 0)),
                'east': ((x0 + sx, y0, z0), (0, 0, 1), (0, 1, 0), sz, sy, (1, 0, 0)),
                'up': ((x0, y0, z0 + sz), (1, 0, 0), (0, 0, -1), sx, sz, (0, -1, 0)),
                'down': ((x0, y0 + sy, z0), (1, 0, 0), (0, 0, 1), sx, sz, (0, 1, 0)),
            }
            for fn, (o, du, dv, w, h, nrm) in defs.items():
                n2 = rot(nrm, yaw, pitch)
                if n2[2] > 1e-6: continue
                tu, tv, _, _ = F[fn]
                light = 0.6 + 0.4 * max(0.0, -n2[2] * 0.7 - n2[1] * 0.5 - n2[0] * 0.25)
                big = name == 'blade' and fn not in ('up', 'down')
                ny = max(1, int(math.ceil(h)) // 12) if big else int(math.ceil(h))
                stepv = h / ny
                for j in range(ny):
                    for i in range(int(math.ceil(w))):
                        c = tex.getpixel((min(TW - 1, int(tu + i)), min(TH - 1, int(tv + j * stepv))))
                        if c[3] == 0: continue
                        a0, a1 = i, min(w, i + 1); b0, b1 = j * stepv, min(h, (j + 1) * stepv)
                        q = [rot((o[0] + du[0] * aa + dv[0] * bb, o[1] + du[1] * aa + dv[1] * bb, o[2] + du[2] * aa + dv[2] * bb), yaw, pitch)
                             for (aa, bb) in ((a0, b0), (a1, b0), (a1, b1), (a0, b1))]
                        polys.append((sum(p[2] for p in q) / 4, [(p[0] * scale, p[1] * scale) for p in q], shade(c[:3], light)))
        return polys
    def draw(polys, W, H, ox, oy):
        im = Image.new('RGB', (W, H), (245, 245, 245))
        d = ImageDraw.Draw(im)
        for depth, q, c in sorted(polys, key=lambda t: -t[0]):
            d.polygon([(x + ox, y + oy) for x, y in q], fill=c)
        return im
    a = draw(scene(0, 0, 2.5), 220, 760, 110, 640)
    b = draw(scene(math.radians(35), math.radians(-18), 2.5), 220, 760, 110, 640)
    c = draw(scene(math.radians(28), math.radians(-14), 11, clip=-40), 760, 760, 380, 260)
    out = Image.new('RGB', (220 + 220 + 760, 760), (245, 245, 245))
    out.paste(a, (0, 0)); out.paste(b, (220, 0)); out.paste(c, (440, 0))
    out.save(path)

if __name__ == '__main__':
    tex = texture()
    open(JAVA, 'w').write(java())
    print('wrote', JAVA, PNG)
    if len(sys.argv) > 1:
        preview(tex, sys.argv[1]); print('preview', sys.argv[1])
