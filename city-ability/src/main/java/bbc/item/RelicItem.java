package bbc.item;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

/** 유물 아이템. 우클릭 = 빈 유물 칸에 장착 (아이템은 사라지고, 공방에서 빼면 돌아옴). 강화 단계는 아이템에 들고 다님 */
public class RelicItem extends Item {
    public final Relic relic;
    public RelicItem(Relic r, Settings s) { super(s); this.relic = r; }

    public static int level(ItemStack s) {
        NbtComponent c = s.get(DataComponentTypes.CUSTOM_DATA);
        return c == null ? 0 : c.copyNbt().getInt("bbc_relic_lv");
    }
    public static ItemStack of(Relic r, int lv) {
        ItemStack s = new ItemStack(BbcItems.relic(r));
        if (lv > 0) { NbtCompound n = new NbtCompound(); n.putInt("bbc_relic_lv", lv); s.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(n)); }
        return s;
    }

    @Override
    public Text getName(ItemStack stack) {
        int lv = level(stack);
        return Text.literal(relic.name + (lv > 0 ? " +" + lv : "")).formatted(relic.color());
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack s = user.getStackInHand(hand);
        if (world.isClient || !(user instanceof ServerPlayerEntity p)) return TypedActionResult.success(s);
        if (!Relic.equip(p, relic, level(s))) return TypedActionResult.fail(s);
        s.decrement(1);
        return TypedActionResult.success(s);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tip, TooltipType type) {
        tip.add(Text.literal("유물 · " + relic.rarityName() + (relic.family != Relic.Family.NONE ? " · " + relic.family.name + " 계열" : "")).formatted(relic.color()));
        double k = 1 + 0.15 * level(stack);
        if (!"—".equals(relic.passive)) tip.add(Text.literal("패시브: " + relic.passive).formatted(Formatting.GRAY));
        if (level(stack) > 0) tip.add(Text.literal("  (강화로 효과 ×" + Math.round(k * 100) / 100.0 + ")").formatted(Formatting.DARK_GRAY));
        if (relic.family != Relic.Family.NONE && relic.family != Relic.Family.IDOL) tip.add(Text.literal("  " + relic.family.who() + "가 쓰면 효과 ×1.3").formatted(Formatting.DARK_AQUA));
        if (relic.active != null) tip.add(Text.literal("T 키: " + relic.active + " (재사용 " + relic.cooldown + "초)").formatted(Formatting.YELLOW));
        tip.add(Text.literal("우클릭: 빈 유물 칸에 장착").formatted(Formatting.DARK_GRAY));
    }
}
