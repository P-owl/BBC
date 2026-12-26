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
 *  - 그림: 디딜 자리마다 솟는 기둥(기둥 질주) · 몸을 밀어 올리는 기둥(승천) — 서버 디스플레이는 몇 틱씩 밀려서 여기서 바로 그림
 */
public final class TravelClient {
    private TravelClient() {}

    private static final class St { String mode; int age; double a, b; Vec3d v = Vec3d.ZERO; Vec3d from, to; double arc; int hop, blocked, trail; }
    /** 디딤 기둥: 솟아올라(6틱) 잠깐 버티다 가라앉음 */
    private static final class Step { double x, top, z, base; float yaw; int age; }
    private static final java.util.List<Step> STEPS = new java.util.ArrayList<>();
    private static final Map<Integer, St> ST = new HashMap<>();
    private static final double STEP_LEN = 5.0, RISE_SPEED = 0.42;
    /** 한 걸음 틱 수 (모션 mv_al_ride 두 걸음 = 12틱과 맞춤) · 기둥이 버티는 틱 · 벽을 올려다보는 칸 · 땅을 찾는 깊이 */
    private static final int HOP = 6, STAY = 10, SINK = 5, CLIMB = 26, DEEP = 40;
    private static final double UP = 5.5;
    private static final BlockState ROCK = Blocks.POLISHED_ANDESITE.getDefaultState(), ROCK2 = Blocks.ANDESITE.getDefaultState();
    private static boolean jumpWas, sneakWas, keyWas;

    static void init() {
        EntityRendererRegistry.register(StonePlatform.TYPE, PlatformRenderer::new);
        WorldRenderEvents.AFTER_ENTITIES.register(TravelClient::render);
    }
    static void clear() { ST.clear(); STEPS.clear(); }

    /** "#mv:…" 처리했으면 true */
    static boolean handle(int id, String msg) {
        if (!msg.startsWith("#mv:")) return false;
        String[] kv = msg.substring(4).split(":", 2);
        if (kv[0].equals("off")) {
            St was = ST.remove(id);
            ClientPlayerEntity me = MinecraftClient.getInstance().player;
            if (was != null && was.mode.equals("run") && me != null && me.getId() == id) me.setVelocity(me.getVelocity().multiply(0.35, 1, 0.35));   // 달리던 빠르기로 미끄러지지 않게
            return true;
        }
        if (kv[0].equals("step")) { String[] n = kv[1].split(","); step(Double.parseDouble(n[0]), Double.parseDouble(n[1]), Double.parseDouble(n[2]), Double.parseDouble(n[3])); return true; }
        St old = ST.get(id), s = new St();
        s.mode = kv[0];
        if (old != null) s.v = old.v;
        if (kv.length > 1) { String[] n = kv[1].split(","); s.a = Double.parseDouble(n[0]); if (n.length > 1) s.b = Double.parseDouble(n[1]); if (n.length > 2) s.trail = Integer.parseInt(n[2]); }
        ST.put(id, s);
        if (s.trail == 1) UltimateFx.add(new KotoneFx.Staff(id));
        return true;
    }

