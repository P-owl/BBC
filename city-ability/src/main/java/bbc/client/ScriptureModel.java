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
 * 단위 1 = 1 픽셀. 원점 = 주먹 (손잡이), +y = 팔 아래 (주먹 앞으로 뻗는 쪽, 끝에 말뚝).
 */
public final class ScriptureModel {
    private ScriptureModel() {}
    public static final Identifier TEX = Identifier.of("bbc", "textures/entity/scripture.png");
    /** {u, v, x0, y0, z0, sx, sy, sz} */
    private static final float[][] BOX = {
            {0, 0, -2f, -4f, -3f, 4f, 26f, 6f},
            {24, 0, -3f, 22f, -4f, 6f, 3f, 8f},
            {24, 12, -2.5f, -7f, -3.5f, 5f, 3f, 7f},
            {56, 0, -1f, 25f, -1f, 2f, 10f, 2f},
            {66, 0, -0.5f, 35f, -0.5f, 1f, 3f, 1f},
            {72, 0, -3f, 2f, -1.5f, 1f, 14f, 3f},
            {82, 0, 2f, 2f, -1.5f, 1f, 14f, 3f}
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
