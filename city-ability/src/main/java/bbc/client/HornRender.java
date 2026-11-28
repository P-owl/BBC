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
 * 기둥 속 사내 · 바람: 이마 위 뿔 (참고: 받은 영상의 바람 기둥 사내 — 머리 감개 앞에서 곧게 솟아 끝이 살짝 뒤로 휘는 가늘고 긴 뿔, 뿌리에 금빛 테 · 초록 보석).
 * 9마디가 뿌리 → 끝으로 가늘어지며 앞으로 18° 섰다가 마디마다 뒤로 휨. 세 마디마다 짙은 고리 결. 머리를 따라감 (바람 직업 자세일 때)
 */
public class HornRender extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    private static final Identifier TEX = Identifier.of("bbc", "textures/entity/wind_horn.png");
    private static final int SEG = 9;
    private static final float SEG_LEN = 1.25f;
    private static final ModelPart[] SEGS = new ModelPart[SEG];
    private static final ModelPart COLLAR, GEM;
    static {
        for (int i = 0; i < SEG; i++) {
            float w = 2.1f * (1f - i / (float) (SEG + 1)) + 0.3f;
            int u = (i % 3 == 2) ? 8 : 0;   // 세 마디마다 짙은 고리
            SEGS[i] = part(u, 0, -w / 2, -SEG_LEN - 0.05f, -w / 2, w, SEG_LEN + 0.1f, w);
        }
        COLLAR = part(16, 0, -1.7f, -0.9f, -1.7f, 3.4f, 1.1f, 3.4f);
        GEM = part(24, 0, -0.5f, -0.75f, -2.05f, 1.0f, 0.8f, 0.5f);
    }
    private static ModelPart part(int u, int v, float x, float y, float z, float sx, float sy, float sz) {
        ModelPart.Cuboid c = new ModelPart.Cuboid(u, v, x, y, z, sx, sy, sz, 0, 0, 0, false, 32, 16, EnumSet.allOf(Direction.class));
        return new ModelPart(List.of(c), Map.of());
    }

    public HornRender(FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> ctx) { super(ctx); }

    @Override
    public void render(MatrixStack ms, VertexConsumerProvider vcp, int light, AbstractClientPlayerEntity player,
                       float limbAngle, float limbDistance, float tickDelta, float animationProgress, float headYaw, float headPitch) {
        if (!Anim.windHorn(player.getId()) || player.isInvisible()) return;
        VertexConsumer vc = vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(TEX));
        ms.push();
        getContextModel().head.rotate(ms);
        ms.translate(0, -7.7f / 16f, -3.0f / 16f);   // 이마 위 (머리 앞면 -4, 정수리 -8)
        COLLAR.render(ms, vc, light, OverlayTexture.DEFAULT_UV);
        GEM.render(ms, vc, light, OverlayTexture.DEFAULT_UV);
        ms.translate(0, -0.6f / 16f, 0);
        ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(18f));      // 앞으로 섬
        for (int i = 0; i < SEG; i++) {
            SEGS[i].render(ms, vc, light, OverlayTexture.DEFAULT_UV);
            ms.translate(0, -SEG_LEN / 16f, 0);
            ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-5.8f));  // 마디마다 뒤로 휨
        }
        ms.pop();
    }
}
