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
 * 단위 1 = 1 픽셀. 원점 = 주먹, +y = 포구 쪽 (주먹 너머), -z = 팔 쪽, +z = 아래 (말뚝 · D자 손잡이).
 */
public final class ScriptureModel {
    private ScriptureModel() {}
    public static final Identifier TEX = Identifier.of("bbc", "textures/entity/scripture.png");
    /** {u, v, x0, y0, z0, sx, sy, sz} */
    private static final float[][] BOX = {
            {0, 0, -2.5f, -6f, 3f, 5f, 16f, 6f},
            {22, 0, -2f, -5f, 2f, 4f, 14f, 1f},
            {32, 0, -3.5f, -5f, 3f, 1f, 14f, 4f},
            {42, 0, 2.5f, -5f, 3f, 1f, 14f, 4f},
            {52, 0, -3f, -9f, 2.5f, 6f, 3f, 7f},
            {78, 0, -3f, 10f, 2.5f, 6f, 2f, 7f},
            {104, 0, -1.5f, 12f, 4.5f, 3f, 5f, 3f},
            {0, 22, -2f, 17f, 4f, 4f, 1f, 4f},
            {16, 22, -1f, 8f, 9f, 2f, 9f, 2f},
            {24, 22, -0.5f, 17f, 9.5f, 1f, 2f, 1f},
            {28, 22, -1f, 0f, 9f, 2f, 1.5f, 3f},
            {38, 22, -1f, 5f, 9f, 2f, 1.5f, 3f},
            {48, 22, -1f, 0f, 12f, 2f, 6.5f, 1f},
            {54, 22, -2f, -5.0f, 9f, 4f, 1f, 1.5f},
            {66, 22, -2f, -2.5f, 9f, 4f, 1f, 1.5f}
    };
    static final ModelPart PART = build();

    private static ModelPart build() {
        List<ModelPart.Cuboid> c = new ArrayList<>();
        for (float[] r : BOX)
            c.add(new ModelPart.Cuboid((int) r[0], (int) r[1], r[2], r[3], r[4], r[5], r[6], r[7], 0, 0, 0, false, 128, 64, EnumSet.allOf(Direction.class)));
        return new ModelPart(c, Map.of());
    }

    public static VertexConsumer buffer(VertexConsumerProvider vcp) { return vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(TEX)); }
    public static void render(MatrixStack ms, VertexConsumer vc, int light) {
        ms.push();
        ms.scale(1f / 16f, 1f / 16f, 1f / 16f);
        PART.render(ms, vc, light, OverlayTexture.DEFAULT_UV);
        ms.pop();
    }
}
