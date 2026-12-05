package bbc.item;

import bbc.item.Bonus.Key;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

/**
 * 무기 · 방어구 등급과 옵션. 아이템의 사용자 데이터(bbc_gear)에 {등급, 강화, 옵션들} 을 적고 이름 · 설명을 다시 씀.
 *  등급: 일반(옵션 0) · 고급(1) · 희귀(2) · 영웅(3) · 전설(3, 수치 ×1.5)
 *  무기 옵션: 주는 피해 · 평타 · 기술 · 경직 중인 적 · 처치 회복 · 각성 게이지 / 방어구 옵션: 체력 · 받는 피해 감소 · 이동 · 스태미나 · 회피기 · 넉백 저항
 *  강화 +1~+10: 옵션 수치 +8%/단계, 무기는 주는 피해 +1%/단계 · 방어구는 받는 피해 −0.5%/단계. 재료와 성공률은 cost()/chance()
 */
public final class Gear {
    private Gear() {}

    public enum Rarity {
        COMMON("일반", Formatting.WHITE, 0, 1.0), UNCOMMON("고급", Formatting.GREEN, 1, 1.0), RARE("희귀", Formatting.AQUA, 2, 1.0),
        EPIC("영웅", Formatting.LIGHT_PURPLE, 3, 1.15), LEGENDARY("전설", Formatting.GOLD, 3, 1.5);
        public final String name; public final Formatting color; public final int affixes; public final double mul;
        Rarity(String n, Formatting c, int a, double m) { name = n; color = c; affixes = a; mul = m; }
    }
    /** 옵션 후보 {키, 최소, 최대} */
    private static final Object[][] WEAPON = {{Key.DMG, 0.03, 0.10}, {Key.M1_DMG, 0.04, 0.14}, {Key.SKILL_DMG, 0.04, 0.14}, {Key.STUN_DMG, 0.05, 0.12},
            {Key.KILL_HEAL, 1.0, 3.0}, {Key.AWAKEN_GAIN, 0.05, 0.15}};
    private static final Object[][] ARMOR = {{Key.HP, 1.0, 3.0}, {Key.TAKEN, 0.02, 0.05}, {Key.SPEED, 0.02, 0.05}, {Key.STAMINA_REGEN, 0.05, 0.14},
            {Key.EVADE_CD, 0.03, 0.08}, {Key.KB_RES, 0.05, 0.12}};

    public static boolean isWeapon(ItemStack s) {
        return s.isIn(ItemTags.SWORDS) || s.isIn(ItemTags.AXES) || s.isOf(Items.TRIDENT) || s.isOf(Items.MACE)
                || Registries.ITEM.getId(s.getItem()).toString().equals("bbc:alchemy_spear");
    }
    public static boolean isArmor(ItemStack s) { return s.getItem() instanceof ArmorItem; }
    public static boolean eligible(ItemStack s) { return !s.isEmpty() && (isWeapon(s) || isArmor(s)); }

