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
 * 모습 넷: "rifle", "pile", "blade", "base". 단위 1 = 1 픽셀 (× FSCALE[모습]). 원점 = 주먹, +y = 주먹 너머, +z = 팔 뒤 (팔을 내밀면 아래).
 */
public final class ScriptureModel {
    private ScriptureModel() {}
    public static final Identifier TEX = Identifier.of("bbc", "textures/entity/scripture.png");
    static final float[] FSCALE = {0.425f, 0.425f, 0.375f, 0.375f};
    /** 팔 바깥으로 (픽셀, 뒤집기 전에) */
    static final float OX = -2.5f;
    public static final String[] FORMS = {"rifle", "pile", "blade", "base"};
    /** 팔을 늘어뜨리면 거꾸로 쥐어 세우는 모습 */
    static final boolean[] FLIP = {true, true, true, false};
    static final float[] OY = {-16f, -30f, -15f, -22f};
    /** {폼, u, v, x0, y0, z0, sx, sy, sz, 피벗 x, y, z, pitch, yaw, roll (도)} — 돌린 부품은 피벗 둘레로 */
    private static final float[][] BOX = {
            {3, 0, 0, -12f, -4f, 8f, 24f, 46f, 22f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 92, 0, -14f, 6f, 6f, 2f, 30f, 20f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 136, 0, 12f, 6f, 6f, 2f, 30f, 20f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 180, 0, -8f, 0f, -2f, 12f, 26f, 20f, 0f, 0f, 0f, 0f, 0f, 0f},
            {2, 244, 0, -1.5f, 0.0f, -15.5f, 3f, 27f, 18f, 0f, 0f, 0f, 0f, 0f, 0f},
            {2, 286, 0, -1.5f, 80.0f, -8.5f, 3f, 32f, 13f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 318, 0, -1.5f, -27f, -15.5f, 3f, 27f, 18f, 0f, 6f, 20f, 16f, 0f, 0f},
            {3, 360, 0, -1.5f, -112f, -8.5f, 3f, 32f, 13f, 0f, 6f, 20f, 16f, 0f, 0f},
            {1, 392, 0, -6.8f, 18f, 5.4f, 9.6f, 34f, 9.2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 432, 0, -11f, 0f, 5f, 22f, 40f, 3f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 482, 0, -5.2f, 0f, 14.5f, 6.4f, 40f, 2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 0, 68, -6f, 2f, -14f, 12f, 30f, 12f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 48, 68, -6f, 28f, 0.4f, 8f, 32f, 8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {2, 80, 68, -1.5f, 22.0f, -20.5f, 3f, 18f, 22f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 130, 68, -1.5f, -40f, -20.5f, 3f, 18f, 22f, 0f, 6f, 20f, 16f, 0f, 0f},
            {0, 180, 68, -7.0f, 4f, 18f, 10f, 36f, 2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 204, 68, -8f, 0f, 0f, 12f, 34f, 3.0f, 0f, 0f, -5.2f, 12f, 0f, 0f},
            {0, 234, 68, -3.2f, 26f, -1.2f, 2.4f, 35.0f, 1.6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {2, 244, 68, -1.5f, 65.0f, -10.5f, 3f, 20f, 16f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 282, 68, -1.5f, -85f, -10.5f, 3f, 20f, 16f, 0f, 6f, 20f, 16f, 0f, 0f},
            {2, 320, 68, -1.5f, 36.0f, -21.5f, 3f, 14f, 20f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 366, 68, -1.5f, -50f, -21.5f, 3f, 14f, 20f, 0f, 6f, 20f, 16f, 0f, 0f},
            {1, 412, 68, -2.4f, -28f, -1.8f, 4.8f, 28f, 3.6f, -2f, 50f, 3.0f, 14.5f, 0f, 0f},
            {3, 430, 68, -3f, 0f, -3f, 6f, 26f, 6f, 0f, 4f, -14f, -20f, 0f, 0f},
            {0, 454, 68, -5.8f, -26f, 0f, 7.6f, 26f, 4.4f, 0f, 44f, 6.4f, -10f, 0f, 0f},
            {1, 480, 68, -5.2f, 0f, 16.5f, 6.4f, 28f, 2.5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 0, 110, -13f, 12f, 30f, 9f, 26f, 5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 28, 110, 4f, 12f, 30f, 9f, 26f, 5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {2, 56, 110, -1.5f, 56.0f, -11.5f, 3f, 15f, 15f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 92, 110, -1.5f, -71f, -11.5f, 3f, 15f, 15f, 0f, 6f, 20f, 16f, 0f, 0f},
            {0, 128, 110, -8.4f, 8f, 2f, 0.8f, 16f, 12f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 154, 110, 3.6f, 8f, 2f, 0.8f, 16f, 12f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 180, 110, -6f, 26f, 1.2f, 8f, 18f, 10f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 216, 110, -8.4f, 52f, 2.4f, 12.8f, 10f, 17.2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {2, 278, 110, -1.5f, 46.0f, -12.5f, 3f, 15f, 13f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 310, 110, -10f, 8f, 3f, 20f, 26f, 2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 354, 110, -16f, 22f, 12f, 3f, 14f, 14f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 388, 110, 13f, 22f, 12f, 3f, 14f, 14f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 422, 110, -1.5f, -61f, -12.5f, 3f, 15f, 13f, 0f, 6f, 20f, 16f, 0f, 0f},
            {1, 454, 110, -6f, 0f, 6f, 8f, 18f, 8.5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 0, 141, -5f, 6f, -2f, 10f, 22f, 5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 30, 141, -6.5f, 8f, -15f, 13f, 16f, 11f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 78, 141, -8f, -2.4f, -1.0f, 12f, 2.4f, 22.5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 148, 141, -11f, -10f, 6f, 22f, 6f, 20f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 232, 141, -6.4f, 1.0f, 6.8f, 0.6f, 16f, 6.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 248, 141, 1.8f, 1.0f, 6.8f, 0.6f, 16f, 6.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 264, 141, -8f, 30f, 24f, 16f, 14f, 9f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 314, 141, -9f, 40f, 14f, 18f, 5f, 16f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 382, 141, -2.5f, 30f, -30f, 5f, 5f, 16f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 424, 141, -2.5f, 16f, -33f, 5f, 16f, 4f, 0f, 0f, 0f, 0f, 0f, 0f},
            {2, 442, 141, -1.3f, 7.0f, -1.3000000000000007f, 2.6f, 16f, 2.6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 454, 141, -1.3f, -23f, -1.3000000000000007f, 2.6f, 16f, 2.6f, 0f, 6f, 20f, 16f, 0f, 0f},
            {3, 466, 141, -5f, 47f, 17f, 10f, 9f, 9f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 0, 168, -7.2f, 60f, -1.2f, 10.4f, 6f, 10.4f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 44, 168, -5.2f, 0f, 19.0f, 6.4f, 14f, 2.5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 64, 168, -8.8f, 62f, 4.4f, 13.6f, 4f, 12.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 118, 168, -3.2f, 71.2f, 8.2f, 2.4f, 12f, 4.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 134, 168, -3.5f, 20f, -5f, 7f, 7f, 10f, 0f, 4f, -14f, -20f, 0f, 0f},
            {0, 168, 168, -7.6f, 26f, 1.2f, 11.2f, 6f, 9.2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 212, 168, -6.6f, 28f, 5.2f, 0.8f, 14f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 218, 168, 1.8f, 28f, 5.2f, 0.8f, 14f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 224, 168, -3.8f, 71.2f, 8.8f, 3.6f, 12f, 3.6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 240, 168, -3.5f, 56f, 18.5f, 7f, 9f, 6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 266, 168, -4f, 53.2f, -4f, 4f, 6.4f, 6.4f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 288, 168, -7f, 45f, 16f, 14f, 2f, 12f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 340, 168, -1f, 65f, 23.5f, 2f, 12f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 348, 168, -7f, 13f, -15.5f, 14f, 1.5f, 12f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 400, 168, -2f, -10f, -1.3f, 4f, 10f, 2.6f, -2f, 55.6f, -9.2f, 10f, 0f, 0f},
            {1, 414, 168, -2.6f, -28f, -3.8f, 5.2f, 6f, 6.4f, -2f, 50f, 3.0f, 14.5f, 0f, 0f},
            {1, 440, 168, -6.4f, 1.0f, -0.4f, 1.6f, 11.0f, 1.6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 448, 168, -6.4f, 0f, -0.8f, 1.6f, 10.6f, 1.6f, 0f, 11.6f, 0.4f, 31f, 0f, 0f},
            {1, 456, 168, 0.8f, 1.0f, -0.4f, 1.6f, 11.0f, 1.6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 464, 168, 0.8f, 0f, -0.8f, 1.6f, 10.6f, 1.6f, 0f, 11.6f, 0.4f, 31f, 0f, 0f},
            {1, 472, 168, -5.6f, -3.6f, 5.2f, 7.2f, 1.2f, 10f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 0, 185, -2f, 65f, 19.5f, 4f, 8f, 4f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 16, 185, -18f, 26f, 16f, 2f, 6f, 6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 32, 185, -2.5f, 14f, -33f, 5f, 3f, 9f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 60, 185, -5.2f, -2.4f, 6f, 6.4f, 2.4f, 7.2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 90, 185, -7.0f, 18f, 10.4f, 10f, 6f, 4.6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 120, 185, -7.2f, 26f, 5.0f, 10.4f, 0.8f, 10f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 162, 185, -7.2f, 42f, 5.0f, 10.4f, 0.8f, 10f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 204, 185, -4.4f, 66.8f, 7.4f, 4.8f, 3.2f, 6.4f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 228, 185, -5.2f, 54f, 19.6f, 6.4f, 8f, 2.4f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 248, 185, -5.2f, 46f, 0.8f, 6.4f, 6f, 4.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 272, 185, -5.8f, -0.8f, 5.4f, 7.6f, 0.8f, 8.4f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 306, 185, -6.3f, 43.0f, 0f, 8.6f, 0.8f, 9.0f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 342, 185, -7.6f, 50f, 0.8f, 11.2f, 8f, 2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 370, 185, -4f, 54.4f, -10f, 4f, 4f, 6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 390, 185, -5.2f, 66.8f, 8.2f, 6.4f, 3.2f, 4.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 414, 185, -2f, -1.2f, 0f, 4f, 2.4f, 5.2f, -2f, 37.0f, -1.2f, -25f, 0f, 0f},
            {0, 434, 185, -4f, 62f, 9.2f, 4f, 3.2f, 3.2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 450, 185, -5.4f, 66f, 1.6f, 4.8f, 3.0f, 4.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 470, 185, -2.4f, -12.8f, -2f, 4.8f, 3.2f, 4f, -2f, 55.6f, -9.2f, 10f, 0f, 0f},
            {1, 488, 185, -6.4f, 0f, 0f, 1.6f, 1.6f, 6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 0, 197, 0.8f, 0f, 0f, 1.6f, 1.6f, 6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 16, 197, -8.9f, 57.2f, 5.2f, 0.5f, 4.8f, 2.6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 24, 197, -8.9f, 57.2f, 12.2f, 0.5f, 4.8f, 2.6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 32, 197, 4.4f, 57.2f, 5.2f, 0.5f, 4.8f, 2.6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 40, 197, 4.4f, 57.2f, 12.2f, 0.5f, 4.8f, 2.6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 48, 197, -1f, 73f, 20.5f, 2f, 6f, 2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 56, 197, -6.5f, 32f, 3.0f, 0.6f, 6f, 0.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 60, 197, -4.8f, 69.0f, 2.2f, 3.6f, 3.0f, 3.6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 76, 197, -6.8f, 62f, 2f, 9.6f, 4f, 2.4f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 102, 197, -6.8f, 62f, 17.2f, 9.6f, 4f, 2.4f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 128, 197, -6f, 66f, 7.6f, 1.6f, 0.8f, 6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 144, 197, 0.4f, 66f, 7.6f, 1.6f, 0.8f, 6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 160, 197, -6.4f, 36f, 16f, 8.8f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 182, 197, -4.2f, 72f, 2.8f, 2.4f, 2.4f, 2.4f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 194, 197, -4f, 70f, 8.6f, 4f, 1.2f, 4f, 0f, 0f, 0f, 0f, 0f, 0f},
            {2, 210, 197, -1.8f, 7.0f, -1.8000000000000007f, 3.6f, 1.5f, 3.6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {2, 226, 197, -1.8f, 21.5f, -1.8000000000000007f, 3.6f, 1.5f, 3.6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 242, 197, -1.8f, -8.5f, -1.8000000000000007f, 3.6f, 1.5f, 3.6f, 0f, 6f, 20f, 16f, 0f, 0f},
            {3, 258, 197, -1.8f, -23f, -1.8000000000000007f, 3.6f, 1.5f, 3.6f, 0f, 6f, 20f, 16f, 0f, 0f},
            {1, 274, 197, -3.0f, 83.2f, 9.6f, 2f, 3.0f, 2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 282, 197, -3.6f, 58f, 22f, 3.2f, 3.0f, 2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {2, 294, 197, -1.6f, 10.0f, -1.6000000000000014f, 3.2f, 1f, 3.2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {2, 310, 197, -1.6f, 18.5f, -1.6000000000000014f, 3.2f, 1.0f, 3.2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {3, 326, 197, -1.6f, -11f, -1.6000000000000014f, 3.2f, 1f, 3.2f, 0f, 6f, 20f, 16f, 0f, 0f},
            {3, 342, 197, -1.6f, -19.5f, -1.6000000000000014f, 3.2f, 1.0f, 3.2f, 0f, 6f, 20f, 16f, 0f, 0f},
            {0, 358, 197, -5.0f, 58.4f, 8.4f, 2f, 1.6f, 2f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 366, 197, -3.0f, 62.6f, -2.6f, 2f, 2f, 1.6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 374, 197, -4.5f, 74.4f, 2.5f, 3.0f, 1.0f, 3.0f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 386, 197, -8.8f, -4f, -1.0f, 1.8f, 1.6f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 394, 197, 3.0f, -4f, -1.0f, 1.8f, 1.6f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 402, 197, -8.8f, -4f, 3.0f, 1.8f, 1.6f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 410, 197, 3.0f, -4f, 3.0f, 1.8f, 1.6f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 418, 197, -8.8f, -4f, 7.0f, 1.8f, 1.6f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 426, 197, 3.0f, -4f, 7.0f, 1.8f, 1.6f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 434, 197, -8.8f, -4f, 11.0f, 1.8f, 1.6f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 442, 197, 3.0f, -4f, 11.0f, 1.8f, 1.6f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 450, 197, -8.8f, -4f, 15.0f, 1.8f, 1.6f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 458, 197, 3.0f, -4f, 15.0f, 1.8f, 1.6f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 466, 197, -8.8f, -4f, 19.0f, 1.8f, 1.6f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 474, 197, 3.0f, -4f, 19.0f, 1.8f, 1.6f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 482, 197, -7.0f, -4f, -2.6f, 1.8f, 1.6f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 490, 197, -3.0f, -4f, -2.6f, 1.8f, 1.6f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 498, 197, 1.0f, -4f, -2.6f, 1.8f, 1.6f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 0, 205, -7.0f, -4f, 21.2f, 1.8f, 1.6f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 8, 205, -3.0f, -4f, 21.2f, 1.8f, 1.6f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 16, 205, 1.0f, -4f, 21.2f, 1.8f, 1.6f, 1.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 24, 205, -2.8f, 40f, 0.2f, 1.6f, 1.6f, 0.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {0, 30, 205, -2.8f, 54f, 0.2f, 1.6f, 1.6f, 0.8f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 36, 205, -6f, 66f, 6f, 8f, 0.8f, 1.6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 56, 205, -6f, 66f, 13.6f, 8f, 0.8f, 1.6f, 0f, 0f, 0f, 0f, 0f, 0f},
            {1, 76, 205, -2.4f, 86.2f, 10.2f, 0.8f, 2f, 0.8f, 0f, 0f, 0f, 0f, 0f, 0f}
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
                    c.add(new ModelPart.Cuboid((int) r[1], (int) r[2], r[3], r[4], r[5], r[6], r[7], r[8], 0, 0, 0, false, 512, 512, EnumSet.allOf(Direction.class)));
                } else {
                    ModelPart k = new ModelPart(List.of(new ModelPart.Cuboid((int) r[1], (int) r[2], r[3], r[4], r[5], r[6], r[7], r[8], 0, 0, 0, false, 512, 512, EnumSet.allOf(Direction.class))), Map.of());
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
        form = Math.max(0, Math.min(PART.length - 1, form));
        ms.scale(FSCALE[form], FSCALE[form], FSCALE[form]);   // ModelPart 는 픽셀 단위 (안에서 /16)
        ms.translate(0, OY[form] / 16f, 0);
        PART[form].render(ms, vc, light, OverlayTexture.DEFAULT_UV);
        ms.pop();
    }
}
