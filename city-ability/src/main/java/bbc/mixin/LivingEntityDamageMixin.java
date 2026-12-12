package bbc.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 받는 피해 감소 · 가시 반사 · 받는 회복 (장비 옵션 · 유물 · 임플란트 · 재능 카드 · 소모품) */
@Mixin(LivingEntity.class)
public abstract class LivingEntityDamageMixin {
    /** 방어구 · 저항 계산 뒤 마지막에 곱함 */
    @Inject(method = "modifyAppliedDamage", at = @At("RETURN"), cancellable = true, require = 0)
    private void bbc$taken(DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.getWorld().isClient) return;
        float m = bbc.item.Bonus.taken(self, source);
        float out = cir.getReturnValue() * m;
        float shielded = bbc.job.kotone.KotoneJob.absorb(self, out);   // 코토네 원기 방패
        if (m != 1f || shielded != out) cir.setReturnValue(shielded);
        out = shielded;
        bbc.item.Bonus.reflect(self, source, out);
    }

    @ModifyVariable(method = "heal", at = @At("HEAD"), argsOnly = true, require = 0)
    private float bbc$heal(float amount) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.getWorld().isClient || amount <= 0) return amount;
        if (bbc.job.priest.PriestJob.denied(self)) return 0f;   // 말뚝: 부활 부정
        return amount * bbc.item.Bonus.healMul(self);
    }
}
