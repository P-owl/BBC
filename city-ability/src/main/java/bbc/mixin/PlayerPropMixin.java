package bbc.mixin;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 클라이언트: YSM 모션이 소품을 들고 있는 동안 손 아이템을 그 소품으로 보여 줌 (그리는 쪽만, 실제 인벤토리는 그대로) */
@Mixin(PlayerEntity.class)
public abstract class PlayerPropMixin {
    @Inject(method = "getEquippedStack", at = @At("HEAD"), cancellable = true, require = 0)
    private void bbc$prop(EquipmentSlot slot, CallbackInfoReturnable<ItemStack> cir) {
        if (slot != EquipmentSlot.MAINHAND) return;
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (!self.getWorld().isClient) return;
        ItemStack s = bbc.client.ysm.YsmMotionPlayer.prop(self.getId());
        if (s != null) cir.setReturnValue(s);
    }
}