    private static St mine() {
        ClientPlayerEntity p = MinecraftClient.getInstance().player;
        return p == null ? null : ST.get(p.getId());
    }
    /** 그 엔티티가 달리는(대시) 중인가 — 뒤따르는 이펙트용 */
    static boolean running(int id) { St s = ST.get(id); return s != null && s.mode.equals("run"); }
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
        if (c.world == null || c.player == null) { clear(); return; }
        ST.keySet().removeIf(id -> c.world.getEntityById(id) == null);
        for (St x : ST.values()) x.age++;
        STEPS.removeIf(x -> ++x.age > HOP + STAY + SINK);
        ClientPlayerEntity p = c.player;
        St s = ST.get(p.getId());
        if (s == null) return;
        Vec3d look = Vec3d.fromPolar(0, p.getYaw());
        switch (s.mode) {
            case "wait" -> { Vec3d v = p.getVelocity(); p.setVelocity(v.x * 0.4, v.y, v.z * 0.4); s.v = Vec3d.ZERO; }
            case "ride" -> ride(c.world, p, s, look, c.options.backKey.isPressed());
            case "run" -> run(c.world, p, s, look, c.options.backKey.isPressed(), c.currentScreen == null && c.options.jumpKey.isPressed());
            case "leap" -> leap(p, s, look);
            case "rise" -> { s.v = new Vec3d(0, Math.min(RISE_SPEED * Math.min(1, s.age / 4.0), Math.max(0, s.b - p.getY())), 0); p.setVelocity(s.v); }
            case "settle" -> { double dy = s.a + 0.01 - p.getY(); p.setVelocity(0, dy > 0 ? Math.min(0.42, dy) : -0.05, 0); s.v = Vec3d.ZERO; }
            default -> {}
        }
        p.fallDistance = 0;
    }
    /**
     * 달리기 · 대시: a 빠르기(칸/틱), b 앞이 막히면 뛰어넘는 높이. a 가 1.2 를 넘으면 순간 대시 — 공중에서도 떨어지지 않고 곧게.
     * 한 칸 턱은 서버가 준 걸음 높이로 그냥 넘음
     */
    private static void run(ClientWorld w, ClientPlayerEntity p, St s, Vec3d look, boolean brake, boolean jump) {
        boolean dash = s.a > 1.2, ground = p.isOnGround();
        double sp = dash ? s.a : brake ? 0.22 : s.a * Math.min(1, 0.45 + s.age / 8.0);
        Vec3d h = new Vec3d(s.v.x, 0, s.v.z), t = look.multiply(sp);
        h = s.age <= 1 ? t : h.lerp(t, dash ? 0.12 : 0.35);
        double vy = dash ? (ground ? -0.08 : 0) : ground ? -0.08 : p.verticalCollision && s.v.y > 0 ? 0 : Math.max(-1.6, s.v.y - 0.085);
        if (ground && !dash) {
            double y0 = p.getY();
            for (double d = 0.5; d <= 7; d += 0.5) {   // 앞이 막혔나
                double g = top(w, p.getX() + look.x * d, y0 + 0.01, p.getZ() + look.z * d);
                if (Double.isNaN(g) || g <= y0 + 1.15) continue;
                double up = g - y0, v0 = Math.sqrt(2 * 0.085 * (up + 1.2));
                if (up <= s.b && d <= MathHelper.clamp(s.a * v0 / 0.085 * 0.7, 1.5, 6.5)) vy = v0;
                break;
            }
            if (vy < 0 && jump) vy = 0.62;
            s.blocked = p.horizontalCollision && vy < 0 ? s.blocked + 1 : 0;
            if (s.blocked == 12 && net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.canSend(KeyPayload.ID))
                net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new KeyPayload(KeyPayload.MOVE_BASE + 4));   // 못 넘는 벽: 멈춤
        }
        s.v = new Vec3d(h.x, vy, h.z);
        p.setVelocity(s.v);
        p.setSprinting(true);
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

    /** 기둥 질주: 한 걸음(HOP 틱)마다 다음 디딜 자리를 정해 기둥을 솟게 하고, 그 윗면까지 뛰어 건넘 */
    private static void ride(ClientWorld w, ClientPlayerEntity p, St s, Vec3d look, boolean brake) {
        if (s.to == null || s.hop >= HOP) plan(w, p, s, look, brake);
        s.hop++;
        double u = s.hop / (double) HOP, dy = s.to.y - s.from.y, e = dy > 0 ? 1 - (1 - u) * (1 - u) : u * u;
        Vec3d want = new Vec3d(MathHelper.lerp(u, s.from.x, s.to.x), s.from.y + dy * e + s.arc * 4 * u * (1 - u), MathHelper.lerp(u, s.from.z, s.to.z));
        Vec3d v = want.subtract(p.getPos());
        if (v.length() > 2.2) { v = v.normalize().multiply(2.2); if (p.horizontalCollision) s.hop = HOP; }   // 무언가에 걸림 → 다음 틱에 다시 정함
        s.v = v;
        p.setVelocity(v);
    }
    private static void plan(ClientWorld w, ClientPlayerEntity p, St s, Vec3d look, boolean brake) {
        double y0 = p.getY(), len = brake ? 1.6 : STEP_LEN;
        Vec3d o = p.getPos(), side = new Vec3d(-look.z, 0, look.x);
        // 앞으로 두 걸음까지 땅 높이를 봄. 한 번에 못 오를 벽이면 그 앞에 멈춰 디디며 높이만 올림
        double[] g = new double[(int) Math.ceil(len * 2 / 0.5) + 1];
        double wall = Double.NaN;
        boolean closed = false;
        for (int i = 0; i < g.length; i++) {
            g[i] = Double.NaN;
            for (int q = -1; q <= 1; q++) {
                double t = top(w, o.x + look.x * i * 0.5 + side.x * q * 0.35, y0, o.z + look.z * i * 0.5 + side.z * q * 0.35);
                if (!Double.isNaN(t) && (Double.isNaN(g[i]) || t > g[i])) g[i] = t;
            }
            if (g[i] > y0 + UP) { wall = i * 0.5; closed = g[i] == Double.POSITIVE_INFINITY; break; }
        }
        boolean climb = !Double.isNaN(wall) && wall <= len + 1.0;
        if (climb) len = Math.max(0, wall - 1.0);
        double need = Double.NaN;
        for (int i = Math.max(0, (int) ((len - 0.8) / 0.5)); i < g.length; i++) {
            if (!Double.isNaN(wall) && i * 0.5 >= wall) break;
            if (!Double.isNaN(g[i]) && (Double.isNaN(need) || g[i] > need)) need = g[i];
        }
        double tx = o.x + look.x * len, tz = o.z + look.z * len;
        double top = Double.isNaN(need) ? y0 - 0.4 : Math.max(need + 1.1, y0 - 4);
        if (climb && !closed) top = Math.max(top, y0 + UP);
        s.blocked = closed && climb && len < 0.6 ? s.blocked + 1 : 0;
        s.arc = top < y0 - 1 ? 0.45 : 0.8;
        double room = room(w, tx, top, tz);
        if (room < 2.9) { if (!Double.isNaN(need)) top = Math.max(need + 0.1, Math.min(top, top + room - 2.2)); s.arc = 0.1; }   // 낮은 천장 밑: 기둥도 뜀도 낮게
        double under = top(w, tx, Math.min(top, y0), tz);
        double base = Double.isNaN(under) || under == Double.POSITIVE_INFINITY ? top - 12 : Math.min(under, top - 0.1);
        if (!w.getFluidState(BlockPos.ofFloored(tx, base - 0.5, tz)).isEmpty()) base -= 4;   // 물속에서 솟음
        s.from = o; s.to = new Vec3d(tx, top, tz); s.hop = 0;
        step(tx, top, tz, base);
        if (net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.canSend(bbc.net.StepPayload.ID)) {
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new bbc.net.StepPayload(tx, top, tz, base));
            if (s.blocked >= 3) net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new KeyPayload(KeyPayload.MOVE_BASE + 4));   // 넘을 수 없는 벽: 멈춤
        }
    }
    /** 그 높이 위로 비어 있는 칸 (4칸까지) */
    private static double room(ClientWorld w, double x, double y, double z) {
        BlockPos.Mutable q = new BlockPos.Mutable();
        for (int k = 0; k <= 4; k++) {
            q.set(MathHelper.floor(x), MathHelper.floor(y + 0.05) + k, MathHelper.floor(z));
            VoxelShape sh = w.getBlockState(q).getCollisionShape(w, q);
            if (!sh.isEmpty() && q.getY() + sh.getMax(net.minecraft.util.math.Direction.Axis.Y) > y + 0.05) return Math.max(0, q.getY() - y);
        }
        return 4;
    }
    /** 기둥 하나가 솟기 시작 (흙이 튀고 돌 갈리는 소리) */
    private static void step(double x, double top, double z, double base) {
        ClientWorld w = MinecraftClient.getInstance().world;
        if (w == null) return;
        Step t = new Step();
        t.x = x; t.top = top; t.z = z; t.base = base; t.yaw = (w.random.nextFloat() - 0.5f) * 40;
        if (STEPS.size() < 200) STEPS.add(t);
        BlockState g = w.getBlockState(BlockPos.ofFloored(x, base - 0.5, z));
        var dirt = new net.minecraft.particle.BlockStateParticleEffect(net.minecraft.particle.ParticleTypes.BLOCK, g.isAir() || !g.getFluidState().isEmpty() ? ROCK : g);
        for (int i = 0; i < 14; i++) w.addParticle(dirt, x + (w.random.nextDouble() - 0.5) * 1.8, base + 0.1, z + (w.random.nextDouble() - 0.5) * 1.8, (w.random.nextDouble() - 0.5) * 0.3, 0.25, (w.random.nextDouble() - 0.5) * 0.3);
        for (int i = 0; i < 4; i++) w.addParticle(net.minecraft.particle.ParticleTypes.ELECTRIC_SPARK, x + (w.random.nextDouble() - 0.5) * 1.6, base + 0.2, z + (w.random.nextDouble() - 0.5) * 1.6, 0, 0.3, 0);
        w.playSound(x, top, z, net.minecraft.sound.SoundEvents.BLOCK_DEEPSLATE_PLACE, net.minecraft.sound.SoundCategory.PLAYERS, 1.1f, 0.55f + w.random.nextFloat() * 0.15f, false);
    }

    /** (x, z) 기둥의 땅 높이: 발 높이에서 막혀 있으면 위로 CLIMB 칸까지 빈 곳을, 비어 있으면 아래로 DEEP 칸까지. 못 오를 벽이면 +∞, 땅이 없으면 NaN */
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
        for (int k = 1; k <= DEEP; k++) { double t = height(w, q.set(bx, y0 - k, bz)); if (!Double.isNaN(t)) return t; }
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
        if (ST.isEmpty() && STEPS.isEmpty() || ctx.world() == null || ctx.matrixStack() == null || ctx.consumers() == null) return;
        float dt = ctx.tickCounter().getTickDelta(false);
        Vec3d cam = ctx.camera().getPos();
        MatrixStack ms = ctx.matrixStack();
        steps(ms, ctx.consumers(), ctx.world(), cam, dt);
        for (var en : ST.entrySet()) {
            St s = en.getValue();
            Entity e = ctx.world().getEntityById(en.getKey());
            if (e == null) continue;
            Vec3d at = e.getLerpedPos(dt);
            ms.push();
            ms.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            int light = WorldRenderer.getLightmapCoordinates(ctx.world(), BlockPos.ofFloored(at.x, at.y + 0.5, at.z));
            if (s.mode.equals("rise") || s.mode.equals("settle") && s.age <= 1) {
                double h = at.y - (s.mode.equals("rise") ? s.a : at.y);
                column(ms, ctx.consumers(), light, (int) Math.ceil(h));
            }
            ms.pop();
        }
    }
    private static void steps(MatrixStack ms, VertexConsumerProvider vc, ClientWorld w, Vec3d cam, float dt) {
        for (Step t : STEPS) {
            double a = t.age + dt, up = Math.min(1, Math.max(0, a / (HOP - 0.5)));
            up = 1 - (1 - up) * (1 - up);
            double down = Math.max(0, (a - HOP - STAY) / SINK), h = t.top - t.base, y = t.base + h * up * (1 - down * down);
            if (y - t.base < 0.03) continue;
            ms.push();
            ms.translate(t.x - cam.x, y - 0.03 - cam.y, t.z - cam.z);
            ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(t.yaw));
            int light = WorldRenderer.getLightmapCoordinates(w, BlockPos.ofFloored(t.x, t.top + 0.5, t.z));
            box(ms, vc, light, ROCK2, -0.85f, -0.35f, -0.85f, 1.7f, 0.35f, 1.7f);   // 디디는 머리판
            for (int k = 0; k < Math.ceil(y - t.base); k++) box(ms, vc, light, ROCK, -0.7f, -1.35f - k, -0.7f, 1.4f, 1, 1.4f);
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
