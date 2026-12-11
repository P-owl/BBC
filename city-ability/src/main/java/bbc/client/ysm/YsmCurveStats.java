package bbc.client.ysm;

import java.util.*;
import java.util.regex.Pattern;

/**
 * 관찰 곡선 → 원리 통계 (JSON 한 줄). tools 쪽 curve_metrics.py 와 같은 정의라서 열린 파일 분석과 숫자를 그대로 견줄 수 있음.
 * 재는 것: 활동 길이 · 큰 동작 수 · 예비동작 · 오버슈트 · 동작 모양(최고 속도 위치) · 멈춤 비율 · 부모→자식 지연 ·
 * 머리카락/옷/꼬리 지연 · 얼굴 바꿈 횟수와 전환 시간 · 반복 주기 · 역할별 회전 범위.
 * 곡선(시간별 값)은 여기서 통계만 내고 버림 — 파일로 남기지 않음.
 */
final class YsmCurveStats {
    private YsmCurveStats() {}

    static final float FPS = 60f, STOP_V = 15f, ACTIVE_V = 20f, BIG = 25f;
    static final String[] MAJOR = {"root", "torso", "head", "arm_r", "arm_l", "fore_r", "fore_l", "hand_r", "hand_l", "leg_r", "leg_l", "shin_r", "shin_l"};
    static final String[] SECOND = {"hair", "cloth", "tail", "ear"};
    private static final String[][] ROLE_PAT = {
            {"root", "^(m?root|allbody|m?allbody)$"},
            {"torso", "^(upbody|upperbody|body_up|body|chest|spine|waist|mbody|bodyup|up_body)$"},
            {"head", "^(head|allhead|body_head|mhead|m?head)$"},
            {"arm_r", "^(right_?arm|arm_?right|rightarm)$"}, {"arm_l", "^(left_?arm|arm_?left|leftarm)$"},
            {"fore_r", "^(right_?fore_?arm|right_?lower_?arm|rightforearm)$"}, {"fore_l", "^(left_?fore_?arm|left_?lower_?arm|leftforearm)$"},
            {"hand_r", "^(right_?hand)$"}, {"hand_l", "^(left_?hand)$"},
            {"leg_r", "^(right_?leg|leg_?right)$"}, {"leg_l", "^(left_?leg|leg_?left)$"},
            {"shin_r", "^(right_?(lower_?leg|fore_?leg|calf|shin))$"}, {"shin_l", "^(left_?(lower_?leg|fore_?leg|calf|shin))$"},
            {"foot_r", "^(right_?foot)$"}, {"foot_l", "^(left_?foot)$"},
    };
    private static final Pattern[] ROLE_RX = new Pattern[ROLE_PAT.length];
    static { for (int i = 0; i < ROLE_PAT.length; i++) ROLE_RX[i] = Pattern.compile(ROLE_PAT[i][1]); }
    private static final Pattern FACE = Pattern.compile("eye|brow|mouth|zui|yan|mei|lid|pupil|tongren|blush|face|lian|emoji|tear");
    private static final Pattern HAIR = Pattern.compile("wuli|hair|fa$|fa\\d|ponytail|mawei|longhair|houfa|qianfa|ahoge|bang");
    private static final Pattern CLOTH = Pattern.compile("skirt|qun|cloth|coat|tie|ribbon|cape|sleeve|yifu|waitao");
    private static final Pattern TAIL = Pattern.compile("tail|wei");
    private static final Pattern EAR = Pattern.compile("ear");
    private static final Pattern FINGER = Pattern.compile("finger|thumb");

    static String role(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        for (int i = 0; i < ROLE_PAT.length; i++) if (ROLE_RX[i].matcher(n).matches()) return ROLE_PAT[i][0];
        if (FACE.matcher(n).find()) return "face";
        if (HAIR.matcher(n).find()) return "hair";
        if (CLOTH.matcher(n).find()) return "cloth";
        if (TAIL.matcher(n).find()) return "tail";
        if (EAR.matcher(n).find()) return "ear";
        if (FINGER.matcher(n).find()) return "finger";
        return "other";
    }

    static boolean major(String role) { for (String r : MAJOR) if (r.equals(role)) return true; return false; }

    // ───────────────────────── 기본 계산 ─────────────────────────

