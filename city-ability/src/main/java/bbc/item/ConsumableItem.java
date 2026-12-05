package bbc.item;

import bbc.item.Bonus.Key;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/** 전투용 소모품. 우클릭 즉시 사용 (아이템별 재사용 대기) */
public class ConsumableItem extends Item {
    public enum Kind {
        BANDAGE("bandage", "붕대", Rarity.COMMON, 60, "체력 4 회복"),
        SYRINGE("syringe", "회복 주사", Rarity.UNCOMMON, 200, "체력 6 회복 · 2초 재생"),
        STAMINA_AMPOULE("stamina_ampoule", "스태미나 앰플", Rarity.UNCOMMON, 200, "스태미나 50 회복"),
        AWAKEN_SERUM("awaken_serum", "각성 혈청", Rarity.RARE, 600, "각성 게이지 +25"),
        POTION_MIGHT("potion_might", "완력의 약", Rarity.UNCOMMON, 100, "60초 동안 주는 피해 +10%"),
        POTION_IRON("potion_iron", "강철의 약", Rarity.UNCOMMON, 100, "60초 동안 받는 피해 −10%"),
        POTION_GALE("potion_gale", "질풍의 약", Rarity.UNCOMMON, 100, "60초 동안 이동 속도 +15%"),
        DETOX("detox", "해독제", Rarity.COMMON, 100, "해로운 효과를 모두 지움");
        public final String id, name, desc; public final Rarity rarity; public final int cooldown;
        Kind(String id, String name, Rarity r, int cd, String desc) { this.id = id; this.name = name; this.rarity = r; this.cooldown = cd; this.desc = desc; }
    }

    public final Kind kind;
    public ConsumableItem(Kind k, Settings s) { super(s); this.kind = k; }

    @Override
    public Text getName(ItemStack stack) { return Text.literal(kind.name); }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack s = user.getStackInHand(hand);
        if (world.isClient || !(user instanceof ServerPlayerEntity p)) return TypedActionResult.success(s);
        SoundEvent snd = SoundEvents.ENTITY_GENERIC_DRINK;
        switch (kind) {
            case BANDAGE -> { p.heal(4); snd = SoundEvents.ITEM_ARMOR_EQUIP_LEATHER.value(); }
            case SYRINGE -> { p.heal(6); p.addStatusEffect(new StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.REGENERATION, 40, 1)); snd = SoundEvents.BLOCK_HONEY_BLOCK_SLIDE; }
            case STAMINA_AMPOULE -> bbc.job.Stamina.give(p, 50);
            case AWAKEN_SERUM -> bbc.combat.Awaken.add(p, 25);
            case POTION_MIGHT -> Bonus.buff(p, Key.DMG, 0.10, 1200);
            case POTION_IRON -> Bonus.buff(p, Key.TAKEN, 0.10, 1200);
            case POTION_GALE -> { Bonus.buff(p, Key.SPEED, 0.15, 1200); Bonus.dirty(p); }
            case DETOX -> {
                List<net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.effect.StatusEffect>> bad = new ArrayList<>();
                for (StatusEffectInstance e : p.getStatusEffects()) if (!e.getEffectType().value().isBeneficial()) bad.add(e.getEffectType());
                for (var e : bad) p.removeStatusEffect(e);
                p.setFireTicks(0);
            }
        }
        p.getServerWorld().playSound(null, p.getBlockPos(), snd, SoundCategory.PLAYERS, 0.9f, 1.1f);
        p.sendMessage(Text.literal("✚ " + kind.name + " — " + kind.desc).formatted(Formatting.GREEN), true);
        p.getItemCooldownManager().set(this, kind.cooldown);
        if (!p.isCreative()) s.decrement(1);
        return TypedActionResult.success(s);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tip, TooltipType type) {
        tip.add(Text.literal(kind.desc).formatted(Formatting.GRAY));
        tip.add(Text.literal("우클릭 사용 · 재사용 " + kind.cooldown / 20 + "초").formatted(Formatting.DARK_GRAY));
    }
}
