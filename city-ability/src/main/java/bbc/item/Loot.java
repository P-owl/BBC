package bbc.item;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.random.Random;

/** 몬스터 처치 드롭 (재료 · 소모품 · 감정된 장비 · 드물게 유물) + 보스 보상 */
public final class Loot {
    private Loot() {}

    private static final Item[] WEAPONS = {Items.IRON_SWORD, Items.IRON_AXE, Items.DIAMOND_SWORD, Items.DIAMOND_AXE, Items.STONE_SWORD};
    private static final Item[] ARMORS = {Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS,
            Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS,
            Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS};
    /** 일반 몬스터가 떨구는 유물 (보스 유물 제외) */
    private static final Relic[] FIELD_RELICS = java.util.Arrays.stream(Relic.values()).filter(r -> r != Relic.WIND_HORN && r != Relic.MUD && r.family != Relic.Family.IDOL).toArray(Relic[]::new);

    public static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register((dead, src) -> {
            if (!(src.getAttacker() instanceof ServerPlayerEntity p) || dead == p) return;
            Relic.onKill(p);
            mudDrop(p, dead);
            if (!(dead instanceof Monster) || dead.getCommandTags().contains("bbc_dummy") || dead.getCommandTags().contains("bbc_pillar_boss")) return;
            drop(dead, dead.getCommandTags().contains("bbc_ai_boss") ? 2 : 0, 1 + Bonus.get(p, Bonus.Key.LOOT));
        });
    }

    /**
     * 유물 '진흙' (오염된 성배에서 흘러넘친 검은 진흙): 보스를 쓰러뜨리면 12%, 밤에 쓰러뜨리면 20%, 체술 대행자는 두 배.
     * 이미 가졌으면 (장착 · 인벤토리) 안 나옴
     */
    static void mudDrop(ServerPlayerEntity p, LivingEntity dead) {
        boolean boss = dead.getCommandTags().contains("bbc_pillar_boss") || bbc.combat.Awaken.isBoss(dead);
        if (!boss || dead.getCommandTags().contains("bbc_dummy")) return;
        if (Relic.equipped(p, Relic.MUD) || p.getInventory().containsAny(st -> st.isOf(BbcItems.relic(Relic.MUD)))) return;
        boolean night = dead.getWorld().isNight();
        double ch = (night ? 0.20 : 0.12) * (bbc.job.priest.BodyArts.body(bbc.job.Jobs.entry(p)) ? 2 : 1);
        if (dead.getRandom().nextDouble() >= ch) return;
        dead.dropStack(RelicItem.of(Relic.MUD, 0));
        bbc.job.JobSkills.bar(p, "◆ 유물 '진흙' — 검은 진흙이 흘러넘쳤다", net.minecraft.util.Formatting.DARK_RED);
    }

    /** luck 0 = 보통 몬스터, 2 = 숙련 몬스터 (MobAI 보스 등급) */
    static void drop(LivingEntity dead, int luck, double lootMul) {
        Random r = dead.getRandom();
        double m = (1 + luck * 1.5) * lootMul;
        if (r.nextFloat() < 0.12f * m) dead.dropStack(new ItemStack(BbcItems.ENHANCE_SHARD, 1 + r.nextInt(2)));
        if (r.nextFloat() < 0.03f * m) dead.dropStack(new ItemStack(BbcItems.ENHANCE_STONE));
        if (r.nextFloat() < 0.006f * m) dead.dropStack(new ItemStack(BbcItems.REFINED_STONE));
        if (r.nextFloat() < 0.04f * m) dead.dropStack(new ItemStack(BbcItems.CIRCUIT_BOARD));
        if (r.nextFloat() < 0.02f * m) dead.dropStack(new ItemStack(BbcItems.RELIC_SHARD));
        if (r.nextFloat() < 0.05f * m) dead.dropStack(randomConsumable(r));
        if (r.nextFloat() < 0.025f * m) dead.dropStack(randomGear(r, luck));
        if (r.nextFloat() < 0.004f * m) dead.dropStack(RelicItem.of(FIELD_RELICS[r.nextInt(FIELD_RELICS.length)], 0));
    }

    public static ItemStack randomConsumable(Random r) {
        ConsumableItem.Kind[] ks = ConsumableItem.Kind.values();
        // 붕대가 제일 흔함
        ConsumableItem.Kind k = r.nextInt(3) == 0 ? ConsumableItem.Kind.BANDAGE : ks[r.nextInt(ks.length)];
        return new ItemStack(BbcItems.consumable(k), 1 + (k == ConsumableItem.Kind.BANDAGE ? r.nextInt(2) : 0));
    }

    public static ItemStack randomGear(Random r, int luck) {
        Item it = r.nextBoolean() ? WEAPONS[r.nextInt(WEAPONS.length)] : ARMORS[r.nextInt(ARMORS.length)];
        ItemStack s = new ItemStack(it);
        return Gear.roll(s, Gear.randomRarity(r, luck), r);
    }

    /** 바람의 전사 보상 */
    public static void windBoss(LivingEntity b) {
        Random r = b.getRandom();
        b.dropStack(new ItemStack(BbcItems.WIND_ESSENCE, 2 + r.nextInt(2)));
        b.dropStack(new ItemStack(BbcItems.RELIC_SHARD, 4 + r.nextInt(3)));
        b.dropStack(new ItemStack(BbcItems.ENHANCE_STONE, 3 + r.nextInt(3)));
        b.dropStack(new ItemStack(BbcItems.REFINED_STONE, 1 + r.nextInt(2)));
        b.dropStack(new ItemStack(BbcItems.CIRCUIT_BOARD, 2 + r.nextInt(3)));
        b.dropStack(new ItemStack(BbcItems.consumable(ConsumableItem.Kind.AWAKEN_SERUM), 1));
        b.dropStack(randomGear(r, 3));
        if (r.nextFloat() < 0.4f) b.dropStack(randomGear(r, 3));
        if (r.nextFloat() < 0.35f) b.dropStack(RelicItem.of(Relic.WIND_HORN, 0));
        else b.dropStack(RelicItem.of(FIELD_RELICS[r.nextInt(FIELD_RELICS.length)], 0));
        if (r.nextFloat() < 0.15f) b.dropStack(new ItemStack(BbcItems.implant(Implant.OVERCLOCK)));
    }
}
