package bbc.job.vampire;

import bbc.combat.Combat;
import bbc.combat.CombatTag;
import bbc.combat.Fx;
import bbc.combat.Motion;
import bbc.core.PlayerData;
import bbc.core.Tasks;
import bbc.job.JobSkills;
import bbc.job.Jobs;
import bbc.job.Stamina;
import bbc.move.Travel;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;

import java.util.Locale;

/**
 * 뱀파이어 계열 이동기 — 조작은 모두 같음: V 톡 = 도약 · V 꾹 = 달리기 (떼도 계속, V/Shift 멈춤 · Space 도약 · S 감속) · Shift+V = 위로 도약.
 *  · 뱀파이어: 낮게 엎드린 큰 걸음, 벽을 만나면 발을 벽에 박으며 수직으로 달려 오름 · 물은 밟는 자리가 얼어붙음 (근거: 1부 — 발을 저택 벽에 박고 걸어 오름, 기화냉동법). 밤에는 도약이 더 큼
 *  · 열: 등에서 끓는 김을 뿜어 한 번에 9칸씩 튀어 나감
 *  · 바람: 허공에 감은 바람을 한 발씩 디딤, 고개를 들면 하늘로 (땅에서 24칸까지) (근거: 몸의 관에서 뿜은 김을 회오리로 두름)
 *  · 빛: 섬광처럼 6칸씩 미끄러졌다 멈춤, 벽은 칼날로 그으며 오름 (근거: 가장 빠른 발 · 앞으로 순간이동하는 돌진)
 *  · 완전생물: 날개를 펴고 날갯짓마다 9칸, 보는 쪽으로 자유롭게 (땅에서 60칸까지)
 * 걸음 · 그림은 client/TravelClient (KINDS 1~5). 전투 중(CombatTag)에는 도약만, 재사용 10초
 */
final class VampTravel implements Travel.Kit {
    static final VampTravel INSTANCE = new VampTravel();
    private VampTravel() {}

    /** 도약: 앞 속도 · 위 속도 / 위로 도약: 위 속도 */
    private record Form(int kind, String run, String leap, String land, double sp, double vy, double high, String name, SoundEvent go) {}
    private static final Form VAMP = new Form(1, "mv_vm_run", "mv_vm_leap", "mv_vm_land", 1.05, 1.15, 1.55, "밤의 질주", SoundEvents.ENTITY_RAVAGER_STEP),
            HEAT = new Form(2, "mv_ph_jet", "mv_ph_leap", "mv_vm_land", 1.35, 1.0, 1.75, "증기 분사", SoundEvents.BLOCK_LAVA_EXTINGUISH),
            WIND = new Form(3, "mv_pw_step", "mv_pw_leap", "mv_pw_land", 0.95, 1.3, 1.85, "바람 딛기", SoundEvents.ENTITY_BREEZE_WIND_BURST.value()),
            LIGHT = new Form(4, "mv_pl_dash", "mv_pl_leap", "mv_vm_land", 1.9, 0.5, 1.6, "섬광 질주", SoundEvents.ITEM_TRIDENT_RIPTIDE_1.value()),
            ULT = new Form(5, "mv_ul_fly", "mv_ul_leap", "mv_pw_land", 1.2, 1.5, 2.0, "날개 질주", SoundEvents.ENTITY_ENDER_DRAGON_FLAP);

    private static Form form(ServerPlayerEntity p) {
        PlayerData.Entry e = Jobs.entry(p);
        return UltimateForm.is(e) ? ULT : PillarHeat.is(e) ? HEAT : PillarWind.is(e) ? WIND : PillarLight.is(e) ? LIGHT : VAMP;
    }

    private static final int DECIDE = 4;
    private static final double LEAP_COST = 15, RIDE_COST = 0.5;

    @Override
    public void start(ServerPlayerEntity p, boolean sneak) {
        if (PillarHeat.petrified(p) || UltimateLife.inRitual(p)) return;
        if (!p.isOnGround()) return;
        if (Stamina.get(p) < LEAP_COST) { JobSkills.bar(p, "스태미나가 모자랍니다", Formatting.RED); return; }
        Travel.State s = Travel.begin(p, this, sneak ? "high" : "wait");
        Travel.signal(p, "wait");
        if (sneak) leap(p, s, true);
    }

    @Override
    public void key(ServerPlayerEntity p, Travel.State s, int key) {
        if (!s.mode.equals("ride")) return;
        if (key == Travel.JUMP) leap(p, s, false);
        else if (key == Travel.PRESS || key == Travel.STOP) stop(p);
    }

    @Override
    public void tick(ServerPlayerEntity p, Travel.State s) {
        Form f = form(p);
        switch (s.mode) {
            case "wait" -> {
                if (!s.held) { leap(p, s, false); return; }
                if (s.age() < DECIDE) return;
                if (CombatTag.tagged(p)) { leap(p, s, false); return; }
                s.to("ride");
                s.top = 0;   // 1 = 벽을 오르는 중
                if (f == ULT) Motion.play(p, "#wing:on");
                Travel.signal(p, "ride:" + f.kind);
                Motion.play(p, f.run);
                JobSkills.bar(p, f.name + " — Space 도약 · V / Shift 멈추기 · S 감속" + (f == WIND || f == ULT ? " · 보는 쪽으로 오르내림" : ""), Formatting.DARK_RED);
            }
            case "ride" -> {
                if (CombatTag.tagged(p) || PillarHeat.petrified(p) || !Stamina.spend(p, RIDE_COST)) { stop(p); return; }
                if (f == ULT && s.age() % 20 == 0) Motion.play(p, "#wing:on");
            }
            case "leap" -> {
                if (f == ULT && s.age() % 20 == 0) Motion.play(p, "#wing:on");
                if (s.age() < 5) return;
                if (p.isTouchingWater() || s.age() > 160) { Travel.end(p); Motion.play(p, "stop"); fold(p); return; }
                if (!p.isOnGround()) return;
                Travel.end(p);
                Motion.play(p, f.land);
                fold(p);
                ServerWorld w = p.getServerWorld();
                boolean soft = f == WIND || f == ULT;
                Fx.wave(w, p.getPos().add(0, 0.1, 0), 0.3, soft ? 2.0 : 3.0, Fx.WHITE, 7);
                if (!soft) Fx.debris(w, p.getPos(), 8, 1.0);
                w.playSound(null, p.getBlockPos(), soft ? SoundEvents.ENTITY_PLAYER_SMALL_FALL : SoundEvents.ENTITY_PLAYER_BIG_FALL, SoundCategory.PLAYERS, 0.9f, 0.7f);
            }
            default -> {}
        }
    }

