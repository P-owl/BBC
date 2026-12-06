package bbc.job.vampire;

import bbc.boss.PillarBossEntity;
import bbc.combat.Combat;
import bbc.combat.Fighter;
import bbc.combat.Fx;
import bbc.combat.Hit;
import bbc.combat.Motion;
import bbc.combat.WorldFx;
import bbc.core.Tasks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 보스 '바람의 전사' (기둥 사내 · 바람). 꼭두각시가 바람 루트 플레이어와 같은 모션을 씀 (pw_*).
 * 평타 · 가드 · 패링 · 대시는 MobAI 보스 단계, 여기선 기술 · 예고 장판 · 페이즈.
 *
 *  1페이즈 (100~60%): 진공 칼바람 (부채꼴) · 하늘 내려찍기 (떨어질 자리 원) · 바람 습격 (멀면 사라졌다 등 뒤에서)
 *  2페이즈 (60%↓) '바람의 유법': 2초 무적 · 둘레를 밀어냄 · 몸에 바람 · 빨라짐 → 신사폭풍 (긴 직선) · 그림자 일격 (띄움) 추가, 내려찍기 두 번
 *  3페이즈 (25%↓) '최종 유법': 이마의 뿔이 나오며 3초 무적 → 6초 동안 바람 칼날이 떨어짐 (발밑 원 → 벰), 기술 간격이 짧아짐
 *
 * 모든 큰 기술은 땅에 빨간 예고 장판 (WorldFx.warn) — 차오르는 동안 피하거나 가드. 예고 중엔 몸을 그 방향에 고정
 */
public final class BossWind {
    private BossWind() {}

    // 피해 (지금 플레이어 체력 · 버프에 맞춰 예전의 약 2.2배)
    private static final Hit VAC = new Hit(2.3f, Hit.Kind.HIT, 14, 0.1, 0, 6, false, false);
    private static final Hit VAC_END = new Hit(5.5f, Hit.Kind.KNOCK, 22, 1.1, 0.35, 12, false, false);
    private static final Hit SLAM = new Hit(6.5f, Hit.Kind.KNOCK, 24, 0.8, 0.55, 20, false, true);
    private static final Hit SAND = new Hit(0.9f, Hit.Kind.HIT, 10, 0.05, 0, 3, false, false).noParry();
    private static final Hit SAND_END = new Hit(6.5f, Hit.Kind.KNOCK, 26, 1.6, 0.5, 15, false, false).noParry();
    private static final Hit AMBUSH = new Hit(5.5f, Hit.Kind.KNOCK, 22, 1.2, 0.4, 15, false, false);
    private static final Hit SHADOW = new Hit(4.5f, Hit.Kind.AIR, 20, 0.2, 0.95, 12, false, false);
    private static final Hit PUSH = new Hit(1.5f, Hit.Kind.KNOCK, 18, 1.8, 0.5, 0, false, true).noParry();
    private static final Hit RAIN = new Hit(4.0f, Hit.Kind.HIT, 14, 0.2, 0.2, 10, false, false).noParry();
    private static final int WIND_RGB = 0xEAF4F7, RED = 0xFF3A2E;

