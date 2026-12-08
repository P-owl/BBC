package bbc.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static bbc.client.FxShapes.billboard;
import static bbc.client.FxShapes.disc;
import static bbc.client.UltimateFx.*;

/**
 * 타락 대행자 (참고 영상: 붉은 옷의 사제가 쓰는 기술 · 보구 연출) · 체술 대행자 세례영창 (참고 영상: 빛기둥 십자가 강림) 이펙트.
 * 영상의 원리만 옮겨 새로 그림:
 *  · 몸 둘레를 휩쓰는 검붉은 채찍 (whip) · 화면을 가르는 가는 붉은 선이 엇갈림 (rline) · 굵은 붉은 광선 + 검은 나선 (rbeam)
 *  · 피가 튀어 땅에 고이고 가까운 사람 화면에도 핏자국 (blood) · 바닥의 붉은 불꽃 고리 (fring) · 솟아오르는 붉은 천 장막 (curtain)
 *  · 몸을 감싸는 기운 (aura: 붉은 기운 / 금빛 고리 / 푸른 번개와 육각 방패)
 *  · 각성기: 진흙에서 솟는 머리 셋 달린 검은 악마 (demon) · 대상을 휘감아 도는 검은 뱀 (serpent) · 붉은 해를 가리는 검은 해 (eclipse)
 *  · 세례영창: 하늘에서 내려와 서는 청백색 빛기둥 + 십자 + 튀는 빛줄기 (lpillar), 마지막 '키리에' 때 위로 터져 오름 (lburst)
 */
public final class PriestFx2 {
    private PriestFx2() {}
    private static final Random R = new Random();

    static Fx make(String k, String[] a) {
        return switch (k) {
            case "whip" -> new Whip(i(a, 0), d(a, 1), d(a, 2), d(a, 3), i(a, 4), i(a, 5), d(a, 6), d(a, 7));
            case "rline" -> new RLine(v(a, 0), v(a, 3), i(a, 6), i(a, 7), a.length > 8 ? (float) d(a, 8) : 1f);
            case "rbeam" -> new RBeam(v(a, 0), v(a, 3), d(a, 6), d(a, 7), i(a, 8));
            case "blood" -> new Blood(v(a, 0), d(a, 3), i(a, 4), i(a, 5), i(a, 6));
            case "fring" -> new FRing(v(a, 0), d(a, 3), i(a, 4));
            case "curtain" -> new Curtain(v(a, 0), d(a, 3), i(a, 4), d(a, 5), i(a, 6), i(a, 7));
            case "aura" -> new Aura(i(a, 0), i(a, 1), i(a, 2));
            case "demon" -> new Demon(v(a, 0), d(a, 3), i(a, 4));
            case "serpent" -> new Serpent(v(a, 0), d(a, 3), i(a, 4));
            case "eclipse" -> new Eclipse(v(a, 0), d(a, 3), i(a, 4));
            case "lpillar" -> new LPillar(v(a, 0), d(a, 3), d(a, 4), i(a, 5), i(a, 6));
            case "lburst" -> new LBurst(v(a, 0), d(a, 3));
            case "heartwound" -> new HeartWound(i(a, 0), i(a, 1));
            case "crossdrop" -> new CrossDrop(v(a, 0), i(a, 3), a.length > 4 && i(a, 4) == 1);
            case "coatdrop" -> new CoatDrop(v(a, 0), d(a, 3), i(a, 4));
            case "stigma" -> new Stigma(i(a, 0), i(a, 1));
            case "bwing" -> new BloodWing(i(a, 0), i(a, 1));
            case "dtrail" -> new DashTrail(v(a, 0), v(a, 3), i(a, 6), i(a, 7));
            case "backdrop" -> new Backdrop(v(a, 0), i(a, 3), i(a, 4));
            case "stomp" -> new Stomp(v(a, 0), d(a, 3), i(a, 4), i(a, 5));
            case "fistglow" -> new FistGlow(i(a, 0), i(a, 1));
            case "impact" -> new Impact(v(a, 0), v(a, 3), d(a, 6));
            case "crater" -> new Crater(v(a, 0), v(a, 3), d(a, 6), i(a, 7), i(a, 8));
            default -> null;
        };
    }
    private static double d(String[] a, int k) { return Double.parseDouble(a[k]); }
    private static int i(String[] a, int k) { return Integer.parseInt(a[k]); }
    private static Vec3d v(String[] a, int k) { return new Vec3d(d(a, k), d(a, k + 1), d(a, k + 2)); }

    static final float[] BLK = {0.05f, 0.0f, 0.02f}, BLOOD = {0.42f, 0.02f, 0.05f}, CRIM = {0.95f, 0.08f, 0.14f}, PINK = {1f, 0.55f, 0.62f},
            WHT = {1f, 1f, 1f}, GOLD_ = {1f, 0.78f, 0.28f}, SKY = {0.55f, 0.8f, 1f}, ICE = {0.85f, 0.95f, 1f}, CLOTH = {0.5f, 0.03f, 0.08f};

