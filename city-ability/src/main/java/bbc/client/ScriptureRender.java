package bbc.client;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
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
 * 오른손에 든 '제7성전' (흑건 사수 각성). 팔뚝 아래에 붙어 주먹 너머로 포구 — 팔을 내밀면 앞을 겨눔, 늘어뜨리면 거꾸로 쥐어 세움.
 * 서버 신호: "#scripture:hold" (각성 중 1초마다, 2.5초 소식 없으면 내려놓음) · "#scripture:off"
 */
public class ScriptureRender extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    private static final Map<Integer, Long> HOLD = new ConcurrentHashMap<>();

    public static boolean handle(int id, String motion) {
        if (!motion.startsWith("#scripture:")) return false;
        if (motion.endsWith("off")) HOLD.remove(id); else HOLD.put(id, System.currentTimeMillis());
        return true;
    }
    public static void clear() { HOLD.clear(); }
    public static boolean holds(int id) { Long h = HOLD.get(id); return h != null && System.currentTimeMillis() - h < 2500; }

    /** 팔뚝이 아래를 향하나 (모델 공간 y+ = 아래) */
    private static boolean hangs(ModelPart arm, float[] bend) {
        Quaternionf q = new Quaternionf().rotationZYX(arm.roll, arm.yaw, arm.pitch);
        if (bend != null && bend[1] != 0f) { float ax = -bend[0]; q.mul(new Quaternionf().rotateAxis(bend[1], (float) Math.cos(ax), 0, (float) Math.sin(ax))); }
        org.joml.Vector3f d = q.transform(new org.joml.Vector3f(0, 1, 0));
        return d.y > 0.55f;
    }

    public ScriptureRender(FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> ctx) { super(ctx); }

    @Override
    public void render(MatrixStack ms, VertexConsumerProvider vcp, int light, AbstractClientPlayerEntity player,
                       float limbAngle, float limbDistance, float tickDelta, float animationProgress, float headYaw, float headPitch) {
        int id = player.getId();
        if (player.isInvisible() || StoneSkin.is(id) || !holds(id)) return;
        PlayerEntityModel<AbstractClientPlayerEntity> m = getContextModel();
        boolean slim = player.getSkinTextures().model() == SkinTextures.Model.SLIM;
        ModelPart arm = m.rightArm;
        float[] bend = BbcClient.bend(player, "rightArm");
        ms.push();
        arm.rotate(ms);
        if (bend != null && bend[1] != 0f) {
            ms.translate(0, 4f / 16f, 0);
            float ax = -bend[0];
            ms.multiply(new Quaternionf().rotateAxis(bend[1], (float) Math.cos(ax), 0, (float) Math.sin(ax)));
            ms.translate(0, -4f / 16f, 0);
        }
        // 주먹 (팔 끝) 에 원점 · 무기는 팔뚝 아래로 붙어 포구가 주먹 너머로 (팔을 내밀면 앞을 겨눔)
        ms.translate((slim ? -0.5f : -1f) / 16f, 10f / 16f, 0);
        if (hangs(arm, bend)) {   // 팔을 늘어뜨리면 포구가 땅에 박히지 않게 거꾸로 쥠 (받은 그림처럼 어깨 쪽으로 세움)
            ms.multiply(new Quaternionf().rotationZ((float) Math.PI));
        }
        ScriptureModel.render(ms, ScriptureModel.buffer(vcp), BlackKeyRender.lit(light));
        ms.pop();
    }
}
