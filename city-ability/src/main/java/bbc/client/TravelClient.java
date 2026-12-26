package bbc.client;

import bbc.move.StonePlatform;
import bbc.net.KeyPayload;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;

import java.util.HashMap;
import java.util.Map;

/**
 * 이동기 (bbc.move.Travel) 의 클라이언트 쪽.
 *  - 내 몸: 매 틱 속도를 직접 정함 (바닐라는 정한 속도만큼 움직인 뒤 중력을 더하므로, 매 틱 덮으면 중력 없이 그대로 움직임)
 *  - 그림: 타고 있는 바위판 · 솟는 기둥을 몸 위치에 붙여 그림 (서버 디스플레이로 따라오게 하면 몇 틱씩 밀림)
 */
public final class TravelClient {
    private TravelClient() {}

    private static final class St { String mode; int age; double a, b; Vec3d v = Vec3d.ZERO; float yaw; }
    private static final Map<Integer, St> ST = new HashMap<>();
    private static final double RIDE_SPEED = 0.92, HOVER = 0.55, RISE_SPEED = 0.42;
    private static final int CLIMB = 5;
    private static final BlockState ROCK = Blocks.POLISHED_ANDESITE.getDefaultState(), ROCK2 = Blocks.ANDESITE.getDefaultState();
    private static boolean jumpWas, sneakWas, keyWas;

    static void init() {
        EntityRendererRegistry.register(StonePlatform.TYPE, PlatformRenderer::new);
        WorldRenderEvents.AFTER_ENTITIES.register(TravelClient::render);
    }
    static void clear() { ST.clear(); }

    /** "#mv:…" 처리했으면 true */
    static boolean handle(int id, String msg) {
        if (!msg.startsWith("#mv:")) return false;
        String[] kv = msg.substring(4).split(":", 2);
        if (kv[0].equals("off")) { ST.remove(id); return true; }
        St old = ST.get(id), s = new St();
        s.mode = kv[0];
        if (old != null) { s.v = old.v; s.yaw = old.yaw; }
        if (kv.length > 1) { String[] n = kv[1].split(","); s.a = Double.parseDouble(n[0]); if (n.length > 1) s.b = Double.parseDouble(n[1]); }
        ST.put(id, s);
        return true;
    }

    private static St mine() {
        ClientPlayerEntity p = MinecraftClient.getInstance().player;
        return p == null ? null : ST.get(p.getId());
    }
    /** 이동기가 몸을 움직이는 중 (바닐라 점프 · 웅크리기를 막음) */
    public static boolean active() { return mine() != null; }

    /** 키 (매 틱): 누름 · 뗌, 타는 중의 점프 · 웅크리기 */
    static int[] keys(MinecraftClient c, boolean down) {
        boolean ok = c.currentScreen == null;
        boolean k = down && ok, j = ok && c.options.jumpKey.isPressed(), sn = ok && c.options.sneakKey.isPressed();
        int out = -1, out2 = -1;
        if (k != keyWas) out = !k ? KeyPayload.MOVE_BASE + 2 : sn ? KeyPayload.MOVE_BASE + 1 : KeyPayload.MOVE_BASE;
        if (active()) {
            if (j && !jumpWas) out2 = KeyPayload.MOVE_BASE + 3;
            else if (sn && !sneakWas) out2 = KeyPayload.MOVE_BASE + 4;
        }
        keyWas = k; jumpWas = j; sneakWas = sn;
        return new int[]{out, out2};
    }

    /** 틱 시작: 내 속도를 정함 */
    static void tick(MinecraftClient c) {
        if (c.world == null || c.player == null) { ST.clear(); return; }
        ST.keySet().removeIf(id -> c.world.getEntityById(id) == null);
        for (var e : ST.entrySet()) { e.getValue().age++; if (c.world.getEntityById(e.getKey()) instanceof Entity en && en != c.player) turn(e.getValue(), en); }
        ClientPlayerEntity p = c.player;
        St s = ST.get(p.getId());
        if (s == null) return;
        Vec3d look = Vec3d.fromPolar(0, p.getYaw());
        switch (s.mode) {
            case "wait" -> { Vec3d v = p.getVelocity(); p.setVelocity(v.x * 0.4, v.y, v.z * 0.4); s.v = Vec3d.ZERO; }
            case "ride" -> ride(c.world, p, s, look, c.options.backKey.isPressed());
            case "leap" -> leap(p, s, look);
            case "rise" -> { s.v = new Vec3d(0, Math.min(RISE_SPEED * Math.min(1, s.age / 4.0), Math.max(0, s.b - p.getY())), 0); p.setVelocity(s.v); }
            case "settle" -> { double dy = s.a + 0.01 - p.getY(); p.setVelocity(0, dy > 0 ? Math.min(0.42, dy) : -0.05, 0); s.v = Vec3d.ZERO; }
            default -> {}
        }
        turn(s, p);
        p.fallDistance = 0;
    }
    private static void turn(St s, Entity e) {
        double dx = e.getX() - e.prevX, dz = e.getZ() - e.prevZ;
        float want = dx * dx + dz * dz > 0.01 ? (float) Math.toDegrees(Math.atan2(-dx, dz)) : e.getYaw();
        s.yaw = s.age <= 1 ? want : s.yaw + MathHelper.wrapDegrees(want - s.yaw) * 0.5f;
    }

