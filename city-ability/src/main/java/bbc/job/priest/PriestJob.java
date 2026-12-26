package bbc.job.priest;

import bbc.combat.Awaken;
import bbc.combat.Combat;
import bbc.combat.Hit;
import bbc.combat.Motion;
import bbc.combat.WorldFx;
import bbc.core.PlayerData;
import bbc.core.Tasks;
import bbc.grow.Stat;
import bbc.job.JobSkills;
import bbc.job.JobType;
import bbc.job.Jobs;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.registry.tag.EntityTypeTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 신부 (성당교회) — 사도 · 흡혈귀 · 이단 사냥꾼. 기획 '신부' 항목.
 * 되는 법: 성당교회 서약서 우클릭 (석가면 뱀파이어는 불가). 단계: 1 수사 → 2 신부 → 3 대행자 (스타일 고름) → 4 매장기관 (서버 2자리)
 *   수사 → 신부: 퇴마(언데드 · 흡혈 계열 처치) 100 + 세례영창 완주 5번
 *   신부 → 대행자: 퇴마 500 + 파워 8 + 흡혈 계열 플레이어 또는 보스 처치 1
 *   대행자 → 매장기관: 퇴마 2,000 + 보스 처치 3 (자리 2개, 비면 들어감)
 * 상시: 언데드 · 흡혈 계열에게 주는 피해 +20% (+5%/단계). 성직 기술은 그 대상에게 '신성' 판정 (훨씬 셈), 세례영창은 사람 · 일반 몹에게 0
 * 공통 기술: 흑건 투척 · 세례영창(10카운트) · 성역 결계 · 정화의 손바닥 / 신부: 말뚝 박기(부활 부정) · 성수
 * 대행자 스타일: 체술(성흔 연타 · 무릎 올려치기, 맨손 +15%) · 흑건 사수(흑건 난사 · 벽 튀기) · 봉인 수녀(붉은 성의 묶기 · 이단 탐지) · 이단 협력자(사도 직업이 들어오면)
 * 각성 '성령 강림' (강화+추가형): 주는 피해 ×1.2, 세례영창이 즉시 10카운트. 각성기 '최후의 세례' — 하늘에서 빛기둥
 */
public final class PriestJob implements JobType {
    public static final PriestJob INSTANCE = new PriestJob();
    private PriestJob() {}

    public static final String ID = "priest", P = "pr.";
    static final String[] RANKS = {"", "수사", "신부", "대행자", "매장기관"};
    /** 신앙심 (0~100): 세례영창은 FAITH_CHANT 이상, 대행자 서품은 FAITH_AGENT 이상. 서약하면 FAITH_START 에서 시작 */
    public static final int FAITH_CHANT = 50, FAITH_AGENT = 70, FAITH_START = 30;
    public static final int TO_PRIEST_EXO = 100, TO_PRIEST_CHANT = 5, TO_AGENT_EXO = 500, TO_AGENT_POWER = 8, TO_BURIAL_EXO = 2000, TO_BURIAL_BOSS = 3, BURIAL_SEATS = 2;

    public enum Style {
        BODY("body", "체술 대행자", "근접 콤보 최강 · 맨손 평타 +15%"),
        KEYS("keys", "흑건 사수", "흑건을 퍼붓는 원거리 · 벽 튀기 기동"),
        SEAL("seal", "의체 집행자", "의수와 흑건으로 붙어 싸우는 근접형 (받은 전투 영상 기준)"),
        HERETIC("heretic", "이단 협력자", "교회와 계약한 사도 (사도 직업이 들어오면)");
        public final String id, name, desc;
        Style(String id, String name, String desc) { this.id = id; this.name = name; this.desc = desc; }
        public static Style of(PlayerData.Entry e) { String s = e.str(P + "style"); for (Style x : values()) if (x.id.equals(s)) return x; return null; }
    }

    @Override public String id() { return ID; }
    @Override public String name() { return "신부"; }
    @Override public String prefix() { return P; }
    @Override public Item icon() { return bbc.item.BbcItems.job(bbc.item.JobItem.Kind.CHURCH_OATH); }
    @Override public Formatting color() { return Formatting.WHITE; }
    @Override public int maxRank() { return 4; }
    @Override public String rankName(int r) { return RANKS[Math.max(1, Math.min(4, r))]; }
    @Override public boolean selectable() { return false; }
    @Override public Stat skillStat() { return Stat.INT; }
    @Override public String stance() { return "stance_pr"; }
    @Override public bbc.move.Travel.Kit travel() { return PriestTravel.INSTANCE; }
    @Override public String guardMotion() { return "guard_pr"; }
    @Override public String ultimateName() { return "최후의 세례"; }
    @Override public String ultimateName(PlayerData.Entry e) { return BodyArts.fallen(e) ? "흑심 범람" : BodyArts.body(e) ? (BodyArts.mud(e) ? "최후의 일격 (버팀 뒤)" : "진각 붕권") : KeyArts.keys(e) ? "하늘의 탄두" : ExecArts.exec(e) ? "처단 선고" : "최후의 세례"; }
    @Override public String[] summary() {
        return new String[]{"성당교회의 사냥꾼 — 흡혈귀 · 사도 · 이단", "흑건 · 세례영창 · 성역 결계", "수사 → 신부 → 대행자 (스타일 4종) → 매장기관", "성당교회 서약서로 입문"};
    }

