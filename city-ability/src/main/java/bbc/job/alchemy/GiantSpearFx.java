package bbc.job.alchemy;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** 각성기의 거대한 창 (블록 디스플레이 5개: 자루 · 이음 고리 둘 · 창날 둘). 자리 = 손잡이, 방향 = 창끝. 텔레포트는 6틱 동안 미끄러지듯 이어짐 */
final class GiantSpearFx {
    /** 자루를 따라 시작 · 길이 · 굵기 (칸), roll = 축 둘레 회전 */
    private record Part(Entity e, float from, float len, float width, float depth, float roll) {}
    private final List<Part> parts = new ArrayList<>();

    GiantSpearFx(ServerWorld w, Vec3d at, Vec3d dir) {
        add(w, at, Blocks.POLISHED_DEEPSLATE.getDefaultState(), -2.4f, 5.2f, 0.26f, 0.26f, 0);
        add(w, at, Blocks.IRON_BLOCK.getDefaultState(), 2.0f, 0.22f, 0.42f, 0.42f, 45);
        add(w, at, Blocks.IRON_BLOCK.getDefaultState(), 2.6f, 0.30f, 0.52f, 0.52f, 45);
        add(w, at, Blocks.POLISHED_ANDESITE.getDefaultState(), 2.8f, 1.7f, 0.95f, 0.22f, 0);
        add(w, at, Blocks.IRON_BLOCK.getDefaultState(), 3.4f, 1.9f, 0.5f, 0.26f, 0);
        aim(dir, 0.05f, 0);
    }

    private void add(ServerWorld w, Vec3d at, BlockState s, float from, float len, float width, float depth, float roll) {
        Entity e = GodHandFx.display(w, s, at.x, at.y, at.z);
        if (e != null) parts.add(new Part(e, from, len, width, depth, roll));
    }

    /** 창끝을 dir 로. grow = 전체 크기 (연성되며 자라남), interp 틱 동안 이어짐 */
    void aim(Vec3d dir, float grow, int interp) {
        Vec3d d = dir.normalize();
        for (Part p : parts) {
            Quaternionf rot = new Quaternionf().rotationTo(0, 1, 0, (float) d.x, (float) d.y, (float) d.z).rotateY((float) Math.toRadians(p.roll));
            float ww = p.width * grow, dd = p.depth * grow, ll = p.len * grow;
            Vector3f c = new Vector3f(ww / 2, 0, dd / 2).rotate(new Quaternionf(rot));
            Vector3f b = new Vector3f((float) d.x, (float) d.y, (float) d.z).mul(p.from * grow);
            GodHandFx.transform(p.e, rot, b.sub(c), new Vector3f(ww, ll, dd), interp);
        }
    }

    void move(Vec3d at) { for (Part p : parts) p.e.requestTeleport(at.x, at.y, at.z); }
    void discard() { for (Part p : parts) p.e.discard(); }
}
