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

import java.util.List;
import java.util.Locale;

/**
 * 체술 대행자 · 타락 (참고 영상: 2D 도트 격투의 손바닥 위주 체술 + 타락한 모습의 검은 진흙 기술).
 * 2D 에서 옆으로만 보이던 걸 3D 로 옮긴 원칙:
 *  · 화면 전체 연출(암전 · 붉게 물듦 · 컷인)은 '그 근처에 있는 사람'의 화면에만 (tint · cutin)
 *  · 타격 이펙트는 맞은 자리에 카메라를 향한 판으로 (어느 각도에서 봐도 2D 처럼 읽힘)
 *  · 바위 · 기둥 · 가시처럼 땅에 붙는 것은 진짜 3D 로 (돌아가며 봐도 자연스러움)
 * 타락(숨은 진화): 체술 대행자가 사람 · 마을 사람을 해쳐 타락도 100 → '검게 물든 성배' → 변신. 기획의 '고점 진화' 와 따로 (매장기관 대신)
 */
public final class BodyArts {
    private BodyArts() {}

    static final String P = PriestJob.P;
    public static final int TAINT_NEED = 100;

    public static boolean fallen(PlayerData.Entry e) { return PriestJob.is(e) && e.flag(P + "fallen"); }
    public static boolean body(PlayerData.Entry e) { return PriestJob.is(e) && PriestJob.rank(e) >= 3 && PriestJob.Style.of(e) == PriestJob.Style.BODY; }

    static String n(double v) { return String.format(Locale.ROOT, "%.2f", v); }
    static String v(Vec3d p) { return n(p.x) + "," + n(p.y) + "," + n(p.z); }
    static void fx(ServerWorld w, Vec3d at, String spec) { WorldFx.send(w, at, spec); }
    static int seed(ServerWorld w) { return w.getRandom().nextInt(100000); }
    static Vec3d look(ServerPlayerEntity p) { return Combat.horizontal(p.getRotationVec(1f)); }
    static Vec3d chest(LivingEntity t) { return t.getPos().add(0, t.getHeight() * 0.6, 0); }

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

