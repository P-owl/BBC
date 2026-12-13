package bbc.job.kotone;

import bbc.combat.Combat;
import bbc.combat.Fighter;
import bbc.combat.Hit;
import bbc.core.Money;
import bbc.core.Tasks;
import bbc.job.alchemy.Targets;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 코토네 카드. 원작(학원 아이돌마스터) 레슨 카드의 구조와 수치를 참고했고 이름은 새로 지었다.
 *  액티브(어필) = 피해, 멘탈 = 버프. 어필 1 = 피해 0.2 (많이 쌓이면 완만하게: dmg()).
 *  ★ = 무대 한 번 (원작 '레슨 중 1회'), ◆ = 첫 손에 들어옴. 각성(심사 무대) 중엔 모든 카드가 강화판.
 * 루트 = 장착한 전용 유물: 해피 원천(호조·절호조) · 저금통(호인상) · 비 갠 뒤 무지개(온존·강기·전력)
 */
public final class Cards {
    private Cards() {}

    public enum Route {
        NONE("기본", null),
        SENSE("해피 원천", bbc.item.Relic.HAPPY_SOURCE),
        LOGIC("저금통", bbc.item.Relic.PIG_DREAM),
        ANOMALY("비 갠 뒤 무지개", bbc.item.Relic.AFTER_RAIN);
        public final String name;
        public final bbc.item.Relic relic;
        Route(String n, bbc.item.Relic r) { name = n; relic = r; }
        public static Route of(ServerPlayerEntity p) {
            for (Route r : values()) if (r.relic != null && bbc.item.Relic.equipped(p, r.relic)) return r;
            return NONE;
        }
    }

    @FunctionalInterface interface Effect { void run(Ctx c); }
    /** plus = 강화판 (심사 무대 중) */
    record Ctx(ServerPlayerEntity p, Stage s, boolean plus, Card card) {
        int v(int base, int plusV) { return plus ? plusV : base; }
    }

    /**
     * @param active 액티브(어필) / 멘탈
     * @param cost   체력 비용 (원작 단위)
     * @param ref    참고한 원작 카드 (주석용, 화면엔 안 나옴)
     */
    public record Card(String id, String name, boolean active, int cost, boolean once, boolean opener, String motion, String desc, Effect fx, String ref) {}

    static final double PARAM_DMG = 0.2;

    // ═════════ 공통 레슨 카드 (사복) ═════════
    static final Card WINK = new Card("wink", "윙크 샷", true, 4, false, false, "ysm:kt_wink",
            "앞 8칸 한 명에게 하트 — 어필 9 (강화 13)", c -> shot(c, c.v(9, 13), 4), "어필의 기본");
    static final Card POSE = new Card("pose", "턴 앤 포즈", true, 3, false, false, "ysm:kt_pose",
            "제자리에서 돌며 주위 3.5칸 어필 4 + 밀어냄 · 원기 +2 (강화 6 · 3)", c -> { c.s().addGenki(c.v(2, 3), false); around(c, c.v(4, 6), 3.5, 7, false); }, "포즈의 기본");
    static final Card BREATH = new Card("breath", "심호흡", false, 0, false, false, "ysm:kt_mental",
            "원기 +4 (강화 +6)", c -> c.s().addGenki(c.v(4, 6), false), "표현의 기본");
    static final Card TOUCH = new Card("touch", "하이터치", true, 6, false, false, "ysm:kt_touch",
            "파고들어 두 번 — 어필 7 ×2, 두 번째에 띄움 (강화 9 ×2)", c -> touch(c, c.v(7, 9)), "시행착오(2회 어필)");
    static final Card DECLARE = new Card("declare", "무대 선언", false, 2, true, false, "ysm:kt_mental",
            "★ 이번 턴 카드 한 장 더 · 2장 뽑기 (강화 3장)", c -> { c.s().uses++; c.s().drawNow(c.v(2, 3)); }, "아이돌 선언");
    static final Card FLOWER = new Card("flower", "꽃길 스텝", true, 5, false, false, "ysm:kt_touch",
            "앞으로 한 걸음 어필 8 · 원기 +7 (강화 11 · 9)", c -> { c.s().addGenki(c.v(7, 9), false); step(c, c.v(8, 11)); }, "전도양양");
    static final Card TENSION = new Card("tension", "텐션 업", false, 0, false, false, "ysm:kt_mental",
            "원기 +11 · 2턴 원기 증가 무효 · 3턴 소비 체력 절반 (강화 14 · 4턴)",
            c -> { c.s().addGenki(c.v(11, 14), false); c.s().genkiBlock += 2; c.s().costDown += c.v(3, 4); }, "하이텐션");

