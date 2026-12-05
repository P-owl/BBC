"""흑건 3D 모델 (참고: 받은 그림 — 길고 곧은 은빛 칼날 + 가운데 능선, 짧은 붉은 원통 날밑에 검은 새김, 붉은 원통 손잡이와 가로 홈).
새김 무늬는 그림을 베끼지 않고 새로 짠 물결 무늬. 치수 비율만 맞춤: 칼날 ≈ 손잡이 7배, 날밑 폭 ≈ 칼날 폭 5배.
단위 = 1/16 칸 (모델 좌표: y 아래 +, 칼날은 -y 쪽, 원점 = 날밑 가운데).
이 스크립트가 client/BlackKeyModel.java 를 만들고, 미리보기 그림(work/black_key_preview.png)을 그림.
"""
import math, os, sys

ROOT = os.path.join(os.path.dirname(__file__), '..', 'city-ability', 'src', 'main', 'java', 'bbc', 'client', 'BlackKeyModel.java')
S, E, R, C, K, D, F, P = range(8)

# (구역, x0, y0, z0, sx, sy, sz, 끄덕 각°(X축), 돌림 각°(Y축)) — 회전은 원점 기준
def boxes(dark=False):
    blade, edge, ridge = (D, F, F) if dark else (S, E, R)
    paint, cap, cut = (P, K, F) if dark else (C, P, K)
    b = []
    bw, gw, gd = 0.66, 3.2, 0.74   # 칼날 폭 · 날밑 길이 · 날밑 굵기
    h = gd / 2
    # 칼날 본체 · 능선 · 양쪽 날
    b.append((blade, -bw / 2, -13.6, -0.09, bw, 13.6 - h + 0.02, 0.18, 0, 0))
    b.append((ridge, -0.1, -14.4, -0.13, 0.2, 14.4 - h + 0.02, 0.26, 0, 0))
    b.append((edge, -bw / 2 - 0.08, -13.6, -0.045, 0.1, 13.6 - h + 0.02, 0.09, 0, 0))
    b.append((edge, bw / 2 - 0.02, -13.6, -0.045, 0.1, 13.6 - h + 0.02, 0.09, 0, 0))
    # 끝: 다섯 마디로 좁아짐
    y = -13.6
    for i, (wd, th) in enumerate([(0.7, 0.17), (0.55, 0.15), (0.4, 0.13), (0.26, 0.1), (0.13, 0.08)]):
        b.append((edge if i >= 3 else blade, -wd / 2, y - 0.42, -th / 2, wd, 0.42, th, 0, 0))
        y -= 0.42
    # 날밑: 팔각 원통 (곧은 상자 + 45° 돌린 상자) · 양 끝 막이
    for a in (0, 45):
        b.append((paint, -gw / 2, -h, -h, gw, gd, gd, a, 0))
        b.append((cap, -gw / 2 - 0.1, -h + 0.05, -h + 0.05, 0.1, gd - 0.1, gd - 0.1, a, 0))
        b.append((cap, gw / 2, -h + 0.05, -h + 0.05, 0.1, gd - 0.1, gd - 0.1, a, 0))
    # 새김 (앞 · 뒤): 세로 획과 위아래로 번갈아 붙는 짧은 가로 획 — 물결처럼 (그림 무늬를 베끼지 않은 새 무늬)
    for side in (-1, 1):
        z0 = -h - 0.04 if side < 0 else h - 0.01
        for i in range(7):
            x = -gw / 2 + 0.3 + i * 0.43
            hh = gd * 0.62 if i % 2 == 0 else gd * 0.36
            b.append((cut, x - 0.04, -hh / 2, z0, 0.08, hh, 0.05, 0, 0))
            if i < 6:
                yy = -gd * 0.31 if i % 2 == 0 else gd * 0.31 - 0.07
                b.append((cut, x, yy, z0, 0.3, 0.07, 0.05, 0, 0))
    # 손잡이: 팔각 원통 + 가로 홈 넷 + 끝막이
    gl, gr = 2.0, 0.3
    for a in (0, 45):
        b.append((paint, -gr, h, -gr, gr * 2, gl, gr * 2, 0, a))
        for k in range(4):
            b.append((cut, -gr - 0.03, h + 0.4 + k * 0.4, -gr - 0.03, gr * 2 + 0.06, 0.06, gr * 2 + 0.06, 0, a))
        b.append((cap, -gr - 0.04, h + gl, -gr - 0.04, gr * 2 + 0.08, 0.16, gr * 2 + 0.08, 0, a))
    return b