    private static final bbc.combat.Weapon.M1Profile M1 = new bbc.combat.Weapon.M1Profile(5, 4, 2, 1.05f, 0.4, "pr_", 6);
    @Override public bbc.combat.Weapon.M1Profile m1() { return M1; }
    /** 체술 대행자 · 타락: 손바닥 평타 세트 (빠르고 짧음) */
    private static final bbc.combat.Weapon.M1Profile M1_BODY = new bbc.combat.Weapon.M1Profile(5, 3, 2, 1.1f, 0.2, "prb_", 6);
    @Override public bbc.combat.Weapon.M1Profile m1(ServerPlayerEntity p) { return BodyArts.fist(p) ? BodyArts.M1_FIST : BodyArts.body(Jobs.entry(p)) ? M1_BODY : M1; }
    @Override public String stance(ServerPlayerEntity p) { PlayerData.Entry e = Jobs.entry(p); return BodyArts.fallen(e) ? "stance_prf" : BodyArts.fist(p) ? "stance_prk" : BodyArts.body(e) ? "stance_prb" : KeyArts.keys(e) && Awaken.active(p) ? "stance_prh" : ExecArts.exec(e) ? "stance_pex" : "stance_pr"; }
    @Override public void onAwakenEnd(ServerPlayerEntity p, PlayerData.Entry e) { BodyArts.fistEnd(p); if (BodyArts.fallen(e)) BodyArts.fallEnd(p); if (KeyArts.keys(e)) KeyArts.awakenEnd(p); if (ExecArts.exec(e)) ExecArts.awakenEnd(p); }
    @Override public void onQuit(ServerPlayerEntity p, PlayerData.Entry e) { BodyArts.fistQuit(p); }
    @Override public String noUltimate(ServerPlayerEntity p) {
        if (!BodyArts.fist(p)) return null;
        if (!BodyArts.revived(p)) return "아직이다 — 한 번 쓰러질 뻔하고 일어선 뒤에 '최후의 일격'";
        return aimed(p, 8) == null && BodyArts.closest(p, 7) == null ? "앞에 대상이 없습니다 (8칸)" : null;   // 대상이 없으면 공통 '난무'로 새지 않게
    }
    @Override public String guardMotion(ServerPlayerEntity p) { return BodyArts.body(Jobs.entry(p)) ? "guard_prb" : "guard_pr"; }
    @Override public void m1Fx(ServerPlayerEntity p, String motion) { if (motion.startsWith("prb_") || motion.startsWith("prk_")) BodyArts.m1Fx(p, motion); }
    @Override public void onDealt(ServerPlayerEntity p, LivingEntity t, float dmg, boolean m1) { if (BodyArts.body(Jobs.entry(p))) BodyArts.onDealt(p, t, m1); }

    public static boolean is(PlayerData.Entry e) { return ID.equals(e.job); }
    public static int rank(PlayerData.Entry e) { return is(e) ? Math.max(1, (int) e.num(P + "rank")) : 0; }

    @Override public void onJoin(ServerPlayerEntity p, PlayerData.Entry e) { e.num(P + "rank", 1); e.num(P + "faith", FAITH_START); e.flag(P + "faithInit", true); }

    // ═════════ 신앙심 ═════════
    public static double faith(PlayerData.Entry e) { return e.num(P + "faith"); }
    /**
     * 얻기: 퇴마 (언데드 · 흡혈 계열 처치 +1, 흡혈 계열 플레이어 +5, 보스 +5) · 세례영창 완주 +2 · 성역 결계 +0.5 · 교회에 몸담은 시간 (10분마다 +1, 60까지).
     * 잃기: 흡혈 계열이 아닌 사람을 죽임 −10 · 마을 사람/상인 −6 · 철 골렘 −3
     */
    public static void addFaith(ServerPlayerEntity p, PlayerData.Entry e, double d) {
        if (!is(e) || BodyArts.fallen(e)) return;
        double before = faith(e), now = Math.max(0, Math.min(100, before + d));
        if (now == before) return;
        e.num(P + "faith", now);
        if ((int) now != (int) before || Math.abs(d) >= 1)
            JobSkills.bar(p, "✝ 신앙심 " + (d > 0 ? "+" : "") + (Math.abs(d) < 1 ? String.format(java.util.Locale.ROOT, "%.1f", d) : String.valueOf((int) d)) + " → " + (int) now
                    + (before < FAITH_CHANT && now >= FAITH_CHANT ? " · 세례영창을 쓸 수 있다" : before >= FAITH_CHANT && now < FAITH_CHANT ? " · 세례영창을 잃었다" : ""), d > 0 ? Formatting.GOLD : Formatting.DARK_RED);
        Jobs.dirty(p);
    }
    /** 체술 '진각 붕권' 얻는 조건 */
    static boolean jingak(PlayerData.Entry e) { return e.flag(P + "jingak") || (e.num(P + "boss") >= 2 && e.num(P + "exo") >= 1000); }
    /** 세례영창을 쓸 수 있나 — 안 되면 이유 */
    static String chantBlocked(PlayerData.Entry e) {
        return faith(e) >= FAITH_CHANT ? null : "신앙심이 모자라다 (" + (int) faith(e) + " / " + FAITH_CHANT + ") — 퇴마 · 영창으로 신앙을 쌓으세요";
    }

    @Override public String hudTitle(ServerPlayerEntity p, PlayerData.Entry e) {
        Style st = Style.of(e);
        if (BodyArts.fallen(e)) return "타락한 대행자" + (Awaken.active(p) ? " · 진흙의 축복" : "");
        return (rank(e) >= 3 && st != null ? st.name : rankName(rank(e))) + " · 퇴마 " + (int) e.num(P + "exo") + " · 신앙 " + (int) faith(e) + (Awaken.active(p) ? " · 성령 강림" : "");
    }

    @Override public float damageMul(ServerPlayerEntity p) { return Awaken.active(p) ? (BodyArts.fallen(Jobs.entry(p)) ? 1.25f : 1.2f) : 1f; }

    /** 신성 대상: 언데드 몹 · 석가면 뱀파이어 · 사도 */
    public static boolean unholy(LivingEntity t) {
        if (t.getType().isIn(EntityTypeTags.UNDEAD)) return true;
        if (t instanceof ServerPlayerEntity tp) { PlayerData.Entry o = Jobs.entry(tp); return bbc.job.vampire.VampireJob.is(o) || "apostle".equals(o.job); }
        return false;
    }

