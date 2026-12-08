package bbc.job.priest;

import bbc.combat.Awaken;
import bbc.combat.Combat;
import bbc.combat.Hit;
import bbc.combat.Motion;
import bbc.combat.WorldFx;
import bbc.core.PlayerData;
import bbc.core.Tasks;
import bbc.job.JobSkills;
import bbc.job.Jobs;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.MerchantEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * 체술 대행자 · 타락 (참고 영상: 2D 도트 격투의 손바닥 위주 체술 + 타락한 모습의 검은 진흙 기술).
 * 기둥 속 사내처럼: 기술 카드 7장, 각성하면 7장이 통째로 바뀌고, 같은 칸이라도 '평타 중' · '공중'에서 쓰면 다른 기술이 나감.
 * 2D → 3D 원칙: 화면 전체 연출(암전 · 붉게 물듦 · 컷인)은 근처 사람 화면에만, 타격은 맞은 자리에 카메라를 향한 판,
 * 바위 · 기둥 · 가시 · 진흙 팔처럼 땅에 붙는 것은 진짜 3D.
 * 타락(숨은 진화): 체술 대행자가 사람 · 마을 사람을 해쳐 타락도 100 → '검게 물든 성배' → 변신 (매장기관과 따로)
 */
public final class BodyArts {
    private BodyArts() {}

    static final String P = PriestJob.P;
    public static final int TAINT_NEED = 100;
    /** 장착 판 (목록이 바뀌면 장착을 처음 상태로) */
    static final String EQV_BODY = "prb3", EQV_FALL = "prf3";

    public static boolean fallen(PlayerData.Entry e) { return PriestJob.is(e) && e.flag(P + "fallen"); }
    public static boolean body(PlayerData.Entry e) { return PriestJob.is(e) && PriestJob.rank(e) >= 3 && PriestJob.Style.of(e) == PriestJob.Style.BODY; }

    // ═════════ 기술 카드 ═════════
    static final JobSkills.Skill[] B_LIST = {
            new JobSkills.Skill("흑건 투척", "흑건", 3, 12, 4, "흑건 셋을 돌며 뿌림 · 평타 중: 한 자루를 손목으로 튕김 · 공중: 아래로 비스듬히 셋"),
            new JobSkills.Skill("섬광 장타", "섬광", 3, 25, 9, "주변이 어두워지며 낮게 미끄러져 돌진 → 쌍장 · 평타 중: 짧게 파고드는 장타 · 공중: 손바닥을 아래로 내리꽂음"),
            new JobSkills.Skill("흑건 올려베기", "올려", 3, 20, 7, "쪼그렸다 솟구치며 걷어 올림 (같이 뜸) · 평타 중: 바로 올려벰 · 공중: 몸을 돌려 둘레를 벰"),
            new JobSkills.Skill("메치기", "메치기", 3, 30, 12, "붙잡아 어깨 너머로 내리꽂음 — 바위 · 불기둥 (가드 · 패링 무시) · 평타 중: 더 빠르게 · 공중: 붙잡고 같이 떨어져 꽂음"),
            new JobSkills.Skill("나선 장타", "나선", 3, 25, 10, "손바닥을 박아 붉은 나선에 감아 네 번 + 튕겨냄 · 평타 중: 짧게 세 번 · 공중: 나선째 땅에 박음"),
            new JobSkills.Skill("세례영창", "영창", 3, 30, 25, "[신앙심 " + PriestJob.FAITH_CHANT + "↑] 앞 적의 얼굴을 움켜쥐면 하늘에서 빛기둥이 내려옴 — 영창 아홉 구절이 이어질수록 강해짐, 웅크리면 '키리에'로 터뜨림 (흡혈 계열 · 언데드만 아파함) · 평타 중 · 공중: 정화의 손바닥"),
            new JobSkills.Skill("등판 박치기", "박치기", 3, 25, 10, "몸을 돌려 등과 어깨로 들이받음 (가드 깨기 · 멀리 날림) · 평타 중: 짧게 · 공중: 몸으로 내리누름"),
            new JobSkills.Skill("진각 붕권", "붕권", 3, 50, 90, "[얻는 조건: 보스 2 · 퇴마 1000] 진각으로 땅을 밟고 순식간에 파고들어 가슴에 붕권 — 상대가 연기를 끌며 벽까지 날아가 박힘 (컷신 · 무적)"),
            // 타격기 셋 (타락 쪽 기술의 결을 맨주먹으로 — 엇갈린 선 · 낚아채는 채찍 · 축제)
            new JobSkills.Skill("엇갈린 주먹", "엇갈림", 3, 16, 6, "왼 훅 · 오른 훅이 X 자로 엇갈리고 두 주먹을 모아 내리침 (넘어뜨림) · 평타 중: 훅 둘만 빠르게 · 공중: 엇갈려 내리꽂음"),
            new JobSkills.Skill("낚아채기", "낚아챔", 3, 18, 8, "5.5칸 안 앞 적에게 파고들어 멱살을 낚아채 끌어당기고 무릎 → 머리로 받아 날림 · 평타 중: 코앞 적을 끌어와 무릎 · 공중: 아래 적을 잡아 내리꽂음"),
            new JobSkills.Skill("축제의 연타", "연타", 3, 24, 12, "주먹 열하나를 쏟아붓고 두 손바닥으로 4칸 날림 + 6초 동안 주는 피해 +15% · 평타 중: 다섯 대 + 손바닥 · 공중: 같음"),
    };
    static final JobSkills.Skill[] B_AWAKE = {
            new JobSkills.Skill("흑건 폭우", "폭우", 3, 15, 6, "앞 적 둘레에 흑건 여덟 자루가 하늘에서 쏟아짐 · 평타 중: 코앞에 셋 · 공중: 아래로 다섯"),
            new JobSkills.Skill("섬광 연격", "연격", 3, 25, 8, "섬광 장타가 다음 적에게 한 번 더 이어짐 · 평타 중: 짧게 두 번 · 공중: 크게 내리꽂음"),
            new JobSkills.Skill("성흔 승천", "승천", 3, 20, 7, "빛기둥과 함께 높이 걷어 올림 · 평타 중: 바로 · 공중: 두 바퀴 돌며 벰"),
            new JobSkills.Skill("낙뢰 메치기", "낙뢰", 3, 30, 12, "붙잡아 높이 뛰어올랐다 내리꽂음 — 더 큰 바위 · 빛기둥 · 공중: 그대로"),
            new JobSkills.Skill("백열 나선", "백열", 3, 25, 9, "흰 빛 나선에 감아 여섯 번 + 크게 튕겨냄 · 평타 중 · 공중 파생 같음"),
            new JobSkills.Skill("세례영창 · 즉결", "즉결", 3, 25, 18, "[신앙심 " + PriestJob.FAITH_CHANT + "↑] 움켜쥐자마자 빛기둥 → 바로 '키리에' (4구절 위력) · 평타 중 · 공중: 정화의 손바닥"),
            new JobSkills.Skill("성광 붕권", "붕권", 3, 30, 12, "쌍장에서 8칸 충격파가 곧게 뻗음 (가드 깨기) · 평타 중: 4칸 · 공중: 아래로"),
    };
    /** 기본 각성 (진흙 없이): 7장 + 진각 붕권 · 타격기 셋 칸은 그대로 */
    static final JobSkills.Skill[] B_AWAKE_ALL = java.util.stream.Stream.concat(java.util.Arrays.stream(B_AWAKE), java.util.Arrays.stream(B_LIST, 7, B_LIST.length)).toArray(JobSkills.Skill[]::new);
    // 타락 (참고 영상 — 붉은 옷의 사제가 쓰는 기술): 채찍 · 엇갈린 붉은 선 · 붉은 광선 · 낙인 · 흑건 · 붉은 불꽃 고리와 천 장막 · 축제(금빛 고리)/죽지 않는 자(푸른 번개)
    static final JobSkills.Skill[] F_LIST = {
            new JobSkills.Skill("붉은 채찍", "채찍", 4, 22, 7, "검붉은 채찍 두 가닥으로 앞 200°를 휩쓸어 날림 (5.5칸) · 평타 중: 한 가닥으로 앞 적을 낚아채 끌어옴 · 공중: 네 가닥이 돌며 아래를 휩쓺"),
            new JobSkills.Skill("엇갈린 붉은 선", "붉은선", 4, 25, 9, "앞 적 둘레를 가는 붉은 선 넷이 차례로 가로지름 → 0.7초 뒤 끊기며 벰 · 평타 중: 코앞에 X 자 두 줄 · 공중: 아래로 세 줄"),
            new JobSkills.Skill("붉은 광선", "광선", 4, 30, 12, "두 손에 모았다가 16칸 붉은 광선 (여러 번 + 날려보냄) · 평타 중: 7칸 짧게 한 방 · 공중: 아래로 비스듬히"),
            new JobSkills.Skill("붉은 낙인", "낙인", 4, 25, 12, "14칸 안 적에게 엑스자 낙인 → 1.3초 뒤 폭발 (체력 4) · 평타 중: 코앞에서 엑스자로 바로 벰 · 공중: 아래 적에게"),
            new JobSkills.Skill("저주받은 흑건", "흑건", 4, 20, 7, "검은 흑건 다섯을 부채꼴로 — 박힌 자리가 1초 뒤 진흙으로 터짐 · 평타 중: 둘 · 공중: 아래로 넷"),
            new JobSkills.Skill("핏빛 장막", "장막", 4, 30, 20, "발밑에서 붉은 불꽃 고리가 6칸 퍼지고 붉은 천 장막이 솟음 — 띄우고 5초 동안 태움, 안에서 받는 피해 −25% · 평타 중: 3칸 터짐 · 공중: 내리찍어 작게"),
            new JobSkills.Skill("악심 축제", "축제", 4, 30, 22, "금빛 고리가 터지며 4칸 날림 + 10초 동안 주는 피해 +25% · 평타 중: 붉은 기운 (6초 +15% · 체력 3) · 공중: 같음"),
    };
    /** 타락 기본 (각성 전): 참고 FGO 라스푸틴의 팔극 손바닥 · 엇갈려 지나가는 X · 손끝 핏방울 (총처럼) · 뛰어 내리찍기 — 특수 기술은 각성해야 나옴 */
    static final JobSkills.Skill[] F_BASE = {
            new JobSkills.Skill("적혈 돌진장", "돌진장", 4, 18, 6, "붉은 잔상을 끌며 6칸 파고들어 손바닥 — 충격 고리와 함께 날림 · 평타 중: 그 자리에서 손바닥 · 공중: 아래로 내리꽂는 손바닥"),
            new JobSkills.Skill("엇갈린 일섬", "일섬", 4, 20, 8, "앞 적을 꿰뚫고 5칸 지나감 → 지나간 자리에 붉은 X 두 줄이 엇갈려 벰 · 평타 중: 코앞 X 베기 · 공중: 아래로 X"),
            new JobSkills.Skill("핏방울 탄환", "탄환", 4, 15, 5, "손끝으로 붉은 핏방울 세 발을 튕겨 쏨 (16칸 · 맞으면 작게 터짐) · 평타 중: 한 발 빠르게 · 공중: 아래로 세 발"),
            new JobSkills.Skill("도약 강타", "강타", 4, 22, 9, "높이 뛰어올라 내리찍음 — 땅이 터지고 돌이 튀며 3.5칸 넘어뜨림 · 평타 중: 그 자리에서 발 구르기 · 공중: 바로 내리찍음"),
            new JobSkills.Skill("피의 발경", "발경", 4, 20, 8, "두 손바닥을 밀어 앞 4칸 부채꼴로 핏빛 폭발 — 날리고 피 흘림 · 평타 중: 작게 · 공중: 아래로"),
            new JobSkills.Skill("붉은 연격", "연격", 4, 18, 7, "붉은 잔상을 남기며 손바닥 다섯 → 돌려차기 · 평타 중: 손바닥 셋 · 공중: 손바닥 셋"),
            new JobSkills.Skill("악심 축제", "축제", 4, 30, 22, "내 체력 10%를 대가로 붉은 피의 기둥이 둘레에 솟음 — 4칸 날림 + 10초 동안 주는 피해 +25% · 평타 중: 붉은 기운 (6초 +15% · 체력 3)"),
    };
    static final JobSkills.Skill[] F_AWAKE = {
            new JobSkills.Skill("피의 채찍 폭풍", "폭풍", 4, 22, 8, "채찍 네 가닥이 두 바퀴 돌며 6.5칸 안을 끌어당겨 갈고 터짐 (피) · 평타 중: 낚아채기 둘 · 공중: 아래로 폭풍"),
            new JobSkills.Skill("붉은 선 난무", "난무", 4, 25, 10, "앞 적 둘레에 붉은 선 여덟이 엇갈리고 마지막에 한꺼번에 터짐 (피) · 평타 중: X 자 넷 · 공중: 아래로 다섯"),
            new JobSkills.Skill("대광선", "대광선", 4, 35, 14, "24칸 굵은 붉은 광선 (검은 나선 · 화면이 붉게) · 평타 중: 10칸 한 방 · 공중: 아래로"),
            new JobSkills.Skill("피의 십자", "십자", 4, 25, 12, "16칸 안 적 셋까지 엑스자 낙인 · 평타 중: 엑스자 세 번 · 공중: 아래 적들에게"),
            new JobSkills.Skill("흑건 폭우 · 저주", "저주우", 4, 20, 8, "앞 6칸 둘레에 검은 흑건 열 자루가 쏟아져 차례로 터짐 · 평타 중: 넷 · 공중: 아래로 여섯"),
            new JobSkills.Skill("핏빛 대장막", "대장막", 4, 30, 20, "9칸 불꽃 고리 + 장막 열 겹 · 태울 때마다 체력 · 평타 중: 4칸 터짐 · 공중: 내리찍어"),
            new JobSkills.Skill("죽지 않는 자", "불사", 4, 35, 40, "푸른 번개와 육각 방패 12초 — 받는 피해 −40%, 그동안 한 번은 죽지 않고 체력 30%로 버팀"),
    };

    static JobSkills.Skill[] list(ServerPlayerEntity p, PlayerData.Entry e) {
        boolean aw = Awaken.active(p);
        if (fallen(e)) return aw ? F_AWAKE : F_BASE;   // 특수 기술은 각성했을 때만
        if (fist(p)) {   // 주먹뿐: 첫 칸에 장착한 자리에 연계 기술 하나, 나머지는 비움
            JobSkills.Skill[] l = new JobSkills.Skill[B_LIST.length];
            int[] eq = JobSkills.equipped(e);
            for (int k = 0; k < FIST_SKILLS.length; k++) {
                int at = k < eq.length && eq[k] >= 0 && eq[k] < l.length && l[eq[k]] == null ? eq[k] : k;
                if (l[at] == null) l[at] = FIST_SKILLS[k];
            }
            return l;
        }
        return aw ? B_AWAKE_ALL : B_LIST;
    }
    static String eqv(PlayerData.Entry e) { return fallen(e) ? EQV_FALL : EQV_BODY; }

    /** 기술 쓰기: 같은 칸이라도 땅 · 평타 중 · 공중에 따라 다름 */
    static boolean use(ServerPlayerEntity p, PlayerData.Entry e, int i) {
        boolean air = !p.isOnGround(), chain = Combat.inM1Chain(p), aw = Awaken.active(p);
        int m = air ? 2 : chain ? 1 : 0;
        boolean ok;
        if (fallen(e) && !aw) ok = switch (i) {   // 타락 기본: 몸으로 치는 기술
            case 0 -> fDashPalm(p, m);
            case 1 -> fPass(p, m);
            case 2 -> fShots(p, m);
            case 3 -> fLeap(p, m);
            case 4 -> fBurst(p, m);
            case 5 -> fFlurry(p, m);
            case 6 -> feast(p, m);
            default -> false;
        };
        else if (fallen(e)) ok = switch (i) {
            case 0 -> whip(p, m, aw);
            case 1 -> lines(p, m, aw);
            case 2 -> beam(p, m, aw);
            case 3 -> aw ? (m == 1 ? xSlash(p, 3) : redX(p, 3, m == 2)) : (m == 1 ? xSlash(p, 1) : redX(p, 1, m == 2));
            case 4 -> curseKeys(p, aw ? (m == 2 ? 6 : m == 1 ? 4 : 10) : (m == 2 ? 4 : m == 1 ? 2 : 5), m, aw);
            case 5 -> curtain(p, m, aw);
            case 6 -> aw ? undying(p) : feast(p, m);
            default -> false;
        };
        else ok = fist(p) ? fistSkill(p, e, i, m) : aw ? switch (i) {
            case 0 -> m == 0 ? keyRain(p) : keysVolley(p, m == 2 ? 5 : 3, m == 2, true);
            case 1 -> m == 2 ? dive(p, true) : m == 1 ? stepPalm(p, 2) : flash(p, true);
            case 2 -> m == 2 ? airSpin(p, 2) : keyRise(p, m == 1 ? 0 : 6, true);
            case 3 -> throwSlam(p, m == 1 ? 2 : 3, true, m == 2);
            case 4 -> helix(p, 6, true, m == 2);
            case 5 -> m == 0 ? instantBodyChant(p) : cleansePalm(p);
            case 6 -> crush(p, m == 2 ? -1 : m == 1 ? 4 : 8);
            case 7 -> bodyUlt(p);
            case 8 -> fistX(p, m);
            case 9 -> fistPull(p, m);
            case 10 -> fistFeast(p, m);
            default -> false;
        } : switch (i) {
            case 0 -> m == 0 ? keysVolley(p, 3, false, false) : m == 1 ? keyFlick(p) : keysVolley(p, 3, true, false);
            case 1 -> m == 2 ? dive(p, false) : m == 1 ? stepPalm(p, 1) : flash(p, false);
            case 2 -> m == 2 ? airSpin(p, 1) : keyRise(p, m == 1 ? 0 : 6, false);
            case 3 -> throwSlam(p, m == 1 ? 2 : 3, false, m == 2);
            case 4 -> helix(p, m == 1 ? 3 : 4, false, m == 2);
            case 5 -> m == 0 ? bodyChant(p) : cleansePalm(p);
            case 6 -> m == 2 ? bodyPress(p) : backSlam(p, m == 1);
            case 7 -> bodyUlt(p);
            case 8 -> fistX(p, m);
            case 9 -> fistPull(p, m);
            case 10 -> fistFeast(p, m);
            default -> false;
        };
        if (ok && fallen(e)) PriestSounds.voiceMaybe(p, aw ? "f_skill" : "f_atk", 0.45f);
        else if (ok) PriestSounds.voiceMaybe(p, "combo", chain ? 0.35f : 0.15f);
        return ok;
    }