TIP = 15.7  # 원점에서 칼끝까지

def java():
    def arr(bs):
        return ',\n'.join('            {%s}' % ', '.join(f'{v}f' if isinstance(v, float) else str(v) for v in row) for row in bs)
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
 * 흑건 3D 모델 (tools/gen_black_key.py 가 만듦 — 고칠 땐 스크립트를 고침).
 * 길고 곧은 은빛 칼날 + 가운데 능선 · 붉은 팔각 원통 날밑과 검은 물결 새김 · 붉은 손잡이와 가로 홈. 타락용은 검은 칼날 + 붉은 날.
 * 원점 = 날밑 가운데, 칼날은 모델 -y 쪽 (칼끝까지 TIP 픽셀).
 */
public final class BlackKeyModel {{
    private BlackKeyModel() {{}}
    public static final Identifier TEX = Identifier.of("bbc", "textures/entity/black_key.png");
    public static final float TIP = {TIP}f;
    private static final int[][] UV = {{{{0, 0}}, {{16, 0}}, {{32, 0}}, {{48, 0}}, {{0, 16}}, {{16, 16}}, {{32, 16}}, {{48, 16}}}};
    /** {{구역, x0, y0, z0, sx, sy, sz, X축°, Y축°}} */
    private static final float[][] LIGHT = {{
{arr(boxes(False))}
    }};
    private static final float[][] DARK = {{
{arr(boxes(True))}
    }};
    static final ModelPart KEY = build(LIGHT), KEY_DARK = build(DARK);

    private static ModelPart build(float[][] rows) {{
        Map<String, List<ModelPart.Cuboid>> groups = new HashMap<>();
        Map<String, float[]> ang = new HashMap<>();
        for (float[] r : rows) {{
            String k = r[7] + "/" + r[8];
            groups.computeIfAbsent(k, x -> new ArrayList<>()).add(new ModelPart.Cuboid(UV[(int) r[0]][0], UV[(int) r[0]][1], r[1], r[2], r[3], r[4], r[5], r[6],
                    0, 0, 0, false, 64, 64, EnumSet.allOf(Direction.class)));
            ang.put(k, new float[]{{r[7], r[8]}});
        }}
        Map<String, ModelPart> kids = new HashMap<>();
        int i = 0;
        for (var en : groups.entrySet()) {{
            ModelPart p = new ModelPart(en.getValue(), Map.of());
            float[] a = ang.get(en.getKey());
            p.pitch = (float) Math.toRadians(a[0]);
            p.yaw = (float) Math.toRadians(a[1]);
            kids.put("g" + i++, p);
        }}
        return new ModelPart(List.of(), kids);
    }}

