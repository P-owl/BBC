package bbc.client.ysm;

import java.util.*;

/**
 * 우리 모션이 다리 · 몸통을 덮는 동안 코트 · 치마 자락이 다리를 피하고, 발바닥이 바닥에 맞게 함.
 * 모델 자체 애니메이션은 우리가 덮은 자세를 모르기 때문에, 뼈 이름에 적힌 치수를 읽어 그 자리에서 계산한다 (모델마다 데이터 파일이 필요 없음).
 *
 * 뼈 이름 규약 (모델 쪽에서 원래 옷자락 뼈의 부모로 빈 뼈를 하나 끼우면 됨):
 *  BBCCloth_방향_다리_위길이_아래길이_반너비_기울기1_기울기2_이름
 *    방향 = 자락이 벌어지는 쪽 (도: 0 앞 · 90 오른쪽 · 180 뒤 · 270 왼쪽)
 *    다리 = L R (피할 다리) + o (앞이 트인 코트: 조금 나올 땐 옆으로 벌어짐) + C 가슴 · W 허리 · H 골반 (매달린 곳)
 *    길이 · 반너비 = 픽셀 ×10 (아래길이 0 = 한 장짜리), 기울기 = 가만히 있을 때 이미 벌어진 각도 (위 · 위+아래)
 *  BBCFold_이름 = 아래 자락이 접히는 뼈 · ActBody = 손 동작 전용 몸통 뼈
 */
final class YsmCloth {
    private YsmCloth() {}

    static final class Panel {
        YsmProbe.Bone b, fold; double ux, uz, l1, l2, hw, mg, r1, r2, px, py, pz; boolean left, right, open, coatBack; int at; char kind;
    }
    static final class St {
        YsmProbe.Skel sk; List<Panel> ps = new ArrayList<>(); double[] a, c, na, nc, a0, c0; long last; boolean init, act;
        double sg = 1, k = 1;                                  // 피벗 x 부호 (그리는 공간: 오른쪽 +) · 다리 길이 비율
        double[][][] pts = new double[2][3][];                 // [왼 · 오른][앞 뒤 옆] = {뼈(0 허벅지 1 정강이), x, y, z, ...}
        YsmProbe.Bone[] trunk = new YsmProbe.Bone[7], leg = new YsmProbe.Bone[6];
    }
    private static final Map<Integer, St> ST = new HashMap<>();

    static void clear(int id) { ST.remove(id); }
    static void clearAll() { ST.clear(); }

    // ───────── 뼈대 읽기 ─────────
    static St read(YsmProbe.Skel sk) {
        St s = new St(); s.sk = sk;
        YsmProbe.Bone ll = sk.get("LeftLeg"), lk = sk.get("LeftLowerLeg"), lf = sk.get("LeftFoot"), rl = sk.get("RightLeg"), rk = sk.get("RightLowerLeg"), rf = sk.get("RightFoot");
        if (ll == null || lk == null || rl == null || rk == null) return s;
        String[] tr = {"Root", "MAllBody", "AllBody", "UpBody", "ActBody", "UpperBody", "DownBody"};
        for (int i = 0; i < 7; i++) s.trunk[i] = sk.get(tr[i]);
        s.leg = new YsmProbe.Bone[]{ll, lk, lf, rl, rk, rf};
        s.act = s.trunk[4] != null; s.sg = ll.px > 0 ? -1 : 1;
        double hip = ll.py, knee = lk.py, k = s.k = Math.max(.3, (hip - (lf != null ? lf.py : hip * .1)) / 15.47);
        for (int side = 0; side < 2; side++) for (int kd = 0; kd < 3; kd++) {
            List<Double> o = new ArrayList<>(); double g = side == 0 ? -1 : 1;
            double[][] rows = {{0, 15.5}, {0, 13.2}, {0, 11}, {0, 9.2}, {1, 8.6}, {1, 6.5}, {1, 4.5}, {1, 3.2}};
            for (double[] r : rows) for (double x : r[0] == 0 ? new double[]{.4, 1.9, 3.5} : new double[]{.4, 1.8, 3.3})
                for (double z : kd == 0 ? new double[]{r[0] == 0 ? -2.3 : -2.1} : kd == 1 ? new double[]{r[0] == 0 ? 2.3 : 2.1} : r[0] == 0 ? new double[]{-1.5, 1.5} : new double[]{-1.4, 1.4}) {
                    double y = r[0] == 0 ? hip - (17.22 - r[1]) * (hip - knee) / 8.2 : knee - (9.02 - r[1]) * k;
                    o.add(r[0]); o.add(g * x * k); o.add(y); o.add(z * k);
                }
            s.pts[side][kd] = o.stream().mapToDouble(Double::doubleValue).toArray();
        }
        for (YsmProbe.Bone b : sk.bones.values()) {
            if (!b.name.startsWith("BBCCloth_")) continue;
            String[] f = b.name.split("_");
            if (f.length < 9) continue;
            try {
                Panel p = new Panel(); double d = Math.toRadians(Double.parseDouble(f[1]));
                p.b = b; p.ux = Math.sin(d); p.uz = -Math.cos(d); p.left = f[2].indexOf('L') >= 0; p.right = f[2].indexOf('R') >= 0; p.open = f[2].indexOf('o') >= 0;
                p.at = f[2].indexOf('W') >= 0 ? 1 : f[2].indexOf('H') >= 0 ? 2 : 0;
                p.l1 = Double.parseDouble(f[3]) / 10; p.l2 = Double.parseDouble(f[4]) / 10; p.hw = Double.parseDouble(f[5]) / 10; p.r1 = Double.parseDouble(f[6]); p.r2 = Double.parseDouble(f[7]);
                p.mg = p.l2 > 0 && p.r1 == 0 ? .4 : .12; p.kind = p.uz < -.6 ? 'F' : p.uz > .6 ? 'B' : 'S'; p.fold = sk.get("BBCFold_" + f[8]);
                if (p.fold == null) { p.l1 += p.l2; p.l2 = 0; }
                p.px = s.sg * b.px; p.py = b.py; p.pz = b.pz; p.coatBack = p.at == 0 && p.kind == 'B' && p.l2 > 0;
                s.ps.add(p);
            } catch (NumberFormatException ignored) {}
        }
        int n = s.ps.size(); s.a = new double[n]; s.c = new double[n]; s.na = new double[n]; s.nc = new double[n]; s.a0 = new double[n]; s.c0 = new double[n];
        if (n > 0) { need(s, true); System.arraycopy(s.na, 0, s.a0, 0, n); System.arraycopy(s.nc, 0, s.c0, 0, n); }
        return s;
    }