    static float fade(float t, float in, float ttl, float out) { return PriestFx.fade(t, in, ttl, out); }
    static Vec3d dirYaw(double deg) { double r = Math.toRadians(deg); return new Vec3d(-Math.sin(r), 0, Math.cos(r)); }
    static void line(VertexConsumer vc, Matrix4f m, List<Vec3d> pts, double w0, double w1, float[] c, float al) {
        for (int i = 0; i + 1 < pts.size(); i++) {
            double s = i / (double) Math.max(1, pts.size() - 2);
            ribbon(vc, m, pts.get(i), pts.get(i + 1), (float) (w0 + (w1 - w0) * s), c[0], c[1], c[2], al);
        }
    }
    /** 땅에 눕힌 울퉁불퉁한 원판 */
    static void flatBlob(VertexConsumer vc, Matrix4f m, Vec3d c, double r, long seed, float[] col, float al) {
        Random q = new Random(seed);
        int n = 10;
        double[] rr = new double[n];
        for (int i = 0; i < n; i++) rr[i] = r * (0.7 + q.nextDouble() * 0.5);
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            Vec3d e0 = c.add(Math.cos(a0) * rr[i], 0, Math.sin(a0) * rr[i]), e1 = c.add(Math.cos(a1) * rr[(i + 1) % n], 0, Math.sin(a1) * rr[(i + 1) % n]);
            quad(vc, m, c, e0, e1, e1, col[0], col[1], col[2], al, al, al, al);
        }
    }
    /** 카메라를 보는 꽉 찬 삼각형 (평면 u·v 위 좌표) */
    static void tri(VertexConsumer vc, Matrix4f m, Vec3d o, Vec3d u, Vec3d v, double[] a, double[] b, double[] c, float[] col, float al) {
        Vec3d pa = o.add(u.multiply(a[0])).add(v.multiply(a[1])), pb = o.add(u.multiply(b[0])).add(v.multiply(b[1])), pc = o.add(u.multiply(c[0])).add(v.multiply(c[1]));
        quad(vc, m, pa, pb, pc, pc, col[0], col[1], col[2], al, al, al, al);
    }

    // ───────── 붉은 채찍 ─────────
    /** 시전자 가슴에서 n 가닥이 a0 → a1 (세계 방향각°) 으로 휩쓸며 뻗음. 가닥 사이 spread°, pitch>0 이면 끝이 아래로 */
    static final class Whip extends Fx {
        final int id, n; final double a0, a1, rad, spread, pitch; final double ph = R.nextDouble() * 6;
        Whip(int id, double a0, double a1, double rad, int life, int n, double spread, double pitch) {
            super(Math.max(5, life)); this.id = id; this.a0 = a0; this.a1 = a1; this.rad = rad; this.n = Math.max(1, n); this.spread = spread; this.pitch = pitch;
        }
        List<List<Vec3d>> strands(ClientWorld w) {
            Entity e = w.getEntityById(id);
            List<List<Vec3d>> out = new ArrayList<>();
            if (e == null) return out;
            Vec3d o = e.getLerpedPos(delta).add(0, e.getHeight() * 0.62, 0);
            float t = (age + delta) / ttl;
            double u = 1 - Math.pow(1 - Math.min(1, t * 1.2), 3), reach = Math.min(1, t * 5), sgn = Math.signum(a1 - a0 == 0 ? 1 : a1 - a0);
            for (int k = 0; k < n; k++) {
                double base = a0 + (a1 - a0) * u + (k - (n - 1) / 2.0) * spread;
                List<Vec3d> pts = new ArrayList<>();
                for (int i = 0; i <= 16; i++) {
                    double s = i / 16.0, ang = base - sgn * s * s * 40;   // 끝이 뒤처져 휘는 채찍
                    double r = rad * s * reach;
                    double y = Math.sin(Math.PI * s) * 0.35 - pitch * s * rad * reach + Math.sin(s * 9 - (age + delta) * 0.9 + ph + k) * 0.18 * s;
                    pts.add(o.add(dirYaw(ang).multiply(r)).add(0, y, 0));
                }
                out.add(pts);
            }
            return out;
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float k = fade(age + delta, 1, ttl, 4);
            for (List<Vec3d> s : strands(w)) line(vc, m, s, 0.3, 0.06, BLK, 0.92f * k);
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float k = fade(age + delta, 1, ttl, 4);
            for (List<Vec3d> s : strands(w)) {
                line(vc, m, s, 0.55, 0.12, CRIM, 0.45f * k);
                blob(vc, m, s.get(s.size() - 1), 0.25f, CRIM, 0.7f * k);
            }
        }
    }

    // ───────── 엇갈리는 붉은 선 ─────────
    static final class RLine extends Fx {
        final Vec3d a, b; final int delay; final float wd;
        RLine(Vec3d a, Vec3d b, int life, int delay, float wd) { super(Math.max(4, life) + Math.max(0, delay)); this.a = a; this.b = b; this.delay = Math.max(0, delay); this.wd = wd; }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta - delay;
            if (t < 0) return;
            float life = ttl - delay, g = Math.min(1, t / 2f), k = fade(t, 0.5f, life, 4);
            Vec3d h = a.add(b.subtract(a).multiply(g));
            boolean cut = life >= 12 && t > life - 7 && t < life - 3;   // 끊어지는 순간 굵게 번쩍 (짧은 선은 안 함 — 처음부터 굵은 분홍 판으로 보였음, 게임 촬영)
            float wv = (cut ? 2.6f : 1f) * wd;
            ribbon(vc, m, a, h, 0.24f * wv, CRIM[0], CRIM[1], CRIM[2], 0.55f * k);
            ribbon(vc, m, a, h, 0.07f * wv, PINK[0], PINK[1], PINK[2], 0.8f * k);
            ribbon(vc, m, a, h, 0.025f * wv, 1f, 1f, 1f, 0.95f * k);
            if (g < 1) blob(vc, m, h, 0.3f, WHT, 0.9f);
        }
    }

    // ───────── 붉은 광선 ─────────
    static final class RBeam extends Fx {
        final Vec3d o, d, u, v; final double len, wd;
        RBeam(Vec3d o, Vec3d d, double len, double wd, int life) {
            super(Math.max(6, life)); this.o = o; this.d = d.normalize(); this.len = len; this.wd = wd;
            Vec3d up = Math.abs(this.d.y) > 0.95 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0);
            u = this.d.crossProduct(up).normalize(); v = this.d.crossProduct(u).normalize();
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 2, ttl, 5);
            for (int j = 0; j < 3; j++) {   // 검은 나선 세 가닥
                List<Vec3d> pts = new ArrayList<>();
                for (int i = 0; i <= 40; i++) {
                    double s = i / 40.0 * len, ang = s * 1.4 - t * 0.7 + j * 2.094;
                    pts.add(o.add(d.multiply(s)).add(u.multiply(Math.cos(ang) * wd * 0.95)).add(v.multiply(Math.sin(ang) * wd * 0.95)));
                }
                line(vc, m, pts, wd * 0.22, wd * 0.12, BLK, 0.75f * k);
            }
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 2, ttl, 5);
            double p = 1 + 0.15 * Math.sin(t * 1.7);
            Vec3d e = o.add(d.multiply(len));
            ribbon(vc, m, o, e, (float) (wd * 2.2 * p), 0.85f, 0.04f, 0.1f, 0.45f * k);
            ribbon(vc, m, o, e, (float) (wd * 1.2 * p), 1f, 0.3f, 0.4f, 0.7f * k);
            ribbon(vc, m, o, e, (float) (wd * 0.45), 1f, 0.95f, 0.95f, 0.95f * k);
            disc(vc, m, o, wd * 1.8 * p, CRIM, 0.8f * k, 0f);
            blob(vc, m, o, (float) (wd * 1.4), WHT, 0.9f * k);
            blob(vc, m, e, (float) (wd * 1.6 * p), PINK, 0.7f * k);
        }
    }

    // ───────── 피 ─────────
    static final class Blood extends Fx {
        final List<double[]> drops = new ArrayList<>();
        final List<double[]> pools = new ArrayList<>();
        final Vec3d c;
        Blood(Vec3d c, double rad, int n, int life, int seed) {
            super(Math.max(20, life)); this.c = c;
            Random q = new Random(seed);
            for (int k = 0; k < n; k++) {
                Vec3d vel = new Vec3d(q.nextGaussian(), 0.6 + q.nextDouble(), q.nextGaussian()).normalize().multiply(0.18 + q.nextDouble() * 0.28 * rad);
                drops.add(new double[]{c.x, c.y, c.z, vel.x, vel.y, vel.z, 0.05 + q.nextDouble() * 0.07, -1, q.nextLong()});
            }
            for (int k = 0; k < 3 + n / 4; k++) {
                double a = q.nextDouble() * Math.PI * 2, r = q.nextDouble() * rad * 0.8;
                pools.add(new double[]{c.x + Math.cos(a) * r, c.z + Math.sin(a) * r, 0.25 + q.nextDouble() * 0.45 * rad, q.nextLong(), Double.NaN});
            }
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.gameRenderer != null && mc.gameRenderer.getCamera().getPos().squaredDistanceTo(c) < (rad * 3 + 3) * (rad * 3 + 3)) screen(4 + n / 6);
        }
        @Override void tick(ClientWorld w) {
            for (double[] b : drops) {
                if (b[7] >= 0) continue;
                b[0] += b[3]; b[1] += b[4]; b[2] += b[5]; b[4] -= 0.06;
                double gy = groundY(w, new Vec3d(b[0], b[1], b[2]));
                if (b[1] <= gy + 0.02) { b[1] = gy + 0.02; b[7] = gy; }
            }
            for (double[] p : pools) if (Double.isNaN(p[4])) p[4] = groundY(w, new Vec3d(p[0], c.y + 0.5, p[1]));
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 1, ttl, 10);
            for (double[] p : pools) if (!Double.isNaN(p[4])) flatBlob(vc, m, new Vec3d(p[0], p[4] + 0.03, p[1]), p[2] * Math.min(1, t / 6), (long) p[3], BLOOD, 0.85f * k);
            for (double[] b : drops) {
                Vec3d q = new Vec3d(b[0], b[1], b[2]);
                if (b[7] >= 0) flatBlob(vc, m, q.add(0, 0.01, 0), b[6] * 1.8, (long) b[8], BLOOD, 0.85f * k);
                else ribbon(vc, m, q, q.subtract(b[3] * 0.8, b[4] * 0.8, b[5] * 0.8), (float) b[6], 0.55f, 0.02f, 0.06f, 0.95f);
            }
        }
    }

    // ───────── 바닥의 붉은 불꽃 고리 ─────────
    static final class FRing extends Fx {
        final Vec3d c; final double rad; final double ph = R.nextDouble() * 6;
        FRing(Vec3d c, double rad, int life) { super(Math.max(10, life)); this.c = c; this.rad = rad; }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 2, ttl, 8);
            double r = rad * (1 - Math.pow(1 - Math.min(1, t / 7.0), 3));
            Vec3d g = c.add(0, 0.06, 0);
            UltimateFx.ring(vc, m, g, r, 0.55, CRIM, 0.8f * k);
            UltimateFx.ring(vc, m, g, r * 0.6, 0.3, CRIM, 0.25f * k);
            int n = (int) (14 + rad * 4);
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2 * i / n + ph;
                double fl = 0.5 + 0.45 * Math.sin(t * 0.9 + i * 1.7) + 0.2 * Math.sin(t * 2.1 + i);
                Vec3d b = g.add(Math.cos(a) * r, 0, Math.sin(a) * r);
                streak(vc, m, b, b.add(0, fl * (0.8 + rad * 0.08), 0), 0.32f, i % 3 == 0 ? new float[]{1f, 0.45f, 0.2f} : CRIM, 0.7f * k);
            }
        }
    }

    // ───────── 붉은 천 장막 ─────────
    static final class Curtain extends Fx {
        final Vec3d c; final double rad, h; final int n; final double[] ang;
        Curtain(Vec3d c, double rad, int n, double h, int life, int seed) {
            super(Math.max(10, life)); this.c = c; this.rad = rad; this.n = Math.max(2, n); this.h = h;
            Random q = new Random(seed); ang = new double[this.n];
            for (int i = 0; i < this.n; i++) ang[i] = Math.PI * 2 * i / this.n + q.nextDouble() * 0.3;
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 3, ttl, 8);
            double rise = 1 - Math.pow(1 - Math.min(1, t / 9.0), 2), hh = h * rise;
            for (int i = 0; i < n; i++) {
                Vec3d rd = new Vec3d(Math.cos(ang[i]), 0, Math.sin(ang[i])), tg = new Vec3d(-rd.z, 0, rd.x);
                Vec3d base = c.add(rd.multiply(rad));
                int cols = 6; double wdt = 1.8;
                for (int j = 0; j < cols; j++) {
                    double s0 = (j / (double) cols - 0.5) * wdt, s1 = ((j + 1) / (double) cols - 0.5) * wdt;
                    double o0 = Math.sin(t * 0.25 + j * 0.9 + i) * 0.22, o1 = Math.sin(t * 0.25 + (j + 1) * 0.9 + i) * 0.22;
                    Vec3d b0 = base.add(tg.multiply(s0)).add(rd.multiply(o0)), b1 = base.add(tg.multiply(s1)).add(rd.multiply(o1));
                    float sh = 0.75f + 0.25f * (float) Math.sin(j * 0.9 + t * 0.25 + i);
                    quad(vc, m, b0, b1, b1.add(rd.multiply(o1 * 0.6)).add(0, hh, 0), b0.add(rd.multiply(o0 * 0.6)).add(0, hh, 0),
                            CLOTH[0] * sh, CLOTH[1], CLOTH[2], 0.9f * k, 0.9f * k, 0.55f * k, 0.55f * k);
                }
            }
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 3, ttl, 8);
            double hh = h * (1 - Math.pow(1 - Math.min(1, t / 9.0), 2));
            for (int i = 0; i < n; i++) {
                Vec3d rd = new Vec3d(Math.cos(ang[i]), 0, Math.sin(ang[i])), tg = new Vec3d(-rd.z, 0, rd.x);
                Vec3d top = c.add(rd.multiply(rad)).add(0, hh, 0);
                ribbon(vc, m, top.add(tg.multiply(-0.9)), top.add(tg.multiply(0.9)), 0.12f, CRIM[0], CRIM[1], CRIM[2], 0.5f * k);
            }
        }
    }

    // ───────── 몸을 감싸는 기운 ─────────
    /** kind 0 붉은 기운 · 1 금빛 고리 (축제) · 2 푸른 번개 + 육각 방패 (죽지 않는 자) */
    static final class Aura extends Fx {
        final int id, kind; List<List<Vec3d>> bolts = new ArrayList<>();
        Aura(int id, int kind, int life) { super(Math.max(6, life)); this.id = id; this.kind = kind; }
        @Override void tick(ClientWorld w) {
            if (kind != 2 || age % 2 != 0) return;
            Entity e = w.getEntityById(id);
            bolts.clear();
            if (e == null) return;
            Vec3d o = e.getPos();
            for (int q = 0; q < 4; q++) {
                double a = R.nextDouble() * Math.PI * 2;
                Vec3d s = o.add(Math.cos(a) * 0.7, 0.1 + R.nextDouble() * 0.5, Math.sin(a) * 0.7);
                bolts.add(bolt(s, s.add(R.nextGaussian() * 0.4, 1.2 + R.nextDouble(), R.nextGaussian() * 0.4), 0.25, 3, R));
            }
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            Entity e = w.getEntityById(id);
            if (e == null) return;
            float t = age + delta, k = fade(t, 2, ttl, 6);
            Vec3d o = e.getLerpedPos(delta);
            if (kind == 0) {
                for (int q = 0; q < 10; q++) {
                    double a = q * 0.628 + t * 0.15, ph = (t * 0.08 + q * 0.37) % 1.0;
                    Vec3d b = o.add(Math.cos(a) * 0.55, ph * 2.2, Math.sin(a) * 0.55);
                    streak(vc, m, b, b.add(0, 0.7, 0), 0.22f, CRIM, (float) (0.6 * k * Math.sin(Math.PI * ph)));
                }
                UltimateFx.ring(vc, m, o.add(0, 0.05, 0), 0.9, 0.4, CRIM, 0.4f * k);
            } else if (kind == 1) {
                double r = 0.5 + 4.0 * (1 - Math.pow(1 - Math.min(1, t / 8.0), 3));
                UltimateFx.ring(vc, m, o.add(0, 0.06, 0), r, 0.5, GOLD_, 0.85f * fade(t, 1, 14, 6));
                if (t < 6) blob(vc, m, o.add(0, 1.1, 0), (float) (1.2 + t * 0.3), GOLD_, 0.9f * (1 - t / 6));
                for (int q = 0; q < 12; q++) {
                    double a = q * 0.52 + q * q * 0.3, ph = (t * 0.06 + q * 0.29) % 1.0, rr = 0.4 + (q % 4) * 0.25;
                    Vec3d b = o.add(Math.cos(a) * rr, ph * 2.6, Math.sin(a) * rr);
                    streak(vc, m, b, b.add(0, 0.45, 0), 0.12f, GOLD_, (float) (0.7 * k * Math.sin(Math.PI * ph)));
                }
            } else {
                for (List<Vec3d> b : bolts) drawBolt(vc, m, b, 0.03f, SKY, 0.8f * k);
                UltimateFx.ring(vc, m, o.add(0, 0.05, 0), 1.0, 0.3, SKY, 0.5f * k);
                for (int q = 0; q < 6; q++) {   // 육각 방패가 몸 둘레를 돎
                    double a = q * Math.PI / 3 + t * 0.06;
                    Vec3d c = o.add(Math.cos(a) * 0.95, 1.0 + 0.35 * Math.sin(t * 0.1 + q), Math.sin(a) * 0.95);
                    Vec3d nrm = new Vec3d(Math.cos(a), 0, Math.sin(a)), u = new Vec3d(-nrm.z, 0, nrm.x), up = new Vec3d(0, 1, 0);
                    for (int s = 0; s < 6; s++) {
                        double b0 = s * Math.PI / 3, b1 = (s + 1) * Math.PI / 3;
                        Vec3d p0 = c.add(u.multiply(Math.cos(b0) * 0.28)).add(up.multiply(Math.sin(b0) * 0.28)), p1 = c.add(u.multiply(Math.cos(b1) * 0.28)).add(up.multiply(Math.sin(b1) * 0.28));
                        ribbon(vc, m, p0, p1, 0.04f, SKY[0], SKY[1], SKY[2], 0.85f * k);
                        quad(vc, m, c, p0, p1, p1, SKY[0], SKY[1], SKY[2], 0.12f * k, 0.12f * k, 0.12f * k, 0.12f * k);
                    }
                }
            }
        }
    }

    // ───────── 각성기: 머리 셋 달린 검은 악마 ─────────
    /** 대상 뒤 진흙 기둥에서 솟음 — 카메라를 보는 실루엣 (영상의 연출도 평면 실루엣) + 붉은 눈 · 몸의 붉은 금 */
    static final class Demon extends Fx {
        final Vec3d c; final double h;
        Demon(Vec3d c, double h, int life) { super(Math.max(20, life)); this.c = c; this.h = h; }
        double rise() { return 1 - Math.pow(1 - Math.min(1, (age + delta) / 22.0), 3); }
        Vec3d[] axes() { Vec3d[] b = billboard(c); return new Vec3d[]{b[0], new Vec3d(0, 1, 0)}; }
        double[][] heads(float t) {
            return new double[][]{{-0.38 + 0.03 * Math.sin(t * 0.07), 0.86 + 0.02 * Math.sin(t * 0.09 + 1)}, {0.02 * Math.sin(t * 0.05), 1.0 + 0.02 * Math.sin(t * 0.08)},
                    {0.36 + 0.03 * Math.sin(t * 0.06 + 2), 0.82 + 0.02 * Math.sin(t * 0.1 + 2)}};
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 4, ttl, 10);
            Vec3d[] ax = axes(); Vec3d u = ax[0].multiply(h), v = ax[1].multiply(h);
            Vec3d o = c.add(0, -h * (1 - rise()) * 0.7, 0);
            float a = 0.95f * k;
            // 몸: 아래가 넓은 덩어리 + 어깨
            quad(vc, m, o.add(u.multiply(-0.3)), o.add(u.multiply(0.3)), o.add(u.multiply(0.2)).add(v.multiply(0.58)), o.add(u.multiply(-0.22)).add(v.multiply(0.58)), BLK[0], BLK[1], BLK[2], a, a, a, a);
            tri(vc, m, o, u, v, new double[]{-0.22, 0.58}, new double[]{0.2, 0.58}, new double[]{0, 0.68}, BLK, a);
            // 등 가시
            for (int s = 0; s < 5; s++) { double y = 0.12 + s * 0.1, x = -0.27 + s * 0.012; tri(vc, m, o, u, v, new double[]{x, y}, new double[]{x, y + 0.07}, new double[]{x - 0.09, y + 0.05}, BLK, a); }
            for (int s = 0; s < 5; s++) { double y = 0.12 + s * 0.1, x = 0.27 - s * 0.012; tri(vc, m, o, u, v, new double[]{x, y}, new double[]{x, y + 0.07}, new double[]{x + 0.09, y + 0.05}, BLK, a); }
            // 목 셋 + 머리 (위로 벌린 턱)
            double[][] hs = heads(t);
            double[][] sh = {{-0.15, 0.55}, {0, 0.6}, {0.14, 0.55}};
            for (int q = 0; q < 3; q++) {
                List<Vec3d> neck = new ArrayList<>();
                for (int i = 0; i <= 8; i++) {
                    double s = i / 8.0, x = sh[q][0] + (hs[q][0] - sh[q][0]) * s + Math.sin(s * Math.PI) * (q - 1) * 0.06, y = sh[q][1] + (hs[q][1] - sh[q][1]) * (1 - (1 - s) * (1 - s));
                    neck.add(o.add(u.multiply(x)).add(v.multiply(y)));
                }
                line(vc, m, neck, h * 0.09, h * 0.06, BLK, a);
                double hx = hs[q][0], hy = hs[q][1], dir = q == 0 ? -1 : q == 2 ? 1 : 0.2;
                tri(vc, m, o, u, v, new double[]{hx - 0.05, hy - 0.03}, new double[]{hx + 0.05, hy - 0.03}, new double[]{hx + dir * 0.14, hy + 0.1}, BLK, a);      // 위턱
                tri(vc, m, o, u, v, new double[]{hx - 0.04, hy - 0.04}, new double[]{hx + 0.04, hy - 0.05}, new double[]{hx + dir * 0.13, hy - 0.02}, BLK, a);     // 아래턱
                tri(vc, m, o, u, v, new double[]{hx - 0.02, hy + 0.02}, new double[]{hx + 0.02, hy + 0.03}, new double[]{hx - dir * 0.05, hy + 0.13}, BLK, a);     // 뿔
            }
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 4, ttl, 10);
            Vec3d[] ax = axes(); Vec3d u = ax[0].multiply(h), v = ax[1].multiply(h);
            Vec3d o = c.add(0, -h * (1 - rise()) * 0.7, 0);
            for (double[] hd : heads(t)) blob(vc, m, o.add(u.multiply(hd[0])).add(v.multiply(hd[1] + 0.01)), (float) (h * 0.035), CRIM, 0.95f * k);
            Random q = new Random(7);
            for (int s = 0; s < 7; s++) {   // 몸의 붉은 금
                double x = -0.2 + q.nextDouble() * 0.4, y = 0.05 + q.nextDouble() * 0.45;
                List<Vec3d> crack = bolt(o.add(u.multiply(x)).add(v.multiply(y)), o.add(u.multiply(x + q.nextGaussian() * 0.08)).add(v.multiply(y + 0.1)), h * 0.02, 2, q);
                line(vc, m, crack, h * 0.012, h * 0.006, CRIM, (0.5f + 0.3f * (float) Math.sin(t * 0.2 + s)) * k);
            }
        }
    }

    // ───────── 각성기: 검은 뱀 고리 ─────────
    static final class Serpent extends Fx {
        final Vec3d c; final double rad;
        Serpent(Vec3d c, double rad, int life) { super(Math.max(20, life)); this.c = c; this.rad = rad; }
        List<Vec3d> spine(float t) {
            List<Vec3d> pts = new ArrayList<>();
            int len = (int) (8 + Math.min(1, t / 16) * 44);
            for (int j = 0; j < len; j++) {
                double th = t * 0.13 - j * 0.11, r = rad + Math.sin(j * 0.3 + t * 0.2) * 0.35;
                double y = 1.2 + Math.sin(th * 2 + t * 0.05) * 1.1 + j * 0.015;
                pts.add(c.add(Math.cos(th) * r, y, Math.sin(th) * r));
            }
            return pts;
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 4, ttl, 10);
            List<Vec3d> s = spine(t);
            line(vc, m, s, 0.75, 0.12, BLK, 0.95f * k);
            for (int j = 2; j + 1 < s.size(); j += 4) {   // 등 가시
                Vec3d a = s.get(j), b = s.get(j + 1);
                quad(vc, m, a, b, a.add(0, 0.55 * (1 - j / (double) s.size()), 0), a.add(0, 0.55 * (1 - j / (double) s.size()), 0), BLK[0], BLK[1], BLK[2], 0.95f * k, 0.95f * k, 0.95f * k, 0.95f * k);
            }
            if (s.size() > 2) {   // 머리: 앞으로 벌린 턱
                Vec3d h = s.get(0), f = h.subtract(s.get(2)).normalize();
                Vec3d up = new Vec3d(0, 1, 0);
                quad(vc, m, h.add(up.multiply(0.3)), h.add(f.multiply(1.0)).add(up.multiply(0.35)), h.add(f.multiply(0.9)).add(up.multiply(0.15)), h.subtract(up.multiply(0.1)), BLK[0], BLK[1], BLK[2], 0.95f * k, 0.95f * k, 0.95f * k, 0.95f * k);
                quad(vc, m, h.subtract(up.multiply(0.2)), h.add(f.multiply(0.85)).subtract(up.multiply(0.4)), h.add(f.multiply(0.75)).subtract(up.multiply(0.25)), h, BLK[0], BLK[1], BLK[2], 0.95f * k, 0.95f * k, 0.95f * k, 0.95f * k);
            }
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 4, ttl, 10);
            List<Vec3d> s = spine(t);
            List<Vec3d> under = new ArrayList<>();
            for (Vec3d q : s) under.add(q.add(0, -0.3, 0));
            line(vc, m, under, 0.2, 0.04, CRIM, 0.45f * k);
            if (!s.isEmpty()) blob(vc, m, s.get(0).add(0, 0.25, 0), 0.22f, CRIM, 0.95f * k);
        }
    }

    // ───────── 각성기: 붉은 해 → 검은 해 (일식) ─────────
    static final class Eclipse extends Fx {
        final Vec3d c; final double rad;
        Eclipse(Vec3d c, double rad, int life) { super(Math.max(30, life)); this.c = c; this.rad = rad; }
        double cover() { return Math.min(1, Math.max(0, (age + delta - 8) / 34.0)); }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 6, ttl, 10);
            Vec3d[] b = billboard(c);
            double u = cover(), e = 1 - (1 - u) * (1 - u);
            Vec3d bc = c.add(b[0].multiply((1 - e) * rad * 2.2)).add(b[1].multiply((1 - e) * rad * 0.4));
            disc(vc, m, bc, rad * 1.01, BLK, 0.98f * k * (float) Math.min(1, u * 3), 0.98f);
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 6, ttl, 10);
            double u = cover();
            disc(vc, m, c, rad * 1.6, CRIM, 0.55f * k, 0f);
            disc(vc, m, c, rad, new float[]{1f, 0.35f, 0.2f}, 0.8f * k * (float) (1 - u * 0.7), 0.6f);
            cring(vc, m, c, rad * 1.04, rad * 0.12, new float[]{0.7f, 0.25f, 0.9f}, 0.8f * k * (float) u, 0f);   // 보랏빛 코로나
            cring(vc, m, c, rad * 1.02, rad * 0.05, CRIM, 0.95f * k * (float) u, 0f);
            for (int q = 0; q < 10; q++) {
                double a = q * 0.628 + t * 0.01;
                Vec3d[] bb = billboard(c);
                Vec3d d = bb[0].multiply(Math.cos(a)).add(bb[1].multiply(Math.sin(a)));
                streak(vc, m, c.add(d.multiply(rad * 1.05)), c.add(d.multiply(rad * (1.9 + 0.4 * Math.sin(t * 0.2 + q)))), (float) (rad * 0.12), CRIM, 0.4f * k * (float) u);
            }
        }
    }

    // ───────── 세례영창: 빛기둥 ─────────
    static final class LPillar extends Fx {
        final Vec3d c; final double rad, h; final int stage; List<List<Vec3d>> cracks = new ArrayList<>();
        LPillar(Vec3d c, double rad, double h, int life, int stage) { super(Math.max(10, life)); this.c = c; this.rad = rad; this.h = h; this.stage = Math.max(1, stage); }
        @Override void tick(ClientWorld w) {
            cracks.clear();
            for (int q = 0; q < 3 + stage; q++) {
                double a = R.nextDouble() * Math.PI * 2, y = R.nextDouble() * h * 0.7, r = rad * (0.5 + R.nextDouble() * 0.5);
                Vec3d s = c.add(Math.cos(a) * r, y, Math.sin(a) * r);
                cracks.add(bolt(s, s.add(R.nextGaussian() * 0.5, 1.2 + R.nextDouble() * 2.5, R.nextGaussian() * 0.5), 0.35, 3, R));
            }
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 6, ttl, 6) * (0.65f + stage * 0.04f);
            double down = Math.min(1, t / 6.0), top = c.y + h, bot = top - h * down;   // 하늘에서 내려와 섬
            // 부드러운 원통 두 겹 (아래가 밝고 위로 갈수록 옅음 — 가장자리가 겹쳐 밝아 보여 빛기둥 느낌) + 가는 흰 심
            cyl(vc, m, c, rad, bot, top, SKY, 0.16f * k, t);
            cyl(vc, m, c, rad * 0.55, bot, top, ICE, 0.22f * k, -t);
            ribbon(vc, m, new Vec3d(c.x, bot, c.z), new Vec3d(c.x, top, c.z), (float) (rad * 0.22), 1f, 1f, 1f, 0.5f * k);
            for (List<Vec3d> b : cracks) drawBolt(vc, m, b, 0.025f, SKY, 0.75f * k);
            UltimateFx.ring(vc, m, c.add(0, 0.06, 0), rad * (1.05 + 0.08 * Math.sin(t * 0.3)), 0.5, ICE, 0.7f * k);
            UltimateFx.ring(vc, m, c.add(0, 0.06, 0), rad * 1.6, 0.2, SKY, 0.35f * k);
            // 기둥 꼭대기의 십자
            Vec3d x = c.add(0, Math.min(h * 0.72, 9), 0);
            Vec3d[] b = billboard(x);
            double s = 1.2 + rad * 0.25;
            ribbon(vc, m, x.add(b[1].multiply(-s * 1.4)), x.add(b[1].multiply(s * 1.0)), (float) (s * 0.28), 1f, 1f, 1f, 0.85f * k);
            ribbon(vc, m, x.add(b[0].multiply(-s * 0.7)).add(b[1].multiply(s * 0.35)), x.add(b[0].multiply(s * 0.7)).add(b[1].multiply(s * 0.35)), (float) (s * 0.28), 1f, 1f, 1f, 0.85f * k);
            blob(vc, m, x, (float) (s * 1.6), ICE, 0.5f * k);
        }
    }
    static void cyl(VertexConsumer vc, Matrix4f m, Vec3d c, double r, double bot, double top, float[] col, float al, float t) {
        int n = 28;
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n + t * 0.01, a1 = Math.PI * 2 * (i + 1) / n + t * 0.01;
            float f0 = 0.75f + 0.25f * (float) Math.sin(a0 * 3 + t * 0.15), f1 = 0.75f + 0.25f * (float) Math.sin(a1 * 3 + t * 0.15);   // 줄무늬처럼 일렁임
            Vec3d p0 = new Vec3d(c.x + Math.cos(a0) * r, bot, c.z + Math.sin(a0) * r), p1 = new Vec3d(c.x + Math.cos(a1) * r, bot, c.z + Math.sin(a1) * r);
            double mid = bot + (top - bot) * 0.35;
            quad(vc, m, p0, p1, new Vec3d(p1.x, mid, p1.z), new Vec3d(p0.x, mid, p0.z), col[0], col[1], col[2], al * f0, al * f1, al * f1, al * f0);
            quad(vc, m, new Vec3d(p0.x, mid, p0.z), new Vec3d(p1.x, mid, p1.z), new Vec3d(p1.x, top, p1.z), new Vec3d(p0.x, top, p0.z), col[0], col[1], col[2], al * f0, al * f1, 0, 0);
        }
    }
    /** 키리에: 빛기둥이 위로 터져 오름 + 큰 섬광 + 퍼지는 고리 */
    static final class LBurst extends Fx {
        final Vec3d c; final double rad;
        LBurst(Vec3d c, double rad) { super(26); this.c = c; this.rad = rad; }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 1, ttl, 12);
            double up = 6 + t * 3.5, wd = rad * (0.8 + Math.min(1, t / 4) * 1.6);
            ribbon(vc, m, c, c.add(0, up, 0), (float) (wd * 1.6), SKY[0], SKY[1], SKY[2], 0.45f * k);
            ribbon(vc, m, c, c.add(0, up, 0), (float) (wd * 0.7), 1f, 1f, 1f, 0.85f * k);
            UltimateFx.ring(vc, m, c.add(0, 0.08, 0), rad * (1 + t * 0.35), 0.8, ICE, 0.8f * k);
            if (t < 8) blob(vc, m, c.add(0, 1.2, 0), (float) (rad * (1.5 + t * 0.4)), WHT, 0.95f * (1 - t / 8));
        }
    }


    // ───────── 체술 각성기 '진각 붕권' (참고 영상) ─────────
    /** 진각: 발밑에서 사방으로 갈라지는 금 + 퍼지는 먼지 고리 + 빠른 흰 충격 고리 */
    static final class Stomp extends Fx {
        final Vec3d c; final double rad; final List<List<Vec3d>> cracks = new ArrayList<>(); final double[] dust;
        Stomp(Vec3d c, double rad, int life, int seed) {
            super(Math.max(20, life)); this.c = c.add(0, 0.03, 0); this.rad = rad;
            Random q = new Random(seed);
            for (int k = 0; k < 11; k++) {
                double a = Math.PI * 2 * k / 11 + q.nextDouble() * 0.4, len = rad * (0.55 + q.nextDouble() * 0.55);
                List<Vec3d> pts = new ArrayList<>();
                Vec3d p = this.c; pts.add(p);
                for (int s = 1; s <= 6; s++) { double aa = a + (q.nextDouble() - 0.5) * 0.5; p = this.c.add(Math.cos(aa) * len * s / 6, 0, Math.sin(aa) * len * s / 6); pts.add(p); }
                cracks.add(pts);
            }
            dust = new double[16];
            for (int k = 0; k < dust.length; k++) dust[k] = q.nextDouble() * Math.PI * 2;
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 0.5f, ttl, ttl * 0.35f), g = Math.min(1, t / 3f);
            for (List<Vec3d> cr : cracks) {
                int n = Math.max(2, (int) (cr.size() * g));
                for (int i = 0; i + 1 < n; i++) FxShapes.flatLine(vc, m, cr.get(i), cr.get(i + 1), 0.11 * (1 - i / 7.0), new float[]{0.12f, 0.11f, 0.1f}, 0.9f * k);
            }
            double dr = rad * (0.3 + 1.1 * (1 - Math.pow(1 - Math.min(1, t / 14.0), 2)));
            for (double a : dust) {
                Vec3d p = c.add(Math.cos(a) * dr, 0.25 + Math.min(1, t / 10.0) * 0.35, Math.sin(a) * dr);
                disc(vc, m, p, 0.45 + t * 0.03, new float[]{0.72f, 0.66f, 0.56f}, 0.5f * fade(t, 1, ttl, ttl * 0.6f), 0f);
            }
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta;
            if (t < 7) UltimateFx.ring(vc, m, c.add(0, 0.05, 0), rad * (0.3 + t * 0.35), 0.25, WHT, 0.8f * (1 - t / 7));
        }
    }
    /** 주먹에 힘이 모임: 사방에서 빛줄기가 주먹으로 빨려 들어가고 가운데가 점점 밝아짐 */
    static final class FistGlow extends Fx {
        final int id; final double[][] rays = new double[14][];
        FistGlow(int id, int life) { super(Math.max(6, life)); this.id = id; for (int k = 0; k < rays.length; k++) rays[k] = new double[]{R.nextGaussian(), R.nextGaussian() * 0.6, R.nextGaussian(), R.nextDouble()}; }
        Vec3d fist(Entity e) {
            double yr = Math.toRadians(e.getYaw());
            Vec3d f = new Vec3d(-Math.sin(yr), 0, Math.cos(yr)), r = new Vec3d(-Math.cos(yr), 0, -Math.sin(yr));
            return e.getLerpedPos(delta).add(f.multiply(0.62)).add(r.multiply(0.16)).add(0, 1.28, 0);
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            Entity e = w.getEntityById(id);
            if (e == null) return;
            float t = age + delta, k = fade(t, 2, ttl, 2), grow = Math.min(1, t / ttl);
            Vec3d c = fist(e);
            for (double[] r : rays) {
                double ph = (t * 0.09 + r[3]) % 1.0, d0 = 1.4 * (1 - ph), d1 = Math.max(0.05, d0 - 0.45);
                Vec3d dir = new Vec3d(r[0], r[1], r[2]).normalize();
                streak(vc, m, c.add(dir.multiply(d0)), c.add(dir.multiply(d1)), 0.05f, ph > 0.5 ? WHT : GOLD_, (float) (0.8 * k * Math.sin(Math.PI * ph)));
            }
            blob(vc, m, c, (float) (0.18 + 0.32 * grow + 0.05 * Math.sin(t * 1.3)), WHT, 0.9f * k);
            disc(vc, m, c, 0.35 + 0.4 * grow, GOLD_, 0.35f * k, 0f);
            for (int q = 0; q < 2; q++) carc(vc, m, c, 0.3 + 0.15 * q + 0.2 * grow, 0.025, t * 0.4 + q * 3, t * 0.4 + q * 3 + 2.2, WHT, 0.7f * k);
        }
    }
    /** 붕권이 꽂힘: 큰 흰 섬광 + 주먹 방향으로 겹겹이 퍼지는 충격 고리 + 사방 속도선 */
    static final class Impact extends Fx {
        final Vec3d c, d, u, v; final double rad;
        Impact(Vec3d c, Vec3d d, double rad) {
            super(18); this.c = c; this.d = d.normalize(); this.rad = rad;
            Vec3d up = Math.abs(this.d.y) > 0.95 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0);
            u = this.d.crossProduct(up).normalize(); v = this.d.crossProduct(u).normalize();
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta;
            if (t < 5) blob(vc, m, c, (float) (rad * (1.6 + t * 0.5)), WHT, 0.95f * (1 - t / 5));
            for (int q = 0; q < 3; q++) {
                float tq = t - q * 1.5f;
                if (tq < 0 || tq > 12) continue;
                double r = rad * (0.3 + tq * 0.22) * (1 + q * 0.25);
                FxShapes.bandRing(vc, m, c.add(d.multiply(0.25 + q * 0.7 + tq * 0.08)), u, v, r, rad * 0.18, WHT, 0.85f * (1 - tq / 12), 32);
            }
            for (int q = 0; q < 18; q++) {
                double a = q * Math.PI * 2 / 18 + q * 0.3;
                Vec3d dir = u.multiply(Math.cos(a)).add(v.multiply(Math.sin(a)));
                double s0 = rad * (0.6 + t * 0.35), s1 = s0 + rad * (0.9 + (q % 3) * 0.4);
                if (t < 10) streak(vc, m, c.add(dir.multiply(s1)), c.add(dir.multiply(s0)), 0.09f, WHT, 0.8f * (1 - t / 10));
            }
        }
    }
    /** 박힌 자리의 구덩이 (벽이든 땅이든, n = 면의 바깥 방향): 검은 구멍 + 사방 금 + 둘레 부스러기 */
    static final class Crater extends Fx {
        final Vec3d c, n, u, v; final double rad; final long seed; final List<List<Vec3d>> cracks = new ArrayList<>();
        Crater(Vec3d c, Vec3d n, double rad, int life, int seed) {
            super(Math.max(40, life)); this.n = n.normalize(); this.c = c.add(this.n.multiply(0.04)); this.rad = rad; this.seed = seed;
            Vec3d up = Math.abs(this.n.y) > 0.95 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0);
            u = this.n.crossProduct(up).normalize(); v = this.n.crossProduct(u).normalize();
            Random q = new Random(seed);
            for (int k = 0; k < 14; k++) {
                double a = Math.PI * 2 * k / 14 + q.nextDouble() * 0.3, len = rad * (0.8 + q.nextDouble() * 0.9);
                List<Vec3d> pts = new ArrayList<>();
                for (int s = 0; s <= 6; s++) {
                    double aa = a + (q.nextDouble() - 0.5) * 0.45, rr = rad * 0.35 + (len - rad * 0.35) * s / 6;
                    pts.add(this.c.add(u.multiply(Math.cos(aa) * rr)).add(v.multiply(Math.sin(aa) * rr)));
                }
                cracks.add(pts);
            }
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 0.5f, ttl, 40), g = Math.min(1, t / 3f);
            Random q = new Random(seed);
            int seg = 14;
            double[] rr = new double[seg];
            for (int i = 0; i < seg; i++) rr[i] = rad * 0.45 * (0.75 + q.nextDouble() * 0.45) * g;
            for (int i = 0; i < seg; i++) {   // 검은 구멍
                double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
                Vec3d e0 = c.add(u.multiply(Math.cos(a0) * rr[i])).add(v.multiply(Math.sin(a0) * rr[i]));
                Vec3d e1 = c.add(u.multiply(Math.cos(a1) * rr[(i + 1) % seg])).add(v.multiply(Math.sin(a1) * rr[(i + 1) % seg]));
                quad(vc, m, c, e0, e1, e1, 0.05f, 0.05f, 0.06f, 0.95f * k, 0.9f * k, 0.9f * k, 0.9f * k);
                Vec3d o0 = c.add(u.multiply(Math.cos(a0) * rr[i] * 1.35)).add(v.multiply(Math.sin(a0) * rr[i] * 1.35));
                Vec3d o1 = c.add(u.multiply(Math.cos(a1) * rr[(i + 1) % seg] * 1.35)).add(v.multiply(Math.sin(a1) * rr[(i + 1) % seg] * 1.35));
                quad(vc, m, e0, e1, o1, o0, 0.2f, 0.19f, 0.18f, 0.8f * k, 0.8f * k, 0.2f * k, 0.2f * k);   // 테두리 그늘
            }
            for (List<Vec3d> cr : cracks) {
                int nn = Math.max(2, (int) (cr.size() * g));
                for (int i = 0; i + 1 < nn; i++) {
                    Vec3d a = cr.get(i), b = cr.get(i + 1), dd = b.subtract(a), s = dd.crossProduct(n);
                    if (s.lengthSquared() < 1e-9) continue;
                    s = s.normalize().multiply(0.05 * (1 - i / 7.0));
                    quad(vc, m, a.subtract(s), a.add(s), b.add(s), b.subtract(s), 0.1f, 0.1f, 0.11f, 0.9f * k, 0.9f * k, 0.9f * k, 0.9f * k);
                }
            }
        }
    }



    // ───────── 체술 '주먹뿐': 가슴의 검은 상처 (참고 영상 — 가슴에 뚫린 검은 구멍에서 붉은 금이 번지고 붉은 거품이 떠오름) ─────────
    static final class HeartWound extends Fx {
        final int id; final double[][] bub = new double[7][];
        HeartWound(int id, int life) {
            super(Math.max(6, life)); this.id = id;
            for (int k = 0; k < bub.length; k++) bub[k] = new double[]{R.nextDouble() * Math.PI * 2, 0.35 + R.nextDouble() * 0.35, R.nextDouble(), 0.04 + R.nextDouble() * 0.06};
        }
        Vec3d[] frame(Entity e) {
            float by = e instanceof net.minecraft.entity.LivingEntity le ? net.minecraft.util.math.MathHelper.lerp(delta, le.prevBodyYaw, le.bodyYaw) : e.getYaw();
            double yr = Math.toRadians(by);
            Vec3d f = new Vec3d(-Math.sin(yr), 0, Math.cos(yr)), r = new Vec3d(-Math.cos(yr), 0, -Math.sin(yr));
            Vec3d c = e.getLerpedPos(delta).add(0, 1.12, 0).add(f.multiply(0.2));
            return new Vec3d[]{c, f, r};
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            Entity e = w.getEntityById(id);
            if (e == null || e.isInvisible()) return;
            float t = age + delta, k = fade(t, 2, ttl, 3);
            Vec3d[] fr = frame(e); Vec3d c = fr[0], r = fr[2], up = new Vec3d(0, 1, 0);
            double rad = 0.13 + 0.02 * Math.sin(t * 0.35);
            int n = 10;
            for (int i = 0; i < n; i++) {   // 검은 구멍 (가슴 면 위)
                double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n, w0 = rad * (0.85 + 0.25 * Math.sin(i * 2.3)), w1 = rad * (0.85 + 0.25 * Math.sin((i + 1) * 2.3));
                quad(vc, m, c, c.add(r.multiply(Math.cos(a0) * w0)).add(up.multiply(Math.sin(a0) * w0)), c.add(r.multiply(Math.cos(a1) * w1)).add(up.multiply(Math.sin(a1) * w1)),
                        c.add(r.multiply(Math.cos(a1) * w1)).add(up.multiply(Math.sin(a1) * w1)), 0.02f, 0f, 0.02f, 0.95f * k, 0.95f * k, 0.95f * k, 0.95f * k);
            }
            Random q = new Random(id * 31L);
            for (int v = 0; v < 6; v++) {   // 검은 핏줄
                double a = q.nextDouble() * Math.PI * 2, len = 0.18 + q.nextDouble() * 0.14;
                List<Vec3d> pts = bolt(c, c.add(r.multiply(Math.cos(a) * len)).add(up.multiply(Math.sin(a) * len)), 0.025, 2, q);
                line(vc, m, pts, 0.035, 0.01, BLK, 0.85f * k);
            }
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            Entity e = w.getEntityById(id);
            if (e == null || e.isInvisible()) return;
            float t = age + delta, k = fade(t, 2, ttl, 3), pulse = 0.6f + 0.4f * (float) Math.sin(t * 0.35);
            Vec3d[] fr = frame(e); Vec3d c = fr[0], r = fr[2], up = new Vec3d(0, 1, 0);
            FxShapes.bandRing(vc, m, c, r, up, 0.16, 0.06, CRIM, 0.8f * k * pulse, 16);
            blob(vc, m, c, 0.22f * pulse, CRIM, 0.5f * k);
            Random q = new Random(id * 31L + 7);
            for (int v = 0; v < 5; v++) {   // 붉은 금
                double a = q.nextDouble() * Math.PI * 2, len = 0.2 + q.nextDouble() * 0.15;
                List<Vec3d> pts = bolt(c.add(r.multiply(Math.cos(a) * 0.12)).add(up.multiply(Math.sin(a) * 0.12)), c.add(r.multiply(Math.cos(a) * len)).add(up.multiply(Math.sin(a) * len)), 0.02, 2, q);
                line(vc, m, pts, 0.02, 0.006, CRIM, 0.8f * k * pulse);
            }
            Vec3d base = e.getLerpedPos(delta);
            for (double[] b : bub) {   // 몸 둘레로 떠오르는 붉은 거품
                double ph = (t * 0.015 + b[2]) % 1.0;
                Vec3d p = base.add(Math.cos(b[0] + t * 0.02) * b[1], 0.3 + ph * 2.0, Math.sin(b[0] + t * 0.02) * b[1]);
                float al = (float) (0.75 * k * Math.sin(Math.PI * ph));
                FxShapes.disc(vc, m, p, b[3], CRIM, al, 0.2f);
                cring(vc, m, p, b[3], b[3] * 0.25, PINK, al, 0f);
            }
            for (int s = 0; s < 6; s++) {   // 몸을 따라 오르는 옅은 붉은 기운
                double a = s * 1.047 + t * 0.05, ph = (t * 0.05 + s * 0.31) % 1.0;
                Vec3d b = base.add(Math.cos(a) * 0.45, ph * 1.9, Math.sin(a) * 0.45);
                streak(vc, m, b, b.add(0, 0.5, 0), 0.16f, CRIM, (float) (0.35 * k * Math.sin(Math.PI * ph)));
            }
        }
    }

    // ───────── 체술 각성 '주먹뿐': 뜯어낸 십자가 목걸이가 떨어짐 ─────────
    static final class CrossDrop extends Fx {
        Vec3d p, prev, vel; double ground = Double.NaN, spin, swing; final boolean slow;
        CrossDrop(Vec3d c, int seed, boolean slow) {
            super(slow ? 130 : 90); p = prev = c; this.slow = slow; Random q = new Random(seed);
            vel = slow ? new Vec3d(0, 0.01, 0) : new Vec3d(q.nextGaussian() * 0.04, 0.12, q.nextGaussian() * 0.04); spin = q.nextDouble() * 6;
        }
        @Override void tick(ClientWorld w) {
            prev = p;
            if (Double.isNaN(ground)) ground = groundY(w, p);
            if (p.y > ground + 0.05) {
                if (slow) {   // 참고 장면처럼 천천히 (줄이 늘어진 채 흔들리며) — 바닥까지 약 55틱
                    p = p.add(vel); vel = new Vec3d(0, Math.max(-0.03, vel.y - 0.0016), 0); swing += 0.11; spin += 0.04;
                } else { p = p.add(vel); vel = vel.add(0, -0.045, 0); spin += 0.35; }
            }
            if (p.y < ground + 0.05) { p = new Vec3d(p.x, ground + 0.05, p.z); vel = Vec3d.ZERO; }
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            KEEP = true;
            float t = age + delta, k = fade(t, 1, ttl, 15);
            Vec3d c = prev.lerp(p, delta);
            boolean down = vel == Vec3d.ZERO;
            double tilt = slow && !down ? Math.sin(swing) * 0.35 : 0;
            Vec3d u = down ? new Vec3d(Math.cos(spin), 0, Math.sin(spin)) : new Vec3d(Math.sin(tilt) * Math.cos(spin), Math.cos(tilt), Math.sin(tilt) * Math.sin(spin)),
                  r = down ? new Vec3d(-Math.sin(spin), 0, Math.cos(spin)) : new Vec3d(Math.cos(spin), 0, Math.sin(spin));
            if (slow && !down) { u = u.multiply(-1); }   // 참고 장면: 줄에 매달려 거꾸로 떨어짐
            float[] g = {0.95f, 0.72f, 0.25f};
            double sz = slow ? 1.35 : 1.0;
            ribbon(vc, m, c.subtract(u.multiply(0.14 * sz)), c.add(u.multiply(0.1 * sz)), (float) (0.04 * sz), g[0], g[1], g[2], k);
            ribbon(vc, m, c.add(u.multiply(0.03 * sz)).subtract(r.multiply(0.06 * sz)), c.add(u.multiply(0.03 * sz)).add(r.multiply(0.06 * sz)), (float) (0.04 * sz), g[0], g[1], g[2], k);
            List<Vec3d> chain = new ArrayList<>();   // 끊어진 줄
            if (slow && !down) {   // 위로 길게 늘어진 줄 (흔들림)
                for (int i = 0; i <= 10; i++) { double s0 = i / 10.0; chain.add(c.subtract(u.multiply(0.12 + s0 * 0.5)).add(r.multiply(Math.sin(swing * 1.3 + s0 * 3) * 0.05 * s0))); }
            } else {
                for (int i = 0; i <= 8; i++) { double a = i / 8.0 * Math.PI; chain.add(c.add(u.multiply(0.1 + Math.sin(a) * 0.12)).add(r.multiply(Math.cos(a) * 0.09))); }
            }
            line(vc, m, chain, 0.012, 0.012, new float[]{0.75f, 0.75f, 0.78f}, k);
            KEEP = false;
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta;
            if (t < 25) blob(vc, m, prev.lerp(p, delta), 0.12f, GOLD_, 0.6f * (1 - t / 25));
        }
    }

    // ───────── 타락: 몸의 성흔 (참고: FGO 라스푸틴 — 맨 가슴 · 등에 새겨진 붉은 문양에서 검은 피가 흐르고, 피가 기름처럼 타오름) ─────────
    static final class Stigma extends Fx {
        final int id; final double[][] emb = new double[8][];
        Stigma(int id, int life) {
            super(Math.max(6, life)); this.id = id;
            for (int k = 0; k < emb.length; k++) emb[k] = new double[]{R.nextDouble() * Math.PI * 2, 0.3 + R.nextDouble() * 0.3, R.nextDouble(), 0.03 + R.nextDouble() * 0.04};
        }
        /** 몸 기준점: [발, 앞, 오른쪽] (몸통 방향) */
        private Vec3d[] frame(Entity e) {
            float by = e instanceof net.minecraft.entity.LivingEntity le ? net.minecraft.util.math.MathHelper.lerp(delta, le.prevBodyYaw, le.bodyYaw) : e.getYaw();
            double yr = Math.toRadians(by);
            return new Vec3d[]{e.getLerpedPos(delta).add(0, e.isInSneakingPose() ? -0.3 : 0, 0), new Vec3d(-Math.sin(yr), 0, Math.cos(yr)), new Vec3d(-Math.cos(yr), 0, -Math.sin(yr))};
        }
        private static boolean firstPerson(Entity e) {
            net.minecraft.client.MinecraftClient c = net.minecraft.client.MinecraftClient.getInstance();
            return e == c.getCameraEntity() && c.options.getPerspective().isFirstPerson();
        }
        /** 몸통 겉면 위의 점 (x 오른쪽 −0.25~0.25, y 높이, side +1 = 가슴 / −1 = 등) */
        private static Vec3d on(Vec3d[] fr, double x, double y, int side) { return fr[0].add(0, y, 0).add(fr[2].multiply(x * side)).add(fr[1].multiply(0.135 * side)); }
        private static List<Vec3d> path(Vec3d[] fr, int side, double... xy) { List<Vec3d> l = new ArrayList<>(); for (int i = 0; i + 1 < xy.length; i += 2) l.add(on(fr, xy[i], xy[i + 1], side)); return l; }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            Entity e = w.getEntityById(id);
            if (e == null || e.isInvisible()) return;
            float t = age + delta, k = fade(t, 3, ttl, 3), pulse = 0.65f + 0.35f * (float) Math.sin(t * 0.18);
            Vec3d[] fr = frame(e);
            if (!firstPerson(e)) {
                float al = 0.9f * k * pulse;
                // 가슴: 가운데 고리 + 고리에서 뻗는 가시 + 어깨에서 허리로 내려오는 V + 허리띠
                List<Vec3d> ring = new ArrayList<>();
                for (int i = 0; i <= 14; i++) { double a = Math.PI * 2 * i / 14; ring.add(on(fr, Math.cos(a) * 0.065, 1.27 + Math.sin(a) * 0.065, 1)); }
                line(vc, m, ring, 0.018, 0.018, CRIM, al);
                for (int sd = -1; sd <= 1; sd += 2) {
                    line(vc, m, path(fr, 1, sd * 0.21, 1.48, sd * 0.13, 1.3, sd * 0.07, 1.08, 0, 0.86), 0.02, 0.012, CRIM, al);
                    line(vc, m, path(fr, 1, sd * 0.065, 1.27, sd * 0.17, 1.34, sd * 0.23, 1.33), 0.014, 0.004, CRIM, al);
                    line(vc, m, path(fr, 1, sd * 0.05, 1.21, sd * 0.12, 1.13, sd * 0.2, 1.12), 0.012, 0.004, CRIM, al * 0.8f);
                    // 등: 등뼈에서 위로 갈라지는 갈매기 무늬 셋
                    for (int c = 0; c < 3; c++) { double y = 1.38 - c * 0.15; line(vc, m, path(fr, -1, 0, y, sd * 0.1, y + 0.07, sd * 0.2, y + 0.06), 0.016, 0.006, CRIM, al * (1 - c * 0.15f)); }
                }
                line(vc, m, path(fr, 1, -0.24, 0.87, -0.08, 0.84, 0.08, 0.84, 0.24, 0.87), 0.016, 0.016, CRIM, al * 0.8f);
                line(vc, m, path(fr, -1, 0, 1.48, 0, 0.86), 0.018, 0.012, CRIM, al);
                blob(vc, m, on(fr, 0, 1.27, 1), 0.16f * pulse, CRIM, 0.35f * k);
            }
            Vec3d base = fr[0];
            for (double[] b : emb) {   // 피가 기름처럼 타올라 몸 둘레로 오르는 불티
                double ph = (t * 0.02 + b[2]) % 1.0;
                Vec3d p = base.add(Math.cos(b[0] + t * 0.03) * b[1], 0.15 + ph * 2.1, Math.sin(b[0] + t * 0.03) * b[1]);
                FxShapes.disc(vc, m, p, b[3], CRIM, (float) (0.7 * k * Math.sin(Math.PI * ph)), 0.2f);
            }
            for (int s = 0; s < 8; s++) {   // 발치에서 핥아 오르는 붉은 불길
                double a = s * 0.785 + t * 0.04, ph = (t * 0.07 + s * 0.27) % 1.0;
                Vec3d b = base.add(Math.cos(a) * 0.38, ph * 0.7, Math.sin(a) * 0.38);
                streak(vc, m, b, b.add(0, 0.35, 0), 0.14f, CRIM, (float) (0.4 * k * Math.sin(Math.PI * ph)));
            }
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            Entity e = w.getEntityById(id);
            if (e == null || e.isInvisible() || firstPerson(e)) return;
            float t = age + delta, k = fade(t, 3, ttl, 3);
            Vec3d[] fr = frame(e);
            for (int d = 0; d < 4; d++) {   // 가슴의 고리 · 무늬에서 흘러내리는 검은 피
                double x = (d - 1.5) * 0.05, ph = (t * 0.03 + d * 0.29) % 1.0, y0 = 1.22 - d % 2 * 0.06;
                Vec3d a = on(fr, x, y0, 1).add(fr[1].multiply(0.01)), b = on(fr, x, y0 - 0.08 - ph * 0.3, 1).add(fr[1].multiply(0.01));
                line(vc, m, List.of(a, b), 0.014, 0.022, BLK, 0.9f * k);
            }
        }
    }

    // ───────── 피의 날개 (타락 각성, 받은 그림): 등 뒤로 크게 펼쳐지는 붉은 피의 막 — 검은 진흙 줄기가 흘러내리고 바깥 가장자리는 보랏빛, 아래로 분홍 불티 ─────────
    static final class BloodWing extends Fx {
        final int id; final double[][] streaks = new double[18][], motes = new double[24][];
        BloodWing(int id, int life) {
            super(Math.max(20, life)); this.id = id;
            for (int k = 0; k < streaks.length; k++) streaks[k] = new double[]{k % 2 == 0 ? 1 : -1, 0.08 + R.nextDouble() * 0.9, R.nextDouble(), 0.03 + R.nextDouble() * 0.05};
            for (int k = 0; k < motes.length; k++) motes[k] = new double[]{(R.nextDouble() - 0.5) * 4, R.nextDouble(), (R.nextDouble() - 0.5) * 1.5, 0.03 + R.nextDouble() * 0.05};
        }
        private Vec3d[] frame(Entity e) {
            float by = e instanceof net.minecraft.entity.LivingEntity le ? net.minecraft.util.math.MathHelper.lerp(delta, le.prevBodyYaw, le.bodyYaw) : e.getYaw();
            double yr = Math.toRadians(by);
            return new Vec3d[]{e.getLerpedPos(delta), new Vec3d(-Math.sin(yr), 0, Math.cos(yr)), new Vec3d(-Math.cos(yr), 0, -Math.sin(yr))};
        }
        /** 날개 면 위의 점: sd 오른쪽 +1 / 왼쪽 −1, u 등에서 바깥 (0~1), v 위에서 아래 (0~1), grow 펼쳐진 정도 */
        private static Vec3d at(Vec3d[] fr, int sd, double u, double v, double grow, double t) {
            double span = 0.25 + 2.4 * u * grow, top = 1.55 + 1.35 * Math.sin(Math.PI * Math.min(1, u * 0.85)) * grow;
            double len = (1.3 + 1.0 * u) * (0.4 + 0.6 * grow), y = top - v * len;
            double back = -0.3 - 0.55 * u - 0.15 * v + 0.06 * Math.sin(t * 0.08 + u * 3 + v * 2);
            return fr[0].add(0, Math.max(0.05, y), 0).add(fr[2].multiply(sd * span)).add(fr[1].multiply(back));
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            Entity e = w.getEntityById(id);
            if (e == null || e.isInvisible()) return;
            KEEP = true;
            float t = age + delta, k = fade(t, 1, ttl, 20);
            double grow = Math.min(1, t / 18.0);
            grow = 1 - (1 - grow) * (1 - grow);
            Vec3d[] fr = frame(e);
            int nu = 9, nv = 7;
            for (int sd = -1; sd <= 1; sd += 2) for (int i = 0; i < nu; i++) for (int j = 0; j < nv; j++) {
                double u0 = (double) i / nu, u1 = (double) (i + 1) / nu, v0 = (double) j / nv, v1 = (double) (j + 1) / nv;
                float r0 = 0.9f - (float) v0 * 0.35f, r1 = 0.9f - (float) v1 * 0.35f;
                float a0 = (float) (0.78 * k * (1 - v0 * 0.55)), a1 = (float) (0.78 * k * (1 - v1 * 0.55));
                quad(vc, m, at(fr, sd, u0, v0, grow, t), at(fr, sd, u1, v0, grow, t), at(fr, sd, u1, v1, grow, t), at(fr, sd, u0, v1, grow, t),
                        r0, 0.04f, 0.08f, a0, a0, a1, a1);
            }
            for (double[] st : streaks) {   // 흘러내리는 검은 진흙 줄기
                double ph = (t * 0.012 + st[2]) % 1.0;
                List<Vec3d> l = new ArrayList<>();
                for (int q = 0; q <= 6; q++) { double vv = Math.min(1, ph * 0.5 + q * 0.12); l.add(at(fr, (int) st[0], st[1] + 0.03 * Math.sin(q + t * 0.05), vv, grow, t).add(fr[1].multiply(-0.02))); }
                line(vc, m, l, st[3], st[3] * 0.4, BLK, 0.85f * k);
            }
            KEEP = false;
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            Entity e = w.getEntityById(id);
            if (e == null || e.isInvisible()) return;
            float t = age + delta, k = fade(t, 1, ttl, 20);
            double grow = Math.min(1, t / 18.0);
            grow = 1 - (1 - grow) * (1 - grow);
            Vec3d[] fr = frame(e);
            float[] violet = {0.75f, 0.3f, 1f};
            for (int sd = -1; sd <= 1; sd += 2) {   // 바깥 가장자리 보랏빛 · 붉은 빛
                List<Vec3d> rim = new ArrayList<>(), side = new ArrayList<>();
                for (int q = 0; q <= 12; q++) { rim.add(at(fr, sd, q / 12.0, 0, grow, t)); side.add(at(fr, sd, 1, q / 12.0, grow, t)); }
                line(vc, m, rim, 0.07, 0.03, violet, 0.6f * k);
                line(vc, m, side, 0.05, 0.02, violet, 0.45f * k);
                blob(vc, m, at(fr, sd, 0.5, 0.35, grow, t), 0.9f, CRIM, 0.25f * k);
            }
            Vec3d base = fr[0];
            for (double[] mo : motes) {   // 아래로 흩날리는 분홍 불티
                double ph = (t * 0.01 + mo[1]) % 1.0;
                Vec3d p = base.add(fr[2].multiply(mo[0])).add(fr[1].multiply(mo[2])).add(0, 0.1 + ph * 1.2, 0);
                FxShapes.disc(vc, m, p, mo[3], PINK, (float) (0.8 * k * Math.sin(Math.PI * ph)), 0.2f);
            }
        }
    }

    // ───────── 붉은 잔상 (타락 돌진): 지나간 자리에 몸 높이로 길게 남는 붉은 줄 ─────────
    static final class DashTrail extends Fx {
        final Vec3d a, b; final double[][] lines = new double[11][];
        DashTrail(Vec3d a, Vec3d b, int life, int seed) {
            super(Math.max(4, life)); this.a = a; this.b = b;
            Random q = new Random(seed);
            for (int i = 0; i < lines.length; i++) lines[i] = new double[]{0.15 + q.nextDouble() * 1.75, (q.nextDouble() - 0.5) * 0.7, 0.3 + q.nextDouble() * 0.7, 0.04 + q.nextDouble() * 0.08};
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 0.5f, ttl, ttl * 0.7f);
            Vec3d d = b.subtract(a); double len = d.length();
            if (len < 0.1) return;
            Vec3d dir = d.multiply(1 / len), side = new Vec3d(-dir.z, 0, dir.x);
            for (double[] l : lines) {   // 끝(도착)에 가까울수록 진함 — 뒤쪽은 먼저 사라짐
                double from = Math.min(1, t / ttl * 1.4) * (1 - l[2]);
                Vec3d p0 = a.add(d.multiply(from)).add(0, l[0], 0).add(side.multiply(l[1])), p1 = b.add(0, l[0], 0).add(side.multiply(l[1] * 0.4));
                streak(vc, m, p0, p1, (float) l[3], CRIM, 0.7f * k);
                streak(vc, m, p0.lerp(p1, 0.5), p1, (float) (l[3] * 0.4), PINK, 0.6f * k);
            }
            blob(vc, m, b.add(0, 1.0, 0), 0.45f, CRIM, 0.4f * k);
        }
    }

    // ───────── 벗어 던진 웃옷 (각성 컷신): 등 뒤 어깨 높이에서 늘어진 채 떨어져 발치에 구겨져 쌓임 ─────────
    static final class CoatDrop extends Fx {
        final Vec3d top0, back, side; final long seed; double ground = Double.NaN;
        CoatDrop(Vec3d top, double yaw, int seed) {
            super(520); this.top0 = top; this.seed = seed;
            double yr = Math.toRadians(yaw);
            back = new Vec3d(Math.sin(yr), 0, -Math.cos(yr)); side = new Vec3d(-Math.cos(yr), 0, -Math.sin(yr));
        }
        @Override void tick(ClientWorld w) { if (Double.isNaN(ground)) ground = groundY(w, top0); }
        /** 천 위의 점: s = 위에서부터 길이 (0~L), x = 옆 (-1~1) */
        private Vec3d at(double t, double s, double x) {
            double L = 1.05, fall = Math.min(top0.y - ground - 0.02, 0.5 * 0.0025 * t * t + 0.012 * t), top = top0.y - fall;
            double hang = top - ground - 0.03;   // 바닥까지 남은 높이
            double wob = Math.sin(t * 0.35 + s * 4 + x) * 0.04 * Math.max(0, 1 - t / 40);
            double halfW = 0.36 + s * 0.08;
            Vec3d base = top0.add(side.multiply(x * halfW));
            if (s <= hang) return new Vec3d(base.x, top - s, base.z).add(back.multiply(0.05 + wob + s * 0.12));
            double lie = s - hang;   // 바닥에 닿은 만큼은 뒤로 눕혀 쌓임 (구김)
            Vec3d g = new Vec3d(base.x, ground + 0.03 + Math.abs(Math.sin(lie * 9 + x * 2)) * 0.05, base.z);
            return g.add(back.multiply(0.05 + hang * 0.12 + lie * 0.85));
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            if (Double.isNaN(ground)) return;
            KEEP = true;
            float t = age + delta, k = fade(t, 1, ttl, 20);
            int ns = 8, nx = 4;
            for (int i = 0; i < ns; i++) for (int j = 0; j < nx; j++) {
                double s0 = 1.05 * i / ns, s1 = 1.05 * (i + 1) / ns, x0 = -1 + 2.0 * j / nx, x1 = -1 + 2.0 * (j + 1) / nx;
                float sh = 0.07f + 0.05f * (float) ((i + j) % 2) + (float) (0.03 * Math.sin(i * 1.7 + j));
                quad(vc, m, at(t, s0, x0), at(t, s0, x1), at(t, s1, x1), at(t, s1, x0), sh, sh * 0.85f, sh * 1.1f, 0.97f * k, 0.97f * k, 0.97f * k, 0.97f * k);
            }
            KEEP = false;
        }
    }

    // ───────── 각성 컷신 배경: 주위 멀리 붉은 · 분홍 빛 연기가 천천히 일렁임 (참고 장면의 분홍 배경) ─────────
    static final class Backdrop extends Fx {
        final Vec3d c; final double[][] puffs;
        Backdrop(Vec3d c, int life, int seed) {
            super(Math.max(20, life)); this.c = c;
            Random q = new Random(seed); puffs = new double[46][];
            for (int i = 0; i < puffs.length; i++) puffs[i] = new double[]{q.nextDouble() * Math.PI * 2, 5.5 + q.nextDouble() * 3.5, 0.2 + q.nextDouble() * 4.5, 1.6 + q.nextDouble() * 2.2, q.nextDouble() * 6.28, q.nextInt(3)};
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = fade(t, 30, ttl, 20);
            for (double[] b : puffs) {
                double a = b[0] + t * 0.0012, r = b[1] + Math.sin(t * 0.02 + b[4]) * 0.4;
                Vec3d p = c.add(Math.cos(a) * r, b[2] + Math.sin(t * 0.015 + b[4]) * 0.3, Math.sin(a) * r);
                float[] col = b[5] == 0 ? PINK : b[5] == 1 ? CRIM : new float[]{0.85f, 0.25f, 0.55f};
                float al = (float) (0.16 * k * (0.7 + 0.3 * Math.sin(t * 0.05 + b[4])));
                disc(vc, m, p, b[3] * (1 + 0.08 * Math.sin(t * 0.03 + b[4])), col, al, 0f);
            }
        }
    }

    // ───────── 화면 핏자국 (HUD) ─────────
    private record Blot(float x, float y, float r, long seed, long at) {}
    private static final List<Blot> BLOTS = new ArrayList<>();
    static void screen(int n) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return;
        long now = mc.world.getTime();
        synchronized (BLOTS) { for (int q = 0; q < n; q++) BLOTS.add(new Blot(R.nextFloat(), R.nextFloat() * 0.9f, 0.025f + R.nextFloat() * 0.06f, R.nextLong(), now)); }
    }
    static void drawScreen(DrawContext ctx, float td) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return;
        if (Cutscene.active()) { synchronized (BLOTS) { BLOTS.clear(); } return; }   // 컷신엔 화면 핏자국 없음 (몸을 가림)
        long now = mc.world.getTime();
        int W = ctx.getScaledWindowWidth(), H = ctx.getScaledWindowHeight();
        synchronized (BLOTS) {
            BLOTS.removeIf(b -> now - b.at() > 40);
            for (Blot b : BLOTS) {
                float age = now - b.at() + td, al = Math.max(0, Math.min(1, (40 - age) / 18f));
                int a = (int) (al * 215), r = (int) (b.r() * H), cx = (int) (b.x() * W), cy = (int) (b.y() * H);
                int col = (a << 24) | (105 << 16) | (4 << 8) | 10;
                Random q = new Random(b.seed());
                for (int yy = -r; yy <= r; yy++) {   // 울퉁불퉁한 원
                    int half = (int) (Math.sqrt(Math.max(0, r * r - yy * yy)) * (0.8 + 0.25 * Math.sin(yy * 0.7 + b.seed() % 7)));
                    ctx.fill(cx - half, cy + yy, cx + half, cy + yy + 1, col);
                }
                for (int d = 0; d < 3; d++) {   // 흘러내림
                    int dx = cx + (int) ((q.nextFloat() - 0.5f) * r * 1.2f), len = (int) (r * (0.5f + q.nextFloat()) + age * 0.6f);
                    ctx.fill(dx - 1, cy, dx + 1, cy + len, col);
                }
                for (int s = 0; s < 6; s++) {   // 튄 방울
                    double ang = q.nextDouble() * Math.PI * 2, dist = r * (1.2 + q.nextDouble() * 1.2);
                    int sx = cx + (int) (Math.cos(ang) * dist), sy = cy + (int) (Math.sin(ang) * dist), sr = 1 + q.nextInt(3);
                    ctx.fill(sx - sr, sy - sr, sx + sr, sy + sr, col);
                }
            }
        }
    }
}
