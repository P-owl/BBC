package bbc.job.kotone;

import bbc.combat.Combat;
import bbc.combat.CombatMode;
import bbc.combat.Fx;
import bbc.combat.Hit;
import bbc.combat.Motion;
import bbc.core.Money;
import bbc.core.PlayerData;
import bbc.core.Tasks;
import bbc.item.BbcItems;
import bbc.item.Inv;
import bbc.job.JobSkills;
import bbc.job.JobType;
import bbc.job.Jobs;
import bbc.job.Stamina;
import bbc.skin.YsmOutfits;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 코토네 (숨은 직업, YSM 모델 전용). 학원 아이돌마스터의 프로듀스(레슨 카드 · 체력 · 버프)와 ABA 하츠네 미쿠 키트를 참고.
 *  전투 모드 = 무대 하나. 1·2·3 = 손패 카드, 4 = 휴식(턴 넘김), 5 = P드링크. 카드 1장 = 1턴, 5초 안 쓰면 휴식 턴.
 *  원기 = 방패 (카드 비용을 먼저 내고, 받는 피해도 먼저 막음: 피해 1 = 원기 4).
 *  루트(전용 유물): 해피 원천 = 호조·절호조 (벚꽃 화보) · 저금통 = 호인상 (알바) · 비 갠 뒤 무지개 = 온존·강기·전력 (초등 교복)
 *  각성 '심사 무대' (무대 의상 + 작은 왕관): 모든 카드 강화, 어필이 전부 심사 점수 → 궁극기 「앙코르는 유료예요♪」 = 점수를 터뜨려 주위 큰 피해 + 앙코르 요금
 *  옷: 루트·각성처럼 긴 상태는 그동안 계속, 저금통 카드처럼 짧은 건 모션 동안만 (모션 JSON outfit)
 */
public final class KotoneJob implements JobType {
    public static final KotoneJob INSTANCE = new KotoneJob();
    private KotoneJob() {}

    public static final String ID = "kotone", P = "kt.";
    static final String[] RANKS = {"", "연습생", "아이돌", "톱 아이돌"};
    static final String MODEL = "kotone";
    static final int ENCORE_MIN = 30;

    private static final Map<UUID, Stage> STAGES = new HashMap<>();
    private static final Map<UUID, String> OUTFIT = new HashMap<>();

    @Override public String id() { return ID; }
    @Override public String name() { return "코토네"; }
    @Override public String prefix() { return P; }
    @Override public Item icon() { return BbcItems.PIGGY_BANK; }
    @Override public Formatting color() { return Formatting.LIGHT_PURPLE; }
    @Override public int maxRank() { return 3; }
    @Override public String rankName(int r) { return RANKS[Math.max(1, Math.min(3, r))]; }
    @Override public boolean selectable() { return false; }
    @Override public String[] summary() {
        return new String[]{"세상에서 제일 귀여운 아이돌 지망생 (숨은 직업)", "손패 3장(1·2·3)으로 싸우는 카드 무대 — 카드 1장 = 1턴",
                "루트: 해피 원천 · 저금통 · 비 갠 뒤 무지개 (전용 유물)", "각성 '심사 무대' · 궁극기 「앙코르는 유료예요♪」"};
    }
    /** 대기 · 걷기 · 달리기는 YSM 모델 자체 애니메이션 (싸움 자세를 덮지 않음) */
    @Override public String stance() { return "none"; }
    @Override public bbc.move.Travel.Kit travel() { return KotoneTravel.INSTANCE; }
    @Override public String ultimateName() { return "앙코르는 유료예요♪"; }
    @Override public boolean quietAwaken(ServerPlayerEntity p, PlayerData.Entry e) { return true; }

    public static boolean is(PlayerData.Entry e) { return e != null && ID.equals(e.job); }
    public static Stage stage(ServerPlayerEntity p) { return STAGES.get(p.getUuid()); }

    // ═════════ 기술 칸 (카드 목록 — 기술 창 · 정보용. 실제 사용은 slotOverride) ═════════
    private static final JobSkills.Set SET = new JobSkills.Set() {
        @Override public JobSkills.Skill[] skills(ServerPlayerEntity p, PlayerData.Entry e) {
            List<JobSkills.Skill> l = new ArrayList<>();
            for (Cards.Card c : distinct(Cards.deck(Cards.Route.of(p)))) l.add(new JobSkills.Skill(c.name(), c.name(), 1, 0, 0, c.desc()));
            return l.toArray(JobSkills.Skill[]::new);
        }
        @Override public boolean use(ServerPlayerEntity p, PlayerData.Entry e, int skill) { return false; }
        @Override public String costName() { return "체력"; }
    };
    @Override public JobSkills.Set skills() { return SET; }