    // ═════════ 기술 ═════════
    /** 신부 · 흑건 사수 · 봉인 수녀 기술 (체술 대행자 · 타락은 BodyArts 의 카드 7장 — 각성하면 통째로 바뀜) */
    static final JobSkills.Skill[] SKILLS = {
            new JobSkills.Skill("흑건 투척", "흑건", 1, 15, 4, "흑건 세 자루를 부채꼴로 던짐 (10칸). 흡혈 계열 · 언데드에겐 신성 피해"),
            new JobSkills.Skill("세례영창", "영창", 1, 30, 25, "[신앙심 " + FAITH_CHANT + "↑] 서서 6초 영창 (10단계) — 8칸 안 흡혈 계열 · 언데드가 셀수록 아파하고 10에서 정화. 사람 · 일반 몹은 0. 맞아 경직되면 끊김"),
            new JobSkills.Skill("성역 결계", "결계", 1, 35, 30, "6칸 결계 8초: 아군 재생 + 받는 피해 −20%, 흡혈 계열 · 언데드는 둔화 + 지속 신성 피해"),
            new JobSkills.Skill("정화의 손바닥", "정화", 1, 15, 6, "짧게 파고드는 손바닥 일격 (평타로 다시 이어짐), 내 해로운 효과를 지움"),
            new JobSkills.Skill("말뚝 박기", "말뚝", 2, 20, 8, "흑건을 모아 깊게 찔러 박음 — 긴 경직, 흡혈 계열은 5초 동안 회복 불가 (부활 부정)"),
            new JobSkills.Skill("성수", "성수", 2, 20, 12, "앞 5칸에 성수 — 흡혈 계열 · 언데드 신성 피해 + 실명, 내 불을 끔"),
            new JobSkills.Skill("흑건 난사", "난사", 3, 30, 10, "[흑건 사수] 좌우로 흑건 여섯 자루"),
            new JobSkills.Skill("벽 튀기", "튀기", 3, 20, 8, "[흑건 사수] 뒤로 높이 튀어 오르며 가장 가까운 적에게 흑건 셋을 내리꽂음"),
            new JobSkills.Skill("붉은 성의 묶기", "묶기", 3, 25, 14, "[봉인 수녀] 12칸 앞 적을 성의로 묶어 끌어오고 2.5초 경직 (패링 불가)"),
            new JobSkills.Skill("이단 탐지", "탐지", 3, 20, 25, "[봉인 수녀] 48칸 안 흡혈 계열 · 언데드를 10초 동안 빛나게 + 8칸 아군 체력 4"),
    };
    static final String EQV_COMMON = "pr2";
    /** 기술별 필요한 스타일 (null = 공통) */
    private static final Style[] SKILL_STYLE = {null, null, null, null, null, null, Style.KEYS, Style.KEYS, Style.SEAL, Style.SEAL};

    static final Hit KEY = new Hit(2f, Hit.Kind.HIT, 12, 0.2, 0, 6, false, false), KEY_HOLY = new Hit(4.5f, Hit.Kind.HIT, 16, 0.3, 0, 10, false, false);
    static final Hit PALM = new Hit(2.5f, Hit.Kind.HIT, 18, 0.15, 0, 22, false, false);
    static final Hit STAKE = new Hit(3.5f, Hit.Kind.HIT, 30, 0.1, 0, 30, false, false), STAKE_HOLY = new Hit(6.5f, Hit.Kind.HIT, 34, 0.1, 0, 35, false, false);
    static final Hit WATER = new Hit(0.5f, Hit.Kind.HIT, 8, 0.1, 0, 4, false, false), WATER_HOLY = new Hit(4f, Hit.Kind.HIT, 14, 0.3, 0, 8, false, false);
    static final Hit FLURRY = new Hit(1.2f, Hit.Kind.HIT, 14, 0.04, 0, 8, false, false), FLURRY_END = new Hit(3f, Hit.Kind.KNOCK, 14, 1.2, 0.35, 25, false, false);
    static final Hit KNEE = new Hit(2.5f, Hit.Kind.AIR, 24, 0.05, 0.85, 25, false, false);
    static final Hit BIND = new Hit(1f, Hit.Kind.HIT, 50, 0, 0, 0, false, false).noParry();
    static final Hit CHANT_END = new Hit(9f, Hit.Kind.KNOCK, 20, 1.2, 0.5, 30, false, false).noParry();
    static final Hit ULT = new Hit(10f, Hit.Kind.KNOCK, 30, 1.0, 0.9, 50, true, false).noParry(), ULT_HOLY = new Hit(16f, Hit.Kind.KNOCK, 30, 1.0, 0.9, 50, true, false).noParry();

