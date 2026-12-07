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
TW, TH = 256, 256
SCALE = 0.95
OY = {'rifle': -6, 'pile': -6, 'blade': 0, 'base': 4}   # 무기를 주먹 앞으로 (픽셀) — 쥔 곳이 뒤쪽이 되게 (늘어뜨려 세우면 대부분이 어깨 위로)
OX = -2.5   # 팔 바깥으로 (픽셀) — 늘어뜨려 세웠을 때 팔 뒤에 숨지 않게
FLIP = {'rifle': True, 'pile': True, 'base': True, 'blade': False}   # 팔을 늘어뜨리면 거꾸로 쥐어 세움 (칼은 그대로 아래로)

FORMS = {}
# ── 총 (옆에서 본 그림: 뒤 1/3 = 위로 솟고 아래로 내려온 크고 각진 회색 덮개 · 가운데 = 긴 나무 몸통 (아래에 구멍 난 나무) · 위에 가는 쇠줄 ·
#    앞 = 쇠깃 (아래로 고리 달린 받침) · 원뿔 포구) ──
FORMS['rifle'] = [
    ('rear', 'gray', -3.5, -6, 0, 5, 10, 9),
    ('rearSlope', 'gray', -3.5, 4, 1.5, 5, 2, 7),
    ('rearPlate', 'gray2', -3, -7, 1, 4, 1, 7),
    ('rearProng', 'gray2', -3, -6, 9, 4, 8, 1.5),
    ('rearPeg', 'light', -2, -7.5, 3.5, 2, 1, 2),
    ('stock', 'wood3', -3, 6, 2, 4, 18, 5),
    ('belly', 'wood3', -2.5, 6, 7, 3, 11, 2.5),
    ('belly2', 'wood3', -2.5, 9, 9.5, 3, 6, 1),
    ('rail', 'gray2', -2, 6, 1, 2, 18, 1),
    ('collar', 'gray', -3.5, 24, 1.5, 5, 2, 6),
    ('bracket', 'gray2', -3, 23, 7.5, 4, 3, 3),
    ('cone1', 'light', -2.5, 26, 3, 3, 2, 3),
    ('cone2', 'light', -2, 28, 3.5, 2, 2, 2),
    ('tip', 'gray2', -1.75, 30, 3.75, 1.5, 1, 1.5),
]
# ── 말뚝 박는 기계 (옆: 긴 회색 몸통 · 가운데를 감싼 굵은 나무 통과 쇠띠 · 위에 뒤로 솟은 나무 개머리와 갈고리 손잡이 · 앞 위 사다리꼴 틀 ·
#    앞 큰 톱니 원판 · 말뚝 · 아래 비스듬한 받침판) ──
FORMS['pile'] = [
    ('body', 'gray', -3, 0, 3, 4, 26, 6),
    ('under', 'gray2', -2.5, 8, 9, 3, 16, 1.5),
    ('barrel', 'wood2', -3.5, 4, 2, 5, 14, 7.5),
    ('bandA', 'light', -3.75, 8, 1.75, 5.5, 1, 8),
    ('bandB', 'light', -3.75, 14, 1.75, 5.5, 1, 8),
    ('frameRear', 'gray2', -1.5, 17, -1, 1, 1, 3),
    ('frameTop', 'gray2', -1.5, 17, -2, 1, 8, 1),
    ('frameFront', 'gray2', -1.5, 24, -2, 1, 1, 5),
    ('disc', 'gray2', -5, 26, -1, 8, 1.5, 12),
    ('hub', 'light', -2.5, 27.5, 3, 3, 1, 4),
    ('spike', 'light', -2, 28.5, 4, 2, 6, 2),
    ('spikeTip', 'light', -1.5, 34.5, 4.5, 1, 2, 1),
    ('hookPost', 'gray', -2, 0, -6, 2, 2, 9),
    ('hookHead', 'gray2', -2, 2, -7, 2, 2.5, 2),
    ('stock', 'wood2', -2.5, -12, -1, 3, 12, 2.5, (14, 0, 0), (0, 13, 2)),
    ('trigger', 'gray2', -1.5, 7, 0.5, 1, 2, 1.5),
] + [('tooth%d' % k, 'gray2', -2, 26, z, 2, 1.5, 1) for k, z in enumerate((-2, 11))] \
  + [('toothS%d' % k, 'gray2', x, 26, z, 1, 1.5, 1) for k, (x, z) in enumerate(((-6, 1), (3, 1), (-6, 8), (3, 8), (-6, 4.5), (3, 4.5)))]
# ── 큰 칼 (옆: 넓고 긴 칼날 · 등에서 칼끝 쪽으로 비스듬히 솟은 톱니 (가운데가 가장 큼) · 날 아래 붉은 줄 · 손잡이) ──
FORMS['blade'] = [
    ('hilt', 'dark', -2, -4, 3, 2, 5, 3),
    ('pommel', 'red', -2.25, -5, 2.75, 2.5, 1, 3.5),
    ('guard', 'gray2', -2.5, 1, 1, 3, 1.5, 8),
    ('blade', 'gray', -1.5, 2.5, 1.5, 1, 24, 6),
    ('blade2', 'gray', -1.5, 26.5, 2.5, 1, 6, 4),
    ('tip', 'gray', -1.5, 32.5, 4, 1, 3, 1.5),
    ('red', 'red', -1.7, 3, 6.6, 1.4, 14, 0.6),
] + [('tooth%d' % k, 'gray', -1.5, 0, -0.7, 1, L, 1.4, (-40, 0, 0), (0, y, 2)) for k, (L, y) in
     enumerate(((5, 4), (8, 8), (10, 12), (10, 16), (9, 20), (7, 24), (5, 28)))]
