package bbc.item;

import bbc.core.PlayerData;
import bbc.job.Jobs;
import bbc.job.vampire.VampireJob;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.stat.Stats;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 직업 · 종족을 얻는 데 쓰는 아이템 (기획 '직업' 표의 입문 · 고점 조건).
 *  기둥 속 사내 루트 촉매 3종: 숙련된 뱀파이어 + 밤 60번 + 접속 40시간 → 잠드는 의식 (움직이거나 맞으면 실패) → 루트당 1자리
 *  환생의 서: 종족 다시 뽑기 · 서약서 / 마술 입문서 / 인공 사도화 약 / 정당 창당 신고서: 직업이 열리기 전엔 '자격'만 기록 (pend.*)
 */
public class JobItem extends Item {
    public enum Kind {
        WIND_CATALYST("wind_catalyst", "바람의 촉매석", Rarity.EPIC, "기둥 속 사내 · 바람 루트 의식"),
        HEAT_CATALYST("heat_catalyst", "열의 촉매석", Rarity.EPIC, "기둥 속 사내 · 열 루트 의식"),
        LIGHT_CATALYST("light_catalyst", "빛의 촉매석", Rarity.EPIC, "기둥 속 사내 · 빛 루트 의식"),
        ABSORB_CATALYST("absorb_catalyst", "흡수의 촉매석", Rarity.EPIC, "기둥 속 사내 · 흡수 루트 의식 (루트 준비 중)"),
        REBIRTH_BOOK("rebirth_book", "환생의 서", Rarity.RARE, "종족을 다시 뽑음"),
        CHURCH_OATH("church_oath", "성당교회 서약서", Rarity.UNCOMMON, "신부(성당교회) 입문 서약"),
        MAGIC_PRIMER("magic_primer", "마술 입문서", Rarity.UNCOMMON, "마술사 입문 연구"),
        APOSTLE_DRUG("apostle_drug", "인공 사도화 약", Rarity.RARE, "사도화 (1단계 구울부터)"),
        PARTY_CHARTER("party_charter", "정당 창당 신고서", Rarity.UNCOMMON, "당대표 입문 (정당 창당)"),
        BLACK_GRAIL("black_grail", "검게 물든 성배", Rarity.EPIC, "…잔 속에서 검은 것이 끓고 있다");
        public final String id, name, desc; public final Rarity rarity;
        Kind(String id, String name, Rarity r, String desc) { this.id = id; this.name = name; this.rarity = r; this.desc = desc; }
    }

    public static final int NIGHTS_NEED = 60, HOURS_NEED = 40, RITUAL_SEC = 60;
    public final Kind kind;
    public JobItem(Kind k, Settings s) { super(s); this.kind = k; }