    // ═════════ 해피 원천 (호조 · 절호조, 벚꽃 화보) ═════════
    static final Card S_MOVE = new Card("s_move", "몸짓 연습", false, 1, false, false, "ysm:kt_mental",
            "원기 +1 · 호조 2턴 (강화 2 · 3턴)", c -> { c.s().addGenki(c.v(1, 2), false); c.s().good += c.v(2, 3); }, "몸짓의 기본");
    static final Card S_FACE = new Card("s_face", "표정 연습", false, 1, false, false, "ysm:kt_mental",
            "원기 +1 · 집중 +2 (강화 2 · 3)", c -> { c.s().addGenki(c.v(1, 2), false); c.s().focus += c.v(2, 3); }, "표정의 기본");
    static final Card S_CENTER = new Card("s_center", "센터 포지션", true, 7, false, false, "ysm:kt_pose",
            "주위 4칸 어필 14, 이 카드는 호조 효과 2배 (강화 19)", c -> { c.s().centerDouble = true; around(c, c.v(14, 19), 4, 7, true); c.s().centerDouble = false; }, "자리 확인");
    static final Card S_CALL = new Card("s_call", "다 같이 콜!", true, 5, false, false, "ysm:kt_clap",
            "어필 6 · 호조 2턴 · 이번 턴 한 장 더 (강화 9 · 3턴)", c -> { c.s().good += c.v(2, 3); c.s().uses++; shot(c, c.v(6, 9), 8); }, "구호 외치기");
    static final Card S_UNIQUE = new Card("s_unique", "해피 풀스로틀", false, 4, true, true, "ysm:kt_mental",
            "★◆ 호조 3턴 · 절호조 4턴 (강화 4 · 5턴) — 해피 원천: 고정 원기 +5 · 호조 +3",
            c -> { c.s().good += c.v(3, 4); c.s().great += c.v(4, 5); if (c.s().route == Route.SENSE) { c.s().addGenki(5, true); c.s().good += 3; KtFx.relic(c.p(), 0xFFB13C); } },
            "아드레날린 전개 + 최고로 해피한 원천");

    // ═════════ 저금통 (호인상, 알바) ═════════
    static final Card L_EYE = new Card("l_eye", "눈맞춤", false, 1, false, false, "ysm:kt_mental",
            "원기 +1 · 호인상 +2 (강화 2 · 3)", c -> { c.s().addGenki(c.v(1, 2), false); c.s().impression += c.v(2, 3); }, "시선의 기본");
    static final Card L_MOTI = new Card("l_moti", "의욕 충전", false, 1, false, false, "ysm:kt_mental",
            "원기 +1 · 의욕 +2 (강화 2 · 3)", c -> { c.s().addGenki(c.v(1, 2), false); c.s().motivation += c.v(2, 3); }, "의식의 기본");
    static final Card L_CLAP = new Card("l_clap", "박수 유도", true, 5, false, false, "ysm:kt_clap",
            "호인상의 150%만큼 어필 (강화 200%)", c -> shot(c, Math.ceil(c.s().impression * (c.plus() ? 2.0 : 1.5)), 8), "손뼉");
    static final Card L_MOOD = new Card("l_mood", "기분 전환", true, 4, false, false, "ysm:kt_wink",
            "원기의 100%만큼 어필 (강화 130%)", c -> shot(c, Math.ceil(c.s().genki * (c.plus() ? 1.3 : 1.0)), 4), "기분 전환");
    static final Card L_PIGGY = new Card("l_piggy", "꿀꿀 저금통", true, 6, false, false, "ysm:kt_piggy",
            "번쩍 들어 내리찍기 — (8 + 호인상) × 잔고 배율, 앞쪽 충격파 (강화 12 +)",
            c -> { double v = c.s().param((c.v(8, 12) + c.s().impression) * KotoneProps.piggyMul(Money.get(c.p()))); scored(c.s(), v); KotoneProps.piggySlam(c.p(), (float) dmg(v)); }, "꿀꿀 저금통");
    static final Card L_UNIQUE = new Card("l_unique", "한눈팔기 금지♪", false, 6, true, true, "ysm:kt_nono",
            "★◆ 원기 +2 · 호인상 +7 · 8칸 안 적의 시선을 빼앗아 3초 기술 봉인 (강화 4 · 9)",
            c -> { c.s().addGenki(c.v(2, 4), false); c.s().impression += c.v(7, 9); allure(c, 8, 60); }, "한눈팔면 안 돼 + ABA 미쿠 '아이돌의 매력'");

