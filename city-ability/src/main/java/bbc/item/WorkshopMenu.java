package bbc.item;

import bbc.core.ButtonMenu;
import bbc.core.PlayerData;
import bbc.job.Jobs;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 부엉이 공방 (6줄). 맨 윗줄 = 탭.
 *  장비: 주 손에 든 무기 · 방어구를 감정(등급 굴림) · 강화
 *  유물: 칸 3개 — 클릭하면 빼서 돌려받음, 아래 버튼으로 강화 (유물 파편)
 *  시술: 부위 다섯 줄 — 장착한 것 클릭 = 제거, 가방 속 같은 부위 임플란트 클릭 = 시술
 *  제작: 임플란트 15종 제작 (회로 기판 + 강화석)
 */
public class WorkshopMenu extends ButtonMenu {
    private static final int T_GEAR = 1, T_RELIC = 3, T_SURGERY = 5, T_CRAFT = 7;
    private int tab = T_GEAR;
    private final Map<Integer, Runnable> actions = new HashMap<>();

    public static void open(ServerPlayerEntity p) {
        p.openHandledScreen(new SimpleNamedScreenHandlerFactory((id, inv, x) -> new WorkshopMenu(id, inv, p), Text.literal("부엉이 공방")));
        p.playSoundToPlayer(SoundEvents.ENTITY_PARROT_AMBIENT, SoundCategory.BLOCKS, 0.4f, 0.6f);
    }

    private WorkshopMenu(int syncId, PlayerInventory inv, ServerPlayerEntity player) {
        super(syncId, inv, player, 6);
        draw();
    }

    private void clear() {
        actions.clear();
        for (int i = 0; i < 54; i++) button(i, icon(Items.GRAY_STAINED_GLASS_PANE, " ", Formatting.GRAY));
    }
    private void tabs() {
        button(T_GEAR, tabIcon(Items.ANVIL, "장비 감정 · 강화", T_GEAR));
        button(T_RELIC, tabIcon(BbcItems.relic(Relic.GRAIL_SHARD), "유물", T_RELIC));
        button(T_SURGERY, tabIcon(BbcItems.implant(Implant.SUB_HEART), "임플란트 시술", T_SURGERY));
        button(T_CRAFT, tabIcon(BbcItems.CIRCUIT_BOARD, "임플란트 제작", T_CRAFT));
    }
    private ItemStack tabIcon(Item item, String name, int t) {
        return icon(item, (tab == t ? "▶ " : "") + name, tab == t ? Formatting.YELLOW : Formatting.WHITE, tab == t ? "지금 보는 탭" : "클릭해서 열기");
    }

    private void draw() {
        clear();
        tabs();
        switch (tab) {
            case T_GEAR -> drawGear();
            case T_RELIC -> drawRelic();
            case T_SURGERY -> drawSurgery();
            case T_CRAFT -> drawCraft();
        }
        refresh();
    }

    private void act(int slot, ItemStack icon, Runnable r) { button(slot, icon); actions.put(slot, r); }
    private void say(Text t) { player.sendMessage(t, true); }

    // ═════════ 장비 ═════════
    private void drawGear() {
        ItemStack held = player.getMainHandStack();
        if (!Gear.eligible(held)) {
            button(22, icon(Items.BARRIER, "주 손에 무기나 방어구를 드세요", Formatting.RED, "검 · 도끼 · 삼지창 · 철퇴 · 연성 창 · 갑옷", "을 들고 공방을 다시 누르세요"));
            return;
        }
        button(13, held.copy());
        if (Gear.rarity(held) == null) {
            act(31, icon(Items.SPYGLASS, "감정하기", Formatting.AQUA, "등급과 옵션을 정합니다", "재료: 강화 파편 ×2 (보유 " + Inv.count(player, BbcItems.ENHANCE_SHARD) + ")",
                    "일반 50% · 고급 30% · 희귀 14% · 영웅 5% · 전설 1%"), () -> say(Gear.appraise(player, player.getMainHandStack())));
            return;
        }
        int lv = Gear.level(held);
        if (lv >= Gear.MAX_LEVEL) { button(31, icon(Items.NETHER_STAR, "최대 강화 (+10)", Formatting.GOLD)); return; }
        Object[] c = Gear.cost(lv + 1);
        Item mat = (Item) c[0]; int n = (int) c[1];
        act(31, icon(Items.ANVIL, "강화 +" + lv + " → +" + (lv + 1), Formatting.GREEN,
                "재료: " + mat.getName().getString() + " ×" + n + " (보유 " + Inv.count(player, mat) + ")",
                "성공률 " + Gear.chance(lv + 1) + "% — 실패하면 재료만 사라짐",
                "단계마다 옵션 +8%, 무기는 피해 +1% · 방어구는 받는 피해 −0.5%"), () -> say(Gear.enhance(player, player.getMainHandStack())));
    }

