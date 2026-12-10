package bbc.mixin;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** YSM 이 플레이어를 그릴 때 넘기는 버퍼 공급자를 감쌈 (bbc.client.ysm.YsmWindow) — YSM 이 깔려 있을 때만 */
@Mixin(EntityRenderDispatcher.class)
public abstract class YsmRenderMixin {
    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, require = 0)
    private VertexConsumerProvider bbc$ysmWindow(VertexConsumerProvider vcp, Entity entity) {
        if (!(entity instanceof AbstractClientPlayerEntity p) || !bbc.client.ysm.YsmProbe.ON || !bbc.client.ysm.YsmProbe.ysm()) return vcp;
        Object renderer = ((EntityRenderDispatcher) (Object) this).getRenderer(entity);
        return new bbc.client.ysm.YsmWindow(vcp, () -> bbc.client.ysm.YsmProbe.onWindow(p, renderer));
    }
}