    // ═════════ 비 갠 뒤 무지개 (온존 · 강기 · 전력, 초등 교복) ═════════
    static final Card A_HELLO = new Card("a_hello", "힘찬 인사", false, 2, false, false, "ysm:kt_mental",
            "강기로 (이미 강기면 2단계) · 온존에서 바꾸면 열의 · 한 장 더 (강화: 원기 +2)", c -> { c.s().toStrong(); if (c.plus()) c.s().addGenki(2, false); }, "인사의 기본");
    static final Card A_IMAGE = new Card("a_image", "이미지 트레이닝", false, 1, false, false, "ysm:kt_mental",
            "온존으로 · 원기 +2 (강화 3)", c -> { c.s().toPreserve(1); c.s().addGenki(c.v(2, 3), false); }, "이미지의 기본");
    static final Card A_MENTAL = new Card("a_mental", "멘탈 트레이닝", false, 1, false, false, "ysm:kt_mental",
            "원기 +2 · 전력값 +2 (강화 3 · 3)", c -> { c.s().addGenki(c.v(2, 3), false); c.s().fullVal += c.v(2, 3); }, "멘트레의 기본");
    static final Card A_STEP = new Card("a_step", "한 걸음 더", true, 5, false, false, "ysm:kt_touch",
            "앞으로 한 걸음 어필 15 (강화 20)", c -> step(c, c.v(15, 20)), "한 걸음");
    static final Card A_JUST = new Card("a_just", "저스트 어필", true, 5, false, false, "ysm:kt_wink",
            "어필 12 · 전력값 +2 (강화 16 · 3)", c -> { c.s().fullVal += c.v(2, 3); shot(c, c.v(12, 16), 4); }, "저스트 어필");
    // 열의는 그 턴에만 (원작 '1턴 한정') — 카드 1장 = 1턴이라 이 카드 뒤에 바로 쓸 수 있게 한 장 더 (원작에 없는 조정)
    static final Card A_UNIQUE = new Card("a_unique", "새로운 빛", false, 4, true, true, "ysm:kt_mental",
            "★◆ 온존 2단계 · 열의 +5 · 이번 턴 한 장 더 (강화 열의 8)", c -> { c.s().toPreserve(2); c.s().enth += c.v(5, 8); c.s().uses++; }, "새로운 빛");

    public static List<Card> deck(Route r) {
        List<Card> d = new ArrayList<>(List.of(WINK, WINK, POSE, BREATH, TOUCH, DECLARE));
        switch (r) {
            case SENSE -> d.addAll(List.of(S_MOVE, S_FACE, S_CENTER, S_CALL, S_UNIQUE));
            case LOGIC -> d.addAll(List.of(L_EYE, L_MOTI, L_CLAP, L_MOOD, L_PIGGY, L_UNIQUE));
            case ANOMALY -> d.addAll(List.of(A_HELLO, A_IMAGE, A_MENTAL, A_STEP, A_JUST, A_UNIQUE));
            default -> d.addAll(List.of(FLOWER, TENSION));
        }
        return d;
    }

    // ═════════ 피해 · 대상 ═════════