    /** 대도약: 가로 속도를 거의 그대로 두고 (바닐라 공기 저항은 너무 큼) 보는 쪽으로 조금씩 꺾임 */
    private static void leap(ClientPlayerEntity p, St s, Vec3d look) {
        if (s.age <= 1) s.v = new Vec3d(look.x * s.a, s.b, look.z * s.a);
        else if (s.age > 4 && p.isOnGround()) s.v = new Vec3d(s.v.x * 0.5, -0.1, s.v.z * 0.5);   // 내려섬 (서버가 끝낼 때까지 미끄러지지 않게)
        else {
            double vy = p.verticalCollision && s.v.y > 0 ? 0 : (s.v.y - 0.075) * 0.985;
            double sp = Math.hypot(s.v.x, s.v.z) * (p.horizontalCollision ? 0.5 : 0.995);
            Vec3d h = new Vec3d(s.v.x, 0, s.v.z);
            Vec3d d = h.lengthSquared() < 1e-6 ? look : h.normalize().multiply(0.93).add(look.multiply(0.07)).normalize();
            s.v = new Vec3d(d.x * sp, Math.max(-1.6, vy), d.z * sp);
        }
        p.setVelocity(s.v);
    }

    private static void ride(ClientWorld w, ClientPlayerEntity p, St s, Vec3d look, boolean brake) {
        double sp = brake ? 0.25 : RIDE_SPEED * Math.min(1, s.age / 10.0 + 0.2);
        Vec3d h = new Vec3d(s.v.x, 0, s.v.z).multiply(0.82).add(look.multiply(sp * 0.18));
        // 앞 3칸까지 땅을 보고 가장 높은 곳에 맞춤 (턱에 닿기 전에 미리 올라감)
        Vec3d d = h.lengthSquared() < 1e-6 ? look : h.normalize(), side = new Vec3d(-d.z, 0, d.x);
        double best = Double.NaN;
        boolean wall = false;
        for (double f = 0; f <= 3.01; f += 0.75) for (int q = -1; q <= 1; q++) {
            double g = top(w, p.getX() + d.x * f + side.x * q * 0.3, p.getY(), p.getZ() + d.z * f + side.z * q * 0.3);
            if (g == Double.POSITIVE_INFINITY) { if (f < 1.6) wall = true; continue; }
            if (!Double.isNaN(g) && (Double.isNaN(best) || g > best)) best = g;
        }
        double vy;
        if (Double.isNaN(best)) vy = Math.max(-0.35, s.v.y - 0.03);          // 낭떠러지: 활강하듯 천천히
        else {
            double dy = best + HOVER - p.getY();
            vy = s.v.y * 0.35 + 0.65 * MathHelper.clamp(dy * 0.5, -0.5, 0.9);
            if (dy > 1.0) h = h.multiply(MathHelper.clamp(1.6 / dy, 0.35, 1));   // 높은 턱은 느려지며 타고 오름
        }
        if (wall) h = h.multiply(0.3);
        s.v = new Vec3d(h.x, vy, h.z);
        p.setVelocity(s.v);
    }

