package bbc.client;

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
public final class BlackKeyModel {
    private BlackKeyModel() {}
    public static final Identifier TEX = Identifier.of("bbc", "textures/entity/black_key.png");
    /** 원점 → 칼끝 (픽셀, 1/16 칸) */
    public static final float TIP = 15.8125f;
    /** {u, v, x0, y0, z0, sx, sy, sz} (단위 u) */
    private static final float[][] BOX = {
            {0, 0, -26.0f, -6.0f, -6.0f, 52.0f, 12.0f, 12.0f},
            {0, 32, -5.0f, 6.0f, -5.0f, 10.0f, 30.0f, 10.0f},
            {48, 32, -6.0f, 36.0f, -6.0f, 12.0f, 4.0f, 12.0f},
            {128, 0, -5.5f, -218.0f, -1.5f, 11.0f, 212.0f, 3.0f},
            {168, 0, -4.5f, -225.0f, -1.5f, 9.0f, 7.0f, 3.0f},
            {168, 16, -3.5f, -232.0f, -1.5f, 7.0f, 7.0f, 3.0f},
            {168, 32, -2.5f, -239.0f, -1.0f, 5.0f, 7.0f, 2.0f},
            {168, 48, -1.5f, -246.0f, -1.0f, 3.0f, 7.0f, 2.0f},
            {168, 64, -0.75f, -253.0f, -0.5f, 1.5f, 7.0f, 1.0f}
    };
    static final ModelPart KEY = build();

    private static ModelPart build() {
        List<ModelPart.Cuboid> c = new ArrayList<>();
        for (float[] r : BOX)
            c.add(new ModelPart.Cuboid((int) r[0], (int) r[1], r[2], r[3], r[4], r[5], r[6], r[7], 0, 0, 0, false, 256, 256, EnumSet.allOf(Direction.class)));
        return new ModelPart(c, Map.of());
    }

    public static VertexConsumer buffer(VertexConsumerProvider vcp) { return vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(TEX)); }
    /** 지금 행렬 자리에 그림 (원점 = 날밑 가운데, 칼날 = -y, 크기 1 이면 칼끝까지 TIP 픽셀) */
    public static void render(MatrixStack ms, VertexConsumer vc, int light) {
        ms.push();
        ms.scale(1f / 16f, 1f / 16f, 1f / 16f);
        KEY.render(ms, vc, light, OverlayTexture.DEFAULT_UV);
        ms.pop();
    }
}
