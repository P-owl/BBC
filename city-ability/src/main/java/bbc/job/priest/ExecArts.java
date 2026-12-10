package bbc.job.priest;

import bbc.combat.Awaken;
import bbc.combat.Combat;
import bbc.combat.CombatMode;
import bbc.combat.Hit;
import bbc.combat.Motion;
import bbc.combat.WorldFx;
import bbc.core.PlayerData;
import bbc.core.Tasks;
import bbc.job.JobSkills;
import bbc.job.Stamina;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static bbc.job.priest.BodyArts.*;

/**
 * 대행자 · 의체 집행자 (봉인 수녀 자리를 대신함 — 저장된 스타일 id "seal" 그대로라 고른 사람은 자동으로 옮겨짐).
 * 모든 기술은 받은 전투 영상(3화)의 장면과 TYPE-MOON 위키 설명에 맞춤 — 근거는 각 기술 위 주석의 영상 시간. 구간표: 작업 폴더 scenes.md
 *   위키: 반사신경 · 격투술 · 괴력(소파를 차냄 · 벽에 박음) · 총탄 회피 · 흑건으로 베고 던짐 · 잔해를 가루로 · 팔뚝에서 칼날 · 로켓 발사
 *   흑건: 손가락 사이 한 손 세 자루 (빨간 손잡이) · 박히면 불붙는 흑건(위키 Black Key — Cremation Rite)은 영상 4:38~4:43 에서 씀
 * 오른팔 의수: 평소엔 장갑 낀 손, 각성하면 금속 관절이 드러남 (클라이언트 AutomailRender "#prosth:*")
 */
public final class ExecArts {
    private ExecArts() {}
    private static final String P = PriestJob.P;

    /** 각성 연출 앞부분 (주먹을 쥐기 전): 의수를 아직 안 드러냄 */
    private static final java.util.Map<UUID, Long> HIDE = new java.util.concurrent.ConcurrentHashMap<>();
    static boolean hidden(ServerPlayerEntity p) { Long t = HIDE.get(p.getUuid()); return t != null && Combat.now() < t; }

    public static boolean exec(PlayerData.Entry e) {
        return PriestJob.is(e) && PriestJob.rank(e) >= 3 && PriestJob.Style.of(e) == PriestJob.Style.SEAL && !e.flag(P + "fallen");
    }
    static final String EQV = "prx1";

    static final JobSkills.Skill[] X_LIST = {
            new JobSkills.Skill("흑건 연격", "연격", 3, 18, 8, "넓게 버티고 서서 양손 흑건으로 사방을 아홉 번 베어 잔해를 가루로 (영상 1:56~1:58) → 차올려 띄움 (2:02) · 맞으면 끊김 · 평타 중: 차올리기만 · 공중: 베기 둘"),
            new JobSkills.Skill("잔해 가르기", "가르기", 3, 18, 6, "흑건을 크게 내리그어 앞 3.5칸을 벰 — 날아오던 것(화살·투사체)도 가루로 (영상 1:49)"),
            new JobSkills.Skill("원호 베기", "원호", 3, 20, 7, "제자리에서 두 바퀴 원을 그리며 벰 — 둘레 3칸 (영상 1:56~1:58)"),
            new JobSkills.Skill("돌진 강타", "강타", 3, 22, 8, "흑건 쥔 주먹으로 6칸 돌진 — 맞은 적을 멀리 박아 넣음 (영상 1:59~2:01) · 평타 중: 3칸"),
            new JobSkills.Skill("차올리기", "차올리기", 3, 16, 6, "높이 차올려 띄움 (영상 2:02) · 날아오던 투사체도 차냄 (0:36 소파)"),
            new JobSkills.Skill("흑건 투척", "투척", 3, 18, 7, "몸을 젖혀 흑건 세 자루를 길게 던짐 — 18칸 · 맞으면 크게 밀림 (영상 3:51 · 4:14)"),
            new JobSkills.Skill("십자 받아내기", "받아내기", 3, 22, 10, "양손 흑건을 X 자로 1초 받쳐 듦 — 그 사이 맞으면 피해 없이 밀어내며 벰 (영상 2:09~2:13)"),
            new JobSkills.Skill("팔뚝 칼날", "칼날", 3, 24, 12, "팔뚝에서 칼날을 펼쳐 붙잡힘·경직을 풀고 둘레를 벰 (영상 5:20~5:25 · 위키)"),
    };
    static final JobSkills.Skill[] X_AWAKE = {
            X_LIST[0], X_LIST[2], X_LIST[3],
            new JobSkills.Skill("발판 도약", "도약", 3, 22, 8, "높이 뛰어올라 공중에서 흑건을 아래로 흩뿌림 (영상 3:44~3:47)"),
            new JobSkills.Skill("톱날 질주", "톱날", 3, 20, 7, "정강이 톱날을 바닥에 박고 타고 미끄러짐 (12칸) — 꾹 누르면 스태미나가 바닥날 때까지 계속 · 벽은 타고 오름 · 닿은 적을 갈아냄 · 도중에 다른 기술로 끊어 쓸 수 있음"),
            new JobSkills.Skill("총탄 피하기", "피하기", 3, 16, 5, "바라보는 쪽 옆으로 몸을 날려 피함 — 잠깐 무적 (영상 6:03~6:06 · 위키)"),
            new JobSkills.Skill("의수 주먹", "의수", 3, 24, 9, "금속 의수로 내리꽂는 주먹 — 땅이 갈라지며 2.5칸 (영상 6:49~7:00)"),
            new JobSkills.Skill("처단 선고", "선고", 3, 40, 90, "바라보는 상대 하나와 마주 서는 장면 (영상 6:16~7:09) — 그 상대에게만 90초 동안 주는 피해 ×2 · 받는 피해 ×0.4 · 이동 +20%"),
    };
    static JobSkills.Skill[] list(ServerPlayerEntity p) { return Awaken.active(p) ? X_AWAKE : X_LIST; }

