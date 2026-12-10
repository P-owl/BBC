package bbc.client;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.Random;

import static bbc.client.FxShapes.billboard;
import static bbc.client.FxShapes.disc;
import static bbc.client.UltimateFx.*;

/**
 * 신부 · 체술 대행자 · 타락 이펙트. 참고한 2D 도트 격투의 이펙트를 '원리'로 옮겨 마크 3D 공간에 맞게 새로 만든 것:
 *  · 2D 의 '하얀 충격 구 + 사방 줄' 타격 → 카메라를 보는 반투명 구(테두리 밝음) + 빛줄기 8개 + 붉은 심 (palm)
 *  · 날아가는 흑건(도트 몇 칸짜리 선) → 실제로 날아가는 흰 칼날 띠 + 보랏빛 끝 + 옅은 꼬리 (keys)
 *  · 메치기 때 튀는 바위 덩이 → 포물선으로 튀었다 땅에 누워 있다 가라앉는 돌 상자 (rocks) · 붉은 불기둥 (plume)
 *  · 타락: 검은 진흙 구 (orb, 움직이며 굴러감) · 몸을 감싸는 소용돌이 돔 (vortex) · 붉은 엑스 낙인 (xmark) ·
 *    하늘의 검은 해에서 쏟아지는 붉은 기둥 (pillar) · 땅에서 솟는 검은 가시 (spikes) · 화면을 붉게/어둡게 (tint, 그 안에 있는 사람만) ·
 *    몸에 들러붙은 자홍빛 진흙 불꽃 (wisp, 몸을 따라다님) · 화면 위 컷인 띠 (cutin, HUD)
 */
public final class PriestFx {
    private PriestFx() {}

