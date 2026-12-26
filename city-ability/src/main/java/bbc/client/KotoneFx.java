package bbc.client;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static bbc.client.FxShapes.billboard;
import static bbc.client.UltimateFx.*;

/**
 * 코토네 이펙트 (서버 job/kotone/KtFx): 파티클 대신 세상 속 도형으로.
 *  khearts 하트가 퐁 터져 흔들리며 떠오름 (흰 테두리 + 분홍 속 + 빛 한 점) · kshot 날아가는 하트 탄 + 반짝 꼬리 ·
 *  kspot 위에서 내리꽂는 스포트라이트 (빛 원뿔 + 바닥 원)
 */
final class KotoneFx {
    private KotoneFx() {}

    static final float[] PINK = {1f, 0.45f, 0.68f}, HOT = {1f, 0.3f, 0.55f}, W = {1f, 1f, 1f}, SPOT = {1f, 0.95f, 0.78f};

    static UltimateFx.Fx make(String k, String[] a) {
        return switch (k) {
            case "khearts" -> new Hearts(v(a, 0), Integer.parseInt(a[3]), d(a, 4), Integer.parseInt(a[5]));
            case "kshot" -> new Shot(v(a, 0), v(a, 3), Integer.parseInt(a[6]));
            case "kspot" -> new Spot(v(a, 0), d(a, 3), Integer.parseInt(a[4]));
            default -> null;
        };
    }
    private static double d(String[] a, int k) { return Double.parseDouble(a[k]); }
    private static Vec3d v(String[] a, int k) { return new Vec3d(d(a, k), d(a, k + 1), d(a, k + 2)); }

