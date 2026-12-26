package bbc.client;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static bbc.client.UltimateFx.*;

/**
 * 모든 직업이 같이 쓰는 이펙트 모델 (서버 combat/WorldFx 가 "종류:값,…" 을 보내면 그림 — 그리는 틀은 UltimateFx 와 같음).
 * 예전엔 서버가 블록 디스플레이 판을 수십 장 띄워 만들던 것들을 매끈한 띠·고리·가시·빛으로:
 *   slash 칼자국 (붓으로 그은 초승달 — 바깥 날이 진하고 안쪽으로 옅어짐, 흰색은 먹선 테두리) · wave 바닥 충격파 · ring 고리 · burst 파열 가시 ·
 *   flash 번쩍 · ink 먹 초승달 · swirl 흰 소용돌이 · lines 날아가는 몸 뒤 속도선 · kick 드롭킥 원뿔 ·
 *   path 혈관 같은 굵은 선 · helix 바람 나선 · beam 빛줄기 · glint 반짝 별 · bolt 번개 · sparks 사방 번개 · circle 연성진 · puff 김 ·
 *   crystals 수정 숲 · sunglow 해빛 번짐 (몸이 앞을 가려 실루엣) · halo 무지갯빛 테 · warn 보스 예고 장판 (원 · 직선 · 부채꼴)
 */
public final class FxShapes {
    private FxShapes() {}

    private static final Random R = new Random();