    // ═════════ 매 틱 ═════════
    public static void tick(PillarBossEntity b) {
        if (!b.isAlive() || !(b.getWorld() instanceof ServerWorld w)) return;
        long now = Combat.now();
        if (now - b.lastStance >= 40) { b.lastStance = now; Motion.play(b, "#stance:stance_pw"); }
        Fighter f0 = Combat.peek(b);
        if (b.busy() && !Float.isNaN(b.lockYaw)) { b.setYaw(b.lockYaw); b.setBodyYaw(b.lockYaw); b.setHeadYaw(b.lockYaw); b.getNavigation().stop(); }
        if (!b.busy()) b.lockYaw = Float.NaN;
        // 바람을 두른 몸 (2페이즈부터)
        if (b.phase >= 2 && now % 8 == 0) helix(w, b.getPos().add(0, 0.1, 0), new Vec3d(0, 1, 0), 2.0, 0.75, 2, now * 0.35, 6, PillarWind.WIND);
        if (now < b.rainUntil && now % 12 == 0) rain(b, w);

        float hp = b.getHealth() / b.getMaxHealth();
        Fighter f = Combat.of(b);
        if (f.stunned() || b.busy()) return;
        if (b.phase == 1 && hp <= 0.6f) { phaseTwo(b, w); return; }
        if (b.phase == 2 && hp <= 0.25f) { phaseThree(b, w); return; }

        LivingEntity t = b.getTarget();
        if (t == null || !t.isAlive() || now < b.nextSkillAt || !Combat.canAct(b)) return;
        double d = b.distanceTo(t);
        if (d > 22) return;
        Random r = b.getRandom();
        String pick;
        if (d > 7.5) pick = b.phase >= 2 && r.nextFloat() < 0.5f ? "sand" : "ambush";
        else if (d > 3.6) pick = b.phase >= 2 && r.nextFloat() < 0.45f ? "sand" : "leap";
        else pick = b.phase >= 2 && r.nextFloat() < 0.4f ? "shadow" : "vac";
        if (pick.equals(b.lastSkill) && r.nextFloat() < 0.6f) pick = d > 3.6 ? "leap" : "vac";   // 같은 기술 연속은 덜
        b.lastSkill = pick;
        switch (pick) {
            case "vac" -> vac(b, w, t);
            case "leap" -> leap(b, w, t);
            case "sand" -> sand(b, w, t);
            case "ambush" -> ambush(b, w, t);
            case "shadow" -> shadow(b, w, t);
        }
        int gap = switch (b.phase) { case 1 -> 50 + r.nextInt(30); case 2 -> 38 + r.nextInt(25); default -> 26 + r.nextInt(18); };
        b.nextSkillAt = Math.max(b.nextSkillAt, b.busyUntil) + gap;
    }

    // ═════════ 도구 ═════════
    static void helix(ServerWorld w, Vec3d from, Vec3d dir, double len, double r, int turns, double phase, int pts, net.minecraft.particle.DustParticleEffect dust) {
        PillarWind.helix(w, from, dir, len, r, turns, phase, pts, dust);
    }
    /** 보스가 노리는 대상: 플레이어 (크리에이티브 · 관전 제외) */
    static boolean foe(Entity e) {
        return e instanceof PlayerEntity p && p.isAlive() && !p.isCreative() && !p.isSpectator();
    }
    static List<LivingEntity> foesIn(ServerWorld w, Box box, java.util.function.Predicate<LivingEntity> in) {
        List<LivingEntity> out = new ArrayList<>();
        for (Entity e : w.getOtherEntities(null, box, BossWind::foe)) if (in.test((LivingEntity) e)) out.add((LivingEntity) e);
        return out;
    }
    static Vec3d flat(Vec3d v) { Vec3d h = new Vec3d(v.x, 0, v.z); return h.lengthSquared() < 1e-6 ? new Vec3d(0, 0, 1) : h.normalize(); }
    static float yawOf(Vec3d dir) { return (float) (MathHelper.atan2(dir.z, dir.x) * 180 / Math.PI) - 90f; }
    /** 기술 시작: ticks 동안 바쁨 · 그 방향으로 몸 고정 */
    static void begin(PillarBossEntity b, Vec3d dir, int ticks) {
        b.busyUntil = Combat.now() + ticks;
        b.lockYaw = yawOf(dir);
        b.setYaw(b.lockYaw); b.setBodyYaw(b.lockYaw); b.setHeadYaw(b.lockYaw); b.setPitch(0);
        b.getNavigation().stop();
        Fighter f = Combat.of(b);
        if (f.guarding()) Combat.guard(b, false);
    }
    static boolean alive(PillarBossEntity b) { return b.isAlive() && !b.isRemoved() && !Combat.of(b).stunned(); }
    /** 예고 소리 + 눈빛 */
    static void tell(PillarBossEntity b, ServerWorld w, float pitch) {
        w.playSound(null, b.getX(), b.getY(), b.getZ(), SoundEvents.ENTITY_BREEZE_CHARGE, SoundCategory.HOSTILE, 1.6f, pitch);
        WorldFx.glint(w, b.getEyePos().add(flat(b.getRotationVec(1f)).multiply(0.3)), 0.6, RED);
    }