    static final Hit X_CUT = new Hit(2.4f, Hit.Kind.HIT, 12, 0.25, 0, 6, false, false), X_KICK = new Hit(2.8f, Hit.Kind.HIT, 14, 0.5, 0.1, 8, false, false);
    static final Hit X_PUNCH = new Hit(3.5f, Hit.Kind.KNOCK, 18, 1.2, 0.25, 14, false, false), X_CLEAVE = new Hit(4.5f, Hit.Kind.HIT, 20, 0.5, 0, 16, false, false);
    static final Hit X_ARC = new Hit(3f, Hit.Kind.KNOCK, 16, 0.9, 0.2, 10, false, false), X_RAM = new Hit(5f, Hit.Kind.KNOCK, 26, 2.6, 0.35, 24, true, false);
    static final Hit X_UP = new Hit(3.5f, Hit.Kind.AIR, 24, 0.2, 1.0, 14, false, false), X_THROW = new Hit(4f, Hit.Kind.KNOCK, 20, 1.6, 0.2, 14, false, false);
    static final Hit X_COUNTER = new Hit(4.5f, Hit.Kind.KNOCK, 22, 1.8, 0.3, 20, false, false), X_BLADE = new Hit(3.5f, Hit.Kind.HIT, 18, 0.7, 0.1, 14, false, false);
    static final Hit X_RAIN = new Hit(2.2f, Hit.Kind.HIT, 14, 0.05, 0, 6, false, false), X_FIRE = new Hit(3.5f, Hit.Kind.HIT, 18, 0.3, 0.1, 12, false, false);
    static final Hit X_SAW = new Hit(3f, Hit.Kind.HIT, 18, 0.2, 0.1, 12, false, false), X_SAW_TICK = new Hit(1.5f, Hit.Kind.HIT, 10, 0.05, 0, 6, false, false);
    static final Hit X_IRON = new Hit(6.5f, Hit.Kind.DOWN, 30, 0.8, 0.3, 30, true, false);
    static final Hit X_ULT = new Hit(6f, Hit.Kind.AIR, 30, 0.1, 1.4, 40, true, false).noParry(), X_ULT_END = new Hit(16f, Hit.Kind.KNOCK, 40, 1.6, 0.8, 50, true, false).noParry();
    private static final int STEEL = 0xC8D4DC, TEAL = 0x6FB8B0, FIRE = 0xFF9A30, EMBER = 0xFF5A20, PURPLE = 0xB080FF, WHITE = 0xF2F6FA;

