package bbc.item;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/** 강화 재료 (설명만 붙음) */
public class MaterialItem extends Item {
    public MaterialItem(Settings s) { super(s); }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tip, TooltipType type) {
        String d = switch (Registries.ITEM.getId(this).getPath()) {
            case "enhance_shard" -> "장비 강화 +1 ~ +4 재료";
            case "enhance_stone" -> "장비 강화 +5 ~ +8 재료";
            case "refined_stone" -> "장비 강화 +9 ~ +10 재료";
            case "relic_shard" -> "유물 강화 재료 (부엉이 공방)";
            case "circuit_board" -> "임플란트 제작 재료 (부엉이 공방)";
            case "wind_essence" -> "바람의 전사가 남긴 정수 — 전설 장비 · 유물 강화";
            default -> "";
        };
        if (!d.isEmpty()) tip.add(Text.literal(d).formatted(Formatting.GRAY));
    }
}
