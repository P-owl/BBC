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
 * '제7성전' (흑건 사수 각성 무기) — tools/gen_scripture.py 가 만듦 (고치지 말고 다시 만들 것).
 * 단위 1 = 1 픽셀 (× SCALE). 원점 = 주먹 (앞 뭉치), +y = 말뚝 쪽, -y = 나무 통 · 넓적한 판 (팔을 따라 어깨 너머), +z = 팔 뒤.
 */
public final class ScriptureModel {
    private ScriptureModel() {}
    public static final Identifier TEX = Identifier.of("bbc", "textures/entity/scripture.png");
    static final float SCALE = 0.75f;
    /** {u, v, x0, y0, z0, sx, sy, sz} */
    private static final float[][] BOX = {
            {0, 0, -5f, -5f, 2f, 7f, 10f, 6f},
            {26, 0, -4f, 5f, 3f, 5f, 2f, 4f},
            {44, 0, -1.5f, 7f, 4f, 2f, 4f, 2f},
            {52, 0, -1f, 11f, 4.5f, 1f, 1.5f, 1f},
            {56, 0, -9f, 1f, 3f, 4f, 3f, 4f},
            {72, 0, -9f, -5f, 3f, 2f, 6f, 4f},
            {84, 0, -7f, -6f, 3.5f, 2f, 2f, 3f},
            {94, 0, -3.5f, -21f, 3f, 4f, 16f, 4f},
            {0, 20, -4f, -12f, 2.5f, 5f, 1f, 5f},
            {20, 20, -4f, -7f, 2.5f, 5f, 1f, 5f},
            {40, 20, -7f, -32f, 2f, 10f, 13f, 3f},
            {66, 20, -6f, -31f, 5f, 8f, 10f, 2f},
            {86, 20, -8f, -31f, 2f, 1f, 1.5f, 3f},
            {94, 20, -8f, -28f, 2f, 1f, 1.5f, 3f},
            {102, 20, -8f, -25f, 2f, 1f, 1.5f, 3f},
            {110, 20, -8f, -22f, 2f, 1f, 1.5f, 3f},
            {118, 20, -6f, -33f, 2f, 1.5f, 1f, 3f},
            {0, 36, -3f, -33f, 2f, 1.5f, 1f, 3f},
            {10, 36, 0f, -33f, 2f, 1.5f, 1f, 3f}
    };
    static final ModelPart PART = build();

    private static ModelPart build() {
        List<ModelPart.Cuboid> c = new ArrayList<>();
        for (float[] r : BOX)
            c.add(new ModelPart.Cuboid((int) r[0], (int) r[1], r[2], r[3], r[4], r[5], r[6], r[7], 0, 0, 0, false, 128, 128, EnumSet.allOf(Direction.class)));
        return new ModelPart(c, Map.of());
    }

    public static VertexConsumer buffer(VertexConsumerProvider vcp) { return vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(TEX)); }
    public static void render(MatrixStack ms, VertexConsumer vc, int light) {
        ms.push();
        ms.scale(SCALE / 16f, SCALE / 16f, SCALE / 16f);
        PART.render(ms, vc, light, OverlayTexture.DEFAULT_UV);
        ms.pop();
    }
}