    static List<Cards.Card> distinct(List<Cards.Card> d) {
        List<Cards.Card> out = new ArrayList<>();
        for (Cards.Card c : d) if (!out.contains(c)) out.add(c);
        return out;
    }

    @Override public void onJoin(ServerPlayerEntity p, PlayerData.Entry e) { e.num(P + "rank", 1); }
    @Override public void onQuit(ServerPlayerEntity p, PlayerData.Entry e) {
        STAGES.remove(p.getUuid());
        if (OUTFIT.remove(p.getUuid()) != null) YsmOutfits.off(p);
    }

    // ═════════ 키 ═════════

    @Override
    public boolean slotOverride(ServerPlayerEntity p, int slot) {
        Stage s = ensure(p);
        if (s == null) return false;
        if (slot < Stage.HAND) play(p, s, slot);
        else if (slot == 3) rest(p, s, false);
        else drink(p, s);
        return true;
    }

    static Stage ensure(ServerPlayerEntity p) {
        Stage s = STAGES.get(p.getUuid());
        if (s == null && CombatMode.active(p) && p.isAlive()) {
            s = new Stage(p, Cards.Route.of(p));
            STAGES.put(p.getUuid(), s);
            s.startTurn();
            JobSkills.bar(p, "♪ 무대 시작 — " + s.route.name + " (1·2·3 카드 · 4 휴식 · 5 P드링크)", Formatting.LIGHT_PURPLE);
            outfit(p, true);
        }
        return s;
    }

    static void play(ServerPlayerEntity p, Stage s, int slot) {
        if (s.busy() || s.nextTurnAt > 0) return;
        Cards.Card c = s.hand[slot];
        if (c == null || s.uses <= 0) return;
        int cost = s.cost(c);
        if (!s.pay(cost)) { JobSkills.bar(p, c.name() + " — 체력이 모자라요 (비용 " + cost + ", 원기 " + (int) s.genki + ")", Formatting.RED); return; }
        s.hand[slot] = null;
        if (c.once()) { s.gone.add(c); s.onceUsed.add(c.id()); } else s.discard.add(c);
        s.uses--;
        long now = Combat.now();
        Motion.play(p, c.motion());
        if (!c.active()) KtFx.mental(p, s.route == Cards.Route.LOGIC ? KtFx.PINK : s.route == Cards.Route.ANOMALY ? KtFx.RAIN : KtFx.YELLOW);
        c.fx().run(new Cards.Ctx(p, s, s.exam, c));
        if (!c.active() && !c.id().equals("l_unique")) JobSkills.bar(p, "♪ " + c.name() + " — " + buffs(s), Formatting.LIGHT_PURPLE);
        relicAfter(p, s, c);
        int len = Math.max(8, Motion.length(c.motion()));
        s.busyFrom = now;
        s.busyUntil = now + Math.max(6, len - 4);
        Combat.afterSkill(p, Math.max(4, len - 6));
        s.turnAt = now;
        if (s.uses <= 0 || s.handEmpty()) s.nextTurnAt = now + 4;
    }

    /** 전용 유물: 돼지꿈 저금통 (호인상 6↑ 카드 뒤 호인상 +3 · 한 장 더, 무대 한 번) · 비 갠 뒤 무지개 (온존2 에서 멘탈 카드 뒤 열의 +4, 체력 1, 네 번) */
    static void relicAfter(ServerPlayerEntity p, Stage s, Cards.Card c) {
        if (s.route == Cards.Route.LOGIC && s.relicUses < 1 && s.impression >= 6) {
            s.relicUses++;
            s.impression += 3;
            s.uses++;
            KtFx.relic(p, KtFx.PINK);
            JobSkills.bar(p, "♪ 돼지꿈 저금통 — 호인상 +3 · 한 장 더!", Formatting.LIGHT_PURPLE);
        } else if (s.route == Cards.Route.ANOMALY && s.relicUses < 4 && !c.active() && s.stance == Stage.Stance.PRESERVE && s.stanceLv >= 2
                && Stamina.spend(p, Stage.STAMINA_PER_COST)) {
            s.relicUses++;
            s.enth += 4;
            KtFx.relic(p, KtFx.RAIN);
        }
    }

