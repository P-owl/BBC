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
 * 오른손에 든 '제7성전' (흑건 사수 각성) — 기술마다 모습이 바뀜 (총 · 말뚝 · 칼 · 본디 모습, ScriptureModel). 팔을 내밀면 앞을 겨눔.
 * 서버 신호: "#scripture:hold" (각성 중 1초마다, 2.5초 소식 없으면 내려놓음) · "#scripture:<모습>" · "#scripture:off"
 */
public class ScriptureRender extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    private static final Map<Integer, Long> HOLD = new ConcurrentHashMap<>();

    private static final Map<Integer, String> FORM = new ConcurrentHashMap<>();

    /** "#scripture:hold" (모습 그대로) · "#scripture:off" · "#scripture:<모습>" (rifle · pile · blade · base — 바꾸고 듦) */
    public static boolean handle(int id, String motion) {
        if (!motion.startsWith("#scripture:")) return false;
        String a = motion.substring("#scripture:".length());
        if (a.equals("off")) { HOLD.remove(id); FORM.remove(id); return true; }
        if (ScriptureModel.form(a) >= 0) FORM.put(id, a);
        HOLD.put(id, System.currentTimeMillis());
        return true;
    }
    public static void clear() { HOLD.clear(); FORM.clear(); }

    /** 팔뚝이 아래를 향하나 (모델 공간 y+ = 아래) */
    private static boolean hangs(ModelPart arm, float[] bend) {
        Quaternionf q = new Quaternionf().rotationZYX(arm.roll, arm.yaw, arm.pitch);
        if (bend != null && bend[1] != 0f) { float ax = -bend[0]; q.mul(new Quaternionf().rotateAxis(bend[1], (float) Math.cos(ax), 0, (float) Math.sin(ax))); }
        org.joml.Vector3f d = q.transform(new org.joml.Vector3f(0, 1, 0));
        // 늘어뜨린 팔만 (아래로 + 앞으로 별로 안 나감). 앞 아래를 겨누는 팔(공중 포격 · 내리찍기 · 질주)은 그대로 — 전엔 이때도 뒤집혀 총구가 위·뒤로 갔음 (게임 촬영)
        return d.y > 0.55f && d.z > -0.38f;
    }
    public static boolean holds(int id) { Long h = HOLD.get(id); return h != null && System.currentTimeMillis() - h < ShotRig.holdMs(); }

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
        // 주먹 (팔 끝) 에 원점 (팔 바깥으로 조금) · 모습마다 다른 무기. 총 · 말뚝 · 본디 모습은 팔을 늘어뜨리면 거꾸로 쥐어 세움 (받은 그림처럼)
        int form = Math.max(0, ScriptureModel.form(FORM.getOrDefault(id, "rifle")));
        ms.translate((slim ? -0.5f : -1f) / 16f + ScriptureModel.OX / 16f, 10f / 16f, 0);
        if (ScriptureModel.FLIP[form] && hangs(arm, bend)) ms.multiply(new Quaternionf().rotationZ((float) Math.PI));
        ScriptureModel.render(ms, ScriptureModel.buffer(vcp), BlackKeyRender.lit(light), form);
        ms.pop();
    }
}
