package bbc.item;

import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

/** 공용 아이템: 유물 · 임플란트 · 소모품 · 강화 재료 · 부엉이 공방 */
public final class BbcItems {
    private BbcItems() {}

    static Identifier id(String p) { return Identifier.of("bbc", p); }
    private static final List<Item> ALL = new ArrayList<>();
    private static <T extends Item> T reg(String name, T item) { Registry.register(Registries.ITEM, id(name), item); ALL.add(item); return item; }
    private static Item mat(String name, Rarity r) { return reg(name, new MaterialItem(new Item.Settings().rarity(r))); }

    // ── 강화 재료 ──
    public static final Item ENHANCE_SHARD = mat("enhance_shard", Rarity.COMMON);
    public static final Item ENHANCE_STONE = mat("enhance_stone", Rarity.UNCOMMON);
    public static final Item REFINED_STONE = mat("refined_stone", Rarity.RARE);
    public static final Item RELIC_SHARD = mat("relic_shard", Rarity.UNCOMMON);
    public static final Item CIRCUIT_BOARD = mat("circuit_board", Rarity.UNCOMMON);
    public static final Item WIND_ESSENCE = mat("wind_essence", Rarity.EPIC);

    // ── 모션 소품 (YSM 모델 손에 잠깐 보이는 것 — 인벤토리에 넣는 용도 아님) ──
    public static final Item PROP_PIGGY_BANK = reg("prop_piggy_bank", new Item(new Item.Settings().maxCount(1)));
    public static final Item PROP_P_DRINK = reg("prop_p_drink", new Item(new Item.Settings().maxCount(1)));
    // ── 코토네 소품 (쓰는 것) ──
    public static final Item PIGGY_BANK = reg("piggy_bank", new bbc.job.kotone.KotonePropItem(bbc.job.kotone.KotonePropItem.Kind.PIGGY, new Item.Settings().maxCount(1).rarity(Rarity.RARE)));
    public static final Item P_DRINK = reg("p_drink", new bbc.job.kotone.KotonePropItem(bbc.job.kotone.KotonePropItem.Kind.DRINK, new Item.Settings().maxCount(16).rarity(Rarity.UNCOMMON)));

    // ── 소모품 ──
    public static final EnumMap<ConsumableItem.Kind, Item> CONSUMABLES = new EnumMap<>(ConsumableItem.Kind.class);
    // ── 유물 · 임플란트 ──
    public static final EnumMap<Relic, Item> RELICS = new EnumMap<>(Relic.class);
    public static final EnumMap<Implant, Item> IMPLANTS = new EnumMap<>(Implant.class);
    public static final EnumMap<JobItem.Kind, Item> JOB_ITEMS = new EnumMap<>(JobItem.Kind.class);
    static {
        for (JobItem.Kind k : JobItem.Kind.values())
            JOB_ITEMS.put(k, reg(k.id, new JobItem(k, new Item.Settings().maxCount(k == JobItem.Kind.APOSTLE_DRUG ? 4 : 1).rarity(k.rarity))));
        for (ConsumableItem.Kind k : ConsumableItem.Kind.values())
            CONSUMABLES.put(k, reg(k.id, new ConsumableItem(k, new Item.Settings().maxCount(16).rarity(k.rarity))));
        for (Relic r : Relic.values())
            RELICS.put(r, reg("relic_" + r.id, new RelicItem(r, new Item.Settings().maxCount(1).fireproof()
                    .rarity(r.rarity == 2 ? Rarity.EPIC : r.rarity == 1 ? Rarity.RARE : Rarity.UNCOMMON))));
        for (Implant m : Implant.values())
            IMPLANTS.put(m, reg("implant_" + m.id, new ImplantItem(m, new Item.Settings().maxCount(1)
                    .rarity(m.rarity == 2 ? Rarity.EPIC : m.rarity == 1 ? Rarity.RARE : Rarity.UNCOMMON))));
    }

    // ── 부엉이 공방 (작업대 블록) ──
    public static final Block WORKSHOP = Registry.register(Registries.BLOCK, id("owl_workshop"),
            new WorkshopBlock(AbstractBlock.Settings.create().mapColor(MapColor.BROWN).strength(2.5f).sounds(BlockSoundGroup.WOOD).luminance(s -> 4)));
    public static final Item WORKSHOP_ITEM = reg("owl_workshop", new BlockItem(WORKSHOP, new Item.Settings().rarity(Rarity.RARE)));

    public static final ItemGroup GROUP = Registry.register(Registries.ITEM_GROUP, id("items"),
            FabricItemGroup.builder().icon(() -> new ItemStack(WORKSHOP_ITEM)).displayName(Text.literal("도시 능력자 — 장비 · 유물"))
                    .entries((ctx, out) -> { for (Item i : ALL) out.add(i); }).build());

    public static Item relic(Relic r) { return RELICS.get(r); }
    public static Item implant(Implant m) { return IMPLANTS.get(m); }
    public static Item consumable(ConsumableItem.Kind k) { return CONSUMABLES.get(k); }
    public static Item job(JobItem.Kind k) { return JOB_ITEMS.get(k); }

    /** 테스트 묶음: 재료 · 소모품 · 유물 · 임플란트 전부 */
    public static void kit(net.minecraft.server.network.ServerPlayerEntity p) {
        for (Item m : new Item[]{ENHANCE_SHARD, ENHANCE_STONE, REFINED_STONE, RELIC_SHARD, CIRCUIT_BOARD}) Inv.give(p, new ItemStack(m, 32));
        Inv.give(p, new ItemStack(WIND_ESSENCE, 4));
        for (Item c : CONSUMABLES.values()) Inv.give(p, new ItemStack(c, 4));
        for (Relic r : Relic.values()) Inv.give(p, RelicItem.of(r, 0));
        for (Implant m : Implant.values()) Inv.give(p, new ItemStack(IMPLANTS.get(m)));
        Inv.give(p, new ItemStack(WORKSHOP_ITEM));
        for (var en : JOB_ITEMS.entrySet()) if (en.getKey() != JobItem.Kind.BLACK_GRAIL) Inv.give(p, new ItemStack(en.getValue()));
    }

    public static void register() {
        Bonus.register();
        Implant.register();
        Loot.register();
    }
}