    static void rest(ServerPlayerEntity p, Stage s, boolean auto) {
        if (s.busy() || s.nextTurnAt > 0) return;
        Stamina.give(p, 2 * Stage.STAMINA_PER_COST);
        s.nextTurn();
        JobSkills.bar(p, (auto ? "휴식 (5초) — " : "휴식 — ") + "체력 +2 · 턴 " + s.turn, Formatting.GRAY);
    }

    static void drink(ServerPlayerEntity p, Stage s) {
        if (s.busy()) return;
        if (p.getItemCooldownManager().isCoolingDown(BbcItems.P_DRINK)) { JobSkills.bar(p, "P드링크 — 아직 배불러요", Formatting.GRAY); return; }
        if (!p.isCreative() && !Inv.take(p, BbcItems.P_DRINK, 1)) { JobSkills.bar(p, "P드링크가 없어요", Formatting.GRAY); return; }
        KotoneProps.drink(p);
        p.getItemCooldownManager().set(BbcItems.P_DRINK, 20 * 10);
        long now = Combat.now();
        s.busyFrom = now;
        s.busyUntil = now + 26;
    }

    // ═════════ 매 틱 ═════════

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(KotoneJob::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((h, server) -> { STAGES.remove(h.getPlayer().getUuid()); OUTFIT.remove(h.getPlayer().getUuid()); });
    }

    private static int clock;

