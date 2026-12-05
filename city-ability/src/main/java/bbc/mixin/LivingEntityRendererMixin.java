package bbc.mixin;

import bbc.client.CombatHudBridge;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 몬스터 피격 자세: 모델 각도가 다 정해진 직후(setAngles 다음)에 덧씌운다. 플레이어는 playerAnimator 가 맡으니 뺀다 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity, M extends EntityModel<T>> {
    @Shadow protected M model;

    @Inject(method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/entity/model/EntityModel;setAngles(Lnet/minecraft/entity/Entity;FFFFF)V", shift = At.Shift.AFTER))
    private void bbc$hurtPose(T entity, float yaw, float delta, MatrixStack matrices, VertexConsumerProvider vcp, int light, CallbackInfo ci) {
        if (entity instanceof PlayerEntity) return;
        if (model instanceof BipedEntityModel<?> b) CombatHudBridge.pose(entity, b, delta);
    }

    /** 체술 세례영창: 땅에 박힌 대상을 등을 대고 눕힘 (머리가 등 뒤쪽 = 시전자 쪽으로) */
    @Inject(method = "setupTransforms", at = @At("TAIL"), require = 0)
    private void bbc$pinned(T entity, MatrixStack matrices, float animationProgress, float bodyYaw, float tickDelta, float scale, CallbackInfo ci) {
        if (!bbc.client.Pinned.is(entity.getId())) return;
        matrices.translate(0, 0.22, 0);
        matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotationDegrees(90));
    }

    /** 탄생 장면 · 해를 등진 컷: 시전자 몸을 거의 검게 (빛 앞 역광 실루엣). 먼저 그리는 엔티티를 기억해 두고 빛 값만 바꿈 */
    private static int bbc$drawing = -1;
    @Inject(method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("HEAD"), require = 0)
    private void bbc$remember(T entity, float yaw, float delta, MatrixStack matrices, VertexConsumerProvider vcp, int light, CallbackInfo ci) { bbc$drawing = entity.getId(); }

    @ModifyVariable(method = "render(Lnet/minecraft/entity/LivingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/entity/model/EntityModel;setAngles(Lnet/minecraft/entity/Entity;FFFFF)V"), argsOnly = true, ordinal = 0, require = 0)
    private int bbc$silhouette(int light) { return bbc.client.Cutscene.silhouette(bbc$drawing) ? 0 : light; }
}
