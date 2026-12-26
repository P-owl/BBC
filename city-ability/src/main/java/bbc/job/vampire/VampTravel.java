package bbc.job.vampire;

import bbc.combat.Combat;
import bbc.combat.Fx;
import bbc.combat.Motion;
import bbc.combat.WorldFx;
import bbc.job.JobSkills;
import bbc.job.Stamina;
import bbc.move.Travel;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;

import java.util.Locale;

/** 뱀파이어 · 기둥 속 사내 · 완전생물 공통 이동기 (모두 같음): V = 앞으로 빠른 대시 (약 14칸, 공중에서도) · Shift+V = 위로 크게 도약 (약 17칸, 보는 쪽으로 조금씩 나아감) */
final class VampTravel implements Travel.Kit {
    static final VampTravel INSTANCE = new VampTravel();
    private VampTravel() {}

    private static final int DASH_TICKS = 9;
    private static final double COST = 15, DASH_SPEED = 1.55, LEAP_UP = 1.72, LEAP_FORWARD = 0.4;

    @Override
    public void start(ServerPlayerEntity p, boolean sneak) {
        if (PillarHeat.petrified(p) || UltimateLife.inRitual(p) || sneak && !p.isOnGround()) return;
        if (!Stamina.spend(p, COST)) { JobSkills.bar(p, "스태미나가 모자랍니다", Formatting.RED); return; }
        ServerWorld w = p.getServerWorld();
        Vec3d c = p.getPos(), d = Combat.horizontal(p.getRotationVec(1f));
        Travel.begin(p, this, sneak ? "leap" : "dash");
        Travel.rest(p, sneak ? 30 : 20);
        if (sneak) {
            Travel.signal(p, String.format(Locale.ROOT, "leap:%.3f,%.3f", LEAP_FORWARD, LEAP_UP));
            Motion.play(p, "mv_vm_leap");
            Fx.debris(w, c, 16, 1.5);
            Fx.wave(w, c.add(0, 0.1, 0), 0.4, 4.4, Fx.WHITE, 8);
            Fx.shakeAround(w, c, 6, 0.4f);
            w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_IRON_GOLEM_ATTACK, SoundCategory.PLAYERS, 1.0f, 0.6f);
        } else {
            Travel.run(p, DASH_SPEED, 0, 0);
            Motion.play(p, "mv_vm_dash");
            WorldFx.ring(w, c.add(0, 1.0, 0).add(d.multiply(0.6)), d, 0.4, 2.2, 0.25, 7, 0xFFFFFF);
            if (p.isOnGround()) Fx.debris(w, c, 7, 0.9);
        }
        Fx.streak(p, sneak ? 14 : DASH_TICKS);
        WorldFx.lines(w, p, sneak ? 14 : DASH_TICKS);
        w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 1.1f, 0.55f);
    }

    @Override public void key(ServerPlayerEntity p, Travel.State s, int key) {}

    @Override
    public void tick(ServerPlayerEntity p, Travel.State s) {
        if (s.mode.equals("dash")) {
            if (s.age() < DASH_TICKS) return;
            Travel.end(p);   // 모션은 그대로 — 앞발을 디디며 일어서는 뒷부분이 이어짐
            return;
        }
        if (s.mode.equals("leap") && s.age() > 8 && p.getY() < s.y) { s.mode = "fall"; Motion.play(p, "mv_vm_fall"); }   // 내려오기 시작
        s.y = p.getY();
        if (s.age() < 5) return;
        if (p.isTouchingWater() || s.age() > 160) { Travel.end(p); Motion.play(p, "stop"); return; }
        if (!p.isOnGround()) return;
        Travel.end(p);
        Motion.play(p, "mv_vm_land");
        ServerWorld w = p.getServerWorld();
        Fx.wave(w, p.getPos().add(0, 0.1, 0), 0.3, 3.0, Fx.WHITE, 7);
        Fx.debris(w, p.getPos(), 12, 1.3);
        Fx.shakeAround(w, p.getPos(), 6, 0.35f);
        w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_PLAYER_BIG_FALL, SoundCategory.PLAYERS, 0.9f, 0.7f);
    }

    @Override
    public void cut(ServerPlayerEntity p, Travel.State s) {
        String m = Motion.last(p);
        if (m != null && m.startsWith("mv_")) Motion.play(p, "stop");
    }
}