    public static void handle(String spec) {
        try {
            int c = spec.indexOf(':');
            String k = spec.substring(0, c);
            String[] a = spec.substring(c + 1).split(",");
            Fx f = switch (k) {
                case "slash" -> new Smear(v(a, 0), new Vec3d(d(a, 3), 0, d(a, 4)), d(a, 5), d(a, 6), i(a, 7) == 1, col(a, 8), a.length > 9 ? d(a, 9) : 1);
                case "wave" -> new GroundWave(v(a, 0), d(a, 3), d(a, 4), i(a, 5), col(a, 6));
                case "ring" -> new Ring3(v(a, 0), v(a, 3), d(a, 6), d(a, 7), d(a, 8), i(a, 9), col(a, 10));
                case "burst" -> new Spikes(v(a, 0), v(a, 3), d(a, 6), col(a, 7), col(a, 8), i(a, 9));
                case "flash" -> new Flash(v(a, 0), d(a, 3));
                case "ink" -> new Crescents(v(a, 0), i(a, 3), d(a, 4), i(a, 5), false);
                case "swirl" -> new Crescents(v(a, 0), i(a, 3), d(a, 4), i(a, 5), true);
                case "lines" -> new SpeedLines(i(a, 0), i(a, 1));
                case "kick" -> new Kick(v(a, 0), v(a, 3), i(a, 6));
                case "path" -> { List<Vec3d> pts = new ArrayList<>(); for (int q = 4; q + 2 < a.length; q += 3) pts.add(v(a, q)); yield new Path(pts, d(a, 0), i(a, 1), col(a, 2), i(a, 3) == 1); }
                case "helix" -> new Helix(v(a, 0), v(a, 3), d(a, 6), d(a, 7), d(a, 8), d(a, 9), i(a, 10), col(a, 11), d(a, 12));
                case "beam" -> new Beam(v(a, 0), v(a, 3), d(a, 6), i(a, 7), col(a, 8));
                case "glint" -> new Glint(v(a, 0), d(a, 3), col(a, 4), i(a, 5));
                case "bolt" -> new Bolt(v(a, 0), v(a, 3), i(a, 6), col(a, 7));
                case "sparks" -> new Sparks(v(a, 0), d(a, 3), i(a, 4), i(a, 5), col(a, 6));
                case "circle" -> new Circle(v(a, 0), d(a, 3), i(a, 4), col(a, 5), i(a, 6));
                case "puff" -> new Puff(v(a, 0), d(a, 3), i(a, 4), col(a, 5), i(a, 6));
                case "crystals" -> new Crystals(v(a, 0), d(a, 3), d(a, 4), i(a, 5), i(a, 6), i(a, 7));
                case "sunglow" -> new SunGlow(v(a, 0), d(a, 3), i(a, 4));
                case "halo" -> new Halo(v(a, 0), d(a, 3), i(a, 4));
                case "charge" -> new Gather(v(a, 0), d(a, 3), i(a, 4), col(a, 5));
                case "blast" -> new Blast(v(a, 0), d(a, 3), col(a, 4), i(a, 5));
                case "warn" -> new Warn(i(a, 0), v(a, 1), d(a, 4), d(a, 5), d(a, 6), d(a, 7), i(a, 8));
                default -> { Fx kf = KotoneFx.make(k, a); yield kf != null ? kf : PriestFx.make(k, a); }   // 코토네 / 신부 · 체술 · 타락
            };
            if (f != null) add(f);
        } catch (RuntimeException ignored) { }
    }
    private static double d(String[] a, int k) { return Double.parseDouble(a[k]); }
    private static int i(String[] a, int k) { return Integer.parseInt(a[k]); }
    private static Vec3d v(String[] a, int k) { return new Vec3d(d(a, k), d(a, k + 1), d(a, k + 2)); }
    private static float[] col(String[] a, int k) { int c = Integer.parseInt(a[k]); return new float[]{((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f}; }
    static float lum(float[] c) { return 0.3f * c[0] + 0.59f * c[1] + 0.11f * c[2]; }
    static final float[] INK = {0.06f, 0.05f, 0.07f}, WHITE = {1f, 1f, 1f};

    /** 카메라를 보는 오른쪽·위 벡터 */
    static Vec3d[] billboard(Vec3d c) {
        Vec3d f = c.subtract(cam).normalize();
        Vec3d rt = f.crossProduct(new Vec3d(0, 1, 0));
        if (rt.lengthSquared() < 1e-6) rt = new Vec3d(1, 0, 0);
        rt = rt.normalize();
        return new Vec3d[]{rt, rt.crossProduct(f).normalize()};
    }
    /** 한 면 위의 고리 띠 (u·v 가 펼친 면): 안쪽 투명 → 가운데 진하게 → 바깥 투명 */
    static void bandRing(VertexConsumer vc, Matrix4f m, Vec3d c, Vec3d u, Vec3d v, double rad, double width, float[] col, float al, int n) {
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            Vec3d d0 = u.multiply(Math.cos(a0)).add(v.multiply(Math.sin(a0))), d1 = u.multiply(Math.cos(a1)).add(v.multiply(Math.sin(a1)));
            double ri = Math.max(0, rad - width), ro = rad + width * 0.5;
            quad(vc, m, c.add(d0.multiply(ri)), c.add(d1.multiply(ri)), c.add(d1.multiply(rad)), c.add(d0.multiply(rad)), col[0], col[1], col[2], 0, 0, al, al);
            quad(vc, m, c.add(d0.multiply(rad)), c.add(d1.multiply(rad)), c.add(d1.multiply(ro)), c.add(d0.multiply(ro)), col[0], col[1], col[2], al, al, 0, 0);
        }
    }
    /** 땅에 눕힌 굵은 선 */
    static void flatLine(VertexConsumer vc, Matrix4f m, Vec3d a, Vec3d b, double w, float[] col, float al) {
        Vec3d d = b.subtract(a);
        Vec3d s = new Vec3d(-d.z, 0, d.x);
        if (s.lengthSquared() < 1e-9) return;
        s = s.normalize().multiply(w / 2);
        quad(vc, m, a.subtract(s), a.add(s), b.add(s), b.subtract(s), col[0], col[1], col[2], al, al, al, al);
    }
    /** 카메라를 보는 초승달: 가운데가 두껍고 양끝이 뾰족 (rot = 화면에서 돌린 각) */
    static void crescent(VertexConsumer vc, Matrix4f m, Vec3d c, double size, double rot, double span, double thick, float[] col, float al) {
        Vec3d[] b = billboard(c);
        int n = 16;
        for (int i = 0; i < n; i++) {
            double u0 = i / (double) n, u1 = (i + 1) / (double) n;
            double a0 = rot + span * (u0 - 0.5), a1 = rot + span * (u1 - 0.5);
            double w0 = thick * Math.sin(Math.PI * u0), w1 = thick * Math.sin(Math.PI * u1);
            Vec3d d0 = b[0].multiply(Math.cos(a0)).add(b[1].multiply(Math.sin(a0))), d1 = b[0].multiply(Math.cos(a1)).add(b[1].multiply(Math.sin(a1)));
            quad(vc, m, c.add(d0.multiply(size - w0)), c.add(d1.multiply(size - w1)), c.add(d1.multiply(size)), c.add(d0.multiply(size)), col[0], col[1], col[2], al, al, al, al);
        }
    }
    /** 카메라를 보는 둥근 판 (가운데 진하고 가장자리 투명) */
    static void disc(VertexConsumer vc, Matrix4f m, Vec3d c, double rad, float[] col, float al, float edge) {
        Vec3d[] b = billboard(c);
        int n = 20;
        for (int i = 0; i < n; i++) {
            double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
            Vec3d e0 = c.add(b[0].multiply(Math.cos(a0) * rad)).add(b[1].multiply(Math.sin(a0) * rad));
            Vec3d e1 = c.add(b[0].multiply(Math.cos(a1) * rad)).add(b[1].multiply(Math.sin(a1) * rad));
            quad(vc, m, c, e0, e1, e1, col[0], col[1], col[2], al, al * edge, al * edge, al * edge);
        }
    }

    // ───────── 칼자국 ─────────
    /** 붓으로 그은 초승달: 0~2틱 동안 끝이 그어 나가고 (휘두르는 방향이 보임) 3~8틱 얇아지며 사라짐. 바깥 날이 진하고 안쪽으로 옅어짐 */
    static final class Smear extends Fx {
        final Vec3d o, f, side; final double radius, wmul; final boolean rev; final float[] col; final boolean light;
        Smear(Vec3d o, Vec3d f0, double radius, double tilt, boolean rev, float[] col, double wmul) {
            super(9);
            this.o = o; this.radius = radius; this.rev = rev; this.col = col; this.wmul = wmul; light = lum(col) > 0.75f;
            f = f0.lengthSquared() < 1e-6 ? new Vec3d(0, 0, 1) : f0.normalize();
            Vec3d r = new Vec3d(-f.z, 0, f.x);
            double t = Math.toRadians(tilt);
            side = r.multiply(Math.cos(t)).add(0, Math.sin(t), 0);
        }
        Vec3d at(double a, double rad) { return o.add(f.multiply(Math.cos(a) * rad)).add(side.multiply(-Math.sin(a) * rad)); }
        /** 폭 방향: 호 바깥쪽(반지름)을 카메라 쪽으로 돌려서 — 휘두른 면을 옆에서 봐도(뒤 3인칭) 띠가 실처럼 가늘어지지 않음 */
        Vec3d wdir(double a) {
            Vec3d radial = f.multiply(Math.cos(a)).add(side.multiply(-Math.sin(a)));
            Vec3d tangent = f.multiply(-Math.sin(a)).add(side.multiply(-Math.cos(a)));
            Vec3d face = tangent.crossProduct(at(a, radius).subtract(cam));
            if (face.lengthSquared() < 1e-9) return radial;
            face = face.normalize();
            if (face.dotProduct(radial) < 0) face = face.multiply(-1);
            Vec3d w = radial.multiply(0.35).add(face);
            return w.normalize();
        }
        void draw(VertexConsumer vc, Matrix4f m, float[] c, float alpha, double widthMul, boolean rim) {
            float t = age + delta;
            double head = Math.min(1, t / 2.2), thin = t < 3 ? 1 : Math.max(0, 1 - (t - 3) / 6.0);
            if (thin <= 0) return;
            int n = 26;
            for (int i = 0; i < n; i++) {
                double u0 = i / (double) n, u1 = (i + 1) / (double) n;
                if (u1 > head) break;
                double s0 = rev ? 1 - u0 : u0, s1 = rev ? 1 - u1 : u1;
                double a0 = Math.PI * (s0 - 0.5) * 0.95, a1 = Math.PI * (s1 - 0.5) * 0.95;
                double w0 = (0.2 + 0.45 * Math.cos(a0)) * thin * widthMul * wmul, w1 = (0.2 + 0.45 * Math.cos(a1)) * thin * widthMul * wmul;
                float tail0 = (float) (0.55 + 0.45 * (u0 / Math.max(0.01, head))), tail1 = (float) (0.55 + 0.45 * (u1 / Math.max(0.01, head)));
                float al0 = alpha * tail0 * (float) thin, al1 = alpha * tail1 * (float) thin;
                Vec3d c0 = at(a0, radius), c1 = at(a1, radius), d0 = wdir(a0), d1 = wdir(a1);
                if (rim) {
                    Vec3d o0 = c0.add(d0.multiply(w0 * 0.5)), o1 = c1.add(d1.multiply(w1 * 0.5));
                    quad(vc, m, o0, o1, o1.add(d1.multiply(0.04)), o0.add(d0.multiply(0.04)), c[0], c[1], c[2], al0, al1, al1, al0);
                } else {
                    quad(vc, m, c0.subtract(d0.multiply(w0 * 0.5)), c1.subtract(d1.multiply(w1 * 0.5)), c1.add(d1.multiply(w1 * 0.5)), c0.add(d0.multiply(w0 * 0.5)), c[0], c[1], c[2], 0, 0, al1, al0);
                }
            }
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            draw(vc, m, col, 0.95f, 1, false);
            if (light) draw(vc, m, INK, 0.9f, 1, true);   // 흰 칼자국: 바깥에 가는 먹선
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) { if (!light) draw(vc, m, col, 0.4f, 1.15, false); }
    }

    // ───────── 충격파·고리 ─────────
    static final class GroundWave extends Fx {
        final Vec3d c; final double r0, r1; final float[] col;
        GroundWave(Vec3d c, double r0, double r1, int life, float[] col) { super(Math.max(3, life + 1)); this.c = c.add(0, 0.04, 0); this.r0 = r0; this.r1 = r1; this.col = col; }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float x = life(), e = 1 - (1 - x) * (1 - x), k = 1 - x;
            double r = r0 + (r1 - r0) * e;
            bandRing(vc, m, c, new Vec3d(1, 0, 0), new Vec3d(0, 0, 1), r, 0.3 * k + 0.05, col, 0.8f * k, 40);
            double h = 0.4 * k;   // 낮은 벽 (안쪽 위로 투명)
            int n = 40;
            for (int i = 0; i < n; i++) {
                double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
                Vec3d p0 = c.add(Math.cos(a0) * r, 0, Math.sin(a0) * r), p1 = c.add(Math.cos(a1) * r, 0, Math.sin(a1) * r);
                quad(vc, m, p0, p1, p1.add(0, h, 0), p0.add(0, h, 0), col[0], col[1], col[2], 0.6f * k, 0.6f * k, 0, 0);
            }
        }
    }
    static final class Ring3 extends Fx {
        final Vec3d c, u, v; final double r0, r1, width; final float[] col;
        Ring3(Vec3d c, Vec3d axis, double r0, double r1, double width, int life, float[] col) {
            super(Math.max(3, life + 1)); this.c = c; this.r0 = r0; this.r1 = r1; this.width = width; this.col = col;
            Vec3d ax = axis.lengthSquared() < 1e-6 ? new Vec3d(0, 1, 0) : axis.normalize();
            u = ax.crossProduct(Math.abs(ax.y) > 0.9 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0)).normalize();
            v = ax.crossProduct(u).normalize();
        }
        double rad() { float x = life(); return r0 + (r1 - r0) * (1 - (1 - x) * (1 - x)); }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) { float k = 1 - life(); bandRing(vc, m, c, u, v, rad(), width * (0.3 + 0.7 * k) + 0.03, col, 0.85f * k, 48); }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) { if (lum(col) < 0.75f) { float k = 1 - life(); bandRing(vc, m, c, u, v, rad(), width * 1.6 * k + 0.05, col, 0.35f * k, 48); } }
    }

    // ───────── 파열 가시 ─────────
    static final class Spikes extends Fx {
        final Vec3d c; final Vec3d[] dirs; final double[] lens; final float[][] cols;
        Spikes(Vec3d c, Vec3d dir, double size, float[] main, float[] accent, int seed) {
            super(5); this.c = c;
            Random r = new Random(seed);
            int n = 11;
            dirs = new Vec3d[n]; lens = new double[n]; cols = new float[n][];
            for (int i = 0; i < n; i++) {
                Vec3d d = new Vec3d(r.nextGaussian(), r.nextGaussian() * 0.7, r.nextGaussian()).normalize();
                if (dir.lengthSquared() > 1e-4) d = d.add(dir.normalize().multiply(0.8)).normalize();
                dirs[i] = d; lens[i] = size * (0.6 + r.nextDouble() * 0.9); cols[i] = i % 5 == 0 ? accent : main;
            }
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float x = life(), k = 1 - x;
            for (int i = 0; i < dirs.length; i++) {
                Vec3d base = c.add(dirs[i].multiply(0.2 + lens[i] * 0.7 * x)), tip = base.add(dirs[i].multiply(lens[i] * (1 + 0.3 * x)));
                streak(vc, m, base, tip, (float) (lens[i] * 0.16 * k), cols[i], 0.95f * Math.min(1f, k * 1.6f));
            }
        }
    }

    // ───────── 번쩍 · 먹 초승달 · 소용돌이 ─────────
    static final class Flash extends Fx {
        final Vec3d c; final double size;
        Flash(Vec3d c, double size) { super(5); this.c = c; this.size = size; }
        double rad() { float t = age + delta; return t < 2 ? size * (0.5 + 0.75 * t) : size * 2.0 * Math.max(0, 1 - (t - 2) / 3); }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) { disc(vc, m, c, rad() * 0.5, WHITE, 0.85f, 0.25f); }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            disc(vc, m, c, rad() * 0.7, WHITE, 0.5f, 0f);
            float k = 1 - life();
            cring(vc, m, c, size * (0.4 + 1.4 * life()), 0.05 * size, WHITE, 0.7f * k, 0);
        }
    }
    static final class Crescents extends Fx {
        final Vec3d[] at; final double[] rot; final double size; final boolean swish;
        Crescents(Vec3d c, int n, double size, int seed, boolean swish) {
            super(n + 9); this.size = size; this.swish = swish;
            Random r = new Random(seed);
            at = new Vec3d[n]; rot = new double[n];
            for (int i = 0; i < n; i++) { at[i] = c.add((r.nextDouble() - 0.5) * (swish ? 0.8 : 0.5), (r.nextDouble() - (swish ? 0.3 : 0.5)) * (swish ? 0.8 : 0.5), (r.nextDouble() - 0.5) * (swish ? 0.8 : 0.5)); rot[i] = r.nextDouble() * Math.PI * 2; }
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            for (int i = 0; i < at.length; i++) {
                float t = age + delta - (swish ? 0 : i);
                if (t < 0) continue;
                double s; float al;
                if (swish) { s = size * (0.8 + 0.8 * Math.min(1, t / 3)); al = t < 4 ? 0.9f : Math.max(0, 0.9f * (1 - (t - 4) / 2f)); }
                else { s = t < 2 ? size * (0.5 + 0.95 * t) : t < 4 ? size * 2.4 : size * 2.4 * Math.max(0, 1 - (t - 4) / 3); al = 0.92f; }
                if (s <= 0.01 || al <= 0) continue;
                double r = rot[i] + (swish ? t * 0.35 : 0);
                crescent(vc, m, at[i], s * 0.35, r, swish ? Math.PI * 1.1 : Math.PI * 0.8, s * (swish ? 0.05 : 0.09), swish ? WHITE : INK, al);
            }
        }
    }

    // ───────── 속도선 · 드롭킥 ─────────
    static final class SpeedLines extends Fx {
        final int id; final List<double[]> lines = new ArrayList<>(); Vec3d last;
        SpeedLines(int id, int ticks) { super(ticks + 4); this.id = id; }
        @Override void tick(ClientWorld w) {
            lines.removeIf(l -> age - l[7] > 3);
            Entity e = w.getEntityById(id);
            if (e == null || age > ttl - 4) return;
            Vec3d now = e.getBoundingBox().getCenter();
            if (last != null) {
                Vec3d v = now.subtract(last);
                if (v.lengthSquared() > 0.04) {
                    Vec3d d = v.normalize(), side = d.crossProduct(new Vec3d(0, 1, 0));
                    if (side.lengthSquared() < 1e-4) side = new Vec3d(1, 0, 0);
                    side = side.normalize();
                    Vec3d up = d.crossProduct(side).normalize();
                    for (int i = 0; i < 3; i++) {
                        Vec3d off = side.multiply((R.nextDouble() - 0.5) * 1.0).add(up.multiply((R.nextDouble() - 0.5) * 1.4));
                        double len = 1.2 + R.nextDouble() * 1.6;
                        Vec3d a = now.add(off).subtract(d.multiply(0.4)), b = a.subtract(d.multiply(len));
                        lines.add(new double[]{a.x, a.y, a.z, b.x, b.y, b.z, (age + i) % 3 == 0 ? 1 : 0, age});
                    }
                }
            }
            last = now;
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            for (double[] l : lines) {
                float k = 1 - Math.min(1f, (age + delta - (float) l[7]) / 3f);
                streak(vc, m, new Vec3d(l[0], l[1], l[2]), new Vec3d(l[3], l[4], l[5]), 0.05f, l[6] > 0 ? INK : WHITE, 0.9f * k);
            }
        }
    }
    static final class Kick extends Fx {
        final Vec3d at, d; final Vec3d[] offs; final double[] lens; Ring3 ring;
        Kick(Vec3d at, Vec3d dir, int seed) {
            super(9); this.at = at; d = dir.lengthSquared() < 1e-6 ? new Vec3d(0, 0, 1) : dir.normalize();
            Random r = new Random(seed);
            Vec3d side = d.crossProduct(new Vec3d(0, 1, 0)); side = side.lengthSquared() < 1e-6 ? new Vec3d(1, 0, 0) : side.normalize();
            Vec3d up = d.crossProduct(side).normalize();
            offs = new Vec3d[9]; lens = new double[9];
            for (int i = 0; i < 9; i++) { double sp = 0.15 + 0.5 * (i / 9.0); offs[i] = side.multiply((r.nextDouble() - 0.5) * sp * 2).add(up.multiply((r.nextDouble() - 0.5) * sp * 1.6)); lens[i] = 2.5 + r.nextDouble() * 3.0; }
        }
        @Override void tick(ClientWorld w) { if (age == 2) add(new Ring3(at.add(d.multiply(0.6)), d, 0.4, 2.4, 0.25, 6, WHITE)); }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float k = 1 - life();
            for (int i = 0; i < offs.length; i++) { Vec3d a = at.add(offs[i]); streak(vc, m, a, a.subtract(d.multiply(lens[i] * (0.7 + 0.3 * k))), 0.16f * k + 0.02f, WHITE, 0.9f * k); }
        }
    }

    // ───────── 선 · 나선 · 빛줄기 · 반짝 ─────────
    static final class Path extends Fx {
        final List<Vec3d> pts; final double w; final float[] col; final boolean glow;
        Path(List<Vec3d> pts, double w, int life, float[] col, boolean glow) { super(Math.max(2, life)); this.pts = pts; this.w = w; this.col = col; this.glow = glow; }
        float fade() { float left = ttl - age - delta; return Math.min(1f, Math.max(0, left / 3f)) * Math.min(1f, (age + delta + 0.5f) / 1.5f); }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld wd) {
            float k = fade();
            for (int i = 0; i + 1 < pts.size(); i++) ribbon(vc, m, pts.get(i), pts.get(i + 1), (float) w, col[0], col[1], col[2], 0.95f * k);
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld wd) {
            if (!glow) return;
            float k = fade();
            for (int i = 0; i + 1 < pts.size(); i++) ribbon(vc, m, pts.get(i), pts.get(i + 1), (float) w * 2.6f, col[0], col[1], col[2], 0.35f * k);
        }
    }
    static final class Helix extends Fx {
        final Vec3d from, d, u, v; final double len, r, turns, phase, width; final float[] col;
        Helix(Vec3d from, Vec3d dir, double len, double r, double turns, double phase, int life, float[] col, double width) {
            super(Math.max(3, life)); this.from = from; this.len = len; this.r = r; this.turns = turns; this.phase = phase; this.col = col; this.width = width;
            d = dir.lengthSquared() < 1e-6 ? new Vec3d(0, 1, 0) : dir.normalize();
            Vec3d a = Math.abs(d.y) > 0.9 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0);
            u = d.crossProduct(a).normalize(); v = d.crossProduct(u).normalize();
        }
        Vec3d at(double f, double ph) { double ang = ph + f * turns * Math.PI * 2; return from.add(d.multiply(f * len)).add(u.multiply(Math.cos(ang) * r)).add(v.multiply(Math.sin(ang) * r)); }
        void draw(VertexConsumer vc, Matrix4f m, float wmul, float al) {
            float t = age + delta, k = 1 - life();
            double ph = phase + t * 0.6;
            int n = (int) Math.max(12, turns * 14);
            Vec3d prev = at(0, ph);
            for (int i = 1; i <= n; i++) {
                double f = i / (double) n;
                Vec3d q = at(f, ph);
                float taper = (float) Math.sin(Math.PI * f);
                ribbon(vc, m, prev, q, (float) width * wmul * (0.4f + 0.6f * taper), col[0], col[1], col[2], al * k * (0.3f + 0.7f * taper));
                prev = q;
            }
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) { draw(vc, m, 1f, 0.75f); }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) { draw(vc, m, 2.2f, 0.25f); }
    }
    static final class Beam extends Fx {
        final Vec3d a, b; final double w; final float[] col;
        Beam(Vec3d a, Vec3d b, double w, int life, float[] col) { super(Math.max(2, life)); this.a = a; this.b = b; this.w = w; this.col = col; }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld wd) {
            float t = age + delta, k = Math.min(1f, (ttl - t) / Math.max(1f, ttl * 0.4f));
            float fl = 0.85f + 0.15f * R.nextFloat();
            ribbon(vc, m, a, b, (float) (w * 3.2) * fl, col[0], col[1], col[2], 0.3f * k);
            ribbon(vc, m, a, b, (float) (w * 1.3) * fl, col[0], col[1], col[2], 0.7f * k);
            ribbon(vc, m, a, b, (float) (w * 0.45), 0.5f + col[0] * 0.5f, 0.5f + col[1] * 0.5f, 0.5f + col[2] * 0.5f, k);
            blob(vc, m, b, (float) w * 3f, col, 0.6f * k);
        }
    }
    static final class Glint extends Fx {
        final Vec3d c; final double size; final float[] col; final double rot;
        Glint(Vec3d c, double size, float[] col, int seed) { super(7); this.c = c; this.size = size; this.col = col; rot = new Random(seed).nextDouble() * 0.6 + Math.PI / 8; }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta, s = (float) (size * Math.min(1, t / 1.2) * (1 - life() * 0.6)), k = 1 - life();
            Vec3d[] b = billboard(c);
            for (int i = 0; i < 4; i++) {
                double a = rot + Math.PI / 2 * i, L = (i % 2 == 0 ? 0.9 : 0.5) * s;
                Vec3d dir = b[0].multiply(Math.cos(a)).add(b[1].multiply(Math.sin(a)));
                streak(vc, m, c, c.add(dir.multiply(L)), (float) (0.09 * s), col, 0.95f * k);
                streak(vc, m, c, c.add(dir.multiply(L * 0.75)), (float) (0.035 * s), WHITE, k);
            }
            blob(vc, m, c, s * 0.35f, col, 0.7f * k);
            blob(vc, m, c, s * 0.14f, WHITE, k);
        }
    }

    // ───────── 번개 ─────────
    static final class Bolt extends Fx {
        final Vec3d a, b; final float[] col; List<Vec3d> pts;
        Bolt(Vec3d a, Vec3d b, int life, float[] col) { super(Math.max(2, life)); this.a = a; this.b = b; this.col = col; pts = bolt(a, b, a.distanceTo(b) * 0.13, 4, R); }
        @Override void tick(ClientWorld w) { if (age % 2 == 0) pts = bolt(a, b, a.distanceTo(b) * 0.13, 4, R); }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) { drawBolt(vc, m, pts, 0.03f, col, 1f - life() * 0.6f); }
    }
    static final class Sparks extends Fx {
        final Vec3d c; final double r; final int n; final float[] col; final List<List<Vec3d>> bolts = new ArrayList<>();
        Sparks(Vec3d c, double r, int n, int life, float[] col) { super(Math.max(2, life)); this.c = c; this.r = r; this.n = n; this.col = col; regen(); }
        void regen() {
            bolts.clear();
            for (int k = 0; k < n; k++) {
                Vec3d p0 = c.add(rand(R).multiply(r * R.nextDouble() * 0.6)), p1 = p0.add(rand(R).multiply(r * (0.3 + R.nextDouble() * 0.5)));
                bolts.add(bolt(p0, p1, p0.distanceTo(p1) * 0.16, 3, R));
            }
        }
        @Override void tick(ClientWorld w) { if (age % 2 == 0) regen(); }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) { float k = 1 - life() * 0.7f; for (List<Vec3d> b : bolts) drawBolt(vc, m, b, 0.018f, col, k); }
    }

    // ───────── 대폭발 ─────────
    /** 터지기 직전: 둘레에서 빛줄기가 빨려 들고 가운데 빛이 부풂 */
    static final class Gather extends Fx {
        final Vec3d c; final double r; final float[] col; final Vec3d[] dir; final float[] off;
        Gather(Vec3d c, double r, int life, float[] col) {
            super(life); this.c = c; this.r = r; this.col = col;
            dir = new Vec3d[26]; off = new float[26];
            for (int i = 0; i < 26; i++) { dir[i] = rand(R); off[i] = R.nextFloat() * 0.5f; }
        }
        @Override void tick(ClientWorld w) { if (age % 2 == 0) add(new Sparks(c, r * 0.5, 5, 3, col)); }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) { disc(vc, m, c, 0.3 + 1.3 * life() * life(), WHITE, 0.9f, 0f); }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float x = life();
            disc(vc, m, c, 0.8 + 2.6 * x * x, col, 0.7f, 0f);
            for (int i = 0; i < dir.length; i++) {
                float u = (x * 1.5f + off[i]) % 1f;
                double a = r * (1 - u), b = Math.min(r, a + r * 0.35);
                streak(vc, m, c.add(dir[i].multiply(a)), c.add(dir[i].multiply(b)), 0.09f, col, 0.8f * u);
            }
        }
    }
    /**
     * 대폭발 (c = 땅): 흰 섬광 → 둥근 충격막이 부풀어 얇아짐 → 하늘로 빛기둥 → 땅을 훑는 충격파 두 겹 → 흙먼지가 둘레로 밀려나며 솟음 + 흩어지는 번개.
     * 흙먼지는 섬광 뒤에 남아 천천히 걷힘
     */
    static final class Blast extends Fx {
        final Vec3d c; final double s; final float[] col; final double[][] dust; final Vec3d[] rays; final double[] len;
        static final float[] DUST = {0.80f, 0.77f, 0.71f}, DUST2 = {0.56f, 0.53f, 0.49f};
        Blast(Vec3d c, double size, float[] col, int seed) {
            super(32); this.c = c; this.s = size; this.col = col;
            Random r = new Random(seed);
            dust = new double[72][];
            for (int i = 0; i < dust.length; i++) {
                boolean stem = i % 4 == 0;   // 넷 중 하나는 가운데서 솟는 기둥, 나머지는 둘레로 퍼지는 고리
                dust[i] = new double[]{r.nextDouble() * Math.PI * 2, stem ? 0.12 + 0.2 * r.nextDouble() : 0.3 + 0.42 * r.nextDouble(), stem ? 0.3 + 0.75 * r.nextDouble() : 0.02 + 0.26 * r.nextDouble(), 0.08 + 0.11 * r.nextDouble(), r.nextDouble()};
            }
            rays = new Vec3d[22]; len = new double[22];
            for (int i = 0; i < 22; i++) { Vec3d d = rand(r); rays[i] = new Vec3d(d.x, Math.abs(d.y) * 0.9 + 0.05, d.z).normalize(); len[i] = size * (0.8 + 0.9 * r.nextDouble()); }
        }
        @Override void tick(ClientWorld w) {
            if (age == 1) add(new GroundWave(c, 0.8, s * 2.2, 16, WHITE));
            if (age == 4) add(new GroundWave(c, 0.8, s * 1.7, 16, col));
            if (age == 1) add(new Ring3(c.add(0, s * 0.35, 0), new Vec3d(0, 1, 0), 1.0, s * 2.0, 0.7, 11, WHITE));
            if (age <= 12 && age % 3 == 0) add(new Sparks(c.add(0, s * 0.3, 0), s * 0.9, 9, 4, col));
        }
        double shell() { float t = Math.min(1f, (age + delta) / 11f); return s * (1 - Math.pow(1 - t, 3)); }
        /** 반구 껍질: 옆에서 스쳐 보이는 가장자리가 진함 */
        void dome(VertexConsumer vc, Matrix4f m, double rad, float[] cl, float al) {
            int a = 28, b = 8;
            Vec3d[][] p = new Vec3d[b + 1][a + 1]; float[][] q = new float[b + 1][a + 1];
            for (int j = 0; j <= b; j++) for (int i = 0; i <= a; i++) {
                double th = Math.PI * 2 * i / a, ph = Math.PI / 2 * j / b;
                Vec3d n = new Vec3d(Math.cos(th) * Math.cos(ph), Math.sin(ph), Math.sin(th) * Math.cos(ph));
                p[j][i] = c.add(n.multiply(rad));
                double e = 1 - Math.abs(n.dotProduct(p[j][i].subtract(cam).normalize()));
                q[j][i] = al * (float) (0.18 + 0.82 * e * e);
            }
            for (int j = 0; j < b; j++) for (int i = 0; i < a; i++)
                quad(vc, m, p[j][i], p[j][i + 1], p[j + 1][i + 1], p[j + 1][i], cl[0], cl[1], cl[2], q[j][i], q[j][i + 1], q[j + 1][i + 1], q[j + 1][i]);
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta;
            if (t < 11) dome(vc, m, shell(), WHITE, 0.85f * (1 - t / 11f));
            for (double[] d : dust) {
                float u = Math.min(1f, Math.max(0, (t - 1.5f) / 26f)), e = 1 - (1 - u) * (1 - u) * (1 - u);
                if (u <= 0) continue;
                double r = s * d[1] * (0.25 + 0.95 * e);
                Vec3d at = c.add(Math.cos(d[0]) * r, 0.3 + s * d[2] * e, Math.sin(d[0]) * r);
                float al = 0.62f * Math.min(1f, u * 8) * Math.min(1f, (1 - life()) * 2.2f);
                disc(vc, m, at, s * d[3] * (0.6 + 1.1 * e), d[4] < 0.5 ? DUST : DUST2, al, 0f);
            }
            if (t < 6) disc(vc, m, c.add(0, s * 0.25, 0), s * (0.6 + 0.12 * t) * (1 - t / 7f), WHITE, 0.95f * (1 - t / 6f), 0.1f);
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta;
            if (t < 13) dome(vc, m, shell() * 0.94, col, 0.6f * (1 - t / 13f));
            if (t < 16) {   // 빛기둥
                float k = 1 - t / 16f; double h = s * 3.2 * Math.min(1, t / 3.0);
                Vec3d up = c.add(0, h, 0);
                ribbon(vc, m, c, up, (float) (s * 0.55 * k), col[0], col[1], col[2], 0.5f * k);
                ribbon(vc, m, c, up, (float) (s * 0.24 * k), 1f, 1f, 1f, 0.8f * k);
            }
            if (t < 9) for (int i = 0; i < rays.length; i++) {
                float k = 1 - t / 9f; Vec3d a = c.add(rays[i].multiply(len[i] * 0.12 * t));
                streak(vc, m, a, a.add(rays[i].multiply(len[i])), (float) (s * 0.09 * k), i % 3 == 0 ? WHITE : col, 0.85f * k);
            }
        }
    }

    // ───────── 연성진 ─────────
    /** 바닥 원 셋 + (기본: 삼각 / 현자의 돌·의식: 육각별) + 두 원 사이 글자 눈금 + 가운데 작은 원. 처음 30% 동안 그어지고 안쪽 무늬가 천천히 돎, 끝 25% 동안 사라짐 */
    static final class Circle extends Fx {
        final Vec3d c; final double R0; final float[] col; final int style;
        Circle(Vec3d c, double radius, int life, float[] col, int style) { super(Math.max(6, life)); this.c = c.add(0, 0.03, 0); R0 = radius; this.col = col; this.style = style; }
        void ringLine(VertexConsumer vc, Matrix4f m, double r, double prog, double w, float al) {
            int n = 56, upto = (int) (n * prog);
            for (int i = 0; i < upto; i++) {
                double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
                flatLine(vc, m, c.add(Math.cos(a0) * r, 0, Math.sin(a0) * r), c.add(Math.cos(a1) * r, 0, Math.sin(a1) * r), w, col, al);
            }
        }
        void poly(VertexConsumer vc, Matrix4f m, double r, int sides, double rot, double prog, double w, float al) {
            for (int i = 0; i < sides; i++) {
                double p = Math.min(1, Math.max(0, prog * sides - i));
                if (p <= 0) break;
                double a0 = rot + Math.PI * 2 * i / sides, a1 = rot + Math.PI * 2 * (i + 1) / sides;
                Vec3d p0 = c.add(Math.cos(a0) * r, 0, Math.sin(a0) * r), p1 = c.add(Math.cos(a1) * r, 0, Math.sin(a1) * r);
                flatLine(vc, m, p0, p0.lerp(p1, p), w, col, al);
            }
        }
        void draw(VertexConsumer vc, Matrix4f m, double wmul, float amul) {
            float t = age + delta, x = t / ttl;
            double prog = Math.min(1, x / 0.3);
            float al = (x > 0.75f ? Math.max(0, (1 - x) / 0.25f) : 1f) * amul * (0.85f + 0.15f * (float) Math.sin(t * 0.6));
            double w = (0.045 + R0 * 0.012) * wmul, rot = t * 0.025, rot2 = -t * 0.04;
            ringLine(vc, m, R0, prog, w * 1.3, al);
            ringLine(vc, m, R0 * 0.84, prog, w, al);
            ringLine(vc, m, R0 * 0.3, prog, w, al);
            poly(vc, m, R0 * 0.84, 3, rot, prog, w, al);
            if (style >= 1) poly(vc, m, R0 * 0.84, 3, rot + Math.PI, prog, w, al);   // 육각별
            if (style == 2) poly(vc, m, R0 * 0.42, 6, rot2, prog, w * 0.8, al);
            int ticks = style == 2 ? 36 : 24;   // 두 원 사이 글자 눈금 (짧은 선 · 점)
            for (int i = 0; i < ticks * prog; i++) {
                double a = rot2 + Math.PI * 2 * i / ticks;
                Vec3d d = new Vec3d(Math.cos(a), 0, Math.sin(a)), s = new Vec3d(-d.z, 0, d.x);
                Vec3d mid = c.add(d.multiply(R0 * 0.92));
                if (i % 3 == 0) flatLine(vc, m, mid.subtract(d.multiply(R0 * 0.05)), mid.add(d.multiply(R0 * 0.05)), w * 0.8, col, al);
                else flatLine(vc, m, mid.subtract(s.multiply(R0 * 0.025)), mid.add(s.multiply(R0 * 0.025)), w * 0.8, col, al);
            }
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) { draw(vc, m, 2.6, 0.3f); draw(vc, m, 1, 0.95f); }
    }

    // ───────── 김 ─────────
    static final class Puff extends Fx {
        final Vec3d[] at; final double[] sz; final float[] col;
        Puff(Vec3d c, double size, int life, float[] col, int seed) {
            super(Math.max(4, life)); this.col = col;
            Random r = new Random(seed);
            at = new Vec3d[5]; sz = new double[5];
            for (int i = 0; i < 5; i++) { at[i] = c.add(r.nextGaussian() * 0.3 * size, r.nextDouble() * 0.3 * size, r.nextGaussian() * 0.3 * size); sz[i] = size * (0.5 + r.nextDouble() * 0.5); }
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float x = life(), k = 1 - x;
            for (int i = 0; i < at.length; i++) disc(vc, m, at[i].add(0, x * 0.6, 0), sz[i] * (0.6 + 0.8 * x), col, 0.45f * k, 0f);
        }
    }

    // ───────── 탄생 장면 (참고: 일출 속 실루엣 — 해를 등진 몸, 뒤로 번지는 해빛, 무지갯빛 테, 발밑 수정 숲) ─────────
    static float[] hue(double h) {
        h = h - Math.floor(h);
        double r = Math.abs(h * 6 - 3) - 1, g = 2 - Math.abs(h * 6 - 2), b = 2 - Math.abs(h * 6 - 4);
        return new float[]{(float) Math.max(0, Math.min(1, r)) * 0.6f + 0.4f, (float) Math.max(0, Math.min(1, g)) * 0.6f + 0.4f, (float) Math.max(0, Math.min(1, b)) * 0.6f + 0.4f};
    }

    /** 수정 숲: c(땅) 둘레 r0~r1 에 육각 기둥 수정이 차례로 솟음 — 반투명 하늘빛 면 + 무지갯빛이 흐르는 모서리 + 속 빛. 끝 8틱에 가라앉음 */
    static final class Crystals extends Fx {
        final Vec3d c; final double[][] cr;
        Crystals(Vec3d c, double r0, double r1, int n, int life, int seed) {
            super(life); this.c = c;
            Random r = new Random(seed);
            cr = new double[n][];
            for (int i = 0; i < n; i++) {
                double a = r.nextDouble() * Math.PI * 2, rr = r0 + (r1 - r0) * Math.sqrt(r.nextDouble());
                double near = (rr - r0) / Math.max(1e-6, r1 - r0);
                double h = (0.5 + r.nextDouble() * 1.9) * (1 - 0.4 * near), w = 0.07 + r.nextDouble() * 0.15;
                double tilt = 0.1 + r.nextDouble() * 0.4;
                cr[i] = new double[]{Math.cos(a) * rr, Math.sin(a) * rr, h, w, Math.cos(a) * tilt + (r.nextDouble() - 0.5) * 0.2, Math.sin(a) * tilt + (r.nextDouble() - 0.5) * 0.2, r.nextDouble() * 1.0, r.nextDouble(), r.nextInt(6)};
            }
        }
        float g(int i) {
            float t = age + delta;
            float in = (float) Math.max(0, Math.min(1, (t - cr[i][8]) / 4.0));
            float out = Math.max(0, Math.min(1, (ttl - t) / 8f));
            return in * in * (3 - 2 * in) * out;
        }
        /** {밑 육각 6, 기둥 위 육각 6, 끝} */
        Vec3d[] geo(int i, float gg) {
            double[] q = cr[i];
            Vec3d b = c.add(q[0], 0, q[1]);
            Vec3d ax = new Vec3d(q[4], 1, q[5]).normalize();
            Vec3d u = ax.crossProduct(new Vec3d(0, 0, 1)).normalize(), v = ax.crossProduct(u).normalize();
            double h = q[2] * gg, w = q[3];
            Vec3d[] p = new Vec3d[13];
            for (int k = 0; k < 6; k++) {
                double a = q[6] + Math.PI / 3 * k;
                Vec3d d = u.multiply(Math.cos(a) * w).add(v.multiply(Math.sin(a) * w));
                p[k] = b.add(d).subtract(ax.multiply(0.1));
                p[k + 6] = b.add(d).add(ax.multiply(h * 0.78));
            }
            p[12] = b.add(ax.multiply(h));
            return p;
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            for (int i = 0; i < cr.length; i++) {
                float gg = g(i);
                if (gg < 0.02f) continue;
                Vec3d[] p = geo(i, gg);
                for (int k = 0; k < 6; k++) {
                    int k2 = (k + 1) % 6;
                    float sh = 0.75f + 0.25f * (float) Math.cos(Math.PI / 3 * k + 0.6);
                    quad(vc, m, p[k], p[k2], p[k2 + 6], p[k + 6], 0.72f * sh, 0.9f * sh, 1f * sh, 0.42f, 0.42f, 0.3f, 0.3f);
                    quad(vc, m, p[k + 6], p[k2 + 6], p[12], p[12], 0.85f * sh, 0.96f * sh, 1f, 0.36f, 0.36f, 0.5f, 0.5f);
                }
            }
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta;
            for (int i = 0; i < cr.length; i++) {
                float gg = g(i);
                if (gg < 0.02f) continue;
                Vec3d[] p = geo(i, gg);
                float[] hc = hue(cr[i][7] + t * 0.02);
                for (int k = 0; k < 6; k += 2) {
                    ribbon(vc, m, p[k], p[k + 6], 0.03f, hc[0], hc[1], hc[2], 0.55f * gg);
                    ribbon(vc, m, p[k + 6], p[12], 0.03f, 1f, 1f, 1f, 0.7f * gg);
                }
                Vec3d mid = p[0].lerp(p[9], 0.5);
                ribbon(vc, m, mid.lerp(p[12], -0.6), p[12], (float) cr[i][3] * 2.4f, 0.75f, 0.95f, 1f, 0.16f * gg);
            }
        }
    }

    /** 해빛 번짐: c(해 쪽 먼 곳)에 크게 번지는 빛 + 무지갯빛 고리 + 가로로 긴 빛줄기. 깊이 검사로 앞의 몸이 빛을 가려 실루엣이 됨 */
    static final class SunGlow extends Fx {
        final Vec3d c; final double rad;
        static final float[] WARM = {1f, 0.9f, 0.7f}, ORANGE = {1f, 0.62f, 0.35f};
        static final float[][] RB = {{1f, 0.35f, 0.35f}, {1f, 0.75f, 0.3f}, {0.6f, 1f, 0.45f}, {0.4f, 0.8f, 1f}, {0.75f, 0.5f, 1f}};
        SunGlow(Vec3d c, double rad, int life) { super(life); this.c = c; this.rad = rad; }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta;
            float k = (float) Math.min(Math.min(1, t / 4.0), Math.max(0, (ttl - t) / 6.0));
            if (k <= 0.01f) return;
            double pulse = 1 + 0.04 * Math.sin(t * 0.35);
            disc(vc, m, c, rad * 2.2 * pulse, ORANGE, 0.22f * k, 0);
            disc(vc, m, c, rad * pulse, WARM, 0.6f * k, 0);
            disc(vc, m, c, rad * 0.42, WHITE, 0.9f * k, 0.3f);
            for (int q = 0; q < RB.length; q++) cring(vc, m, c, rad * (1.35 + q * 0.06), rad * 0.035, RB[q], 0.16f * k, 0);
            Vec3d[] b = billboard(c);   // 가로 빛줄기 (렌즈)
            Vec3d a0 = c.subtract(b[0].multiply(rad * 7)), a1 = c.add(b[0].multiply(rad * 7));
            Vec3d up = b[1].multiply(rad * 0.05);
            quad(vc, m, a0, c.subtract(up), c.add(up), a0, 1f, 0.95f, 0.85f, 0, 0.55f * k, 0.55f * k, 0);
            quad(vc, m, c.subtract(up), a1, a1, c.add(up), 1f, 0.95f, 0.85f, 0.55f * k, 0, 0, 0.55f * k);
        }
    }

    /** 무지갯빛 테: c 둘레로 카메라를 보는 무지개 고리 여러 겹이 천천히 일렁임 (몸 뒤에 두면 실루엣 둘레가 무지갯빛) */
    static final class Halo extends Fx {
        final Vec3d c; final double rad;
        Halo(Vec3d c, double rad, int life) { super(life); this.c = c; this.rad = rad; }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float t = age + delta;
            float k = (float) Math.min(Math.min(1, t / 4.0), Math.max(0, (ttl - t) / 6.0));
            if (k <= 0.01f) return;
            for (int q = 0; q < SunGlow.RB.length; q++) {
                double r = rad * (0.85 + q * 0.09) + Math.sin(t * 0.3 + q) * rad * 0.03;
                cring(vc, m, c, r, rad * 0.06, SunGlow.RB[q], 0.32f * k, 0.03f * k);
            }
            for (int q = 0; q < 3; q++) carc(vc, m, c, rad * (1.0 + q * 0.12), rad * 0.025, t * 0.08 + q * 2.1, t * 0.08 + q * 2.1 + 1.6, WHITE, 0.45f * k);
        }
    }

    // ───────── 보스 예고 장판 ─────────
    /** 땅에 붙은 빨간 판: 옅은 바탕 + 테두리, 안쪽이 life 동안 차오름 (원 = 가운데에서, 직선 = 시작점에서, 부채꼴 = 꼭짓점에서). 다 차면 2틱 하얗게 번쩍 */
    static final class Warn extends Fx {
        final int kind; final Vec3d c, d, s; final double a, b;
        static final float[] RED = {1f, 0.16f, 0.1f}, HOT = {1f, 0.85f, 0.7f};
        Warn(int kind, Vec3d c, double dx, double dz, double a, double b, int life) {
            super(Math.max(4, life) + 3);
            this.kind = kind; this.c = c.add(0, 0.06, 0); this.a = a; this.b = b;
            Vec3d dd = new Vec3d(dx, 0, dz);
            this.d = dd.lengthSquared() < 1e-6 ? new Vec3d(0, 0, 1) : dd.normalize();
            this.s = new Vec3d(-this.d.z, 0, this.d.x);
        }
        float fill() { return Math.min(1f, (age + delta) / (ttl - 3)); }
        boolean flashing() { return age + delta >= ttl - 3; }
        /** 부채꼴 · 원 한 조각 (꼭짓점 o, 반지름 r, 각 a0~a1) */
        void wedge(VertexConsumer vc, Matrix4f m, double r, double a0, double a1, float[] col, float al) {
            Vec3d p0 = c.add(Math.cos(a0) * r, 0, Math.sin(a0) * r), p1 = c.add(Math.cos(a1) * r, 0, Math.sin(a1) * r);
            quad(vc, m, c, p0, p1, p1, col[0], col[1], col[2], al, al, al, al);
        }
        void shape(VertexConsumer vc, Matrix4f m, double k, float[] col, float al) {
            switch (kind) {
                case 0 -> { int n = 40; for (int i = 0; i < n; i++) wedge(vc, m, a * k, Math.PI * 2 * i / n, Math.PI * 2 * (i + 1) / n, col, al); }
                case 1 -> {
                    Vec3d e = c.add(d.multiply(a * k)), h = s.multiply(b / 2);
                    quad(vc, m, c.subtract(h), c.add(h), e.add(h), e.subtract(h), col[0], col[1], col[2], al, al, al, al);
                }
                default -> {
                    double base = Math.atan2(d.z, d.x), half = Math.toRadians(b);
                    int n = 24;
                    for (int i = 0; i < n; i++) wedge(vc, m, a * k, base - half + 2 * half * i / n, base - half + 2 * half * (i + 1) / n, col, al);
                }
            }
        }
        void outline(VertexConsumer vc, Matrix4f m, float[] col, float al, double w) {
            switch (kind) {
                case 0 -> { int n = 48; for (int i = 0; i < n; i++) { double a0 = Math.PI * 2 * i / n, a1 = Math.PI * 2 * (i + 1) / n;
                    flatLine(vc, m, c.add(Math.cos(a0) * a, 0, Math.sin(a0) * a), c.add(Math.cos(a1) * a, 0, Math.sin(a1) * a), w, col, al); } }
                case 1 -> {
                    Vec3d e = c.add(d.multiply(a)), h = s.multiply(b / 2);
                    flatLine(vc, m, c.subtract(h), e.subtract(h), w, col, al); flatLine(vc, m, c.add(h), e.add(h), w, col, al);
                    flatLine(vc, m, c.subtract(h), c.add(h), w, col, al); flatLine(vc, m, e.subtract(h), e.add(h), w, col, al);
                }
                default -> {
                    double base = Math.atan2(d.z, d.x), half = Math.toRadians(b);
                    int n = 24;
                    for (int i = 0; i < n; i++) { double a0 = base - half + 2 * half * i / n, a1 = base - half + 2 * half * (i + 1) / n;
                        flatLine(vc, m, c.add(Math.cos(a0) * a, 0, Math.sin(a0) * a), c.add(Math.cos(a1) * a, 0, Math.sin(a1) * a), w, col, al); }
                    flatLine(vc, m, c, c.add(Math.cos(base - half) * a, 0, Math.sin(base - half) * a), w, col, al);
                    flatLine(vc, m, c, c.add(Math.cos(base + half) * a, 0, Math.sin(base + half) * a), w, col, al);
                }
            }
        }
        @Override void tl(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            float pulse = 0.85f + 0.15f * (float) Math.sin((age + delta) * 0.9);
            if (flashing()) { float k = 1 - (age + delta - (ttl - 3)) / 3f; shape(vc, m, 1, HOT, 0.55f * k); return; }
            shape(vc, m, 1, RED, 0.13f * pulse);
            shape(vc, m, fill(), RED, 0.26f);
            outline(vc, m, RED, 0.85f * pulse, 0.08);
        }
        @Override void glow(VertexConsumer vc, Matrix4f m, ClientWorld w) {
            if (flashing()) return;
            outline(vc, m, RED, 0.45f, 0.22);
        }
    }
}
