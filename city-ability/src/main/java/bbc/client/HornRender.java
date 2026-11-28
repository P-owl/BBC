package bbc.client;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.RotationAxis;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;

/**
 * 기둥 속 사내 · 바람: 이마의 작은 뿔 (참고: 받은 피규어 · 영상 — 이마 가운데에서 앞으로 짧게 나온, 마디진 송곳 모양 뿔).
 * 평소엔 집어넣고, 뿔을 쓰는 각성 · 궁극기 동안만 3틱에 걸쳐 튀어나옴 (각성 26틱부터 · 궁극기 내내). 4마디가 작아지며 앞으로 살짝 위를 봄
 */
public class HornRender extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    private static final Identifier TEX = Identifier.of("bbc", "textures/entity/wind_horn.png");
    private static final float[] W = {1.5f, 1.15f, 0.8f, 0.45f};
    private static final float SEG_LEN = 0.75f;
    private static final ModelPart[] SEGS = new ModelPart[W.length];
    private static final ModelPart BASE;
    static {
        for (int i = 0; i < W.length; i++) SEGS[i] = part(i % 2 == 0 ? 0 : 8, 0, -W[i] / 2, -SEG_LEN - 0.04f, -W[i] / 2, W[i], SEG_LEN + 0.08f, W[i]);
        BASE = part(16, 0, -1.1f, -0.5f, -1.1f, 2.2f, 0.5f, 2.2f);
    }
    private static ModelPart part(int u, int v, float x, float y, float z, float sx, float sy, float sz) {
        ModelPart.Cuboid c = new ModelPart.Cuboid(u, v, x, y, z, sx, sy, sz, 0, 0, 0, false, 32, 16, EnumSet.allOf(Direction.class));
        return new ModelPart(List.of(c), Map.of());
    }

    public HornRender(FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> ctx) { super(ctx); }

    /** 뿔이 나온 정도 (0 집어넣음 → 1) */
    static float out(int id, float delta) {
        if (!Anim.windHorn(id)) return 0f;
        String mo = Anim.lastMotion(id);
        float age = Anim.motionAge(id, delta);
        float from, to;
        if ("pw_awaken".equals(mo)) { from = 26; to = 64; }
        else if ("pw_ult".equals(mo)) { from = 0; to = 170; }
        else return 0f;
        if (age < from || age > to) return 0f;
        return Math.min(1f, (age - from) / 3f) * Math.min(1f, (to - age) / 4f);
    }

    @Override
    public void render(MatrixStack ms, VertexConsumerProvider vcp, int light, AbstractClientPlayerEntity player,
                       float limbAngle, float limbDistance, float tickDelta, float animationProgress, float headYaw, float headPitch) {
        float g = out(player.getId(), tickDelta);
        if (g <= 0.01f || player.isInvisible()) return;
        VertexConsumer vc = vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(TEX));
        ms.push();
        getContextModel().head.rotate(ms);
        ms.translate(0, -6.3f / 16f, -4.0f / 16f);                     // 이마 가운데, 얼굴 앞면
        ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(68f));       // 앞으로 (살짝 위를 봄)
        ms.scale(g, g, g);                                               // 이마에서 튀어나옴
        BASE.render(ms, vc, light, OverlayTexture.DEFAULT_UV);
        ms.translate(0, -0.4f / 16f, 0);
        for (int i = 0; i < SEGS.length; i++) {
            SEGS[i].render(ms, vc, light, OverlayTexture.DEFAULT_UV);
            ms.translate(0, -SEG_LEN / 16f, 0);
            ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-4f));
        }
        ms.pop();
    }
}
