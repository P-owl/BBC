package bbc.job.kotone;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

/** 꿀꿀 저금통 · P드링크 — 우클릭 사용 (저금통은 안 닳음, 드링크는 1개 씀) */
public class KotonePropItem extends Item {
    public enum Kind { PIGGY, DRINK }
    public final Kind kind;
    public KotonePropItem(Kind k, Settings s) { super(s); this.kind = k; }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack s = user.getStackInHand(hand);
        if (world.isClient || !(user instanceof ServerPlayerEntity p)) return TypedActionResult.success(s);
        if (!bbc.combat.Combat.canAct(p)) return TypedActionResult.fail(s);
        switch (kind) {
            case PIGGY -> { KotoneProps.piggySlam(p); p.getItemCooldownManager().set(this, 20 * 8); }
            case DRINK -> { KotoneProps.drink(p); p.getItemCooldownManager().set(this, 20 * 10); if (!p.isCreative()) s.decrement(1); }
        }
        return TypedActionResult.success(s);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tip, TooltipType type) {
        if (kind == Kind.PIGGY) {
            tip.add(Text.literal("우클릭: 머리 위로 들어 내리찍기 (앞쪽 충격파)").formatted(Formatting.GRAY));
            tip.add(Text.literal("피해 6 × 잔고 배율 (1천원 ×1.6 · 1만원 ×2.2 · 10만원 ×2.8 · 최대 ×4)").formatted(Formatting.GOLD));
            tip.add(Text.literal("재사용 8초").formatted(Formatting.DARK_GRAY));
        } else {
            tip.add(Text.literal("우클릭: 허리에 손 얹고 한 병 원샷").formatted(Formatting.GRAY));
            tip.add(Text.literal("체력 +6 · 원기(흡수) 20초").formatted(Formatting.YELLOW));
            tip.add(Text.literal("재사용 10초").formatted(Formatting.DARK_GRAY));
        }
    }
}