    // ═════════ 도우미 ═════════
    static String n(double v) { return String.format(Locale.ROOT, "%.2f", v); }
    static String v(Vec3d p) { return n(p.x) + "," + n(p.y) + "," + n(p.z); }
    static void fx(ServerWorld w, Vec3d at, String spec) { WorldFx.send(w, at, spec); }
    static int seed(ServerWorld w) { return w.getRandom().nextInt(100000); }
    static Vec3d look(ServerPlayerEntity p) { return Combat.horizontal(p.getRotationVec(1f)); }
    static Vec3d chest(LivingEntity t) { return t.getPos().add(0, t.getHeight() * 0.6, 0); }
    static boolean ok(ServerPlayerEntity p, LivingEntity x) { return x != p && x.isAlive() && bbc.job.alchemy.Targets.canHit(p, x); }
    static List<LivingEntity> near(ServerPlayerEntity p, Vec3d c, double r) {
        return p.getServerWorld().getEntitiesByClass(LivingEntity.class, new Box(c, c).expand(r), x -> ok(p, x) && x.squaredDistanceTo(c) <= r * r + 1);
    }
    static void hold(LivingEntity t, Vec3d at) { t.requestTeleport(at.x, at.y, at.z); t.setVelocity(Vec3d.ZERO); t.velocityModified = true; }
    static LivingEntity closest(ServerPlayerEntity p, double r) {
        LivingEntity best = null; double bd = r * r;
        for (LivingEntity t : near(p, p.getPos(), r)) { double d = t.squaredDistanceTo(p); if (d < bd) { bd = d; best = t; } }
        return best;
    }
    /** 아래 (공중에서 내려다볼 때) 가장 가까운 적 */
    static LivingEntity below(ServerPlayerEntity p, double r) {
        LivingEntity best = null; double bd = 1e9;
        for (LivingEntity t : near(p, p.getPos().subtract(0, 3, 0), r)) { if (t.getY() > p.getY() + 0.5) continue; double d = t.squaredDistanceTo(p); if (d < bd) { bd = d; best = t; } }
        return best;
    }
    static Vec3d ground(ServerPlayerEntity p, Vec3d at) {
        var hr = p.getServerWorld().raycast(new net.minecraft.world.RaycastContext(at.add(0, 1, 0), at.subtract(0, 12, 0), net.minecraft.world.RaycastContext.ShapeType.COLLIDER, net.minecraft.world.RaycastContext.FluidHandling.NONE, p));
        return hr.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK ? hr.getPos() : at;
    }
    /** 공중에서 앞 아래로 내리꽂다 땅에 닿거나 적과 부딪히면 onLand (최대 ticks) */
    static void plunge(ServerPlayerEntity p, double fwd, double down, int ticks, Consumer<Vec3d> onLand) {
        final boolean[] done = {false};
        for (int k = 1; k <= ticks; k++) {
            final int kk = k;
            Tasks.later(k, () -> {
                if (done[0] || !p.isAlive()) return;
                Vec3d fw = look(p);
                Combat.move(p, new Vec3d(fw.x * fwd, -down, fw.z * fwd));
                boolean hit = !near(p, p.getPos().add(0, 0.5, 0), 1.6).isEmpty();
                if (p.isOnGround() || hit || kk == ticks) { done[0] = true; onLand.accept(p.getPos()); }
            });
        }
    }

    /** 장타 충격 구 (흰 구 + 사방 줄 + 붉은 심) + 발밑 먼지 */
    static void palmFx(ServerWorld w, LivingEntity t, double size, boolean fallen) {
        Vec3d c = chest(t);
        fx(w, c, "palm:" + v(c) + "," + n(size) + ",7," + (fallen ? 0xB0103A : 0xE0303A));
        WorldFx.puff(w, t.getPos().add(0, 0.15, 0), 0.5, 10, 0xC8B89A);
        if (fallen) WorldFx.ink(w, c, 3, 0.8);
    }
    static void dim(ServerWorld w, Vec3d c, int life, int rgb, double alpha, double rad) {
        fx(w, c, "tint:" + v(c) + "," + n(rad) + "," + life + "," + rgb + "," + n(alpha));
    }
    static void rocks(ServerPlayerEntity p, Vec3d g, int count, double power, double plume) {
        ServerWorld w = p.getServerWorld();
        fx(w, g, "rocks:" + v(g) + "," + count + "," + n(power) + ",70," + seed(w));
        fx(w, g, "plume:" + v(g) + "," + n(plume) + "," + n(plume * 0.36) + ",22,13643306," + seed(w));
        WorldFx.wave(w, g, 0.4, plume, 12, 0xD8C8A8);
        WorldFx.puff(w, g.add(0, 0.2, 0), 1.6, 18, 0x9A8A7A);
        PriestSounds.se(p, PriestSounds.ROCK, 1.3f, 0.9f);
    }
    static boolean fallenP(ServerPlayerEntity p) { return fallen(Jobs.entry(p)); }

    // ═════════ 평타 (손바닥) ═════════
    static void m1Fx(ServerPlayerEntity p, String motion) {
        if (motion.startsWith("prk_")) {   // 맨주먹 마무리 (5타): 크게
            if (!motion.endsWith("5")) return;
            ServerWorld w = p.getServerWorld();
            Vec3d c = p.getPos().add(0, 1.1, 0).add(look(p).multiply(1.4));
            fx(w, c, "impact:" + v(c) + "," + n(look(p).x) + ",0," + n(look(p).z) + ",1.0");
            bbc.combat.Fx.shakeAround(w, c, 10, 0.6f);
            PriestSounds.packSe(p, "fist_big", 1.4f, 0.9f);
            if (p.getRandom().nextFloat() < 0.2f) fistTalk(p);
            return;
        }
        if (motion.endsWith("5")) {
            ServerWorld w = p.getServerWorld();
            Vec3d c = p.getPos().add(0, 1.1, 0).add(look(p).multiply(1.4));
            WorldFx.wave(w, p.getPos().add(look(p).multiply(0.8)).add(0, 0.05, 0), 0.3, 2.2, 8, 0xD8C8A8);
            fx(w, c, "palm:" + v(c) + ",1.3,8,15742010");
            PriestSounds.se(p, PriestSounds.PALM_BIG, 0.9f, 1f);
        }
    }
    static void onDealt(ServerPlayerEntity p, LivingEntity t, boolean m1) {
        if (!m1) return;
        if (fist(p)) {   // 맨주먹: 한 방 한 방 — 영상의 타격음 · 피 · 충격 고리 · 화면 흔들림
            ServerWorld w = p.getServerWorld();
            Vec3d c = chest(t);
            fx(w, c, "impact:" + v(c) + "," + n(look(p).x) + ",0," + n(look(p).z) + ",0.5");
            if (p.getRandom().nextFloat() < 0.6f) blood(w, c, 0.6, 6);
            bbc.combat.Fx.shakeAround(w, c, 6, 0.25f);
            PriestSounds.packSe(p, "fist_hit", 1.2f, 0.9f + p.getRandom().nextFloat() * 0.15f);
            PriestSounds.se(p, PriestSounds.PALM, 0.5f, 0.6f);
            return;
        }
        palmFx(p.getServerWorld(), t, 0.75, fallenP(p));
        PriestSounds.se(p, PriestSounds.PALM, 0.7f, 0.95f + p.getRandom().nextFloat() * 0.15f);
    }

    // ═════════ 체술 ═════════
    static final Hit KEY = new Hit(2f, Hit.Kind.HIT, 12, 0.2, 0, 6, false, false), KEY_HOLY = new Hit(4.5f, Hit.Kind.HIT, 16, 0.3, 0, 10, false, false);
    static final Hit FLICK = new Hit(1.6f, Hit.Kind.HIT, 18, 0.1, 0, 6, false, false);
    static final Hit FLASH = new Hit(6f, Hit.Kind.KNOCK, 24, 1.6, 0.25, 40, false, false);
    static final Hit STEP = new Hit(3.2f, Hit.Kind.HIT, 22, 0.5, 0, 20, false, false);
    static final Hit DIVE = new Hit(4.5f, Hit.Kind.DOWN, 26, 0.3, -0.6, 25, false, false);
    static final Hit KEYRISE = new Hit(4.5f, Hit.Kind.AIR, 26, 0.15, 1.0, 25, false, false);
    static final Hit ASPIN = new Hit(2f, Hit.Kind.HIT, 14, 0.4, 0.1, 8, false, false);
    static final Hit SLAM = new Hit(8f, Hit.Kind.DOWN, 40, 0.3, 0, 60, true, true).noParry();
    static final Hit HELIX_TICK = new Hit(1.2f, Hit.Kind.HIT, 14, 0, 0, 6, false, false).noParry();
    static final Hit HELIX_END = new Hit(5f, Hit.Kind.KNOCK, 22, 1.4, 0.7, 30, false, false);
    static final Hit HELIX_DOWN = new Hit(5.5f, Hit.Kind.DOWN, 30, 0.2, -1.0, 30, false, false);
    static final Hit BACK = new Hit(7f, Hit.Kind.KNOCK, 26, 2.4, 0.35, 60, true, false), BACK_Q = new Hit(4.5f, Hit.Kind.KNOCK, 22, 1.4, 0.25, 40, true, false);
    static final Hit PRESS = new Hit(5f, Hit.Kind.DOWN, 30, 0.4, -0.8, 40, true, false);
    static final Hit CRUSH = new Hit(8f, Hit.Kind.KNOCK, 28, 2.0, 0.3, 70, true, false);
    static final Hit RAIN = new Hit(2.2f, Hit.Kind.HIT, 14, 0.1, 0, 6, false, false), RAIN_HOLY = new Hit(4f, Hit.Kind.HIT, 16, 0.1, 0, 8, false, false);
    static final Hit PALM_Q = new Hit(2.5f, Hit.Kind.HIT, 18, 0.15, 0, 22, false, false);

