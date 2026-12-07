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
 * 오른손에 든 '제7성전' (흑건 사수 각성). 팔뚝을 따라 붙어 주먹 앞으로 뻗음 — 팔을 내밀면 포신이 앞을 겨눔.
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
        // 주먹 (팔 끝 조금 위) 에 손잡이 · 팔 바깥쪽으로 살짝 띄움 (팔과 겹치지 않게) · 팔뚝 안쪽으로 2도 기울임
        ms.translate((slim ? -1.5f : -2f) / 16f, 9.0f / 16f, 0);
        ms.multiply(new Quaternionf().rotationZ((float) Math.toRadians(2)));
        ScriptureModel.render(ms, ScriptureModel.buffer(vcp), BlackKeyRender.lit(light));
        ms.pop();
    }
}
