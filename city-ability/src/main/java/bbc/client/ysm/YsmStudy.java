package bbc.client.ysm;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.util.ScreenshotRecorder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/**
 * 관찰 모드 (/bbcysm study) — 싱글플레이 전용. 깔린 YSM 모델을 하나씩 입혀 보고, 대기 · 걷기 · 달리기 · 웅크리기 ·
 * 모델 자체 애니메이션(/ysm play)을 차례로 틀면서 뼈가 어떻게 움직이는지 '통계만' 남김.
 * 남기는 것: 뼈마다 움직인 범위 · 평균 · 흔들림 크기 · 초당 꺾임 수(키포즈 밀도) · 반복 주기 + 앞모습 스크린샷.
 * 곡선(시간별 값) 자체는 메모리에서 통계를 낸 뒤 버림 — 파일을 풀지도, 애니메이션 데이터를 옮겨 적지도 않음.
 * 사용 허락에서 분석을 막은 모델(Closure)은 건너뜀.
 */
public final class YsmStudy {
    private YsmStudy() {}

    static boolean active, recording;
    /** /bbcysm study filter <정규식> — 모델 자체 애니메이션 중 이름이 맞는 것만 (null = 전부) */
    static java.util.regex.Pattern filter;
    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static Step cur;
    private static int t;
    private static String model = "?", playName;
    private static File outDir;
    private static final Map<String, float[][]> BUF = new LinkedHashMap<>();   // 뼈 → [채널][표본]
    private static int nSample;
    private static long startMs;
    private static final int MAX_SAMPLES = 1200;

    private record Step(String tag, int ticks, boolean rec, int[] shots, Runnable start, Runnable tick) {}

    // ───────────────────────── 시작 · 멈춤 ─────────────────────────

    static String start() { return start(null); }

