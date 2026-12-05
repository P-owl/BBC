package bbc.item;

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

/** 임플란트 부품. 시술은 부엉이 공방에서만 */
public class ImplantItem extends Item {
    public final Implant implant;
    public ImplantItem(Implant m, Settings s) { super(s); this.implant = m; }

    @Override
    public Text getName(ItemStack stack) { return Text.literal(implant.name).formatted(implant.color()); }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        if (!world.isClient && user instanceof ServerPlayerEntity p)
            bbc.job.JobSkills.bar(p, "임플란트 시술은 부엉이 공방(시술대)에서 합니다", Formatting.GRAY);
        return TypedActionResult.pass(user.getStackInHand(hand));
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tip, TooltipType type) {
        tip.add(Text.literal("임플란트 · " + implant.family + " · " + implant.part.name + " · " + implant.rarityName()).formatted(implant.color()));
        if (!"—".equals(implant.passive)) tip.add(Text.literal("패시브: " + implant.passive).formatted(Formatting.GRAY));
        if (implant.active != null) tip.add(Text.literal("H 키: " + implant.active + " (재사용 " + implant.cooldown + "초)").formatted(Formatting.YELLOW));
        if (implant.cost != null) tip.add(Text.literal("대가: " + implant.cost).formatted(Formatting.RED));
        if (implant.shadow) tip.add(Text.literal("그림자 임플란트 — 한 사람당 하나").formatted(Formatting.DARK_PURPLE));
        tip.add(Text.literal("부엉이 공방에서 시술 (부위당 하나)").formatted(Formatting.DARK_GRAY));
    }
}