    static Fx make(String k, String[] a) {
        return switch (k) {
            case "palm" -> new Palm(v(a, 0), d(a, 3), i(a, 4), col(a, 5));
            case "keys" -> new Keys(v(a, 0), v(a, 3), i(a, 6), d(a, 7), d(a, 8), i(a, 9), false, a.length > 10 ? i(a, 10) : -1);
            case "bkeys" -> new Keys(v(a, 0), v(a, 3), i(a, 6), d(a, 7), d(a, 8), i(a, 9), true, a.length > 10 ? i(a, 10) : -1);
            case "tendril" -> new Tendril(v(a, 0), v(a, 3), d(a, 6), i(a, 7), i(a, 8));
            case "pool" -> new Pool(v(a, 0), d(a, 3), i(a, 4), i(a, 5));
            case "rocks" -> new Rocks(v(a, 0), i(a, 3), d(a, 4), i(a, 5), i(a, 6), a.length > 7 ? d(a, 7) : Double.NaN);
            case "plume" -> new Plume(v(a, 0), d(a, 3), d(a, 4), i(a, 5), col(a, 6), i(a, 7));
            case "orb" -> new Orb(v(a, 0), v(a, 3), d(a, 6), i(a, 7), col(a, 8), i(a, 9));
            case "vortex" -> new Vortex(i(a, 0), d(a, 1), i(a, 2));
            case "xmark" -> new XMark(v(a, 0), d(a, 3), i(a, 4));
            case "pillar" -> new Pillar(v(a, 0), d(a, 3), d(a, 4), i(a, 5));
            case "spikes" -> new Spikes(v(a, 0), d(a, 3), i(a, 4), i(a, 5), i(a, 6));
            case "tint" -> new Tint(v(a, 0), d(a, 3), i(a, 4), col(a, 5), d(a, 6));
            case "wisp" -> new Wisp(i(a, 0), i(a, 1));
            case "blacksun" -> new BlackSun(v(a, 0), d(a, 3), i(a, 4));
            case "cutin" -> { cutin(i(a, 0), i(a, 1), col(a, 2)); yield null; }
            default -> PriestFx2.make(k, a);
        };
    }
    private static double d(String[] a, int k) { return Double.parseDouble(a[k]); }
    private static int i(String[] a, int k) { return Integer.parseInt(a[k]); }
    private static Vec3d v(String[] a, int k) { return new Vec3d(d(a, k), d(a, k + 1), d(a, k + 2)); }
    private static float[] col(String[] a, int k) { int c = Integer.parseInt(a[k]); return new float[]{((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f}; }
    static final float[] W = {1f, 1f, 1f}, DARK = {0.05f, 0.01f, 0.03f}, CRIMSON = {0.95f, 0.08f, 0.12f}, MAGENTA = {1f, 0.25f, 0.6f}, STONE = {0.48f, 0.45f, 0.42f};

    static float fade(float t, float in, float ttl, float out) { return (float) Math.max(0, Math.min(Math.min(1, t / Math.max(0.01, in)), (ttl - t) / out)); }

    // ───────── 장타 충격 구 ─────────
    static final class Palm extends Fx {
        final Vec3d c; final double size; final float[] col; final double[] ang;
        Palm(Vec3d c, double size, int life, float[] col) {
            super(Math.max(5, life)); this.c = c; this.size = size; this.col = col;
            Random r = new Random(Double.doubleToLongBits(c.x * 7 + c.z));
            ang = new double[9];
            for (int q = 0; q < ang.length; q++) ang[q] = q * Math.PI * 2 / ang.length + r.nextDouble() * 0.5;
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, x = Math.min(1f, t / 3f), k = fade(t, 0.5f, ttl, ttl * 0.6f);
            double r = size * (0.45 + 0.75 * (1 - (1 - x) * (1 - x)));
            cring(vc, m, c, r, r * 0.25, W, 0.75f * k, 0.22f * k);
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 0.5f, ttl, ttl * 0.7f);
            Vec3d[] b = billboard(c);
            double len = size * (0.7 + 0.9 * Math.min(1, t / 2.5));
            for (double a : ang) {
                Vec3d d = b[0].multiply(Math.cos(a)).add(b[1].multiply(Math.sin(a)));
                ribbon(vc, m, c.add(d.multiply(size * 0.15)), c.add(d.multiply(len)), (float) (size * 0.06), 1f, 1f, 1f, 0.9f * k);
            }
            disc(vc, m, c, size * 0.3, col, 0.9f * k, 0f);
            disc(vc, m, c, size * 0.14, W, k, 0.5f);
        }
    }

    // ───────── 날아가는 흑건 (3D 모델 BlackKeyModel) ─────────
    // 날아가며 축으로 조금 돌고, 끝에 닿으면 꽂힌 채 부르르 떨다 사라짐. 맞은 대상이 있으면(id) 그 몸에 붙어 따라감. 타락(bkeys)도 같은 흑건 — 박혀 있는 시간만 김 (진흙으로 터질 때까지)
    static final class Keys extends Fx {
        final Vec3d o; final Vec3d[] dirs; final double range; final boolean dark; final int fly, target;
        Vec3d stickOff; float roll0;
        Keys(Vec3d o, Vec3d dir, int n, double spread, double range, int life, boolean dark, int target) {
            super(Math.max(3, life) + (dark ? 22 : 12)); this.o = o; this.range = range; this.dark = dark; this.target = target;
            fly = Math.max(2, life);
            dirs = new Vec3d[n];
            Vec3d d = dir.normalize();
            for (int q = 0; q < n; q++) {
                double a = (q - (n - 1) / 2.0) * spread, cs = Math.cos(a), sn = Math.sin(a);
                dirs[q] = new Vec3d(d.x * cs - d.z * sn, d.y, d.x * sn + d.z * cs).normalize();
            }
            roll0 = (float) (o.x * 13 + o.z * 7) % 6.28f;
        }
        float prog() { return Math.min(1f, (age + delta) / fly); }
        Vec3d head(Vec3d d, ClientWorld w) {
            Vec3d end = o.add(d.multiply(range));
            if (prog() < 1f) return o.add(d.multiply(range * prog()));
            if (target >= 0) {
                Entity e = w.getEntityById(target);
                if (e != null) {
                    if (stickOff == null) stickOff = end.subtract(e.getLerpedPos(delta)).add(d.multiply(0.35));
                    return e.getLerpedPos(delta).add(stickOff);
                }
            }
            return end.add(d.multiply(0.3));   // 조금 박힘
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            if (prog() >= 1f) return;
            for (Vec3d d : dirs) {   // 지나간 자리의 옅은 빛줄기
                Vec3d h = head(d, w);
                double tl = Math.min(2.5, h.distanceTo(o));
                ribbon(vc, m, h.subtract(d.multiply(tl)), h.subtract(d.multiply(0.6)), 0.05f, 0.9f, 0.92f, 1f, 0.3f);
            }
        }
        @Override void model(MatrixStack ms, VertexConsumerProvider vcp, ClientWorld w) {
            if (age >= ttl - 1) return;
            VertexConsumer vc = BlackKeyModel.buffer(vcp);
            float t = age + delta;
            for (Vec3d d : dirs) {
                Vec3d h = head(d, w);
                ms.push();
                ms.translate(h.x, h.y, h.z);
                Quaternionf q = new Quaternionf().rotationTo(0, -1, 0, (float) d.x, (float) d.y, (float) d.z);
                float stuck = t - fly;
                if (stuck > 0 && stuck < 6) {   // 꽂힌 뒤 떨림
                    float wob = (float) Math.sin(stuck * 3.2) * 0.12f * (1 - stuck / 6f);
                    q.mul(new Quaternionf().rotationX(wob));
                }
                q.mul(new Quaternionf().rotationY(roll0 + (stuck < 0 ? t * 0.35f : fly * 0.35f)));
                ms.multiply(q);
                float sc = 0.72f * (age > ttl - 4 ? Math.max(0.05f, (ttl - t) / 4f) : 1f);
                ms.scale(sc, sc, sc);
                ms.translate(0, BlackKeyModel.TIP / 16f, 0);   // 칼끝을 머리 자리에
                BlackKeyModel.render(ms, vc, BlackKeyRender.lit(light(w, h)));
                ms.pop();
            }
        }
    }

    // ───────── 메치기 바위 ─────────
    static final class Rocks extends Fx {
        final double[][] r; final double ground;
        /** groundY 를 주면 공중(c)에서 터진 조각이 그 높이까지 떨어짐 */
        Rocks(Vec3d c, int n, double power, int life, int seed, double groundY) {
            super(Math.max(20, life)); ground = Double.isNaN(groundY) ? c.y : groundY;
            Random rnd = new Random(seed);
            r = new double[n][];
            for (int q = 0; q < n; q++) {
                double a = rnd.nextDouble() * Math.PI * 2, sp = (0.12 + rnd.nextDouble() * 0.22) * power;
                r[q] = new double[]{c.x + Math.cos(a) * 0.4, c.y + 0.2, c.z + Math.sin(a) * 0.4, Math.cos(a) * sp, (0.35 + rnd.nextDouble() * 0.35) * power, Math.sin(a) * sp,
                        0.18 + rnd.nextDouble() * 0.3, rnd.nextDouble() * 6, 0.6 + rnd.nextDouble() * 0.3};
            }
        }
        Vec3d pos(double[] q, float t) {
            double y = q[1] + q[4] * t - 0.045 * t * t;
            double tt = t;
            if (y < ground) {   // 떨어진 뒤엔 그 자리
                double land = (q[4] + Math.sqrt(q[4] * q[4] + 4 * 0.045 * (q[1] - ground))) / (2 * 0.045);
                tt = land; y = ground;
            }
            return new Vec3d(q[0] + q[3] * tt, y + q[6] * 0.5, q[2] + q[5] * tt);
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = Math.max(0, Math.min(1, (ttl - t) / 10f));
            for (double[] q : r) {
                Vec3d p = pos(q, t).subtract(0, (1 - k) * q[6], 0);
                double s = q[6] * 0.5, rot = q[7] + t * 0.15 * (p.y > ground + q[6] * 0.5 + 0.01 ? 1 : 0);
                cube(vc, m, p, s, rot, q[8]);
            }
        }
        static void cube(VertexConsumer vc, Matrix4f m, Vec3d c, double s, double rot, double sh) {
            double cs = Math.cos(rot), sn = Math.sin(rot);
            Vec3d ax = new Vec3d(cs * s, 0, sn * s), az = new Vec3d(-sn * s, 0, cs * s), ay = new Vec3d(0, s * 0.85, 0);
            Vec3d[] p = new Vec3d[8];
            for (int q = 0; q < 8; q++) p[q] = c.add(ax.multiply((q & 1) == 0 ? -1 : 1)).add(ay.multiply((q & 2) == 0 ? -1 : 1)).add(az.multiply((q & 4) == 0 ? -1 : 1));
            int[][] f = {{2, 3, 7, 6}, {0, 1, 5, 4}, {0, 2, 6, 4}, {1, 3, 7, 5}, {0, 1, 3, 2}, {4, 5, 7, 6}};
            float[] lt = {1f, 0.45f, 0.7f, 0.8f, 0.62f, 0.75f};
            for (int q = 0; q < 6; q++) {
                float l = (float) (lt[q] * sh);
                quad(vc, m, p[f[q][0]], p[f[q][1]], p[f[q][2]], p[f[q][3]], STONE[0] * l, STONE[1] * l, STONE[2] * l, 1, 1, 1, 1);
            }
        }
    }

    // ───────── 불기둥 · 진흙 기둥 (붉은색 → 검은 연기) ─────────
    static final class Plume extends Fx {
        final Vec3d c; final double h, wd; final float[] col; final double[] ph;
        Plume(Vec3d c, double h, double wd, int life, float[] col, int seed) {
            super(Math.max(8, life)); this.c = c; this.h = h; this.wd = wd; this.col = col;
            Random r = new Random(seed); ph = new double[10];
            for (int q = 0; q < ph.length; q++) ph[q] = r.nextDouble();
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, x = t / ttl;
            for (int q = 0; q < ph.length; q++) {
                double f = q / (double) ph.length, y = h * Math.min(1, x * 2.2) * f;
                float k = (float) Math.max(0, 1 - x * (1.1 + f * 0.4));
                double sz = wd * (0.55 + 0.6 * f) * (0.7 + 0.5 * x);
                Vec3d p = c.add((ph[q] - 0.5) * wd * 0.6, y, (ph[(q + 3) % ph.length] - 0.5) * wd * 0.6);
                float[] cc = f < 0.5 ? col : DARK;
                disc(vc, m, p, sz, cc, 0.8f * k, 0.05f);
            }
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = Math.max(0, 1 - t / (ttl * 0.6f));
            disc(vc, m, c.add(0, 0.3, 0), wd * 1.1, col, 0.8f * k, 0f);
            disc(vc, m, c.add(0, 0.3, 0), wd * 0.5, new float[]{1f, 0.8f, 0.5f}, 0.9f * k, 0f);
        }
    }

    // ───────── 검은 진흙 구 (c0 → c1 로 굴러감) ─────────
    static final class Orb extends Fx {
        final Vec3d c0, c1; final double rad; final float[] rim; final int follow;
        Orb(Vec3d c0, Vec3d c1, double rad, int life, float[] rim, int follow) { super(Math.max(4, life)); this.c0 = c0; this.c1 = c1; this.rad = rad; this.rim = rim; this.follow = follow; }
        Vec3d at(ClientWorld w) {
            if (follow > 0) { Entity e = w.getEntityById(follow); if (e != null) return e.getLerpedPos(delta).add(0, e.getHeight() * 0.5, 0); }
            float x = Math.min(1, (age + delta) / ttl);
            return c0.lerp(c1, x);
        }
        float k() { float t = age + delta; return fade(t, 3, ttl, 4); }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float k = k(); double r = rad * (0.5 + 0.5 * k);
            Vec3d c = at(w);
            disc(vc, m, c, r, DARK, 0.88f * k, 0.75f);
            cring(vc, m, c, r * 1.02, r * 0.12, DARK, 0.6f * k, 0f);
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = k(); double r = rad * (0.5 + 0.5 * k);
            Vec3d c = at(w);
            cring(vc, m, c, r * 0.95, r * 0.14, rim, 0.85f * k, 0.05f * k);
            for (int q = 0; q < 3; q++) carc(vc, m, c, r * (0.55 + q * 0.13), r * 0.05, t * 0.35 + q * 2.1, t * 0.35 + q * 2.1 + 1.8, rim, 0.6f * k);
        }
    }