    /** 고르지 않은 표본 → 60Hz. src[ch][i], time[i] → out[i][3] (ch0..ch0+2) */
    private static float[][] resample(float[][] a, int ch0, int n, int N, float mul) {
        float[] time = a[9];
        float[][] out = new float[N][3];
        int j = 0;
        for (int i = 0; i < N; i++) {
            float tt = i / FPS;
            while (j < n - 2 && time[j + 1] < tt) j++;
            float t0 = time[j], t1 = time[Math.min(j + 1, n - 1)];
            float f = t1 > t0 ? Math.max(0, Math.min(1, (tt - t0) / (t1 - t0))) : 0;
            for (int k = 0; k < 3; k++) {
                float v0 = a[ch0 + k][j], v1 = a[ch0 + k][Math.min(j + 1, n - 1)];
                out[i][k] = (v0 + (v1 - v0) * f) * mul;
            }
        }
        return out;
    }

    private static float[] speed(float[][] rot) {
        int n = rot.length;
        float[] s = new float[n];
        for (int i = 1; i < n; i++) {
            float dx = rot[i][0] - rot[i - 1][0], dy = rot[i][1] - rot[i - 1][1], dz = rot[i][2] - rot[i - 1][2];
            s[i] = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) * FPS;
        }
        if (n < 3) return s;
        float[] o = new float[n];
        o[0] = s[0]; o[n - 1] = s[n - 1];
        for (int i = 1; i < n - 1; i++) o[i] = (s[i - 1] + s[i] + s[i + 1]) / 3f;
        return o;
    }

    private static float max(float[] v, int a, int b) { float m = 0; for (int i = a; i <= b; i++) m = Math.max(m, v[i]); return m; }

    /** 멈춤 사이 = 동작 하나 → [시작, 끝] 목록 */
    private static List<int[]> moves(float[] sp, int a0, int a1) {
        List<Integer> stops = new ArrayList<>();
        stops.add(a0);
        for (int i = a0 + 1; i < a1; i++) {
            if (sp[i] <= sp[i - 1] && sp[i] <= sp[i + 1]) {
                float loc = max(sp, Math.max(a0, i - 30), Math.min(a1, i + 29));
                if ((sp[i] < STOP_V || sp[i] < 0.15f * loc) && i - stops.get(stops.size() - 1) >= 3) stops.add(i);
            }
        }
        if (a1 - stops.get(stops.size() - 1) >= 3) stops.add(a1);
        List<int[]> out = new ArrayList<>();
        for (int k = 0; k + 1 < stops.size(); k++) out.add(new int[]{stops.get(k), stops.get(k + 1)});
        return out;
    }

    private static float[] disp(float[][] rot, int[] m) { return new float[]{rot[m[1]][0] - rot[m[0]][0], rot[m[1]][1] - rot[m[0]][1], rot[m[1]][2] - rot[m[0]][2]}; }
    private static float mag(float[] d) { return (float) Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]); }
    private static float dot(float[] p, float[] q) { return p[0] * q[0] + p[1] * q[1] + p[2] * q[2]; }

    /** 부모 속도 → 자식 속도 지연 (초). 평균 뺀 상관, 비슷하면 짧은 쪽, 끝에 붙으면 버림 */
    private static Float xlag(float[] A, float[] B, int a0, int a1, int maxlag) {
        if (A == null || B == null || max(A, a0, a1) < 30 || max(B, a0, a1) < 30) return null;
        int n = a1 - a0 + 1;
        double ma = 0, mb = 0;
        for (int i = a0; i <= a1; i++) { ma += A[i]; mb += B[i]; }
        ma /= n; mb /= n;
        double[] cs = new double[2 * maxlag + 1];
        double top = -2;
        for (int lag = -maxlag; lag <= maxlag; lag++) {
            double s = 0, na = 0, nb = 0;
            for (int i = 0; i < n; i++) {
                int j = i + lag;
                if (j < 0 || j >= n) continue;
                double x = A[a0 + i] - ma, y = B[a0 + j] - mb;
                s += x * y; na += x * x; nb += y * y;
            }
            double c = na > 0 && nb > 0 ? s / Math.sqrt(na * nb) : 0;
            cs[lag + maxlag] = c;
            top = Math.max(top, c);
        }
        if (top < 0.6) return null;
        int best = Integer.MAX_VALUE;
        for (int lag = -maxlag; lag <= maxlag; lag++) if (cs[lag + maxlag] >= top - 0.02 && Math.abs(lag) < Math.abs(best)) best = lag;
        if (Math.abs(best) >= maxlag) return null;
        return best / FPS;
    }

    /** 반복 주기: 자기상관이 0 아래로 한 번 내려간 뒤 가장 높은 봉우리 (0.5 이상) */
    private static Float period(float[] v) {
        int m = v.length;
        if (m < 40) return null;
        double mean = 0; for (float x : v) mean += x; mean /= m;
        double var = 0; for (float x : v) var += (x - mean) * (x - mean);
        if (var < 1e-9) return null;
        int hi = Math.min(240, m / 2);
        double[] cs = new double[hi + 1];
        for (int lag = 1; lag <= hi; lag++) {
            double c = 0;
            for (int i = 0; i + lag < m; i++) c += (v[i] - mean) * (v[i + lag] - mean);
            cs[lag] = c / var * m / (m - lag);
        }
        boolean dipped = false; double best = 0.5; int bl = 0;
        for (int k = 2; k < hi; k++) {
            if (cs[k] < 0) dipped = true;
            if (dipped && cs[k] >= cs[k - 1] && cs[k] >= cs[k + 1] && cs[k] > best) { best = cs[k]; bl = k; }
        }
        return bl > 0 ? bl / FPS : null;
    }

    // ───────────────────────── 한 단계 분석 ─────────────────────────

    /** buf: 뼈 → [채널 9개 + 시간][표본] (슬롯 그대로: 회전 rad · 위치 px · 크기) */
    static String analyze(String model, String phase, Map<String, float[][]> buf, int n) {
        if (n < 10) return null;
        float tEnd = 0;
        for (float[][] a : buf.values()) tEnd = Math.max(tEnd, a[9][n - 1]);
        int N = (int) (tEnd * FPS) + 1;
        if (N < 10) return null;
        Map<String, float[][]> rot = new LinkedHashMap<>(), pos = new HashMap<>(), scl = new HashMap<>();
        Map<String, float[]> sp = new HashMap<>();
        Map<String, List<String>> byRole = new LinkedHashMap<>();
        for (var e : buf.entrySet()) {
            String r = role(e.getKey());
            boolean face = r.equals("face");
            boolean want = major(r) || Arrays.asList(SECOND).contains(r) || face;
            if (!want) continue;
            float[][] a = e.getValue();
            float[][] rr = resample(a, 0, n, N, (float) (180.0 / Math.PI));
            rot.put(e.getKey(), rr);
            sp.put(e.getKey(), speed(rr));
            if (r.equals("root")) pos.put(e.getKey(), resample(a, 3, n, N, 1f));
            if (face) { pos.put(e.getKey(), resample(a, 3, n, N, 1f)); scl.put(e.getKey(), resample(a, 6, n, N, 1f)); }
            byRole.computeIfAbsent(r, k -> new ArrayList<>()).add(e.getKey());
        }
        // 역할마다 가장 많이 움직인 뼈 하나
        Map<String, String> pick = new LinkedHashMap<>();
        for (String r : MAJOR) {
            List<String> bs = byRole.get(r);
            if (bs == null) continue;
            String best = null; float bm = -1;
            for (String b : bs) { float m = max(sp.get(b), 0, N - 1); if (m > bm) { bm = m; best = b; } }
            pick.put(r, best);
        }
        // 활동 구간
        int a0 = -1, a1 = -1;
        for (int i = 0; i < N; i++) {
            boolean act = false;
            for (String b : pick.values()) if (sp.get(b)[i] > ACTIVE_V) { act = true; break; }
            if (act) { if (a0 < 0) a0 = i; a1 = i; }
        }
        if (a0 < 0 || a1 - a0 < 6) { a0 = 0; a1 = N - 1; }
        int W = a1 - a0 + 1;

        int big = 0, antic = 0, over = 0;
        List<float[]> shape = new ArrayList<>();
        List<Object[]> peaks = new ArrayList<>();
        StringBuilder rng = new StringBuilder();
        for (var e : pick.entrySet()) {
            String r = e.getKey(), b = e.getValue();
            float[][] rr = rot.get(b); float[] s = sp.get(b);
            List<int[]> mv = moves(s, a0, a1);
            for (int k = 0; k < mv.size(); k++) {
                float[] d = disp(rr, mv.get(k)); float m = mag(d);
                if (m <= BIG) continue;
                big++;
                int[] seg = mv.get(k);
                if (seg[1] - seg[0] >= 4) {
                    int pk = seg[0]; for (int i = seg[0]; i <= seg[1]; i++) if (s[i] > s[pk]) pk = i;
                    shape.add(new float[]{(pk - seg[0]) / (float) (seg[1] - seg[0]), (seg[1] - seg[0]) / FPS});
                }
                if (k > 0) { float[] pd = disp(rr, mv.get(k - 1)); float pm = mag(pd); if (pm > 2 && pm < m && dot(pd, d) < 0) antic++; }
                if (k + 1 < mv.size()) { float[] nd = disp(rr, mv.get(k + 1)); float nm = mag(nd); if (nm > 2 && nm < 0.6f * m && dot(nd, d) < 0) over++; }
            }
            int pi = a0; for (int i = a0; i <= a1; i++) if (s[i] > s[pi]) pi = i;
            peaks.add(new Object[]{Math.round(s[pi]), Math.round((pi - a0) * 100f / Math.max(1, W - 1)) / 100f, r});
            for (int ax = 0; ax < 3; ax++) {
                float mn = Float.MAX_VALUE, mx = -Float.MAX_VALUE;
                for (int i = a0; i <= a1; i++) { mn = Math.min(mn, rr[i][ax]); mx = Math.max(mx, rr[i][ax]); }
                if (mx - mn > 0.5f) rng.append(rng.length() > 0 ? ", " : "").append(q(r + ".r." + "xyz".charAt(ax))).append(": ").append(f1(mx - mn));
            }
            if (r.equals("root") && pos.containsKey(b)) {
                float[][] pp = pos.get(b);
                for (int ax = 0; ax < 3; ax++) {
                    float mn = Float.MAX_VALUE, mx = -Float.MAX_VALUE;
                    for (int i = a0; i <= a1; i++) { mn = Math.min(mn, pp[i][ax]); mx = Math.max(mx, pp[i][ax]); }
                    if (mx - mn > 0.1f) rng.append(rng.length() > 0 ? ", " : "").append(q("root.p." + "xyz".charAt(ax))).append(": ").append(f2(mx - mn));
                }
            }
        }
        // 멈춤 비율
        int still = 0;
        for (int i = a0; i <= a1; i++) {
            boolean all = !pick.isEmpty();
            for (String b : pick.values()) if (sp.get(b)[i] >= STOP_V) { all = false; break; }
            if (all) still++;
        }
        // 지연
        StringBuilder lags = new StringBuilder();
        String[][] pairs = {{"torso", "head"}, {"arm_r", "fore_r"}, {"arm_l", "fore_l"}, {"fore_r", "hand_r"}, {"fore_l", "hand_l"}, {"leg_r", "shin_r"}, {"leg_l", "shin_l"}, {"root", "torso"}};
        for (String[] p : pairs) {
            String pa = pick.get(p[0]), ch = pick.get(p[1]);
            if (pa == null || ch == null) continue;
            Float l = xlag(sp.get(pa), sp.get(ch), a0, a1, 15);
            if (l != null) lags.append(lags.length() > 0 ? ", " : "").append(q(p[0] + ">" + p[1])).append(": ").append(f3(l));
        }
        // 2차 움직임
        StringBuilder sec = new StringBuilder();
        String drv = pick.containsKey("torso") ? pick.get("torso") : pick.get("root");
        for (String r : SECOND) {
            List<String> bs = byRole.get(r);
            if (bs == null) continue;
            float rg = 0, pk = 0; String best = null;
            for (String b : bs) {
                float[][] rr = rot.get(b);
                for (int ax = 0; ax < 3; ax++) {
                    float mn = Float.MAX_VALUE, mx = -Float.MAX_VALUE;
                    for (int i = a0; i <= a1; i++) { mn = Math.min(mn, rr[i][ax]); mx = Math.max(mx, rr[i][ax]); }
                    rg = Math.max(rg, mx - mn);
                }
                float m = max(sp.get(b), a0, a1);
                if (m > pk) { pk = m; best = b; }
            }
            if (rg < 1) continue;
            Float l = drv != null && best != null ? xlag(sp.get(drv), sp.get(best), a0, a1, 24) : null;
            sec.append(sec.length() > 0 ? ", " : "").append(q(r)).append(": {\"n\": ").append(bs.size()).append(", \"range\": ").append(f1(rg))
                    .append(", \"peak\": ").append(Math.round(pk)).append(", \"lag\": ").append(l == null ? "null" : f3(l)).append('}');
        }
        // 얼굴 바꿈 (크기 · 위치 채널)
        int fsn = 0; List<Float> fsw = new ArrayList<>();
        for (var e : byRole.getOrDefault("face", List.of())) {
            for (float[][] arr : new float[][][]{scl.get(e), pos.get(e)}) {
                if (arr == null) continue;
                for (int ax = 0; ax < 3; ax++) {
                    float[] v = new float[N];
                    for (int i = 0; i < N; i++) v[i] = arr[i][ax];
                    float[] res = faceSwitch(v);
                    fsn += (int) res[0];
                    if (res[0] > 0 && res[1] >= 0) fsw.add(res[1]);
                }
            }
        }
        Collections.sort(fsw);
        // 주기
        Float per = null;
        String top = null; float tm = -1;
        for (String b : pick.values()) { float m = max(sp.get(b), 0, N - 1); if (m > tm) { tm = m; top = b; } }
        if (top != null) {
            float[][] rr = rot.get(top);
            float[] v = new float[N];
            for (int i = 0; i < N; i++) v[i] = rr[i][0] + rr[i][1] + rr[i][2];
            per = period(v);
        }
        peaks.sort((x, y) -> Integer.compare((Integer) y[0], (Integer) x[0]));
        StringBuilder pk = new StringBuilder();
        for (int i = 0; i < Math.min(4, peaks.size()); i++) {
            Object[] p = peaks.get(i);
            pk.append(i > 0 ? ", " : "").append('[').append(p[0]).append(", ").append(f2((Float) p[1])).append(", ").append(q((String) p[2])).append(']');
        }
        String shp = "null";
        if (!shape.isEmpty()) {
            float[] fr = new float[shape.size()], du = new float[shape.size()];
            for (int i = 0; i < shape.size(); i++) { fr[i] = shape.get(i)[0]; du[i] = shape.get(i)[1]; }
            Arrays.sort(fr); Arrays.sort(du);
            shp = "{\"peak_at\": " + f2(fr[fr.length / 2]) + ", \"dur\": " + f3(du[du.length / 2]) + ", \"n\": " + shape.size() + "}";
        }
        return "{\"model\": " + q(model) + ", \"name\": " + q(phase) + ", \"src\": \"game\", \"len_file\": null, \"loop\": null"
                + ", \"move_shape\": " + shp
                + ", \"active_s\": " + f2(W / FPS) + ", \"big\": " + big + ", \"antic\": " + antic + ", \"over\": " + over
                + ", \"still_frac\": " + f3(still / (float) W) + ", \"peaks_top\": [" + pk + "], \"lags\": {" + lags + "}, \"secondary\": {" + sec + "}"
                + ", \"face_switches\": " + fsn + ", \"face_trans_med\": " + (fsw.isEmpty() ? "null" : f3(fsw.get(fsw.size() / 2)))
                + ", \"period\": " + (per == null ? "null" : f2(per)) + ", \"ranges\": {" + rng + "}"
                + ", \"rec_s\": " + f2(tEnd) + ", \"samples\": " + n + "}";
    }

    /** → {바뀐 횟수, 전환 시간 중앙값(없으면 -1)} */
    private static float[] faceSwitch(float[] v) {
        float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
        for (float x : v) { lo = Math.min(lo, x); hi = Math.max(hi, x); }
        float span = hi - lo;
        if (span < 0.05f) return new float[]{0, -1};
        float th1 = lo + 0.1f * span, th9 = lo + 0.9f * span, mid = lo + 0.5f * span;
        List<Float> tr = new ArrayList<>();
        boolean state = v[0] > mid;
        for (int i = 0; i < v.length; i++) {
            boolean s = v[i] > mid;
            if (s != state) {
                int a = i; while (a > 0 && v[a - 1] > th1 && v[a - 1] < th9) a--;
                int b = i; while (b < v.length - 1 && v[b + 1] > th1 && v[b + 1] < th9) b++;
                tr.add((b - a + 1) / FPS);
                state = s;
            }
        }
        Collections.sort(tr);
        return new float[]{tr.size(), tr.isEmpty() ? -1 : tr.get(tr.size() / 2)};
    }

    // ───────────────────────── JSON 조각 ─────────────────────────

    static String q(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') sb.append('\\').append(c);
            else if (c < 0x20) sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
            else sb.append(c);
        }
        return sb.append('"').toString();
    }
    private static String f1(float v) { return String.format(Locale.ROOT, "%.1f", v); }
    private static String f2(float v) { return String.format(Locale.ROOT, "%.2f", v); }
    private static String f3(float v) { return String.format(Locale.ROOT, "%.3f", v); }
}