    @Override
    public Text getName(ItemStack stack) { return Text.literal(kind.name); }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack s = user.getStackInHand(hand);
        if (world.isClient || !(user instanceof ServerPlayerEntity p)) return TypedActionResult.success(s);
        PlayerData.Entry e = Jobs.entry(p);
        boolean used = switch (kind) {
            case WIND_CATALYST -> pillar(p, e, "wind", "바람");
            case HEAT_CATALYST -> pillar(p, e, "heat", "열");
            case LIGHT_CATALYST -> pillar(p, e, "light", "빛");
            case ABSORB_CATALYST -> { bar(p, "흡수 루트는 아직 열리지 않았습니다", Formatting.GRAY); yield false; }
            case REBIRTH_BOOK -> rebirth(p, e);
            case CHURCH_OATH -> bbc.job.priest.PriestJob.oath(p);
            case MAGIC_PRIMER -> pending(p, e, "mage", "마술사", "입문서를 끝까지 읽었다. 마술사 직업이 열리면 연구 단계로 시작합니다", null);
            case PARTY_CHARTER -> pending(p, e, "party_leader", "당대표", "창당 신고가 접수되었다. 당대표 직업이 열리면 창당인으로 시작합니다", null);
            case BLACK_GRAIL -> bbc.job.priest.BodyArts.fall(p);
            case APOSTLE_DRUG -> {
                if (VampireJob.is(e)) { bar(p, "석가면의 피가 약을 거부한다 (사도와 석가면은 함께 될 수 없음)", Formatting.RED); yield false; }
                if (bbc.grow.Growth.race(e) == bbc.grow.Race.STIGMATA) { bar(p, "성흔이 타오르며 약을 태워 버린다 (성흔자는 흡혈 계열이 될 수 없음)", Formatting.RED); yield false; }
                yield pending(p, e, "apostle", "사도", "피가 식어 간다… 사도 직업이 열리면 1단계 구울로 시작합니다", () -> {
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.NAUSEA, 160, 0));
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.WITHER, 60, 0));
                });
            }
        };
        if (used && !p.isCreative()) s.decrement(1);
        return used ? TypedActionResult.success(s) : TypedActionResult.fail(s);
    }

    private static void bar(ServerPlayerEntity p, String m, Formatting f) { p.sendMessage(Text.literal(m).formatted(f), true); }

    private static boolean pending(ServerPlayerEntity p, PlayerData.Entry e, String job, String name, String msg, Runnable extra) {
        if (e.flag("pend." + job)) { bar(p, "이미 " + name + " 자격이 있습니다", Formatting.GRAY); return false; }
        e.flag("pend." + job, true);
        Jobs.dirty(p);
        if (extra != null) extra.run();
        p.sendMessage(Text.literal("✦ " + name + " 자격 — " + msg).formatted(Formatting.GOLD), false);
        p.playSoundToPlayer(SoundEvents.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.PLAYERS, 1f, 0.8f);
        return true;
    }

    private static boolean rebirth(ServerPlayerEntity p, PlayerData.Entry e) {
        e.flag("g.rerolled", false);
        boolean ok = bbc.grow.Growth.rerollRace(p);
        if (ok) {
            ServerWorld w = p.getServerWorld();
            bbc.combat.WorldFx.halo(w, p.getPos().add(0, 0.1, 0), 2.5, 30);
            w.playSound(null, p.getBlockPos(), SoundEvents.ITEM_TOTEM_USE, SoundCategory.PLAYERS, 0.7f, 1.3f);
            Bonus.dirty(p);
        }
        return ok;
    }

    // ═════════ 기둥 속 사내 의식 ═════════
    private static final Set<UUID> RITUAL = new HashSet<>();

    public static String seatHolder(ServerPlayerEntity p, String route) {
        var data = PlayerData.get(p.getServer());
        String id = data.global.getString("pillar." + route);
        if (id.isEmpty()) return null;
        try {
            UUID u = UUID.fromString(id);
            if (u.equals(p.getUuid())) return null;
            PlayerData.Entry o = data.of(u);
            if (VampireJob.stage(o) >= 3 && route.equals(o.str(VampireJob.P + "route"))) return id;   // 아직 그 자리에 있음
        } catch (IllegalArgumentException ignored) { }
        data.global.remove("pillar." + route);   // 자리를 비운 사람
        return null;
    }

    private static boolean pillar(ServerPlayerEntity p, PlayerData.Entry e, String route, String name) {
        if (VampireJob.stage(e) != 2) { bar(p, "숙련된 뱀파이어만 이 돌에 응답을 받는다", Formatting.RED); return false; }
        if (RITUAL.contains(p.getUuid())) return false;
        if (!p.isCreative()) {
            int nights = (int) e.num(VampireJob.P + "nights");
            long hours = p.getStatHandler().getStat(Stats.CUSTOM.getOrCreateStat(Stats.PLAY_TIME)) / 72000L;
            if (nights < NIGHTS_NEED || hours < HOURS_NEED) {
                bar(p, "아직 이르다 — 밤 " + nights + "/" + NIGHTS_NEED + " · 접속 " + hours + "/" + HOURS_NEED + "시간", Formatting.RED);
                return false;
            }
        }
        if (seatHolder(p, route) != null) { bar(p, name + "의 기둥에는 이미 깨어난 자가 있다 (루트당 1명)", Formatting.RED); return false; }
        startRitual(p, route, name);
        return false;   // 성공했을 때만 소모 (의식 끝에서)
    }

    private static void startRitual(ServerPlayerEntity p, String route, String name) {
        UUID id = p.getUuid();
        RITUAL.add(id);
        Vec3d at = p.getPos();
        float hp0 = p.getHealth();
        p.sendMessage(Text.literal("🗿 " + name + "의 촉매석을 끌어안고 잠든다… (" + RITUAL_SEC + "초 동안 움직이거나 맞으면 실패)").formatted(Formatting.GOLD), false);
        ServerWorld w = p.getServerWorld();
        w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 1f, 0.5f);
        for (int sec = 1; sec <= RITUAL_SEC; sec++) {
            final int s = sec;
            bbc.core.Tasks.later(sec * 20, () -> {
                if (!RITUAL.contains(id)) return;
                ServerPlayerEntity q = p.getServer().getPlayerManager().getPlayer(id);
                if (q == null || !q.isAlive() || q.getPos().squaredDistanceTo(at) > 1.0 || q.getHealth() < hp0 - 0.5f) {
                    RITUAL.remove(id);
                    if (q != null) q.sendMessage(Text.literal("의식이 깨졌다… 촉매석은 아직 손에 있다").formatted(Formatting.RED), false);
                    return;
                }
                q.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30, 6, false, false));
                q.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 40, 0, false, false));
                if (s % 3 == 0) bbc.combat.Motion.play(q, "down");
                if (s % 10 == 0) q.sendMessage(Text.literal("…" + (RITUAL_SEC - s) + "초").formatted(Formatting.DARK_GRAY), true);
                if (s == RITUAL_SEC) finish(q, route, name);
            });
        }
    }

    private static void finish(ServerPlayerEntity p, String route, String name) {
        RITUAL.remove(p.getUuid());
        Kind k = route.equals("wind") ? Kind.WIND_CATALYST : route.equals("heat") ? Kind.HEAT_CATALYST : Kind.LIGHT_CATALYST;
        if (!p.isCreative() && !Inv.take(p, BbcItems.job(k), 1)) { p.sendMessage(Text.literal("촉매석이 사라졌다… 의식 실패").formatted(Formatting.RED), false); return; }
        if (seatHolder(p, route) != null) { p.sendMessage(Text.literal("그 사이 다른 자가 깨어났다").formatted(Formatting.RED), false); return; }
        PlayerData.Entry e = Jobs.entry(p);
        bbc.combat.CombatMode.set(p, false);
        e.num(VampireJob.P + "rank", 3);
        e.str(VampireJob.P + "route", route);
        PlayerData.get(p.getServer()).global.putString("pillar." + route, p.getUuid().toString());
        Jobs.dirty(p);
        ServerWorld w = p.getServerWorld();
        bbc.combat.WorldFx.flash(w, p.getEyePos(), 3);
        w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_WITHER_SPAWN, SoundCategory.PLAYERS, 0.8f, 0.8f);
        for (ServerPlayerEntity o : p.getServer().getPlayerManager().getPlayerList())
            o.sendMessage(Text.literal("🗿 " + p.getName().getString() + " — 기둥 속 사내 · " + name + "(으)로 깨어났다").formatted(Formatting.GOLD, Formatting.BOLD), false);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext ctx, List<Text> tip, TooltipType type) {
        tip.add(Text.literal(kind.desc).formatted(Formatting.GRAY));
        switch (kind) {
            case WIND_CATALYST, HEAT_CATALYST, LIGHT_CATALYST -> {
                tip.add(Text.literal("조건: 숙련된 뱀파이어 · 밤 " + NIGHTS_NEED + "번 · 접속 " + HOURS_NEED + "시간").formatted(Formatting.DARK_GRAY));
                tip.add(Text.literal("우클릭: " + RITUAL_SEC + "초 잠드는 의식 (루트당 1명)").formatted(Formatting.DARK_GRAY));
            }
            case REBIRTH_BOOK -> tip.add(Text.literal("우클릭: 종족을 새로 뽑음 (되돌릴 수 없음)").formatted(Formatting.DARK_GRAY));
            case APOSTLE_DRUG -> tip.add(Text.literal("석가면 뱀파이어 · 성흔자는 쓸 수 없음").formatted(Formatting.DARK_RED));
            case ABSORB_CATALYST -> { }
            case BLACK_GRAIL -> tip.add(Text.literal("우클릭: ???").formatted(Formatting.DARK_RED));
            case CHURCH_OATH -> { tip.add(Text.literal("우클릭: 성당교회에 서약 → 신부(수사)").formatted(Formatting.DARK_GRAY));
                tip.add(Text.literal("다른 직업이면 웅크린 채 우클릭 · 흡혈 계열은 불가").formatted(Formatting.DARK_GRAY)); }
            default -> tip.add(Text.literal("우클릭: 자격을 얻음 (직업이 열리면 적용)").formatted(Formatting.DARK_GRAY));
        }
    }
}