    // ═════════ 유물 ═════════
    private static int relicCost(int next) { return next * 2; }
    private void drawRelic() {
        PlayerData.Entry e = Jobs.entry(player);
        int[] at = {20, 22, 24};
        for (int i = 0; i < Relic.SLOTS; i++) {
            final int slot = i;
            Relic r = Relic.slot(e, i);
            if (r == null) { button(at[i], icon(Items.LIGHT_GRAY_STAINED_GLASS_PANE, (i + 1) + "번 칸 — 비어 있음", Formatting.GRAY, "유물 아이템을 우클릭하면 장착")); continue; }
            int lv = Relic.level(e, i);
            List<String> lore = new ArrayList<>();
            if (!"—".equals(r.passive)) lore.add("패시브: " + r.passive);
            if (r.active != null) lore.add("T 키: " + r.active + " (" + r.cooldown + "초)");
            lore.add("클릭: 빼서 가방으로");
            act(at[i], icon(RelicItem.of(r, lv), Text.literal((i + 1) + "번 칸 · " + r.name + (lv > 0 ? " +" + lv : "")), r.color(), lore.toArray(String[]::new)), () -> {
                set(slot, null, 0);
                Inv.give(player, RelicItem.of(r, lv));
                say(Text.literal(r.name + " 를 뺐습니다").formatted(Formatting.GRAY));
            });
            if (lv >= Relic.MAX_LEVEL) { button(at[i] + 9, icon(Items.NETHER_STAR, "최대 강화 (+5)", Formatting.GOLD)); continue; }
            int need = relicCost(lv + 1);
            boolean legend = r.rarity == 2 && lv + 1 >= 4;
            List<String> cl = new ArrayList<>();
            cl.add("재료: 유물 파편 ×" + need + " (보유 " + Inv.count(player, BbcItems.RELIC_SHARD) + ")");
            if (legend) cl.add("전설 +4 이상: 바람의 정수 ×1 (보유 " + Inv.count(player, BbcItems.WIND_ESSENCE) + ")");
            cl.add("패시브 +15% · 액티브 재사용 −5%");
            act(at[i] + 9, icon(BbcItems.RELIC_SHARD, "강화 +" + lv + " → +" + (lv + 1), Formatting.GREEN, cl.toArray(String[]::new)), () -> {
                if (Inv.count(player, BbcItems.RELIC_SHARD) < need || (legend && Inv.count(player, BbcItems.WIND_ESSENCE) < 1)) { say(Text.literal("재료가 부족합니다").formatted(Formatting.RED)); return; }
                Inv.take(player, BbcItems.RELIC_SHARD, need);
                if (legend) Inv.take(player, BbcItems.WIND_ESSENCE, 1);
                set(slot, r, lv + 1);
                player.playSoundToPlayer(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1f, 1.2f);
                say(Text.literal(r.name + " +" + (lv + 1)).formatted(Formatting.GREEN));
            });
        }
        button(40, icon(Items.BOOK, "유물 안내", Formatting.WHITE, "칸 3개에 서로 다른 유물을 장착", "액티브가 있는 유물은 T 키 (앞 칸부터)", "유물 파편: 몬스터 · 보스에게서"));
    }
    private void set(int i, Relic r, int lv) { Relic.set(Jobs.entry(player), i, r, lv); Jobs.dirty(player); Bonus.dirty(player); }