    // ───────── 몸을 감싸는 소용돌이 돔 (몸을 따라다님) ─────────
    static final class Vortex extends Fx {
        final int id; final double rad;
        Vortex(int id, double rad, int life) { super(Math.max(6, life)); this.id = id; this.rad = rad; }
        Vec3d c(ClientWorld w) { Entity e = w.getEntityById(id); return e == null ? null : e.getLerpedPos(delta).add(0, 1.0, 0); }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            Vec3d c = c(w); if (c == null) return;
            float t = age + delta, k = fade(t, 5, ttl, 6);
            disc(vc, m, c, rad * k, DARK, 0.42f * k, 0.9f);
            for (int q = 0; q < 4; q++) carc(vc, m, c, rad * (1.05 + q * 0.07), rad * 0.04, -t * 0.22 + q * 1.6, -t * 0.22 + q * 1.6 + 1.2, DARK, 0.75f * k);
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            Vec3d c = c(w); if (c == null) return;
            float t = age + delta, k = fade(t, 5, ttl, 6);
            cring(vc, m, c, rad * 0.62 * k, rad * 0.12, CRIMSON, 0.8f * k, 0.12f * k);
            for (int q = 0; q < 5; q++) carc(vc, m, c, rad * (0.7 + q * 0.06), rad * 0.07, t * 0.3 + q * 1.26, t * 0.3 + q * 1.26 + 1.4, q % 2 == 0 ? CRIMSON : MAGENTA, 0.75f * k);
        }
    }

    // ───────── 붉은 엑스 낙인 ─────────
    static final class XMark extends Fx {
        final Vec3d c; final double size;
        XMark(Vec3d c, double size, int life) { super(Math.max(6, life)); this.c = c; this.size = size; }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 1, ttl, 4);
            Vec3d[] b = billboard(c);
            for (int q = 0; q < 2; q++) {
                double g = Math.min(1, Math.max(0, (t - q * 2) / 2.0));
                Vec3d d = b[0].multiply(q == 0 ? 1 : -1).add(b[1]).normalize().multiply(size);
                ribbon(vc, m, c.subtract(d), c.subtract(d).add(d.multiply(2 * g)), (float) (size * 0.16), 1f, 0.1f, 0.12f, 0.95f * k);
                ribbon(vc, m, c.subtract(d), c.subtract(d).add(d.multiply(2 * g)), (float) (size * 0.05), 1f, 0.85f, 0.85f, 0.9f * k);
            }
            float pulse = (float) (0.5 + 0.5 * Math.sin(t * 0.8));
            cring(vc, m, c, size * 1.25, size * 0.08, CRIMSON, 0.55f * k * pulse, 0f);
        }
    }

    // ───────── 붉은 기둥 (위에서 쏟아짐) ─────────
    static final class Pillar extends Fx {
        final Vec3d c; final double h, wd;
        Pillar(Vec3d c, double h, double wd, int life) { super(Math.max(8, life)); this.c = c; this.h = h; this.wd = wd; }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 4, ttl, 8);
            double reach = h * Math.min(1, t / 5);   // 위에서 아래로 쏟아져 내려옴
            Vec3d top = c.add(0, h, 0), bot = top.subtract(0, reach, 0);
            ribbon(vc, m, top, bot, (float) (wd * 1.25), 0.35f, 0.02f, 0.05f, 0.55f * k);
            ribbon(vc, m, top, bot, (float) (wd * 0.9), 0.75f, 0.06f, 0.12f, 0.6f * k);
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 4, ttl, 8);
            double reach = h * Math.min(1, t / 5);
            Vec3d top = c.add(0, h, 0);
            ribbon(vc, m, top, top.subtract(0, reach, 0), (float) (wd * 0.45), 1f, 0.2f, 0.25f, 0.6f * k);
            for (int q = 0; q < 5; q++) {   // 흘러내리는 줄
                double y = h - ((t * 0.9 + q * h / 5) % h);
                Vec3d p = c.add(Math.sin(q * 2.3) * wd * 0.35, y, Math.cos(q * 1.7) * wd * 0.35);
                ribbon(vc, m, p.add(0, 1.4, 0), p, 0.06f, 1f, 0.55f, 0.6f, 0.5f * k);
            }
            if (reach >= h * 0.99) disc(vc, m, c.add(0, 0.2, 0), wd * 1.6, CRIMSON, 0.55f * k, 0f);
        }
    }

    // ───────── 검은 가시 숲 ─────────
    static final class Spikes extends Fx {
        final double[][] s;
        Spikes(Vec3d c, double rad, int n, int life, int seed) {
            super(Math.max(10, life));
            Random r = new Random(seed); s = new double[n][];
            for (int q = 0; q < n; q++) {
                double a = r.nextDouble() * Math.PI * 2, rr = rad * Math.sqrt(r.nextDouble());
                s[q] = new double[]{c.x + Math.cos(a) * rr, c.y, c.z + Math.sin(a) * rr, 1.2 + r.nextDouble() * 2.4, 0.12 + r.nextDouble() * 0.14, r.nextDouble() * 4, r.nextDouble() * 0.3 - 0.15, r.nextDouble() * 0.3 - 0.15};
            }
        }
        float grow(double[] q, float t) { return (float) Math.max(0, Math.min(1, (t - q[5]) / 3)) * Math.max(0, Math.min(1, (ttl - t) / 6f)); }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta;
            for (double[] q : s) {
                float g = grow(q, t); if (g <= 0) continue;
                Vec3d b = new Vec3d(q[0], q[1], q[2]), tip = b.add(q[6] * q[3] * g, q[3] * g, q[7] * q[3] * g);
                for (int k = 0; k < 2; k++) {
                    Vec3d sd = k == 0 ? new Vec3d(q[4], 0, 0) : new Vec3d(0, 0, q[4]);
                    quad(vc, m, b.subtract(sd), b.add(sd), tip, tip, DARK[0], DARK[1], DARK[2], 0.95f, 0.95f, 0.95f, 0.95f);
                }
            }
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta;
            for (double[] q : s) {
                float g = grow(q, t); if (g <= 0) continue;
                Vec3d b = new Vec3d(q[0], q[1], q[2]), tip = b.add(q[6] * q[3] * g, q[3] * g, q[7] * q[3] * g);
                ribbon(vc, m, b, tip, 0.04f, 1f, 0.15f, 0.2f, 0.45f * g);
            }
        }
    }

    // ───────── 화면 물들이기 (c 에서 rad 안에 카메라가 있을 때만) ─────────
    static final class Tint extends Fx {
        final Vec3d c; final double rad, alpha; final float[] col;
        Tint(Vec3d c, double rad, int life, float[] col, double alpha) { super(Math.max(4, life)); this.c = c; this.rad = rad; this.col = col; this.alpha = alpha; }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            if (cam.squaredDistanceTo(c) > rad * rad) return;
            float t = age + delta, k = fade(t, 3, ttl, 6);
            double s = 0.25;   // 카메라를 감싼 작은 상자 — 어느 쪽을 봐도 덮임
            Vec3d[] p = new Vec3d[8];
            for (int q = 0; q < 8; q++) p[q] = cam.add((q & 1) == 0 ? -s : s, (q & 2) == 0 ? -s : s, (q & 4) == 0 ? -s : s);
            int[][] f = {{2, 3, 7, 6}, {0, 1, 5, 4}, {0, 2, 6, 4}, {1, 3, 7, 5}, {0, 1, 3, 2}, {4, 5, 7, 6}};
            float al = (float) (alpha * k * (CUT ? 0.6 : 1));   // 컷신 중엔 옅게 (몸이 보이게)
            KEEP = true;
            for (int[] q : f) quad(vc, m, p[q[0]], p[q[1]], p[q[2]], p[q[3]], col[0], col[1], col[2], al, al, al, al);
            KEEP = false;
        }
    }

    // ───────── 몸에 들러붙은 진흙 불꽃 (타락) ─────────
    static final class Wisp extends Fx {
        final int id;
        static final double[][] SPOTS = {{0.3, 0.9, 0.05}, {-0.32, 1.0, 0.0}, {0.12, 0.35, 0.05}, {-0.15, 0.2, -0.05}, {0.05, 1.35, 0.12}, {0.38, 1.25, -0.1}};
        Wisp(int id, int life) { super(Math.max(4, life)); this.id = id; }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            Entity e = w.getEntityById(id);
            if (e == null || e.isInvisible()) return;
            float t = age + delta, k = fade(t, 2, ttl, 3);
            Vec3d base = e.getLerpedPos(delta);
            double yaw = Math.toRadians(-(e instanceof net.minecraft.entity.LivingEntity le ? le.bodyYaw : e.getYaw()));
            double cs = Math.cos(yaw), sn = Math.sin(yaw);
            for (int q = 0; q < SPOTS.length; q++) {
                double[] o = SPOTS[q];
                double fl = Math.sin(t * 0.9 + q * 1.7);
                Vec3d p = base.add(o[0] * cs + o[2] * sn, o[1] + 0.05 * fl, -o[0] * sn + o[2] * cs);
                ribbon(vc, m, p, p.add(0, 0.28 + 0.08 * fl, 0), (float) (0.16 + 0.04 * fl), MAGENTA[0], MAGENTA[1], MAGENTA[2], 0.75f * k);
                disc(vc, m, p, 0.09, new float[]{1f, 0.85f, 0.95f}, 0.7f * k, 0f);
            }
        }
    }

    // ───────── 하늘의 검은 해 ─────────
    static final class BlackSun extends Fx {
        final Vec3d c; final double rad;
        BlackSun(Vec3d c, double rad, int life) { super(Math.max(10, life)); this.c = c; this.rad = rad; }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 8, ttl, 10);
            disc(vc, m, c, rad * (0.4 + 0.6 * k), DARK, 0.97f * k, 0.97f);
            for (int q = 0; q < 6; q++) carc(vc, m, c, rad * (1.25 + q * 0.12), rad * 0.05, t * 0.05 * (q % 2 == 0 ? 1 : -1) + q, t * 0.05 * (q % 2 == 0 ? 1 : -1) + q + 1.4, DARK, 0.7f * k);
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 8, ttl, 10);
            cring(vc, m, c, rad * (0.4 + 0.6 * k) * 1.04, rad * 0.1, CRIMSON, 0.9f * k, 0f);
            cring(vc, m, c, rad * 1.5, rad * 0.4, new float[]{0.6f, 0.05f, 0.1f}, 0.35f * k, 0f);
            for (int q = 0; q < 4; q++) carc(vc, m, c, rad * (1.1 + q * 0.2), rad * 0.05, -t * 0.08 + q * 1.5, -t * 0.08 + q * 1.5 + 1.1, MAGENTA, 0.5f * k);
        }
    }


    // ───────── 땅에서 솟는 진흙 팔 (a → b 로 휘며 자라났다 물러남) ─────────
    static final class Tendril extends Fx {
        final Vec3d a, b, bend; final double wd;
        Tendril(Vec3d a, Vec3d b, double wd, int life, int seed) {
            super(Math.max(8, life)); this.a = a; this.b = b; this.wd = wd;
            Random r = new Random(seed);
            Vec3d d = b.subtract(a);
            Vec3d side = d.crossProduct(new Vec3d(0, 1, 0));
            if (side.lengthSquared() < 1e-6) side = new Vec3d(1, 0, 0);
            bend = side.normalize().multiply((r.nextDouble() - 0.5) * d.length() * 0.5).add(0, d.length() * 0.25, 0);
        }
        Vec3d at(double u) { return a.lerp(b, u).add(bend.multiply(4 * u * (1 - u))); }
        float grow() { float t = age + delta; return (float) Math.min(1, t / 4) * Math.max(0, Math.min(1, (ttl - t) / 5f)); }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float g = grow(); if (g <= 0) return;
            int n = 14;
            for (int q = 0; q < n; q++) {
                double u0 = q / (double) n * g, u1 = (q + 1) / (double) n * g;
                float wq = (float) (wd * (1 - 0.75 * u1));
                ribbon(vc, m, at(u0), at(u1), wq, DARK[0], DARK[1], DARK[2], 0.95f);
            }
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float g = grow(); if (g <= 0) return;
            int n = 14;
            for (int q = 0; q < n; q++) {
                double u0 = q / (double) n * g, u1 = (q + 1) / (double) n * g;
                ribbon(vc, m, at(u0), at(u1), (float) (wd * 0.25 * (1 - 0.7 * u1)), CRIMSON[0], CRIMSON[1], CRIMSON[2], 0.55f * g);
            }
            disc(vc, m, at(g), wd * 0.6, MAGENTA, 0.5f * g, 0f);
        }
    }

    // ───────── 진흙 늪 (땅에 깔린 검은 웅덩이 + 끓는 붉은 거품) ─────────
    static final class Pool extends Fx {
        final Vec3d c; final double rad; final double[][] bub;
        Pool(Vec3d c, double rad, int life, int seed) {
            super(Math.max(10, life)); this.c = c.add(0, 0.04, 0); this.rad = rad;
            Random r = new Random(seed); bub = new double[(int) (rad * 5)][];
            for (int q = 0; q < bub.length; q++) { double a = r.nextDouble() * Math.PI * 2, rr = rad * Math.sqrt(r.nextDouble()); bub[q] = new double[]{Math.cos(a) * rr, Math.sin(a) * rr, r.nextDouble() * 20, 0.1 + r.nextDouble() * 0.2}; }
        }
        float k() { float t = age + delta; return fade(t, 6, ttl, 10); }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float k = k(); double r = rad * (0.4 + 0.6 * k);
            int n = 32;
            for (int q = 0; q < n; q++) {
                double a0 = Math.PI * 2 * q / n, a1 = Math.PI * 2 * (q + 1) / n;
                quad(vc, m, c, c.add(Math.cos(a0) * r, 0, Math.sin(a0) * r), c.add(Math.cos(a1) * r, 0, Math.sin(a1) * r), c.add(Math.cos(a1) * r, 0, Math.sin(a1) * r),
                        DARK[0], DARK[1], DARK[2], 0.85f * k, 0.6f * k, 0.6f * k, 0.6f * k);
            }
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = k(); double r = rad * (0.4 + 0.6 * k);
            FxShapes.bandRing(vc, m, c.add(0, 0.01, 0), new Vec3d(1, 0, 0), new Vec3d(0, 0, 1), r, 0.25, CRIMSON, 0.6f * k, 40);
            for (double[] b : bub) {
                float ph = (float) (((t + b[2]) % 20) / 20f);
                disc(vc, m, c.add(b[0], 0.05 + ph * 0.3, b[1]), b[3] * (0.5 + ph), MAGENTA, 0.6f * k * (1 - ph), 0.2f);
            }
        }
    }

    // ═════════ 컷인 (HUD) ═════════
    private static int cutId, cutLife; private static long cutAt; private static float[] cutCol = CRIMSON;
    static void cutin(int id, int life, float[] col) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return;
        cutId = id; cutLife = life; cutAt = mc.world.getTime(); cutCol = col;
    }

    public static void init() { HudRenderCallback.EVENT.register((ctx, counter) -> { PriestFx2.drawScreen(ctx, counter.getTickDelta(false)); drawCutin(ctx, counter.getTickDelta(false)); }); }

    /** 화면 위쪽을 비스듬히 가로지르는 띠 + 그 사람의 얼굴(스킨 머리) + 흰 속도선. 들어올 때 미끄러져 들어와 끝에 빠져나감 */
    static void drawCutin(DrawContext ctx, float td) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || cutLife <= 0) return;
        float t = mc.world.getTime() - cutAt + td;
        if (t > cutLife) { cutLife = 0; return; }
        Entity e = mc.world.getEntityById(cutId);
        int W = ctx.getScaledWindowWidth(), H = ctx.getScaledWindowHeight();
        float in = Math.min(1, t / 4f), out = Math.min(1, Math.max(0, (cutLife - t) / 4f));
        int slide = (int) ((1 - in) * W * 0.6 - (1 - out) * W * 0.6);
        int h = (int) (H * 0.26), y0 = (int) (H * 0.12);
        int r = (int) (cutCol[0] * 200), g = (int) (cutCol[1] * 200), b = (int) (cutCol[2] * 200);
        int band = 0xDD000000 | (r << 16) | (g << 8) | b;
        // 비스듬한 띠: 한 줄씩 왼쪽 끝을 밀어 평행사변형으로
        for (int yy = 0; yy < h; yy++) {
            int skew = (int) ((h - yy) * 0.9);
            ctx.fill(slide + skew - 40, y0 + yy, W + 40, y0 + yy + 1, band);
        }
        ctx.fill(slide - 40, y0 - 2, W + 40, y0, 0xFFFFFFFF);
        ctx.fill(slide - 40, y0 + h, W + 40, y0 + h + 2, 0xFFFFFFFF);
        // 속도선
        long seed = cutId * 31L;
        Random rr = new Random(seed + (long) (t / 2));
        for (int q = 0; q < 10; q++) {
            int ly = y0 + rr.nextInt(h), lx = rr.nextInt(W), lw = 40 + rr.nextInt(160);
            ctx.fill(lx, ly, Math.min(W, lx + lw), ly + 1, 0x88FFFFFF);
        }
        if (e instanceof AbstractClientPlayerEntity pl) {
            int size = (int) (h * 0.92);
            int px = (int) (W * 0.62) + slide - (int) (t * 1.5);
            PlayerSkinDrawer.draw(ctx, pl.getSkinTextures(), px, y0 + (h - size) / 2, size);
        }
    }
}