    // ═════════ ① 진공 칼바람: 14틱 부채꼴 예고 → 세 번 휘두름 (앞 5칸 · 좌우 60°) ═════════
    static void vac(PillarBossEntity b, ServerWorld w, LivingEntity t) {
        Vec3d dir = flat(t.getPos().subtract(b.getPos()));
        int warn = b.phase >= 3 ? 10 : 14;
        begin(b, dir, warn + 32);
        Vec3d o = b.getPos();
        WorldFx.warn(w, 2, o, dir, 5.2, 60, warn);
        tell(b, w, 1.2f);
        Tasks.later(warn, () -> { if (alive(b)) Motion.play(b, "pw_vac"); });
        int[] at = {6, 14, 22};
        for (int k = 0; k < 3; k++) {
            final int kk = k;
            Tasks.later(warn + at[k], () -> {
                if (!alive(b)) return;
                Fx.slash(w, b, 4.5, kk == 1 ? -45 : 45, kk == 1, Fx.WHITE);
                w.playSound(null, b.getBlockPos(), SoundEvents.ENTITY_BREEZE_SHOOT, SoundCategory.HOSTILE, 1.0f, 1.2f);
                Vec3d c = b.getPos();
                for (LivingEntity v : foesIn(w, b.getBoundingBox().expand(5.5), x -> inCone(c, dir, x, 5.4, 62))) {
                    if (Combat.hit(b, v, kk == 2 ? VAC_END : VAC) == Combat.Result.MISS) continue;
                    Vec3d vc = v.getBoundingBox().getCenter();
                    Fx.swirl(w, vc, 1, 0.8f);
                    if (kk == 2) PillarWind.windHit(w, vc, 1.1f, Fx.Sfx.ZUBA);
                }
            });
        }
    }
    static boolean inCone(Vec3d o, Vec3d dir, LivingEntity t, double len, double halfDeg) {
        Vec3d to = t.getPos().subtract(o);
        Vec3d h = new Vec3d(to.x, 0, to.z);
        double d = h.length();
        if (d > len + 0.4 || Math.abs(to.y) > 3) return false;
        if (d < 1.0) return true;
        return h.normalize().dotProduct(dir) >= Math.cos(Math.toRadians(halfDeg));
    }