    /** only: 이 모델만 (null 이면 넣어 둔 모델 전부) */
    static String start(String only) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.getServer() == null || c.player == null) return "싱글플레이에서만 됩니다";
        String name = c.player.getName().getString();
        List<String> models = new ArrayList<>();
        for (String m : suggest("ysm model set " + name + " ")) {
            String id = m.replace("\"", "");
            if (id.contains("/") || id.equals("default")) continue;            // YSM 기본 내장 모델은 빼고 넣어 둔 것만
            if (id.toLowerCase(Locale.ROOT).contains("closure")) continue;     // 분석 금지 조건이 있는 모델
            if (only != null && !id.equalsIgnoreCase(only)) continue;
            models.add(id);
        }
        if (models.isEmpty()) return "관찰할 모델이 없습니다 (config/yes_steve_model/custom · auth)";
        outDir = new File(c.runDirectory, "bbc_ysm_study");
        outDir.mkdirs();
        STEPS.clear();
        for (String m : models) planModel(name, m);
        STEPS.add(new Step("끝", 1, false, new int[0], () -> finish(true), null));
        c.options.setPerspective(Perspective.THIRD_PERSON_FRONT);
        c.options.hudHidden = true;
        active = true; cur = null; t = 0;
        YsmProbe.LOG.info("[bbc.ysm] 관찰 시작: 모델 {} → {}", models.size(), models);
        return "관찰 시작: 모델 " + models.size() + "개 (" + String.join(", ", models) + ") — 평평한 곳에 서 있어 주세요. 결과: bbc_ysm_study 폴더";
    }

    static void stop() { if (active) finish(false); }

    /** 표정 지도 (/bbcysm faceatlas): 얼굴 뼈를 하나씩 앞으로 꺼내고(위치 z +0.3 · 크기 1) 앞모습을 찍음 */
    static String atlas() {
        MinecraftClient c = MinecraftClient.getInstance();
        YsmProbe.Skel s = YsmProbe.skel;
        if (c.player == null || s == null) return "먼저 /bbcysm dump 로 뼈대를 잡으세요";
        java.util.regex.Pattern face = java.util.regex.Pattern.compile("(?i)(mouth|eye|brow|emoji|love|hong|cute|yingcang|lid|face|xiaoshi|pupli|nunu|saihong|lian)");
        List<String> bones = new ArrayList<>();
        for (String n : s.bones.keySet()) if (face.matcher(n).find()) bones.add(n);
        outDir = new File(c.runDirectory, "bbc_ysm_study");
        outDir.mkdirs();
        STEPS.clear();
        STEPS.add(new Step("atlas_base", 20, false, new int[]{15}, () -> YsmProbe.SET.clear(), null));
        for (String b : bones) {
            STEPS.add(new Step("atlas_" + b, 18, false, new int[]{14}, () -> {
                YsmProbe.SET.clear();
                float[] a = new float[12]; Arrays.fill(a, Float.NaN);
                a[5] = 0.3f; a[6] = 1f; a[7] = 1f; a[8] = 1f;
                YsmProbe.SET.put(b, a);
            }, null));
        }
        STEPS.add(new Step("끝", 1, false, new int[0], () -> { YsmProbe.SET.clear(); finish(true); }, null));
        model = "atlas";
        c.options.setPerspective(Perspective.THIRD_PERSON_FRONT);
        c.options.hudHidden = true;
        active = true; cur = null; t = 0;
        return "표정 지도: 얼굴 뼈 " + bones.size() + "개";
    }

    private static void finish(boolean done) {
        MinecraftClient c = MinecraftClient.getInstance();
        release(c);
        c.options.hudHidden = false;
        active = false; recording = false; STEPS.clear(); cur = null;
        if (c.player != null) c.player.sendMessage(net.minecraft.text.Text.literal("[bbc] 관찰 " + (done ? "끝" : "멈춤") + " — bbc_ysm_study 폴더"), false);
        YsmProbe.LOG.info("[bbc.ysm] 관찰 {}", done ? "끝" : "멈춤");
    }

    private static void release(MinecraftClient c) {
        c.options.forwardKey.setPressed(false);
        c.options.sprintKey.setPressed(false);
        c.options.sneakKey.setPressed(false);
    }

    // ───────────────────────── 계획 ─────────────────────────

    private static void planModel(String name, String m) {
        STEPS.add(new Step("입히기", 70, false, new int[0], () -> {
            model = m;
            List<String> tex = suggest("ysm model set " + name + " " + m + " ");
            cmd("ysm model disable " + name + " false");      // 자기 스킨 모드(YSM Own Skin)가 꺼 둔 경우
            cmd("ysm model set " + name + " " + m + " " + (tex.isEmpty() ? "default" : tex.get(0).replace("\"", "")) + " true");
            YsmProbe.skel = null; YsmProbe.lastScan = 0;
        }, null));
        STEPS.add(new Step("뼈목록", 30, false, new int[0], () -> { YsmProbe.skel = null; YsmProbe.lastScan = 0; }, null));
        STEPS.add(new Step("idle", 140, true, new int[]{40, 110}, null, null));
        STEPS.add(new Step("walk", 120, true, new int[]{50}, () -> MinecraftClient.getInstance().options.forwardKey.setPressed(true), YsmStudy::circle));
        STEPS.add(new Step("run", 100, true, new int[]{50}, () -> {
            var o = MinecraftClient.getInstance().options; o.forwardKey.setPressed(true); o.sprintKey.setPressed(true);
        }, YsmStudy::circle));
        STEPS.add(new Step("sneak", 70, true, new int[]{40}, () -> {
            var o = MinecraftClient.getInstance().options; o.forwardKey.setPressed(false); o.sprintKey.setPressed(false); o.sneakKey.setPressed(true);
        }, null));
        // 모델 자체 애니메이션: 입힌 뒤에 목록을 받아서 이어 붙임
        STEPS.add(new Step("목록", 10, false, new int[0], () -> {
            MinecraftClient.getInstance().options.sneakKey.setPressed(false);
            List<String> anims = animList(name);
            YsmProbe.LOG.info("[bbc.ysm] 관찰 {} 애니메이션 {}개: {}", m, anims.size(), anims);
            List<Step> add = new ArrayList<>();
            for (String a : anims) {
                add.add(new Step("play_" + safe(a), 200, true, new int[]{10, 30, 60, 100, 150, 195}, () -> cmd(playName.replace("%a", a)), null));
                add.add(new Step("쉼", 30, false, new int[0], null, null));
            }
            for (int i = add.size() - 1; i >= 0; i--) STEPS.addFirst(add.get(i));
        }, null));
    }

    /** /ysm play 의 자리 모양을 자동 완성으로 알아냄 (플레이어 자리가 있으면 이름을 넣고) */
    private static List<String> animList(String name) {
        List<String> top = suggest("ysm play ");
        List<String> out = new ArrayList<>();
        boolean player = top.stream().anyMatch(s -> s.equals(name) || s.startsWith("@"));
        String head = player ? "ysm play " + name + " " : "ysm play ";
        int all = 0;
        for (String s : suggest(head)) {
            String a = s.replace("\"", "");
            if (a.isBlank() || a.equals(name) || a.startsWith("@") || a.startsWith("——")) continue;
            all++;
            if (filter == null || filter.matcher(a).find()) out.add(a);
        }
        YsmProbe.LOG.info("[bbc.ysm] 관찰 애니메이션 전체 {}개 중 거른 뒤 {}개 (필터 {})", all, out.size(), filter);
        playName = head + "%a";
        YsmProbe.LOG.info("[bbc.ysm] 관찰 /ysm play 자리: {} (첫 칸 제안 {})", head, top.size() > 8 ? top.subList(0, 8) : top);
        return out;
    }

    private static void circle() {
        var p = MinecraftClient.getInstance().player;
        if (p != null) { p.setYaw(p.getYaw() + 3f); p.setHeadYaw(p.getYaw()); }
    }

    // ───────────────────────── 진행 (클라이언트 틱) ─────────────────────────

    static void tick(MinecraftClient c) {
        if (!active) return;
        if (c.player == null || c.getServer() == null) { finish(false); return; }
        if (cur == null || t >= cur.ticks) {
            if (cur != null && cur.rec) { recording = false; writeStats(cur.tag); }
            cur = STEPS.pollFirst();
            t = 0;
            if (cur == null) { finish(true); return; }
            Step s = cur;
            if (s.start != null) try { s.start.run(); } catch (Throwable e) { YsmProbe.LOG.warn("[bbc.ysm] 관찰 단계 오류 {}", s.tag, e); }
            if (!active || cur == null) return;     // 마지막 단계(끝)가 관찰을 닫았음
            if (s.rec) { BUF.clear(); nSample = 0; startMs = System.currentTimeMillis(); recording = true; }
            return;
        }
        if (cur == null) return;
        if (cur.tick != null) cur.tick.run();
        for (int s : cur.shots) if (s == t) shot(c, cur.tag + "_" + t);
        t++;
    }

    private static void shot(MinecraftClient c, String tag) {
        try {
            ScreenshotRecorder.saveScreenshot(c.runDirectory, "ysmstudy_" + safe(model) + "_" + safe(tag) + ".png", c.getFramebuffer(), msg -> {});
        } catch (Throwable e) { YsmProbe.LOG.warn("[bbc.ysm] 스크린샷 실패", e); }
    }

    // ───────────────────────── 표본 (렌더 창) ─────────────────────────

    /** 그리기 직전: 이 프레임의 뼈 슬롯 값을 잠깐 모아 둠 (단계가 끝나면 통계만 내고 버림) */
    static void sample(YsmProbe.Skel s) {
        if (!recording || nSample >= MAX_SAMPLES) return;
        for (YsmProbe.Bone b : s.bones.values()) {
            float[][] a = BUF.computeIfAbsent(b.name, k -> new float[10][MAX_SAMPLES]);
            for (int i = 0; i < 9; i++) a[i][nSample] = b.m[b.at + i];
            a[9][nSample] = (System.currentTimeMillis() - startMs) / 1000f;
        }
        nSample++;
    }

    // ───────────────────────── 통계 ─────────────────────────

    private static final String[] CH = {"rx", "ry", "rz", "px", "py", "pz", "sx", "sy", "sz"};

    private static void writeStats(String phase) {
        int n = nSample;
        if (n < 10) { YsmProbe.LOG.info("[bbc.ysm] 관찰 {} {}: 표본 부족 ({})", model, phase, n); return; }
        StringBuilder sb = new StringBuilder();
        float dur = 0;
        int moving = 0;
        List<String> top = new ArrayList<>();
        List<float[]> rank = new ArrayList<>();
        int bi = 0;
        List<String> names = new ArrayList<>(BUF.keySet());
        sb.append("# ").append(model).append(" / ").append(phase).append(" — 표본 ").append(n).append('\n');
        sb.append("# 뼈 채널 최소 최대 평균 표준편차 초당꺾임 주기(초)\n");
        for (String bone : names) {
            float[][] a = BUF.get(bone);
            dur = Math.max(dur, a[9][n - 1]);
            boolean any = false;
            float best = 0;
            for (int ch = 0; ch < 9; ch++) {
                float[] v = a[ch];
                float mn = Float.MAX_VALUE, mx = -Float.MAX_VALUE; double sum = 0, sq = 0;
                for (int i = 0; i < n; i++) { float x = v[i]; mn = Math.min(mn, x); mx = Math.max(mx, x); sum += x; sq += x * x; }
                float span = mx - mn;
                if (span < (ch < 3 ? 0.02f : 0.05f)) continue;
                any = true;
                double mean = sum / n, sd = Math.sqrt(Math.max(0, sq / n - mean * mean));
                float turns = extrema(v, n, span * 0.08f) / Math.max(0.1f, a[9][n - 1]);
                float period = period(v, a[9], n);
                sb.append(String.format(Locale.ROOT, "%s %s %.3f %.3f %.3f %.3f %.2f %s%n", bone, CH[ch], mn, mx, mean, sd, turns, period > 0 ? String.format(Locale.ROOT, "%.2f", period) : "-"));
                if (ch < 3) best = Math.max(best, span);
            }
            if (any) { moving++; rank.add(new float[]{best, bi}); }
            bi++;
        }
        rank.sort((x, y) -> Float.compare(y[0], x[0]));
        for (int i = 0; i < Math.min(12, rank.size()); i++) top.add(names.get((int) rank.get(i)[1]) + String.format(Locale.ROOT, "(%.0f°)", Math.toDegrees(rank.get(i)[0])));
        try { Files.writeString(new File(outDir, safe(model) + "__" + safe(phase) + ".txt").toPath(), sb.toString(), StandardCharsets.UTF_8); }
        catch (Exception e) { YsmProbe.LOG.warn("[bbc.ysm] 관찰 기록 실패", e); }
        YsmProbe.LOG.info("[bbc.ysm] 관찰 {} {}: {}초 · 표본 {} · 움직인 뼈 {}/{} · 크게 움직인 뼈 {}", model, phase, String.format(Locale.ROOT, "%.1f", dur), n, moving, names.size(), top);
        if (phase.equals("idle")) writeBones();
        BUF.clear();
    }

    /** 뼈대 구조 (이름 · 피벗 · 기본 회전) — 모델마다 한 번 */
    private static void writeBones() {
        YsmProbe.Skel s = YsmProbe.skel;
        if (s == null) return;
        StringBuilder sb = new StringBuilder("# 이름 피벗x 피벗y 피벗z 기본rx ry rz\n");
        for (YsmProbe.Bone b : s.bones.values())
            sb.append(String.format(Locale.ROOT, "%s %.2f %.2f %.2f %.3f %.3f %.3f%n", b.name, b.px, b.py, b.pz, b.rx, b.ry, b.rz));
        try { Files.writeString(new File(outDir, safe(model) + "__bones.txt").toPath(), sb.toString(), StandardCharsets.UTF_8); } catch (Exception ignored) {}
    }

    /** 방향이 바뀐 횟수 (잔떨림 무시) — 키포즈 밀도의 대략 */
    private static int extrema(float[] v, int n, float eps) {
        int count = 0, dir = 0; float anchor = v[0];
        for (int i = 1; i < n; i++) {
            float d = v[i] - anchor;
            if (dir >= 0 && d < -eps) { if (dir > 0) count++; dir = -1; anchor = v[i]; }
            else if (dir <= 0 && d > eps) { if (dir < 0) count++; dir = 1; anchor = v[i]; }
            else if ((dir > 0 && v[i] > anchor) || (dir < 0 && v[i] < anchor)) anchor = v[i];
        }
        return count;
    }

    /** 반복 주기: 30Hz 로 다시 뽑아 자기상관이 가장 높은 지연 (0.15~4초, 상관 0.5 이상일 때만) */
    private static float period(float[] v, float[] time, int n) {
        float total = time[n - 1];
        int m = (int) (total * 30);
        if (m < 20) return 0;
        float[] r = new float[m];
        int j = 0;
        for (int i = 0; i < m; i++) {
            float tt = i / 30f;
            while (j < n - 2 && time[j + 1] < tt) j++;
            float t0 = time[j], t1 = time[j + 1];
            float f = t1 > t0 ? Math.max(0, Math.min(1, (tt - t0) / (t1 - t0))) : 0;
            r[i] = v[j] + (v[j + 1] - v[j]) * f;
        }
        double mean = 0; for (float x : r) mean += x; mean /= m;
        double var = 0; for (float x : r) var += (x - mean) * (x - mean);
        if (var < 1e-9) return 0;
        int lo = 5, hi = Math.min(120, m / 2);
        double best = 0.5; int bestLag = 0;
        for (int lag = lo; lag <= hi; lag++) {
            double c = 0;
            for (int i = 0; i + lag < m; i++) c += (r[i] - mean) * (r[i + lag] - mean);
            c = c / var * m / (m - lag);
            if (c > best) { best = c; bestLag = lag; }
        }
        return bestLag / 30f;
    }

    // ───────────────────────── 서버 명령 (싱글플레이 내장 서버) ─────────────────────────

    private static void cmd(String c) {
        var server = MinecraftClient.getInstance().getServer();
        if (server == null) return;
        server.execute(() -> server.getCommandManager().executeWithPrefix(server.getCommandSource(), c));
        YsmProbe.LOG.info("[bbc.ysm] 관찰 명령: /{}", c);
    }

    private static List<String> suggest(String partial) {
        var server = MinecraftClient.getInstance().getServer();
        List<String> out = new ArrayList<>();
        if (server == null) return out;
        try {
            var list = server.submit(() -> {
                List<String> l = new ArrayList<>();
                try {
                    var disp = server.getCommandManager().getDispatcher();
                    var sg = disp.getCompletionSuggestions(disp.parse(partial, server.getCommandSource())).get(5, java.util.concurrent.TimeUnit.SECONDS);
                    for (var x : sg.getList()) l.add(x.getText());
                } catch (Exception e) { YsmProbe.LOG.warn("[bbc.ysm] 자동 완성 오류: {}", partial, e); }
                return l;
            }).get(8, java.util.concurrent.TimeUnit.SECONDS);
            out.addAll(list);
        } catch (Throwable e) { YsmProbe.LOG.warn("[bbc.ysm] 자동 완성 실패: {}", partial, e); }
        return out;
    }

    private static String safe(String s) { return s.replaceAll("[^0-9A-Za-z가-힣._-]", "_"); }
}