    public static VertexConsumer buffer(VertexConsumerProvider vcp) {{ return vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(TEX)); }}
    /** 지금 행렬 자리에 그림 (원점 = 날밑 가운데, 칼날 = -y) */
    public static void render(MatrixStack ms, VertexConsumer vc, int light, boolean dark) {{
        (dark ? KEY_DARK : KEY).render(ms, vc, light, OverlayTexture.DEFAULT_UV);
    }}
}}
'''

COL = [(172, 182, 194), (236, 241, 247), (222, 230, 238), (184, 22, 38), (42, 6, 10), (30, 24, 30), (150, 16, 34), (128, 14, 28)]

def preview(path):
    import numpy as np
    import matplotlib
    matplotlib.use('Agg')
    import matplotlib.pyplot as plt
    from mpl_toolkits.mplot3d.art3d import Poly3DCollection
    fig = plt.figure(figsize=(12, 8), facecolor='white')
    views = [('정면', 0, 0, False), ('옆', 0, 90, False), ('비스듬히', 20, 35, False), ('타락', 20, 35, True)]
    for vi, (name, el, az, dark) in enumerate(views):
        ax = fig.add_subplot(1, 5, vi + 1, projection='3d')
        polys, cols = [], []
        light = np.array([0.4, 0.8, -0.45]); light /= np.linalg.norm(light)
        for (rg, x0, y0, z0, sx, sy, sz, pa, ya) in boxes(dark):
            cs = np.array([[x0 + dx * sx, y0 + dy * sy, z0 + dz * sz] for dx in (0, 1) for dy in (0, 1) for dz in (0, 1)])
            pr, yr = math.radians(pa), math.radians(ya)
            Rx = np.array([[1, 0, 0], [0, math.cos(pr), -math.sin(pr)], [0, math.sin(pr), math.cos(pr)]])
            Ry = np.array([[math.cos(yr), 0, math.sin(yr)], [0, 1, 0], [-math.sin(yr), 0, math.cos(yr)]])
            cs = cs @ (Ry @ Rx).T
            idx = [(0, 1, 3, 2), (4, 5, 7, 6), (0, 1, 5, 4), (2, 3, 7, 6), (0, 2, 6, 4), (1, 3, 7, 5)]
            for f in idx:
                q = cs[list(f)]
                n = np.cross(q[1] - q[0], q[2] - q[0]); nn = np.linalg.norm(n)
                sh = 0.65 + 0.35 * abs(np.dot(n / nn, light)) if nn > 0 else 0.8
                c = np.array(COL[rg]) / 255 * sh
                # 마크 좌표 → 그림 좌표 (y 아래+ 를 위로)
                polys.append([(p[0], p[2], -p[1]) for p in q]); cols.append(np.clip(c, 0, 1))
        ax.add_collection3d(Poly3DCollection(polys, facecolors=cols, edgecolors='none'))
        ax.set_xlim(-3, 3); ax.set_ylim(-3, 3); ax.set_zlim(-3, 16)
        ax.set_box_aspect((6, 6, 19))
        ax.view_init(elev=el, azim=-90 + az)
        ax.set_axis_off(); ax.set_title(name)
    # 근접: 날밑
    ax = fig.add_subplot(1, 5, 5, projection='3d')
    polys, cols = [], []
    for (rg, x0, y0, z0, sx, sy, sz, pa, ya) in boxes(False):
        if y0 < -1.5: continue
        cs = np.array([[x0 + dx * sx, y0 + dy * sy, z0 + dz * sz] for dx in (0, 1) for dy in (0, 1) for dz in (0, 1)])
        pr, yr = math.radians(pa), math.radians(ya)
        Rx = np.array([[1, 0, 0], [0, math.cos(pr), -math.sin(pr)], [0, math.sin(pr), math.cos(pr)]])
        Ry = np.array([[math.cos(yr), 0, math.sin(yr)], [0, 1, 0], [-math.sin(yr), 0, math.cos(yr)]])
        cs = cs @ (Ry @ Rx).T
        for f in [(0, 1, 3, 2), (4, 5, 7, 6), (0, 1, 5, 4), (2, 3, 7, 6), (0, 2, 6, 4), (1, 3, 7, 5)]:
            q = cs[list(f)]
            n = np.cross(q[1] - q[0], q[2] - q[0]); nn = np.linalg.norm(n)
            sh = 0.6 + 0.4 * abs(np.dot(n / nn, np.array([0.3, 0.5, -0.8]))) if nn > 0 else 0.8
            polys.append([(p[0], p[2], -p[1]) for p in q]); cols.append(np.clip(np.array(COL[rg]) / 255 * sh, 0, 1))
    ax.add_collection3d(Poly3DCollection(polys, facecolors=cols, edgecolors='none'))
    ax.set_xlim(-2, 2); ax.set_ylim(-2, 2); ax.set_zlim(-2.8, 1.2)
    ax.set_box_aspect((1, 1, 1)); ax.view_init(elev=12, azim=-80); ax.set_axis_off(); ax.set_title('날밑 · 손잡이')
    plt.tight_layout()
    fig.savefig(path, dpi=110)

if __name__ == '__main__':
    open(ROOT, 'w').write(java())
    print('wrote', ROOT)
    if len(sys.argv) > 1:
        preview(sys.argv[1])
        print('preview', sys.argv[1])