    // ═════════ ② 하늘 내려찍기: 떨어질 자리에 원 (18틱) → 뛰어올라 그 자리로 내리꽂음 (반지름 3) · 2페이즈부터 한 번 더 ═════════
    static void leap(PillarBossEntity b, ServerWorld w, LivingEntity t) {
        Vec3d spot = t.getPos();
        Vec3d dir = flat(spot.subtract(b.getPos()));
        boolean twice = b.phase >= 2;
        begin(b, dir, twice ? 52 : 34);
        WorldFx.warn(w, 0, spot, dir, 3.0, 0, 19);
        tell(b, w, 0.8f);
        Motion.play(b, "pw_leap");
        Tasks.later(6, () -> {
            if (!alive(b)) return;
            Vec3d to = spot.subtract(b.getPos());
            Combat.move(b, new Vec3d(to.x / 11.0, 0.95, to.z / 11.0));
            w.spawnParticles(ParticleTypes.GUST, b.getX(), b.getY() + 0.2, b.getZ(), 1, 0, 0, 0, 0);
            w.playSound(null, b.getBlockPos(), SoundEvents.ENTITY_BREEZE_JUMP, SoundCategory.HOSTILE, 1.6f, 0.7f);
        });
        Tasks.later(16, () -> { if (alive(b)) { Vec3d to = spot.subtract(b.getPos()); Combat.move(b, new Vec3d(to.x / 3.0, Math.min(-1.2, to.y / 3.0), to.z / 3.0)); } });
        slamAt(b, w, spot, 19, 3.0);
        if (twice) {
            final Vec3d[] next = new Vec3d[1];
            Tasks.later(22, () -> {
                if (!b.isAlive()) return;
                LivingEntity tt = b.getTarget();
                next[0] = tt != null && tt.isAlive() && tt.distanceTo(b) < 9 ? tt.getPos() : b.getPos();
                WorldFx.warn(w, 0, next[0], dir, 2.4, 0, 14);
                Vec3d to = next[0].subtract(b.getPos());
                Combat.move(b, new Vec3d(to.x / 10.0, 0.75, to.z / 10.0));
            });
            Tasks.later(32, () -> { if (alive(b) && next[0] != null) { Vec3d to = next[0].subtract(b.getPos()); Combat.move(b, new Vec3d(to.x / 3.0, -1.4, to.z / 3.0)); } });
            Tasks.later(35, () -> { if (next[0] != null) slamAt(b, w, next[0], 0, 2.4); });
        }
    }
    static void slamAt(PillarBossEntity b, ServerWorld w, Vec3d spot, int at, double r) {
        Tasks.later(at, () -> {
            if (!b.isAlive()) return;
            for (LivingEntity v : foesIn(w, new Box(spot, spot).expand(r + 0.5, 2.5, r + 0.5), x -> flatDist(x.getPos(), spot) <= r + 0.3)) {
                if (Combat.hit(b, v, SLAM) != Combat.Result.MISS) PillarWind.windHit(w, v.getBoundingBox().getCenter(), 1.2f, Fx.Sfx.DOGOOON);
            }
            WorldFx.wave(w, spot.add(0, 0.1, 0), 0.4, r + 1.2, 10, WIND_RGB);
            Fx.debris(w, spot, 10, 1.0);
            w.spawnParticles(ParticleTypes.GUST_EMITTER_SMALL, spot.x, spot.y + 0.3, spot.z, 1, 0, 0, 0, 0);
            Fx.shakeAround(w, spot, 10, 0.6f);
            w.playSound(null, spot.x, spot.y, spot.z, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.HOSTILE, 0.9f, 0.8f);
        });
    }
    static double flatDist(Vec3d a, Vec3d c) { double dx = a.x - c.x, dz = a.z - c.z; return Math.sqrt(dx * dx + dz * dz); }