    private static final JobSkills.Set SET = new JobSkills.Set() {
        @Override public JobSkills.Skill[] skills(ServerPlayerEntity p, PlayerData.Entry e) {
            boolean body = BodyArts.body(e) || BodyArts.fallen(e);
            if (KeyArts.keys(e)) {   // 흑건 사수: 시엘 풍 카드 8장 (각성 중엔 제7성전 7장)
                if (!KeyArts.EQV_KEYS.equals(e.str(P + "eqv"))) { e.str(P + "eqv", KeyArts.EQV_KEYS); e.str(P + "equip", ""); Jobs.dirty(p); }
                return KeyArts.list(p, e);
            }
            if (ExecArts.exec(e)) {   // 의체 집행자: 카드 8장 (각성 중엔 4장이 바뀜)
                if (!ExecArts.EQV.equals(e.str(P + "eqv"))) { e.str(P + "eqv", ExecArts.EQV); e.str(P + "equip", ""); Jobs.dirty(p); }
                return ExecArts.list(p);
            }
            String want = body ? BodyArts.eqv(e) : EQV_COMMON;   // 체술 ↔ 타락 ↔ 공통: 기술 풀이 바뀌면 장착을 처음 상태로
            if (!want.equals(e.str(P + "eqv"))) { e.str(P + "eqv", want); e.str(P + "equip", ""); Jobs.dirty(p); }
            return body ? BodyArts.list(p, e) : SKILLS;   // 기둥 속 사내처럼: 각성 중엔 카드 7장이 통째로 바뀜
        }

        @Override public boolean intercept(ServerPlayerEntity p, PlayerData.Entry e, int skill) {
            if (BodyArts.bodyChanting(p)) { if (skill == 5) BodyArts.releaseChant(p); return true; }   // 체술 영창 중: 같은 칸 = 키리에, 다른 기술은 막음
            return false;
        }
        @Override public String blocked(ServerPlayerEntity p, PlayerData.Entry e, int skill) {
            if (BodyArts.fallen(e)) return null;
            if (KeyArts.keys(e)) return skill == 7 && !Awaken.active(p) ? chantBlocked(e) : null;
            if (ExecArts.exec(e)) return null;
            if (BodyArts.body(e)) {
                if (skill == 7 && !BodyArts.fist(p) && !jingak(e)) return "진각 붕권 — 얻는 조건: 보스 처치 2 · 퇴마 1000 (지금 보스 " + (int) e.num(P + "boss") + " · 퇴마 " + (int) e.num(P + "exo") + ")";
                return skill == 5 && !BodyArts.fist(p) && p.isOnGround() && !Combat.inM1Chain(p) ? chantBlocked(e) : null;
            }   // 체술: 땅에서 쓰는 세례영창만 신앙심 필요 (파생 정화의 손바닥은 아님)
            if (skill == 1) { String why = chantBlocked(e); if (why != null) return why; }
            Style need = skill < SKILL_STYLE.length ? SKILL_STYLE[skill] : null;
            if (need == null) return null;
            Style st = Style.of(e);
            if (st == null) return "대행자 스타일을 먼저 고르세요 (/bbc style)";
            return st == need ? null : need.name + " 기술입니다";
        }

        @Override public boolean use(ServerPlayerEntity p, PlayerData.Entry e, int skill) {
            ServerWorld w = p.getServerWorld();
            Vec3d look = Combat.horizontal(p.getRotationVec(1f));
            if (BodyArts.body(e) || BodyArts.fallen(e)) return BodyArts.use(p, e, skill);
            if (KeyArts.keys(e)) return KeyArts.use(p, e, skill);
            if (ExecArts.exec(e)) return ExecArts.use(p, e, skill);
            if (skill >= 6) skill += 2;   // 공통 목록 6~9 → 예전 번호 8~11
            switch (skill) {
                case 0 -> { Motion.play(p, "pr_throw"); hkeys(p, 5, 3, false, 0); Tasks.later(5, () -> throwKeys(p, 3, 0.16, 10)); }
                case 1 -> { if (CHANT.containsKey(p.getUuid())) return false; chant(p); }
                case 2 -> sanctuary(p);
                case 3 -> {
                    Motion.play(p, "pr_1");
                    for (var ef : new ArrayList<>(p.getStatusEffects())) if (!ef.getEffectType().value().isBeneficial()) p.removeStatusEffect(ef.getEffectType());
                    Combat.move(p, new Vec3d(look.x * 0.55, 0.05, look.z * 0.55));
                    Tasks.later(3, () -> { for (LivingEntity t : Combat.targets(p, 2.8, 50, 2)) Combat.hit(p, t, PALM); });
                    WorldFx.glint(w, p.getPos().add(0, 1.1, 0).add(look.multiply(1.2)), 0.8, 0xFFF4C8);
                }
                case 4 -> {
                    Motion.play(p, "pr_stake");
                    Combat.move(p, new Vec3d(look.x * 0.9, 0.05, look.z * 0.9));
                    Tasks.later(4, () -> {
                        for (LivingEntity t : Combat.targets(p, 3.0, 40, 1)) {
                            boolean h = unholy(t);
                            Combat.hit(p, t, h ? STAKE_HOLY : STAKE);
                            if (h) { deny(t, 100); WorldFx.ring(w, t.getPos().add(0, 1, 0), new Vec3d(0, 1, 0), 0.3, 0.8, 0.1, 100, 0xFFE9A0); }
                        }
                        WorldFx.beam(w, p.getEyePos().add(0, -0.3, 0), p.getEyePos().add(0, -0.3, 0).add(look.multiply(2.6)), 0.08, 6, 0x1A1A22);
                    });
                }
                case 5 -> {
                    Motion.play(p, "pr_water");
                    p.extinguish();
                    for (int k = 0; k < 2; k++) Tasks.later(4 + k * 5, () -> {
                        for (LivingEntity t : Combat.targets(p, 5, 50, 6)) {
                            boolean h = unholy(t);
                            Combat.hit(p, t, h ? WATER_HOLY : WATER);
                            if (h) t.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 60, 0));
                        }
                        WorldFx.puff(w, p.getPos().add(0, 1.2, 0).add(Combat.horizontal(p.getRotationVec(1f)).multiply(2)), 1.6, 12, 0xBFE8FF);
                    });
                    w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_GENERIC_SPLASH, SoundCategory.PLAYERS, 1f, 1.2f);
                }
                case 8 -> {   // 흑건 난사
                    Motion.play(p, "pr_volley");
                    hkeys(p, 15, 3, false, 2);
                    PriestSounds.voiceMaybe(p, "keys", 0.5f);
                    for (int k = 0; k < 6; k++) { final int kk = k; Tasks.later(2 + k * 2 + (k >= 2 ? 1 : 0) + (k >= 4 ? 1 : 0), () -> throwKeys(p, 1, 0, 11, (kk % 2 == 0 ? -1 : 1) * 0.12 * (1 + kk / 2))); }
                }
                case 9 -> {   // 벽 튀기
                    Motion.play(p, "air_up");
                    hkeys(p, 9, 3, false, 2);
                    Combat.move(p, new Vec3d(-look.x * 0.7, 0.85, -look.z * 0.7));
                    Tasks.later(8, () -> {
                        LivingEntity best = null; double bd = 14 * 14;
                        for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(14), x -> x != p && x.isAlive() && bbc.job.alchemy.Targets.canHit(p, x))) {
                            double d = t.squaredDistanceTo(p); if (d < bd) { bd = d; best = t; } }
                        Motion.play(p, "pr_throw");
                        if (best == null) return;
                        Vec3d o = p.getEyePos(), to = best.getPos().add(0, best.getHeight() * 0.5, 0);
                        for (int k = 0; k < 3; k++) { Vec3d j = to.add((k - 1) * 0.35, (k - 1) * 0.2, (k - 1) * 0.25), d = j.subtract(o).normalize();
                            WorldFx.send(w, o, "keys:" + BodyArts.v(o) + "," + BodyArts.n(d.x) + "," + BodyArts.n(d.y) + "," + BodyArts.n(d.z) + ",1,0," + BodyArts.n(o.distanceTo(j)) + ",3," + best.getId()); }
                        Combat.hit(p, best, unholy(best) ? KEY_HOLY : KEY);
                        final LivingEntity tt = best;
                        Tasks.later(2, () -> { if (tt.isAlive()) Combat.hit(p, tt, KEY); });
                        w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_ARROW_SHOOT, SoundCategory.PLAYERS, 1f, 1.5f);
                    });
                }
                case 10 -> {   // 붉은 성의 묶기
                    Motion.play(p, "pr_bind");
                    Tasks.later(4, () -> {
                        LivingEntity t = aimed(p, 12);
                        Vec3d o = p.getPos().add(0, 1.2, 0);
                        if (t == null) { WorldFx.beam(w, o, o.add(p.getRotationVec(1f).multiply(12)), 0.18, 8, 0xB0202A); return; }
                        WorldFx.beam(w, o, t.getPos().add(0, 1, 0), 0.18, 14, 0xB0202A);
                        Combat.hit(p, t, BIND);
                        Vec3d pull = p.getPos().add(look.multiply(1.6)).subtract(t.getPos());
                        Combat.move(t, pull.multiply(0.3).add(0, 0.2, 0));
                        WorldFx.ring(w, t.getPos().add(0, 1, 0), new Vec3d(0, 1, 0), 0.5, 0.9, 0.12, 50, 0xB0202A);
                    });
                    w.playSound(null, p.getBlockPos(), SoundEvents.ITEM_ARMOR_EQUIP_LEATHER.value(), SoundCategory.PLAYERS, 1.2f, 0.6f);
                }
                case 11 -> {   // 이단 탐지
                    Motion.play(p, "pr_chant");
                    int n = 0;
                    for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(48), x -> x != p && x.isAlive())) {
                        if (unholy(t)) { t.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 200, 0, false, false)); n++; }
                        else if (t instanceof ServerPlayerEntity ally && t.squaredDistanceTo(p) < 64 && !bbc.job.alchemy.Targets.canHit(p, ally)) ally.heal(4);
                    }
                    p.heal(4);
                    WorldFx.wave(w, p.getPos().add(0, 0.1, 0), 0.5, 20, 24, 0xB0202A);
                    JobSkills.bar(p, "이단 " + n + "명 발견", Formatting.RED);
                    w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_BELL_RESONATE, SoundCategory.PLAYERS, 1.2f, 0.8f);
                }
                default -> { return false; }
            }
            return true;
        }
    };
    @Override public JobSkills.Set skills() { return SET; }

    // ═════════ 흑건 ═════════
    static void throwKeys(ServerPlayerEntity p, int n, double spread, double range) { throwKeys(p, n, spread, range, 0); }
    static void throwKeys(ServerPlayerEntity p, int n, double spread, double range, double offset) {
        ServerWorld w = p.getServerWorld();
        Vec3d fw = p.getRotationVec(1f), o = p.getEyePos().add(0, -0.2, 0);
        java.util.Set<Integer> got = new java.util.HashSet<>();
        for (int k = 0; k < n; k++) {
            double a = offset + (k - (n - 1) / 2.0) * spread, c = Math.cos(a), s = Math.sin(a);
            Vec3d d = new Vec3d(fw.x * c - fw.z * s, fw.y, fw.x * s + fw.z * c).normalize();
            LivingEntity hit = null; double best = range + 1;
            for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, new Box(o, o.add(d.multiply(range))).expand(1), x -> x != p && x.isAlive() && bbc.job.alchemy.Targets.canHit(p, x))) {
                Vec3d cc = t.getPos().add(0, t.getHeight() / 2, 0), rel = cc.subtract(o);
                double tt = rel.dotProduct(d);
                if (tt < 0 || tt > range || cc.distanceTo(o.add(d.multiply(tt))) > 0.6 + t.getWidth() / 2) continue;
                if (tt < best) { best = tt; hit = t; }
            }
            Vec3d end = hit != null ? o.add(d.multiply(best)) : o.add(d.multiply(range));
            WorldFx.send(w, o, "keys:" + BodyArts.v(o) + "," + BodyArts.n(d.x) + "," + BodyArts.n(d.y) + "," + BodyArts.n(d.z) + ",1,0," + BodyArts.n(o.distanceTo(end)) + ",4," + (hit != null ? hit.getId() : -1));
            if (hit != null && got.add(hit.getId())) {
                boolean h = unholy(hit);
                Combat.hit(p, hit, h ? KEY_HOLY : KEY);
                if (h) WorldFx.glint(w, end, 0.7, 0xFFE9A0);
            }
        }
        PriestSounds.se(p, PriestSounds.KEY, 0.9f, 1f);
        WorldFx.ring(w, p.getPos().add(0, 1.0, 0), new Vec3d(0, 1, 0), 0.3, 1.3, 0.08, 6, 0xE8ECF4);
    }

    /** 손가락 사이에 낀 흑건 보이기 (틱 동안 · 손 0 오른 1 왼 2 양손) — 놓는 순간 날아가는 흑건으로 이어짐 */
    static void hkeys(ServerPlayerEntity p, int ticks, int n, boolean dark, int hand) { Motion.play(p, "#hkeys:" + ticks + "," + n + "," + (dark ? 1 : 0) + "," + hand); }

    static LivingEntity aimed(ServerPlayerEntity p, double range) {
        Vec3d o = p.getEyePos(), d = p.getRotationVec(1f);
        LivingEntity best = null; double bt = range + 1;
        for (LivingEntity t : p.getServerWorld().getEntitiesByClass(LivingEntity.class, new Box(o, o.add(d.multiply(range))).expand(1.2), x -> x != p && x.isAlive() && bbc.job.alchemy.Targets.canHit(p, x))) {
            Vec3d c = t.getPos().add(0, t.getHeight() / 2, 0), rel = c.subtract(o);
            double tt = rel.dotProduct(d);
            if (tt < 0 || tt > range || c.distanceTo(o.add(d.multiply(tt))) > 1.2) continue;
            if (tt < bt) { bt = tt; best = t; }
        }
        return best;
    }

    // ═════════ 부활 부정 (말뚝) ═════════
    private static final Map<UUID, Long> DENY = new HashMap<>();
    static void deny(LivingEntity t, int ticks) { DENY.put(t.getUuid(), Combat.now() + ticks); }
    /** 회복 막힘 (LivingEntity.heal 믹스인에서) */
    public static boolean denied(LivingEntity t) { Long u = DENY.get(t.getUuid()); return u != null && Combat.now() < u; }

    // ═════════ 세례영창 ═════════
    private static final Map<UUID, Integer> CHANT = new HashMap<>();
    static void chant(ServerPlayerEntity p) {
        UUID id = p.getUuid();
        ServerWorld w = p.getServerWorld();
        Style st = chantStyle(p);
        if (Awaken.active(p)) { CHANT.put(id, 10); Motion.play(p, endMotion(st)); chantEnd(p, true); return; }   // 성령 강림: 즉시 10
        CHANT.put(id, 0);
        // 스타일마다 다른 자세: 신부 = 두 손을 모음 · 흑건 사수 = 흑건을 X 자로 엇갈려 듦 · 봉인 수녀 = 한 손을 하늘로 (성의)
        Motion.play(p, st == Style.KEYS ? "pr_chant_keys" : st == Style.SEAL ? "pr_chant_seal" : "pr_chant");
        if (st == Style.KEYS) hkeys(p, 130, 3, false, 2);
        PriestSounds.voice(p, "chant1");   // 영창 대사 (카운트 대신): 첫 구절 → 3에서 둘째 구절 → 10에서 마지막 구절과 함께 정화
        float hp0 = p.getHealth();
        for (int k = 1; k <= 10; k++) {
            final int count = k;
            Tasks.later(k * 12, () -> {
                if (!CHANT.containsKey(id)) return;
                bbc.combat.Fighter f = Combat.peek(p);
                if (!p.isAlive() || (f != null && f.stunned())) { CHANT.remove(id); JobSkills.bar(p, "영창이 끊겼다", Formatting.RED); Motion.play(p, "stance"); PriestSounds.quiet(p); return; }
                CHANT.put(id, count);
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 16, 2, false, false));
                JobSkills.bar(p, "✝ 세례영창 " + count + " / 10", Formatting.YELLOW);
                if (count == 3) PriestSounds.voice(p, "chant2");
                w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), SoundCategory.PLAYERS, 0.6f, 0.6f + count * 0.08f);
                WorldFx.circle(w, p.getPos().add(0, 0.05, 0), 1 + count * 0.7, 12, st == Style.SEAL ? 0xC0202A : st == Style.KEYS ? 0xE8ECF4 : 0xFFE9A0, 1);
                Hit tick = new Hit(0.4f * count, Hit.Kind.HIT, 6, 0, 0, 0, false, false).noParry();
                for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(8), x -> x != p && x.isAlive() && unholy(x) && bbc.job.alchemy.Targets.canHit(p, x))) {
                    Combat.hit(p, t, tick);
                    t.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 16, 1, false, true));
                }
                if (count == 10) { Motion.play(p, endMotion(st)); chantEnd(p, false); }
            });
        }
    }

    static boolean chanting(ServerPlayerEntity p) { return CHANT.containsKey(p.getUuid()) || BodyArts.bodyChanting(p); }
    /** 즉시 10카운트 (체술 각성 · 즉결) */
    static void chantNow(ServerPlayerEntity p) { CHANT.put(p.getUuid(), 10); Motion.play(p, endMotion(chantStyle(p))); chantEnd(p, true); }
    private static Style chantStyle(ServerPlayerEntity p) { PlayerData.Entry e = Jobs.entry(p); return rank(e) >= 3 ? Style.of(e) : null; }
    private static String endMotion(Style st) { return st == Style.KEYS ? "pr_chant_keys_end" : st == Style.SEAL ? "pr_chant_seal_end" : "pr_amen"; }

    private static void chantEnd(ServerPlayerEntity p, boolean instant) {
        CHANT.remove(p.getUuid());
        ServerWorld w = p.getServerWorld();
        for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(8), x -> x != p && x.isAlive() && unholy(x) && bbc.job.alchemy.Targets.canHit(p, x))) {
            Combat.hit(p, t, CHANT_END);
            t.setOnFireFor(3);
            WorldFx.beam(w, t.getPos(), t.getPos().add(0, 6, 0), 0.5, 14, 0xFFF4C8);
        }
        Style st = chantStyle(p);
        if (st == Style.KEYS) {   // 흑건 사수: 두 팔을 펼쳐 사방으로 흑건 여덟
            Tasks.later(3, () -> { for (int k = 0; k < 8; k++) { double a = k * Math.PI / 4; BodyArts.throwKeys(p, new Vec3d(Math.cos(a), 0, Math.sin(a)), 1, 0, 10, false); } });
        } else if (st == Style.SEAL) {   // 봉인 수녀: 내리쳐 흡혈 계열 · 언데드를 붉은 성의로 묶음
            for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(8), x -> x != p && x.isAlive() && unholy(x) && bbc.job.alchemy.Targets.canHit(p, x))) {
                Combat.hit(p, t, BIND);
                WorldFx.beam(w, p.getPos().add(0, 1.2, 0), t.getPos().add(0, 1, 0), 0.16, 14, 0xB0202A);
                WorldFx.ring(w, t.getPos().add(0, 1, 0), new Vec3d(0, 1, 0), 0.5, 0.9, 0.12, 50, 0xB0202A);
            }
            WorldFx.wave(w, p.getPos().add(0, 0.1, 0), 0.5, 8, 16, 0xB0202A);
        }
        WorldFx.halo(w, p.getPos().add(0, 0.1, 0), 8, 24);
        WorldFx.flash(w, p.getEyePos(), 2);
        PriestSounds.voice(p, instant ? "chant_now" : "chant_end");
        w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_BELL_USE, SoundCategory.PLAYERS, 1.4f, 0.7f);
        PlayerData.Entry e = Jobs.entry(p);
        e.addNum(P + "chants", 1);
        addFaith(p, e, 2);
        checkRank(p, e);
        Jobs.dirty(p);
    }

    // ═════════ 성역 결계 ═════════
    private record Zone(UUID owner, ServerWorld w, Vec3d c, long until) {}
    private static final List<Zone> ZONES = new ArrayList<>();
    static void sanctuary(ServerPlayerEntity p) {
        Motion.play(p, "pr_sanct");
        addFaith(p, Jobs.entry(p), 0.5);
        ServerWorld w = p.getServerWorld();
        Vec3d c = p.getPos();
        Tasks.later(5, () -> {
            ZONES.add(new Zone(p.getUuid(), w, c, Combat.now() + 160));
            WorldFx.circle(w, c.add(0, 0.05, 0), 6, 160, 0xFFE9A0, 0);
            WorldFx.halo(w, c.add(0, 0.1, 0), 6, 30);
            w.playSound(null, net.minecraft.util.math.BlockPos.ofFloored(c), SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 1f, 1.4f);
        });
    }

    private static void tick(MinecraftServer s) {
        if (Combat.now() % 10 != 0) return;
        if (Combat.now() % 20 == 0) for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList()) {   // 흑건 사수: 싸움 자세면 늘 양손에 흑건
            PlayerData.Entry e = Jobs.entry(p);
            if (KeyArts.keys(e) && bbc.combat.Awaken.active(p)) { if (!KeyArts.hidden(p)) Motion.play(p, "#scripture:hold"); }
            else if (ExecArts.exec(e) && bbc.combat.Awaken.active(p)) { if (!ExecArts.hidden(p)) Motion.play(p, "#prosth:hold"); }   // 의체 집행자 각성: 금속 의수   // 흑건 사수 각성: 제7성전
            else if (is(e) && rank(e) >= 3 && Style.of(e) == Style.KEYS && bbc.combat.CombatMode.active(p) && !e.flag(P + "fallen")) Motion.play(p, "#hkeys:hold");
            if (is(e) && !e.flag(P + "faithInit")) {   // 신앙심이 생기기 전에 서약한 사람: 퇴마 실적만큼 채워 줌
                e.flag(P + "faithInit", true);
                e.num(P + "faith", Math.min(80, FAITH_START + e.num(P + "exo") / 10));
                Jobs.dirty(p);
            }
            if (is(e) && !e.flag(P + "fallen") && faith(e) < 60 && Combat.now() % 12000 == 0) addFaith(p, e, 1);   // 교회에 몸담은 시간
        }
        for (Iterator<Zone> it = ZONES.iterator(); it.hasNext(); ) {
            Zone z = it.next();
            ServerPlayerEntity owner = s.getPlayerManager().getPlayer(z.owner);
            if (owner == null || Combat.now() > z.until) { it.remove(); continue; }
            for (LivingEntity t : z.w.getEntitiesByClass(LivingEntity.class, new Box(z.c, z.c).expand(6, 3, 6), x -> x.isAlive() && x.squaredDistanceTo(z.c) < 36)) {
                if (t == owner || (t instanceof ServerPlayerEntity ally && !unholy(ally) && !bbc.job.alchemy.Targets.canHit(owner, ally))) {
                    t.heal(0.5f);
                    if (t instanceof ServerPlayerEntity ap) bbc.item.Bonus.buff(ap, bbc.item.Bonus.Key.TAKEN, 0.2, 20);
                } else if (unholy(t)) {
                    t.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 20, 1, false, true));
                    t.damage(owner.getDamageSources().indirectMagic(owner, owner), 1.5f);
                }
            }
        }
    }

    // ═════════ 각성 · 각성기 ═════════
    @Override public boolean quietAwaken(ServerPlayerEntity p, PlayerData.Entry e) { return BodyArts.fallen(e) || BodyArts.body(e) && BodyArts.mud(e) || KeyArts.keys(e) || ExecArts.exec(e); }   // '주먹뿐' 은 컷신 소리만
    @Override public double awakenGain(ServerPlayerEntity p) { PlayerData.Entry e = Jobs.entry(p); return BodyArts.body(e) && !BodyArts.fallen(e) && BodyArts.mud(e) ? 0.6 : 1; }   // 진흙 각성은 게이지가 60% 빠르기로
    @Override public String noAwaken(ServerPlayerEntity p) {   // '주먹뿐' 은 마주 설 상대가 있어야
        PlayerData.Entry e = Jobs.entry(p);
        if (!BodyArts.body(e) || BodyArts.fallen(e) || !BodyArts.mud(e)) return null;
        return BodyArts.awakeTarget(p) == null ? "주먹뿐 — 마주 설 상대가 없습니다 (바라보는 적 12칸 · 가까운 적 10칸)" : null;
    }
    @Override public void onAwaken(ServerPlayerEntity p, PlayerData.Entry e) {
        if (BodyArts.body(e)) { BodyArts.awaken(p, e); return; }
        if (KeyArts.keys(e)) { KeyArts.awaken(p); return; }
        if (ExecArts.exec(e)) { ExecArts.awaken(p); return; }
        PriestSounds.voice(p, "awaken");
        Motion.play(p, "pr_awaken");
        ServerWorld w = p.getServerWorld();
        WorldFx.beam(w, p.getPos(), p.getPos().add(0, 18, 0), 1.2, 30, 0xFFF4C8);
        WorldFx.halo(w, p.getPos().add(0, 0.1, 0), 5, 40);
        w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_BELL_USE, SoundCategory.PLAYERS, 1.6f, 0.5f);
        JobSkills.bar(p, "✝ 성령 강림 — 세례영창 즉시 · 피해 ×1.2", Formatting.YELLOW);
    }

    @Override public boolean ultimate(ServerPlayerEntity p, PlayerData.Entry e) {
        if (BodyArts.fallen(e)) return BodyArts.heartUlt(p);
        if (BodyArts.fist(p)) return BodyArts.fistFinal(p);
        if (BodyArts.body(e)) return BodyArts.bodyUlt(p);
        if (KeyArts.keys(e)) return KeyArts.ult(p);
        if (ExecArts.exec(e)) return ExecArts.verdict(p);   // 각성기: 처단 선고 (긴 장면이라 기술 칸 대신)
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "pr_ult");
        Combat.invuln(p, 16);
        Vec3d c = p.getPos().add(Combat.horizontal(p.getRotationVec(1f)).multiply(3));
        WorldFx.warn(w, 0, c, Combat.horizontal(p.getRotationVec(1f)), 7, 0, 14);
        Tasks.later(14, () -> {
            for (int k = 0; k < 5; k++) { double a = k * Math.PI * 2 / 5; WorldFx.beam(w, c.add(Math.cos(a) * 3.5, 0, Math.sin(a) * 3.5), c.add(Math.cos(a) * 3.5, 24, Math.sin(a) * 3.5), 0.6, 20, 0xFFE9A0); }
            WorldFx.beam(w, c, c.add(0, 30, 0), 2.4, 26, 0xFFF8E0);
            WorldFx.flash(w, c.add(0, 1, 0), 5);
            WorldFx.wave(w, c.add(0, 0.1, 0), 0.5, 9, 16, 0xFFE9A0);
            for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, new Box(c, c).expand(7, 4, 7), x -> x != p && x.isAlive() && x.squaredDistanceTo(c) < 49 && bbc.job.alchemy.Targets.canHit(p, x)))
                Combat.hit(p, t, unholy(t) ? ULT_HOLY : ULT);
            w.playSound(null, net.minecraft.util.math.BlockPos.ofFloored(c), SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.PLAYERS, 1.2f, 1.4f);
            w.playSound(null, net.minecraft.util.math.BlockPos.ofFloored(c), SoundEvents.BLOCK_BELL_USE, SoundCategory.PLAYERS, 2f, 0.5f);
        });
        return true;
    }

    // ═════════ 승급 ═════════
    static void checkRank(ServerPlayerEntity p, PlayerData.Entry e) {
        int r = rank(e);
        double exo = e.num(P + "exo");
        if (r == 1 && exo >= TO_PRIEST_EXO && e.num(P + "chants") >= TO_PRIEST_CHANT) {
            promote(p, e, 2, "신부로 서품되었다 — 말뚝 박기 · 성수");
            p.sendMessage(Text.literal("  대행자가 되려면: 퇴마 " + TO_AGENT_EXO + " · 신앙심 " + FAITH_AGENT + " · 성장 " + TO_AGENT_POWER + " · 흡혈 계열 사냥이나 보스 처치 1").formatted(Formatting.GRAY), false);
        }
        else if (r == 2 && exo >= TO_AGENT_EXO && faith(e) >= FAITH_AGENT && bbc.grow.Growth.power(e) >= TO_AGENT_POWER && (e.num(P + "hunt") >= 1 || e.num(P + "boss") >= 1)) {
            promote(p, e, 3, "대행자가 되었다 — 스타일을 고르세요");
            StyleMenu.open(p);
        } else if (r == 3 && exo >= TO_BURIAL_EXO && e.num(P + "boss") >= TO_BURIAL_BOSS && burialSeat(p)) promote(p, e, 4, "매장기관의 자리에 올랐다");
    }

    private static void promote(ServerPlayerEntity p, PlayerData.Entry e, int r, String msg) {
        e.num(P + "rank", r);
        Jobs.dirty(p);
        p.sendMessage(Text.literal("✝ " + msg).formatted(Formatting.GOLD, Formatting.BOLD), false);
        p.getServerWorld().playSound(null, p.getBlockPos(), SoundEvents.BLOCK_BELL_USE, SoundCategory.PLAYERS, 1.2f, 1.0f);
    }

    /** 매장기관 자리 (서버 2개): 비어 있으면 앉힘 */
    static boolean burialSeat(ServerPlayerEntity p) {
        PlayerData data = PlayerData.get(p.getServer());
        List<String> keep = new ArrayList<>();
        for (String s : data.global.getString("priest.burial").split(",")) {
            if (s.isEmpty()) continue;
            try { if (rank(data.of(UUID.fromString(s))) >= 4) keep.add(s); } catch (IllegalArgumentException ignored) { }
        }
        if (keep.contains(p.getUuidAsString())) return true;
        if (keep.size() >= BURIAL_SEATS) return false;
        keep.add(p.getUuidAsString());
        data.global.putString("priest.burial", String.join(",", keep));
        return true;
    }

    // ═════════ 입문 (서약서) ═════════
    /** 서약서 우클릭. 썼으면 true */
    public static boolean oath(ServerPlayerEntity p) {
        PlayerData.Entry e = Jobs.entry(p);
        if (is(e)) { JobSkills.bar(p, "이미 성당교회의 사람입니다", Formatting.GRAY); return false; }
        if (bbc.job.vampire.VampireJob.is(e) || "apostle".equals(e.job)) { JobSkills.bar(p, "흡혈 계열은 서약할 수 없다 — 서약서가 검게 그을린다", Formatting.RED); return false; }
        if (!e.job.isEmpty() && !p.isSneaking()) {
            JobSkills.bar(p, "지금 직업(" + Jobs.type(e).name() + ")을 버리고 서약합니다 — 웅크린 채 다시 우클릭", Formatting.YELLOW);
            return false;
        }
        bbc.combat.CombatMode.set(p, false);
        Jobs.set(p, INSTANCE);
        p.sendMessage(Text.literal("✝ 성당교회에 서약했다 — 수사").formatted(Formatting.GOLD, Formatting.BOLD), false);
        p.sendMessage(Text.literal("  신부가 되려면: 퇴마(언데드 · 흡혈 계열 처치) " + TO_PRIEST_EXO + " · 세례영창 완주 " + TO_PRIEST_CHANT + "번").formatted(Formatting.GRAY), false);
        p.sendMessage(Text.literal("  신앙심 " + FAITH_START + "에서 시작 — 세례영창은 " + FAITH_CHANT + " 이상, 대행자 서품은 " + FAITH_AGENT + " 이상. 퇴마 · 영창으로 오르고, 사람을 해치면 크게 떨어짐").formatted(Formatting.GRAY), false);
        p.getServerWorld().playSound(null, p.getBlockPos(), SoundEvents.BLOCK_BELL_USE, SoundCategory.PLAYERS, 1.2f, 1.2f);
        return true;
    }

    public static void register() {
        Jobs.register(INSTANCE);
        ServerTickEvents.END_SERVER_TICK.register(PriestJob::tick);
        ServerTickEvents.END_SERVER_TICK.register(BodyArts::tick);
        PriestSounds.init();
        ServerLivingEntityEvents.ALLOW_DEATH.register((ent, src, amount) -> !(ent instanceof ServerPlayerEntity sp && (BodyArts.guts(sp) || BodyArts.fistHold(sp, src))));   // 타락 '죽지 않는 자'
        ServerLivingEntityEvents.AFTER_DEATH.register((dead, src) -> {
            boolean fistGone = dead instanceof ServerPlayerEntity dp0 && BodyArts.fistAny(dp0);   // 주먹뿐 끝 컷신으로 쓰러짐: 장면 소리에 다른 목소리를 섞지 않음
            if (dead instanceof ServerPlayerEntity dp) BodyArts.fistQuit(dp);
            if (!fistGone && dead instanceof ServerPlayerEntity dp && is(Jobs.entry(dp))) PriestSounds.voice(dp, BodyArts.fallen(Jobs.entry(dp)) ? "f_death" : "death");
            if (!(src.getAttacker() instanceof ServerPlayerEntity p)) return;
            PlayerData.Entry e = Jobs.entry(p);
            if (!is(e)) return;
            boolean boss = dead.getCommandTags().contains("bbc_pillar_boss") || Awaken.isBoss(dead);
            if (unholy(dead)) { e.addNum(P + "exo", dead instanceof ServerPlayerEntity ? 10 : 1); addFaith(p, e, dead instanceof ServerPlayerEntity ? 5 : 1); }
            else if (dead instanceof ServerPlayerEntity) addFaith(p, e, -10);
            else if (dead instanceof net.minecraft.entity.passive.MerchantEntity) addFaith(p, e, -6);
            else if (dead instanceof net.minecraft.entity.passive.IronGolemEntity) addFaith(p, e, -3);
            if (dead instanceof ServerPlayerEntity && unholy(dead)) e.addNum(P + "hunt", 1);
            if (boss) { e.addNum(P + "boss", 1); addFaith(p, e, 5); }
            BodyArts.onKill(p, e, dead);
            if (dead instanceof ServerPlayerEntity && !BodyArts.fallen(e)) PriestSounds.voiceMaybe(p, "kill", 0.7f);
            checkRank(p, e);
            Jobs.dirty(p);
        });
    }
}
