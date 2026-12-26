package bbc.job.alchemy;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

import bbc.core.Tasks;

/**
 * 땅에서 연성된 바위 팔: 네모난 팔이 휘어 자라며 끝의 주먹(손바닥 · 손가락 넷 · 엄지)이 상대를 때림. 때린 뒤 잠시 있다가 무너짐 (계속 쌓이면 상대가 안 보임).
 * 각성기 '대지의 심판' 에서 수십 개를 연달아 씀. 블록 디스플레이라 지형은 안 건드림
 */
final class StoneArmsFx {
    private static final BlockState ARM = Blocks.POLISHED_ANDESITE.getDefaultState(), ARM2 = Blocks.ANDESITE.getDefaultState();
    private static final BlockState PALM = Blocks.STONE.getDefaultState(), FINGER = Blocks.SMOOTH_STONE.getDefaultState();
    static final int REACH_TICKS = 5;
    static final double FIST = 1.82;
    private static final int SEGS = 10;

    private final ServerWorld w;
    StoneArmsFx(ServerWorld w) { this.w = w; }

    /** 주먹 조각: 주먹 기준 상자 (가운데 x · 시작 y · 가운데 z, 크기) — y 가 뻗는 쪽 */
    private record Piece(Entity e, float x, float y, float z, float sx, float sy, float sz) {}

    /** base(땅속) 에서 솟아 c1 · c2 를 거쳐 end 까지 휘어 뻗음 (REACH_TICKS 틱), 때린 뒤 life 틱 있다가 무너짐. end 는 주먹 뿌리 — 주먹 길이는 width × FIST. onHit 은 주먹이 닿는 틱에 */
    void punch(Vec3d base, Vec3d c1, Vec3d c2, Vec3d end, float width, int life, Runnable onHit) {
        List<Piece> fist = new ArrayList<>();
        List<Entity> mine = new ArrayList<>();
        float f = width * 1.6f;
        piece(fist, base, PALM, 0, 0, 0, f, f * 0.85f, f * 0.9f);
        for (int i = 0; i < 4; i++) piece(fist, base, FINGER, (i - 1.5f) * f * 0.25f, f * 0.72f, 0.03f * f, f * 0.225f, f * 0.42f, f * 0.95f);
        piece(fist, base, FINGER, f * 0.12f, f * 0.45f, f * 0.52f, f * 0.62f, f * 0.26f, f * 0.2f);
        BlockStateParticleEffect rock = new BlockStateParticleEffect(ParticleTypes.BLOCK, PALM);
        w.spawnParticles(rock, base.x, base.y + 1.1, base.z, 16, 0.5, 0.1, 0.5, 0.25);
        w.spawnParticles(ParticleTypes.ELECTRIC_SPARK, base.x, base.y + 1.2, base.z, 6, 0.4, 0.3, 0.4, 0.2);
        w.playSound(null, BlockPos.ofFloored(base), SoundEvents.BLOCK_DEEPSLATE_BREAK, SoundCategory.PLAYERS, 1.2f, 0.6f);
        for (int t = 1; t <= REACH_TICKS; t++) {
            final int tt = t;
            Tasks.later(t, () -> {
                double u0 = ease((tt - 1) / (double) REACH_TICKS), u1 = ease(tt / (double) REACH_TICKS);
                int from = (int) Math.round(u0 * SEGS), to = (int) Math.round(u1 * SEGS);
                for (int k = from; k < to; k++) {
                    Vec3d a = at(base, c1, c2, end, k / (double) SEGS), b = at(base, c1, c2, end, (k + 1) / (double) SEGS);
                    Entity s = StonePillarFx.segment(w, a, b, k % 3 == 2 ? ARM2 : ARM, width * (0.92f + 0.1f * k / SEGS));
                    if (s != null) mine.add(s);
                }
                Vec3d p = at(base, c1, c2, end, u1), d = p.subtract(at(base, c1, c2, end, Math.max(0, u1 - 0.06))).normalize();
                aim(fist, p, d);
                if (tt == REACH_TICKS) onHit.run();
            });
        }
        Tasks.later(REACH_TICKS + life, () -> { for (Piece q : fist) mine.add(q.e); breakUp(mine); });
    }

    private static double ease(double u) { return u * u * (2.2 - 1.2 * u); }   // 느리게 솟아 빠르게 꽂힘
    private static Vec3d at(Vec3d a, Vec3d b, Vec3d c, Vec3d d, double u) {
        double v = 1 - u;
        return a.multiply(v * v * v).add(b.multiply(3 * v * v * u)).add(c.multiply(3 * v * u * u)).add(d.multiply(u * u * u));
    }

    private void piece(List<Piece> l, Vec3d at, BlockState s, float x, float y, float z, float sx, float sy, float sz) {
        Entity e = GodHandFx.display(w, s, at.x, at.y, at.z);
        if (e == null) return;
        NbtCompound n = new NbtCompound();
        e.writeNbt(n);
        n.putInt("teleport_duration", 1);
        e.readNbt(n);
        l.add(new Piece(e, x, y, z, sx, sy, sz));
    }

    private static void aim(List<Piece> fist, Vec3d p, Vec3d d) {
        Quaternionf rot = new Quaternionf().rotationTo(0, 1, 0, (float) d.x, (float) d.y, (float) d.z);
        for (Piece q : fist) {
            Vector3f o = new Vector3f(q.x - q.sx / 2, q.y, q.z - q.sz / 2).rotate(new Quaternionf(rot));
            q.e.requestTeleport(p.x, p.y, p.z);
            GodHandFx.transform(q.e, rot, o, new Vector3f(q.sx, q.sy, q.sz), 1);
        }
    }

    private void breakUp(List<Entity> parts) {
        BlockStateParticleEffect rock = new BlockStateParticleEffect(ParticleTypes.BLOCK, ARM);
        for (int i = 0; i < parts.size(); i++) {
            Entity e = parts.get(i);
            Tasks.later(i % 4, () -> { w.spawnParticles(rock, e.getX(), e.getY(), e.getZ(), 5, 0.3, 0.3, 0.3, 0.08); e.discard(); });
        }
    }
}