    /** 어필 → 피해: 0.2배, 쌓일수록 완만 (어필 10 → 1.8 · 30 → 4.5 · 60 → 7.5 · 120 → 10.6) */
    static double dmg(double param) { double x = param * PARAM_DMG; return x / (1 + x / 18); }

    /** 어필 기록: 심사 무대면 점수 */
    static void scored(Stage s, double param) { if (s.exam) s.score += param; }

    static Hit hitOf(double param, Hit.Kind kind, int stun, double push, double lift) {
        return new Hit((float) dmg(param), kind, stun, push, lift, 12 + param * 0.3, false, false);
    }

    /** 앞 8칸 한 명에게 하트를 날림 (when 틱 뒤에 닿음) */
    static void shot(Ctx c, double base, int when) {
        ServerPlayerEntity p = c.p();
        double v = c.s().param(base);
        scored(c.s(), v);
        LivingEntity t = Combat.targets(p, 8, 22, 1).stream().findFirst().orElse(null);
        Vec3d from = p.getEyePos().add(p.getRotationVec(1f).multiply(0.6)).add(0, -0.15, 0);
        Vec3d to = t != null ? t.getBoundingBox().getCenter() : p.getEyePos().add(p.getRotationVec(1f).multiply(7));
        Tasks.later(when, () -> {
            if (!p.isAlive()) return;
            KtFx.heartShot(p.getServerWorld(), from, to, 4);
            Tasks.later(3, () -> {
                if (t != null && t.isAlive()) { Combat.hit(p, t, hitOf(v, Hit.Kind.HIT, 14, 0.12, 0)); KtFx.hearts(p.getServerWorld(), t.getBoundingBox().getCenter(), 6, 0.35); }
                else KtFx.hearts(p.getServerWorld(), to, 3, 0.25);
            });
        });
        KtFx.tell(p, c.card(), v);
    }

    /** 주위 r 칸 (when 틱 뒤) */
    static void around(Ctx c, double base, double r, int when, boolean big) {
        ServerPlayerEntity p = c.p();
        double v = c.s().param(base);
        scored(c.s(), v);
        Tasks.later(when, () -> {
            if (!p.isAlive()) return;
            ServerWorld w = p.getServerWorld();
            Hit h = hitOf(v, Hit.Kind.HIT, big ? 16 : 12, big ? 0.7 : 0.55, 0.18);
            for (LivingEntity t : near(p, r, false)) Combat.hit(p, t, h);
            KtFx.poseBurst(w, p.getPos().add(0, 0.9, 0), r, big);
        });
        KtFx.tell(p, c.card(), v);
    }

    /** 파고들어 두 번: 두 번째에 띄움 */
    static void touch(Ctx c, double base) {
        ServerPlayerEntity p = c.p();
        Vec3d look = Combat.horizontal(p.getRotationVec(1f));
        Combat.move(p, new Vec3d(look.x * 0.55, 0.05, look.z * 0.55));
        double v1 = c.s().param(base), v2 = c.s().param(base);
        scored(c.s(), v1 + v2);
        Tasks.later(3, () -> {
            if (!p.isAlive()) return;
            for (LivingEntity t : Combat.targets(p, 3.2, 45, 2)) { Combat.hit(p, t, hitOf(v1, Hit.Kind.HIT, 16, 0.1, 0)); KtFx.hearts(p.getServerWorld(), t.getBoundingBox().getCenter(), 3, 0.25); }
        });
        Tasks.later(8, () -> {
            if (!p.isAlive()) return;
            for (LivingEntity t : Combat.targets(p, 3.4, 50, 2)) { Combat.hit(p, t, hitOf(v2, Hit.Kind.AIR, 24, 0.05, 0.85)); KtFx.sparkle(p.getServerWorld(), t.getBoundingBox().getCenter(), 0.9); }
        });
        KtFx.tell(p, c.card(), v1 + v2);
    }