    /** 뱀파이어: 벽을 오르기 시작 · 끝낼 때 모션을 바꿈 */
    @Override
    public void step(ServerPlayerEntity p, Travel.State s, boolean wall) {
        if (form(p) != VAMP || wall == s.top > 0) return;
        s.top = wall ? 1 : 0;
        Motion.play(p, wall ? "mv_vm_wall" : "mv_vm_run");
    }

    @Override
    public void cut(ServerPlayerEntity p, Travel.State s) {
        String m = Motion.last(p);
        if (m != null && m.startsWith("mv_")) Motion.play(p, "stop");
        fold(p);
    }

    private static void stop(ServerPlayerEntity p) {
        Travel.end(p);
        Motion.play(p, "stop");
        fold(p);
    }
    /** 비행 기술을 켜 두지 않았으면 날개를 접음 */
    private static void fold(ServerPlayerEntity p) {
        if (form(p) == ULT && !p.getAbilities().allowFlying && !bbc.combat.Awaken.active(p)) Motion.play(p, "#wing:off");
    }

    private static void leap(ServerPlayerEntity p, Travel.State s, boolean high) {
        if (!Stamina.spend(p, LEAP_COST)) { stop(p); return; }
        Form f = form(p);
        ServerWorld w = p.getServerWorld();
        double up = Math.max(0, -p.getPitch()) / 90.0, night = f == VAMP && VampireJob.isNight(w) ? 1.12 : 1;
        double vy = (high ? f.high : f.vy + (f.high - f.vy) * up) * night, sp = high ? 0.12 : f.sp * (1 - 0.6 * up * up) * night;
        s.to("leap");
        Travel.cooldown(p, CombatTag.tagged(p) ? 200 : 20);
        if (f == ULT) Motion.play(p, "#wing:on");
        Travel.signal(p, String.format(Locale.ROOT, "leap:%.3f,%.3f", sp, vy));
        Motion.play(p, f.leap);
        Vec3d c = p.getPos(), d = Combat.horizontal(p.getRotationVec(1f)), dir = d.multiply(sp).add(0, vy, 0).normalize();
        w.playSound(null, p.getBlockPos(), f.go, SoundCategory.PLAYERS, 1.0f, 0.9f);
        if (f == VAMP) { Fx.debris(w, c, 14, 1.3); Fx.wave(w, c.add(0, 0.1, 0), 0.3, 3.6, Fx.WHITE, 7); Fx.streak(p, 14); }
        else if (f == HEAT) {
            Fx.wave(w, c.add(0, 0.1, 0), 0.4, 4.2, Fx.WHITE, 8);
            for (int i = 0; i < 9; i += 2) Tasks.later(i, () -> {   // 솟는 동안 계속 뿜음
                if (p.isDisconnected()) return;
                Vec3d q = p.getPos().add(0, 0.8, 0);
                bbc.combat.WorldFx.beam(w, q, q.subtract(dir.multiply(3.2)), 0.45, 4, 0xFF9A40);
                bbc.combat.WorldFx.puff(w, q.subtract(dir.multiply(1.8)), 1.1, 16, 0xF2EEE6);
                w.spawnParticles(ParticleTypes.FLAME, q.x, q.y, q.z, 6, 0.2, 0.2, 0.2, 0.04);
            });
        } else if (f == WIND) {
            for (int i = 0; i < 3; i++) bbc.combat.WorldFx.helix(w, c.add(0, 0.1, 0), new Vec3d(0, 1, 0), 4.5 + i, 0.7 + i * 0.45, 3, i * 2.1, 14, i == 0 ? 0xFFFFFF : 0xD8F0FF, 0.12);
            bbc.combat.WorldFx.ring(w, c.add(0, 0.3, 0), new Vec3d(0, 1, 0), 0.4, 3.0, 0.3, 9, 0xD8F0FF);
        } else if (f == LIGHT) {
            Vec3d q = c.add(0, 1.0, 0);
            bbc.combat.WorldFx.glint(w, q.add(d.multiply(0.6)), 1.6, 0xFFFFFF);
            for (int i = 1; i < 10; i++) Tasks.later(i, () -> { if (!p.isDisconnected()) { Vec3d n = p.getPos().add(0, 1.0, 0); bbc.combat.WorldFx.beam(w, n.subtract(dir.multiply(2.6)), n, 0.4, 6, 0xB8E6FF); } });
        } else {
            Fx.wave(w, c.add(0, 0.1, 0), 0.5, 5.0, Fx.WHITE, 9);
            Fx.debris(w, c, 10, 1.4);
            UltimateForm.feathers(w, c.add(0, 1.3, 0), 14, 0.9);
        }
        if (f != LIGHT && f != WIND) Fx.shakeAround(w, c, 6, 0.35f);
    }
}