# ── 합쳐진 본디 모습 (검은 쐐기 몸통 · 붉은 문장 · 누런 깃 · 긴 은빛 말뚝 끝 · 위로 솟은 붉은 나무 기둥 둘 · 뒤로 펼친 가시 날개) ──
FORMS['base'] = [
    ('wedge', 'dark', -4, -6, 2, 6, 14, 7),
    ('wedgeLo', 'dark', -3.5, -4, 9, 5, 10, 2.5),
    ('wedgeBack', 'dark', -3.5, -9, 3, 5, 3, 5),
    ('collar', 'olive', -3.5, 8, 2.5, 5, 2, 6),
    ('spike', 'silver', -2, 10, 4, 2, 7, 2),
    ('spikeTip', 'silver', -1.5, 17, 4.5, 1, 4, 1),
    ('postA', 'wood', -3, -5, -3, 2, 3, 5),
    ('capA', 'gray', -3.5, -5.5, -4.5, 3, 4, 1.5),
    ('postB', 'wood', -3, 1, -2, 2, 2.5, 4),
    ('capB', 'gray', -3.5, 0.5, -3.5, 3, 3.5, 1.5),
    ('gear', 'gray', -5, 1, 5, 1.5, 3, 3),
] + [('wing%d' % k, 'dark', -0.6, -L, -0.9, 1.2, L, 1.8, (a, -40, 0), (-4, y, 3)) for k, (L, a, y) in
     enumerate(((30, 32, 4), (27, 22, 2), (23, 12, 0), (19, 2, -2), (15, -8, -4)))] \
  + [('spine', 'dark', -0.7, -30, -1.2, 1.4, 30, 2.4, (40, -40, 0), (-4, 5, 3))] \
  + [('fin%d' % k, 'dark', -0.5, -L, -0.7, 1, L, 1.4, (a, 30, 0), (-1, y, 9)) for k, (L, a, y) in
     enumerate(((12, -50, 4), (9, -66, 0)))]

COL = {'gray': ((150, 152, 160), (178, 180, 188), (118, 120, 128)), 'gray2': ((112, 114, 122), (140, 142, 150), (86, 88, 96)),
       'light': ((196, 198, 204), (226, 228, 232), (160, 162, 170)), 'wood': ((116, 64, 40), (142, 84, 56), (88, 46, 28)),
       'wood3': ((134, 80, 52), (160, 102, 70), (104, 60, 38)),
       'wood2': ((158, 72, 46), (184, 96, 64), (124, 54, 34)), 'dark': ((58, 58, 64), (84, 84, 92), (40, 40, 46)),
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

def texture(P):
    im = Image.new('RGBA', (TW, TH), (0, 0, 0, 0))
    px = im.load(); rnd = random.Random(7)
    def put(x, y, c):
        if 0 <= x < TW and 0 <= y < TH: px[int(x), int(y)] = tuple(c) + (255,)
    for form, name, mat, u, v, x0, y0, z0, sx, sy, sz, rot, piv in P:
        sx, sy, sz = (math.ceil(q) for q in (sx, sy, sz))
        base, hi, lo = COL[mat]
        for f, (fu, fv, w, h) in faces(u, v, sx, sy, sz).items():
            for j in range(h):
                for i in range(w):
                    edge = i == 0 or j == 0 or i == w - 1 or j == h - 1
                    c = hi if (edge and j == 0) else lo if edge else base
                    if mat.startswith('wood'):
                        c = lo if (i * 5 + (j // 4) * 3) % 7 == 0 or edge and i in (0, w - 1) else base
                    side = f in ('west', 'east')   # 옆면 (x 쪽) = 그림에서 보이는 면
                    if form == 'rifle' and name == 'stock' and side:   # 십자 새김 둘
                        for cx, cy in ((w // 2, 4), (w // 2, 9)):
                            if i == cx and cy - 2 <= j <= cy + 2: c = WHITE_LINE
                            if j == cy - 1 and cx - 1 <= i <= cx + 1: c = WHITE_LINE
                    if form == 'rifle' and name == 'belly' and side and (j in (2, 3) or j in (7, 8)) and 0 <= i <= 1: c = (30, 22, 18)   # 구멍
                    if form == 'rifle' and name == 'rear' and side and (i + j) % 6 == 0 and 1 < j < h - 1: c = lo   # 덮개 홈
                    if form == 'pile' and name == 'body' and side and j in (2, 20): c = lo
                    if form == 'rifle' and name == 'bracket' and side and i == w // 2 and j == 1: c = (30, 30, 34)
                    if form == 'base' and name == 'wedge' and side:   # 붉은 문장
                        cx, cy = w // 2, h // 2 + 1
                        if (abs(i - cx) == abs(j - cy) and abs(i - cx) <= 2) or (j == cy and abs(i - cx) <= 3): c = (190, 30, 30)
                    if form == 'blade' and name == 'blade' and f in ('west', 'east') and i == w - 1: c = (220, 224, 230)   # 날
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
 * 모습 넷: {names}. 단위 1 = 1 픽셀 (× SCALE). 원점 = 주먹, +y = 주먹 너머, +z = 팔 뒤 (팔을 내밀면 아래).
 */
public final class ScriptureModel {{
    private ScriptureModel() {{}}
    public static final Identifier TEX = Identifier.of("bbc", "textures/entity/scripture.png");
    static final float SCALE = {SCALE}f;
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
        ms.scale(SCALE, SCALE, SCALE);   // ModelPart 는 픽셀 단위 (안에서 /16)
        form = Math.max(0, Math.min(PART.length - 1, form));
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
                    cs.append([q[0] * SCALE + OX - 1, (q[1] + OY[form]) * SCALE + 10, q[2] * SCALE])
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