    // ───────── 3x4 행렬 (행 우선) ─────────
    private static final double[] I = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0};
    static double[] rot(double x, double y, double z) {
        double cx = Math.cos(x), sx = Math.sin(x), cy = Math.cos(y), sy = Math.sin(y), cz = Math.cos(z), sz = Math.sin(z);
        return new double[]{cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx, 0, sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx, 0, -sy, cy * sx, cy * cx, 0};
    }
    static double[] mul(double[] a, double[] b) {
        double[] o = new double[12];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 4; j++) o[i * 4 + j] = a[i * 4] * b[j] + a[i * 4 + 1] * b[4 + j] + a[i * 4 + 2] * b[8 + j] + (j == 3 ? a[i * 4 + 3] : 0);
        return o;
    }
    static double[] inv(double[] m) {
        double[] o = new double[12];
        for (int i = 0; i < 3; i++) { for (int j = 0; j < 3; j++) o[i * 4 + j] = m[j * 4 + i]; o[i * 4 + 3] = -(m[i] * m[3] + m[4 + i] * m[7] + m[8 + i] * m[11]); }
        return o;
    }
    private static double[] local(St s, YsmProbe.Bone b, boolean rest) {
        if (b == null) return I;
        double[] r = rest ? rot(b.rx, b.ry, b.rz) : rot(b.m[b.at], b.m[b.at + 1], b.m[b.at + 2]); double x = s.sg * b.px, y = b.py, z = b.pz;
        for (int i = 0; i < 3; i++) r[i * 4 + 3] = (i == 0 ? x : i == 1 ? y : z) + (rest ? 0 : b.m[b.at + 3 + i]) - (r[i * 4] * x + r[i * 4 + 1] * y + r[i * 4 + 2] * z);
        return r;
    }

    // ───────── 자락마다 필요한 각도 ─────────
    private static final double D = 180 / Math.PI;
    /** 결과를 na · nc 에: 위 자락 · 아래 자락이 (매달린 몸의 아래 방향에서) 벌어져야 하는 각도 */
    static void need(St s, boolean rest) {
        double[] all = mul(mul(local(s, s.trunk[0], rest), local(s, s.trunk[1], rest)), local(s, s.trunk[2], rest));
        double[] waist = local(s, s.trunk[3], rest), chest = mul(mul(waist, local(s, s.trunk[4], rest)), local(s, s.trunk[5], rest)), hips = local(s, s.trunk[6], rest);
        double[][] at = {chest, waist, hips};
        double[][] lm = {mul(hips, local(s, s.leg[0], rest)), null, mul(hips, local(s, s.leg[3], rest)), null};
        lm[1] = mul(lm[0], local(s, s.leg[1], rest)); lm[3] = mul(lm[2], local(s, s.leg[4], rest));
        double[] buf = new double[2 * 48 * 2];
        for (int i = 0; i < s.ps.size(); i++) {
            Panel p = s.ps.get(i); double[] iv = inv(at[p.at]), W = mul(all, at[p.at]); double[][] rel = {mul(iv, lm[0]), mul(iv, lm[1]), mul(iv, lm[2]), mul(iv, lm[3])};
            int n = 0;
            for (int side = 0; side < 2; side++) {
                if (!(side == 0 ? p.left : p.right)) continue;
                double[] q = s.pts[side][p.kind == 'F' ? 0 : p.kind == 'B' ? 1 : 2];
                for (int j = 0; j < q.length; j += 4) {
                    double[] m = rel[side * 2 + (int) q[j]]; double x = q[j + 1], y = q[j + 2], z = q[j + 3];
                    double rx = m[0] * x + m[1] * y + m[2] * z + m[3] - p.px, ry = m[4] * x + m[5] * y + m[6] * z + m[7] - p.py, rz = m[8] * x + m[9] * y + m[10] * z + m[11] - p.pz;
                    if (Math.abs(rx * p.uz - rz * p.ux) > p.hw + 1.2) continue;
                    buf[n++] = rx * p.ux + rz * p.uz; buf[n++] = -ry;
                }
            }
            double fl = rest ? -1e9 : .4, ou = W[4] * p.ux + W[6] * p.uz, dn = -W[5], top = W[4] * p.px + W[5] * p.py + W[6] * p.pz + W[7];      // 바깥 · 아래로 갈 때 높이 변화
            double gu = -(W[4] * p.ux + W[6] * p.uz), gd = W[5];                                                                              // 중력 방향 (바깥, 아래)
            double a = p.r1, tol = p.l2 > 0 ? 1.2 : .5;
            for (int j = 0; j < n; j += 2) { double o = buf[j], d = buf[j + 1]; if (o > -1.5 && Math.hypot(o, d) <= p.l1 + tol && !(d < 1.2 && o < 2)) a = Math.max(a, Math.atan2(o + p.mg, d) * D); }
            a = lift(a, 150, 100, top, ou, dn, p.l1, fl + (p.l2 > 0 ? .3 : 0));
            if (p.l2 <= 0) { s.na[i] = a - p.r1; s.nc[i] = a - p.r2; continue; }
            double kx = p.l1 * Math.sin(a / D), ky = p.l1 * Math.cos(a / D), g = (Math.hypot(gu, gd) > .35 ? Math.atan2(gu, gd) * D : 0) + p.r2;
            double c = Math.max(Math.max(a - 105, Math.min(a + 25, g)), p.r2);
            for (int j = 0; j < n; j += 2) { double o = buf[j] - kx, d = buf[j + 1] - ky; if (o > -3 && d > .6 && Math.hypot(o, d) <= p.l2 + .5) c = Math.max(c, Math.atan2(o + p.mg, d) * D); }
            c = lift(c, 170, 120, top + (ou * Math.sin(a / D) + dn * Math.cos(a / D)) * p.l1, ou, dn, p.l2, fl);
            s.na[i] = a - p.r1; s.nc[i] = c - p.r2;
        }
    }
    /** 끝이 바닥 아래면 바닥에 닿는 각도까지 눕힘. 안 되면 가장 높은 쪽 */
    private static double lift(double a, int to, int lim, double top, double ou, double dn, double len, double fl) {
        if (top + (ou * Math.sin(a / D) + dn * Math.cos(a / D)) * len >= fl) return a;
        for (int t = (int) a; t < to; t += 2) if (top + (ou * Math.sin(t / D) + dn * Math.cos(t / D)) * len >= fl) return t;
        double best = -1e9, r = a;
        for (int t = (int) a; t < lim; t += 4) { double h = ou * Math.sin(t / D) + dn * Math.cos(t / D); if (h > best) { best = h; r = t; } }
        return r;
    }
    private static double sub(double n, double n0) { return n > 0 ? Math.max(0, n - n0 * Math.exp(-Math.max(0, n - n0) / 18)) : n; }     // 가만히 설 때 이미 닿는 만큼은 원래 그려진 모양
    private static double sm(double x) { x = Math.max(0, Math.min(1, x)); return x * x * (3 - 2 * x); }

    // ───────── 매 프레임 ─────────
    /** 다른 뼈를 다 쓴 뒤에 부름. w = 우리 모션이 덮은 정도, over = 모션이 직접 움직이는 뼈 */
    static void apply(int id, YsmProbe.Skel sk, float w, Set<String> over) {
        St s = ST.get(id);
        if (s == null || s.sk != sk) { s = read(sk); ST.put(id, s); }
        if (w <= .001f || (s.ps.isEmpty() && !s.act)) return;
        if (s.act) for (String n : new String[]{"ActBody", "MHead", "MAllBody"}) {       // 손 동작(휘두르기 등)이 더한 몸통 비틀기는 우리 모션 위에 얹지 않음
            YsmProbe.Bone b = sk.get(n);
            if (b == null || over.contains(n)) continue;
            float[] r = {b.rx, b.ry, b.rz, 0, 0, 0};
            for (int i = 0; i < 6; i++) b.m[b.at + i] += (r[i] - b.m[b.at + i]) * w;
        }
        if (s.act) { foot(s, 0, w, over); foot(s, 3, w, over); }
        int n = s.ps.size();
        if (n == 0) return;
        need(s, false);
        long now = System.nanoTime(); double dt = s.init ? Math.max(0, Math.min(.1, (now - s.last) / 1e9)) : 1; s.last = now; double k = Math.exp(-dt / .08), up = s.init ? 900 * dt : 1e9;
        double mxA = -1e9, mxC = -1e9;
        for (int i = 0; i < n; i++) {
            double a = sub(s.na[i], s.a0[i]), c = sub(s.nc[i], s.c0[i]);
            s.a[i] = s.init ? Math.min(s.a[i] + up, Math.max(a, s.a[i] * k + a * (1 - k))) : a; s.c[i] = s.init ? Math.min(s.c[i] + up, Math.max(c, s.c[i] * k + c * (1 - k))) : c;
            if (s.ps.get(i).coatBack) { mxA = Math.max(mxA, s.a[i]); mxC = Math.max(mxC, s.c[i]); }
        }
        s.init = true;
        for (int i = 0; i < n; i++) {
            Panel p = s.ps.get(i); double a = s.a[i], c = s.c[i];
            if (p.coatBack) { a = a * .2 + mxA * .8; c = c * .2 + mxC * .8; }               // 등판 여러 쪽은 한 장처럼
            double x = a * p.uz, z = a * p.ux, f = c - a;
            if (p.open) {                                                                   // 앞이 트인 코트: 조금 나올 땐 옆으로 벌어지고 높이 들면 다리 위로 걸쳐짐
                double m = Math.max(a, c), q = sm((a - 40) / 26), v = sm((m - 7) / 19); int g = p.right ? 1 : -1;
                x = -(Math.min(m, 40) * .30 * v * (1 - q) + a * q); z = g * (16 * v * (1 - q) + 5 * q); f *= q;
            }
            put(p.b, x, z, w);
            if (p.fold != null) put(p.fold, f * p.uz, f * p.ux, w);
        }
    }
    private static void put(YsmProbe.Bone b, double x, double z, float w) {
        float[] t = {b.rx + (float) Math.toRadians(-x), b.ry, b.rz + (float) Math.toRadians(z)};
        for (int i = 0; i < 3; i++) b.m[b.at + i] += (t[i] - b.m[b.at + i]) * w;
    }

    /** 바닥 가까이 있는 발은 발바닥을 평평하게, 떠 있는 발은 발끝을 살짝 늘어뜨림 (모델 걷기의 발목이 그대로 남지 않게) */
    private static void foot(St s, int o, float w, Set<String> over) {
        YsmProbe.Bone f = s.leg[o + 2];
        if (f == null || over.contains(f.name) || !over.contains(s.leg[o].name)) return;       // 다리를 덮은 모션일 때만
        double[] K = mul(mul(mul(mul(mul(local(s, s.trunk[0], false), local(s, s.trunk[1], false)), local(s, s.trunk[2], false)), local(s, s.trunk[6], false)), local(s, s.leg[o], false)), local(s, s.leg[o + 1], false));
        double fx = -K[2], fz = -K[10], l = Math.hypot(fx, fz), y = K[4] * s.sg * f.px + K[5] * f.py + K[6] * f.pz + K[7], g = (1 - sm((y / s.k - 2.6) / 3)) * sm((l - .15) / .3) * sm((K[5] - .1) / .3);
        double[] t = {Math.toRadians(-16), 0, 0};                                            // 떠 있을 때: 발끝 아래로
        if (g > 0) {
            fx /= Math.max(l, 1e-6); fz /= Math.max(l, 1e-6); double[] F = {-fz, 0, -fx, 0, 0, 1, 0, 0, fx, 0, -fz, 0}, R = mul(inv(K), F);
            double e = Math.asin(Math.max(-1, Math.min(1, -R[8]))), a = Math.atan2(R[9], R[10]), c = Math.atan2(R[4], R[0]), lim = Math.toRadians(70);
            double[] v = {a, e, c}; for (int i = 0; i < 3; i++) t[i] += (Math.max(-lim, Math.min(lim, v[i])) - t[i]) * g;
        }
        for (int i = 0; i < 3; i++) b(f, i, (float) t[i], w);
    }
    private static void b(YsmProbe.Bone f, int i, float t, float w) { f.m[f.at + i] += (t - f.m[f.at + i]) * w; }
}
