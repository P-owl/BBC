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
    static final String EQV_BODY = "prb2", EQV_FALL = "prf2";

    public static boolean fallen(PlayerData.Entry e) { return PriestJob.is(e) && e.flag(P + "fallen"); }
    public static boolean body(PlayerData.Entry e) { return PriestJob.is(e) && PriestJob.rank(e) >= 3 && PriestJob.Style.of(e) == PriestJob.Style.BODY; }

    // ═════════ 기술 카드 ═════════
    static final JobSkills.Skill[] B_LIST = {
            new JobSkills.Skill("흑건 투척", "흑건", 3, 12, 4, "흑건 셋을 돌며 뿌림 · 평타 중: 한 자루를 손목으로 튕김 · 공중: 아래로 비스듬히 셋"),
            new JobSkills.Skill("섬광 장타", "섬광", 3, 25, 9, "주변이 어두워지며 낮게 미끄러져 돌진 → 쌍장 · 평타 중: 짧게 파고드는 장타 · 공중: 손바닥을 아래로 내리꽂음"),
            new JobSkills.Skill("흑건 올려베기", "올려", 3, 20, 7, "쪼그렸다 솟구치며 걷어 올림 (같이 뜸) · 평타 중: 바로 올려벰 · 공중: 몸을 돌려 둘레를 벰"),
            new JobSkills.Skill("메치기", "메치기", 3, 30, 12, "붙잡아 어깨 너머로 내리꽂음 — 바위 · 불기둥 (가드 · 패링 무시) · 평타 중: 더 빠르게 · 공중: 붙잡고 같이 떨어져 꽂음"),
            new JobSkills.Skill("나선 장타", "나선", 3, 25, 10, "손바닥을 박아 붉은 나선에 감아 네 번 + 튕겨냄 · 평타 중: 짧게 세 번 · 공중: 나선째 땅에 박음"),
            new JobSkills.Skill("세례영창", "영창", 3, 30, 25, "서서 10카운트 — 흡혈 계열 · 언데드만 아파함 · 평타 중 · 공중: 정화의 손바닥 (해로운 효과 지움)"),
            new JobSkills.Skill("등판 박치기", "박치기", 3, 25, 10, "몸을 돌려 등과 어깨로 들이받음 (가드 깨기 · 멀리 날림) · 평타 중: 짧게 · 공중: 몸으로 내리누름"),
    };
    static final JobSkills.Skill[] B_AWAKE = {
            new JobSkills.Skill("흑건 폭우", "폭우", 3, 15, 6, "앞 적 둘레에 흑건 여덟 자루가 하늘에서 쏟아짐 · 평타 중: 코앞에 셋 · 공중: 아래로 다섯"),
            new JobSkills.Skill("섬광 연격", "연격", 3, 25, 8, "섬광 장타가 다음 적에게 한 번 더 이어짐 · 평타 중: 짧게 두 번 · 공중: 크게 내리꽂음"),
            new JobSkills.Skill("성흔 승천", "승천", 3, 20, 7, "빛기둥과 함께 높이 걷어 올림 · 평타 중: 바로 · 공중: 두 바퀴 돌며 벰"),
            new JobSkills.Skill("낙뢰 메치기", "낙뢰", 3, 30, 12, "붙잡아 높이 뛰어올랐다 내리꽂음 — 더 큰 바위 · 빛기둥 · 공중: 그대로"),
            new JobSkills.Skill("백열 나선", "백열", 3, 25, 9, "흰 빛 나선에 감아 여섯 번 + 크게 튕겨냄 · 평타 중 · 공중 파생 같음"),
            new JobSkills.Skill("세례영창 · 즉결", "즉결", 3, 25, 18, "10카운트를 한 번에 — 정화 폭발 · 평타 중 · 공중: 정화의 손바닥"),
            new JobSkills.Skill("성광 붕권", "붕권", 3, 30, 12, "쌍장에서 8칸 충격파가 곧게 뻗음 (가드 깨기) · 평타 중: 4칸 · 공중: 아래로"),
    };
    static final JobSkills.Skill[] F_LIST = {
            new JobSkills.Skill("진흙 구체", "진흙", 4, 25, 8, "검은 진흙 덩이를 10칸 굴려 여러 번 + 끝에서 터짐 · 평타 중: 코앞에서 바로 터뜨림 · 공중: 아래로 던져 흩뿌림"),
            new JobSkills.Skill("검은 포옹", "포옹", 4, 30, 14, "끌어안은 적을 검은 구에 가둬 여섯 번 + 쓰러뜨림 (패링 불가) · 평타 중: 바로 · 공중: 덮쳐 내려앉음"),
            new JobSkills.Skill("저주의 소용돌이", "소용돌이", 4, 35, 24, "6초 몸 둘레 소용돌이 — 끌어당기며 때림, 받는 피해 −30% · 평타 중 · 공중: 한 바퀴 휘감기"),
            new JobSkills.Skill("붉은 낙인", "낙인", 4, 25, 12, "14칸 안 적에게 엑스자 낙인 → 1.3초 뒤 폭발 (체력 4) · 평타 중: 코앞에서 엑스자로 바로 벰 · 공중: 아래 적에게"),
            new JobSkills.Skill("저주받은 흑건", "흑건", 4, 20, 7, "검은 흑건 다섯을 부채꼴로 — 박힌 자리가 1초 뒤 진흙으로 터짐 · 평타 중: 둘 · 공중: 아래로 넷"),
            new JobSkills.Skill("진흙 늪", "늪", 4, 30, 18, "발밑 5칸에 검은 늪 5초 — 빠지면 크게 느려지고 계속 아픔 · 평타 중: 앞 적 밑에 작게 · 공중: 내리찍어 늪"),
            new JobSkills.Skill("진흙 팔", "팔", 4, 30, 14, "땅에서 검은 팔 셋이 앞으로 솟아 붙잡아 끌어옴 · 평타 중: 한 팔로 홱 · 공중: 아래 적을 팔이 쳐올림"),
    };
    static final JobSkills.Skill[] F_AWAKE = {
            new JobSkills.Skill("진흙 대구체", "대구체", 4, 25, 8, "커다란 진흙 구가 14칸 굴러가며 갈고 크게 터짐 + 가시 · 평타 중: 코앞 대폭발 · 공중: 떨어뜨림"),
            new JobSkills.Skill("심연 포옹", "심연", 4, 30, 14, "6칸 안 적 넷까지 한꺼번에 검은 구에 가둠 · 평타 중 · 공중 같음"),
            new JobSkills.Skill("흑태양 강림", "흑태양", 4, 35, 24, "8초 큰 소용돌이 + 머리 위 검은 해 — 때릴 때마다 체력 1 · 평타 중 · 공중: 크게 한 바퀴"),
            new JobSkills.Skill("피의 십자", "십자", 4, 25, 12, "16칸 안 적 셋까지 엑스자 낙인 · 평타 중: 엑스자 세 번 · 공중: 아래 적들에게"),
            new JobSkills.Skill("흑건 폭우 · 저주", "저주우", 4, 20, 8, "앞 6칸 둘레에 검은 흑건 열 자루가 쏟아져 차례로 터짐 · 평타 중: 넷 · 공중: 아래로 여섯"),
            new JobSkills.Skill("심연 늪", "심연늪", 4, 30, 18, "7칸 늪 + 검은 가시 숲 · 가운데로 빨아들임 · 평타 중: 앞 적 밑에 · 공중: 내리찍어"),
            new JobSkills.Skill("진흙 거인 팔", "거인", 4, 35, 16, "하늘에서 거대한 검은 팔이 내려와 앞을 짓뭉갬 (다운) · 평타 중: 땅에서 쳐올림 · 공중: 아래로"),
    };

    static JobSkills.Skill[] list(ServerPlayerEntity p, PlayerData.Entry e) {
        boolean aw = Awaken.active(p);
        return fallen(e) ? (aw ? F_AWAKE : F_LIST) : (aw ? B_AWAKE : B_LIST);
    }
    static String eqv(PlayerData.Entry e) { return fallen(e) ? EQV_FALL : EQV_BODY; }

    /** 기술 쓰기: 같은 칸이라도 땅 · 평타 중 · 공중에 따라 다름 */
    static boolean use(ServerPlayerEntity p, PlayerData.Entry e, int i) {
        boolean air = !p.isOnGround(), chain = Combat.inM1Chain(p), aw = Awaken.active(p);
        int m = air ? 2 : chain ? 1 : 0;
        boolean ok;
        if (fallen(e)) ok = aw ? switch (i) {
            case 0 -> m == 2 ? mudDrop(p, true) : m == 1 ? mudPop(p, true) : mudOrb(p, true);
            case 1 -> abyssHug(p);
            case 2 -> m == 0 ? vortex(p, true) : spinCurse(p, true);
            case 3 -> m == 1 ? xSlash(p, 3) : redX(p, 3, m == 2);
            case 4 -> curseKeys(p, m == 2 ? 6 : m == 1 ? 4 : 10, m, true);
            case 5 -> pool(p, m, true);
            case 6 -> m == 1 ? armRise(p, true) : giantArm(p, m == 2);
            default -> false;
        } : switch (i) {
            case 0 -> m == 2 ? mudDrop(p, false) : m == 1 ? mudPop(p, false) : mudOrb(p, false);
            case 1 -> m == 2 ? hugDive(p) : embrace(p, m == 1 ? 3 : 8);
            case 2 -> m == 0 ? vortex(p, false) : spinCurse(p, false);
            case 3 -> m == 1 ? xSlash(p, 1) : redX(p, 1, m == 2);
            case 4 -> curseKeys(p, m == 2 ? 4 : m == 1 ? 2 : 5, m, false);
            case 5 -> pool(p, m, false);
            case 6 -> m == 2 ? armRise(p, false) : m == 1 ? yank(p) : tendrils(p);
            default -> false;
        };
        else ok = aw ? switch (i) {
            case 0 -> m == 0 ? keyRain(p) : keysVolley(p, m == 2 ? 5 : 3, m == 2, true);
            case 1 -> m == 2 ? dive(p, true) : m == 1 ? stepPalm(p, 2) : flash(p, true);
            case 2 -> m == 2 ? airSpin(p, 2) : keyRise(p, m == 1 ? 0 : 6, true);
            case 3 -> throwSlam(p, m == 1 ? 2 : 3, true, m == 2);
            case 4 -> helix(p, 6, true, m == 2);
            case 5 -> m == 0 ? instantChant(p) : cleansePalm(p);
            case 6 -> crush(p, m == 2 ? -1 : m == 1 ? 4 : 8);
            default -> false;
        } : switch (i) {
            case 0 -> m == 0 ? keysVolley(p, 3, false, false) : m == 1 ? keyFlick(p) : keysVolley(p, 3, true, false);
            case 1 -> m == 2 ? dive(p, false) : m == 1 ? stepPalm(p, 1) : flash(p, false);
            case 2 -> m == 2 ? airSpin(p, 1) : keyRise(p, m == 1 ? 0 : 6, false);
            case 3 -> throwSlam(p, m == 1 ? 2 : 3, false, m == 2);
            case 4 -> helix(p, m == 1 ? 3 : 4, false, m == 2);
            case 5 -> m == 0 ? chant(p) : cleansePalm(p);
            case 6 -> m == 2 ? bodyPress(p) : backSlam(p, m == 1);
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
    static final Hit MUD_TICK = new Hit(1.5f, Hit.Kind.HIT, 10, 0.2, 0, 6, false, false).noParry();
    static final Hit MUD_END = new Hit(5f, Hit.Kind.KNOCK, 20, 1.2, 0.5, 25, false, false).noParry();
    static final Hit HUG_TICK = new Hit(1.4f, Hit.Kind.HIT, 14, 0, 0, 6, false, false).noParry();
    static final Hit HUG_END = new Hit(6f, Hit.Kind.DOWN, 30, 0.6, 0, 40, true, false).noParry();
    static final Hit VORTEX_TICK = new Hit(1.3f, Hit.Kind.HIT, 10, 0, 0, 10, false, false).noParry();
    static final Hit X_BOOM = new Hit(9f, Hit.Kind.KNOCK, 24, 0.8, 0.45, 40, false, false).noParry();
    static final Hit X_SLASH = new Hit(3f, Hit.Kind.HIT, 18, 0.3, 0, 15, false, false);
    static final Hit STICK = new Hit(1f, Hit.Kind.HIT, 10, 0, 0, 4, false, false), STICK_BOOM = new Hit(4f, Hit.Kind.KNOCK, 18, 0.6, 0.35, 15, false, false).noParry();
    static final Hit POOL_TICK = new Hit(0.8f, Hit.Kind.HIT, 6, 0, 0, 0, false, false).noParry();
    static final Hit ARM = new Hit(3f, Hit.Kind.HIT, 30, 0, 0, 20, false, false).noParry(), ARM_UP = new Hit(5f, Hit.Kind.AIR, 30, 0.1, 1.3, 25, false, false).noParry();
    static final Hit GIANT = new Hit(13f, Hit.Kind.DOWN, 40, 0.6, 0, 70, true, true).noParry();

    static void mudBurst(ServerPlayerEntity p, Vec3d c, double r, boolean big) {
        ServerWorld w = p.getServerWorld();
        for (LivingEntity t : near(p, c, r)) Combat.hit(p, t, big ? new Hit(8f, Hit.Kind.KNOCK, 24, 1.5, 0.6, 35, false, false).noParry() : MUD_END);
        Vec3d g = ground(p, c);
        fx(w, g, "plume:" + v(g) + "," + (big ? "4" : "2.6") + "," + (big ? "2" : "1.4") + ",18,11546666," + seed(w));
        WorldFx.ink(w, c, big ? 9 : 6, big ? 2 : 1.4);
        if (big) fx(w, g, "spikes:" + v(g) + ",4,14,40," + seed(w));
        PriestSounds.se(p, PriestSounds.MUD, 1.3f, big ? 0.5f : 0.6f);
    }
    /** 진흙 구체: 땅을 따라 굴림 — 지나가며 여러 번, 끝에서 터짐. 각성: 크고 김 */
    static boolean mudOrb(ServerPlayerEntity p, boolean big) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "prf_mud");
        int life = big ? 30 : 20; double len = big ? 14 : 10, rad = big ? 1.6 : 0.9;
        Tasks.later(6, () -> {
            Vec3d fw = look(p), a = p.getPos().add(0, rad, 0).add(fw.multiply(1.2)), b = a.add(fw.multiply(len));
            fx(w, a, "orb:" + v(a) + "," + v(b) + "," + n(rad) + "," + life + ",16728224,0");
            PriestSounds.se(p, PriestSounds.MUD, 1.2f, 0.9f);
            for (int k = 0; k <= life; k += 4) {
                final int kk = k;
                Tasks.later(k, () -> {
                    Vec3d c = a.lerp(b, Math.min(1, kk / (double) life));
                    for (LivingEntity t : near(p, c, rad + 0.8)) { Combat.hit(p, t, MUD_TICK); t.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30, 1, false, true)); }
                });
            }
            Tasks.later(life, () -> mudBurst(p, b, big ? 3.6 : 2.4, big));
        });
        return true;
    }
    /** 평타 중: 코앞에서 진흙을 바로 터뜨림 */
    static boolean mudPop(ServerPlayerEntity p, boolean big) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "prf_mud");
        Tasks.later(5, () -> {
            Vec3d c = p.getPos().add(0, 1, 0).add(look(p).multiply(1.8));
            fx(w, c, "orb:" + v(c) + "," + v(c) + "," + (big ? "1.6" : "1.0") + ",6,16728224,0");
            Tasks.later(4, () -> mudBurst(p, c, big ? 3.2 : 2.2, big));
        });
        return true;
    }
    /** 공중: 진흙을 아래로 던져 땅에서 흩뿌림 */
    static boolean mudDrop(ServerPlayerEntity p, boolean big) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "prb_a3");
        Tasks.later(4, () -> {
            LivingEntity t = below(p, 8);
            Vec3d a = p.getPos().add(0, 0.5, 0), g = t != null ? t.getPos() : ground(p, p.getPos().add(look(p).multiply(3)));
            fx(w, a, "orb:" + v(a) + "," + v(g.add(0, 0.6, 0)) + "," + (big ? "1.4" : "0.9") + ",8,16728224,0");
            Combat.move(p, new Vec3d(0, 0.3, 0));
            Tasks.later(8, () -> { mudBurst(p, g.add(0, 0.6, 0), big ? 3.6 : 2.6, big); fx(w, g, "pool:" + v(g) + "," + (big ? "3" : "2") + ",50," + seed(w)); });
        });
        return true;
    }

    /** 검은 포옹 (grab 틱에 끌어안음) */
    static boolean embrace(ServerPlayerEntity p, int grab) {
        Motion.play(p, "prf_embrace");
        Tasks.later(grab, () -> {
            List<LivingEntity> ts = Combat.targets(p, 3.2, 50, 1);
            if (ts.isEmpty()) { JobSkills.bar(p, "아무것도 안지 못했다", Formatting.DARK_RED); return; }
            engulf(p, ts.get(0));
        });
        return true;
    }
    static void engulf(ServerPlayerEntity p, LivingEntity t) {
        ServerWorld w = p.getServerWorld();
        Vec3d hold = t.getPos();
        fx(w, chest(t), "orb:" + v(chest(t)) + "," + v(chest(t)) + ",1.5,26,14688314," + t.getId());
        PriestSounds.se(p, PriestSounds.DARK, 0.8f, 1.3f);
        for (int k = 0; k < 6; k++) {
            Tasks.later(2 + k * 4, () -> {
                if (!t.isAlive()) return;
                hold(t, hold);
                Combat.hit(p, t, HUG_TICK);
                WorldFx.burst(w, chest(t), new Vec3d(p.getRandom().nextGaussian(), 0.3, p.getRandom().nextGaussian()), 0.9, 0xE0203A, 0xFF8A9A);
            });
        }
        Tasks.later(26, () -> {
            if (!t.isAlive()) return;
            Combat.hit(p, t, HUG_END);
            fx(w, t.getPos(), "plume:" + v(t.getPos()) + ",2.2,1.2,16,11546666," + seed(w));
            PriestSounds.se(p, PriestSounds.MUD, 1.2f, 0.7f);
        });
    }
    /** 공중: 아래 적을 덮쳐 내려앉으며 가둠 */
    static boolean hugDive(ServerPlayerEntity p) {
        LivingEntity t = below(p, 6);
        Motion.play(p, "prb_dive");
        plunge(p, 0.5, 1.4, 14, at -> {
            Motion.play(p, "prf_embrace");
            LivingEntity x = t != null && t.isAlive() && t.squaredDistanceTo(p) < 16 ? t : closest(p, 3);
            if (x != null) engulf(p, x);
        });
        return true;
    }
    /** 각성 '심연 포옹': 6칸 안 넷까지 한꺼번에 */
    static boolean abyssHug(ServerPlayerEntity p) {
        Motion.play(p, "prf_embrace");
        Tasks.later(8, () -> {
            List<LivingEntity> ts = near(p, p.getPos(), 6);
            ts.sort((a, b) -> Double.compare(a.squaredDistanceTo(p), b.squaredDistanceTo(p)));
            for (int i = 0; i < Math.min(4, ts.size()); i++) engulf(p, ts.get(i));
            if (ts.isEmpty()) JobSkills.bar(p, "아무것도 안지 못했다", Formatting.DARK_RED);
            else PriestSounds.voice(p, "f_laugh");
        });
        return true;
    }

    /** 저주의 소용돌이 (6초, 각성 '흑태양 강림' = 8초 · 크게 · 검은 해 · 때릴 때마다 체력 1) */
    static boolean vortex(ServerPlayerEntity p, boolean big) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "prf_vortex");
        int life = big ? 160 : 120; double r = big ? 3.6 : 2.6;
        fx(w, p.getPos(), "vortex:" + p.getId() + "," + n(r) + "," + life);
        if (big) fx(w, p.getPos().add(0, 9, 0), "blacksun:" + v(p.getPos().add(0, 9, 0)) + ",1.8," + life);
        bbc.item.Bonus.buff(p, bbc.item.Bonus.Key.TAKEN, 0.3, life);
        PriestSounds.se(p, PriestSounds.DARK, 1f, 0.8f);
        PriestSounds.voiceMaybe(p, "f_laugh", big ? 1f : 0.4f);
        for (int k = 8; k <= life; k += 8) {
            Tasks.later(k, () -> {
                if (!p.isAlive()) return;
                for (LivingEntity t : near(p, p.getPos().add(0, 1, 0), r + 0.6)) {
                    Combat.hit(p, t, VORTEX_TICK);
                    if (big) p.heal(1);
                    Vec3d pull = p.getPos().subtract(t.getPos()).multiply(0.18);
                    Combat.move(t, new Vec3d(pull.x, 0.05, pull.z));
                }
            });
        }
        return true;
    }
    /** 평타 중 · 공중: 한 바퀴 휘감기 (1초) */
    static boolean spinCurse(ServerPlayerEntity p, boolean big) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, p.isOnGround() ? "prf_vortex" : "prb_aspin");
        double r = big ? 3.6 : 2.8;
        fx(w, p.getPos(), "vortex:" + p.getId() + "," + n(r) + ",22");
        for (int k = 3; k <= 15; k += 6) Tasks.later(k, () -> {
            if (!p.isOnGround()) Combat.move(p, new Vec3d(0, 0.05, 0));
            for (LivingEntity t : near(p, p.getPos().add(0, 1, 0), r)) { Combat.hit(p, t, VORTEX_TICK); if (big) p.heal(1); }
        });
        PriestSounds.se(p, PriestSounds.DARK, 0.8f, 1.2f);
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

    /** 진흙 늪 (mode 0 발밑 · 1 앞 적 밑 · 2 공중에서 내리찍어). 각성: 크고 가시 · 가운데로 빨아들임 */
    static boolean pool(ServerPlayerEntity p, int mode, boolean big) {
        ServerWorld w = p.getServerWorld();
        if (mode == 2) {
            Motion.play(p, "prb_slam");
            plunge(p, 0.2, 1.6, 16, at -> makePool(p, ground(p, at), big ? 6 : 4, big));
            return true;
        }
        Motion.play(p, mode == 1 ? "prf_yank" : "prf_pool");
        Tasks.later(mode == 1 ? 3 : 6, () -> {
            Vec3d c;
            if (mode == 1) { List<LivingEntity> ts = Combat.targets(p, 5, 45, 1); c = ts.isEmpty() ? p.getPos().add(look(p).multiply(3)) : ts.get(0).getPos(); }
            else c = p.getPos();
            makePool(p, ground(p, c), mode == 1 ? (big ? 4 : 2.6) : (big ? 7 : 5), big);
        });
        return true;
    }
    static void makePool(ServerPlayerEntity p, Vec3d c, double r, boolean big) {
        ServerWorld w = p.getServerWorld();
        int life = 100;
        fx(w, c, "pool:" + v(c) + "," + n(r) + "," + life + "," + seed(w));
        if (big) fx(w, c, "spikes:" + v(c) + "," + n(r * 0.9) + ",20," + life + "," + seed(w));
        PriestSounds.se(p, PriestSounds.MUD, 1.3f, 0.6f);
        for (int k = 10; k <= life; k += 10) Tasks.later(k, () -> {
            for (LivingEntity t : near(p, c.add(0, 0.5, 0), r)) {
                Combat.hit(p, t, POOL_TICK);
                t.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 20, big ? 4 : 2, false, true));
                t.addStatusEffect(new StatusEffectInstance(StatusEffects.JUMP_BOOST, 20, 128, false, false));   // 점프 막힘 (128 = 음수 레벨)
                if (big) { Vec3d in = c.subtract(t.getPos()).multiply(0.12); Combat.move(t, new Vec3d(in.x, 0, in.z)); }
            }
        });
    }

    /** 진흙 팔: 앞으로 검은 팔 셋이 솟아 붙잡아 끌어옴 */
    static boolean tendrils(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "prf_arm");
        Tasks.later(8, () -> {
            Vec3d fw = look(p);
            for (int k = -1; k <= 1; k++) {
                double a = k * 0.35, cs = Math.cos(a), sn = Math.sin(a);
                Vec3d d = new Vec3d(fw.x * cs - fw.z * sn, 0, fw.x * sn + fw.z * cs);
                Vec3d base = ground(p, p.getPos().add(d.multiply(1.5))), tip = base.add(d.multiply(9)).add(0, 1.2, 0);
                fx(w, base, "tendril:" + v(base) + "," + v(tip) + ",0.6,20," + seed(w));
                for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, new Box(base, tip).expand(1.2), x -> ok(p, x))) {
                    Combat.hit(p, t, ARM);
                    Vec3d to = p.getPos().add(fw.multiply(1.8)).subtract(t.getPos());
                    Tasks.later(4, () -> { if (t.isAlive()) Combat.move(t, to.multiply(0.28).add(0, 0.25, 0)); });
                }
            }
            PriestSounds.se(p, PriestSounds.MUD, 1.2f, 0.7f);
        });
        return true;
    }
    /** 평타 중: 한 팔로 홱 */
    static boolean yank(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "prf_yank");
        Tasks.later(3, () -> {
            List<LivingEntity> ts = Combat.targets(p, 6, 35, 1);
            Vec3d base = ground(p, p.getPos().add(look(p).multiply(1.2)));
            Vec3d tip = ts.isEmpty() ? base.add(look(p).multiply(6)).add(0, 1, 0) : chest(ts.get(0));
            fx(w, base, "tendril:" + v(base) + "," + v(tip) + ",0.5,14," + seed(w));
            if (!ts.isEmpty()) {
                LivingEntity t = ts.get(0);
                Combat.hit(p, t, ARM);
                Vec3d to = p.getPos().add(look(p).multiply(1.5)).subtract(t.getPos());
                Tasks.later(3, () -> { if (t.isAlive()) Combat.move(t, to.multiply(0.3).add(0, 0.2, 0)); });
            }
            PriestSounds.se(p, PriestSounds.MUD, 0.9f, 1.1f);
        });
        return true;
    }
    /** 공중 · 평타 중(각성): 적 발밑에서 검은 팔이 쳐올림 */
    static boolean armRise(ServerPlayerEntity p, boolean big) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, p.isOnGround() ? "prf_yank" : "prb_a3");
        Tasks.later(4, () -> {
            LivingEntity t = p.isOnGround() ? PriestJob.aimed(p, 10) : below(p, 8);
            if (t == null) t = closest(p, 6);
            if (t == null) return;
            Vec3d g = ground(p, t.getPos());
            fx(w, g, "tendril:" + v(g.subtract(0.4, 0, 0)) + "," + v(g.add(0.3, big ? 5 : 3.5, 0)) + "," + (big ? "1.2" : "0.8") + ",16," + seed(w));
            Combat.hit(p, t, big ? new Hit(7f, Hit.Kind.AIR, 34, 0.1, 1.5, 30, false, false).noParry() : ARM_UP);
            if (!p.isOnGround()) Combat.move(p, new Vec3d(0, 0.3, 0));
            PriestSounds.se(p, PriestSounds.MUD, 1.1f, 0.8f);
        });
        return true;
    }
    /** 각성 '진흙 거인 팔': 하늘에서 거대한 검은 팔이 내려와 앞을 짓뭉갬 */
    static boolean giantArm(ServerPlayerEntity p, boolean air) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, air ? "prb_a3" : "prf_arm");
        LivingEntity aim = air ? below(p, 10) : PriestJob.aimed(p, 14);
        Vec3d c = ground(p, aim != null ? aim.getPos() : p.getPos().add(look(p).multiply(air ? 2 : 6)));
        WorldFx.warn(w, 0, c, look(p), 3.2, 0, 10);
        Tasks.later(10, () -> {
            Vec3d top = c.add(-look(p).x * 3, 12, -look(p).z * 3);
            fx(w, top, "tendril:" + v(top) + "," + v(c.add(0, 0.4, 0)) + ",2.2,24," + seed(w));
        });
        Tasks.later(14, () -> {
            for (LivingEntity t : near(p, c.add(0, 0.6, 0), 3.4)) Combat.hit(p, t, GIANT);
            fx(w, c, "plume:" + v(c) + ",4.5,2.4,20,11546666," + seed(w));
            fx(w, c, "spikes:" + v(c) + ",3.4,14,40," + seed(w));
            rocks(p, c, 10, 1.0, 3.4);
            WorldFx.flash(w, c.add(0, 1, 0), 1.8);
            PriestSounds.se(p, PriestSounds.DARK, 1.2f, 0.5f);
        });
        return true;
    }

    // ═════════ 각성 · 각성기 ═════════
    static void awaken(ServerPlayerEntity p, PlayerData.Entry e) {
        ServerWorld w = p.getServerWorld();
        if (fallen(e)) {
            Motion.play(p, "prf_vortex");
            WorldFx.ring(w, p.getPos().add(0, 1, 0), new Vec3d(0, 0, 1).rotateY((float) Math.toRadians(-p.getYaw())), 0.6, 1.8, 0.14, 16, 0xE0203A);
            dim(w, p.getPos(), 16, 0x5A0010, 0.35, 16);
            WorldFx.puff(w, p.getPos().add(0, 0.1, 0), 1.4, 16, 0xF0E0E8);
            PriestSounds.voice(p, "f_awaken");
            PriestSounds.se(p, PriestSounds.DARK, 1.2f, 1f);
            JobSkills.bar(p, "✝ 진흙의 축복 — 피해 ×1.25 · 기술이 바뀜", Formatting.DARK_RED);
        } else {
            Motion.play(p, "pr_awaken");
            WorldFx.halo(w, p.getPos().add(0, 0.1, 0), 3, 30);
            WorldFx.ring(w, p.getPos().add(0, 1, 0), new Vec3d(0, 1, 0), 0.4, 2.2, 0.12, 14, 0xFFF0D0);
            PriestSounds.voice(p, "awaken");
            JobSkills.bar(p, "✝ 성령 강림 — 피해 ×1.2 · 기술이 바뀜", Formatting.YELLOW);
        }
    }

    static final Hit RUSH = new Hit(1.6f, Hit.Kind.HIT, 16, 0.05, 0, 8, false, false).noParry();
    static final Hit RUSH_END = new Hit(12f, Hit.Kind.KNOCK, 30, 2.4, 0.6, 60, true, false).noParry();
    /** 체술 각성기 '섬광 연무': 컷인 → 붉은 빛 돌진 → 장타 6연타 → 쌍장 */
    static boolean rushUlt(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        cutin(p, 0xC81828, 26);
        PriestSounds.voice(p, "ult_start");
        Motion.play(p, "prb_rush");
        Combat.invuln(p, 44);
        dash(p, 4, 12, 1.3, (t, start) -> {
            Combat.move(p, Vec3d.ZERO);
            WorldFx.beam(w, start.add(0, 1, 0), p.getPos().add(0, 1, 0), 0.5, 10, 0xFF2A3A);
            if (t == null) return;
            Vec3d hold = t.getPos();
            String[] m = {"prb_1", "prb_2", "prb_3", "prb_1", "prb_2", "prb_4"};
            for (int k = 0; k < m.length; k++) {
                final int kk = k;
                Tasks.later(1 + k * 4, () -> {
                    if (!t.isAlive()) return;
                    Motion.play(p, m[kk]);
                    hold(t, hold);
                    Combat.hit(p, t, RUSH);
                    palmFx(w, t, 0.9 + kk * 0.08, false);
                    PriestSounds.se(p, PriestSounds.PALM, 0.9f, 0.9f + kk * 0.05f);
                });
            }
            Tasks.later(26, () -> { Motion.play(p, "prb_5"); PriestSounds.voice(p, "ult_end"); });
            Tasks.later(32, () -> {
                if (!t.isAlive()) return;
                Combat.hit(p, t, RUSH_END);
                Vec3d c = chest(t);
                fx(w, c, "palm:" + v(c) + ",2.2,10,15742010");
                WorldFx.flash(w, c, 2.4);
                WorldFx.ring(w, c, look(p), 0.5, 3.0, 0.2, 10, 0xFFFFFF);
                dim(w, c, 8, 0xFFFFFF, 0.35, 18);
                PriestSounds.se(p, PriestSounds.PALM_BIG, 1.4f, 0.75f);
            });
        });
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
        Combat.invuln(p, 30);
        LivingEntity aim = PriestJob.aimed(p, 16);
        Vec3d c = aim != null ? aim.getPos() : p.getPos().add(look(p).multiply(5));
        Vec3d sun = c.add(0, 14, 0);
        dim(w, c, 120, 0x6A0012, 0.3, 22);
        fx(w, sun, "blacksun:" + v(sun) + ",3.2,120");
        Tasks.later(10, () -> {
            fx(w, c, "pillar:" + v(c) + ",14,2.4,100");
            fx(w, c, "spikes:" + v(c) + ",6.5,28,100," + seed(w));
            fx(w, ground(p, c), "pool:" + v(ground(p, c)) + ",6,100," + seed(w));
            PriestSounds.se(p, PriestSounds.DARK, 1.4f, 0.6f);
        });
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
            if (!fallen(e) || !bbc.combat.CombatMode.active(p) || !p.isAlive()) continue;
            fx(p.getServerWorld(), p.getPos(), "wisp:" + p.getId() + ",24");
        }
    }
}
