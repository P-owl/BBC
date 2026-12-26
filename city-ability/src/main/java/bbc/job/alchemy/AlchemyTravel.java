package bbc.job.alchemy;

import bbc.combat.Combat;
import bbc.combat.CombatTag;
import bbc.combat.Fx;
import bbc.combat.Motion;
import bbc.core.Tasks;
import bbc.job.JobSkills;
import bbc.job.Stamina;
import bbc.move.StonePlatform;
import bbc.move.Travel;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 연금술사 이동기: 땅을 짚어 연성한 바위로 몸을 옮김. 손뼉 → 한 손 짚기(5틱) 뒤에 갈림
 *  · 톡 (5틱 안에 뗌)   = 대도약: 발밑 기둥이 비스듬히 솟아 보는 쪽으로 쏘아 올림 (27~31칸, 위를 볼수록 높이 (최고 18칸))
 *  · 꾹 (계속 누름)     = 발판 질주: 바위판을 타고 땅 위를 달림. 턱 · 벽 5칸까지 타고 오르고 틈 · 물을 건넘. 한 번 타면 손을 떼도 계속,
 *                         다시 V 나 Shift = 내림 · Space = 그대로 대도약 · S = 감속
 *  · Shift + 꾹         = 승천 발판: 발밑 기둥이 솟는 동안 올라감 (최대 24칸). 떼면 멈추고 기둥이 12초 남음 (다른 사람도 올라설 수 있음)
 * 전투 중(CombatTag)에는 대도약만 되고 재사용이 길어짐 (도망 전용이 되지 않게). 누구에게 맞으면 끊김
 */
public final class AlchemyTravel implements Travel.Kit {
    public static final AlchemyTravel INSTANCE = new AlchemyTravel();
    private AlchemyTravel() {}

    private static final int DECIDE = 5, MAX_RISE = 24, COLUMN_LIFE = 240;
    private static final double LEAP_COST = 15, RIDE_COST = 0.5, RISE_COST = 0.6;
    private static final BlockState ROCK = Blocks.POLISHED_ANDESITE.getDefaultState();

