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
 *  - 그림: 디딜 자리마다 솟는 기둥(연금술사) · 몸을 밀어 올리는 기둥(승천) — 서버 디스플레이는 몇 틱씩 밀려서 여기서 바로 그림
 */
public final class TravelClient {
    private TravelClient() {}

    private static final class St { String mode; int age; double a, b; Vec3d v = Vec3d.ZERO; Vec3d from, to; double arc; int hop, blocked; boolean wall; Kind k = KINDS[0]; }
    /** 디딤 기둥: 솟아올라(6틱) 잠깐 버티다 가라앉음 */
    private static final class Step { double x, top, z, base; float yaw; int age; }
    /** 엔티티별 마지막 걸음 수 (좌우 번갈아) */
    private static final Map<Integer, Integer> COUNT = new HashMap<>();
    private static final java.util.List<Step> STEPS = new java.util.ArrayList<>();
    private static final Map<Integer, St> ST = new HashMap<>();
    /**
     * 직업별 한 걸음: len 거리 · hop 틱 수 (모션 두 걸음 = hop × 2 와 맞춤) · arc 뜨는 높이 · lift 땅에서 뜬 높이 · up 벽에서 한 번에 오르는 높이 ·
     * reach 그냥 넘는 턱 높이 · drop 한 번에 내려가는 높이 · fly 고개 방향으로 오르내림 (땅에서 이만큼까지)
     */
    private record Kind(double len, int hop, double arc, double lift, double up, double reach, double drop, double fly) {}
    private static final Kind[] KINDS = {
            new Kind(5.0, 6, 0.8, 1.1, 5.5, 5.5, 4, 0),      // 0 연금술사: 기둥
            new Kind(5.0, 6, 0.8, 0.0, 4.0, 1.6, 7, 0),      // 1 뱀파이어: 발을 박으며 달림 (벽은 수직으로)
            new Kind(9.0, 10, 1.7, 0.5, 9.0, 9.0, 9, 0),     // 2 열: 김을 뿜어 한 번씩 튀어 나감
            new Kind(6.6, 8, 0.4, 0.9, 6.0, 6.0, 6, 24),     // 3 바람: 허공의 바람을 디딤
            new Kind(6.4, 7, 0.0, 0.05, 6.0, 1.6, 8, 0),     // 4 빛: 섬광처럼 미끄러짐
            new Kind(9.2, 10, 0.9, 1.6, 9.0, 9.0, 9, 60),    // 5 완전생물: 날갯짓
    };
    private static final double RISE_SPEED = 0.42;
    /** 기둥이 솟는 틱 · 버티는 틱 · 가라앉는 틱 · 벽을 올려다보는 칸 · 땅을 찾는 깊이 */
    private static final int HOP = 6, STAY = 10, SINK = 5, CLIMB = 40, DEEP = 60;
    private static final BlockState ROCK = Blocks.POLISHED_ANDESITE.getDefaultState(), ROCK2 = Blocks.ANDESITE.getDefaultState();
    private static boolean jumpWas, sneakWas, keyWas;

    static void init() {
        EntityRendererRegistry.register(StonePlatform.TYPE, PlatformRenderer::new);
        WorldRenderEvents.AFTER_ENTITIES.register(TravelClient::render);
    }
    static void clear() { ST.clear(); STEPS.clear(); COUNT.clear(); }