    // ═════════ ③ 신사폭풍 (2페이즈): 두 팔에 회오리를 감는 32틱이 그대로 예고 (긴 직선 14칸 · 폭 3) → 가로 회오리 ═════════
    static void sand(PillarBossEntity b, ServerWorld w, LivingEntity t) {
        Vec3d dir = flat(t.getPos().subtract(b.getPos()));
        begin(b, dir, 62);
        double len = b.phase >= 3 ? 16 : 14, r = 1.5;
        WorldFx.warn(w, 1, b.getPos().add(dir.multiply(0.6)), dir, len, r * 2, 32);
        tell(b, w, 0.6f);
        Motion.play(b, "pw_sand");
        for (int i = 12; i < 31; i += 3) {
            final int k = i;
            Tasks.later(i, () -> {
                if (!alive(b)) return;
                Vec3d rt = new Vec3d(-dir.z, 0, dir.x), c = b.getPos().add(dir.multiply(0.5)).add(0, 1.35, 0);
                helix(w, c.add(rt.multiply(0.3)), dir, 0.8, 0.3, 2, k, 8, PillarWind.WIND);
                helix(w, c.add(rt.multiply(-0.3)), dir, 0.8, 0.3, 2, -k, 8, PillarWind.WIND);
                w.playSound(null, b.getBlockPos(), SoundEvents.ENTITY_BREEZE_IDLE_AIR, SoundCategory.HOSTILE, 1.2f, 0.8f + k * 0.02f);
            });
        }
        Tasks.later(32, () -> { if (b.isAlive()) { Fx.shakeAround(w, b.getPos(), 12, 0.7f); w.playSound(null, b.getBlockPos(), SoundEvents.ENTITY_BREEZE_WIND_BURST.value(), SoundCategory.HOSTILE, 2.2f, 0.5f); } });
        Set<Integer> caught = new HashSet<>();
        for (int i = 32; i <= 56; i += 2) {
            final int k = i;
            Tasks.later(i, () -> {
                if (!b.isAlive()) return;
                double grow = Math.min(len, (k - 30) * 1.9);
                Vec3d o = b.getPos().add(dir.multiply(0.8)).add(0, 1.1, 0);
                PillarWind.tornado(w, o, dir, grow, r, k * 0.7);
                boolean last = k == 56;
                if (k % 4 != 0 && !last) return;
                for (LivingEntity v : foesIn(w, new Box(o, o.add(dir.multiply(grow))).expand(r + 1), x -> inTube(o, dir, grow, r + 0.5, x))) {
                    caught.add(v.getId());
                    if (Combat.hit(b, v, last ? SAND_END : SAND) != Combat.Result.MISS && last) PillarWind.windHit(w, v.getBoundingBox().getCenter(), 1.5f, Fx.Sfx.DOGOOON);
                }
                if (k % 6 == 0) w.playSound(null, b.getBlockPos(), SoundEvents.ENTITY_BREEZE_SHOOT, SoundCategory.HOSTILE, 1.3f, 0.6f);
            });
        }
    }
    static boolean inTube(Vec3d o, Vec3d dir, double len, double r, LivingEntity t) {
        Vec3d c = t.getBoundingBox().getCenter().subtract(o);
        double along = c.dotProduct(dir);
        if (along < -0.5 || along > len + 0.5) return false;
        return c.subtract(dir.multiply(along)).length() <= r + 0.4;
    }

