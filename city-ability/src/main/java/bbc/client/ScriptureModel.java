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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * '제7성전' (흑건 사수 각성 무기) — tools/gen_scripture.py 가 만듦 (고치지 말고 다시 만들 것).
 * 모습 넷: "rifle", "pile", "blade", "base". 단위 1 = 1 픽셀 (× SCALE). 원점 = 주먹, +y = 주먹 너머, +z = 팔 뒤 (팔을 내밀면 아래).
 */
public final class ScriptureModel {
    private ScriptureModel() {}
    public static final Identifier TEX = Identifier.of("bbc", "textures/entity/scripture.png");
    static final float SCALE = 0.95f;
    /** 팔 바깥으로 (픽셀, 뒤집기 전에) */
    static final float OX = -2.5f;
    public static final String[] FORMS = {"rifle", "pile", "blade", "base"};
    /** 팔을 늘어뜨리면 거꾸로 쥐어 세우는 모습 */
    static final boolean[] FLIP = {true, true, false, true};
    static final float[] OY = {-6f, -6f, 0f, 4f};
    /** {폼, u, v, x0, y0, z0, sx, sy, sz, 피벗 x, y, z, pitch, yaw, roll (도)} — 돌린 부품은 피벗 둘레로 */
    private static final float[][] BOX = {
            {0, 0, 0, -3.5f, -6f, 0f, 5f, 10f, 9f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 28, 0, -3.5f, 4f, 1.5f, 5f, 2f, 7f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 52, 0, -3f, -7f, 1f, 4f, 1f, 7f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 74, 0, -3f, -6f, 9f, 4f, 8f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 86, 0, -2f, -7.5f, 3.5f, 2f, 1f, 2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 94, 0, -3f, 6f, 2f, 4f, 18f, 5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 112, 0, -2.5f, 6f, 7f, 3f, 11f, 2.5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 124, 0, -2.5f, 9f, 9.5f, 3f, 6f, 1f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 132, 0, -2f, 6f, 1f, 2f, 18f, 1f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 138, 0, -3.5f, 24f, 1.5f, 5f, 2f, 6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 160, 0, -3f, 23f, 7.5f, 4f, 3f, 3f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 174, 0, -2.5f, 26f, 3f, 3f, 2f, 3f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 186, 0, -2f, 28f, 3.5f, 2f, 2f, 2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 194, 0, -1.75f, 30f, 3.75f, 1.5f, 1f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 202, 0, -3f, 0f, 3f, 4f, 26f, 6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 222, 0, -2.5f, 8f, 9f, 3f, 16f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 0, 32, -3.5f, 4f, 2f, 5f, 14f, 7.5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 26, 32, -3.75f, 8f, 1.75f, 5.5f, 1f, 8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 54, 32, -3.75f, 14f, 1.75f, 5.5f, 1f, 8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 82, 32, -1.5f, 17f, -1f, 1f, 1f, 3f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 90, 32, -1.5f, 17f, -2f, 1f, 8f, 1f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 94, 32, -1.5f, 24f, -2f, 1f, 1f, 5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 106, 32, -5f, 26f, -1f, 8f, 1.5f, 12f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 146, 32, -2.5f, 27.5f, 3f, 3f, 1f, 4f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 160, 32, -2f, 28.5f, 4f, 2f, 6f, 2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 168, 32, -1.5f, 34.5f, 4.5f, 1f, 2f, 1f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 172, 32, -2f, 0f, -6f, 2f, 2f, 9f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 194, 32, -2f, 2f, -7f, 2f, 2.5f, 2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 202, 32, -2.5f, -12f, -1f, 3f, 12f, 2.5f, 0f, 13f, 2f, 14f, 0f, 0f},
            {1, 214, 32, -1.5f, 7f, 0.5f, 1f, 2f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 220, 32, -2f, 26f, -2f, 2f, 1.5f, 1f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 226, 32, -2f, 26f, 11f, 2f, 1.5f, 1f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 232, 32, -6f, 26f, 1f, 1f, 1.5f, 1f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 236, 32, 3f, 26f, 1f, 1f, 1.5f, 1f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 240, 32, -6f, 26f, 8f, 1f, 1.5f, 1f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 244, 32, 3f, 26f, 8f, 1f, 1.5f, 1f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 248, 32, -6f, 26f, 4.5f, 1f, 1.5f, 1f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 252, 32, 3f, 26f, 4.5f, 1f, 1.5f, 1f, 0f, 0f, 0f, 0f, 0f, 0f},
            {2, 0, 54, -2f, -4f, 3f, 2f, 5f, 3f, 0f, 0f, 0f, 0f, 0f, 0f},
            {2, 10, 54, -2.25f, -5f, 2.75f, 2.5f, 1f, 3.5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {2, 24, 54, -2.5f, 1f, 1f, 3f, 1.5f, 8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {2, 46, 54, -1.5f, 2.5f, 1.5f, 1f, 24f, 6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {2, 60, 54, -1.5f, 26.5f, 2.5f, 1f, 6f, 4f, 0f, 0f, 0f, 0f, 0f, 0f},
            {2, 70, 54, -1.5f, 32.5f, 4f, 1f, 3f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {2, 76, 54, -1.7f, 3f, 6.6f, 1.4f, 14f, 0.6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {2, 82, 54, -1.5f, 0f, -0.7f, 1f, 5f, 1.4f, 0f, 4f, 2f, -40f, 0f, 0f},
            {2, 88, 54, -1.5f, 0f, -0.7f, 1f, 8f, 1.4f, 0f, 8f, 2f, -40f, 0f, 0f},
            {2, 94, 54, -1.5f, 0f, -0.7f, 1f, 10f, 1.4f, 0f, 12f, 2f, -40f, 0f, 0f},
            {2, 100, 54, -1.5f, 0f, -0.7f, 1f, 10f, 1.4f, 0f, 16f, 2f, -40f, 0f, 0f},
            {2, 106, 54, -1.5f, 0f, -0.7f, 1f, 9f, 1.4f, 0f, 20f, 2f, -40f, 0f, 0f},
            {2, 112, 54, -1.5f, 0f, -0.7f, 1f, 7f, 1.4f, 0f, 24f, 2f, -40f, 0f, 0f},
            {2, 118, 54, -1.5f, 0f, -0.7f, 1f, 5f, 1.4f, 0f, 28f, 2f, -40f, 0f, 0f},
            {3, 124, 54, -4f, -6f, 2f, 6f, 14f, 7f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 150, 54, -3.5f, -4f, 9f, 5f, 10f, 2.5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 166, 54, -3.5f, -9f, 3f, 5f, 3f, 5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 186, 54, -3.5f, 8f, 2.5f, 5f, 2f, 6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 208, 54, -2f, 10f, 4f, 2f, 7f, 2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 216, 54, -1.5f, 17f, 4.5f, 1f, 4f, 1f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 220, 54, -3f, -5f, -3f, 2f, 3f, 5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 234, 54, -3.5f, -5.5f, -4.5f, 3f, 4f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 244, 54, -3f, 1f, -2f, 2f, 2.5f, 4f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 0, 84, -3.5f, 0.5f, -3.5f, 3f, 3.5f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 10, 84, -5f, 1f, 5f, 1.5f, 3f, 3f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 20, 84, -0.6f, -30f, -0.9f, 1.2f, 30f, 1.8f, -4f, 4f, 3f, 32f, -40f, 0f},
            {3, 28, 84, -0.6f, -27f, -0.9f, 1.2f, 27f, 1.8f, -4f, 2f, 3f, 22f, -40f, 0f},
            {3, 36, 84, -0.6f, -23f, -0.9f, 1.2f, 23f, 1.8f, -4f, 0f, 3f, 12f, -40f, 0f},
            {3, 44, 84, -0.6f, -19f, -0.9f, 1.2f, 19f, 1.8f, -4f, -2f, 3f, 2f, -40f, 0f},
            {3, 52, 84, -0.6f, -15f, -0.9f, 1.2f, 15f, 1.8f, -4f, -4f, 3f, -8f, -40f, 0f},
            {3, 60, 84, -0.7f, -30f, -1.2f, 1.4f, 30f, 2.4f, -4f, 5f, 3f, 40f, -40f, 0f},
            {3, 70, 84, -0.5f, -12f, -0.7f, 1f, 12f, 1.4f, -1f, 4f, 9f, -50f, 30f, 0f},
            {3, 76, 84, -0.5f, -9f, -0.7f, 1f, 9f, 1.4f, -1f, 0f, 9f, -66f, 30f, 0f}
    };
    static final ModelPart[] PART = build();

    private static ModelPart[] build() {
        ModelPart[] out = new ModelPart[FORMS.length];
        for (int f = 0; f < FORMS.length; f++) {
            List<ModelPart.Cuboid> c = new ArrayList<>();
            Map<String, ModelPart> kids = new HashMap<>();
            for (float[] r : BOX) {
                if ((int) r[0] != f) continue;
                if (r[12] == 0 && r[13] == 0 && r[14] == 0) {
                    c.add(new ModelPart.Cuboid((int) r[1], (int) r[2], r[3], r[4], r[5], r[6], r[7], r[8], 0, 0, 0, false, 256, 256, EnumSet.allOf(Direction.class)));
                } else {
                    ModelPart k = new ModelPart(List.of(new ModelPart.Cuboid((int) r[1], (int) r[2], r[3], r[4], r[5], r[6], r[7], r[8], 0, 0, 0, false, 256, 256, EnumSet.allOf(Direction.class))), Map.of());
                    k.setPivot(r[9], r[10], r[11]);
                    k.setAngles((float) Math.toRadians(r[12]), (float) Math.toRadians(r[13]), (float) Math.toRadians(r[14]));
                    kids.put("k" + kids.size(), k);
                }
            }
            out[f] = new ModelPart(c, kids);
        }
        return out;
    }

    public static int form(String name) { for (int i = 0; i < FORMS.length; i++) if (FORMS[i].equals(name)) return i; return -1; }
    public static VertexConsumer buffer(VertexConsumerProvider vcp) { return vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(TEX)); }
    public static void render(MatrixStack ms, VertexConsumer vc, int light, int form) {
        ms.push();
        ms.scale(SCALE, SCALE, SCALE);   // ModelPart 는 픽셀 단위 (안에서 /16)
        form = Math.max(0, Math.min(PART.length - 1, form));
        ms.translate(0, OY[form] / 16f, 0);
        PART[form].render(ms, vc, light, OverlayTexture.DEFAULT_UV);
        ms.pop();
    }
}