    /** 하트 윤곽 (단위: 높이 ≈ 1, 가운데 0) */
    static final double[][] HEART = new double[28][];
    static {
        for (int i = 0; i < HEART.length; i++) {
            double t = Math.PI * 2 * i / HEART.length;
            double x = 16 * Math.pow(Math.sin(t), 3), y = 13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t);
            HEART[i] = new double[]{x / 32.0, (y + 2.5) / 30.0};
        }
    }

    /** 카메라를 보는 하트 한 개: 흰 테두리 → 분홍 속 → 왼쪽 위 빛 */
    static void heart(VertexConsumer vc, Matrix4f m, Vec3d c, double size, double rot, float[] col, float al) {
        if (al <= 0.01f || size <= 0.005) return;
        Vec3d[] b = billboard(c);
        Vec3d toCam = cam.subtract(c).normalize();
        double cs = Math.cos(rot), sn = Math.sin(rot);
        for (int pass = 0; pass < 2; pass++) {
            double s = size * (pass == 0 ? 1.22 : 1.0);
            Vec3d o = c.add(toCam.multiply(pass * 0.01));
            float[] cc = pass == 0 ? W : col;
            float a = pass == 0 ? al * 0.9f : al;
            Vec3d prev = null, first = null;
            for (double[] q : HEART) {
                double x = q[0] * cs - q[1] * sn, y = q[0] * sn + q[1] * cs;
                Vec3d pt = o.add(b[0].multiply(x * s)).add(b[1].multiply(y * s));
                if (prev != null) quad(vc, m, o, prev, pt, pt, cc[0], cc[1], cc[2], a, a, a, a);
                else first = pt;
                prev = pt;
            }
            if (prev != null) quad(vc, m, o, prev, first, first, cc[0], cc[1], cc[2], a, a, a, a);
        }
    }

    // ───────── 하트 여럿 ─────────
    static final class Hearts extends UltimateFx.Fx {
        final List<double[]> hs = new ArrayList<>();   // x y z vx vy vz size rot spin delay
        final double size;
        Hearts(Vec3d c, int n, double size, int seed) {
            super(18);
            this.size = size;
            Random r = new Random(seed);
            for (int i = 0; i < Math.max(1, n); i++) {
                double a = r.nextDouble() * Math.PI * 2, sp = 0.03 + r.nextDouble() * 0.05;
                hs.add(new double[]{c.x, c.y, c.z, Math.cos(a) * sp, 0.06 + r.nextDouble() * 0.06, Math.sin(a) * sp,
                        size * (0.7 + r.nextDouble() * 0.6), (r.nextDouble() - 0.5) * 0.6, (r.nextDouble() - 0.5) * 0.2, r.nextInt(3)});
            }
        }
        @Override void tick(ClientWorld w) {
            for (double[] h : hs) {
                if (age < h[9]) continue;
                h[0] += h[3]; h[1] += h[4]; h[2] += h[5];
                h[3] *= 0.86; h[5] *= 0.86; h[4] = h[4] * 0.88 + 0.004;   // 금방 느려지고 천천히 떠오름
            }
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            for (double[] h : hs) {
                float t = age + delta - (float) h[9];
                if (t < 0) continue;
                float life = t / (ttl - (float) h[9]);
                double pop = t < 2 ? t / 2 * 1.25 : t < 4 ? 1.25 - (t - 2) / 2 * 0.25 : 1.0;   // 퐁: 커졌다가 자리
                float al = (float) Math.max(0, Math.min(1, (1 - life) / 0.45));
                Vec3d c = new Vec3d(h[0] + h[3] * delta, h[1] + h[4] * delta, h[2] + h[5] * delta);
                heart(vc, m, c, h[6] * pop, h[7] + Math.sin(t * 0.5) * 0.25 + h[8] * t, PINK, 0.92f * al);
            }
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            for (double[] h : hs) {
                float t = age + delta - (float) h[9];
                if (t < 0) continue;
                float k = Math.max(0, 1 - t / (ttl - (float) h[9]));
                Vec3d[] b = billboard(new Vec3d(h[0], h[1], h[2]));
                Vec3d c = new Vec3d(h[0], h[1], h[2]).add(b[0].multiply(-h[6] * 0.18)).add(b[1].multiply(h[6] * 0.2));
                blob(vc, m, c, (float) (h[6] * 0.14), W, 0.7f * k);
            }
        }
    }

    // ───────── 하트 탄 ─────────
    static final class Shot extends UltimateFx.Fx {
        final Vec3d a, b; final int fly; final List<Vec3d> trail = new ArrayList<>();
        Shot(Vec3d a, Vec3d b, int fly) { super(Math.max(2, fly) + 5); this.a = a; this.b = b; this.fly = Math.max(2, fly); }
        Vec3d at(float t) { double x = Math.min(1, t / fly); x = 1 - (1 - x) * (1 - x); return a.add(b.subtract(a).multiply(x)); }
        @Override void tick(ClientWorld w) { trail.add(at(age)); if (trail.size() > 6) trail.remove(0); }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta;
            if (t > fly + 1) return;
            heart(vc, m, at(t), 0.42, Math.sin(t * 0.9) * 0.2, HOT, 1f);
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = t <= fly ? 1f : Math.max(0, 1 - (t - fly) / 5f);
            Vec3d prev = null;
            int i = 0;
            for (Vec3d q : trail) {
                float f = (i + 1) / (float) trail.size();
                if (prev != null) streak(vc, m, prev, q, (float) (0.12 * f), PINK, 0.55f * f * k);
                prev = q; i++;
            }
            if (t <= fly + 1) blob(vc, m, at(t), 0.32f, PINK, 0.55f);
        }
    }

    // ───────── 오선 대시 ─────────
    /**
     * 달리는 몸 뒤에 좌우 세 줄씩 남는 빛나는 선: 처음엔 몸 가운데에서 벌어지며 시작해 지나온 길을 따라 휨. 바깥 줄일수록 몸에 가깝게 앞서고,
     * 몸 쪽 끝은 가늘고 옅게 시작해 밝아졌다가 뒤에서 사라짐. 3틱마다 옆에서 음표가 튀어나와 그 자리에 남음
     */
    static final class Staff extends UltimateFx.Fx {
        static final double[] OFF = {0.95, 1.4, 1.9};
        static final int KEEP = 28;
        static final float[] YELLOW = {1f, 0.82f, 0.25f};
        final int id; final List<Vec3d[]> pts = new ArrayList<>(); final Random r = new Random(); int n, idle; Vec3d last;
        Staff(int id) { super(2400); this.id = id; }
        @Override void tick(ClientWorld w) {
            var e = w.getEntityById(id);
            if (e != null && TravelClient.running(id) && idle == 0) {
                Vec3d p = e.getPos();
                if (last != null && p.squaredDistanceTo(last) > 0.0025) {
                    Vec3d d = p.subtract(last).multiply(1, 0, 1);
                    d = d.lengthSquared() < 1e-6 ? Vec3d.fromPolar(0, e.getYaw()) : d.normalize();
                    double open = Math.min(1, n / 4.0);
                    pts.add(new Vec3d[]{p.add(0, 0.14, 0), new Vec3d(-d.z, 0, d.x).multiply(0.25 + 0.75 * Math.sin(open * Math.PI / 2))});
                    if (pts.size() > KEEP) pts.remove(0);
                    if (n % 3 == 1) {
                        int s = n % 2 == 0 ? 1 : -1;
                        add(new Note(p.add(new Vec3d(-d.z, 0, d.x).multiply(s * (1.3 + r.nextDouble() * 1.4))).add(0, 0.5 + r.nextDouble() * 1.5, 0), r));
                    }
                    if (n % 4 == 0) w.playSound(p.x, p.y, p.z, net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), net.minecraft.sound.SoundCategory.PLAYERS, 0.35f, SCALE[(n / 4) % SCALE.length], false);
                    n++;
                }
                last = p;
            } else {   // 멈춤: 뒤에서부터 빠르게 사라짐
                idle++;
                for (int i = 0; i < 2 && !pts.isEmpty(); i++) pts.remove(0);
                if (pts.isEmpty()) age = ttl;
            }
        }
        /** 도 레 미 솔 라 … (다섯 음계 오르내림) */
        static final float[] SCALE = {0.749f, 0.841f, 0.944f, 1.122f, 1.26f, 1.498f, 1.26f, 1.122f};
        float k(int i, int end) {
            float tail = Math.min(1f, (i + 1 - (pts.size() >= KEEP ? delta : 0)) / 9f), head = Math.min(1f, (end - i) / 4f);
            return Math.max(0, tail) * Math.max(0, head);
        }
        /** 가운데가 밝고 가장자리로 옅어지는 띠. 마디마다 굵기 · 밝기가 이어짐 (edge = 가장자리 밝기 비율) */
        void lines(VertexConsumer vc, Matrix4f m, float width, float al, boolean core, float edge) {
            for (int q = 0; q < 3; q++) for (int s = -1; s <= 1; s += 2) {
                int end = pts.size() - 1 - (idle > 0 ? 0 : 3 - q);
                float[] c = core ? W : q == 1 ? YELLOW : PINK;
                Vec3d pa = null, pl = null, pr = null;
                float ka = 0;
                for (int i = 0; i <= end && i < pts.size(); i++) {
                    Vec3d[] t = pts.get(i), t0 = pts.get(Math.max(0, i - 1)), t1 = pts.get(Math.min(pts.size() - 1, i + 1));
                    Vec3d at = t[0].add(t[1].multiply(s * OFF[q])), dir = t1[0].subtract(t0[0]), sd = dir.crossProduct(at.subtract(cam));
                    sd = sd.lengthSquared() < 1e-9 ? t[1].normalize() : sd.normalize();
                    float kk = k(i, end);
                    double w = width * (0.35 + 0.65 * kk) / 2;
                    Vec3d l = at.subtract(sd.multiply(w)), r = at.add(sd.multiply(w));
                    if (pa != null) {
                        quad(vc, m, pl, pa, at, l, c[0], c[1], c[2], al * ka * edge, al * ka, al * kk, al * kk * edge);
                        quad(vc, m, pa, pr, r, at, c[0], c[1], c[2], al * ka, al * ka * edge, al * kk * edge, al * kk);
                    }
                    pa = at; pl = l; pr = r; ka = kk;
                }
            }
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) { lines(vc, m, 0.14f, 0.9f, false, 0.8f); }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) { lines(vc, m, 0.6f, 0.6f, false, 0f); lines(vc, m, 0.09f, 0.8f, true, 0.3f); }
    }
    /** 네온 음표: 퐁 커지며 나타나 천천히 돌며 떠 있다가 사라짐 */
    static final class Note extends UltimateFx.Fx {
        static final float[][] COL = {{0.35f, 1f, 0.25f}, {1f, 0.93f, 0.15f}, {1f, 0.25f, 0.95f}, {0.2f, 0.9f, 1f}, {1f, 0.5f, 0.15f}, {0.4f, 0.5f, 1f}};
        final Vec3d c; final float[] col; final double size, a0, spin, roll;
        Note(Vec3d c, Random r) { super(20 + r.nextInt(8)); this.c = c; col = COL[r.nextInt(COL.length)]; size = 0.5 + r.nextDouble() * 0.35; a0 = r.nextDouble() * 6.283; spin = (r.nextDouble() - 0.5) * 0.35; roll = (r.nextDouble() - 0.5) * 1.0; }
        void draw(VertexConsumer vc, Matrix4f m, double grow, float[] cc, float al) {
            float t = age + delta, k = Math.min(1f, (ttl - t) / 8f);
            if (k <= 0) return;
            double s = size * (t < 2 ? 0.6 * t : t < 4 ? 1.2 - 0.1 * (t - 2) : 1), an = a0 + spin * t, cr = Math.cos(roll + 0.15 * Math.sin(t * 0.4)), sr = Math.sin(roll + 0.15 * Math.sin(t * 0.4));
            Vec3d x0 = new Vec3d(Math.cos(an), 0, Math.sin(an)), y0 = new Vec3d(0, 1, 0), x = x0.multiply(cr).add(y0.multiply(sr)).multiply(s), y = y0.multiply(cr).subtract(x0.multiply(sr)).multiply(s), o = c.add(0, 0.025 * t, 0);
            float a = al * k;
            Vec3d prev = null;
            for (int i = 0; i <= 14; i++) {   // 머리: 기울어진 타원
                double q = Math.PI * 2 * i / 14, ex = Math.cos(q) * (0.30 + grow), ey = Math.sin(q) * (0.20 + grow);
                Vec3d p = o.add(x.multiply(ex * 0.93 - ey * 0.36)).add(y.multiply(ex * 0.36 + ey * 0.93));
                if (prev != null) quad(vc, m, o, prev, p, p, cc[0], cc[1], cc[2], a, a, a, a);
                prev = p;
            }
            bar(vc, m, o, x, y, 0.25, 0.08, 0.25, 1.15, 0.045 + grow, cc, a);   // 기둥
            bar(vc, m, o, x, y, 0.25, 1.13, 0.50, 0.92, 0.075 + grow, cc, a);   // 꼬리
            bar(vc, m, o, x, y, 0.50, 0.92, 0.56, 0.62, 0.055 + grow, cc, a);
        }
        static void bar(VertexConsumer vc, Matrix4f m, Vec3d o, Vec3d x, Vec3d y, double x0, double y0, double x1, double y1, double w, float[] c, float a) {
            double dx = x1 - x0, dy = y1 - y0, l = Math.hypot(dx, dy), nx = -dy / l * w, ny = dx / l * w;
            quad(vc, m, o.add(x.multiply(x0 + nx)).add(y.multiply(y0 + ny)), o.add(x.multiply(x0 - nx)).add(y.multiply(y0 - ny)), o.add(x.multiply(x1 - nx)).add(y.multiply(y1 - ny)), o.add(x.multiply(x1 + nx)).add(y.multiply(y1 + ny)), c[0], c[1], c[2], a, a, a, a);
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) { draw(vc, m, 0, col, 0.95f); }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) { draw(vc, m, 0.09, col, 0.28f); draw(vc, m, 0.04, col, 0.3f); }
    }

    // ───────── 스포트라이트 ─────────
    static final class Spot extends UltimateFx.Fx {
        final Vec3d c; final double r;
        Spot(Vec3d c, double r, int life) { super(Math.max(10, life)); this.c = c; this.r = r; }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, k = Math.max(0, Math.min(Math.min(1f, t / 4f), (ttl - t) / 8f));
            Vec3d top = c.add(0, 9, 0), base = c.add(0, 0.05, 0);
            int n = 28;
            for (int i = 0; i < n; i++) {
                double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
                Vec3d t0 = top.add(Math.cos(a0) * 0.35, 0, Math.sin(a0) * 0.35), t1 = top.add(Math.cos(a1) * 0.35, 0, Math.sin(a1) * 0.35);
                Vec3d b0 = base.add(Math.cos(a0) * r, 0, Math.sin(a0) * r), b1 = base.add(Math.cos(a1) * r, 0, Math.sin(a1) * r);
                quad(vc, m, t0, t1, b1, b0, SPOT[0], SPOT[1], SPOT[2], 0.02f * k, 0.02f * k, 0.16f * k, 0.16f * k);
                quad(vc, m, base, b0, b1, b1, SPOT[0], SPOT[1], SPOT[2], 0.32f * k, 0, 0, 0);   // 바닥 원
            }
        }
    }
}