    // ═════════ ④ 바람 습격: 멀리 있으면 바람에 녹아 사라짐 → 상대 등 뒤 원 (14틱) → 나타나 후려침 (패링 가능) ═════════
    static void ambush(PillarBossEntity b, ServerWorld w, LivingEntity t) {
        Vec3d dir = flat(t.getPos().subtract(b.getPos()));
        begin(b, dir, 30);
        WorldFx.puff(w, b.getPos().add(0, 1, 0), 1.4, 12, WIND_RGB);
        w.spawnParticles(ParticleTypes.GUST, b.getX(), b.getY() + 1, b.getZ(), 1, 0, 0, 0, 0);
        w.playSound(null, b.getBlockPos(), SoundEvents.ENTITY_BREEZE_DEFLECT, SoundCategory.HOSTILE, 1.6f, 0.6f);
        b.setInvisible(true);
        Combat.invuln(b, 14);
        Vec3d back = flat(t.getRotationVec(1f)).multiply(-2.0);
        Vec3d spot = t.getPos().add(back);
        WorldFx.warn(w, 0, spot, dir, 1.2, 0, 14);
        w.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.ENTITY_BREEZE_IDLE_GROUND, SoundCategory.HOSTILE, 1.6f, 1.4f);
        Tasks.later(14, () -> {
            if (!b.isAlive()) return;
            Vec3d to = t.isAlive() ? t.getPos().add(flat(t.getRotationVec(1f)).multiply(-1.6)) : spot;
            Vec3d face = flat(t.getPos().subtract(to));
            b.refreshPositionAndAngles(to.x, to.y, to.z, yawOf(face), 0);
            b.lockYaw = yawOf(face);
            WorldFx.puff(w, to.add(0, 1, 0), 1.0, 8, WIND_RGB);
            Motion.play(b, "pw_sense_hit");
        });
        Tasks.later(16, () -> { if (b.isAlive()) b.setInvisible(false); });   // 자리 옮김이 클라이언트에 닿은 뒤에 보이게 (미끄러지는 모습 안 보이게)
        Tasks.later(18, () -> {
            if (!alive(b)) return;
            Vec3d c = b.getPos(), fw = flat(b.getRotationVec(1f));
            for (LivingEntity v : foesIn(w, b.getBoundingBox().expand(3), x -> inCone(c, fw, x, 2.8, 70)))
                if (Combat.hit(b, v, AMBUSH) != Combat.Result.MISS) PillarWind.windHit(w, v.getBoundingBox().getCenter(), 1.2f, Fx.Sfx.ZUBA);
        });
    }

    // ═════════ ⑤ 그림자 일격 (2페이즈): 짧은 부채꼴 (10틱) → 엎드렸다 올려쳐 띄움 → 같이 떠서 공중 평타는 MobAI 가 ═════════
    static void shadow(PillarBossEntity b, ServerWorld w, LivingEntity t) {
        Vec3d dir = flat(t.getPos().subtract(b.getPos()));
        begin(b, dir, 22);
        WorldFx.warn(w, 2, b.getPos(), dir, 3.4, 45, 10);
        tell(b, w, 1.4f);
        Motion.play(b, "pw_shadow");
        Tasks.later(10, () -> {
            if (!alive(b)) return;
            Combat.move(b, dir.multiply(0.6));
            Vec3d c = b.getPos();
            for (LivingEntity v : foesIn(w, b.getBoundingBox().expand(4), x -> inCone(c, dir, x, 3.4, 50))) {
                if (Combat.hit(b, v, SHADOW) == Combat.Result.MISS) continue;
                PillarWind.windHit(w, v.getBoundingBox().getCenter(), 1.0f, Fx.Sfx.DOGON);
                Tasks.later(4, () -> { if (alive(b)) Combat.move(b, new Vec3d(0, 0.9, 0)); });   // 따라 뜸
            }
        });
    }

    // ═════════ 페이즈 ═════════
    /** 2페이즈 '바람의 유법': 40틱 무적 · 팔을 펴며 바람을 두름 → 둘레 6칸을 밀어냄 */
    static void phaseTwo(PillarBossEntity b, ServerWorld w) {
        b.phase = 2;
        begin(b, flat(b.getRotationVec(1f)), 40);
        b.invulnUntil = Combat.now() + 40;
        Motion.play(b, "pw_mode");
        b.bar.setColor(BossBar.Color.BLUE);
        b.bar.setName(Text.literal("바람의 전사 · 바람의 유법").formatted(Formatting.BOLD));
        var sp = b.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (sp != null) sp.setBaseValue(0.35);
        announce(b, w, "바람의 전사가 몸에 바람을 두른다…");
        w.playSound(null, b.getBlockPos(), SoundEvents.ENTITY_BREEZE_WIND_BURST.value(), SoundCategory.HOSTILE, 2.5f, 0.5f);
        Tasks.later(10, () -> {
            if (!b.isAlive()) return;
            WorldFx.wave(w, b.getPos().add(0, 0.1, 0), 0.5, 7, 14, WIND_RGB);
            for (int i = 0; i < 3; i++) helix(w, b.getPos(), new Vec3d(0, 1, 0), 3.0, 1.0 + i * 0.5, 3, i * 2.0, 8, PillarWind.WIND);
            for (LivingEntity v : foesIn(w, b.getBoundingBox().expand(6, 3, 6), x -> x.distanceTo(b) <= 6.2)) Combat.hit(b, v, PUSH);
            Fx.shakeAround(w, b.getPos(), 14, 0.8f);
        });
        b.nextSkillAt = Combat.now() + 60;
    }

    /** 3페이즈 '최종 유법': 64틱 무적 · 눈을 찌르고 이마의 뿔이 나옴 (pw_awaken) → 6초 동안 바람 칼날이 떨어짐 */
    static void phaseThree(PillarBossEntity b, ServerWorld w) {
        b.phase = 3;
        begin(b, flat(b.getRotationVec(1f)), 64);
        b.invulnUntil = Combat.now() + 64;
        Motion.play(b, "pw_awaken");
        b.bar.setColor(BossBar.Color.RED);
        b.bar.setName(Text.literal("바람의 전사 · 최종 유법").formatted(Formatting.BOLD));
        announce(b, w, "바람의 전사가 바람만으로 세상을 보기 시작한다 — 최종 유법!");
        w.playSound(null, b.getBlockPos(), SoundEvents.ENTITY_WARDEN_ROAR, SoundCategory.HOSTILE, 1.4f, 1.3f);
        for (int i = 30; i <= 44; i += 2) {
            final int k = i;
            Tasks.later(i, () -> { if (b.isAlive()) helix(w, b.getEyePos().add(0, 0.3, 0), new Vec3d(0, 1, 0), 1.2, 0.35 + (k - 30) * 0.03, 2, k, 6, PillarWind.WIND_GOLD); });
        }
        Tasks.later(46, () -> {
            if (!b.isAlive()) return;
            WorldFx.beam(w, b.getEyePos(), b.getEyePos().add(0, 18, 0), 0.25, 14, 0xFFE9A8);
            WorldFx.wave(w, b.getPos().add(0, 0.1, 0), 0.5, 9, 16, WIND_RGB);
            for (LivingEntity v : foesIn(w, b.getBoundingBox().expand(7, 3, 7), x -> x.distanceTo(b) <= 7)) Combat.hit(b, v, PUSH);
            Fx.shakeAround(w, b.getPos(), 18, 1.0f);
        });
        b.rainUntil = Combat.now() + 64 + 120;
        b.nextSkillAt = Combat.now() + 90;
    }

    /** 바람 칼날 비: 각 플레이어 발밑 + 둘레 두 곳에 원 (14틱) → 하늘에서 칼바람이 내려꽂힘 */
    static void rain(PillarBossEntity b, ServerWorld w) {
        if (Combat.now() < b.invulnUntil) return;   // 뿔이 나오는 동안은 기다림
        Random r = b.getRandom();
        for (LivingEntity p : foesIn(w, b.getBoundingBox().expand(16, 6, 16), x -> true)) {
            List<Vec3d> spots = new ArrayList<>();
            spots.add(p.getPos());
            for (int i = 0; i < 2; i++) spots.add(p.getPos().add((r.nextDouble() - 0.5) * 7, 0, (r.nextDouble() - 0.5) * 7));
            for (Vec3d s : spots) {
                WorldFx.warn(w, 0, s, new Vec3d(1, 0, 0), 1.7, 0, 14);
                Tasks.later(14, () -> {
                    if (!b.isAlive()) return;
                    WorldFx.beam(w, s.add(0, 12, 0), s, 0.12, 4, WIND_RGB);
                    WorldFx.wave(w, s.add(0, 0.1, 0), 0.2, 2.0, 6, WIND_RGB);
                    w.spawnParticles(ParticleTypes.SWEEP_ATTACK, s.x, s.y + 0.8, s.z, 2, 0.4, 0.3, 0.4, 0);
                    for (LivingEntity v : foesIn(w, new Box(s, s).expand(2, 2.5, 2), x -> flatDist(x.getPos(), s) <= 1.9)) Combat.hit(b, v, RAIN);
                });
            }
        }
        w.playSound(null, b.getBlockPos(), SoundEvents.ENTITY_BREEZE_SHOOT, SoundCategory.HOSTILE, 1.4f, 1.5f);
    }

    static void announce(PillarBossEntity b, ServerWorld w, String msg) {
        for (ServerPlayerEntity p : w.getPlayers()) if (p.squaredDistanceTo(b) < 64 * 64) p.sendMessage(Text.literal("🌪 " + msg).formatted(Formatting.AQUA), false);
    }

    // ═════════ 등장 · 쓰러짐 ═════════
    public static void onSpawn(PillarBossEntity b, ServerWorld w) {
        // 체력: 40칸 안 플레이어 수만큼 (한 명 늘 때마다 +60%)
        int n = Math.max(1, w.getPlayers(pl -> pl.isAlive() && !pl.isSpectator() && pl.squaredDistanceTo(b) < 1600).size());
        var hp = b.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_MAX_HEALTH);
        if (hp != null) { hp.setBaseValue(1000 * (1 + 0.6 * (n - 1))); b.setHealth(b.getMaxHealth()); }
        b.busyUntil = Combat.now() + 30;
        b.invulnUntil = Combat.now() + 30;
        b.nextSkillAt = Combat.now() + 80;
        WorldFx.wave(w, b.getPos().add(0, 0.1, 0), 0.4, 6, 14, WIND_RGB);
        helix(w, b.getPos(), new Vec3d(0, 1, 0), 3.0, 1.2, 3, 0, 8, PillarWind.WIND);
        w.playSound(null, b.getBlockPos(), SoundEvents.ENTITY_BREEZE_WIND_BURST.value(), SoundCategory.HOSTILE, 2.0f, 0.6f);
        announce(b, w, "바람이 멎었다… '바람의 전사'가 나타났다.");
    }

    /** 버팀이 터짐: 짧은 사이 많이 맞으면 바람을 터뜨려 둘레를 밀어냄 (잠깐 슈퍼아머) */
    public static void breakFree(PillarBossEntity b, ServerWorld w) {
        WorldFx.wave(w, b.getPos().add(0, 0.2, 0), 0.4, 5, 10, WIND_RGB);
        helix(w, b.getPos(), new Vec3d(0, 1, 0), 2.4, 1.0, 2, Combat.now() * 0.4, 8, PillarWind.WIND);
        w.playSound(null, b.getBlockPos(), SoundEvents.ENTITY_BREEZE_WIND_BURST.value(), SoundCategory.HOSTILE, 1.6f, 0.8f);
        for (LivingEntity v : foesIn(w, b.getBoundingBox().expand(5, 3, 5), x -> x.distanceTo(b) <= 5)) Combat.hit(b, v, PUSH);
        Fighter f = Combat.peek(b);
        if (f != null && f.stunned()) Combat.clearStun(b);
        if (b.nextSkillAt > Combat.now() + 10) b.nextSkillAt = Combat.now() + 10;   // 버티고 바로 반격
    }

    public static void onDeath(PillarBossEntity b, ServerWorld w, DamageSource src) {
        b.rainUntil = 0;
        WorldFx.wave(w, b.getPos().add(0, 0.1, 0), 0.5, 8, 18, WIND_RGB);
        w.playSound(null, b.getBlockPos(), SoundEvents.ENTITY_BREEZE_DEATH, SoundCategory.HOSTILE, 2.0f, 0.6f);
        String who = src.getAttacker() instanceof PlayerEntity p ? p.getName().getString() : "누군가";
        for (ServerPlayerEntity p : w.getServer().getPlayerManager().getPlayerList())
            p.sendMessage(Text.literal("🏆 " + who + " 일행이 '바람의 전사'를 쓰러뜨렸다!").formatted(Formatting.GOLD, Formatting.BOLD), false);
        // 보스 재능 카드: 근처 40칸에서 함께 싸운 플레이어 모두
        for (ServerPlayerEntity p : w.getPlayers(x -> x.isAlive() && !x.isSpectator() && x.squaredDistanceTo(b) < 40 * 40))
            bbc.grow.Growth.bossCard(p, "wind");
    }

    /** 전리품: 바람 돌격 · 브리즈 막대 · 다이아몬드 · 에메랄드 · 황금 사과 */
    public static void dropLoot(PillarBossEntity b) {
        Random r = b.getRandom();
        b.dropStack(new ItemStack(Items.WIND_CHARGE, 12 + r.nextInt(9)));
        b.dropStack(new ItemStack(Items.BREEZE_ROD, 2 + r.nextInt(3)));
        b.dropStack(new ItemStack(Items.DIAMOND, 2 + r.nextInt(3)));
        b.dropStack(new ItemStack(Items.EMERALD, 5 + r.nextInt(6)));
        b.dropStack(new ItemStack(Items.GOLDEN_APPLE, 1 + r.nextInt(2)));
        bbc.item.Loot.windBoss(b);
    }
}
