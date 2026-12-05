package bbc.client;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Quaternionf;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 손가락 사이에 낀 흑건 (3D 모델 BlackKeyModel). 주먹 아래로 칼날 셋이 부채꼴로 뻗음 — 날밑이 주먹에 걸리고 손잡이는 주먹 안.
 * 서버가 보내는 신호:
 *  "#hkeys:틱,자루,타락(0/1),손(0 오른 · 1 왼 · 2 양손)" — 던지기 직전 잠깐 (놓는 순간 사라지고 날아가는 흑건 이펙트로 이어짐)
 *  "#hkeys:hold" — 흑건 사수가 싸움 자세일 때 1초마다 (2.5초 소식 없으면 내려놓음)
 *  "#hkeys:off"
 * 3인칭 · 다른 사람 화면에서 보임 (1인칭 팔에는 안 그림)
 */
public class BlackKeyRender extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    /** {끝 시각 ms, 자루, 타락, 손} */
    private static final Map<Integer, long[]> TIMED = new ConcurrentHashMap<>();
    private static final Map<Integer, Long> HOLD = new ConcurrentHashMap<>();

    public static boolean handle(int id, String motion) {
        if (!motion.startsWith("#hkeys:")) return false;
        String a = motion.substring(7);
        if (a.equals("hold")) { HOLD.put(id, System.currentTimeMillis()); return true; }
        if (a.equals("off")) { HOLD.remove(id); TIMED.remove(id); return true; }
        try {
            String[] s = a.split(",");
            TIMED.put(id, new long[]{System.currentTimeMillis() + Long.parseLong(s[0]) * 50L, Long.parseLong(s[1]), Long.parseLong(s[2]), Long.parseLong(s[3])});
        } catch (RuntimeException ignored) { }
        return true;
    }
    public static void clear() { TIMED.clear(); HOLD.clear(); }

    /** 금속이 밤에 너무 어둡지 않게 (블록 빛 9 이상) */
    static int lit(int l) { int bl = Math.max((l >> 4) & 0xF, 9), sk = (l >> 20) & 0xF; return (bl << 4) | (sk << 20); }

    public BlackKeyRender(FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> ctx) { super(ctx); }

    @Override
    public void render(MatrixStack ms, VertexConsumerProvider vcp, int light, AbstractClientPlayerEntity player,
                       float limbAngle, float limbDistance, float tickDelta, float animationProgress, float headYaw, float headPitch) {
        int id = player.getId();
        if (player.isInvisible() || StoneSkin.is(id)) return;
        long now = System.currentTimeMillis();
        int n = 0, hand = 2; boolean dark = false;
        long[] t = TIMED.get(id);
        if (t != null) {
            if (now > t[0]) TIMED.remove(id);
            else { n = (int) t[1]; dark = t[2] == 1; hand = (int) t[3]; }
        }
        if (n == 0) {
            Long h = HOLD.get(id);
            if (h != null) { if (now - h > 2500) HOLD.remove(id); else n = 3; }
        }
        if (n <= 0) return;
        n = Math.min(n, 4);
        PlayerEntityModel<AbstractClientPlayerEntity> m = getContextModel();
        boolean slim = player.getSkinTextures().model() == SkinTextures.Model.SLIM;
        VertexConsumer vc = BlackKeyModel.buffer(vcp);
        int li = lit(light);
        if (hand != 1) fist(ms, vc, li, m.rightArm, BbcClient.bend(player, "rightArm"), slim ? -0.5f : -1f, -1, n, dark);
        if (hand != 0) fist(ms, vc, li, m.leftArm, BbcClient.bend(player, "leftArm"), slim ? 0.5f : 1f, 1, n, dark);
    }

    /** 팔 → (팔꿈치 굽힘) → 주먹 아래 → 자루마다 앞뒤로 벌려 부채꼴 */
    private static void fist(MatrixStack ms, VertexConsumer vc, int light, ModelPart arm, float[] bend, float fx, int side, int n, boolean dark) {
        ms.push();
        arm.rotate(ms);
        if (bend != null && bend[1] != 0f) {
            ms.translate(0, 4f / 16f, 0);
            float ax = -bend[0];
            ms.multiply(new Quaternionf().rotateAxis(bend[1], (float) Math.cos(ax), 0, (float) Math.sin(ax)));
            ms.translate(0, -4f / 16f, 0);
        }
        for (int k = 0; k < n; k++) {
            float u = n == 1 ? 0 : k / (float) (n - 1) - 0.5f;   // -0.5 뒤 … 0.5 앞
            ms.push();
            ms.translate(fx / 16f, 10.3f / 16f, -u * 1.9f / 16f);
            // 칼날(모델 -y)을 팔 아래(+y)로 뒤집고, 앞일수록 더 앞으로 젖힘 · 바깥으로 살짝
            ms.multiply(new Quaternionf().rotationX((float) Math.toRadians(180 - 18 - u * 26)).rotateZ((float) Math.toRadians(side * -7)));
            ms.scale(0.62f, 0.62f, 0.62f);
            BlackKeyModel.render(ms, vc, light, dark);
            ms.pop();
        }
        ms.pop();
    }
}