    private static boolean holy(LivingEntity t) { return PriestJob.unholy(t); }
    private static void xHit(ServerPlayerEntity p, LivingEntity t, Hit h) { Combat.hit(p, t, holy(t) ? h.withDamage(h.damage() * 1.5f) : h); }
    private static void swish(ServerPlayerEntity p, float pitch) { p.getServerWorld().playSound(null, p.getBlockPos(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 0.9f, pitch); }
    private static void thud(ServerPlayerEntity p, float pitch) { p.getServerWorld().playSound(null, p.getBlockPos(), SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, SoundCategory.PLAYERS, 1.1f, pitch); }
    private static void clank(ServerPlayerEntity p, float pitch) { p.getServerWorld().playSound(null, p.getBlockPos(), SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.PLAYERS, 0.5f, pitch); }
    /** 흑건을 손가락 사이에 (오른손 0 · 왼손 1 · 양손 2) */
    private static void keys(ServerPlayerEntity p, int ticks, int hand) { PriestJob.hkeys(p, ticks, 3, false, hand); }
    /** 앞 range 칸 halfDeg 안 — 한 번씩 */
    private static void front(ServerPlayerEntity p, double range, double halfDeg, int max, Hit h, Set<UUID> got) {
        for (LivingEntity t : Combat.targets(p, range, halfDeg, max)) if (got == null || got.add(t.getUuid())) xHit(p, t, h);
    }

    static boolean use(ServerPlayerEntity p, PlayerData.Entry e, int i) {
        if (sliding(p)) { if (Awaken.active(p) && i == 4) return false; cutSlide(p); }
        int m = !p.isOnGround() ? 2 : Combat.inM1Chain(p) ? 1 : 0;
        if (Awaken.active(p)) return switch (i) {
            case 0 -> combo(p, m);
            case 1 -> arc(p);
            case 2 -> ram(p, m);
            case 3 -> leap(p);
            case 4 -> saw(p);
            case 5 -> dodge(p);
            case 6 -> ironFist(p);
            case 7 -> verdict(p);
            default -> false;
        };
        return switch (i) {
            case 0 -> combo(p, m);
            case 1 -> cleave(p);
            case 2 -> arc(p);
            case 3 -> ram(p, m);
            case 4 -> kick(p);
            case 5 -> throwLong(p);
            case 6 -> cross(p);
            case 7 -> blade(p);
            default -> false;
        };
    }

    // ═════════ 기본 ═════════
    /** 1:56.3~1:58.1: 다리를 넓게 버티고 서서 양손 흑건으로 사방을 잇달아 크게 벰 — 벨 때마다 날아든 잔해가 가루로 터짐 (희고 푸른 큰 호 · 흑건 세 줄기 · 보랏빛 반짝)
     *  → 2:02 오른발을 곧게 차올려 띄움. 평타 중: 차올리기만 · 공중: 베기 둘 */
    static final int[] REND_T = {5, 9, 13, 17, 21, 25, 29, 33, 37};
    private static final double[] REND_TILT = {55, 40, 5, 85, -50, -5, 62, -45, 8}, REND_YAW = {12, -14, 18, 0, 10, -18, 12, -10, 0}, REND_R = {1.9, 1.8, 2.1, 1.8, 1.9, 2.1, 2.3, 1.9, 2.5};
    private static final boolean[] REND_REV = {false, true, false, false, false, true, false, true, false};
    static final int COMBO_KICK = 43;
    static final Hit X_REND = new Hit(0.9f, Hit.Kind.HIT, 10, 0.04, 0, 4, false, false), X_LAUNCH = new Hit(4f, Hit.Kind.AIR, 26, 0.35, 1.25, 16, false, false);
    private static final int ARC = 0xEAFBFF, ARC_GLOW = 0x5EC4E6, DUST = 0x7A6C5E, DUST_DK = 0x4E443C, VIOLET = 0xA090FF;
    private static final Map<UUID, Long> COMBO = new HashMap<>();

    static boolean combo(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        if (m == 1) { Motion.play(p, "pex_combo_kick"); Tasks.later(4, () -> launchKick(p)); return true; }
        if (m == 2) {
            Motion.play(p, "pex_aircut");
            keys(p, 12, 2);
            for (int k = 0; k < 2; k++) { final int kk = k; Tasks.later(3 + k * 5, () -> { front(p, 3, 70, 3, X_CUT, null); swish(p, 1.2f + kk * 0.1f);
                WorldFx.slash(w, p.getPos().add(0, 1, 0).add(look(p).multiply(1.2)), look(p), 2.0, kk == 0 ? 50 : -40, kk == 1, ARC); }); }
            return true;
        }
        PriestSounds.voiceMaybe(p, "hx_go", 0.35f);
        Motion.play(p, "pex_combo");
        keys(p, COMBO_KICK + 2, 2);   // 양손에 세 자루씩
        long id = Combat.now();
        COMBO.put(p.getUuid(), id);
        for (int k = 0; k < REND_T.length; k++) { final int kk = k; Tasks.later(REND_T[k] - 1, () -> { if (comboOn(p, id)) rend(p, kk); }); }
        Tasks.later(COMBO_KICK, () -> { if (comboOn(p, id)) { COMBO.remove(p.getUuid()); launchKick(p); } });
        return true;
    }
    /** 맞거나 쓰러지면 남은 베기는 끊김 */
    private static boolean comboOn(ServerPlayerEntity p, long id) {
        Long cur = COMBO.get(p.getUuid());
        if (cur == null || cur != id) return false;
        if (!p.isAlive() || p.isRemoved() || !Combat.canAct(p)) { COMBO.remove(p.getUuid()); return false; }
        return true;
    }
    private static Vec3d yawed(Vec3d f, double deg) { double r = Math.toRadians(deg), c = Math.cos(r), s = Math.sin(r); return new Vec3d(f.x * c - f.z * s, 0, f.x * s + f.z * c); }
    /** 한 번 벰: 큰 호 (희게 + 푸른 번짐) · 손 가까이 흑건 세 줄기 · 호 앞에서 잔해가 터져 가루로 */
    private static void rend(ServerPlayerEntity p, int k) {
        ServerWorld w = p.getServerWorld();
        Vec3d f = yawed(look(p), REND_YAW[k]), chest = p.getPos().add(0, 1.05, 0), o = chest.subtract(f.multiply(0.35));
        double r = REND_R[k], tilt = REND_TILT[k];
        boolean rev = REND_REV[k];
        WorldFx.slash(w, o, f, r, tilt, rev, ARC, 0.45);              // 흰 초승달 (영상의 호는 가늘고 끝이 뾰족)
        WorldFx.slash(w, o, f, r + 0.14, tilt, rev, ARC_GLOW, 0.26);  // 바깥 가장자리 푸른 번짐
        if (k == REND_T.length - 1) {   // 마지막: 두 팔을 펼쳐 둥글게 한 바퀴
            WorldFx.slash(w, o, f.multiply(-1), r, tilt, !rev, ARC, 0.45);
            WorldFx.ring(w, chest, new Vec3d(0, 1, 0), 0.8, 3.0, 0.18, 9, ARC_GLOW);
        }
        keyLines(w, o, f, r * 0.55, tilt, rev);
        // 잔해를 가루로: 호 앞쪽 (오른쪽·왼쪽으로 번갈아)
        Vec3d side = new Vec3d(-f.z, 0, f.x).multiply((k % 2 == 0 ? 1 : -1) * 0.6);
        Vec3d cut = o.add(f.multiply(r * 0.85)).add(side).add(0, (k % 3 - 1) * 0.35, 0);
        fx(w, cut, "rocks:" + v(cut) + ",2,0.32,24," + seed(w) + "," + n(p.getY()));   // 공중에서 터진 조각이 발밑 높이로 떨어짐
        WorldFx.puff(w, cut, 0.7, 12, DUST);
        WorldFx.burst(w, cut, f, 0.55, DUST_DK, DUST);
        if (k == 3 || k == 7) WorldFx.glint(w, o.add(f.multiply(r)).add(0, 0.4, 0), 1.1, VIOLET);
        // 날아드는 것 (투사체) 은 베어 떨굼
        for (ProjectileEntity pr : w.getEntitiesByClass(ProjectileEntity.class, p.getBoundingBox().expand(3.2), x -> x.getOwner() != p)) {
            WorldFx.puff(w, pr.getPos(), 0.6, 10, DUST); pr.discard();
        }
        for (LivingEntity t : near(p, chest, 3.2)) xHit(p, t, X_REND);
        swish(p, 1.0f + (k % 4) * 0.12f);
        if (k % 2 == 0) PriestSounds.se(p, PriestSounds.ROCK, 0.5f, 1.3f + (k % 3) * 0.1f);
    }
    /** 흑건 세 자루가 긋는 가는 줄기 셋 (손 가까이, 큰 호 안쪽) */
    private static void keyLines(ServerWorld w, Vec3d o, Vec3d f, double r, double tilt, boolean rev) {
        Vec3d rt = new Vec3d(-f.z, 0, f.x);
        double t = Math.toRadians(tilt);
        Vec3d side = rt.multiply(Math.cos(t)).add(0, Math.sin(t), 0);
        for (int j = 0; j < 3; j++) {
            double rad = r + j * 0.13;
            List<Vec3d> pts = new ArrayList<>();
            for (int i = 0; i <= 10; i++) {
                double a = Math.PI * ((rev ? 10 - i : i) / 10.0 - 0.5) * 0.85;
                pts.add(o.add(f.multiply(Math.cos(a) * rad)).add(side.multiply(-Math.sin(a) * rad)));
            }
            WorldFx.path(w, pts, 0.035, 5, 0xFFFFFF, true);
        }
    }
    /** 2:02: 오른발을 곧게 차올려 상대를 높이 띄움 */
    private static void launchKick(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Vec3d f = look(p);
        for (ProjectileEntity pr : w.getEntitiesByClass(ProjectileEntity.class, p.getBoundingBox().expand(3), x -> x.getOwner() != p)) { pr.setVelocity(f.x * 0.6, 1.4, f.z * 0.6); pr.setOwner(p); }
        for (LivingEntity t : Combat.targets(p, 3.0, 70, 3)) { xHit(p, t, X_LAUNCH); WorldFx.lines(w, t, 12); }
        WorldFx.kick(w, p.getPos().add(0, 1.3, 0).add(f.multiply(0.9)), f.multiply(0.4).add(0, 1, 0).normalize());
        WorldFx.puff(w, p.getPos().add(0, 0.15, 0), 1.2, 14, DUST);
        thud(p, 0.9f);
    }
    /** 1:49: 날아든 큰 잔해를 흑건으로 내리그어 가루로 */
    static boolean cleave(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        PriestSounds.voice(p, "hx_hard");
        Motion.play(p, "pex_cleave");
        keys(p, 16, 0);
        Tasks.later(9, () -> {
            Vec3d f = look(p), c = p.getPos().add(0, 1.1, 0).add(f.multiply(1.6));
            for (ProjectileEntity pr : w.getEntitiesByClass(ProjectileEntity.class, p.getBoundingBox().expand(4), x -> x.getOwner() != p && x.getPos().subtract(p.getPos()).dotProduct(f) > -0.5)) {
                WorldFx.puff(w, pr.getPos(), 0.6, 10, 0x9A948C); pr.discard();
            }
            front(p, 3.5, 70, 5, X_CLEAVE, null);
            WorldFx.slash(w, c, f, 2.8, 55, true, WHITE);   // 오른 위 → 왼 아래 비스듬히 (세로로 세우면 앞에서 판처럼 보였음 — 게임 촬영)
            rocks(p, c.subtract(0, 1.1, 0), 6, 0.45, 0);    // 잔해가 부서져 흩어짐 (1:49.5)
            WorldFx.puff(w, c, 0.6, 10, 0x9A948C);
            swish(p, 0.8f);
        });
        return true;
    }
    /** 1:56~1:58: 제자리에서 원을 그리며 연속 베기 (푸른 흰 호) */
    static boolean arc(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "pex_arc");
        keys(p, 18, 2);
        Set<UUID> got1 = new HashSet<>(), got2 = new HashSet<>();
        for (int k = 0; k < 2; k++) {
            final Set<UUID> got = k == 0 ? got1 : got2; final int kk = k;
            Tasks.later(5 + k * 7, () -> {
                for (LivingEntity t : near(p, p.getPos().add(0, 1, 0), 3)) if (got.add(t.getUuid())) xHit(p, t, X_ARC);
                WorldFx.ring(w, p.getPos().add(0, 0.9 + kk * 0.3, 0), new Vec3d(0, 1, 0), 2.6, 2.8, 0.18, 8, 0xBFE6F0);
                swish(p, 1.0f + kk * 0.15f);
            });
        }
        return true;
    }
    /** 1:59~2:01: 흑건 쥔 주먹으로 몸째 돌진 — 벽에 박아 넣음 */
    static boolean ram(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        PriestSounds.voice(p, "hx_ram");
        Motion.play(p, "pex_ram");
        keys(p, 14, 2);
        Vec3d f = look(p);
        int steps = m == 1 ? 4 : 8;
        Set<UUID> got = new HashSet<>();
        for (int k = 0; k < steps; k++) {
            Tasks.later(3 + k, () -> {
                Combat.move(p, f.multiply(0.8));
                for (LivingEntity t : near(p, p.getPos().add(f.multiply(0.9)).add(0, 1, 0), 1.6)) if (got.add(t.getUuid())) {
                    xHit(p, t, X_RAM); thud(p, 0.6f);
                    Vec3d c = chest(t); WorldFx.burst(w, c, f, 1.2, WHITE, STEEL); bbc.combat.Fx.shakeAround(w, c, 8, 0.5f);
                }
                WorldFx.puff(w, p.getPos().add(0, 0.1, 0), 0.4, 6, 0xC8C8D0);
            });
        }
        return true;
    }
    /** 2:02 하이킥 · 0:36 날아온 것을 차냄 */
    static boolean kick(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "pex_kick");
        Tasks.later(4, () -> {
            Vec3d f = look(p);
            for (ProjectileEntity pr : w.getEntitiesByClass(ProjectileEntity.class, p.getBoundingBox().expand(3), x -> x.getOwner() != p)) {
                pr.setVelocity(f.x * 1.4, 0.5, f.z * 1.4); pr.setOwner(p);
            }
            front(p, 2.8, 55, 3, X_UP, null);
            WorldFx.kick(w, p.getPos().add(0, 1.4, 0).add(f.multiply(1.0)), f);
            thud(p, 1.1f);
        });
        return true;
    }
    /** 3:51 · 4:14: 몸을 젖혀 흑건을 길게 던짐 — 빛나는 원호를 그리며 날아감 (위키 Iron Plate Effect: 던지기 기술로 충격을 키움) */
    static boolean throwLong(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "pex_throw");
        keys(p, 7, 0);
        Tasks.later(7, () -> {
            Vec3d o = p.getEyePos(), d = p.getRotationVec(1f);
            for (int k = -1; k <= 1; k++) {
                Vec3d dir = d.rotateY((float) Math.toRadians(k * 4));
                fx(w, o, "keys:" + v(o) + "," + n(dir.x) + "," + n(dir.y) + "," + n(dir.z) + ",1,0,18,5,-1");
            }
            Set<UUID> got = new HashSet<>();
            for (double s = 1; s <= 18; s += 0.8) for (LivingEntity t : near(p, o.add(d.multiply(s)), 1.1)) if (got.add(t.getUuid())) {
                xHit(p, t, X_THROW); WorldFx.ring(w, chest(t), d, 0.2, 1.3, 0.1, 8, 0xFFE2A0);
            }
            swish(p, 1.4f);
        });
        return true;
    }
    /** 2:09~2:13: 양손 흑건을 X 자로 — 위에서 짓누르는 걸 받아냄 */
    static boolean cross(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        PriestSounds.voice(p, "hx_cross");
        Motion.play(p, "pex_cross");
        keys(p, 22, 2);
        Combat.counterWindow(p, 20, true, 4.5, atk -> {
            Motion.play(p, "pex_cross_cut");
            keys(p, 10, 2);
            Vec3d c = p.getEyePos().add(look(p).multiply(1.2));
            WorldFx.flash(w, c, 1.6);
            WorldFx.slash(w, c, look(p), 2.4, 90, false, WHITE);
            WorldFx.slash(w, c, look(p), 2.4, 90, true, WHITE);
            xHit(p, atk, X_COUNTER);
            clank(p, 1.6f);
        });
        return true;
    }
    /** 5:20~5:25: 팔뚝에서 칼날이 펼쳐져 붙잡은 손을 끊어냄 (위키: 제스터에게 붙잡혔을 때) */
    static boolean blade(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "pex_blade");
        Motion.play(p, "#prosth:blade");
        Combat.clearStun(p);
        Combat.invuln(p, 6);
        Tasks.later(4, () -> {
            for (LivingEntity t : near(p, p.getPos().add(0, 1, 0), 2.6)) xHit(p, t, X_BLADE);
            WorldFx.ring(w, p.getPos().add(0, 1.1, 0), new Vec3d(0, 1, 0), 1.6, 2.4, 0.14, 8, WHITE);
            clank(p, 1.8f);
        });
        Tasks.later(24, () -> Motion.play(p, Awaken.active(p) ? "#prosth:hold" : "#prosth:off"));
        return true;
    }

    // ═════════ 각성 ═════════
    /** 3:44~3:47: 던져진 차를 발판 삼아 높이 뛰어 → 공중에서 흑건을 아래로 흩뿌림 */
    static boolean leap(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "pex_leap");
        Vec3d f = look(p);
        if (p.isOnGround()) Combat.move(p, new Vec3d(f.x * 0.45, 1.1, f.z * 0.45));
        keys(p, 18, 2);
        Tasks.later(10, () -> {
            Combat.move(p, new Vec3d(0, 0.15, 0));
            Vec3d o = p.getPos().add(0, 1, 0);
            for (int k = 0; k < 8; k++) {
                final int kk = k;
                Tasks.later(k, () -> {
                    double a = (kk / 8.0 - 0.5) * 1.6 + Math.atan2(f.z, f.x), r = 2 + w.random.nextDouble() * 3;
                    Vec3d g = ground(p, p.getPos().add(Math.cos(a) * r, 0, Math.sin(a) * r)), d = g.subtract(o).normalize();
                    fx(w, o, "keys:" + v(o) + "," + n(d.x) + "," + n(d.y) + "," + n(d.z) + ",1,0," + n(o.distanceTo(g)) + ",4,-1");
                    for (LivingEntity t : near(p, g.add(0, 1, 0), 1.5)) xHit(p, t, X_RAIN);
                    WorldFx.sparks(w, g.add(0, 0.1, 0), 0.25, 4, 4, WHITE);
                });
            }
            swish(p, 1.3f);
        });
        return true;
    }
    /** 5:52~5:56: 뛰어올라 무릎을 당김 → 정강이 톱날을 바닥(벽)에 박고 그걸 타고 미끄러져 나감 (불꽃은 뒤로 끌리는 발) — 꾹 누르는 동안 스태미나가 바닥날 때까지 */
    static final int SAW_GO = 6, SAW_MIN = 16, SAW_MAX = 240;
    static final double SAW_SPEED = 0.82, SAW_DRAIN = 1.6;
    private static final Map<UUID, Slide> SLIDES = new HashMap<>();
    private static final class Slide { int slot, t, climbed; boolean done; final Map<UUID, int[]> hits = new HashMap<>(); }
    static boolean sliding(ServerPlayerEntity p) { return SLIDES.containsKey(p.getUuid()); }

    static boolean saw(ServerPlayerEntity p) {
        if (sliding(p)) return false;
        PriestSounds.voice(p, "hx_go");
        Motion.play(p, "pex_saw");
        Motion.play(p, "#prosth:saw");
        if (p.isOnGround()) Combat.move(p, look(p).multiply(0.3).add(0, 0.32, 0));   // 짧게 뛰어오름
        Slide s = new Slide();
        s.slot = CombatMode.lastSlot(p);
        SLIDES.put(p.getUuid(), s);
        Tasks.later(1, () -> slideTick(p, s));
        return true;
    }

    private static void slideTick(ServerPlayerEntity p, Slide s) {
        if (s.done) return;
        s.t++;
        Combat.afterSkill(p, 2);   // 미끄러지는 동안 평타 막음
        if (!p.isAlive() || p.isRemoved() || !CombatMode.active(p) || !Combat.canAct(p)) { slideEnd(p, s, false); return; }
        if (s.t >= SAW_GO) {
            if (s.t >= SAW_MAX) { slideEnd(p, s, true); return; }
            if (s.t >= SAW_MIN) {
                if (!CombatMode.held(p, s.slot)) { slideEnd(p, s, true); return; }
                if (!Stamina.spend(p, SAW_DRAIN)) { JobSkills.bar(p, "스태미나가 바닥났다", Formatting.RED); slideEnd(p, s, true); return; }
            }
            if (s.t == SAW_GO) Motion.play(p, "pex_saw_go");
            if (s.t % 10 == 0) Motion.play(p, "#prosth:saw");
            ServerWorld w = p.getServerWorld();
            Vec3d f = look(p), side = new Vec3d(-f.z, 0, f.x);
            BlockPos fb = BlockPos.ofFloored(p.getPos().add(f.multiply(0.8)).add(0, 0.6, 0));
            boolean wall = !w.getBlockState(fb).getCollisionShape(w, fb).isEmpty();
            Vec3d spark;
            if (wall && s.climbed < 40) {   // 앞이 벽: 톱날을 벽에 박고 타고 오름
                s.climbed++;
                Combat.move(p, new Vec3d(f.x * 0.05, 0.6, f.z * 0.05));
                spark = Vec3d.ofCenter(fb).add(f.multiply(-0.45));
            } else {
                Combat.move(p, new Vec3d(f.x * SAW_SPEED, p.isOnGround() ? -0.05 : -0.2, f.z * SAW_SPEED));
                spark = p.getPos().add(f.multiply(-0.75)).add(side.multiply(0.18)).add(0, 0.08, 0);   // 뒤로 뻗어 바닥에 박은 오른발
            }
            WorldFx.sparks(w, spark, 0.18, 6, 5, FIRE);
            if (s.t % 2 == 0) w.spawnParticles(new net.minecraft.particle.BlockStateParticleEffect(net.minecraft.particle.ParticleTypes.BLOCK, w.getBlockState(p.getBlockPos().down())), spark.x, spark.y, spark.z, 3, 0.1, 0.05, 0.1, 0.1);
            if (s.t % 3 == 0) w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_GRINDSTONE_USE, SoundCategory.PLAYERS, 0.8f, 1.3f + p.getRandom().nextFloat() * 0.2f);
            for (LivingEntity t : near(p, p.getPos().add(f.multiply(0.6)).add(0, 0.7, 0), 1.7)) {
                int[] h = s.hits.computeIfAbsent(t.getUuid(), k -> new int[]{0, -99});
                if (h[0] >= 6 || s.t - h[1] < 3) continue;   // 같은 상대는 3틱마다, 최대 6번 (가둬 두지 못하게)
                xHit(p, t, h[0] == 0 ? X_SAW : X_SAW_TICK);
                h[0]++; h[1] = s.t;
                WorldFx.sparks(w, chest(t), 0.4, 12, 6, FIRE);
            }
        }
        Tasks.later(1, () -> slideTick(p, s));
    }

    private static void slideEnd(ServerPlayerEntity p, Slide s, boolean anim) {
        if (s.done) return;
        s.done = true;
        SLIDES.remove(p.getUuid());
        if (anim) Motion.play(p, "pex_saw_end");
        Tasks.later(8, () -> { if (!sliding(p)) Motion.play(p, Awaken.active(p) ? "#prosth:hold" : "#prosth:off"); });
    }
    /** 다른 기술을 쓰면 미끄러지기를 끊고 그 기술로 (영상: 미끄러져 와서 바로 주먹) */
    static void cutSlide(ServerPlayerEntity p) {
        Slide s = SLIDES.get(p.getUuid());
        if (s != null) slideEnd(p, s, false);
    }

    /** 6:03~6:06: 쏟아지는 총탄을 몸을 날려 피함 (위키: 경찰 총기 세례를 피함) */
    static boolean dodge(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Vec3d f = look(p), side = new Vec3d(-f.z, 0, f.x).multiply(p.sidewaysSpeed > 0.01 ? -1 : 1);
        Motion.play(p, side.dotProduct(new Vec3d(-f.z, 0, f.x)) > 0 ? "pex_dodge_r" : "pex_dodge_l");
        Combat.invuln(p, 10);
        for (int k = 0; k < 5; k++) Tasks.later(k, () -> { Combat.move(p, side.multiply(0.7).add(0, 0.05, 0)); WorldFx.puff(w, p.getPos().add(0, 0.2, 0), 0.4, 5, 0xC8C8D0); });
        return true;
    }
    /** 6:49~7:00: 금속 의수 주먹 → 땅이 갈라짐 */
    static boolean ironFist(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        PriestSounds.voice(p, "hx_iron");
        Motion.play(p, "pex_iron");
        Tasks.later(9, () -> {
            Vec3d g = ground(p, p.getPos().add(look(p).multiply(1.6)));
            for (LivingEntity t : near(p, g.add(0, 1, 0), 2.5)) xHit(p, t, X_IRON);
            fx(w, g, "crater:" + v(g) + ",0,1,0,1.8,100," + seed(w));
            rocks(p, g, 8, 0.7, 0);
            WorldFx.wave(w, g.add(0, 0.1, 0), 0.4, 3, 12, TEAL);
            bbc.combat.Fx.shakeAround(w, g, 10, 0.6f);
            clank(p, 0.5f);
            PriestSounds.se(p, PriestSounds.ROCK, 1.2f, 0.8f);
        });
        return true;
    }

    // ═════════ 처단 선고 (1060틱, 받은 영상 6:16~7:09 — 장면 소리·구도·자세 그대로) ═════════
    //   0~118 옆얼굴 가까이 (말함) · 120~178 상대 상반신 · 180~318 낮게 뒤에서 (크게 선 한자 너머 작게 선 상대) · 320~418 멀리 선 상대 정면 ·
    //   420~498 늘어뜨린 의수 주먹 · 500~638 고개를 숙이고 기운이 솟음 · 640~658 얼굴 · 660~738 의수 주먹을 폄 · 740~838 왼 주먹을 얼굴 옆에 쥠 ·
    //   840~892 땅을 밟음 · 893~942 낮게 웅크림 · 943~1022 일어서며 손을 얼굴 옆으로 (바람 줄기) · 1023~1060 흑건을 휘둘러 멀리 선 상대를 봄
    static final int VERDICT = 1102;   // 영상 6:14.8~7:09.9 (첫 대사가 6:14.8 에 시작 — 6:16 에서 자르면 말이 잘려서 발치 장면부터)
    static LivingEntity verdictTarget(ServerPlayerEntity p) { LivingEntity t = PriestJob.aimed(p, 16); return t != null ? t : closest(p, 12); }
    static boolean verdict(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        LivingEntity tg = verdictTarget(p);
        if (tg == null) { JobSkills.bar(p, "처단 선고 — 마주 설 상대가 없습니다 (바라보는 적 16칸 · 가까운 적 12칸)", Formatting.GRAY); return false; }
        List<ServerPlayerEntity> vs = viewers(p, tg);
        Combat.invuln(p, VERDICT + 4); Combat.invuln(tg, VERDICT + 4);
        Awaken.extend(p, VERDICT);   // 장면 동안은 각성 게이지가 줄지 않음
        Combat.afterSkill(p, VERDICT);
        PriestSounds.quiet(p);
        Vec3d start = p.getPos(), f = look(p);
        Vec3d tAt = ground(p, start.add(f.multiply(7)));
        float yaw = p.getYaw(), tyaw = yaw + 180;
        cut(vs, "pex_verdict", p, tg);
        scene(vs, "exec_verdict");
        // 자막 (장면 소리 그대로 — 문장은 음성팩 언어 파일에만): 제스터 j · 한자 h
        int[][] SUB = {{0, 98}, {98, 82}, {178, 82}, {260, 140}, {400, 42}, {442, 124}, {568, 112}, {682, 118}, {802, 104}, {916, 82}, {998, 104}};
        String[] SK = {"xv_j1", "xv_h1", "xv_h2", "xv_h3", "xv_j2", "xv_h4", "xv_h5", "xv_h6", "xv_h7", "xv_h8", "xv_h9"};
        for (int i = 0; i < SUB.length; i++) sub(vs, SK[i], SUB[i][0], SUB[i][1]);
        Motion.play(p, "pex_verdict");
        for (int i = 0; i < VERDICT; i += 2) Tasks.later(i, () -> {
            if (p.isAlive()) { p.networkHandler.requestTeleport(start.x, start.y, start.z, yaw, 0); p.setVelocity(0, 0, 0); }
            if (tg.isAlive()) { hold(tg, tAt); tg.setYaw(tyaw); tg.setHeadYaw(tyaw); tg.setBodyYaw(tyaw); }
        });
        for (int k = 0; k < 14; k++) Tasks.later(524 + k * 10, () -> WorldFx.helix(w, start, new Vec3d(0, 1, 0), 0.9, 0.7, 2, 0, 12, 0x30383C, 0.05));   // 6:41~6:47 고개를 숙이자 기운이 솟음
        Tasks.later(688, () -> clank(p, 0.7f));
        Tasks.later(724, () -> clank(p, 1.2f));   // 6:51 의수를 폄
        Tasks.later(870, () -> {   // 6:59 땅을 밟음
            Vec3d g = ground(p, start);
            fx(w, g, "crater:" + v(g) + ",0,1,0,2.2,200," + seed(w));
            rocks(p, g, 10, 0.6, 0);
            bbc.combat.Fx.shakeAround(w, g, 14, 0.7f);
            PriestSounds.se(p, PriestSounds.ROCK, 1.4f, 0.7f);
        });
        for (int k = 0; k < 14; k++) Tasks.later(924 + k * 9, () -> WorldFx.helix(w, start, new Vec3d(0, 1, 0), 1.7, 1.0, 2, 0, 14, 0xC8D4DC, 0.05));   // 7:02~7:07 감도는 바람 줄기
        Tasks.later(1054, () -> swish(p, 0.9f));
        Tasks.later(VERDICT, () -> {
            if (!p.isAlive()) return;
            Combat.duel(p, tg, 1800, 2f, 0.4f);
            p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.SPEED, 1800, 0, false, false, true));
            for (int i = 0; i < 1800; i += 20) Tasks.later(i, () -> { if (tg.isAlive() && Combat.dueling(p, tg)) WorldFx.ring(w, tg.getPos().add(0, 0.1, 0), new Vec3d(0, 1, 0), 0.8, 0.9, 0.06, 22, 0xB02030); });
            JobSkills.bar(p, "⚖ 처단 선고 — " + tg.getName().getString() + " 에게만 90초: 주는 피해 ×2 · 받는 피해 ×0.4 · 이동 +20%", Formatting.RED);
        });
        return true;
    }

    // ═════════ 각성 연출 (120틱, 영상 6:37~7:08) ═════════
    static final int AWAKE_CUT = 120, ULT_CUT = 150;
    static void awaken(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Awaken.extend(p, AWAKE_CUT);
        Combat.invuln(p, AWAKE_CUT + 4);
        Combat.afterSkill(p, AWAKE_CUT);
        List<ServerPlayerEntity> vs = List.of(p);
        HIDE.put(p.getUuid(), Combat.now() + 18);
        Motion.play(p, "#prosth:off");
        cut(vs, "pex_awaken", p, null);
        Motion.play(p, "pex_awaken");
        Tasks.later(20, () -> PriestSounds.voice(p, "hx_awaken"));   // 영상 5:26 대사 — 의수가 드러날 때
        Vec3d start = p.getPos(); float yaw = p.getYaw();
        for (int i = 0; i < AWAKE_CUT; i += 2) Tasks.later(i, () -> { if (p.isAlive()) { p.networkHandler.requestTeleport(start.x, start.y, start.z, yaw, 0); p.setVelocity(0, 0, 0); } });
        Tasks.later(18, () -> {   // 6:49 주먹을 쥠 — 의수가 드러남
            Motion.play(p, "#prosth:hold");
            Vec3d hand = start.add(0, 1.0, 0).add(new Vec3d(-look(p).z, 0, look(p).x).multiply(-0.4));
            WorldFx.sparks(w, hand, 0.4, 14, 6, TEAL);
            clank(p, 0.7f);
        });
        Tasks.later(46, () -> clank(p, 1.2f));   // 6:51 손을 펼침
        Tasks.later(64, () -> {   // 6:59 땅을 밟아 금이 감
            Vec3d g = ground(p, start);
            fx(w, g, "crater:" + v(g) + ",0,1,0,2.2,140," + seed(w));
            rocks(p, g, 10, 0.6, 0);
            bbc.combat.Fx.shakeAround(w, g, 14, 0.7f);
            PriestSounds.se(p, PriestSounds.ROCK, 1.4f, 0.7f);
            for (LivingEntity t : near(p, start.add(0, 1, 0), 5)) { Vec3d out = t.getPos().subtract(start).normalize().multiply(1.1); Combat.move(t, new Vec3d(out.x, 0.35, out.z)); }
        });
        for (int k = 0; k < 6; k++) Tasks.later(76 + k * 6, () -> WorldFx.helix(w, start, new Vec3d(0, 1, 0), 1.6, 0.9, 2, 0, 12, 0xB8C8D0, 0.05));   // 7:02~7:07 감도는 바람 줄기
        Tasks.later(AWAKE_CUT + 2, () -> JobSkills.bar(p, "⚙ 의수 해방 — 기술 5장이 바뀜 (발판 도약 · 톱날 질주 · 총탄 피하기 · 의수 주먹 · 처단 선고) · 각성기: 철완 사출", Formatting.AQUA));
    }
    static void awakenEnd(ServerPlayerEntity p) { Motion.play(p, "#prosth:off"); }

    // ═════════ 각성기 '철완 사출' (150틱, 영상 7:21~7:37) ═════════
    //   0~24 (7:21~7:23): 뛰어오르며 흑건을 던짐 — 상대가 하늘로 떠오름
    //   30~70 (7:28~7:30): 의수 팔을 하늘로 겨눔 → 팔뚝이 사슬째 발사돼 하늘의 상대를 붙잡음
    //   78 (7:31.75): 하늘에서 폭발 (위키: 로켓으로 제스터를 산산조각)
    //   90~150 (7:36~7:37): 팔이 돌아오고, 의수를 하늘로 치켜든 채 섬
    static boolean ult(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        LivingEntity t0 = PriestJob.aimed(p, 24);
        LivingEntity tg = t0 != null ? t0 : closest(p, 18);
        Vec3d start = p.getPos(); float yaw = p.getYaw();
        Vec3d at0 = tg != null ? tg.getPos() : start.add(look(p).multiply(6));
        Vec3d sky = at0.add(0, 12, 0);
        List<ServerPlayerEntity> vs = viewers(p, tg);
        Combat.invuln(p, ULT_CUT + 4);
        Combat.afterSkill(p, ULT_CUT);
        cut(vs, "pex_ult", p, tg);
        Motion.play(p, "pex_ult");
        PriestSounds.voice(p, "hx_flee");   // 영상 7:21 대사
        Motion.play(p, "#prosth:hold");
        keys(p, 22, 2);
        Vec3d[] me = {start};
        for (int i = 0; i < ULT_CUT; i += 2) {
            final int k = i;
            Tasks.later(i, () -> {
                if (!p.isAlive()) return;
                if (k < 12) me[0] = start.add(0, k * 0.22, 0);                       // 뛰어오름
                else if (k < 26) me[0] = start.add(0, Math.max(0, 2.6 - (k - 12) * 0.19), 0);   // 내려섬
                else me[0] = start;
                Vec3d tgt = tg != null ? tg.getPos() : sky;
                Vec3d d = tgt.add(0, 1, 0).subtract(me[0].add(0, 1.5, 0));
                float ya = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pi = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
                p.networkHandler.requestTeleport(me[0].x, me[0].y, me[0].z, k < 26 ? yaw : ya, k < 26 ? 0 : pi);
                p.setVelocity(0, 0, 0);
            });
        }
        Tasks.later(8, () -> {   // 7:22 흑건을 던짐 (보랏빛 집중선)
            Vec3d o = p.getEyePos(), to = tg != null ? chest(tg) : at0.add(0, 1, 0), d = to.subtract(o).normalize();
            for (int k = 0; k < 3; k++) fx(w, o, "keys:" + v(o) + "," + n(d.x) + "," + n(d.y + k * 0.02) + "," + n(d.z) + ",1,0," + n(o.distanceTo(to)) + ",4,-1");
            WorldFx.lines(w, p, 10);
            swish(p, 1.4f);
        });
        if (tg != null) {
            Tasks.later(12, () -> Combat.hit(p, tg, X_ULT));
            for (int i = 14; i < 90; i += 2) { final int k = i; Tasks.later(i, () -> { if (tg.isAlive()) hold(tg, at0.add(0, Math.min(12, (k - 14) * 0.45), 0)); }); }   // 하늘로 떠오름
        }
        Tasks.later(40, () -> { Motion.play(p, "#prosth:launch"); clank(p, 0.6f); p.getServerWorld().playSound(null, p.getBlockPos(), SoundEvents.ENTITY_FIREWORK_ROCKET_LAUNCH, SoundCategory.PLAYERS, 1.6f, 0.7f); });
        for (int i = 40; i < 90; i += 2) {   // 사슬로 이어진 팔뚝이 날아감
            final int k = i;
            Tasks.later(i, () -> {
                Vec3d sh = me[0].add(0, 1.4, 0), to = tg != null ? chest(tg) : sky;
                double f = Math.min(1, (k - 40) / 26.0);
                Vec3d tip = sh.add(to.subtract(sh).multiply(f));
                WorldFx.beam(w, sh, tip, 0.12, 3, 0x6E7A80);
                WorldFx.puff(w, tip, 0.2, 3, 0xD0D0D0);
                if (k == 66) { WorldFx.flash(w, tip, 1.2); clank(p, 1.4f); }
            });
        }
        Tasks.later(78, () -> {   // 7:31.75 하늘에서 터짐
            Vec3d c = tg != null ? chest(tg) : sky;
            WorldFx.flash(w, c, 6);
            WorldFx.burst(w, c, new Vec3d(0, 1, 0), 4.5, 0xFFF4D8, FIRE);
            WorldFx.ring(w, c, new Vec3d(0, 1, 0), 1, 7, 0.3, 16, 0xFFE0B0);
            dim(w, c, 14, 0xFFFFFF, 0.85, 40);
            if (tg != null) Combat.hit(p, tg, X_ULT_END);
            for (LivingEntity t : near(p, c, 4)) if (t != tg) Combat.hit(p, t, X_ULT);
            w.playSound(null, c.x, c.y, c.z, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.PLAYERS, 3f, 0.6f);
        });
        Tasks.later(96, () -> { Motion.play(p, "#prosth:hold"); clank(p, 1.0f); });   // 팔이 돌아와 붙음
        return true;
    }
}
