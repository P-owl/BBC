package bbc.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 받는 피해 감소 (장비 옵션 · 유물 · 임플란트 · 소모품) — 방어구 · 저항 계산 뒤 마지막에 곱함 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityDamageMixin {
    @Inject(method = "modifyAppliedDamage", at = @At("RETURN"), cancellable = true, require = 0)
    private void bbc$taken(DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.getWorld().isClient) return;
        float m = bbc.item.Bonus.taken(self, source);
        if (m != 1f) cir.setReturnValue(cir.getReturnValue() * m);
    }
}