    static NbtCompound data(ItemStack s) {
        NbtComponent c = s.get(DataComponentTypes.CUSTOM_DATA);
        if (c == null) return null;
        NbtCompound root = c.copyNbt();
        return root.contains("bbc_gear") ? root.getCompound("bbc_gear") : null;
    }
    static void write(ItemStack s, NbtCompound g) {
        NbtComponent c = s.get(DataComponentTypes.CUSTOM_DATA);
        NbtCompound root = c == null ? new NbtCompound() : c.copyNbt();
        root.put("bbc_gear", g);
        s.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(root));
        relabel(s, g);
    }
    public static Rarity rarity(ItemStack s) { NbtCompound g = data(s); return g == null ? null : Rarity.values()[Math.min(4, g.getInt("r"))]; }
    public static int level(ItemStack s) { NbtCompound g = data(s); return g == null ? 0 : g.getInt("lv"); }

    /** 등급을 굴려 옵션을 붙임 (이미 붙어 있으면 그대로) */
    public static ItemStack roll(ItemStack s, Rarity r, Random rnd) {
        if (!eligible(s) || data(s) != null) return s;
        NbtCompound g = new NbtCompound();
        g.putInt("r", r.ordinal()); g.putInt("lv", 0);
        NbtList list = new NbtList();
        Object[][] pool = isWeapon(s) ? WEAPON : ARMOR;
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < pool.length; i++) idx.add(i);
        for (int i = 0; i < r.affixes && !idx.isEmpty(); i++) {
            int k = idx.remove(rnd.nextInt(idx.size()));
            double lo = (double) pool[k][1], hi = (double) pool[k][2];
            double v = (lo + rnd.nextDouble() * (hi - lo)) * r.mul;
            NbtCompound a = new NbtCompound();
            a.putString("k", ((Key) pool[k][0]).name()); a.putDouble("v", v);
            list.add(a);
        }
        g.put("a", list);
        write(s, g);
        return s;
    }

    /** 무게를 둔 등급 굴림: 일반 50 · 고급 30 · 희귀 14 · 영웅 5 · 전설 1 (luck 만큼 위쪽으로 밀림) */
    public static Rarity randomRarity(Random rnd, int luck) {
        int[] w = {50, 30, 14, 5, 1};
        for (int i = 0; i < luck; i++) { w[0] = Math.max(0, w[0] - 15); w[1] += 3; w[2] += 6; w[3] += 4; w[4] += 2; }
        int total = 0; for (int x : w) total += x;
        int x = rnd.nextInt(total);
        for (int i = 0; i < 5; i++) { x -= w[i]; if (x < 0) return Rarity.values()[i]; }
        return Rarity.COMMON;
    }

    /** Bonus 에 더함 (무기는 손에 들었을 때만, 방어구는 입었을 때) */
    static void addTo(EnumMap<Key, Double> m, ItemStack s, boolean hand) {
        if (s.isEmpty()) return;
        NbtCompound g = data(s);
        if (g == null) return;
        boolean weapon = isWeapon(s);
        if (hand != weapon) return;
        int lv = g.getInt("lv");
        double mul = 1 + 0.08 * lv;
        for (NbtElement el : g.getList("a", NbtElement.COMPOUND_TYPE)) {
            NbtCompound a = (NbtCompound) el;
            try { Key k = Key.valueOf(a.getString("k")); m.merge(k, a.getDouble("v") * mul, Double::sum); } catch (IllegalArgumentException ignored) { }
        }
        if (weapon) m.merge(Key.DMG, 0.01 * lv, Double::sum); else m.merge(Key.TAKEN, 0.005 * lv, Double::sum);
    }

    static void relabel(ItemStack s, NbtCompound g) {
        Rarity r = Rarity.values()[Math.min(4, g.getInt("r"))];
        int lv = g.getInt("lv");
        MutableText name = Text.literal("[" + r.name + "] ").append(s.getItem().getName()).append(lv > 0 ? " +" + lv : "");
        s.set(DataComponentTypes.CUSTOM_NAME, name.formatted(r.color).styled(st -> st.withItalic(false)));
        List<Text> lore = new ArrayList<>();
        double mul = 1 + 0.08 * lv;
        for (NbtElement el : g.getList("a", NbtElement.COMPOUND_TYPE)) {
            NbtCompound a = (NbtCompound) el;
            try {
                Key k = Key.valueOf(a.getString("k"));
                lore.add(Text.literal("◆ " + k.label + " " + k.fmt(a.getDouble("v") * mul)).formatted(Formatting.BLUE).styled(st -> st.withItalic(false)));
            } catch (IllegalArgumentException ignored) { }
        }
        if (lv > 0) lore.add(Text.literal("◇ 강화 +" + lv + (isWeapon(s) ? " — 주는 피해 +" + lv + "%" : " — 받는 피해 −" + (lv * 0.5) + "%")).formatted(Formatting.GRAY).styled(st -> st.withItalic(false)));
        if (g.getList("a", NbtElement.COMPOUND_TYPE).isEmpty() && lv == 0) lore.add(Text.literal("옵션 없음 — 부엉이 공방에서 강화").formatted(Formatting.DARK_GRAY).styled(st -> st.withItalic(false)));
        s.set(DataComponentTypes.LORE, new LoreComponent(lore));
    }

    // ═════════ 강화 ═════════
    public static final int MAX_LEVEL = 10;
    /** 다음 단계 재료 {아이템, 개수} */
    public static Object[] cost(int next) {
        if (next <= 3) return new Object[]{BbcItems.ENHANCE_SHARD, next + 1};
        if (next <= 7) return new Object[]{BbcItems.ENHANCE_STONE, (next - 2) / 2};
        return new Object[]{BbcItems.REFINED_STONE, next - 7};
    }
    public static int chance(int next) { return next <= 5 ? 100 : 100 - (next - 5) * 12; }

    /** 감정: 옵션이 없는 무기 · 방어구에 등급을 굴림 (강화 파편 2) */
    public static Text appraise(ServerPlayerEntity p, ItemStack s) {
        if (!eligible(s)) return Text.literal("무기나 방어구만 감정할 수 있습니다").formatted(Formatting.RED);
        if (data(s) != null) return Text.literal("이미 감정된 장비입니다").formatted(Formatting.GRAY);
        if (!Inv.take(p, BbcItems.ENHANCE_SHARD, 2)) return Text.literal("재료 부족: 강화 파편 ×2").formatted(Formatting.RED);
        Rarity r = randomRarity(p.getRandom(), 0);
        roll(s, r, p.getRandom());
        p.playSoundToPlayer(net.minecraft.sound.SoundEvents.BLOCK_ENCHANTMENT_TABLE_USE, net.minecraft.sound.SoundCategory.PLAYERS, 0.8f, 1.2f);
        Bonus.dirty(p);
        return Text.literal("감정 결과: " + r.name).formatted(r.color);
    }

    /** 공방에서 강화 시도. 결과 문구 */
    public static Text enhance(ServerPlayerEntity p, ItemStack s) {
        if (!eligible(s)) return Text.literal("무기나 방어구만 강화할 수 있습니다").formatted(Formatting.RED);
        NbtCompound g = data(s);
        if (g == null) { roll(s, Rarity.COMMON, p.getRandom()); g = data(s); }
        int lv = g.getInt("lv");
        if (lv >= MAX_LEVEL) return Text.literal("이미 최대 강화입니다").formatted(Formatting.GRAY);
        Object[] c = cost(lv + 1);
        Item mat = (Item) c[0]; int n = (int) c[1];
        if (!Inv.take(p, mat, n)) return Text.literal("재료 부족: " + mat.getName().getString() + " ×" + n).formatted(Formatting.RED);
        if (p.getRandom().nextInt(100) >= chance(lv + 1)) {
            p.playSoundToPlayer(net.minecraft.sound.SoundEvents.BLOCK_ANVIL_DESTROY, net.minecraft.sound.SoundCategory.PLAYERS, 0.8f, 1.2f);
            return Text.literal("강화 실패… 재료만 사라졌습니다 (+" + (lv + 1) + " 성공률 " + chance(lv + 1) + "%)").formatted(Formatting.RED);
        }
        g.putInt("lv", lv + 1);
        write(s, g);
        p.playSoundToPlayer(net.minecraft.sound.SoundEvents.BLOCK_ANVIL_USE, net.minecraft.sound.SoundCategory.PLAYERS, 0.8f, 1.4f);
        Bonus.dirty(p);
        return Text.literal("강화 성공! +" + (lv + 1)).formatted(Formatting.GREEN);
    }
}