    private static void tick(MinecraftServer server) {
        clock++;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            PlayerData.Entry e = Jobs.entry(p);
            if (!is(e)) { if (STAGES.remove(p.getUuid()) != null || OUTFIT.containsKey(p.getUuid())) { OUTFIT.remove(p.getUuid()); YsmOutfits.off(p); } continue; }
            Stage s = STAGES.get(p.getUuid());
            if (!CombatMode.active(p) || !p.isAlive()) {
                if (s != null) { STAGES.remove(p.getUuid()); outfit(p, true); }
            } else {
                if (s == null) s = ensure(p);
                if (s != null) {
                    long now = Combat.now();
                    if (s.nextTurnAt > 0 && now >= s.nextTurnAt) { s.nextTurnAt = -1; s.nextTurn(); }
                    else if (HOLD.contains(p.getUuid())) s.turnAt = now;   // 시험용 멈춤
                    else if (s.nextTurnAt < 0 && !s.busy() && now - s.turnAt >= Stage.TURN_TICKS) rest(p, s, true);
                    if (s.exam && !bbc.combat.Awaken.active(p)) s.exam = false;
                }
            }
            if (clock % 40 == 0) outfit(p, false);
        }
    }

    // ═════════ 옷 (YSM 뼈 덮기 — 어떤 뼈인지는 자원 팩 · config 의 kotone.json) ═════════

    static String outfitSpec(ServerPlayerEntity p, Stage s) {
        String clothes = null; int hat = 0, crown = 0, cat = 0;
        if (s != null && s.exam) { clothes = "stage"; crown = 1; }
        else switch (Cards.Route.of(p)) {
            case LOGIC -> { clothes = "gym"; hat = 1; }
            case SENSE -> clothes = "sakura";
            case ANOMALY -> { clothes = "school"; cat = 1; }
            default -> { if (s != null) clothes = "private"; }
        }
        return clothes == null ? null : MODEL + ":clothes=" + clothes + ",hat=" + hat + ",crown=" + crown + ",cat=" + cat;
    }

    /** 바뀌었으면 바로, 아니면 2초마다 다시 알림 (나중에 시야에 들어온 사람도 보이게, 3초 지나면 저절로 꺼짐) */
    static void outfit(ServerPlayerEntity p, boolean now) {
        String spec = outfitSpec(p, STAGES.get(p.getUuid()));
        String old = OUTFIT.get(p.getUuid());
        if (spec == null) { if (old != null) { OUTFIT.remove(p.getUuid()); YsmOutfits.off(p); } return; }
        if (now || !spec.equals(old) || clock % 40 == 0) { YsmOutfits.set(p, spec, 70); OUTFIT.put(p.getUuid(), spec); }
    }

    /** 원기 방패: 받는 피해를 원기로 먼저 막음 (LivingEntityDamageMixin) */
    public static float absorb(LivingEntity self, float dmg) {
        if (dmg <= 0 || !(self instanceof ServerPlayerEntity p)) return dmg;
        Stage s = STAGES.get(p.getUuid());
        if (s == null || s.genki <= 0) return dmg;
        double use = Math.min(s.genki, dmg * Stage.GENKI_PER_HP);
        s.genki -= use;
        ServerWorld w = p.getServerWorld();
        w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BLOCK_AMETHYST_BLOCK_HIT, SoundCategory.PLAYERS, 0.7f, 1.6f);
        return (float) Math.max(0, dmg - use / Stage.GENKI_PER_HP);
    }

    // ═════════ 각성: 심사 무대 ═════════

    @Override
    public void onAwaken(ServerPlayerEntity p, PlayerData.Entry e) {
        Stage s = ensure(p);
        ServerWorld w = p.getServerWorld();
        Vec3d c = p.getPos();
        Motion.play(p, "ysm:kt_stage");
        KtFx.spot(w, c, 2.2, 60);
        KtFx.hearts(w, p.getEyePos().add(0, 0.6, 0), 10, 0.4);
        bbc.combat.WorldFx.ring(w, c.add(0, 0.1, 0), new Vec3d(0, 1, 0), 0.5, 5.0, 0.35, 12, KtFx.YELLOW);
        Fx.flash(p, 0.45f);
        Fx.shakeAround(w, c, 8, 0.35f);
        w.playSound(null, c.x, c.y, c.z, SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 1f, 1.5f);
        w.playSound(null, c.x, c.y, c.z, SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.8f, 1.3f);
        if (s == null) return;
        s.exam = true;
        s.score = 0;
        s.extraNext += 1;
        s.nextTurnAt = -1;
        s.nextTurn();
        long now = Combat.now();
        s.busyFrom = now;
        s.busyUntil = now + Math.max(10, Motion.length("ysm:kt_stage") - 4);
        outfit(p, true);
        JobSkills.bar(p, "✦ 심사 무대 — 모든 카드 강화 · 어필은 심사 점수로 (G: 앙코르)", Formatting.GOLD);
    }

    @Override
    public void onAwakenEnd(ServerPlayerEntity p, PlayerData.Entry e) {
        Stage s = STAGES.get(p.getUuid());
        if (s == null) return;
        s.exam = false;
        outfit(p, true);
        JobSkills.bar(p, "심사 끝 — 남은 점수 " + (int) s.score, Formatting.GRAY);
    }

    @Override
    public String noUltimate(ServerPlayerEntity p) {
        Stage s = STAGES.get(p.getUuid());
        if (s == null || !s.exam) return "무대 위에서만 (전투 모드)";
        if (s.score < ENCORE_MIN) return "앙코르를 받으려면 심사 점수 " + ENCORE_MIN + " 이상 (지금 " + (int) s.score + ")";
        return null;
    }

    /** 궁극기 「앙코르는 유료예요♪」: 인사 → 손가락으로 동전 비비기(유료) → 손키스 = 점수를 터뜨려 주위 7칸 큰 어필 + 앙코르 요금 */
    @Override
    public boolean ultimate(ServerPlayerEntity p, PlayerData.Entry e) {
        Stage s = STAGES.get(p.getUuid());
        if (s == null) return false;
        double sc = s.score;
        s.score = 0;
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "ysm:kt_encore");
        long now = Combat.now();
        int len = Math.max(30, Motion.length("ysm:kt_encore"));
        s.busyFrom = now;
        s.busyUntil = now + len - 4;
        Combat.invuln(p, 26);
        KtFx.spot(w, p.getPos(), 2.0, len);
        w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_ALLAY_AMBIENT_WITHOUT_ITEM, SoundCategory.PLAYERS, 1f, 1.2f);
        Tasks.later(17, () -> {   // 동전 비비기: 금빛 반짝 + 동전 소리
            if (!p.isAlive()) return;
            Vec3d h = p.getEyePos().add(p.getRotationVec(1f).multiply(0.5)).add(0, -0.3, 0);
            bbc.combat.WorldFx.glint(w, h, 0.7, KtFx.YELLOW);
            w.playSound(null, h.x, h.y, h.z, SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 1f, 1.8f);
            w.playSound(null, h.x, h.y, h.z, SoundEvents.BLOCK_CHAIN_PLACE, SoundCategory.PLAYERS, 0.8f, 2.0f);
        });
        Tasks.later(29, () -> {   // 손키스: 큰 하트 폭발
            if (!p.isAlive()) return;
            double param = Math.min(240, sc * 0.6 + 20);
            double x = param * Cards.PARAM_DMG;
            float dmg = (float) (x / (1 + x / 22));
            Hit h = new Hit(dmg, Hit.Kind.KNOCK, 24, 1.4, 0.55, 40, true, false).noParry();
            int n = 0;
            for (LivingEntity t : Cards.near(p, 7, false)) { Combat.hit(p, t, h); KtFx.hearts(w, t.getEyePos(), 6, 0.4); n++; }
            Vec3d c = p.getPos().add(0, 1, 0);
            bbc.combat.WorldFx.ring(w, c, new Vec3d(0, 1, 0), 0.5, 7, 0.45, 14, KtFx.PINK);
            bbc.combat.WorldFx.ring(w, c.add(0, 0.5, 0), new Vec3d(0, 1, 0), 0.4, 6, 0.3, 16, KtFx.YELLOW);
            KtFx.hearts(w, p.getEyePos().add(0, 0.5, 0), 16, 0.5);
            Fx.flash(p, 0.5f);
            Fx.shakeAround(w, c, 9, 0.6f);
            w.playSound(null, c.x, c.y, c.z, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, SoundCategory.PLAYERS, 1f, 1.1f);
            w.playSound(null, c.x, c.y, c.z, SoundEvents.ENTITY_FIREWORK_ROCKET_TWINKLE, SoundCategory.PLAYERS, 1f, 1.2f);
            long fee = Math.min(3000, Math.round(sc * 8));
            if (fee > 0) Money.add(p, fee, "앙코르 요금");
            JobSkills.bar(p, String.format(java.util.Locale.ROOT, "♪ 앙코르! 점수 %d → 피해 %.1f · %d명 · 앙코르 요금 %s", (int) sc, dmg, n, Money.fmt(fee)), Formatting.GOLD);
        });
        return true;
    }

    // ═════════ HUD: 손패 3장 · 휴식(남은 시간) · P드링크 ═════════

    @Override
    public bbc.net.SkillHudPayload hudOverride(ServerPlayerEntity p) {
        Stage s = STAGES.get(p.getUuid());
        if (s == null || !CombatMode.active(p)) return null;
        long now = Combat.now();
        boolean busy = s.busy() || s.nextTurnAt > 0;
        int bl = (int) Math.max(1, (s.busyUntil - now) / 2), bm = (int) Math.max(1, (s.busyUntil - s.busyFrom) / 2);
        List<String> n = new ArrayList<>(); List<Integer> st = new ArrayList<>(), left = new ArrayList<>(), max = new ArrayList<>();
        for (int i = 0; i < Stage.HAND; i++) {
            Cards.Card c = s.hand[i];
            if (c == null) { n.add(""); st.add(2); left.add(0); max.add(1); continue; }
            int cost = s.cost(c);
            n.add((c.active() ? "" : "♪ ") + c.name() + (c.once() ? "★" : "") + (s.exam ? "+" : "") + "  " + cost);
            boolean ok = s.uses > 0 && s.affordable(cost);
            st.add(busy ? 1 : ok ? 0 : 2); left.add(busy ? bl : 0); max.add(busy ? bm : 1);
        }
        int tl = (int) Math.max(0, (Stage.TURN_TICKS - (now - s.turnAt)) / 2);
        n.add("휴식 (턴 넘김)"); st.add(busy ? 2 : 3); left.add(busy ? 0 : tl); max.add(Stage.TURN_TICKS / 2);
        int drinks = Inv.count(p, BbcItems.P_DRINK);
        float cd = p.getItemCooldownManager().getCooldownProgress(BbcItems.P_DRINK, 0f);
        n.add("P드링크 ×" + drinks);
        if (cd > 0) { st.add(1); left.add((int) (cd * 100)); max.add(100); }
        else { st.add(drinks > 0 || p.isCreative() ? 0 : 2); left.add(0); max.add(1); }
        return new bbc.net.SkillHudPayload(title(s), n, st, left, max, ultimateName());
    }

    /** 위: 턴 · 원기 · (심사 점수) · 루트 / 아래: 버프 */
    static String title(Stage s) {
        String top = "턴 " + s.turn + " · 원기 " + (int) s.genki + (s.exam ? " · 심사 " + (int) s.score : "") + " · " + s.route.name + (s.uses > 1 ? " · 한 장 더 ×" + (s.uses - 1) : "");
        String b = buffs(s);
        return b.isEmpty() ? top : b + "\n" + top;
    }

    static String buffs(Stage s) {
        List<String> l = new ArrayList<>();
        if (s.good > 0) l.add("호조 " + s.good);
        if (s.great > 0) l.add("절호조 " + s.great);
        if (s.focus > 0) l.add("집중 " + s.focus);
        if (s.impression > 0) l.add("호인상 " + s.impression);
        if (s.motivation > 0) l.add("의욕 " + s.motivation);
        if (!s.stanceName().isEmpty()) l.add(s.stanceName());
        if (s.enth > 0) l.add("열의 " + s.enth);
        if (s.fullVal > 0) l.add("전력값 " + s.fullVal);
        if (s.costDown > 0) l.add("체력 절반 " + s.costDown);
        if (s.genkiBlock > 0) l.add("원기 무효 " + s.genkiBlock);
        return String.join(" · ", l);
    }

    private static final java.util.Set<UUID> HOLD = new java.util.HashSet<>();

    /** 관리자 · 시험용: 턴 시간(5초 휴식) 멈춤 켜고 끄기 */
    public static String adminHold(ServerPlayerEntity p) {
        boolean on = HOLD.add(p.getUuid());
        if (!on) HOLD.remove(p.getUuid());
        return on ? "코토네 턴 시간 멈춤 (휴식은 4키로만)" : "코토네 턴 시간 다시 흐름";
    }

    /** 관리자: 루트 유물을 바로 장착 (sense · logic · anomaly · none). 무대 중이면 새 덱으로 다시 시작 */
    public static String adminRoute(ServerPlayerEntity p, String route) {
        PlayerData.Entry e = Jobs.entry(p);
        for (int i = 0; i < bbc.item.Relic.SLOTS; i++) {
            bbc.item.Relic r = bbc.item.Relic.slot(e, i);
            if (r != null && r.family == bbc.item.Relic.Family.IDOL) bbc.item.Relic.set(e, i, null, 0);
        }
        Cards.Route want = switch (route) { case "sense" -> Cards.Route.SENSE; case "logic" -> Cards.Route.LOGIC; case "anomaly" -> Cards.Route.ANOMALY; default -> Cards.Route.NONE; };
        if (want.relic != null) {
            int at = 0;
            for (int i = 0; i < bbc.item.Relic.SLOTS; i++) if (bbc.item.Relic.slot(e, i) == null) { at = i; break; }
            bbc.item.Relic.set(e, at, want.relic, 0);
        }
        Jobs.dirty(p);
        bbc.item.Bonus.dirty(p);
        STAGES.remove(p.getUuid());
        outfit(p, true);
        return "코토네 루트: " + want.name;
    }

    /** /bbc kotone — 지금 루트의 덱 */
    public static void describe(ServerPlayerEntity p) {
        Cards.Route r = Cards.Route.of(p);
        p.sendMessage(Text.literal("♪ 코토네 덱 — 루트: " + r.name + (r.relic != null ? " (" + r.relic.name + ")" : " (전용 유물 없음)")).formatted(Formatting.LIGHT_PURPLE), false);
        for (Cards.Card c : distinct(Cards.deck(r))) {
            long k = Cards.deck(r).stream().filter(x -> x == c).count();
            p.sendMessage(Text.literal((c.active() ? " 어필 " : " 멘탈 ") + c.name() + (k > 1 ? " ×" + k : "") + " · 체력 " + c.cost()).formatted(c.active() ? Formatting.WHITE : Formatting.AQUA)
                    .append(Text.literal("  " + c.desc()).formatted(Formatting.GRAY)), false);
        }
        p.sendMessage(Text.literal(" 4 휴식 (체력 +2, 턴 넘김) · 5 P드링크 (체력 +6 · 원기 +7) · 원기는 받는 피해도 먼저 막음 (피해 1 = 원기 4)").formatted(Formatting.DARK_GRAY), false);
    }
}