    // ═════════ 평타 (손바닥) ═════════
    /** 평타 판정 순간: 쌍장 끝타는 더 큰 충격 구 */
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
        PlayerData.Entry e = Jobs.entry(p);
        palmFx(p.getServerWorld(), t, 0.75, fallen(e));
        PriestSounds.se(p, PriestSounds.PALM, 0.7f, 0.95f + p.getRandom().nextFloat() * 0.15f);
    }

    // ═════════ 체술 기술 ═════════
    static final Hit FLASH = new Hit(6f, Hit.Kind.KNOCK, 24, 1.6, 0.25, 40, false, false);
    static final Hit KEYRISE = new Hit(4.5f, Hit.Kind.AIR, 26, 0.15, 1.0, 25, false, false);
    static final Hit SLAM = new Hit(8f, Hit.Kind.DOWN, 40, 0.3, 0, 60, true, true).noParry();
    static final Hit HELIX_TICK = new Hit(1.2f, Hit.Kind.HIT, 14, 0, 0, 6, false, false).noParry();
    static final Hit HELIX_END = new Hit(5f, Hit.Kind.KNOCK, 22, 1.4, 0.7, 30, false, false);
    static final Hit RUSH = new Hit(1.6f, Hit.Kind.HIT, 16, 0.05, 0, 8, false, false).noParry();
    static final Hit RUSH_END = new Hit(12f, Hit.Kind.KNOCK, 30, 2.4, 0.6, 60, true, false).noParry();

    /** 섬광 장타: 주변이 잠깐 어두워지고 낮게 미끄러지며 돌진 — 처음 닿은 적에게 쌍장 (영상: 암전 + 청백색 섬광 줄기) */
    static boolean flash(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Vec3d fw = look(p), start = p.getPos();
        Motion.play(p, "prb_flash");
        PriestSounds.voiceMaybe(p, "flash", 0.6f);
        dim(w, start, 12, 0x000000, 0.5, 18);
        WorldFx.puff(w, start.add(0, 0.1, 0), 0.8, 12, 0xE8E8F0);
        Combat.invuln(p, 10);
        final LivingEntity[] got = {null};
        for (int k = 2; k <= 9; k++) {
            final int kk = k;
            Tasks.later(k, () -> {
                if (got[0] != null || !p.isAlive()) return;
                Combat.move(p, new Vec3d(fw.x * 1.05, 0.02, fw.z * 1.05));
                for (LivingEntity t : Combat.targets(p, 1.9, 60, 1)) { got[0] = t; break; }
                if (got[0] != null || kk == 9) strikeFlash(p, start, got[0]);
            });
        }
        return true;
    }
    private static void strikeFlash(ServerPlayerEntity p, Vec3d start, LivingEntity t) {
        ServerWorld w = p.getServerWorld();
        Combat.move(p, Vec3d.ZERO);
        Vec3d a = start.add(0, 1.0, 0), b = p.getPos().add(0, 1.0, 0).add(look(p).multiply(1.5));
        WorldFx.beam(w, a, b, 0.35, 8, 0x8AE8FF);
        WorldFx.beam(w, a, b, 0.08, 10, 0xFFFFFF);
        WorldFx.ring(w, b, look(p), 0.3, 1.6, 0.12, 8, 0x8AE8FF);
        if (t != null) {
            Combat.hit(p, t, FLASH);
            palmFx(w, t, 1.4, fallen(Jobs.entry(p)));
            WorldFx.flash(w, chest(t), 1.2);
        }
        PriestSounds.se(p, PriestSounds.PALM_BIG, 1f, 0.9f);
    }

    /** 흑건 올려베기: 흑건을 겨눈 채 쪼그려 앉았다 솟구치며 걷어 올림 — 같이 떠서 공중 콤보 (영상: 청록 초승달 + 불꽃) */
    static boolean keyRise(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "prb_keyrise");
        Combat.invuln(p, 5);
        Tasks.later(8, () -> {
            Vec3d fw = look(p), c = p.getPos().add(0, 1.2, 0).add(fw.multiply(1.4));
            WorldFx.slash(w, c, fw, 2.0, 90, false, 0x6AE0FF);
            WorldFx.sparks(w, c, 1.0, 8, 6, 0x9AF0FF);
            for (LivingEntity t : Combat.targets(p, 3.0, 55, 3)) { Combat.hit(p, t, KEYRISE); WorldFx.glint(w, chest(t), 0.9, 0xBFF4FF); }
            Combat.move(p, new Vec3d(fw.x * 0.2, KEYRISE.lift() * 0.95, fw.z * 0.2));
            PriestSounds.se(p, PriestSounds.KEY, 1f, 0.9f);
        });
        return true;
    }

    /** 메치기: 붙잡아 어깨 너머로 들어 땅에 내리꽂음 — 바위가 튀고 붉은 불기둥 (가드 · 패링 무시) */
    static boolean throwSlam(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "prb_throw");
        Tasks.later(3, () -> {
            List<LivingEntity> ts = Combat.targets(p, 2.6, 45, 1);
            if (ts.isEmpty()) { JobSkills.bar(p, "놓쳤다", Formatting.GRAY); return; }
            LivingEntity t = ts.get(0);
            Combat.hit(p, t, new Hit(0.5f, Hit.Kind.HIT, 30, 0, 0, 0, true, false).noParry());
            PriestSounds.voiceMaybe(p, "slam", 0.7f);
            for (int k = 4; k <= 12; k++) {   // 들어 올려 어깨 너머로 (반원)
                final int kk = k;
                Tasks.later(k - 3, () -> {
                    if (!t.isAlive()) return;
                    double f = (kk - 4) / 8.0, ang = Math.PI * f;
                    Vec3d fw = look(p);
                    Vec3d at = p.getPos().add(fw.multiply(1.3 * Math.cos(ang))).add(0, 0.3 + 2.0 * Math.sin(ang), 0);
                    t.requestTeleport(at.x, at.y, at.z);
                    t.setVelocity(Vec3d.ZERO); t.velocityModified = true;
                });
            }
            Tasks.later(10, () -> {
                if (!t.isAlive()) return;
                Vec3d fw = look(p), at = p.getPos().add(fw.multiply(1.6));
                t.requestTeleport(at.x, p.getY(), at.z);
                Combat.hit(p, t, SLAM);
                Vec3d g = new Vec3d(at.x, p.getY() + 0.05, at.z);
                fx(w, g, "rocks:" + v(g) + ",12,1.0,70," + seed(w));
                fx(w, g, "plume:" + v(g) + ",3.6,1.3,22,13643306," + seed(w));
                WorldFx.wave(w, g, 0.4, 3.5, 12, 0xD8C8A8);
                WorldFx.flash(w, g.add(0, 0.6, 0), 1.6);
                WorldFx.puff(w, g.add(0, 0.2, 0), 1.6, 18, 0x9A8A7A);
                PriestSounds.se(p, PriestSounds.ROCK, 1.3f, 0.9f);
                PriestSounds.se(p, PriestSounds.PALM_BIG, 1f, 0.7f);
            });
        });
        return true;
    }

    /** 나선 장타: 손바닥을 박아 넣고 비틀어 버팀 — 상대가 붉은 나선에 감겨 여러 번 맞다 비스듬히 튕겨 나감 */
    static boolean helix(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "prb_helix");
        Tasks.later(4, () -> {
            List<LivingEntity> ts = Combat.targets(p, 2.8, 45, 1);
            if (ts.isEmpty()) return;
            LivingEntity t = ts.get(0);
            Vec3d hold = t.getPos();
            palmFx(w, t, 1.0, fallen(Jobs.entry(p)));
            for (int k = 0; k < 4; k++) {
                final int kk = k;
                Tasks.later(1 + k * 3, () -> {
                    if (!t.isAlive()) return;
                    t.requestTeleport(hold.x, hold.y, hold.z);
                    t.setVelocity(Vec3d.ZERO); t.velocityModified = true;
                    Combat.hit(p, t, HELIX_TICK);
                    WorldFx.helix(w, hold, new Vec3d(0, 1, 0), 2.2, 0.75, 1.5, kk * 1.6, 8, 0xE0203A, 0.14);
                    WorldFx.ring(w, chest(t), new Vec3d(0, 1, 0), 0.6, 1.0, 0.1, 6, 0xFF4A5A);
                });
            }
            Tasks.later(14, () -> {
                if (!t.isAlive()) return;
                Combat.hit(p, t, HELIX_END);
                WorldFx.burst(w, chest(t), look(p), 1.6, 0xE0203A, 0xFFE0E0);
                PriestSounds.se(p, PriestSounds.PALM_BIG, 1f, 1.1f);
            });
        });
        return true;
    }

    // ═════════ 타락 기술 ═════════
    static final Hit MUD_TICK = new Hit(1.5f, Hit.Kind.HIT, 10, 0.2, 0, 6, false, false).noParry();
    static final Hit MUD_END = new Hit(5f, Hit.Kind.KNOCK, 20, 1.2, 0.5, 25, false, false).noParry();
    static final Hit HUG_TICK = new Hit(1.4f, Hit.Kind.HIT, 14, 0, 0, 6, false, false).noParry();
    static final Hit HUG_END = new Hit(6f, Hit.Kind.DOWN, 30, 0.6, 0, 40, true, false).noParry();
    static final Hit VORTEX_TICK = new Hit(1.3f, Hit.Kind.HIT, 10, 0, 0, 10, false, false).noParry();
    static final Hit X_BOOM = new Hit(9f, Hit.Kind.KNOCK, 24, 0.8, 0.45, 40, false, false).noParry();

    /** 진흙 구체: 검은 진흙 덩이를 땅을 따라 굴려 보냄 — 지나가며 여러 번, 끝에서 터짐 */
    static boolean mudOrb(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "prf_mud");
        Tasks.later(6, () -> {
            Vec3d fw = look(p), a = p.getPos().add(0, 0.9, 0).add(fw.multiply(1.2)), b = a.add(fw.multiply(10));
            fx(w, a, "orb:" + v(a) + "," + v(b) + ",0.9,20,16728224,0");
            PriestSounds.se(p, PriestSounds.MUD, 1.2f, 0.9f);
            java.util.Set<Integer> hit = new java.util.HashSet<>();
            for (int k = 0; k <= 20; k += 4) {
                final int kk = k;
                Tasks.later(k, () -> {
                    Vec3d c = a.lerp(b, kk / 20.0);
                    for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, new Box(c, c).expand(1.6), x -> x != p && x.isAlive() && bbc.job.alchemy.Targets.canHit(p, x))) {
                        Combat.hit(p, t, MUD_TICK);
                        t.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30, 1, false, true));
                        hit.add(t.getId());
                    }
                    if (kk == 20) {
                        for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, new Box(c, c).expand(2.4), x -> x != p && x.isAlive() && bbc.job.alchemy.Targets.canHit(p, x)))
                            Combat.hit(p, t, MUD_END);
                        Vec3d g = c.subtract(0, 0.85, 0);
                        fx(w, g, "plume:" + v(g) + ",2.6,1.4,18,11546666," + seed(w));
                        WorldFx.ink(w, c, 6, 1.4);
                        PriestSounds.se(p, PriestSounds.MUD, 1.3f, 0.6f);
                    }
                });
            }
        });
        return true;
    }

    /** 검은 포옹: 두 팔을 벌렸다 끌어안음 — 앞의 적이 검은 구에 삼켜져 여러 번 맞고 쓰러짐 */
    static boolean embrace(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "prf_embrace");
        Tasks.later(8, () -> {
            List<LivingEntity> ts = Combat.targets(p, 3.2, 50, 1);
            if (ts.isEmpty()) { JobSkills.bar(p, "아무것도 안지 못했다", Formatting.DARK_RED); return; }
            LivingEntity t = ts.get(0);
            Vec3d hold = t.getPos();
            fx(w, chest(t), "orb:" + v(chest(t)) + "," + v(chest(t)) + ",1.5,26,14688314," + t.getId());
            PriestSounds.se(p, PriestSounds.DARK, 0.8f, 1.3f);
            for (int k = 0; k < 6; k++) {
                Tasks.later(2 + k * 4, () -> {
                    if (!t.isAlive()) return;
                    t.requestTeleport(hold.x, hold.y, hold.z);
                    t.setVelocity(Vec3d.ZERO); t.velocityModified = true;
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
        });
        return true;
    }

    /** 저주의 소용돌이: 6초 동안 몸 둘레에 검붉은 소용돌이 — 닿는 적을 끌어당기며 계속 때림, 받는 피해 −30% */
    static boolean vortex(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "prf_vortex");
        fx(w, p.getPos(), "vortex:" + p.getId() + ",2.6,120");
        bbc.item.Bonus.buff(p, bbc.item.Bonus.Key.TAKEN, 0.3, 120);
        PriestSounds.se(p, PriestSounds.DARK, 1f, 0.8f);
        for (int k = 8; k <= 120; k += 8) {
            Tasks.later(k, () -> {
                if (!p.isAlive()) return;
                for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(3.2), x -> x != p && x.isAlive() && bbc.job.alchemy.Targets.canHit(p, x))) {
                    Combat.hit(p, t, VORTEX_TICK);
                    Vec3d pull = p.getPos().subtract(t.getPos()).multiply(0.18);
                    Combat.move(t, new Vec3d(pull.x, 0.05, pull.z));
                }
            });
        }
        return true;
    }

    /** 붉은 낙인: 허공에 엑스자를 그어 14칸 안 적에게 낙인 — 1.3초 뒤 터짐, 터뜨리면 체력 4 */
    static boolean redX(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "prf_x");
        Tasks.later(8, () -> {
            LivingEntity t = PriestJob.aimed(p, 14);
            if (t == null) { JobSkills.bar(p, "낙인을 찍을 대상이 없다", Formatting.DARK_RED); return; }
            fx(w, chest(t), "xmark:" + v(chest(t)) + ",0.9,28");
            PriestSounds.se(p, PriestSounds.KEY, 0.8f, 0.6f);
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
            PriestSounds.voice(p, "fall");
            PriestSounds.se(p, PriestSounds.DARK, 1.2f, 1f);
            JobSkills.bar(p, "✝ 진흙의 축복 — 피해 ×1.25", Formatting.DARK_RED);
        } else {
            Motion.play(p, "pr_awaken");
            WorldFx.halo(w, p.getPos().add(0, 0.1, 0), 3, 30);
            WorldFx.ring(w, p.getPos().add(0, 1, 0), new Vec3d(0, 1, 0), 0.4, 2.2, 0.12, 14, 0xFFF0D0);
            PriestSounds.voice(p, "awaken");
            JobSkills.bar(p, "✝ 성령 강림 — 피해 ×1.2", Formatting.YELLOW);
        }
    }

    /** 체술 각성기 '섬광 연무': 컷인 → 붉은 빛이 되어 돌진 → 붙잡힌 상대에게 장타 연타 → 쌍장으로 날려보냄 */
    static boolean rushUlt(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        cutin(p, 0xC81828, 26);
        PriestSounds.voice(p, "ult_start");
        Motion.play(p, "prb_rush");
        Combat.invuln(p, 44);
        Vec3d start = p.getPos();
        final LivingEntity[] got = {null};
        for (int k = 4; k <= 12; k++) {
            final int kk = k;
            Tasks.later(k, () -> {
                if (got[0] != null) return;
                Vec3d fw = look(p);
                Combat.move(p, new Vec3d(fw.x * 1.3, 0.02, fw.z * 1.3));
                WorldFx.glint(w, p.getPos().add(0, 1, 0), 0.8, 0xFF3A4A);
                for (LivingEntity t : Combat.targets(p, 2.0, 60, 1)) { got[0] = t; break; }
                if (got[0] != null || kk == 12) rushHits(p, start, got[0]);
            });
        }
        return true;
    }
    private static void rushHits(ServerPlayerEntity p, Vec3d start, LivingEntity t) {
        ServerWorld w = p.getServerWorld();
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
                t.requestTeleport(hold.x, hold.y, hold.z);
                t.setVelocity(Vec3d.ZERO); t.velocityModified = true;
                Combat.hit(p, t, RUSH);
                palmFx(w, t, 0.9 + kk * 0.08, fallen(Jobs.entry(p)));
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
    }

    static final Hit HEART_TICK = new Hit(2f, Hit.Kind.HIT, 14, 0, 0.35, 10, false, false).noParry();
    static final Hit HEART_END = new Hit(14f, Hit.Kind.DOWN, 40, 1.2, 0, 60, true, true).noParry();

    /** 타락 각성기 '흑심 범람': 근처가 붉게 물들고, 하늘에 검은 해 — 그 아래로 붉은 진흙 기둥이 쏟아지고 땅에서 검은 가시가 솟음.
     *  기둥 둘레 7칸의 적은 떠올라 계속 맞다가 마지막에 짓눌림 */
    static boolean heartUlt(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        cutin(p, 0x8A0A1A, 30);
        PriestSounds.voice(p, "fall_ult");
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
            PriestSounds.se(p, PriestSounds.DARK, 1.4f, 0.6f);
        });
        for (int k = 15; k <= 95; k += 10) {
            Tasks.later(k, () -> {
                for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, new Box(c, c).expand(7, 8, 7), x -> x != p && x.isAlive() && x.squaredDistanceTo(c.x, x.getY(), c.z) < 49 && bbc.job.alchemy.Targets.canHit(p, x))) {
                    Combat.hit(p, t, HEART_TICK);
                    Vec3d in = new Vec3d(c.x - t.getX(), 0, c.z - t.getZ()).multiply(0.12);
                    Combat.move(t, new Vec3d(in.x, t.getY() < c.y + 3 ? 0.32 : 0.04, in.z));
                }
                WorldFx.sparks(w, c.add(0, 2, 0), 2.5, 6, 6, 0xFF3A4A);
                PriestSounds.se(p, PriestSounds.MUD, 0.8f, 0.8f + p.getRandom().nextFloat() * 0.3f);
            });
        }
        Tasks.later(100, () -> {
            for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, new Box(c, c).expand(7, 10, 7), x -> x != p && x.isAlive() && x.squaredDistanceTo(c.x, x.getY(), c.z) < 49 && bbc.job.alchemy.Targets.canHit(p, x)))
                Combat.hit(p, t, HEART_END);
            fx(w, c, "plume:" + v(c) + ",6,3,24,9437210," + seed(w));
            WorldFx.flash(w, c.add(0, 2, 0), 3);
            WorldFx.wave(w, c.add(0, 0.1, 0), 0.6, 9, 16, 0xA0102A);
            PriestSounds.voice(p, "fall_end");
            PriestSounds.se(p, PriestSounds.ROCK, 1.4f, 0.6f);
        });
        return true;
    }

    static void cutin(ServerPlayerEntity p, int rgb, int life) { WorldFx.send(p.getServerWorld(), p.getPos(), "cutin:" + p.getId() + "," + life + "," + rgb); }

    // ═════════ 타락 (숨은 진화) ═════════
    /** 처치했을 때: 사람(흡혈 계열이 아닌 플레이어) +10 · 마을 사람/상인 +4 · 철 골렘 +2 */
    static void onKill(ServerPlayerEntity p, PlayerData.Entry e, LivingEntity dead) {
        if (!body(e) || fallen(e)) return;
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
            PriestSounds.voice(p, "fall");
            for (ServerPlayerEntity o : p.getServer().getPlayerManager().getPlayerList())
                o.sendMessage(Text.literal("…어딘가에서 검은 진흙이 넘쳐흐르는 소리가 들린다.").formatted(Formatting.DARK_RED, Formatting.ITALIC), false);
            p.sendMessage(Text.literal("✝ 타락한 대행자 — 진흙 구체 · 검은 포옹 · 저주의 소용돌이 · 붉은 낙인, 각성기 '흑심 범람'").formatted(Formatting.DARK_RED, Formatting.BOLD), false);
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