    /** "#mv:…" 처리했으면 true */
    static boolean handle(int id, String msg) {
        if (!msg.startsWith("#mv:")) return false;
        String[] kv = msg.substring(4).split(":", 2);
        if (kv[0].equals("off")) { ST.remove(id); return true; }
        if (kv[0].equals("step")) { String[] n = kv[1].split(","); St st = ST.get(id); Entity e = MinecraftClient.getInstance().world == null ? null : MinecraftClient.getInstance().world.getEntityById(id); if (st != null && e != null) step(e, st.k, new Vec3d(Double.parseDouble(n[0]), Double.parseDouble(n[1]), Double.parseDouble(n[2])), Double.parseDouble(n[3]), n[4].equals("1")); return true; }
        St old = ST.get(id), s = new St();
        s.mode = kv[0];
        if (old != null) s.v = old.v;
        if (kv.length > 1) { String[] n = kv[1].split(","); s.a = Double.parseDouble(n[0]); if (n.length > 1) s.b = Double.parseDouble(n[1]); }
        if (s.mode.equals("ride")) s.k = KINDS[MathHelper.clamp((int) s.a, 0, KINDS.length - 1)];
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
        if (c.world == null || c.player == null) { clear(); return; }
        ST.keySet().removeIf(id -> c.world.getEntityById(id) == null);
        COUNT.keySet().retainAll(ST.keySet());
        for (St x : ST.values()) x.age++;
        STEPS.removeIf(x -> ++x.age > HOP + STAY + SINK);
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
        p.fallDistance = 0;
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

    /** 달리기: 한 걸음(hop 틱)마다 다음 디딜 자리를 정하고 거기까지 뛰어 건넘 */
    private static void ride(ClientWorld w, ClientPlayerEntity p, St s, Vec3d look, boolean brake) {
        Kind k = s.k;
        if (s.to == null || s.hop >= k.hop) plan(w, p, s, look, brake);
        s.hop++;
        double u = s.hop / (double) k.hop, dy = s.to.y - s.from.y;
        if (k == KINDS[4]) u = 1 - Math.pow(1 - Math.min(1, u / 0.72), 2.2);                    // 빛: 순식간에 나갔다가 잠깐 멈춤
        else if (k == KINDS[2] || k == KINDS[5]) u = 1 - Math.pow(1 - u, 1.5) * (1 - 0.35 * u);   // 뿜는 · 날개 치는 순간이 가장 빠름
        double e = s.wall ? u : dy > 0 ? 1 - (1 - u) * (1 - u) : u * u;
        Vec3d want = new Vec3d(MathHelper.lerp(u, s.from.x, s.to.x), s.from.y + dy * e + s.arc * 4 * u * (1 - u), MathHelper.lerp(u, s.from.z, s.to.z));
        Vec3d v = want.subtract(p.getPos());
        if (v.length() > 3.2) { v = v.normalize().multiply(3.2); if (p.horizontalCollision) s.hop = k.hop; }   // 무언가에 걸림 → 다음 틱에 다시 정함
        s.v = v;
        p.setVelocity(v);
    }
    private static void plan(ClientWorld w, ClientPlayerEntity p, St s, Vec3d look, boolean brake) {
        Kind k = s.k;
        double pitch = Math.toRadians(p.getPitch()), y0 = p.getY(), len = brake ? 1.6 : k.fly > 0 ? k.len * Math.max(0.35, Math.cos(pitch)) : k.len;
        Vec3d o = p.getPos(), side = new Vec3d(-look.z, 0, look.x);
        // 앞으로 두 걸음까지 땅 높이를 봄. 그냥 못 넘을 벽이면 그 앞에서 높이만 올림
        double[] g = new double[(int) Math.ceil(len * 2 / 0.5) + 1];
        double wall = Double.NaN, wallTop = 0;
        boolean closed = false;
        for (int i = 0; i < g.length; i++) {
            g[i] = Double.NaN;
            for (int q = -1; q <= 1; q++) {
                double t = top(w, o.x + look.x * i * 0.5 + side.x * q * 0.35, y0, o.z + look.z * i * 0.5 + side.z * q * 0.35);
                if (!Double.isNaN(t) && (Double.isNaN(g[i]) || t > g[i])) g[i] = t;
            }
            double reach = k == KINDS[0] ? k.reach : k.reach < 2 ? i < 3 ? 0.6 : k.reach : Math.min(k.reach, 0.6 + i * 0.5 * 1.1);   // 가까운 턱일수록 넘기 전에 먼저 솟아야 함
            if (g[i] > y0 + reach) { wall = i * 0.5; wallTop = g[i]; closed = g[i] == Double.POSITIVE_INFINITY; break; }
        }
        boolean climb = !Double.isNaN(wall) && wall <= len + 1.0;
        double gap = k.reach < 2 ? 0.75 : 1.0;
        if (climb) len = Math.max(0, wall - gap);
        // 디딜 높이: 떠서 가는 직업은 다음 걸음 앞의 턱까지 미리 올라 두고, 땅을 딛는 직업은 그 자리 높이로
        double need = Double.NaN;
        for (int i = Math.max(0, (int) ((len - 0.8) / 0.5)); i < g.length; i++) {
            if (!Double.isNaN(wall) && i * 0.5 >= wall || k.reach < 2 && i * 0.5 > len + 0.4) break;
            if (!Double.isNaN(g[i]) && (Double.isNaN(need) || g[i] > need)) need = g[i];
        }
        double tx = o.x + look.x * len, tz = o.z + look.z * len, top;
        if (k.fly > 0) {
            double low = Double.isNaN(need) ? y0 - k.drop : need + k.lift;
            top = Math.max(low, Math.min(y0 - Math.sin(pitch) * k.len, Double.isNaN(need) ? y0 + 0.2 : need + k.fly));
            top = MathHelper.clamp(top, y0 - k.drop, y0 + k.up);
        } else top = Double.isNaN(need) ? y0 - (k == KINDS[0] ? 0.4 : 3) : Math.max(need + k.lift, y0 - k.drop);
        boolean onWall = climb && !closed && len < 0.8;
        if (climb && !closed && (onWall || k.reach >= 2)) top = Math.max(top, Math.min(y0 + k.up, wallTop + Math.max(0.3, k.lift)));
        s.blocked = closed && climb && len < 0.6 ? s.blocked + 1 : 0;
        s.arc = onWall && k.reach < 2 ? 0 : top < y0 - 1 ? k.arc * 0.5 : k.arc;
        double room = room(w, tx, top, tz);
        if (room < 2.9) { if (!Double.isNaN(need)) top = Math.max(need + Math.min(0.1, k.lift), Math.min(top, top + room - 2.2)); s.arc = Math.min(s.arc, 0.1); }   // 낮은 천장 밑: 낮게
        if (k.reach < 2 && !onWall && len > 1) for (int i = 1; i * 0.5 < len; i++) {   // 사이에 낀 턱을 넘을 만큼 더 뜀
            if (Double.isNaN(g[i])) continue;
            double u = i * 0.5 / len, dy = top - y0, e = dy > 0 ? 1 - (1 - u) * (1 - u) : u * u;
            s.arc = Math.min(2.5, Math.max(s.arc, (g[i] + 0.15 - y0 - dy * e) / (4 * u * (1 - u))));
        }
        double under = top(w, tx, Math.min(top, y0), tz);
        double base = Double.isNaN(under) || under == Double.POSITIVE_INFINITY ? top - 12 : Math.min(under, top);
        if (k == KINDS[0] && !w.getFluidState(BlockPos.ofFloored(tx, base - 0.5, tz)).isEmpty()) base -= 4;   // 물속에서 솟음
        s.from = o; s.to = new Vec3d(tx, top, tz); s.hop = 0; s.wall = onWall;
        step(p, k, s.to, base, onWall);
        if (net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.canSend(bbc.net.StepPayload.ID)) {
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new bbc.net.StepPayload(tx, top, tz, base, onWall));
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
    private static final float[] STEAM = {0.95f, 0.93f, 0.90f}, HOT = {1f, 0.55f, 0.2f}, WIND = {0.85f, 0.95f, 1f}, LIGHT = {0.72f, 0.9f, 1f}, ICE = {0.7f, 0.9f, 1f}, W1 = {1f, 1f, 1f};

    /** 한 걸음 시작: 직업마다 딛는 자리 · 미는 힘을 그림 (e 의 지금 자리 → to) */
    private static void step(Entity e, Kind k, Vec3d to, double base, boolean wall) {
        ClientWorld w = MinecraftClient.getInstance().world;
        if (w == null) return;
        int kind = java.util.Arrays.asList(KINDS).indexOf(k), n = COUNT.merge(e.getId(), 1, Integer::sum), m = n % 2 == 0 ? 1 : -1;
        Vec3d from = e.getPos(), d = to.subtract(from);
        Vec3d fw = new Vec3d(d.x, 0, d.z).lengthSquared() > 0.05 ? new Vec3d(d.x, 0, d.z).normalize() : Vec3d.fromPolar(0, e.getYaw());
        Vec3d side = new Vec3d(-fw.z, 0, fw.x);
        double groundY = from.y - base;   // 대략 뜬 높이 (땅 이펙트를 낼지)
        switch (kind) {
            case 0 -> pillarStep(w, to.x, to.y, to.z, base);
            case 1 -> {   // 박은 발 자리가 부서짐 · 물은 얼어붙음
                Vec3d at = wall ? from.add(fw.multiply(0.7)).add(side.multiply(0.25 * m)).add(0, 0.9, 0) : from;
                BlockPos q = wall ? BlockPos.ofFloored(from.add(fw.multiply(1.0)).add(0, 0.6, 0)) : BlockPos.ofFloored(from.x, from.y - 0.3, from.z);
                BlockState b = w.getBlockState(q);
                if (!b.getFluidState().isEmpty()) {
                    b = Blocks.ICE.getDefaultState();
                    UltimateFx.add(new FxShapes.GroundWave(from, 0.2, 1.8, 8, ICE));
                    sound(w, from, net.minecraft.sound.SoundEvents.BLOCK_GLASS_PLACE, 0.8f, 1.4f);
                }
                if (!b.isAir()) {
                    for (int i = 0; i < 18; i++) w.addParticle(new net.minecraft.particle.BlockStateParticleEffect(net.minecraft.particle.ParticleTypes.BLOCK, b), at.x + r(w, 0.5), at.y + 0.1, at.z + r(w, 0.5), r(w, 0.3) - fw.x * 0.15, wall ? r(w, 0.2) : 0.28, r(w, 0.3) - fw.z * 0.15);
                    sound(w, from, b.getSoundGroup().getBreakSound(), 0.7f, 0.7f);
                }
                if (wall) UltimateFx.add(new FxShapes.Ring3(at, fw, 0.15, 0.9, 0.1, 6, W1));
                trail(w, e, to, 0.30, 7, new float[]{0.45f, 0.05f, 0.08f}, 1.0);
            }
            case 2 -> {   // 등에서 뿜은 김 줄기 셋 + 땅 충격
                Vec3d back = from.subtract(fw.multiply(0.35)).add(0, 1.25, 0), out = wall || d.y > 3 ? new Vec3d(-fw.x * 0.35, -1, -fw.z * 0.35).normalize() : fw.multiply(-1).add(0, -0.45, 0).normalize();
                for (int i = -1; i <= 1; i++) {
                    Vec3d v = out.add(side.multiply(i * 0.4)).normalize();
                    UltimateFx.add(new FxShapes.Beam(back, back.add(v.multiply(3.4 - Math.abs(i) * 0.8)), 0.34, 5, i == 0 ? HOT : STEAM));
                    for (int q = 1; q <= 3; q++) UltimateFx.add(new FxShapes.Puff(back.add(v.multiply(q * 1.0)), 0.55 + q * 0.22, 10 + q * 3, STEAM, w.random.nextInt(99999)));
                }
                UltimateFx.add(new FxShapes.Ring3(back.add(out.multiply(0.4)), out, 0.2, 1.7, 0.22, 7, W1));
                if (groundY < 3) UltimateFx.add(new FxShapes.GroundWave(new Vec3d(from.x, Math.min(from.y, base + 0.05), from.z), 0.3, 2.6, 8, STEAM));
                for (int i = 0; i < 10; i++) w.addParticle(net.minecraft.particle.ParticleTypes.FLAME, back.x + r(w, 0.3), back.y + r(w, 0.3), back.z + r(w, 0.3), out.x * 0.25 + r(w, 0.1), out.y * 0.25 + r(w, 0.1), out.z * 0.25 + r(w, 0.1));
                sound(w, from, net.minecraft.sound.SoundEvents.BLOCK_FIRE_EXTINGUISH, 0.9f, 0.55f);
                sound(w, from, net.minecraft.sound.SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 0.25f, 1.7f);
            }
            case 3 -> {   // 디딜 자리에 바람 원반이 감기고, 몸 뒤로 나선이 흐름
                Vec3d disc = to.add(0, -0.05, 0);
                for (int i = 0; i < 3; i++) UltimateFx.add(new FxShapes.Ring3(disc.subtract(0, i * 0.16, 0), new Vec3d(side.x * 0.15 * m, 1, side.z * 0.15 * m), 0.25, 1.35 - i * 0.3, 0.16, 11, WIND));
                UltimateFx.add(new FxShapes.Helix(disc.subtract(0, 0.9, 0), new Vec3d(0, 1, 0), 1.0, 0.75, 2.5, n, 11, W1, 0.07));
                Vec3d c = from.add(0, 0.9, 0), l = to.add(0, 0.9, 0).subtract(c);
                UltimateFx.add(new FxShapes.Helix(c, l, l.length(), 0.75, 1.6, n * 1.7, 12, WIND, 0.10));
                sound(w, from, net.minecraft.sound.SoundEvents.ENTITY_BREEZE_JUMP, 0.45f, 1.2f);
            }
            case 4 -> {   // 지나간 자리에 빛의 선 · 멈춘 자리에 반짝임 · 발밑에 그어진 금
                Vec3d a = from.add(side.multiply(0.35 * m)).add(0, 1.15, 0), b = to.add(side.multiply(-0.2 * m)).add(0, 1.0, 0);
                UltimateFx.add(new FxShapes.Path(java.util.List.of(a, b), 0.05, 8, LIGHT, true));
                UltimateFx.add(new FxShapes.Beam(from.add(0, 0.9, 0), to.add(0, 0.9, 0), 0.5, 5, LIGHT));
                UltimateFx.add(new FxShapes.Glint(b.add(fw.multiply(0.5)), 0.8, W1, w.random.nextInt(99999)));
                if (wall) UltimateFx.add(new FxShapes.Path(java.util.List.of(from.add(fw.multiply(0.72)).add(side.multiply(0.8 * m)).add(0, 0.6, 0), to.add(fw.multiply(0.72)).add(side.multiply(-0.8 * m)).add(0, 0.4, 0)), 0.09, 16, W1, true));   // 칼날로 벽을 그으며 오름
                else if (groundY < 1.2) UltimateFx.add(new FxShapes.Path(java.util.List.of(new Vec3d(from.x, base + 0.05, from.z), new Vec3d(to.x, Math.max(base, to.y) + 0.05, to.z)), 0.06, 14, LIGHT, true));
                sound(w, from, net.minecraft.sound.SoundEvents.ITEM_TRIDENT_THROW.value(), 0.5f, 1.8f);
            }
            default -> {   // 날갯짓: 아래로 밀린 공기 + 깃털
                Vec3d c = from.add(0, 0.6, 0);
                UltimateFx.add(new FxShapes.Ring3(c, d.lengthSquared() < 0.01 ? new Vec3d(0, 1, 0) : d.normalize(), 0.5, 2.8, 0.28, 9, W1));
                for (int q = -1; q <= 1; q += 2) trailAt(e.getPos().add(side.multiply(1.5 * q)).add(0, 0.9, 0), to.add(side.multiply(1.5 * q)).add(0, 0.9, 0), 0.05, 10, W1);
                for (int i = 0; i < 6; i++) w.addParticle(new net.minecraft.particle.ItemStackParticleEffect(net.minecraft.particle.ParticleTypes.ITEM, new net.minecraft.item.ItemStack(net.minecraft.item.Items.FEATHER)), c.x + r(w, 2.4), c.y + r(w, 0.6), c.z + r(w, 2.4), r(w, 0.1), -0.05, r(w, 0.1));
                if (groundY < 4) UltimateFx.add(new FxShapes.GroundWave(new Vec3d(from.x, Math.min(from.y, base) + 0.05, from.z), 0.5, 3.4, 10, W1));
                sound(w, from, net.minecraft.sound.SoundEvents.ENTITY_ENDER_DRAGON_FLAP, 0.7f, 1.1f);
            }
        }
    }
    private static double r(ClientWorld w, double a) { return (w.random.nextDouble() - 0.5) * 2 * a; }
    private static void sound(ClientWorld w, Vec3d c, net.minecraft.sound.SoundEvent s, float vol, float pitch) { w.playSound(c.x, c.y, c.z, s, net.minecraft.sound.SoundCategory.PLAYERS, vol, pitch * (0.94f + w.random.nextFloat() * 0.12f), false); }
    private static void trail(ClientWorld w, Entity e, Vec3d to, double off, int life, float[] col, double h) {
        Vec3d side = Vec3d.fromPolar(0, e.getYaw() + 90);
        for (int q = -1; q <= 1; q += 2) trailAt(e.getPos().add(side.multiply(off * q)).add(0, h, 0), to.add(side.multiply(off * q)).add(0, h, 0), 0.05, life, col);
    }
    private static void trailAt(Vec3d a, Vec3d b, double width, int life, float[] col) { UltimateFx.add(new FxShapes.Path(java.util.List.of(a, a.lerp(b, 0.5), b), width, life, col, false)); }

    /** 기둥 하나가 솟기 시작 (흙이 튀고 돌 갈리는 소리) */
    private static void pillarStep(ClientWorld w, double x, double top, double z, double base) {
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