    /** 흑건 투척 (돌며 뿌림, 흰 고리) · 공중이면 아래로 비스듬히 */
    static boolean keysVolley(ServerPlayerEntity p, int n, boolean down, boolean big) {
        Motion.play(p, down ? "prb_a1" : "pr_throw");
        PriestJob.hkeys(p, down ? 2 : 5, Math.min(n, 3), false, 0);
        Tasks.later(down ? 2 : 5, () -> {
            Vec3d d = p.getRotationVec(1f);
            if (down) d = new Vec3d(d.x, Math.min(d.y, -0.6), d.z).normalize();
            throwKeys(p, d, n, big ? 0.22 : 0.16, 11, false);
            if (down) Combat.move(p, new Vec3d(0, 0.25, 0));
        });
        return true;
    }
    /** 평타 중: 흑건 한 자루를 손목으로 튕김 (짧게 묶음 — 콤보 이어가기) */
    static boolean keyFlick(ServerPlayerEntity p) {
        Motion.play(p, "prb_1");
        PriestJob.hkeys(p, 2, 1, false, 0);
        Tasks.later(2, () -> {
            Vec3d o = p.getEyePos().add(0, -0.2, 0), d = p.getRotationVec(1f);
            fx(p.getServerWorld(), o, "keys:" + v(o) + "," + n(d.x) + "," + n(d.y) + "," + n(d.z) + ",1,0,5,3");
            for (LivingEntity t : Combat.targets(p, 5, 25, 1)) Combat.hit(p, t, PriestJob.unholy(t) ? KEY_HOLY : FLICK);
            PriestSounds.se(p, PriestSounds.KEY, 0.8f, 1.2f);
        });
        return true;
    }
    static void throwKeys(ServerPlayerEntity p, Vec3d dir, int n, double spread, double range, boolean dark) {
        ServerWorld w = p.getServerWorld();
        Vec3d o = p.getEyePos().add(0, -0.2, 0);
        java.util.Set<Integer> got = new java.util.HashSet<>();
        for (int k = 0; k < n; k++) {
            double a = (k - (n - 1) / 2.0) * spread, c = Math.cos(a), s = Math.sin(a);
            Vec3d d = new Vec3d(dir.x * c - dir.z * s, dir.y, dir.x * s + dir.z * c).normalize();
            LivingEntity hit = null; double best = range + 1;
            for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, new Box(o, o.add(d.multiply(range))).expand(1), x -> ok(p, x))) {
                Vec3d cc = t.getPos().add(0, t.getHeight() / 2, 0), rel = cc.subtract(o);
                double tt = rel.dotProduct(d);
                if (tt < 0 || tt > range || cc.distanceTo(o.add(d.multiply(tt))) > 0.6 + t.getWidth() / 2) continue;
                if (tt < best) { best = tt; hit = t; }
            }
            double len = hit != null ? best : range;
            fx(w, o, (dark ? "bkeys:" : "keys:") + v(o) + "," + n(d.x) + "," + n(d.y) + "," + n(d.z) + ",1,0," + n(len) + ",4," + (hit != null ? hit.getId() : -1));
            if (hit != null && got.add(hit.getId())) {
                if (dark) curseStick(p, hit);
                else Combat.hit(p, hit, PriestJob.unholy(hit) ? KEY_HOLY : KEY);
            }
        }
        WorldFx.ring(w, p.getPos().add(0, 1.0, 0), new Vec3d(0, 1, 0), 0.3, 1.3, 0.08, 6, dark ? 0x8A1028 : 0xE8ECF4);
        PriestSounds.se(p, PriestSounds.KEY, 0.9f, dark ? 0.7f : 1f);
    }
    /** 각성: 앞 적 둘레에 흑건 여덟 자루가 하늘에서 */
    static boolean keyRain(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "pr_throw");
        PriestJob.hkeys(p, 4, 3, false, 2);
        LivingEntity aim = PriestJob.aimed(p, 14);
        Vec3d c = aim != null ? aim.getPos() : p.getPos().add(look(p).multiply(6));
        for (int k = 0; k < 8; k++) {
            final int kk = k;
            Tasks.later(4 + k * 2, () -> {
                double a = kk * 2.4, r = 0.6 + (kk % 3) * 0.9;
                Vec3d hit = c.add(Math.cos(a) * r, 0, Math.sin(a) * r), from = hit.add(0.6, 8, 0.4);
                Vec3d d = hit.subtract(from).normalize();
                fx(w, from, "keys:" + v(from) + "," + n(d.x) + "," + n(d.y) + "," + n(d.z) + ",1,0," + n(hit.distanceTo(from)) + ",4");
                Tasks.later(4, () -> { for (LivingEntity t : near(p, hit.add(0, 0.8, 0), 1.3)) Combat.hit(p, t, PriestJob.unholy(t) ? RAIN_HOLY : RAIN); WorldFx.glint(w, hit.add(0, 0.3, 0), 0.6, 0xE8F0FF); });
            });
        }
        PriestSounds.voiceMaybe(p, "keys", 0.6f);
        return true;
    }

    /** 섬광 장타: 주변이 잠깐 어두워지고 낮게 미끄러지며 돌진 — 처음 닿은 적에게 쌍장. 각성: 다음 적에게 한 번 더 */
    static boolean flash(ServerPlayerEntity p, boolean twice) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "prb_flash");
        PriestSounds.voiceMaybe(p, "flash", 0.6f);
        dim(w, p.getPos(), 12, 0x000000, 0.5, 18);
        WorldFx.puff(w, p.getPos().add(0, 0.1, 0), 0.8, 12, 0xE8E8F0);
        Combat.invuln(p, 10);
        dash(p, 2, 9, 1.05, (t, start) -> {
            strikeFlash(p, start, t);
            if (twice && t != null) Tasks.later(6, () -> {
                LivingEntity next = null; double bd = 12 * 12;
                for (LivingEntity x : near(p, p.getPos(), 12)) { if (x == t) continue; double d = x.squaredDistanceTo(p); if (d < bd) { bd = d; next = x; } }
                if (next == null) return;
                Vec3d to = next.getPos().subtract(p.getPos());
                p.setYaw((float) Math.toDegrees(Math.atan2(-to.x, to.z))); p.setHeadYaw(p.getYaw());
                Motion.play(p, "prb_flash");
                dash(p, 2, 9, 1.1, (t2, s2) -> strikeFlash(p, s2, t2));
            });
        });
        return true;
    }
    interface Arrive { void at(LivingEntity t, Vec3d start); }
    static void dash(ServerPlayerEntity p, int from, int to, double speed, Arrive arrive) {
        Vec3d start = p.getPos();
        final boolean[] done = {false};
        for (int k = from; k <= to; k++) {
            final int kk = k;
            Tasks.later(k, () -> {
                if (done[0] || !p.isAlive()) return;
                Vec3d fw = look(p);
                Combat.move(p, new Vec3d(fw.x * speed, 0.02, fw.z * speed));
                LivingEntity hit = null;
                for (LivingEntity t : Combat.targets(p, 1.9, 60, 1)) { hit = t; break; }
                if (hit != null || kk == to) { done[0] = true; arrive.at(hit, start); }
            });
        }
    }
    private static void strikeFlash(ServerPlayerEntity p, Vec3d start, LivingEntity t) {
        ServerWorld w = p.getServerWorld();
        Combat.move(p, Vec3d.ZERO);
        Vec3d a = start.add(0, 1.0, 0), b = p.getPos().add(0, 1.0, 0).add(look(p).multiply(1.5));
        WorldFx.beam(w, a, b, 0.35, 8, 0x8AE8FF);
        WorldFx.beam(w, a, b, 0.08, 10, 0xFFFFFF);
        WorldFx.ring(w, b, look(p), 0.3, 1.6, 0.12, 8, 0x8AE8FF);
        if (t != null) { Combat.hit(p, t, FLASH); palmFx(w, t, 1.4, fallenP(p)); WorldFx.flash(w, chest(t), 1.2); }
        PriestSounds.se(p, PriestSounds.PALM_BIG, 1f, 0.9f);
    }
    /** 평타 중: 짧게 파고드는 장타 (times 번) */
    static boolean stepPalm(ServerPlayerEntity p, int times) {
        ServerWorld w = p.getServerWorld();
        for (int k = 0; k < times; k++) {
            Tasks.later(k * 6, () -> {
                Motion.play(p, "prb_1");
                Combat.move(p, look(p).multiply(0.7).add(0, 0.02, 0));
                Tasks.later(2, () -> {
                    for (LivingEntity t : Combat.targets(p, 2.6, 45, 1)) { Combat.hit(p, t, STEP); palmFx(w, t, 1.0, fallenP(p)); }
                    WorldFx.beam(w, p.getPos().add(0, 1, 0).subtract(look(p).multiply(1.5)), p.getPos().add(0, 1, 0).add(look(p).multiply(1.2)), 0.18, 5, 0x8AE8FF);
                    PriestSounds.se(p, PriestSounds.PALM, 1f, 1f);
                });
            });
        }
        return true;
    }
    /** 공중: 손바닥을 아래로 내리꽂음 — 닿은 자리 둘레를 다운 */
    static boolean dive(ServerPlayerEntity p, boolean big) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "prb_dive");
        plunge(p, 0.6, 1.4, 16, at -> {
            Vec3d g = ground(p, at);
            for (LivingEntity t : near(p, g.add(0, 0.6, 0), big ? 3.4 : 2.4)) Combat.hit(p, t, DIVE);
            fx(w, g.add(0, 0.8, 0), "palm:" + v(g.add(0, 0.8, 0)) + "," + (big ? "2.2" : "1.4") + ",8,15742010");
            WorldFx.wave(w, g.add(0, 0.05, 0), 0.4, big ? 4 : 2.6, 10, 0xD8C8A8);
            if (big) rocks(p, g, 8, 0.8, 2.6);
            Motion.play(p, "prb_5");
            PriestSounds.se(p, PriestSounds.PALM_BIG, 1.2f, 0.8f);
        });
        return true;
    }

    /** 흑건 올려베기: crouch 틱 동안 쪼그렸다 걷어 올림 (같이 뜸). 각성: 빛기둥 + 더 높이 */
    static boolean keyRise(ServerPlayerEntity p, int crouch, boolean big) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, crouch > 0 ? "prb_keyrise" : "prb_rise");
        if (crouch > 0) Combat.invuln(p, crouch - 1);
        Tasks.later(crouch > 0 ? crouch + 2 : 3, () -> {
            Vec3d fw = look(p), c = p.getPos().add(0, 1.2, 0).add(fw.multiply(1.4));
            WorldFx.slash(w, c, fw, big ? 2.6 : 2.0, 90, false, 0x6AE0FF);
            WorldFx.sparks(w, c, 1.0, 8, 6, 0x9AF0FF);
            for (LivingEntity t : Combat.targets(p, 3.0, 55, 3)) {
                Combat.hit(p, t, big ? new Hit(6f, Hit.Kind.AIR, 30, 0.15, 1.35, 30, false, false) : KEYRISE);
                WorldFx.glint(w, chest(t), 0.9, 0xBFF4FF);
                if (big) WorldFx.beam(w, t.getPos(), t.getPos().add(0, 7, 0), 0.7, 14, 0xFFF4C8);
            }
            Combat.move(p, new Vec3d(fw.x * 0.2, KEYRISE.lift() * (big ? 1.25 : 0.95), fw.z * 0.2));
            PriestSounds.se(p, PriestSounds.KEY, 1f, 0.9f);
        });
        return true;
    }
    /** 공중: 몸을 돌려 둘레를 벰 (turns 바퀴) — 잠깐 떠 있음 */
    static boolean airSpin(ServerPlayerEntity p, int turns) {
        ServerWorld w = p.getServerWorld();
        for (int r = 0; r < turns; r++) {
            Tasks.later(r * 10, () -> {
                Motion.play(p, "prb_aspin");
                for (int k = 2; k <= 8; k += 3) Tasks.later(k, () -> {
                    Combat.move(p, new Vec3d(p.getVelocity().x * 0.3, 0.06, p.getVelocity().z * 0.3));
                    for (LivingEntity t : near(p, p.getPos().add(0, 0.9, 0), 3.0)) Combat.hit(p, t, ASPIN);
                });
                WorldFx.ring(w, p.getPos().add(0, 1, 0), new Vec3d(0, 1, 0), 0.6, 2.8, 0.14, 8, 0x6AE0FF);
                PriestSounds.se(p, PriestSounds.KEY, 1f, 1.2f);
            });
        }
        return true;
    }

    /** 메치기 (gripAt 틱에 붙잡음). 각성: 높이 뛰어올라 내리꽂음. 공중: 붙잡고 같이 떨어짐 */
    static boolean throwSlam(ServerPlayerEntity p, int gripAt, boolean big, boolean air) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "prb_throw");
        Tasks.later(gripAt, () -> {
            List<LivingEntity> ts = Combat.targets(p, air ? 3.2 : 2.6, air ? 70 : 45, 1);
            if (ts.isEmpty()) { JobSkills.bar(p, "놓쳤다", Formatting.GRAY); return; }
            LivingEntity t = ts.get(0);
            Combat.hit(p, t, new Hit(0.5f, Hit.Kind.HIT, 34, 0, 0, 0, true, false).noParry());
            PriestSounds.voiceMaybe(p, "slam", 0.7f);
            int up = big ? 20 : 9;
            Combat.invuln(p, up + 6);
            if (big) Combat.move(p, new Vec3d(0, 1.0, 0));
            for (int k = 1; k <= up; k++) {
                final double f = k / (double) up;
                Tasks.later(k, () -> {
                    if (!t.isAlive()) return;
                    double ang = Math.PI * f;
                    Vec3d at = p.getPos().add(look(p).multiply(1.3 * Math.cos(ang))).add(0, 0.3 + 2.0 * Math.sin(ang), 0);
                    hold(t, at);
                    if (big && f > 0.6) Combat.move(p, new Vec3d(0, -1.2, 0));
                });
            }
            Tasks.later(up + 1, () -> {
                if (!t.isAlive()) return;
                Vec3d g = ground(p, p.getPos().add(look(p).multiply(1.6)));
                hold(t, g.add(0, 0.05, 0));
                Combat.hit(p, t, big ? new Hit(12f, Hit.Kind.DOWN, 44, 0.3, 0, 80, true, true).noParry() : SLAM);
                rocks(p, g, big ? 20 : 12, big ? 1.4 : 1.0, big ? 5.0 : 3.6);
                WorldFx.flash(w, g.add(0, 0.6, 0), big ? 2.6 : 1.6);
                if (big) { WorldFx.beam(w, g, g.add(0, 14, 0), 1.6, 18, 0xFFF4C8); for (LivingEntity x : near(p, g, 4)) if (x != t) Combat.hit(p, x, DIVE); }
                PriestSounds.se(p, PriestSounds.PALM_BIG, 1f, 0.7f);
            });
        });
        return true;
    }

    /** 나선 장타 (hits 번). 각성: 흰 빛. 공중: 나선째 땅에 박음 */
    static boolean helix(ServerPlayerEntity p, int hits, boolean white, boolean down) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, down ? "prb_dive" : "prb_helix");
        int col = white ? 0xFFF4D0 : 0xE0203A;
        Tasks.later(down ? 3 : hits <= 3 ? 2 : 4, () -> {
            LivingEntity t = down ? below(p, 4) : null;
            if (t == null) { List<LivingEntity> ts = Combat.targets(p, 2.8, 50, 1); if (!ts.isEmpty()) t = ts.get(0); }
            if (t == null) return;
            final LivingEntity tt = t;
            Vec3d hold = t.getPos();
            palmFx(w, t, 1.0, fallenP(p));
            for (int k = 0; k < hits; k++) {
                final int kk = k;
                Tasks.later(1 + k * 3, () -> {
                    if (!tt.isAlive()) return;
                    Vec3d at = down ? hold.subtract(0, Math.min(hold.y - ground(p, hold).y, kk * 0.6), 0) : hold;
                    hold(tt, at);
                    if (down) hold(p, at.add(0, tt.getHeight() + 0.2, 0));
                    Combat.hit(p, tt, HELIX_TICK);
                    WorldFx.helix(w, at, new Vec3d(0, 1, 0), 2.2, 0.75, 1.5, kk * 1.6, 8, col, 0.14);
                    WorldFx.ring(w, chest(tt), new Vec3d(0, 1, 0), 0.6, 1.0, 0.1, 6, white ? 0xFFFFFF : 0xFF4A5A);
                });
            }
            Tasks.later(2 + hits * 3, () -> {
                if (!tt.isAlive()) return;
                Combat.hit(p, tt, down ? HELIX_DOWN : white ? new Hit(8f, Hit.Kind.KNOCK, 26, 2.0, 0.9, 40, false, false) : HELIX_END);
                WorldFx.burst(w, chest(tt), down ? new Vec3d(0, -1, 0) : look(p), white ? 2.2 : 1.6, col, 0xFFE0E0);
                if (down) rocks(p, ground(p, tt.getPos()), 8, 0.8, 2.6);
                if (white) WorldFx.flash(w, chest(tt), 2);
                PriestSounds.se(p, PriestSounds.PALM_BIG, 1f, 1.1f);
            });
        });
        return true;
    }

    static boolean chant(ServerPlayerEntity p) { if (PriestJob.chanting(p)) return false; PriestJob.chant(p); return true; }

    // ═════════ 체술 대행자 세례영창 (참고 영상 · 컷신 prb_chant): 상대에게 내달려 얼굴을 움켜쥐고 땅에 내리꽂음 → 무릎을 꿇고 누른 채 '告げる' →
    //   하늘에서 빛기둥이 십자와 함께 내려옴 → 영창 아홉 구절 (목소리 bchant1~9, 구절마다 강해짐) → '키리에 엘레이손' 으로 빛기둥이 위로 터짐.
    //   영창 내내 무적. 같은 기술 칸을 다시 누르면 그 자리에서 키리에로 마무리. 흡혈 계열 · 언데드는 끝까지 눌려 있고, 사람 · 일반 몹은 4초 뒤 풀려남
    private record BChant(Vec3d c, int stage, long stageEnd, LivingEntity target, Vec3d pin, long started) {}
    private static final java.util.Map<java.util.UUID, BChant> BCH = new java.util.HashMap<>();
    static final Hit GRAB = new Hit(1.5f, Hit.Kind.HIT, 46, 0, 0, 0, true, false).noParry();
    static final Hit PIN = new Hit(0.5f, Hit.Kind.HIT, 46, 0, 0, 0, true, false).noParry();
    static final int CHANT_INTRO = 82, KYRIE_AT = 1180;
    public static boolean bodyChanting(ServerPlayerEntity p) { return BCH.containsKey(p.getUuid()); }
    /** 영창 중 같은 칸을 다시 누름 → 키리에 (PriestJob.SET.intercept) */
    public static boolean releaseChant(ServerPlayerEntity p) {
        BChant b = BCH.get(p.getUuid());
        if (b == null) return false;
        if (Combat.now() - b.started() >= CHANT_INTRO + 10) kyrie(p, b.c(), Math.max(1, b.stage()));
        return true;
    }

    static List<ServerPlayerEntity> viewers(ServerPlayerEntity p, LivingEntity t) {
        List<ServerPlayerEntity> v = new ArrayList<>(List.of(p));
        if (t instanceof ServerPlayerEntity sp) v.add(sp);
        return v;
    }
    static void cut(List<ServerPlayerEntity> vs, String shot, ServerPlayerEntity p, LivingEntity t) {
        bbc.net.CutscenePayload pl = new bbc.net.CutscenePayload(shot, p.getId(), t != null ? t.getId() : -1);
        for (ServerPlayerEntity vw : vs) if (net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(vw, bbc.net.CutscenePayload.ID)) net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(vw, pl);
    }

    static boolean bodyChant(ServerPlayerEntity p) { return startChant(p, false); }
    /** 각성 '즉결': 같은 도입 (내달려 내리꽂음) → 빛기둥이 꽂히자마자 키리에 (4구절 위력) */
    static boolean instantBodyChant(ServerPlayerEntity p) { return startChant(p, true); }

    private static boolean startChant(ServerPlayerEntity p, boolean instant) {
        if (BCH.containsKey(p.getUuid()) || PriestJob.chanting(p)) return false;
        ServerWorld w = p.getServerWorld();
        LivingEntity t = PriestJob.aimed(p, 9);
        if (t == null) t = closest(p, 8);
        if (t == null) { JobSkills.bar(p, "앞에 대상이 없습니다 (9칸)", Formatting.GRAY); return false; }
        final LivingEntity tg = t;
        Vec3d start = p.getPos(), P = tg.getPos();
        Vec3d dir = new Vec3d(start.x - P.x, 0, start.z - P.z);
        dir = dir.lengthSquared() < 1e-4 ? look(p).multiply(-1) : dir.normalize();
        double h = Math.max(0.9, tg.getHeight());
        Vec3d kneel = P.add(dir.multiply(h + 0.55));
        if (!w.isSpaceEmpty(p, p.getBoundingBox().offset(kneel.subtract(p.getPos())))) kneel = P.add(dir.multiply(1.0));
        final Vec3d K = kneel, D = dir;
        float yaw = (float) Math.toDegrees(Math.atan2(D.x, -D.z)), pitch = 20;   // 상대 쪽 (-dir)
        float tyaw = (float) Math.toDegrees(Math.atan2(D.x, -D.z)) + 180;     // 상대는 사제 반대쪽을 봄 → 누우면 머리가 사제 쪽
        List<ServerPlayerEntity> vs = viewers(p, tg);
        BCH.put(p.getUuid(), new BChant(P, 0, Long.MAX_VALUE, tg, P, Combat.now()));
        Combat.invuln(p, CHANT_INTRO + 14);
        cut(vs, "prb_chant", p, tg);
        Motion.play(p, "stance_prb");
        // 0~18 상대가 돌아봄 · 18~28 내달림 · 31 움켜쥐어 내리꽂음
        for (int i = 0; i <= CHANT_INTRO; i++) {
            final int k = i;
            Tasks.later(i, () -> {
                if (!BCH.containsKey(p.getUuid()) || !p.isAlive()) return;
                Vec3d q = k < 18 ? start : k < 28 ? start.lerp(K, 1 - Math.pow(1 - (k - 18) / 10.0, 2)) : K;
                p.networkHandler.requestTeleport(q.x, q.y, q.z, yaw, pitch);
                p.setVelocity(0, 0, 0);
                if (tg.isAlive()) { hold(tg, P); if (k >= 31) { tg.setYaw(tyaw); tg.setBodyYaw(tyaw); tg.setHeadYaw(tyaw); } }
                if (k >= 19 && k <= 27 && k % 2 == 1) WorldFx.puff(w, q.add(0, 0.15, 0), 0.7, 14, 0xB8AE9C);
            });
        }
        Tasks.later(18, () -> { Motion.play(p, "prb_chant_grab"); PriestSounds.se(p, PriestSounds.DARK, 0.7f, 1.6f); });
        Tasks.later(31, () -> {
            if (!tg.isAlive()) return;
            Combat.hit(p, tg, GRAB);
            Motion.play(tg, "#pin:on");
            Vec3d head = ground(p, P.add(D.multiply(h * 0.85)));
            fx(w, head, "stomp:" + v(head) + ",2.2,60," + seed(w));
            WorldFx.puff(w, head.add(0, 0.2, 0), 1.4, 18, 0x9A8A7A);
            bbc.combat.Fx.shakeAround(w, head, 12, 0.5f);
            PriestSounds.se(p, PriestSounds.ROCK, 1.3f, 0.8f);
            PriestSounds.se(p, PriestSounds.PALM_BIG, 1.0f, 0.6f);
        });
        Tasks.later(58, () -> { if (BCH.containsKey(p.getUuid())) Motion.play(p, "prb_chant"); });
        Tasks.later(62, () -> { if (BCH.containsKey(p.getUuid())) PriestSounds.voice(p, "bchant0"); });
        Tasks.later(74, () -> { if (BCH.containsKey(p.getUuid())) fx(w, P, "lpillar:" + v(P) + ",1.6,18,20,1"); });   // 푸른빛이 듦
        Tasks.later(CHANT_INTRO, () -> {
            if (!BCH.containsKey(p.getUuid())) return;
            if (instant) { fx(w, P, "lpillar:" + v(P) + ",3.4,18,30,6"); Tasks.later(10, () -> kyrie(p, P, 4)); return; }
            nextStage(p);
            chantStep(p);
        });
        return true;
    }
    private static void nextStage(ServerPlayerEntity p) {
        BChant b = BCH.get(p.getUuid());
        if (b == null) return;
        int s = b.stage() + 1;
        if (s > 9) { kyrie(p, b.c(), 9); return; }
        int len = PriestSounds.len("bchant" + s);
        BCH.put(p.getUuid(), new BChant(b.c(), s, Combat.now() + len + 4, b.target(), b.pin(), b.started()));
        PriestSounds.voice(p, "bchant" + s);
        fx(p.getServerWorld(), b.c(), "lpillar:" + v(b.c()) + "," + n(2.2 + s * 0.28) + ",18," + (len + 14) + "," + s);
        p.getServerWorld().playSound(null, p.getBlockPos(), net.minecraft.sound.SoundEvents.BLOCK_BELL_RESONATE, net.minecraft.sound.SoundCategory.PLAYERS, 0.5f, 0.7f + s * 0.06f);
        JobSkills.bar(p, "✝ 세례영창 " + s + " / 9 — 같은 칸을 다시 누르면 '키리에'", Formatting.YELLOW);
    }
    private static void chantStep(ServerPlayerEntity p) {
        BChant b = BCH.get(p.getUuid());
        if (b == null) return;
        if (!p.isAlive()) { BCH.remove(p.getUuid()); PriestSounds.quiet(p); return; }
        Combat.invuln(p, 10);   // 영창 내내 무적
        if (Combat.now() >= b.stageEnd()) { nextStage(p); b = BCH.get(p.getUuid()); if (b == null) return; }
        int s = Math.max(1, b.stage());
        double r = 2.2 + s * 0.28;
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 14, 6, false, false));
        LivingEntity tg = b.target();
        long since = Combat.now() - b.started();
        if (tg != null && tg.isAlive()) {
            boolean keep = PriestJob.unholy(tg) || since < CHANT_INTRO + 80;   // 사람 · 일반 몹은 빛기둥이 서고 4초 뒤 풀림
            if (keep) { hold(tg, b.pin()); if (since % 40 < 5) Combat.hit(p, tg, PIN); }
            else if (b.pin() != null) { Motion.play(tg, "#pin:off"); BCH.put(p.getUuid(), new BChant(b.c(), b.stage(), b.stageEnd(), null, null, b.started())); }
        }
        Hit tick = new Hit(0.4f + 0.2f * s, Hit.Kind.HIT, 8, 0, 0, 0, false, false).noParry();
        for (LivingEntity t : near(p, b.c().add(0, 1, 0), r + 0.5)) {
            Vec3d in = b.c().subtract(t.getPos()).multiply(0.15);
            if (PriestJob.unholy(t)) { Combat.hit(p, t, tick); if (t != tg) Combat.move(t, new Vec3d(in.x, 0.02, in.z)); }
            t.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 14, PriestJob.unholy(t) ? 3 : 1, false, true));
        }
        Tasks.later(5, () -> chantStep(p));
    }
    /** 키리에 엘레이손: 빛기둥이 위로 터짐 — 흡혈 계열 · 언데드에게 단계만큼 큰 피해 (사람 · 일반 몹은 밀려날 뿐) */
    static void kyrie(ServerPlayerEntity p, Vec3d c, int stage) {
        BChant b = BCH.remove(p.getUuid());
        ServerWorld w = p.getServerWorld();
        LivingEntity tg = b != null ? b.target() : null;
        cut(viewers(p, tg), "#cutjump:" + KYRIE_AT, p, tg);   // 컷신: 키리에 장면으로
        Combat.invuln(p, 46);
        if (tg != null) Tasks.later(40, () -> Motion.play(tg, "#pin:off"));
        Motion.play(p, "prb_kyrie");
        PriestSounds.voice(p, "bchant_fin");
        double r = 3 + stage * 0.5;
        Tasks.later(6, () -> {
            fx(w, c, "lburst:" + v(c) + "," + n(1.5 + stage * 0.25));
            WorldFx.flash(w, c.add(0, 1.5, 0), 3);
            Hit end = new Hit(6f + 2.2f * stage, Hit.Kind.KNOCK, 30, 0.8, 0.9, 40, true, false).noParry();
            for (LivingEntity t : near(p, c.add(0, 1, 0), r)) {
                if (PriestJob.unholy(t)) { Combat.hit(p, t, end); t.setOnFireFor(2 + stage / 2); }
                else { Vec3d out = t.getPos().subtract(c).normalize().multiply(0.6); Combat.move(t, new Vec3d(out.x, 0.4, out.z)); }
            }
            w.playSound(null, BlockPos.ofFloored(c), net.minecraft.sound.SoundEvents.BLOCK_BELL_USE, net.minecraft.sound.SoundCategory.PLAYERS, 1.6f, 0.6f);
            PriestSounds.se(p, PriestSounds.PALM_BIG, 1.3f, 0.7f);
        });
        if (stage >= 3) {
            PlayerData.Entry e = Jobs.entry(p);
            e.addNum(P + "chants", 1);
            PriestJob.addFaith(p, e, stage >= 9 ? 3 : 2);
            PriestJob.checkRank(p, e);
            Jobs.dirty(p);
        }
    }
    static boolean instantChant(ServerPlayerEntity p) { PriestJob.chantNow(p); return true; }
    /** 정화의 손바닥: 짧은 장타 + 내 해로운 효과를 지움 */
    static boolean cleansePalm(ServerPlayerEntity p) {
        Motion.play(p, "prb_1");
        for (var ef : new ArrayList<>(p.getStatusEffects())) if (!ef.getEffectType().value().isBeneficial()) p.removeStatusEffect(ef.getEffectType());
        Tasks.later(2, () -> { for (LivingEntity t : Combat.targets(p, 2.8, 50, 2)) { Combat.hit(p, t, PALM_Q); palmFx(p.getServerWorld(), t, 0.9, false); } });
        WorldFx.glint(p.getServerWorld(), p.getPos().add(0, 1.1, 0).add(look(p).multiply(1.2)), 0.8, 0xFFF4C8);
        return true;
    }

    /** 등판 박치기: 몸을 돌려 등으로 들이받음 (가드 깨기) */
    static boolean backSlam(ServerPlayerEntity p, boolean quick) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "prb_back");
        Combat.move(p, look(p).multiply(quick ? 0.5 : 0.8).add(0, 0.02, 0));
        Tasks.later(quick ? 3 : 5, () -> {
            for (LivingEntity t : Combat.targets(p, 2.6, 60, 3)) { Combat.hit(p, t, quick ? BACK_Q : BACK); palmFx(w, t, quick ? 1.1 : 1.6, fallenP(p)); }
            WorldFx.wave(w, p.getPos().add(0, 0.05, 0), 0.3, quick ? 2.2 : 3.2, 10, 0xD8C8A8);
            WorldFx.ring(w, p.getPos().add(0, 1, 0).add(look(p).multiply(1.2)), look(p), 0.4, quick ? 1.6 : 2.4, 0.14, 8, 0xFFFFFF);
            PriestSounds.se(p, PriestSounds.PALM_BIG, 1.2f, 0.75f);
        });
        return true;
    }
    /** 공중: 몸으로 내리누름 */
    static boolean bodyPress(ServerPlayerEntity p) {
        Motion.play(p, "prb_slam");
        plunge(p, 0.3, 1.6, 16, at -> {
            Vec3d g = ground(p, at);
            for (LivingEntity t : near(p, g.add(0, 0.6, 0), 2.6)) Combat.hit(p, t, PRESS);
            WorldFx.wave(w(p), g.add(0, 0.05, 0), 0.3, 3, 10, 0xD8C8A8);
            WorldFx.puff(w(p), g.add(0, 0.2, 0), 1.2, 14, 0x9A8A7A);
            PriestSounds.se(p, PriestSounds.PALM_BIG, 1.1f, 0.7f);
        });
        return true;
    }
    static ServerWorld w(ServerPlayerEntity p) { return p.getServerWorld(); }
    /** 각성 '성광 붕권': 쌍장에서 len 칸 충격파 (len < 0 = 공중에서 아래로) */
    static boolean crush(ServerPlayerEntity p, int len) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, len < 0 ? "prb_a3" : "prb_5");
        Tasks.later(len < 0 ? 4 : 6, () -> {
            Vec3d fw = len < 0 ? new Vec3d(0, -1, 0) : look(p), o = p.getPos().add(0, len < 0 ? 0.2 : 1.1, 0);
            int L = len < 0 ? 6 : len;
            for (int k = 0; k < L; k++) {
                final int kk = k;
                Tasks.later(k, () -> {
                    Vec3d c = o.add(fw.multiply(1.2 + kk));
                    WorldFx.ring(w, c, fw, 0.4, 1.4 + kk * 0.08, 0.12, 6, 0xFFFFFF);
                    for (LivingEntity t : near(p, c, 1.6)) Combat.hit(p, t, CRUSH);
                });
            }
            fx(w, o.add(fw.multiply(1.3)), "palm:" + v(o.add(fw.multiply(1.3))) + ",1.8,9,15742010");
            dim(w, p.getPos(), 8, 0xFFFFFF, 0.25, 16);
            PriestSounds.se(p, PriestSounds.PALM_BIG, 1.4f, 0.7f);
        });
        return true;
    }

    // ═════════ 타락 ═════════
    static final Hit X_BOOM = new Hit(9f, Hit.Kind.KNOCK, 24, 0.8, 0.45, 40, false, false).noParry();
    static final Hit X_SLASH = new Hit(3f, Hit.Kind.HIT, 18, 0.3, 0, 15, false, false);
    static final Hit STICK = new Hit(1f, Hit.Kind.HIT, 10, 0, 0, 4, false, false), STICK_BOOM = new Hit(4f, Hit.Kind.KNOCK, 18, 0.6, 0.35, 15, false, false).noParry();
    static final Hit WHIP = new Hit(3.5f, Hit.Kind.KNOCK, 20, 1.1, 0.25, 20, false, false), WHIP_PULL = new Hit(2.5f, Hit.Kind.HIT, 22, 0, 0, 15, false, false);
    static final Hit WHIP_STORM = new Hit(1.8f, Hit.Kind.HIT, 14, 0, 0.1, 8, false, false).noParry(), WHIP_END = new Hit(6f, Hit.Kind.KNOCK, 26, 1.6, 0.5, 35, false, false).noParry();
    static final Hit LINE = new Hit(3f, Hit.Kind.HIT, 16, 0.2, 0, 12, false, false).noParry(), LINE_END = new Hit(7f, Hit.Kind.KNOCK, 26, 0.9, 0.45, 35, false, false).noParry();
    static final Hit BEAM_TICK = new Hit(1.4f, Hit.Kind.HIT, 10, 0.15, 0, 6, false, false).noParry(), BEAM_END = new Hit(5f, Hit.Kind.KNOCK, 24, 2.0, 0.35, 30, true, false).noParry();
    static final Hit BEAM_SHORT = new Hit(5f, Hit.Kind.KNOCK, 22, 1.4, 0.3, 25, false, false);
    static final Hit RING = new Hit(3f, Hit.Kind.AIR, 20, 0.3, 0.75, 20, false, false).noParry(), RING_TICK = new Hit(0.9f, Hit.Kind.HIT, 8, 0, 0, 0, false, false).noParry();
    static final Hit FEAST = new Hit(4f, Hit.Kind.KNOCK, 20, 1.4, 0.4, 25, false, false);

    static void blood(ServerWorld w, Vec3d c, double r, int count) { fx(w, c, "blood:" + v(c) + "," + n(r) + "," + count + ",120," + seed(w)); }
    /** 선분 o→o+d*len 에서 rad 안의 적 */
    static List<LivingEntity> onLine(ServerPlayerEntity p, Vec3d o, Vec3d d, double len, double rad) {
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity t : p.getServerWorld().getEntitiesByClass(LivingEntity.class, new Box(o, o.add(d.multiply(len))).expand(rad + 1), x -> ok(p, x))) {
            Vec3d c = t.getPos().add(0, t.getHeight() / 2, 0);
            double tt = Math.max(0, Math.min(len, c.subtract(o).dotProduct(d)));
            if (c.distanceTo(o.add(d.multiply(tt))) <= rad + t.getWidth() / 2) out.add(t);
        }
        return out;
    }
    static void whipFx(ServerPlayerEntity p, double a0, double a1, double rad, int life, int count, double spread, double pitch) {
        fx(p.getServerWorld(), p.getPos(), "whip:" + p.getId() + "," + n(a0) + "," + n(a1) + "," + n(rad) + "," + life + "," + count + "," + n(spread) + "," + n(pitch));
    }

    /** 붉은 채찍 (m 0 땅 · 1 평타 중 · 2 공중). 각성: 피의 채찍 폭풍 */
    static boolean whip(ServerPlayerEntity p, int m, boolean big) {
        ServerWorld w = p.getServerWorld();
        float yaw = p.getYaw();
        if (m == 1) {   // 낚아채기
            Motion.play(p, "prf_yank");
            int times = big ? 2 : 1;
            for (int r = 0; r < times; r++) Tasks.later(r * 7, () -> {
                whipFx(p, p.getYaw() + 25, p.getYaw() - 8, 5.5, 8, 1, 0, 0);
                Tasks.later(2, () -> {
                    for (LivingEntity t : Combat.targets(p, 5.5, 40, 1)) {
                        Combat.hit(p, t, WHIP_PULL);
                        Vec3d pull = p.getPos().add(look(p).multiply(1.4)).subtract(t.getPos());
                        Combat.move(t, pull.multiply(0.28).add(0, 0.15, 0));
                        WorldFx.ink(w, chest(t), 3, 0.8);
                    }
                    PriestSounds.se(p, PriestSounds.DARK, 0.7f, 1.4f);
                });
            });
            return true;
        }
        if (!big && m == 0) {   // 앞 200° 휩쓸기
            Motion.play(p, "prf_whip");
            Tasks.later(3, () -> whipFx(p, yaw + 100, yaw - 100, 5.5, 10, 2, 14, 0));
            Tasks.later(7, () -> {
                for (LivingEntity t : Combat.targets(p, 5.8, 100, 8)) { Combat.hit(p, t, WHIP); WorldFx.ink(w, chest(t), 3, 0.9); }
                PriestSounds.se(p, PriestSounds.DARK, 0.9f, 1.2f);
            });
            return true;
        }
        // 도는 채찍: 공중 (아래로) · 각성 폭풍
        boolean storm = big;
        double rad = storm ? 6.5 : 4.5; int life = storm ? 32 : 14;
        Motion.play(p, m == 2 ? "prb_aspin" : "prf_vortex");
        whipFx(p, yaw, yaw - (storm ? 720 : 360), rad, life, 4, 90, m == 2 ? 0.45 : 0.05);
        Vec3d c0 = m == 2 ? p.getPos().subtract(0, 1.5, 0) : p.getPos().add(0, 1, 0);
        for (int k = 4; k <= life - 2; k += 5) {
            final boolean last = k + 5 > life - 2;
            Tasks.later(k, () -> {
                Vec3d c = m == 2 ? p.getPos().subtract(0, 1.5, 0) : p.getPos().add(0, 1, 0);
                if (m == 2) Combat.move(p, new Vec3d(0, 0.04, 0));
                for (LivingEntity t : near(p, c, rad)) {
                    Combat.hit(p, t, last && storm ? WHIP_END : storm ? WHIP_STORM : WHIP);
                    if (storm && !last) { Vec3d in = p.getPos().subtract(t.getPos()).multiply(0.16); Combat.move(t, new Vec3d(in.x, 0.06, in.z)); }
                    if (last && storm) blood(w, chest(t), 1.2, 10);
                }
                PriestSounds.se(p, PriestSounds.DARK, 0.6f, 1.3f + p.getRandom().nextFloat() * 0.3f);
            });
        }
        if (storm) PriestSounds.voiceMaybe(p, "f_laugh", 0.6f);
        return true;
    }

    /** 엇갈린 붉은 선 (참고 영상: 화면을 가르는 가는 붉은 선이 엇갈린 뒤 끊기며 벰). 각성: 난무 (여덟 줄 + 한꺼번에 터짐) */
    static boolean lines(ServerPlayerEntity p, int m, boolean big) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, m == 2 ? "prb_a1" : "prf_x");
        LivingEntity aim = m == 1 ? null : m == 2 ? below(p, 10) : PriestJob.aimed(p, 16);
        Vec3d c = m == 1 ? p.getEyePos().add(look(p).multiply(2)).add(0, -0.4, 0)
                : aim != null ? chest(aim) : m == 2 ? ground(p, p.getPos().add(look(p).multiply(2))).add(0, 1, 0) : p.getEyePos().add(look(p).multiply(6)).add(0, -0.4, 0);
        int count = m == 1 ? (big ? 4 : 2) : m == 2 ? (big ? 5 : 3) : (big ? 8 : 4);
        double half = m == 1 ? 2.0 : big ? 5.5 : 4.2;
        java.util.Random rnd = new java.util.Random(seed(w));
        int lastHit = 0;
        for (int k = 0; k < count; k++) {
            double a = rnd.nextDouble() * Math.PI, tilt = m == 2 ? 0.75 + rnd.nextDouble() * 0.2 : (rnd.nextDouble() - 0.5) * 0.9;
            if (m == 1) { a = Math.toRadians(p.getYaw()); tilt = k % 2 == 0 ? 0.7 : -0.7; }   // 코앞 X: 시선에 수직인 면에서 엇갈림
            Vec3d d = new Vec3d(Math.cos(a) * Math.cos(Math.asin(Math.max(-1, Math.min(1, tilt)))), tilt, Math.sin(a) * Math.cos(Math.asin(Math.max(-1, Math.min(1, tilt))))).normalize();
            Vec3d from = c.subtract(d.multiply(half)), to = c.add(d.multiply(half));
            int delay = m == 1 ? k * 2 : 4 + k * 3, life = m == 1 ? 8 : 14;
            fx(w, c, "rline:" + v(from) + "," + v(to) + "," + life + "," + delay);
            int hitAt = delay + life - 6;
            lastHit = Math.max(lastHit, hitAt);
            Tasks.later(hitAt, () -> {
                for (LivingEntity t : onLine(p, from, d, half * 2, 0.9)) { Combat.hit(p, t, LINE); WorldFx.ink(w, chest(t), 2, 0.6); }
                PriestSounds.se(p, PriestSounds.KEY, 0.7f, 0.55f + rnd.nextFloat() * 0.2f);
            });
        }
        if (big) Tasks.later(lastHit + 3, () -> {
            for (LivingEntity t : near(p, c, half)) Combat.hit(p, t, LINE_END);
            blood(w, c, 2.2, 22);
            WorldFx.burst(w, c, new Vec3d(0, 1, 0), 2.2, 0xE0203A, 0x2A0A10);
            PriestSounds.se(p, PriestSounds.PALM_BIG, 1.2f, 0.55f);
        });
        PriestSounds.se(p, PriestSounds.DARK, 0.7f, 1.6f);
        return true;
    }

    /** 붉은 광선 (참고 영상: 굵은 붉은 빛줄기가 화면을 꿰뚫음). 각성: 대광선 */
    static boolean beam(ServerPlayerEntity p, int m, boolean big) {
        ServerWorld w = p.getServerWorld();
        if (m == 1) {
            Motion.play(p, "prf_mud");
            Tasks.later(4, () -> {
                Vec3d o = p.getEyePos().add(0, -0.35, 0).add(look(p).multiply(0.6)), d = p.getRotationVec(1f);
                double len = big ? 10 : 7;
                fx(w, o, "rbeam:" + v(o) + "," + n(d.x) + "," + n(d.y) + "," + n(d.z) + "," + n(len) + ",0.4,7");
                for (LivingEntity t : onLine(p, o, d, len, 0.9)) Combat.hit(p, t, BEAM_SHORT);
                PriestSounds.se(p, PriestSounds.DARK, 1f, 1.3f);
            });
            return true;
        }
        Motion.play(p, m == 2 ? "prb_a1" : "prf_beam");
        int charge = m == 2 ? 4 : 11;
        Vec3d hand = p.getEyePos().add(0, -0.4, 0).add(look(p).multiply(0.5));
        fx(w, hand, "palm:" + v(hand) + ",0.6," + charge + ",14680064");
        PriestSounds.se(p, PriestSounds.DARK, 0.9f, 0.7f);
        Tasks.later(charge, () -> {
            Vec3d d = p.getRotationVec(1f);
            if (m == 2) d = new Vec3d(d.x, Math.min(d.y, -0.65), d.z).normalize();
            Vec3d o = p.getEyePos().add(0, -0.35, 0).add(d.multiply(0.7));
            double len = big ? 24 : m == 2 ? 10 : 16, wd = big ? 1.0 : 0.55, rad = big ? 1.5 : 1.0;
            int life = big ? 22 : 14;
            final Vec3d fd = d;
            fx(w, o, "rbeam:" + v(o) + "," + n(d.x) + "," + n(d.y) + "," + n(d.z) + "," + n(len) + "," + n(wd) + "," + life);
            if (big) dim(w, p.getPos(), life, 0x7A0012, 0.25, 26);
            for (int k = 0; k < life; k += 3) {
                final boolean last = k + 3 >= life;
                Tasks.later(k, () -> {
                    for (LivingEntity t : onLine(p, o, fd, len, rad)) { Combat.hit(p, t, last ? BEAM_END : BEAM_TICK); if (last && big) blood(w, chest(t), 1.4, 12); }
                });
            }
            PriestSounds.se(p, PriestSounds.PALM_BIG, 1.3f, 0.5f);
            PriestSounds.se(p, PriestSounds.DARK, 1.2f, 0.6f);
        });
        if (big) PriestSounds.voiceMaybe(p, "f_laugh", 0.5f);
        return true;
    }

    /** 핏빛 장막 (참고 영상: 바닥에 붉은 불꽃 고리가 퍼지고 붉은 천이 솟음). 각성: 대장막 */
    static boolean curtain(ServerPlayerEntity p, int m, boolean big) {
        ServerWorld w = p.getServerWorld();
        if (m == 2) {
            Motion.play(p, "prb_slam");
            plunge(p, 0.15, 1.6, 16, at -> ringAt(p, ground(p, at), big ? 5.5 : 4, 40, big, false));
            return true;
        }
        if (m == 1) {
            Motion.play(p, "prf_yank");
            Tasks.later(3, () -> ringAt(p, ground(p, p.getPos()), big ? 4 : 3, 16, big, false));
            return true;
        }
        Motion.play(p, "prf_vortex");
        Tasks.later(4, () -> ringAt(p, ground(p, p.getPos()), big ? 9 : 6, 100, big, true));
        return true;
    }
    static void ringAt(ServerPlayerEntity p, Vec3d g, double r, int life, boolean big, boolean cloth) {
        ServerWorld w = p.getServerWorld();
        fx(w, g, "fring:" + v(g) + "," + n(r) + "," + life);
        if (cloth) fx(w, g, "curtain:" + v(g) + "," + n(r + 0.4) + "," + (big ? 10 : 7) + "," + (big ? "5" : "3.6") + "," + life + "," + seed(w));
        for (LivingEntity t : near(p, g.add(0, 1, 0), r)) Combat.hit(p, t, RING);
        PriestSounds.se(p, PriestSounds.MUD, 1.2f, 0.7f);
        if (life <= 20) return;
        bbc.item.Bonus.buff(p, bbc.item.Bonus.Key.TAKEN, 0.25, life);
        if (big) dim(w, g, life, 0x6A0012, 0.2, r + 2);
        for (int k = 10; k <= life; k += 10) Tasks.later(k, () -> {
            for (LivingEntity t : near(p, g.add(0, 1, 0), r)) {
                Combat.hit(p, t, RING_TICK);
                t.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 14, 1, false, true));
                if (big) p.heal(0.5f);
            }
        });
    }

    /** 악심 축제 (참고 영상의 금빛 고리 기술): 터지며 날림 + 피해 증가. 평타 중: 붉은 기운 */
    static boolean feast(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "prf_buff");
        if (m == 1) {
            fx(w, p.getPos(), "aura:" + p.getId() + ",0,120");
            bbc.item.Bonus.buff(p, bbc.item.Bonus.Key.DMG, 0.15, 120);
            p.heal(3);
            PriestSounds.se(p, PriestSounds.DARK, 0.9f, 1.1f);
            return true;
        }
        p.setHealth(Math.max(1, p.getHealth() - p.getMaxHealth() * 0.1f));   // 자신의 피와 살을 대가로
        for (int k = 0; k < 12; k++) {   // 둘레에 붉은 피의 기둥 (참고 영상의 악심 축제)
            double a = Math.PI * 2 * k / 12 + w.random.nextDouble() * 0.3, r = 1.2 + w.random.nextDouble() * 0.5;
            Vec3d g = p.getPos().add(Math.cos(a) * r, 0, Math.sin(a) * r);
            fx(w, g, "rline:" + v(g) + "," + v(g.add(0, 4 + w.random.nextDouble() * 2, 0)) + ",24," + (k % 4) * 2);
        }
        blood(w, p.getPos().add(0, 1.2, 0), 1.0, 10);
        Tasks.later(6, () -> {
            fx(w, p.getPos(), "aura:" + p.getId() + ",1,30");
            fx(w, p.getPos(), "aura:" + p.getId() + ",0,200");
            for (LivingEntity t : near(p, p.getPos().add(0, 1, 0), 4.2)) Combat.hit(p, t, FEAST);
            bbc.item.Bonus.buff(p, bbc.item.Bonus.Key.DMG, 0.25, 200);
            WorldFx.flash(w, p.getEyePos(), 2);
            PriestSounds.se(p, PriestSounds.PALM_BIG, 1.1f, 0.8f);
        });
        PriestSounds.voiceMaybe(p, "f_laugh", 0.5f);
        return true;
    }

    // ═════════ 타락 기본 기술 (각성 전) ═════════
    static final Hit FB_PALM = new Hit(6.5f, Hit.Kind.KNOCK, 28, 1.9, 0.4, 40, true, false), FB_SLASH = new Hit(4.5f, Hit.Kind.HIT, 22, 0.15, 0.05, 20, false, false);
    static final Hit FB_SHOT = new Hit(3.2f, Hit.Kind.HIT, 14, 0.25, 0.05, 12, false, false), FB_SMASH = new Hit(6f, Hit.Kind.DOWN, 30, 0.5, 0.3, 30, true, false);
    static final Hit FB_BURST = new Hit(5.5f, Hit.Kind.KNOCK, 26, 2.3, 0.45, 36, true, false), FB_JAB = new Hit(2.2f, Hit.Kind.HIT, 14, 0.08, 0, 10, false, false);
    static final Hit FB_KICK = new Hit(5f, Hit.Kind.KNOCK, 26, 1.7, 0.35, 34, true, false);
    private static void trail(ServerWorld w, Vec3d a, Vec3d b, int life) { fx(w, a, "dtrail:" + v(a) + "," + v(b) + "," + life + "," + seed(w)); }
    /** 손바닥 일격 효과: 붉은 터짐 + 앞으로 퍼지는 충격 고리 셋 (참고 영상 2:09) */
    private static void palmBlast(ServerWorld w, ServerPlayerEntity p, Vec3d c, double size) {
        Vec3d fw = look(p);
        fx(w, c, "impact:" + v(c) + "," + n(fw.x) + "," + n(fw.y) + "," + n(fw.z) + "," + n(size));
        for (int k = 0; k < 3; k++) { final int kk = k; Tasks.later(k * 2, () -> WorldFx.ring(w, c.add(fw.multiply(0.4 + kk * 0.5)), fw, 0.2, (0.9 + kk * 0.35) * size, 0.08, 9, kk == 0 ? 0xFFD0D8 : 0xE0203A)); }
        WorldFx.sparks(w, c, 0.5 * size, 8, 6, 0xFF3A4A);
        PriestSounds.se(p, PriestSounds.PALM_BIG, 1.0f, 0.75f + w.random.nextFloat() * 0.15f);
    }
    /** 적혈 돌진장 */
    static boolean fDashPalm(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        if (m == 1) {   // 그 자리에서 손바닥
            Motion.play(p, "prfb_palm");
            Tasks.later(4, () -> { for (LivingEntity t : Combat.targets(p, 2.8, 70, 3)) { Combat.hit(p, t, FB_PALM); blood(w, chest(t), 0.5, 5); } palmBlast(w, p, p.getEyePos().subtract(0, 0.3, 0).add(look(p).multiply(1.3)), 0.8); });
            return true;
        }
        if (m == 2) {   // 공중: 아래로 내리꽂는 손바닥
            Motion.play(p, "prfb_leap");
            plunge(p, 0.25, 1.3, 12, at -> {
                Vec3d g = ground(p, at);
                for (LivingEntity t : near(p, g.add(0, 1, 0), 2.8)) Combat.hit(p, t, FB_SMASH);
                palmBlast(w, p, g.add(0, 0.3, 0), 0.9);
                fx(w, g, "crater:" + v(g) + ",0,1,0,1.6,80," + seed(w));
            });
            return true;
        }
        Motion.play(p, "prfb_dash");
        Vec3d from = p.getPos();
        dash(p, 2, 9, 1.0, (t, st) -> {
            Combat.move(p, Vec3d.ZERO);
            trail(w, st, p.getPos(), 14);
            Motion.play(p, "prfb_palm");
            Tasks.later(4, () -> {
                for (LivingEntity x : Combat.targets(p, 3.0, 70, 3)) { Combat.hit(p, x, FB_PALM); blood(w, chest(x), 0.8, 8); }
                palmBlast(w, p, p.getEyePos().subtract(0, 0.3, 0).add(look(p).multiply(1.3)), 1.1);
            });
        });
        return true;
    }
    /** 엇갈린 일섬: 앞 적을 꿰뚫고 지나감 → 6틱 뒤 지나간 자리에 붉은 X */
    static boolean fPass(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        if (m == 1) return xSlash(p, 1);
        if (m == 2) return redX(p, 1, true);
        Motion.play(p, "prfb_pass");
        Vec3d from = p.getPos(), fw = look(p), flat = new Vec3d(fw.x, 0, fw.z).normalize();
        Vec3d to = from;
        for (double d = 0.5; d <= 5.0; d += 0.5) {   // 막히기 전까지 5칸
            Vec3d c = from.add(flat.multiply(d));
            if (!w.isSpaceEmpty(p, p.getBoundingBox().offset(c.subtract(p.getPos())))) break;
            to = c;
        }
        final Vec3d end = to;
        List<LivingEntity> path = new ArrayList<>();
        for (LivingEntity t : near(p, from.lerp(end, 0.5).add(0, 1, 0), 3.2)) {
            Vec3d rel = t.getPos().subtract(from); double along = rel.dotProduct(flat);
            if (along > -0.5 && along < from.distanceTo(end) + 1 && rel.subtract(flat.multiply(along)).horizontalLength() < 1.4) path.add(t);
        }
        Tasks.later(4, () -> {
            p.networkHandler.requestTeleport(end.x, end.y, end.z, p.getYaw(), p.getPitch());
            trail(w, from, end, 16);
            PriestSounds.se(p, PriestSounds.KEY, 1.0f, 0.6f);
        });
        Tasks.later(10, () -> {   // 지나간 자리에 붉은 X 두 줄
            Vec3d c = from.lerp(end, 0.55).add(0, 1.2, 0), side = new Vec3d(-flat.z, 0, flat.x);
            for (int k = 0; k < 2; k++) {
                Vec3d dg = side.multiply(k == 0 ? 2.2 : -2.2).add(0, 1.6, 0).add(flat.multiply(0.6));
                fx(w, c.add(dg), "rline:" + v(c.add(dg)) + "," + v(c.subtract(dg)) + ",12," + k * 2);
            }
            for (LivingEntity t : path) { if (!t.isAlive()) continue; Combat.hit(p, t, FB_SLASH); blood(w, chest(t), 0.9, 10); WorldFx.ink(w, chest(t), 3, 0.8); }
            PriestSounds.se(p, PriestSounds.PALM_BIG, 0.9f, 1.2f);
        });
        return true;
    }
    /** 핏방울 탄환: 손끝으로 튕기는 붉은 핏방울 (16칸, 처음 닿는 적) */
    static boolean fShots(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        int n = m == 1 ? 1 : 3;
        Motion.play(p, "prfb_shot");
        for (int k = 0; k < n; k++) {
            Tasks.later(3 + k * 3, () -> {
                Vec3d dir = look(p);
                if (m == 2) dir = new Vec3d(dir.x * 0.5, -0.85, dir.z * 0.5).normalize();
                dir = dir.add((w.random.nextDouble() - 0.5) * 0.04, (w.random.nextDouble() - 0.5) * 0.03, (w.random.nextDouble() - 0.5) * 0.04).normalize();
                Vec3d from = p.getEyePos().subtract(0, 0.25, 0).add(look(p).multiply(0.6));
                Vec3d end = from.add(dir.multiply(16));
                var bh = w.raycast(new net.minecraft.world.RaycastContext(from, end, net.minecraft.world.RaycastContext.ShapeType.COLLIDER, net.minecraft.world.RaycastContext.FluidHandling.NONE, p));
                if (bh.getType() != net.minecraft.util.hit.HitResult.Type.MISS) end = bh.getPos();
                LivingEntity hit = null; double best = 1e9;
                for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, new Box(from, end).expand(1), x -> ok(p, x))) {
                    var o = t.getBoundingBox().expand(0.3).raycast(from, end);
                    if (o.isPresent() && o.get().distanceTo(from) < best) { best = o.get().distanceTo(from); hit = t; }
                }
                if (hit != null) end = from.add(dir.multiply(best));
                fx(w, from, "rline:" + v(from) + "," + v(end) + ",5,0");
                WorldFx.sparks(w, from, 0.15, 3, 4, 0xFF5060);
                if (hit != null) {
                    Combat.hit(p, hit, FB_SHOT);
                    Vec3d c = end;
                    fx(w, c, "impact:" + v(c) + "," + n(dir.x) + "," + n(dir.y) + "," + n(dir.z) + ",0.45");
                    blood(w, c, 0.5, 5);
                } else WorldFx.puff(w, end, 0.2, 4, 0x8A1020);
                PriestSounds.se(p, PriestSounds.KEY, 0.7f, 1.4f + w.random.nextFloat() * 0.2f);
            });
        }
        return true;
    }
    /** 도약 강타 */
    static boolean fLeap(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        java.util.function.Consumer<Vec3d> land = at -> {
            Vec3d g = ground(p, at);
            double r = m == 1 ? 2.4 : 3.5;
            for (LivingEntity t : near(p, g.add(0, 1, 0), r)) { Combat.hit(p, t, FB_SMASH); blood(w, chest(t), 0.5, 5); }
            fx(w, g, "crater:" + v(g) + ",0,1,0," + n(r * 0.7) + ",120," + seed(w));
            rocks(p, g, m == 1 ? 6 : 12, 0.7, 0);
            fx(w, g, "impact:" + v(g.add(0, 0.4, 0)) + ",0,-1,0," + (m == 1 ? "0.7" : "1.2"));
            bbc.combat.Fx.shakeAround(w, g, 12, m == 1 ? 0.3f : 0.6f);
            PriestSounds.se(p, PriestSounds.ROCK, 1.2f, 0.8f);
        };
        if (m == 1) { Motion.play(p, "prfb_palm"); Tasks.later(4, () -> land.accept(p.getPos())); return true; }
        Motion.play(p, "prfb_leap");
        if (m == 2) { Tasks.later(10, () -> plunge(p, 0.2, 1.5, 12, land)); return true; }
        Tasks.later(4, () -> Combat.move(p, new Vec3d(look(p).x * 0.45, 1.05, look(p).z * 0.45)));
        Tasks.later(12, () -> plunge(p, 0.35, 1.6, 12, land));
        return true;
    }
    /** 피의 발경: 두 손바닥 — 앞 부채꼴 핏빛 폭발 */
    static boolean fBurst(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "prfb_burst");
        double reach = m == 1 ? 2.8 : 4.0;
        Tasks.later(6, () -> {
            Vec3d fw = m == 2 ? new Vec3d(look(p).x * 0.4, -0.9, look(p).z * 0.4).normalize() : look(p);
            Vec3d c = p.getEyePos().subtract(0, 0.4, 0).add(fw.multiply(1.2));
            for (LivingEntity t : Combat.targets(p, reach, 80, 5)) { Combat.hit(p, t, FB_BURST); blood(w, chest(t), 1.0, 10); }
            WorldFx.burst(w, c, fw, reach * 0.55, 0xE0203A, 0x2A0A10);
            fx(w, c, "impact:" + v(c) + "," + n(fw.x) + "," + n(fw.y) + "," + n(fw.z) + "," + (m == 1 ? "0.8" : "1.3"));
            blood(w, c.add(fw.multiply(1.5)), 1.4, 16);
            PriestSounds.se(p, PriestSounds.PALM_BIG, 1.2f, 0.65f);
        });
        return true;
    }
    /** 붉은 연격: 손바닥 연타 (4틱마다, 잔상) → 돌려차기 */
    static boolean fFlurry(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        boolean quick = m != 0;
        int n = quick ? 3 : 5;
        Motion.play(p, quick ? "prfb_flurry_s" : "prfb_flurry");
        for (int k = 0; k < n; k++) {
            final int kk = k;
            Tasks.later(3 + k * 4, () -> {
                Combat.move(p, look(p).multiply(0.3));
                Vec3d c = p.getEyePos().subtract(0, 0.35, 0).add(look(p).multiply(1.2));
                Vec3d side = new Vec3d(-look(p).z, 0, look(p).x).multiply(kk % 2 == 0 ? 1.0 : -1.0);   // 손바닥 앞에 길고 가는 붉은 베기 선 (게임 촬영: 짧고 굵어 분홍 막대로 보였음)
                Vec3d cc = c.add(look(p).multiply(0.5));
                fx(w, cc, "rline:" + v(cc.add(side).add(0, 0.7, 0)) + "," + v(cc.subtract(side).subtract(0, 0.7, 0)) + ",6,0,0.45");
                for (LivingEntity t : Combat.targets(p, 2.7, 70, 3)) { Combat.hit(p, t, FB_JAB); palmFx(w, t, 0.6, true); }
                PriestSounds.se(p, PriestSounds.PALM, 0.8f, 1.0f + kk * 0.05f);
            });
        }
        if (!quick) Tasks.later(23, () -> {
            for (LivingEntity t : Combat.targets(p, 3.0, 120, 4)) { Combat.hit(p, t, FB_KICK); blood(w, chest(t), 0.8, 8); }
            WorldFx.ring(w, p.getPos().add(0, 1.0, 0), new Vec3d(0, 1, 0), 0.5, 2.6, 0.1, 10, 0xE0203A);
            PriestSounds.se(p, PriestSounds.PALM_BIG, 1.0f, 0.9f);
        });
        return true;
    }

    /** 죽지 않는 자 (참고 영상의 푸른 번개 · 육각 방패 기술): 12초 받는 피해 −40%, 한 번은 죽지 않음 */
    private static final java.util.Map<java.util.UUID, Long> GUTS = new java.util.HashMap<>();
    static boolean undying(ServerPlayerEntity p) {
        Motion.play(p, "prf_buff");
        fx(p.getServerWorld(), p.getPos(), "aura:" + p.getId() + ",2,240");
        bbc.item.Bonus.buff(p, bbc.item.Bonus.Key.TAKEN, 0.4, 240);
        GUTS.put(p.getUuid(), Combat.now() + 240);
        WorldFx.ring(p.getServerWorld(), p.getPos().add(0, 1, 0), new Vec3d(0, 1, 0), 0.4, 2.0, 0.1, 12, 0x8CC8FF);
        PriestSounds.se(p, PriestSounds.KEY, 1.1f, 1.6f);
        JobSkills.bar(p, "✝ 죽지 않는 자 — 12초 동안 한 번은 버팀", Formatting.AQUA);
        return true;
    }
    /** 죽을 피해를 받았을 때: 버팀이 남았으면 체력 30% 로 (PriestJob 에서 ALLOW_DEATH) */
    public static boolean guts(ServerPlayerEntity p) {
        Long u = GUTS.get(p.getUuid());
        if (u == null || Combat.now() > u) return false;
        GUTS.remove(p.getUuid());
        p.setHealth(p.getMaxHealth() * 0.3f);
        fx(p.getServerWorld(), p.getPos(), "aura:" + p.getId() + ",2,30");
        WorldFx.flash(p.getServerWorld(), p.getEyePos(), 2);
        PriestSounds.voice(p, "f_laugh");
        JobSkills.bar(p, "✝ 죽지 않았다", Formatting.AQUA);
        return true;
    }

    /** 붉은 낙인: n 명까지 엑스자 → 1.3초 뒤 폭발 (공중: 아래 적들) */
    static boolean redX(ServerPlayerEntity p, int count, boolean air) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, air ? "prb_a1" : "prf_x");
        Tasks.later(air ? 3 : 8, () -> {
            List<LivingEntity> ts = new ArrayList<>();
            if (count == 1) { LivingEntity t = air ? below(p, 10) : PriestJob.aimed(p, 14); if (t != null) ts.add(t); }
            else { ts.addAll(near(p, air ? p.getPos().subtract(0, 4, 0) : p.getPos(), 16)); ts.sort((a, b) -> Double.compare(a.squaredDistanceTo(p), b.squaredDistanceTo(p))); }
            if (ts.isEmpty()) { JobSkills.bar(p, "낙인을 찍을 대상이 없다", Formatting.DARK_RED); return; }
            for (int i = 0; i < Math.min(count, ts.size()); i++) {
                LivingEntity t = ts.get(i);
                fx(w, chest(t), "xmark:" + v(chest(t)) + ",0.9,28");
                Tasks.later(26, () -> {
                    if (!t.isAlive() || t.squaredDistanceTo(p) > 24 * 24) return;
                    Combat.hit(p, t, X_BOOM);
                    p.heal(4);
                    Vec3d c = chest(t);
                    WorldFx.burst(w, c, new Vec3d(0, 1, 0), 1.8, 0xE0203A, 0x2A0A10);
                    WorldFx.ink(w, c, 5, 1.2);
                    fx(w, t.getPos(), "plume:" + v(t.getPos()) + ",2.0,1.0,14,13643306," + seed(w));
                    PriestSounds.se(p, PriestSounds.PALM_BIG, 1f, 0.6f);
                });
            }
            PriestSounds.se(p, PriestSounds.KEY, 0.8f, 0.6f);
        });
        return true;
    }
    /** 평타 중: 코앞에서 엑스자로 바로 벰 (times 번) */
    static boolean xSlash(ServerPlayerEntity p, int times) {
        ServerWorld w = p.getServerWorld();
        for (int r = 0; r < times; r++) {
            Tasks.later(r * 8, () -> {
                Motion.play(p, "prf_x");
                Tasks.later(4, () -> {
                    Vec3d c = p.getPos().add(0, 1.2, 0).add(look(p).multiply(1.6));
                    fx(w, c, "xmark:" + v(c) + ",0.8,8");
                    for (LivingEntity t : Combat.targets(p, 2.8, 60, 3)) { Combat.hit(p, t, X_SLASH); WorldFx.ink(w, chest(t), 2, 0.7); }
                    PriestSounds.se(p, PriestSounds.KEY, 0.9f, 0.7f);
                });
            });
        }
        return true;
    }

    /** 저주받은 흑건: 검은 흑건 n — 박힌 자리가 1초 뒤 진흙으로 터짐. 각성(땅): 하늘에서 열 자루 */
    static boolean curseKeys(ServerPlayerEntity p, int n, int mode, boolean big) {
        ServerWorld w = p.getServerWorld();
        if (big && mode == 0) {   // 흑건 폭우 · 저주
            Motion.play(p, "pr_throw");
            PriestJob.hkeys(p, 4, 3, true, 2);
            LivingEntity aim = PriestJob.aimed(p, 14);
            Vec3d c = aim != null ? aim.getPos() : p.getPos().add(look(p).multiply(6));
            for (int k = 0; k < 10; k++) {
                final int kk = k;
                Tasks.later(4 + k * 3, () -> {
                    double a = kk * 2.4, r = 0.5 + (kk % 4) * 1.4;
                    Vec3d hit = ground(p, c.add(Math.cos(a) * r, 0, Math.sin(a) * r)), from = hit.add(0.6, 9, 0.4);
                    Vec3d d = hit.subtract(from).normalize();
                    fx(w, from, "bkeys:" + v(from) + "," + n(d.x) + "," + n(d.y) + "," + n(d.z) + ",1,0," + n(hit.distanceTo(from)) + ",4");
                    Tasks.later(18, () -> { for (LivingEntity t : near(p, hit.add(0, 0.8, 0), 1.8)) Combat.hit(p, t, STICK_BOOM); WorldFx.ink(w, hit.add(0, 0.5, 0), 3, 1); fx(w, hit, "plume:" + v(hit) + ",1.6,0.8,12,11546666," + seed(w)); PriestSounds.se(p, PriestSounds.MUD, 0.7f, 1.2f); });
                });
            }
            return true;
        }
        Motion.play(p, mode == 2 ? "prb_a1" : mode == 1 ? "prb_1" : "pr_throw");
        PriestJob.hkeys(p, mode == 0 ? 5 : 2, Math.min(n, 3), true, 0);
        Tasks.later(mode == 0 ? 5 : 2, () -> {
            Vec3d d = p.getRotationVec(1f);
            if (mode == 2) { d = new Vec3d(d.x, Math.min(d.y, -0.6), d.z).normalize(); Combat.move(p, new Vec3d(0, 0.25, 0)); }
            throwKeys(p, d, n, mode == 1 ? 0.12 : 0.2, 12, true);
        });
        return true;
    }
    static void curseStick(ServerPlayerEntity p, LivingEntity t) {
        Combat.hit(p, t, STICK);
        Tasks.later(20, () -> {
            if (!t.isAlive()) return;
            Combat.hit(p, t, STICK_BOOM);
            WorldFx.ink(p.getServerWorld(), chest(t), 3, 1);
            fx(p.getServerWorld(), t.getPos(), "plume:" + v(t.getPos()) + ",1.6,0.8,12,11546666," + seed(p.getServerWorld()));
            PriestSounds.se(p, PriestSounds.MUD, 0.8f, 1.2f);
        });
    }

    // ═════════ 체술 각성 '주먹뿐' (참고: 받은 마지막 싸움 장면) ═════════
    // 모든 걸 내려놓음: 가슴의 십자가를 뜯어 던지고 맨주먹으로만. 4분 30초 동안 최대 체력 +200% · 받는 피해 −50% · 이동 속도 +35% · 평타 피해 +100%,
    // 기술은 연계 기술 '멱살 난타' 하나뿐. 패시브 '버팀': 한 번은 죽지 않고 일어섬 (컷신) → 그 뒤로 각성기 '최후의 일격' (컷신).
    // 끝나면 쓰러져 죽음. 테마곡은 음성팩에 (priest.fist_theme)
    public static final int FIST_TIME = 5400;
    static final JobSkills.Skill FIST_COMBO = new JobSkills.Skill("멱살 난타", "난타", 3, 18, 5, "멱살을 잡고 주먹 셋 → 크게 휘둘러 내리침 · 평타 중: 맞받아치기 (엇갈리는 큰 주먹) · 공중: 두 주먹으로 내리침");
    static final bbc.combat.Weapon.M1Profile M1_FIST = new bbc.combat.Weapon.M1Profile(5, 3, 2, 1.0f, 0.15, "prk_", 6);
    static final Hit FIST_PUNCH = new Hit(2.6f, Hit.Kind.HIT, 18, 0.05, 0, 12, false, false), FIST_HAY = new Hit(8f, Hit.Kind.KNOCK, 30, 1.8, 0.45, 45, true, false);
    static final Hit FIST_COUNTER = new Hit(7f, Hit.Kind.KNOCK, 28, 1.5, 0.35, 40, true, false), FIST_HAMMER = new Hit(6f, Hit.Kind.DOWN, 30, 0.3, -0.8, 30, true, false);
    private static final java.util.Map<java.util.UUID, Long> FIST = new java.util.HashMap<>(), DYING = new java.util.HashMap<>(), TAUNT = new java.util.HashMap<>();
    private static final java.util.Set<java.util.UUID> MUSIC = new java.util.HashSet<>(), REVIVED = new java.util.HashSet<>();
    public static boolean revived(ServerPlayerEntity p) { return REVIVED.contains(p.getUuid()); }
    public static boolean fist(ServerPlayerEntity p) { return FIST.containsKey(p.getUuid()); }
    static boolean fistAny(ServerPlayerEntity p) { return FIST.containsKey(p.getUuid()) || DYING.containsKey(p.getUuid()); }

    static final int AWAKE_CUT = 1484;   // 각성 컷신 길이: 받은 장면 1.6~77.45초 ('에미야 시로' 49.0~50.6 만 뺌). 틱 = (초-1.6)×20, 50.6초 뒤는 (초-3.3)×20
    static final double AWAKE_GAP = 4.0; // 마주 선 거리
    /** 유물 '진흙' 을 장착한 체술 대행자만 '주먹뿐' */
    public static boolean mud(PlayerData.Entry e) { for (int i = 0; i < bbc.item.Relic.SLOTS; i++) if (bbc.item.Relic.slot(e, i) == bbc.item.Relic.MUD) return true; return false; }
    /** 각성 상대: 바라보는 적 (12칸) → 없으면 가장 가까운 적 (10칸) */
    static LivingEntity awakeTarget(ServerPlayerEntity p) {
        LivingEntity t = PriestJob.aimed(p, 12);
        return t != null ? t : closest(p, 10);
    }
    /**
     * 각성 '주먹뿐' — 상대 하나를 정해 앞 4칸에 마주 세우고, 받은 각성 장면 그대로 (1484틱):
     * 가슴의 십자가 → 등 돌려 웃옷을 벗음 → 상대 (시작은 제로) → 십자가를 건 채 섬 → 떨어지는 웃옷 → 멀리 붉은 들판의 둘 → 옆얼굴 → 상대 (사랑 좋아하시네) →
     * 땅 · 하늘 → 앞: 대사 · 십자가를 뜯어 옆으로 → 옆얼굴 → 상대 얼굴 → 손을 펴 떨어뜨림 → 땅에 닿음 → 상대가 소리침 → 신부 얼굴 (여기서 끝 — 싸움은 직접)
     */
    static void fistAwaken(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        LivingEntity tg = awakeTarget(p);
        FIST.put(p.getUuid(), Combat.now() + FIST_TIME + AWAKE_CUT);
        Awaken.extend(p, FIST_TIME + AWAKE_CUT - Awaken.DURATION);   // 컷신 동안은 시간이 줄지 않게
        Combat.invuln(p, AWAKE_CUT + 6);
        Combat.afterSkill(p, AWAKE_CUT);
        REVIVED.remove(p.getUuid());
        TALK_AT.remove(p.getUuid());
        PriestSounds.quiet(p);
        List<ServerPlayerEntity> vs = viewers(p, tg);
        Vec3d fw0 = look(p);
        Vec3d fw = new Vec3d(fw0.x, 0, fw0.z).lengthSquared() < 1e-4 ? new Vec3d(0, 0, 1) : new Vec3d(fw0.x, 0, fw0.z).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-fw.x, fw.z));
        p.setYaw(yaw); p.setHeadYaw(yaw); p.setBodyYaw(yaw);
        Vec3d start = p.getPos();
        Vec3d[] me = {start};
        Vec3d spot = start.add(fw.multiply(AWAKE_GAP));
        Vec3d[] hold = {tg != null && w.isSpaceEmpty(tg, tg.getBoundingBox().offset(spot.subtract(tg.getPos()))) ? spot : tg != null ? tg.getPos() : spot};
        if (tg != null) Combat.invuln(tg, AWAKE_CUT);
        cut(vs, "prk_awaken", p, tg);
        scene(vs, "awaken");
        Motion.play(p, "prk_awaken");
        if (tg instanceof ServerPlayerEntity tp) Motion.play(tp, "prk_awaken_foe");
        // 자막 (음성팩 언어 파일) — 영상의 대사 시각 그대로
        int[][] subAt = {{8, 92}, {120, 96}, {228, 56}, {304, 116}, {508, 46}, {556, 78}, {636, 60}, {706, 56}, {766, 60}, {852, 36}, {906, 38}, {960, 78}, {1060, 100}};
        String[] subKey = {"aw1", "aw2", "aw_s1", "aw3", "aw4", "aw5", "aw6", "aw7", "aw8", "aw_s2", "aw9", "aw11", "aw12"};
        for (int i = 0; i < subKey.length; i++) sub(vs, subKey[i], subAt[i][0], subAt[i][1]);
        for (LivingEntity t : near(p, p.getPos().add(0, 1, 0), 8)) {   // 상대 말고는 멀리
            if (t == tg) continue;
            Vec3d out = t.getPos().subtract(p.getPos()).normalize().multiply(1.5); Combat.move(t, new Vec3d(out.x, 0.4, out.z));
        }
        fistBuffs(p);
        float tyaw = yaw + 180;
        for (int i = 0; i < AWAKE_CUT; i++) {
            final int k = i;
            Tasks.later(i, () -> {
                if (k % 2 == 0 && p.isAlive() && fist(p)) { p.networkHandler.requestTeleport(me[0].x, me[0].y, me[0].z, yaw, 0); p.setVelocity(0, 0, 0); }
                if (tg != null && tg.isAlive() && k < AWAKE_CUT - 2) {
                    hold(tg, hold[0]);
                    tg.setYaw(tyaw); tg.setHeadYaw(tyaw); tg.setBodyYaw(tyaw);
                    if (tg instanceof ServerPlayerEntity tp && k % 2 == 0) tp.networkHandler.requestTeleport(hold[0].x, hold[0].y, hold[0].z, tyaw, 0);
                }
            });
        }
        Vec3d mid = start.add(fw.multiply(AWAKE_GAP / 2));
        fx(w, mid, "backdrop:" + v(mid) + "," + AWAKE_CUT + "," + seed(w));   // 둘레로 번지는 붉은 · 분홍 빛 연기 (영상의 배경)
        Tasks.later(10, () -> WorldFx.sparks(w, start.add(fw.multiply(0.2)).add(0, 1.3, 0), 0.05, 3, 4, 0xFFD070));   // 가슴의 십자가가 반짝
        Tasks.later(30, () -> { if (fist(p)) p.setHealth(p.getMaxHealth()); });   // 늘어난 체력까지 가득
        Tasks.later(430, () -> {   // 벗은 웃옷이 등 뒤로 떨어짐 (영상 23~26초 컷)
            Vec3d at = start.add(fw.multiply(-0.35)).add(0, 1.45, 0);
            fx(w, at, "coatdrop:" + v(at) + "," + n(yaw) + "," + seed(w));
        });
        Vec3d right = new Vec3d(-fw.z, 0, fw.x);   // 몸의 오른쪽
        Tasks.later(1344, () -> {   // 옆으로 내민 오른손을 펴서 떨어뜨림 (천천히)
            Vec3d hand = start.add(right.multiply(0.95)).add(fw.multiply(0.25)).add(0, 1.1, 0);
            fx(w, hand, "crossdrop:" + v(hand) + "," + seed(w) + ",1");
        });
        Tasks.later(1398, () -> WorldFx.puff(w, ground(p, start.add(right.multiply(0.95))).add(0, 0.05, 0), 0.25, 8, 0x8A4050));
        Tasks.later(1456, () -> { fx(w, p.getPos(), "aura:" + p.getId() + ",0,60"); fx(w, p.getPos(), "heartwound:" + p.getId() + ",40"); });
        Tasks.later(AWAKE_CUT, () -> { if (fist(p)) music(p, true); });
        Tasks.later(AWAKE_CUT + 2, () -> JobSkills.bar(p, "✝ 주먹뿐 — 4분 30초 · 체력 +200% · 받는 피해 −50% · 평타 피해 +100% · 이동 +35%, 기술은 '멱살 난타' 하나. 한 번은 버티고 일어서지만, 끝나면 쓰러진다", Formatting.DARK_RED));
    }
    /** 주먹뿐 싸움 중 대사: 참고 싸움 장면의 신부 대사 중 그냥 나와도 어색하지 않은 셋만 (성가신 몸 · 인간이란 · 선인의 변덕) (가끔, 말하는 중이면 건너뜀) */
    private static final String[] FIST_LINES = {"fk1", "fk3", "fk4"};
    private static final java.util.Map<java.util.UUID, Integer> TALK_AT = new java.util.HashMap<>();
    static void fistTalk(ServerPlayerEntity p) {
        if (PriestSounds.talking(p)) return;
        int n = TALK_AT.getOrDefault(p.getUuid(), 0);
        TALK_AT.put(p.getUuid(), (n + 1) % FIST_LINES.length);
        PriestSounds.voice(p, FIST_LINES[n]);
    }
    /** 주먹뿐 기합 (흥 · 흥 · 자 — 말하는 중이면 안 끊음) */
    static void fistGrunt(ServerPlayerEntity p) { PriestSounds.voice(p, "kiai"); }
    /**
     * 타락 각성 (382틱 = 참고 보구 장면 39.9~59.0초 그대로, 틱 = (초-39.9)×20):
     * 흰 빛 → 앞: 두 팔을 벌림 → 가슴 · 팔의 성흔 → 붉은 바탕에 더 활짝 → 검은 진흙에 잠김 → 진흙에서 세 머리 뱀 (악룡) → 휘감아 도는 뱀 · 붉은 고리 →
     * 검은 해 → 머리 뒤로 빠지며 → 등: 검은 해 아래 두 팔을 펼침 → 붉은 빛줄기가 모임 → 붉게 · 하얗게 터짐
     */
    static final int FALL_CUT = 382;
    static void fallAwaken(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Awaken.extend(p, FALL_CUT);   // 컷신 동안은 시간이 줄지 않게
        Combat.invuln(p, FALL_CUT + 6);
        Combat.afterSkill(p, FALL_CUT);
        PriestSounds.quiet(p);
        List<ServerPlayerEntity> vs = List.of(p);
        Vec3d fw0 = look(p);
        Vec3d fw = new Vec3d(fw0.x, 0, fw0.z).lengthSquared() < 1e-4 ? new Vec3d(0, 0, 1) : new Vec3d(fw0.x, 0, fw0.z).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-fw.x, fw.z));
        Vec3d start = p.getPos();
        cut(vs, "prf_awaken", p, null);
        scene(vs, "fall_awaken");
        sub(vs, "f_np1", 62, 42); sub(vs, "f_np2", 132, 86); sub(vs, "f_np3", 222, 62); sub(vs, "f_np4", 302, 72);   // 보구 영창 자막 (영상 시각 그대로)
        Motion.play(p, "prf_awaken");
        for (LivingEntity t : near(p, p.getPos().add(0, 1, 0), 8)) { Vec3d out = t.getPos().subtract(p.getPos()).normalize().multiply(1.5); Combat.move(t, new Vec3d(out.x, 0.4, out.z)); }
        for (int i = 0; i < FALL_CUT; i += 2) Tasks.later(i, () -> { if (p.isAlive()) { p.networkHandler.requestTeleport(start.x, start.y, start.z, yaw, 0); p.setVelocity(0, 0, 0); } });
        Vec3d sun = start.add(0, 9, 0).add(fw.multiply(1.0));
        dim(w, start, 16, 0xFFFFFF, 0.8, 18);                                   // 흰 빛에서 시작
        Tasks.later(14, () -> { dim(w, start, 96, 0x8A0010, 0.32, 20); fx(w, start, "stigma:" + p.getId() + "," + (FALL_CUT + 40)); });
        Tasks.later(18, () -> WorldFx.flash(w, p.getEyePos(), 2.5));
        Tasks.later(82, () -> {   // 검은 진흙에 잠김
            Vec3d g = ground(p, start);
            fx(w, g, "pool:" + v(g) + ",5,300," + seed(w));
            fx(w, g, "pillar:" + v(g) + ",6,1.6,60");
            WorldFx.ink(w, start.add(0, 1, 0), 14, 2.0);
            dim(w, start, 60, 0x200006, 0.45, 20);
            PriestSounds.se(p, PriestSounds.MUD, 1.3f, 0.6f);
        });
        Tasks.later(118, () -> fx(w, ground(p, start.subtract(fw.multiply(2.5))), "demon:" + v(ground(p, start.subtract(fw.multiply(2.5)))) + ",13,110"));   // 진흙에서 솟는 세 머리 악룡
        Tasks.later(160, () -> { fx(w, ground(p, start), "serpent:" + v(ground(p, start)) + ",5,70"); fx(w, start.add(0, 1.2, 0), "fring:" + v(ground(p, start)) + ",6,60"); });
        Tasks.later(200, () -> fx(w, sun, "eclipse:" + v(sun) + ",3.0," + (FALL_CUT - 200 + 20)));   // 검은 해
        Tasks.later(222, () -> dim(w, start, 130, 0x9A0010, 0.35, 22));
        Tasks.later(292, () -> fx(w, start, "bwing:" + p.getId() + "," + (FALL_CUT - 292 + 100)));   // 등 뒤로 펼쳐지는 피의 날개 (받은 그림)
        Tasks.later(330, () -> { bbc.combat.Fx.shakeAround(w, start, 12, 0.4f); for (int k = 0; k < 10; k++) { double a = k * 0.628; Vec3d o = start.add(Math.cos(a) * 9, 4 + (k % 3), Math.sin(a) * 9); fx(w, o, "rline:" + v(o) + "," + v(sun) + ",26," + k); } });
        Tasks.later(356, () -> dim(w, start, 16, 0xE00010, 0.85, 22));       // 붉게
        Tasks.later(370, () -> dim(w, start, 16, 0xFFFFFF, 0.9, 22));       // 하얗게
        Tasks.later(FALL_CUT, () -> {
            if (!p.isAlive()) return;
            fx(w, p.getPos(), "aura:" + p.getId() + ",0,60");
            if (Awaken.active(p)) music(p, "priest.fall_theme");
            JobSkills.bar(p, "✝ 넘쳐흐르는 암흑심장 — 피해 ×1.25 · 기술이 바뀜 (특수 기술)", Formatting.DARK_RED);
        });
    }
    /** 타락 각성이 끝남: 배경음 끔 */
    static void fallEnd(ServerPlayerEntity p) { music(p, (String) null); }
    /** 컷신 장면 소리 (음성팩의 priest_scene.*) — 보는 사람에게만, 화면 기준 */
    static void scene(List<ServerPlayerEntity> vs, String name) { send(vs, "#scene:bbc:priest_scene." + name); }
    /** 대사 자막 (음성팩 언어 파일의 문장) at 틱 뒤에 len 동안 */
    static void sub(List<ServerPlayerEntity> vs, String key, int at, int len) { Tasks.later(at, () -> send(vs, "#sub:bbc.sub.priest_voice." + key + ";" + len)); }
    private static void send(List<ServerPlayerEntity> vs, String msg) {
        for (ServerPlayerEntity vw : vs) {
            if (!vw.isAlive() && !msg.startsWith("#scene")) continue;
            bbc.net.CutscenePayload pl = new bbc.net.CutscenePayload(msg, vs.get(0).getId(), -1);
            if (net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(vw, bbc.net.CutscenePayload.ID)) net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(vw, pl);
        }
    }
    /** 각성이 끝남 (Awaken → PriestJob.onAwakenEnd): 마지막 대사와 함께 무릎이 꺾여 쓰러짐 → 죽음 */
    static void fistEnd(ServerPlayerEntity p) {
        if (FIST.remove(p.getUuid()) == null) return;
        REVIVED.remove(p.getUuid());
        music(p, false);
        DYING.put(p.getUuid(), Combat.now() + 130);
        PriestSounds.quiet(p);
        List<ServerPlayerEntity> vs = List.of(p);
        cut(vs, "prk_death", p, null);   // 컷신 (참고 장면 소리 그대로): 얼굴 앞 마지막 대사 → 무릎이 꺾임 → 높이서 내려다봄
        scene(vs, "death");
        sub(vs, "fist_end", 6, 112);
        Combat.invuln(p, 130);
        Motion.play(p, "prk_end");
        JobSkills.bar(p, "✝ 모든 걸 쏟아냈다", Formatting.DARK_RED);
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 130, 6, false, false));
        Tasks.later(126, () -> {
            if (p.isAlive()) p.kill();   // /kill 과 같은 피해 — 무적 · 버팀을 지나 반드시 쓰러짐 (Combat.allowDamage · fistHold 예외)
            DYING.remove(p.getUuid());
        });
    }
    /** 죽을 피해: 주먹뿐 패시브 '버팀' (한 번) · 끝나고 쓰러지는 컷신 중엔 1로 버팀 (/kill · 공허는 예외) */
    public static boolean fistHold(ServerPlayerEntity p, net.minecraft.entity.damage.DamageSource src) {
        if (src.isOf(net.minecraft.entity.damage.DamageTypes.OUT_OF_WORLD) || src.isOf(net.minecraft.entity.damage.DamageTypes.GENERIC_KILL)) return false;
        if (DYING.containsKey(p.getUuid())) { p.setHealth(1f); return true; }
        if (!FIST.containsKey(p.getUuid()) || REVIVED.contains(p.getUuid())) return false;
        REVIVED.add(p.getUuid());
        p.setHealth(p.getMaxHealth() * 0.4f);
        revive(p);
        return true;
    }
    /** 패시브 '버팀' 컷신 (참고 영상 2:31~2:40): 쓰러질 듯 웅크렸다 일어섬 → 입을 막고 피를 토함 (厄介な体だな) → 입가를 훔침 → 가슴의 검은 상처를 드러내며 (そうだ、それが私の目的だ) */
    static void revive(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Combat.invuln(p, 204);
        Combat.afterSkill(p, 196);
        Awaken.extend(p, 200);   // 컷신 동안은 각성 시간이 줄지 않게
        PriestSounds.quiet(p);
        List<ServerPlayerEntity> vs = List.of(p);
        // 컷신 (참고 장면 소리 그대로 · 대사는 '성가신 몸이로군' 하나만)
        cut(vs, "prk_revive", p, null);
        scene(vs, "revive");
        Motion.play(p, "prk_revive");
        for (LivingEntity t : near(p, p.getPos().add(0, 1, 0), 6)) { Vec3d out = t.getPos().subtract(p.getPos()).normalize().multiply(1.3); Combat.move(t, new Vec3d(out.x, 0.4, out.z)); }
        Vec3d start = p.getPos();
        float yaw = p.getYaw();
        for (int i = 0; i < 200; i += 2) Tasks.later(i, () -> { if (p.isAlive()) { p.networkHandler.requestTeleport(start.x, start.y, start.z, yaw, 0); p.setVelocity(0, 0, 0); } });
        Tasks.later(78, () -> blood(w, p.getEyePos().add(look(p).multiply(0.3)), 0.4, 8));
        Tasks.later(126, () -> send(vs, "#sound:bbc:priest_voice.fist_taunt"));
        sub(vs, "fist_taunt", 126, PriestSounds.len("fist_taunt") + 6);
        Tasks.later(162, () -> { fx(w, p.getPos(), "heartwound:" + p.getId() + ",40"); bbc.combat.Fx.shakeAround(w, p.getPos(), 8, 0.3f); });
        Tasks.later(200, () -> JobSkills.bar(p, "✝ 버텨냈다 — G: 최후의 일격", Formatting.DARK_RED));
    }

    static final Hit FINAL_HIT = new Hit(6f, Hit.Kind.HIT, 50, 0, 0, 30, true, true).noParry(), FINAL_END = new Hit(30f, Hit.Kind.KNOCK, 50, 0, 0, 100, true, true).noParry();
    /** 주먹뿐 각성기 '최후의 일격' (버팀 뒤에만, 참고 영상 2:56): 내리찍으며 파고듦 → 주먹 → 울부짖음 (衛宮士郎!) → 온몸을 실은 마지막 주먹 → 상대가 두 팔이 젖혀지며 날아감 */
    static boolean fistFinal(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        LivingEntity t = PriestJob.aimed(p, 8);
        if (t == null) t = closest(p, 7);
        if (t == null) { JobSkills.bar(p, "앞에 대상이 없습니다 (8칸)", Formatting.GRAY); return false; }
        final LivingEntity tg = t;
        // 182틱 — 참고 장면 소리(175.8~184.9초)에 맞춤: 발 12 · 주먹 24 · 울부짖음 54~88 · 마지막 주먹 90 · 날아감 91~104 · 멀리 108~
        final int LEN = 182;
        Combat.invuln(p, LEN + 4);
        Combat.afterSkill(p, LEN - 4);
        PriestSounds.quiet(p);
        List<ServerPlayerEntity> vs = viewers(p, tg);
        cut(vs, "prk_final", p, tg);
        scene(vs, "final");
        Motion.play(p, "prk_final");
        Vec3d fw = look(p), start = p.getPos();
        float yaw = p.getYaw(), pitch = p.getPitch();
        Vec3d hold0 = start.add(fw.multiply(2.0));
        Vec3d hold = w.isSpaceEmpty(tg, tg.getBoundingBox().offset(hold0.subtract(tg.getPos()))) ? hold0 : tg.getPos();
        Vec3d[] at = {hold};
        for (int i = 0; i < LEN - 6; i++) {
            Tasks.later(i, () -> {
                if (p.isAlive()) { p.networkHandler.requestTeleport(start.x, start.y, start.z, yaw, pitch); p.setVelocity(0, 0, 0); }
                if (tg.isAlive()) hold(tg, at[0]);
            });
        }
        Tasks.later(12, () -> {
            Vec3d g = ground(p, p.getPos());
            fx(w, g, "stomp:" + v(g) + ",2.0,40," + seed(w));
            bbc.combat.Fx.shakeAround(w, g, 12, 0.5f);
        });
        Tasks.later(24, () -> {
            if (!tg.isAlive()) return;
            Combat.hit(p, tg, FINAL_HIT);
            Vec3d c = chest(tg);
            fx(w, c, "impact:" + v(c) + "," + n(fw.x) + ",0," + n(fw.z) + ",0.8");
            blood(w, c, 0.8, 10);
        });
        Tasks.later(54, () -> {   // 울부짖음 (장면 소리)
            fx(w, p.getPos(), "heartwound:" + p.getId() + ",36");
            bbc.combat.Fx.shakeAround(w, p.getPos(), 10, 0.4f);
        });
        Tasks.later(90, () -> {
            if (!tg.isAlive()) return;
            Combat.hit(p, tg, FINAL_END);
            Vec3d c = chest(tg);
            fx(w, c, "impact:" + v(c) + "," + n(fw.x) + ",0," + n(fw.z) + ",1.4");
            blood(w, c, 1.8, 24);
            bbc.combat.Fx.shakeAround(w, c, 18, 1.0f);
        });
        for (int i = 0; i < 14; i++) {   // 두 팔이 젖혀지며 뒤로 날아감
            final int k = i;
            Tasks.later(91 + i, () -> {
                if (!tg.isAlive()) return;
                Vec3d next = at[0].add(fw.multiply(k < 6 ? 0.7 : 0.3)).add(0, k < 4 ? 0.06 : -0.03, 0);
                if (w.isSpaceEmpty(tg, tg.getBoundingBox().offset(next.subtract(tg.getPos())))) at[0] = next;
                if (k % 2 == 0) blood(w, chest(tg), 0.4, 3);
            });
        }
        return true;
    }
    /** 주먹뿐 강화 (1초마다 다시 걸어 둠 — 같은 종류의 다른 짧은 버프가 덮어써도 바로 돌아오게) */
    static void fistBuffs(ServerPlayerEntity p) {
        bbc.item.Bonus.buff(p, bbc.item.Bonus.Key.SPEED, 0.35, 40);
        bbc.item.Bonus.buff(p, bbc.item.Bonus.Key.M1_DMG, 1.0, 40);
        bbc.item.Bonus.buff(p, bbc.item.Bonus.Key.HP_PCT, 2.0, 40);
        bbc.item.Bonus.buff(p, bbc.item.Bonus.Key.TAKEN, 0.5, 40);
    }
    static void fistQuit(ServerPlayerEntity p) { FIST.remove(p.getUuid()); DYING.remove(p.getUuid()); REVIVED.remove(p.getUuid()); music(p, (String) null); }
    private static void music(ServerPlayerEntity p, boolean on) { music(p, on ? "priest.fist_theme" : null); }
    /** 배경음 (음성팩) — id null 이면 끔 */
    static void music(ServerPlayerEntity p, String id) {
        if (id != null) MUSIC.add(p.getUuid()); else if (!MUSIC.remove(p.getUuid())) return;
        bbc.net.CutscenePayload pl = new bbc.net.CutscenePayload(id != null ? "#music:bbc:" + id : "#music_stop", p.getId(), -1);
        for (ServerPlayerEntity o : p.getServerWorld().getPlayers())
            if ((o == p || o.squaredDistanceTo(p) < 24 * 24) && net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(o, bbc.net.CutscenePayload.ID))
                net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(o, pl);
    }

    /** 연계 기술 '멱살 난타' */
    // 타격기 셋 — 타락 쪽 기술의 결(엇갈린 선 · 낚아채는 채찍 · 축제)을 맨주먹으로 (기본 목록 8~10)
    static final JobSkills.Skill FIST_X = B_LIST[8], FIST_PULL = B_LIST[9], FIST_FEAST = B_LIST[10];   // 타격기 셋 (기본 목록)
    static final JobSkills.Skill[] FIST_SKILLS = {FIST_COMBO};   // 주먹뿐: 연계 기술 하나만
    static final Hit FIST_JAB = new Hit(1.6f, Hit.Kind.HIT, 12, 0.02, 0, 8, false, false), FIST_PALM = new Hit(6f, Hit.Kind.KNOCK, 28, 2.2, 0.4, 40, true, false);
    static final Hit FIST_DOWN = new Hit(6.5f, Hit.Kind.DOWN, 30, 0.4, -0.6, 30, true, false), FIST_HEAD = new Hit(7f, Hit.Kind.KNOCK, 30, 1.6, 0.45, 40, true, false);

    /** 주먹뿐: 누른 칸이 장착 몇 번째인지로 기술을 고름 */
    static boolean fistSkill(ServerPlayerEntity p, PlayerData.Entry e, int i, int m) {
        JobSkills.Skill[] l = list(p, e);
        JobSkills.Skill sk = i >= 0 && i < l.length ? l[i] : null;
        if (sk == FIST_X) return fistX(p, m);
        if (sk == FIST_PULL) return fistPull(p, m);
        if (sk == FIST_FEAST) return fistFeast(p, m);
        if (sk == FIST_COMBO) return fistCombo(p, m);
        return false;
    }
    private static void fistHitFx(ServerWorld w, ServerPlayerEntity p, LivingEntity t, double size, boolean big) {
        Vec3d c = chest(t);
        fx(w, c, "impact:" + v(c) + "," + n(look(p).x) + ",0," + n(look(p).z) + "," + n(size));
        blood(w, c, big ? 1.2 : 0.5, big ? 12 : 4);
        if (big) bbc.combat.Fx.shakeAround(w, c, 8, 0.4f);
        PriestSounds.packSe(p, big ? "fist_big" : "fist_hit", 1.3f, 0.9f + p.getRandom().nextFloat() * 0.15f);
    }
    /** 엇갈린 주먹: 왼 훅(4) · 오른 훅(9) → 두 주먹 내리침(16) */
    static boolean fistX(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        Tasks.later(2, () -> fistGrunt(p));
        if (m == 2) {   // 공중: 엇갈려 내리꽂음
            Motion.play(p, "prk_hammer");
            plunge(p, 0.2, 1.4, 14, at -> {
                Vec3d g = ground(p, at);
                for (LivingEntity t : near(p, g.add(0, 1, 0), 2.8)) { Combat.hit(p, t, FIST_DOWN); fistHitFx(w, p, t, 0.8, true); }
                fx(w, g, "crater:" + v(g) + ",0,1,0,2.2,120," + seed(w));
                PriestSounds.se(p, PriestSounds.ROCK, 1.1f, 0.9f);
            });
            return true;
        }
        boolean quick = m == 1;
        Motion.play(p, quick ? "prk_x2" : "prk_x");
        int[] at = quick ? new int[]{3, 7} : new int[]{4, 9};
        for (int k = 0; k < at.length; k++) {
            Tasks.later(at[k], () -> {
                Combat.move(p, look(p).multiply(0.25));
                for (LivingEntity t : Combat.targets(p, 2.9, 80, 3)) { Combat.hit(p, t, FIST_PUNCH); fistHitFx(w, p, t, 0.6, false); }
            });
        }
        if (!quick) Tasks.later(16, () -> {
            Vec3d g = ground(p, p.getPos().add(look(p).multiply(1.3)));
            for (LivingEntity t : Combat.targets(p, 3.0, 70, 3)) { Combat.hit(p, t, FIST_DOWN); fistHitFx(w, p, t, 0.9, true); }
            fx(w, g, "crater:" + v(g) + ",0,1,0,1.6,100," + seed(w));
            PriestSounds.se(p, PriestSounds.ROCK, 1.0f, 1.0f);
        });
        return true;
    }
    /** 낚아채기: 파고들어 멱살(5) → 끌어당김(10) → 무릎(14) → 머리로 받음(20) */
    static boolean fistPull(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        Tasks.later(2, () -> fistGrunt(p));
        if (m == 2) {   // 공중: 아래 적을 잡아 내리꽂음
            Motion.play(p, "prk_hammer");
            LivingEntity t = closest(p, 4);
            plunge(p, 0.1, 1.5, 14, at -> {
                Vec3d g = ground(p, at);
                if (t != null && t.isAlive() && t.squaredDistanceTo(at) < 25) { hold(t, g.add(look(p).multiply(0.8))); Combat.hit(p, t, FIST_DOWN); fistHitFx(w, p, t, 0.9, true); }
                fx(w, g, "stomp:" + v(g) + ",1.8,30," + seed(w));
            });
            return true;
        }
        double reach = m == 1 ? 3.0 : 5.5;
        LivingEntity t = PriestJob.aimed(p, reach);
        if (t == null) { List<LivingEntity> ts = Combat.targets(p, reach, 40, 1); t = ts.isEmpty() ? null : ts.get(0); }
        Motion.play(p, "prk_pull");
        if (t == null) return true;   // 헛손질 (모션만)
        final LivingEntity tg = t;
        Vec3d from = p.getPos();
        double d = Math.max(0, Math.sqrt(p.squaredDistanceTo(tg)) - 1.6);
        Vec3d fw = look(p);
        for (int k = 1; k <= 4; k++) {   // 파고듦
            final int kk = k;
            Tasks.later(k, () -> { if (p.isAlive()) { Vec3d to = from.add(fw.x * d * kk / 4, 0, fw.z * d * kk / 4); p.networkHandler.requestTeleport(to.x, p.getY(), to.z, p.getYaw(), p.getPitch()); } });
        }
        Tasks.later(5, () -> { if (tg.isAlive()) { Combat.hit(p, tg, PriestJob.BIND); WorldFx.puff(w, chest(tg), 0.2, 4, 0xDDDDDD); } });
        for (int k = 6; k <= 20; k++) Tasks.later(k, () -> { if (tg.isAlive()) hold(tg, p.getPos().add(look(p).multiply(1.0))); });
        Tasks.later(14, () -> { if (tg.isAlive()) { Combat.hit(p, tg, FIST_PUNCH); fistHitFx(w, p, tg, 0.6, false); } });
        if (m == 1) return true;
        Tasks.later(20, () -> {
            if (!tg.isAlive()) return;
            Combat.hit(p, tg, FIST_HEAD);
            fistHitFx(w, p, tg, 1.0, true);
        });
        return true;
    }
    /** 축제의 연타: 2틱마다 주먹 (열하나 · 평타 중 다섯) → 두 손바닥으로 날림 + 6초 피해 +15% */
    static boolean fistFeast(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        boolean quick = m == 1;
        int n = quick ? 5 : 11, palm = quick ? 15 : 28;
        Motion.play(p, quick ? "prk_flurry_s" : "prk_flurry");
        Tasks.later(2, () -> fistGrunt(p));
        for (int k = 0; k < n; k++) {
            final int kk = k;
            Tasks.later(2 + k * 2, () -> {
                for (LivingEntity t : Combat.targets(p, 2.6, 70, 3)) {
                    Combat.hit(p, t, FIST_JAB);
                    hold(t, t.getPos());
                    palmFx(w, t, 0.5, true);
                    if (kk % 3 == 0) PriestSounds.packSe(p, "fist_hit", 1.1f, 1.0f + kk * 0.03f);
                }
            });
        }
        Tasks.later(palm, () -> {
            for (LivingEntity t : Combat.targets(p, 3.0, 80, 4)) { Combat.hit(p, t, FIST_PALM); fistHitFx(w, p, t, 1.1, true); }
            Vec3d c = p.getPos().add(0, 1.1, 0).add(look(p).multiply(1.2));
            WorldFx.ring(w, c, look(p), 0.3, 1.6, 0.12, 10, 0xE0B040);
            bbc.item.Bonus.buff(p, bbc.item.Bonus.Key.DMG, 0.15, 120);
            fx(w, p.getPos(), "aura:" + p.getId() + ",1,40");
        });
        return true;
    }

    static boolean fistCombo(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        Tasks.later(2, () -> fistGrunt(p));   // 기합
        if (m == 1) {   // 맞받아치기
            Motion.play(p, "prk_counter");
            Tasks.later(4, () -> {
                for (LivingEntity t : Combat.targets(p, 3.0, 60, 1)) {
                    Combat.hit(p, t, FIST_COUNTER);
                    Vec3d c = chest(t);
                    fx(w, c, "impact:" + v(c) + "," + n(look(p).x) + ",0," + n(look(p).z) + ",0.7");
                    blood(w, c, 1.0, 10);
                    bbc.combat.Fx.shakeAround(w, c, 8, 0.4f);
                }
                PriestSounds.packSe(p, "fist_big", 1.4f, 0.95f);
            });
            return true;
        }
        if (m == 2) {   // 두 주먹으로 내리침
            Motion.play(p, "prk_hammer");
            plunge(p, 0.1, 1.4, 14, at -> {
                Vec3d g = ground(p, at);
                for (LivingEntity t : near(p, g.add(0, 1, 0), 2.6)) { Combat.hit(p, t, FIST_HAMMER); blood(w, chest(t), 0.8, 8); }
                fx(w, g, "stomp:" + v(g) + ",2.2,40," + seed(w));
                PriestSounds.se(p, PriestSounds.ROCK, 1.1f, 0.8f);
            });
            return true;
        }
        Motion.play(p, "prk_grab");
        List<LivingEntity> ts = Combat.targets(p, 2.8, 50, 1);
        LivingEntity t = ts.isEmpty() ? PriestJob.aimed(p, 3) : ts.get(0);
        if (t == null) return true;   // 헛잡음 (모션만)
        final LivingEntity tg = t;
        Tasks.later(3, () -> { if (tg.isAlive()) Combat.hit(p, tg, PriestJob.BIND); });
        for (int k = 0; k < 3; k++) {
            final int kk = k;
            Tasks.later(3 + k * 6 + 4, () -> {
                if (!tg.isAlive()) return;
                hold(tg, p.getPos().add(look(p).multiply(1.1)));
                Combat.hit(p, tg, FIST_PUNCH);
                palmFx(w, tg, 0.8, true);
                if (kk == 2) blood(w, chest(tg), 0.8, 8);
                PriestSounds.packSe(p, "fist_hit", 1.3f, 0.9f + kk * 0.05f);
            });
        }
        Tasks.later(24, () -> Motion.play(p, "prk_hay"));
        Tasks.later(32, () -> {
            if (!tg.isAlive()) return;
            Combat.hit(p, tg, FIST_HAY);
            Vec3d c = chest(tg);
            fx(w, c, "impact:" + v(c) + "," + n(look(p).x) + ",0," + n(look(p).z) + ",0.9");
            blood(w, c, 1.4, 16);
            bbc.combat.Fx.shakeAround(w, c, 10, 0.6f);
            PriestSounds.packSe(p, "fist_big", 1.5f, 0.85f);
            fistGrunt(p);
        });
        return true;
    }

    // ═════════ 각성 · 각성기 ═════════
    static void awaken(ServerPlayerEntity p, PlayerData.Entry e) {
        ServerWorld w = p.getServerWorld();
        if (fallen(e)) {
            fallAwaken(p);
        } else if (body(e) && mud(e)) {
            fistAwaken(p);
        } else if (body(e)) {
            Motion.play(p, "prb_awaken");
            Combat.invuln(p, 20);
            Tasks.later(18, () -> {   // 진각 + 두 손바닥으로 기를 터뜨림
                Vec3d g = ground(p, p.getPos());
                fx(w, g, "stomp:" + v(g) + ",2.6,50," + seed(w));
                fx(w, p.getPos(), "aura:" + p.getId() + ",1,24");
                WorldFx.ring(w, p.getPos().add(0, 1.2, 0), new Vec3d(0, 1, 0), 0.4, 3.2, 0.14, 12, 0xFFF0D0);
                bbc.combat.Fx.shakeAround(w, g, 10, 0.4f);
                PriestSounds.se(p, PriestSounds.PALM_BIG, 1.2f, 0.7f);
            });
            PriestSounds.voice(p, "awaken");
            JobSkills.bar(p, "✝ 성령 강림 — 피해 ×1.2 · 기술이 바뀜", Formatting.YELLOW);
        } else {
            Motion.play(p, "pr_awaken");
            WorldFx.halo(w, p.getPos().add(0, 0.1, 0), 3, 30);
            WorldFx.ring(w, p.getPos().add(0, 1, 0), new Vec3d(0, 1, 0), 0.4, 2.2, 0.12, 14, 0xFFF0D0);
            PriestSounds.voice(p, "awaken");
            JobSkills.bar(p, "✝ 성령 강림 — 피해 ×1.2 · 기술이 바뀜", Formatting.YELLOW);
        }
    }

    static final Hit ULT_PUNCH = new Hit(18f, Hit.Kind.KNOCK, 40, 0, 0, 80, true, true).noParry();
    static final Hit ULT_CRASH = new Hit(6f, Hit.Kind.DOWN, 40, 0, 0, 30, true, true).noParry();
    static final int ULT_SCENE = 150;
    /**
     * 체술 각성기 '진각 붕권' (참고: 받은 영상 — 구도 · 이펙트 · 자세를 컷신 prb_ult · 모션 prb_ult 와 같은 틱으로):
     * 0 노려봄 → 24 진각 (바닥이 갈라지고 먼지 고리) → 33~48 낮게 내달려 상대 코앞 → 67~86 가슴에 붙인 주먹에 힘이 모임 →
     * 88 붕권 (흰 섬광 · 겹겹 충격 고리) → 상대가 연기를 끌며 곧게 날아가 벽(없으면 땅)에 박혀 구덩이 → 113 피를 토함 → 124 마무리 대사
     */
    static boolean bodyUlt(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        LivingEntity t = PriestJob.aimed(p, 10);
        if (t == null) t = closest(p, 9);
        if (t == null) { JobSkills.bar(p, "앞에 대상이 없습니다 (10칸)", Formatting.GRAY); return false; }
        final LivingEntity tg = t;
        Motion.play(p, "prb_ult");
        Combat.invuln(p, ULT_SCENE);
        Combat.afterSkill(p, ULT_SCENE - 8);
        Awaken.extend(p, ULT_SCENE);
        List<ServerPlayerEntity> viewers = new ArrayList<>(List.of(p));
        if (tg instanceof ServerPlayerEntity sp) viewers.add(sp);
        bbc.net.CutscenePayload pl = new bbc.net.CutscenePayload("prb_ult", p.getId(), tg.getId());
        for (ServerPlayerEntity vw : viewers) if (net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(vw, bbc.net.CutscenePayload.ID)) net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(vw, pl);
        Vec3d fw = look(p), start = p.getPos();
        float yaw = p.getYaw(), pitch = p.getPitch();
        double dist = Math.max(4, Math.min(7, Math.sqrt(tg.squaredDistanceTo(p))));
        Vec3d want = start.add(fw.multiply(dist));
        Vec3d hold = w.isSpaceEmpty(tg, tg.getBoundingBox().offset(want.subtract(tg.getPos()))) ? want : tg.getPos();
        double stopAt = Math.max(0, hold.subtract(start).dotProduct(fw) - 1.1);
        double[] reached = {0};
        Vec3d[] flight = {hold};
        boolean[] landed = {false};
        for (int i = 0; i < ULT_SCENE - 6; i++) {
            final int k = i;
            Tasks.later(i, () -> {
                if (!p.isAlive()) return;
                // 상대: 붕권 전까지 제자리, 뒤로는 날아간 자리에 붙듦
                if (tg.isAlive() && (k < 88 || landed[0])) hold(tg, flight[0]);
                // 시전자: 33~48 낮게 내달림
                double a = k < 33 ? 0 : k < 48 ? stopAt * (1 - Math.pow(1 - (k - 33) / 15.0, 2)) : stopAt;
                if (a > reached[0]) {
                    Vec3d q = start.add(fw.multiply(a));
                    if (w.isSpaceEmpty(p, p.getBoundingBox().offset(q.subtract(p.getPos())))) reached[0] = a;
                }
                Vec3d q = start.add(fw.multiply(reached[0]));
                p.networkHandler.requestTeleport(q.x, q.y, q.z, yaw, pitch);
                p.setVelocity(0, 0, 0);
                if (k >= 34 && k <= 48 && k % 2 == 0) WorldFx.puff(w, q.add(0, 0.15, 0), 0.7, 14, 0xB8AE9C);
            });
        }
        // 24 진각
        Tasks.later(24, () -> {
            Vec3d g = ground(p, p.getPos());
            fx(w, g, "stomp:" + v(g) + ",3.2,60," + seed(w));
            bbc.combat.Fx.shakeAround(w, g, 14, 0.5f);
            PriestSounds.se(p, PriestSounds.ROCK, 1.4f, 0.7f);
            PriestSounds.se(p, PriestSounds.PALM_BIG, 1.0f, 0.5f);
        });
        Tasks.later(34, () -> PriestSounds.se(p, PriestSounds.DARK, 0.8f, 1.6f));
        // 67~86 주먹에 힘이 모임
        Tasks.later(67, () -> { fx(w, p.getPos(), "fistglow:" + p.getId() + ",21"); PriestSounds.se(p, PriestSounds.KEY, 0.6f, 0.5f); });
        // 88 붕권
        Tasks.later(88, () -> {
            if (!tg.isAlive()) return;
            Combat.hit(p, tg, ULT_PUNCH);
            Vec3d c = chest(tg);
            fx(w, c, "impact:" + v(c) + "," + n(fw.x) + ",0," + n(fw.z) + ",1.2");
            palmFx(w, tg, 2.0, false);
            bbc.combat.Fx.shakeAround(w, c, 16, 0.9f);
            PriestSounds.se(p, PriestSounds.PALM_BIG, 1.6f, 0.6f);
            PriestSounds.se(p, PriestSounds.ROCK, 1.2f, 0.9f);
            WorldFx.puff(w, c, 1.6, 18, 0x404048);
        });
        // 89~ 곧게 날아감 (한 틱 1.1칸, 14칸까지) → 막히면 벽에, 끝까지 가면 땅에 박힘
        for (int i = 0; i < 13; i++) {
            final int k = i;
            Tasks.later(89 + i, () -> {
                if (landed[0] || !tg.isAlive()) return;
                Vec3d next = flight[0].add(fw.multiply(1.1)).add(0, k < 6 ? 0.08 : -0.06, 0);
                boolean blocked = !w.isSpaceEmpty(tg, tg.getBoundingBox().offset(next.subtract(tg.getPos())));
                if (!blocked) { flight[0] = next; hold(tg, next); WorldFx.puff(w, chest(tg), 1.0, 22, 0x3A3A40); }
                if (blocked || k == 12) {
                    landed[0] = true;
                    Vec3d hit = blocked ? flight[0].add(0, tg.getHeight() * 0.55, 0).add(fw.multiply(tg.getWidth() / 2 + 0.25)) : ground(p, flight[0]);
                    Vec3d nrm = blocked ? fw.multiply(-1) : new Vec3d(0, 1, 0);
                    fx(w, hit, "crater:" + v(hit) + "," + n(nrm.x) + "," + n(nrm.y) + "," + n(nrm.z) + ",2.2,300," + seed(w));
                    { Vec3d rg = ground(p, flight[0]); fx(w, rg, "rocks:" + v(rg) + ",10,1.2,90," + seed(w)); }
                    WorldFx.puff(w, hit, 2.2, 30, 0x8A8478);
                    Combat.hit(p, tg, ULT_CRASH);
                    bbc.combat.Fx.shakeAround(w, hit, 16, 0.7f);
                    PriestSounds.se(p, PriestSounds.ROCK, 1.6f, 0.6f);
                }
            });
        }
        // 113 피를 토함 · 124 마무리 대사
        Tasks.later(113, () -> { if (tg.isAlive()) blood(w, tg.getEyePos().add(fw.multiply(-0.3)), 0.8, 14); });
        return true;
    }

    static final Hit HEART_TICK = new Hit(2f, Hit.Kind.HIT, 14, 0, 0.35, 10, false, false).noParry();
    static final Hit HEART_END = new Hit(14f, Hit.Kind.DOWN, 40, 1.2, 0, 60, true, true).noParry();
    /** 타락 각성기 '흑심 범람': 근처가 붉게 물들고 하늘에 검은 해 → 붉은 진흙 기둥 · 검은 가시 숲, 7칸 안 적은 떠올라 계속 맞다 짓눌림 */
    static boolean heartUlt(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        cutin(p, 0x8A0A1A, 30);
        PriestSounds.voice(p, "heart1");
        Motion.play(p, "prf_ult");
        Combat.invuln(p, 112);   // 각성기 내내 무적
        LivingEntity aim = PriestJob.aimed(p, 16);
        Vec3d c = aim != null ? aim.getPos() : p.getPos().add(look(p).multiply(5));
        Vec3d sun = c.add(0, 14, 0);
        dim(w, c, 120, 0x6A0012, 0.3, 22);
        fx(w, sun, "eclipse:" + v(sun) + ",3.4,120");   // 붉은 해를 검은 해가 가림
        Vec3d back = c.add(look(p).multiply(3.5));
        Tasks.later(6, () -> {
            fx(w, c, "pillar:" + v(c) + ",14,2.4,100");   // 진흙 기둥
            fx(w, ground(p, back), "demon:" + v(ground(p, back)) + ",13,100");   // 진흙에서 솟는 머리 셋 달린 악마
            fx(w, c, "spikes:" + v(c) + ",6.5,28,100," + seed(w));
            fx(w, ground(p, c), "pool:" + v(ground(p, c)) + ",6,100," + seed(w));
            PriestSounds.se(p, PriestSounds.DARK, 1.4f, 0.6f);
        });
        Tasks.later(18, () -> fx(w, ground(p, c), "serpent:" + v(ground(p, c)) + ",6,86"));   // 대상을 휘감아 도는 검은 뱀
        Tasks.later(70, () -> PriestSounds.voice(p, "heart2"));
        for (int k = 15; k <= 95; k += 10) {
            Tasks.later(k, () -> {
                for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, new Box(c, c).expand(7, 8, 7), x -> ok(p, x) && x.squaredDistanceTo(c.x, x.getY(), c.z) < 49)) {
                    Combat.hit(p, t, HEART_TICK);
                    Vec3d in = new Vec3d(c.x - t.getX(), 0, c.z - t.getZ()).multiply(0.12);
                    Combat.move(t, new Vec3d(in.x, t.getY() < c.y + 3 ? 0.32 : 0.04, in.z));
                }
                WorldFx.sparks(w, c.add(0, 2, 0), 2.5, 6, 6, 0xFF3A4A);
                PriestSounds.se(p, PriestSounds.MUD, 0.8f, 0.8f + p.getRandom().nextFloat() * 0.3f);
            });
        }
        Tasks.later(98, () -> PriestSounds.voice(p, "heart3"));
        Tasks.later(100, () -> {
            for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, new Box(c, c).expand(7, 10, 7), x -> ok(p, x) && x.squaredDistanceTo(c.x, x.getY(), c.z) < 49))
                Combat.hit(p, t, HEART_END);
            fx(w, c, "plume:" + v(c) + ",6,3,24,9437210," + seed(w));
            blood(w, c.add(0, 1.5, 0), 3.5, 40);
            dim(w, c, 10, 0xFF0A10, 0.8, 26);   // 마지막에 화면이 새빨갛게
            WorldFx.flash(w, c.add(0, 2, 0), 3);
            WorldFx.wave(w, c.add(0, 0.1, 0), 0.6, 9, 16, 0xA0102A);
            PriestSounds.se(p, PriestSounds.ROCK, 1.4f, 0.6f);
        });
        return true;
    }

    static void cutin(ServerPlayerEntity p, int rgb, int life) { WorldFx.send(p.getServerWorld(), p.getPos(), "cutin:" + p.getId() + "," + life + "," + rgb); }

    // ═════════ 타락 (숨은 진화) ═════════
    /** 처치했을 때: 사람(흡혈 계열이 아닌 플레이어) +10 · 마을 사람/상인 +4 · 철 골렘 +2 */
    static void onKill(ServerPlayerEntity p, PlayerData.Entry e, LivingEntity dead) {
        if (fallen(e)) { if (dead instanceof ServerPlayerEntity) PriestSounds.voiceMaybe(p, "f_kill", 0.8f); return; }
        if (!body(e)) return;
        int add = 0;
        if (dead instanceof ServerPlayerEntity && !PriestJob.unholy(dead)) add = 10;
        else if (dead instanceof MerchantEntity) add = 4;
        else if (dead instanceof IronGolemEntity) add = 2;
        if (add == 0) return;
        e.addNum(P + "taint", add);
        double tn = e.num(P + "taint");
        if (tn >= TAINT_NEED && !e.flag(P + "grail")) {
            e.flag(P + "grail", true);
            bbc.item.Inv.give(p, new net.minecraft.item.ItemStack(bbc.item.BbcItems.job(bbc.item.JobItem.Kind.BLACK_GRAIL)));
            p.sendMessage(Text.literal("…가슴 속에서 무언가가 기쁘게 웃는다. 손에 검게 물든 잔이 쥐여 있다.").formatted(Formatting.DARK_RED, Formatting.ITALIC), false);
            PriestSounds.se(p, PriestSounds.DARK, 0.6f, 1.4f);
        } else if (tn >= TAINT_NEED * 0.5 && tn - add < TAINT_NEED * 0.5) {
            p.sendMessage(Text.literal("…남의 고통이 어째서인지 달게 느껴진다.").formatted(Formatting.DARK_GRAY, Formatting.ITALIC), false);
        }
    }

    /** 검게 물든 성배를 마심 → 변신 (3초). 썼으면 true */
    public static boolean fall(ServerPlayerEntity p) {
        PlayerData.Entry e = Jobs.entry(p);
        if (!body(e) || fallen(e)) { p.sendMessage(Text.literal("잔 속의 검은 것이 조용히 출렁일 뿐이다").formatted(Formatting.DARK_GRAY), true); return false; }
        if (e.num(P + "taint") < TAINT_NEED && !p.isCreative()) { p.sendMessage(Text.literal("아직 마실 수 없다").formatted(Formatting.DARK_GRAY), true); return false; }
        ServerWorld w = p.getServerWorld();
        Vec3d c = p.getPos();
        bbc.combat.CombatMode.set(p, false);
        Motion.play(p, "prf_fall");
        Combat.invuln(p, 60);
        dim(w, c, 50, 0x000000, 0.55, 28);
        fx(w, c.add(0, 9, 0), "blacksun:" + v(c.add(0, 9, 0)) + ",2.2,56");
        PriestSounds.se(p, PriestSounds.DARK, 1.4f, 0.7f);
        PriestSounds.voice(p, "f_transform");
        for (int k = 4; k <= 30; k += 6) Tasks.later(k, () -> fx(w, p.getPos(), "wisp:" + p.getId() + ",10"));
        Tasks.later(36, () -> {
            e.flag(P + "fallen", true);
            e.num(P + "rank", 4);
            Jobs.dirty(p);
            bbc.item.Bonus.dirty(p);
            WorldFx.ring(w, p.getPos().add(0, 1, 0), new Vec3d(0, 0, 1).rotateY((float) Math.toRadians(-p.getYaw())), 0.6, 2.2, 0.16, 20, 0xE0203A);
            WorldFx.flash(w, p.getEyePos(), 2.4);
            WorldFx.puff(w, p.getPos().add(0, 0.1, 0), 1.8, 22, 0xF0E0E8);
            dim(w, p.getPos(), 30, 0x6A0012, 0.4, 28);
            PriestSounds.voice(p, "f_welcome");
            for (ServerPlayerEntity o : p.getServer().getPlayerManager().getPlayerList())
                o.sendMessage(Text.literal("…어딘가에서 검은 진흙이 넘쳐흐르는 소리가 들린다.").formatted(Formatting.DARK_RED, Formatting.ITALIC), false);
            p.sendMessage(Text.literal("✝ 타락한 대행자 — 기술 7장이 바뀌었다 (평타 중 · 공중 파생), 각성하면 또 바뀜, 각성기 '흑심 범람'").formatted(Formatting.DARK_RED, Formatting.BOLD), false);
        });
        Tasks.later(60, () -> bbc.combat.CombatMode.set(p, true));
        return true;
    }

    /** 타락한 대행자: 싸움 자세일 때 몸에 들러붙은 진흙 불꽃 (1초마다 다시 보냄) */
    static void tick(net.minecraft.server.MinecraftServer s) {
        if (Combat.now() % 20 != 0) return;
        for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList()) {
            PlayerData.Entry e = Jobs.entry(p);
            if (fist(p) && p.isAlive()) { fistBuffs(p); fx(p.getServerWorld(), p.getPos(), "heartwound:" + p.getId() + ",24"); continue; }
            if (!fallen(e) || !bbc.combat.CombatMode.active(p) || !p.isAlive()) continue;
            fx(p.getServerWorld(), p.getPos(), "stigma:" + p.getId() + ",24");
        }
    }
}