    @Override
    public void start(ServerPlayerEntity p, boolean sneak) {
        String no = AlchemistJob.gloveMissing(p);
        if (no != null) { JobSkills.bar(p, no, Formatting.RED); return; }
        if (!p.isOnGround()) { JobSkills.bar(p, "땅을 짚어야 연성할 수 있습니다", Formatting.GRAY); return; }
        if (Stamina.get(p) < LEAP_COST) { JobSkills.bar(p, "스태미나가 모자랍니다", Formatting.RED); return; }
        if (sneak && CombatTag.tagged(p)) { JobSkills.bar(p, "전투 중엔 대도약만 됩니다", Formatting.GRAY); return; }
        Travel.begin(p, this, sneak ? "plant_rise" : "plant");
        Travel.signal(p, "wait");
        Motion.play(p, "mv_al_start");
        Tasks.later(2, () -> p.getServerWorld().playSound(null, p.getBlockPos(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 0.6f, 1.9f));
    }

    @Override
    public void key(ServerPlayerEntity p, Travel.State s, int key) {
        switch (s.mode) {
            case "ride" -> {
                if (key == Travel.JUMP) leap(p, s);
                else if (key == Travel.PRESS || key == Travel.STOP) dismount(p);
            }
            case "rise" -> { if (key == Travel.RELEASE || key == Travel.JUMP) top(p, s, Math.min(s.top, Math.ceil(p.getY() + 0.4))); }
            default -> {}
        }
    }

    @Override
    public void tick(ServerPlayerEntity p, Travel.State s) {
        ServerWorld w = p.getServerWorld();
        switch (s.mode) {
            case "plant", "plant_rise" -> {
                if (s.age() < DECIDE) return;
                Alchemy.fx(w, p.getBlockPos(), Alch.entry(p).truth);
                AlchemySounds.play(p, AlchemySounds.SPARK, 0.8f);
                if (s.mode.equals("plant_rise")) rise(p, s);
                else if (s.held && !CombatTag.tagged(p)) ride(p, s);
                else leap(p, s);
            }
            case "ride" -> {
                if (CombatTag.tagged(p) || !Stamina.spend(p, RIDE_COST)) { dismount(p); return; }
                Double g = AlchemyFx.ground(w, p.getPos());
                if (g != null && s.age() % 2 == 0 && p.getY() - g < 5) {   // 지나온 땅이 판째로 솟았다 가라앉음
                    double h = Math.max(0.25, p.getY() - g - 0.5);
                    AlchemyFx.display(w, ROCK, p.getX(), g, p.getZ(), 1.5f, (float) h, 1.5f, 0, 7, 3);
                    w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, w.getBlockState(BlockPos.ofFloored(p.getX(), g - 0.5, p.getZ()))), p.getX(), g + 0.1, p.getZ(), 8, 0.7, 0.1, 0.7, 0.15);
                }
                if (s.age() % 5 == 0) w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_DEEPSLATE_STEP, SoundCategory.PLAYERS, 1.0f, 0.6f);
            }
            case "rise" -> {
                if (!Stamina.spend(p, RISE_COST) || p.getY() >= s.top - 0.05 || s.age() > 90) { top(p, s, Math.min(s.top, Math.ceil(p.getY() - 0.05))); return; }
                if (s.age() % 4 == 0) {
                    w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, ROCK), s.x, s.y + 0.1, s.z, 14, 1.4, 0.1, 1.4, 0.15);
                    w.playSound(null, BlockPos.ofFloored(s.x, p.getY(), s.z), SoundEvents.BLOCK_DEEPSLATE_PLACE, SoundCategory.PLAYERS, 1.0f, 0.5f);
                }
            }
            case "settle" -> { if (s.age() >= 6) { Travel.end(p); Motion.play(p, "stop"); } }
            case "leap" -> {
                if (s.age() < 5) return;
                if (p.isTouchingWater()) { Travel.end(p); Motion.play(p, "stop"); return; }
                if (p.isOnGround()) {
                    Travel.end(p);
                    Motion.play(p, "mv_al_land");
                    Fx.wave(w, p.getPos().add(0, 0.1, 0), 0.3, 2.4, Fx.WHITE, 6);
                    Fx.debris(w, p.getPos(), 8, 0.9);
                    w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_PLAYER_BIG_FALL, SoundCategory.PLAYERS, 0.9f, 0.7f);
                } else if (s.age() > 140) { Travel.end(p); Motion.play(p, "stop"); }
            }
            default -> {}
        }
    }

    @Override
    public void cut(ServerPlayerEntity p, Travel.State s) {
        String m = Motion.last(p);
        if (m != null && m.startsWith("mv_al_")) Motion.play(p, "stop");   // 맞는 모션 · 기술 모션이 이미 덮었으면 그대로
        if (s.mode.equals("ride")) crumble(p);
        if (s.mode.equals("rise")) column(p, s, Math.floor(p.getY() + 0.05));
    }

    // ───────── 대도약 ─────────
    private void leap(ServerPlayerEntity p, Travel.State s) {
        if (!Stamina.spend(p, LEAP_COST)) { if (s.mode.equals("ride")) dismount(p); else { Travel.end(p); Motion.play(p, "stop"); } return; }
        boolean riding = s.mode.equals("ride");
        ServerWorld w = p.getServerWorld();
        Vec3d d = Combat.horizontal(p.getRotationVec(1f));
        double up = Math.max(0, -p.getPitch()) / 90.0;      // 위를 볼수록 높고 짧게
        double vy = 1.05 + 0.75 * up, sp = 1.05 - 0.6 * up * up;
        s.to("leap");
        Travel.cooldown(p, CombatTag.tagged(p) ? 200 : 20);
        Travel.signal(p, String.format(Locale.ROOT, "leap:%.3f,%.3f", sp, vy));
        Motion.play(p, "mv_al_leap");
        Double g = AlchemyFx.ground(w, p.getPos());
        double gy = g == null ? p.getY() - 1 : g;
        // 발밑에서 비스듬한 기둥이 자라 밀어 올림
        Vec3d base = new Vec3d(p.getX() - d.x * 1.2, gy - 0.8, p.getZ() - d.z * 1.2), end = base.add(d.x * 3.4, 3.6 + (p.getY() - gy), d.z * 3.4);
        List<Entity> parts = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            final Vec3d a = base.lerp(end, i / 4.0), b = base.lerp(end, (i + 1) / 4.0);
            Tasks.later(i, () -> { Entity e = StonePillarFx.segment(w, a, b, ROCK, 1.4f); if (e != null) parts.add(e); });
        }
        Tasks.later(24, () -> { for (Entity e : parts) { w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, ROCK), e.getX(), e.getY() + 0.5, e.getZ(), 12, 0.6, 0.5, 0.6, 0.1); e.discard(); } });
        Fx.debris(w, new Vec3d(p.getX(), gy, p.getZ()), riding ? 8 : 12, 1.1);
        Fx.wave(w, new Vec3d(p.getX(), gy + 0.1, p.getZ()), 0.4, 3.4, Fx.WHITE, 7);
        Fx.streak(p, 12);
        w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.PLAYERS, 1.2f, 0.6f);
        w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_DEEPSLATE_BREAK, SoundCategory.PLAYERS, 1.4f, 0.6f);
    }

    // ───────── 발판 질주 ─────────
    private void ride(ServerPlayerEntity p, Travel.State s) {
        s.to("ride");
        Travel.signal(p, "ride");
        Motion.play(p, "mv_al_ride");
        ServerWorld w = p.getServerWorld();
        Fx.debris(w, p.getPos(), 8, 1.0);
        w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_DEEPSLATE_BREAK, SoundCategory.PLAYERS, 1.3f, 0.6f);
        JobSkills.bar(p, "발판 질주 — Space 도약 · V / Shift 내리기 · S 감속", Formatting.AQUA);
    }
    private void dismount(ServerPlayerEntity p) {
        Travel.end(p);
        Motion.play(p, "stop");
        crumble(p);
    }
    private static void crumble(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        w.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, ROCK), p.getX(), p.getY() - 0.2, p.getZ(), 40, 1.0, 0.15, 1.0, 0.12);
        w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_STONE_BREAK, SoundCategory.PLAYERS, 1.2f, 0.6f);
    }

    // ───────── 승천 발판 ─────────
    private void rise(ServerPlayerEntity p, Travel.State s) {
        ServerWorld w = p.getServerWorld();
        Double g = AlchemyFx.ground(w, p.getPos());
        s.x = p.getX(); s.y = Travel.onPlatform(p) || g == null ? p.getY() : g; s.z = p.getZ();
        int free = 0;   // 머리 위로 빈 칸
        BlockPos.Mutable q = new BlockPos.Mutable();
        for (int i = 1; i <= MAX_RISE + 2; i++) {
            q.set(Math.floor(p.getX()), Math.floor(p.getY() + 0.01) + i, Math.floor(p.getZ()));
            if (!w.getBlockState(q).getCollisionShape(w, q).isEmpty()) break;
            free = i;
        }
        s.top = Math.floor(p.getY() + 0.01) + Math.min(MAX_RISE, free - 1);
        if (free < 3 || !s.held) {   // 머리 위가 막혔거나 짚는 사이 뗌
            if (free < 3) JobSkills.bar(p, "머리 위가 막혀 있습니다", Formatting.GRAY);
            Travel.end(p); Motion.play(p, "stop");
            return;
        }
        s.to("rise");
        Travel.signal(p, String.format(Locale.ROOT, "rise:%.3f,%.3f", s.y, s.top));
        Motion.play(p, "mv_al_rise");
        Fx.debris(w, p.getPos(), 12, 1.6);
        Fx.shakeAround(w, p.getPos(), 8, 0.4f);
        w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_WARDEN_DIG, SoundCategory.PLAYERS, 1.2f, 0.9f);
    }
    /** 멈춤: 윗면을 칸에 맞추고 밟을 수 있는 발판을 둠 */
    private void top(ServerPlayerEntity p, Travel.State s, double topY) {
        column(p, s, topY);
        s.to("settle");
        Travel.signal(p, String.format(Locale.ROOT, "settle:%.3f", topY));
        p.getServerWorld().playSound(null, p.getBlockPos(), SoundEvents.BLOCK_DEEPSLATE_PLACE, SoundCategory.PLAYERS, 1.4f, 0.4f);
    }
    private static void column(ServerPlayerEntity p, Travel.State s, double topY) {
        int h = (int) Math.ceil(topY - s.y);
        if (h > 0) StonePlatform.spawn(p.getServerWorld(), s.x, topY, s.z, h, COLUMN_LIFE);
    }
}