    /** (x, z) 기둥의 땅 높이: 발 높이에서 막혀 있으면 위로 CLIMB 칸까지 빈 곳을, 비어 있으면 아래로 9칸까지. 못 오를 벽이면 +∞, 땅이 없으면 NaN */
    private static double top(ClientWorld w, double x, double y, double z) {
        BlockPos.Mutable q = new BlockPos.Mutable();
        int bx = MathHelper.floor(x), bz = MathHelper.floor(z), y0 = MathHelper.floor(y);
        double here = height(w, q.set(bx, y0, bz));
        if (!Double.isNaN(here)) {
            for (int k = 0; k <= CLIMB; k++) {
                double t = height(w, q.set(bx, y0 + k, bz));
                if (Double.isNaN(t)) continue;
                if (Double.isNaN(height(w, q.set(bx, y0 + k + 1, bz))) && Double.isNaN(height(w, q.set(bx, y0 + k + 2, bz)))) return t;
            }
            return Double.POSITIVE_INFINITY;
        }
        if (!Double.isNaN(height(w, q.set(bx, y0 + 1, bz)))) {   // 머리 높이에 걸리는 것
            double t = height(w, q.set(bx, y0 + 1, bz));
            if (Double.isNaN(height(w, q.set(bx, y0 + 2, bz))) && Double.isNaN(height(w, q.set(bx, y0 + 3, bz)))) return t;
            return Double.POSITIVE_INFINITY;
        }
        for (int k = 1; k <= 9; k++) { double t = height(w, q.set(bx, y0 - k, bz)); if (!Double.isNaN(t)) return t; }
        return Double.NaN;
    }
    /** 그 칸의 밟는 면 높이 (빈 칸이면 NaN). 물 · 용암은 그 면 위를 달림 */
    private static double height(ClientWorld w, BlockPos q) {
        BlockState b = w.getBlockState(q);
        if (!b.getFluidState().isEmpty()) return q.getY() + 0.9;
        VoxelShape sh = b.getCollisionShape(w, q);
        return sh.isEmpty() ? Double.NaN : q.getY() + sh.getMax(net.minecraft.util.math.Direction.Axis.Y);
    }

    // ───────── 그림 ─────────
    private static void render(WorldRenderContext ctx) {
        if (ST.isEmpty() || ctx.world() == null || ctx.matrixStack() == null || ctx.consumers() == null) return;
        float dt = ctx.tickCounter().getTickDelta(false);
        Vec3d cam = ctx.camera().getPos();
        MatrixStack ms = ctx.matrixStack();
        for (var en : ST.entrySet()) {
            St s = en.getValue();
            Entity e = ctx.world().getEntityById(en.getKey());
            if (e == null) continue;
            Vec3d at = e.getLerpedPos(dt);
            ms.push();
            ms.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            int light = WorldRenderer.getLightmapCoordinates(ctx.world(), BlockPos.ofFloored(at.x, at.y + 0.5, at.z));
            if (s.mode.equals("ride")) {
                ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-s.yaw));
                ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float) MathHelper.clamp(-(e.getY() - e.prevY) * 28, -22, 22)));   // 오르내리는 쪽으로 기움
                float in = Math.min(1f, (s.age + dt) / 4f);
                box(ms, ctx.consumers(), light, ROCK, -0.8f, -0.42f, -1.3f, 1.6f, 0.4f, 2.6f * in);
                box(ms, ctx.consumers(), light, ROCK2, -0.5f, -0.75f, -0.9f, 1.0f, 0.34f, 1.7f * in);
            } else if (s.mode.equals("rise") || s.mode.equals("settle") && s.age <= 1) {
                double h = at.y - (s.mode.equals("rise") ? s.a : at.y);
                column(ms, ctx.consumers(), light, (int) Math.ceil(h));
            }
            ms.pop();
        }
    }
    /** 지금 자리(윗면 가운데)에서 아래로 h 칸: 3×3 기둥 (블록 무늬가 늘어나지 않게 한 칸씩, 속은 안 그림) */
    private static void column(MatrixStack ms, VertexConsumerProvider vc, int light, int h) {
        for (int y = 1; y <= h; y++) for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
            if (y > 1 && x == 1 && z == 1) continue;
            box(ms, vc, light, (x * 3 + z * 5 + y * 7) % 4 == 0 ? ROCK2 : ROCK, x - 1.5f, -y, z - 1.5f, 1, 1, 1);
        }
    }
    private static void box(MatrixStack ms, VertexConsumerProvider vc, int light, BlockState b, float x, float y, float z, float sx, float sy, float sz) {
        ms.push();
        ms.translate(x, y, z);
        ms.scale(sx, sy, sz);
        MinecraftClient.getInstance().getBlockRenderManager().renderBlockAsEntity(b, ms, vc, light, OverlayTexture.DEFAULT_UV);
        ms.pop();
    }

    static final class PlatformRenderer extends EntityRenderer<StonePlatform> {
        PlatformRenderer(EntityRendererFactory.Context c) { super(c); }
        @Override public Identifier getTexture(StonePlatform e) { return Identifier.ofVanilla("textures/block/polished_andesite.png"); }
        @Override public boolean shouldRender(StonePlatform e, Frustum f, double x, double y, double z) { return true; }
        @Override public void render(StonePlatform e, float yaw, float dt, MatrixStack ms, VertexConsumerProvider vc, int light) {
            ms.push();
            ms.translate(0, 1, 0);
            column(ms, vc, WorldRenderer.getLightmapCoordinates(e.getWorld(), BlockPos.ofFloored(e.getX(), e.getY() + 1.5, e.getZ())), e.columnHeight());
            ms.pop();
        }
    }
}