    /** 한 걸음 내디디며 앞 상대에게 */
    static void step(Ctx c, double base) {
        ServerPlayerEntity p = c.p();
        Vec3d look = Combat.horizontal(p.getRotationVec(1f));
        Combat.move(p, new Vec3d(look.x * 0.9, 0.08, look.z * 0.9));
        double v = c.s().param(base);
        scored(c.s(), v);
        Tasks.later(4, () -> {
            if (!p.isAlive()) return;
            for (LivingEntity t : Combat.targets(p, 3.0, 50, 2)) { Combat.hit(p, t, hitOf(v, Hit.Kind.HIT, 18, 0.3, 0)); KtFx.sparkle(p.getServerWorld(), t.getBoundingBox().getCenter(), 1.0); }
        });
        KtFx.tell(p, c.card(), v);
    }

    /** ABA 미쿠 '아이돌의 매력': 시선을 빼앗아 기술 봉인 (평타·가드는 됨) */
    static void allure(Ctx c, double r, int ticks) {
        ServerPlayerEntity p = c.p();
        ServerWorld w = p.getServerWorld();
        int n = 0;
        for (LivingEntity t : near(p, r, true)) {
            Fighter f = Combat.of(t);
            f.sealedUntil = Math.max(f.sealedUntil, Combat.now() + ticks);
            if (t instanceof ServerPlayerEntity tp) { bbc.combat.Fx.lines(tp, 0.9f); bbc.job.JobSkills.bar(tp, "♡ 시선을 빼앗겼다 — " + ticks / 20 + "초 기술 봉인", net.minecraft.util.Formatting.LIGHT_PURPLE); }
            KtFx.hearts(w, t.getEyePos().add(0, 0.5, 0), 4, 0.3);
            n++;
        }
        KtFx.allure(w, p, r);
        bbc.job.JobSkills.bar(p, "♡ 한눈팔기 금지♪ — " + n + "명의 시선 고정", net.minecraft.util.Formatting.LIGHT_PURPLE);
    }

    /** 턴 끝 호인상: 관객(싸우는 상대) 최대 3명에게 호인상만큼 어필 — 경직 없음 */
    static void pulse(Stage s) {
        ServerPlayerEntity p = s.p;
        if (!p.isAlive()) return;
        double v = s.impression;
        List<LivingEntity> ts = near(p, 10, true);
        if (ts.isEmpty()) return;
        scored(s, v);
        ServerWorld w = p.getServerWorld();
        for (LivingEntity t : ts.subList(0, Math.min(3, ts.size()))) {
            Combat.chip(p, t, (float) dmg(v));
            KtFx.hearts(w, t.getEyePos().add(0, 0.45, 0), 2 + (int) Math.min(6, v / 3), 0.22);
        }
    }

    /**
     * 주위 대상. foe = 싸우는 상대만 (적대 몹 · 나를 노리는 몹 · 최근 나와 주고받은 상대 · 연습용 허수아비 · 전투 모드인 플레이어)
     * — 호인상·시선 고정이 마을 사람이나 동물을 건드리지 않게
     */
    static List<LivingEntity> near(ServerPlayerEntity p, double r, boolean foe) {
        List<LivingEntity> out = new ArrayList<>();
        for (Entity en : p.getServerWorld().getOtherEntities(p, new Box(p.getBlockPos()).expand(r + 1), x -> x instanceof LivingEntity && x.isAlive() && !(x instanceof ArmorStandEntity))) {
            LivingEntity t = (LivingEntity) en;
            if (t.squaredDistanceTo(p) > r * r || !Targets.canHit(p, t)) continue;
            if (foe && !foe(p, t)) continue;
            out.add(t);
        }
        out.sort(Comparator.comparingDouble(t -> t.squaredDistanceTo(p)));
        return out;
    }

    static boolean foe(ServerPlayerEntity p, LivingEntity t) {
        if (t instanceof Monster) return true;
        if (t instanceof MobEntity m && m.getTarget() == p) return true;
        if (t.getCommandTags().contains(Combat.DUMMY_TAG)) return true;
        if (t instanceof ServerPlayerEntity tp && bbc.combat.CombatMode.active(tp)) return true;
        Fighter f = Combat.peek(t);
        return f != null && p.getUuid().equals(f.lastAttacker()) && Combat.now() - f.lastHitAt() < 200;
    }
}