    // ═════════ 시술 ═════════
    private void drawSurgery() {
        PlayerData.Entry e = Jobs.entry(player);
        Implant.Part[] parts = Implant.Part.values();
        for (int row = 0; row < parts.length; row++) {
            Implant.Part part = parts[row];
            int base = (row + 1) * 9;
            button(base, icon(Items.NAME_TAG, part.name, Formatting.WHITE, "부위당 임플란트 하나"));
            Implant cur = Implant.installed(e, part);
            if (cur == null) button(base + 1, icon(Items.LIGHT_GRAY_STAINED_GLASS_PANE, "비어 있음", Formatting.GRAY));
            else act(base + 1, icon(BbcItems.implant(cur), cur.name + " (시술됨)", cur.color(), lore(cur, "클릭: 제거해서 가방으로")), () -> {
                Implant.remove(player, part);
                Inv.give(player, new ItemStack(BbcItems.implant(cur)));
                say(Text.literal(cur.name + " 제거").formatted(Formatting.GRAY));
            });
            int col = 3;
            for (Implant m : Implant.values()) {
                if (m.part != part || m == cur || col > 8) continue;
                if (Inv.count(player, BbcItems.implant(m)) <= 0) continue;
                act(base + col++, icon(BbcItems.implant(m), m.name, m.color(), lore(m, "클릭: 시술" + (cur != null ? " (지금 것은 가방으로)" : ""))), () -> {
                    String why = Implant.blocked(player, m);
                    if (why != null) { say(Text.literal(why).formatted(Formatting.RED)); return; }
                    if (!Inv.take(player, BbcItems.implant(m), 1)) return;
                    Implant old = Implant.installed(Jobs.entry(player), part);
                    if (old != null) Inv.give(player, new ItemStack(BbcItems.implant(old)));
                    Implant.install(player, m);
                    player.playSoundToPlayer(SoundEvents.BLOCK_SMITHING_TABLE_USE, SoundCategory.PLAYERS, 1f, 1.3f);
                    say(Text.literal("⚙ " + m.name + " 시술 완료").formatted(m.color()));
                });
            }
        }
    }
    private static String[] lore(Implant m, String last) {
        List<String> l = new ArrayList<>();
        l.add(m.part.name + " · " + m.rarityName());
        if (!"—".equals(m.passive)) l.add("패시브: " + m.passive);
        if (m.active != null) l.add("H 키: " + m.active + " (" + m.cooldown + "초)");
        if (m.cost != null) l.add("§c대가: " + m.cost);
        l.add(last);
        return l.toArray(String[]::new);
    }

    // ═════════ 제작 ═════════
    private static int[] craftCost(Implant m) {
        if (m.shadow) return new int[]{8, 4, 4};
        return switch (m.rarity) { case 2 -> new int[]{6, 3, 2}; case 1 -> new int[]{4, 2, 0}; default -> new int[]{2, 1, 0}; };
    }
    private void drawCraft() {
        int slot = 9;
        for (Implant m : Implant.values()) {
            int[] c = craftCost(m);
            List<String> l = new ArrayList<>(List.of(lore(m, "")));
            l.remove(l.size() - 1);
            l.add("재료: 회로 기판 ×" + c[0] + " · 강화석 ×" + c[1] + (c[2] > 0 ? " · 정제석 ×" + c[2] : ""));
            l.add("보유: 기판 " + Inv.count(player, BbcItems.CIRCUIT_BOARD) + " · 강화석 " + Inv.count(player, BbcItems.ENHANCE_STONE) + " · 정제석 " + Inv.count(player, BbcItems.REFINED_STONE));
            l.add("클릭: 제작");
            act(slot++, icon(BbcItems.implant(m), m.name, m.color(), l.toArray(String[]::new)), () -> {
                if (!player.isCreative() && (Inv.count(player, BbcItems.CIRCUIT_BOARD) < c[0] || Inv.count(player, BbcItems.ENHANCE_STONE) < c[1] || Inv.count(player, BbcItems.REFINED_STONE) < c[2])) {
                    say(Text.literal("재료가 부족합니다").formatted(Formatting.RED)); return;
                }
                Inv.take(player, BbcItems.CIRCUIT_BOARD, c[0]); Inv.take(player, BbcItems.ENHANCE_STONE, c[1]); Inv.take(player, BbcItems.REFINED_STONE, c[2]);
                Inv.give(player, new ItemStack(BbcItems.implant(m)));
                player.playSoundToPlayer(SoundEvents.BLOCK_SMITHING_TABLE_USE, SoundCategory.PLAYERS, 1f, 1f);
                say(Text.literal("⚙ " + m.name + " 제작 완료").formatted(m.color()));
            });
            if (slot % 9 == 8) slot += 1;   // 줄 끝 한 칸 비움
        }
    }

    @Override
    protected boolean onPick(int slot) {
        if (slot == T_GEAR || slot == T_RELIC || slot == T_SURGERY || slot == T_CRAFT) { tab = slot; draw(); return false; }
        Runnable r = actions.get(slot);
        if (r != null) { r.run(); draw(); }
        return false;
    }
}
