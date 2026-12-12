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
    private static final int MAX_SAMPLES = 800;       // 60Hz 로 13초
    /** 자동 관찰: config/bbc_ysm_study_auto.txt 가 있으면 월드에 들어가고 10초 뒤 시작 (끝난 모델은 done_models.txt 에 적어 이어 하기) */
    private static int joinedTicks;
    private static boolean auto, savedPause;
    private static String restoreModel;
    private static int animShots = 2;
    /** names=std (자동 완성에 나오는 기본 이름) · custom (모델에서 찾은 이름 중 기본 아닌 것) · all */
    private static String namesMode = "std";
    // 동작이 끝났는지 (모델 자체 애니메이션은 1.5초 넘게 조용하면 다음으로)
    private static final Map<String, float[]> PREV = new HashMap<>();
    private static Map<String, Boolean> majorCache = new HashMap<>();
    private static float lastActiveT = -1, lastSampleT;

    private record Step(String tag, int ticks, boolean rec, int[] shots, Runnable start, Runnable tick) {}

    // ───────────────────────── 시작 · 멈춤 ─────────────────────────

    static String start() { return start(null); }

    /** only: 이 모델만 (null 이면 넣어 둔 모델 전부) */
    static String start(String only) { return start(only == null ? null : Set.of(only.toLowerCase(Locale.ROOT)), Set.of(), false); }

    /** only: 이 모델들만 (null = 전부) · skip: 뺄 모델 · resume: done_models.txt 에 적힌 모델은 건너뜀 */
    static String start(Set<String> only, Set<String> skip, boolean resume) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.getServer() == null || c.player == null) return "싱글플레이에서만 됩니다";
        String name = c.player.getName().getString();
        outDir = new File(c.runDirectory, "bbc_ysm_study");
        outDir.mkdirs();
        Set<String> done = new HashSet<>();
        if (resume) try { for (String l : Files.readAllLines(new File(outDir, doneFile()).toPath(), StandardCharsets.UTF_8)) done.add(l.trim().toLowerCase(Locale.ROOT)); } catch (Exception ignored) {}
        List<String> models = new ArrayList<>();
        for (String m : suggest("ysm model set " + name + " ")) {
            String id = m.replace("\"", "");
            String lo = id.toLowerCase(Locale.ROOT);
            if (id.contains("/") || id.equals("default")) continue;            // YSM 기본 내장 모델은 빼고 넣어 둔 것만
            if (lo.contains("closure")) continue;                              // 분석 금지 조건이 있는 모델
            if (only != null && !only.contains(lo)) continue;
            if (skip.contains(lo) || done.contains(lo)) continue;
            models.add(id);
        }
        if (models.isEmpty()) return "관찰할 모델이 없습니다 (config/yes_steve_model/custom · auth · 이미 끝난 모델)";
        STEPS.clear();
        for (String m : models) planModel(name, m);
        if (restoreModel != null) STEPS.add(new Step("되돌리기", 40, false, new int[0], () -> {
            List<String> tex = suggest("ysm model set " + name + " " + restoreModel + " ");
            cmd("ysm model set " + name + " " + arg(restoreModel) + " " + arg(tex.isEmpty() ? "default" : tex.get(0).replace("\"", "")) + " true");
        }, null));
        STEPS.add(new Step("끝", 1, false, new int[0], () -> finish(true), null));
        c.options.setPerspective(Perspective.THIRD_PERSON_FRONT);
        c.options.hudHidden = true;
        savedPause = c.options.pauseOnLostFocus;
        c.options.pauseOnLostFocus = false;                                    // 창이 뒤로 가도 계속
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
        if (active) c.options.pauseOnLostFocus = savedPause;
        active = false; recording = false; STEPS.clear(); cur = null;
        if (done && auto) {
            File f = new File(c.runDirectory, "config/bbc_ysm_study_auto.txt");
            if (f.exists() && !f.renameTo(new File(c.runDirectory, "config/bbc_ysm_study_auto.done.txt"))) f.delete();
        }
        auto = false;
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
            cmd("ysm model set " + name + " " + arg(m) + " " + arg(tex.isEmpty() ? "default" : tex.get(0).replace("\"", "")) + " true");
            YsmProbe.skel = null; YsmProbe.lastScan = 0;
        }, null));
        STEPS.add(new Step("뼈목록", 30, false, new int[0], () -> { YsmProbe.skel = null; YsmProbe.lastScan = 0; }, null));
        if (!namesMode.equals("custom")) {
        STEPS.add(new Step("idle", 140, true, new int[]{40, 110}, null, null));
        STEPS.add(new Step("walk", 120, true, new int[]{50}, () -> MinecraftClient.getInstance().options.forwardKey.setPressed(true), YsmStudy::circle));
        STEPS.add(new Step("run", 100, true, new int[]{50}, () -> {
            var o = MinecraftClient.getInstance().options; o.forwardKey.setPressed(true); o.sprintKey.setPressed(true);
        }, YsmStudy::circle));
        STEPS.add(new Step("sneak", 70, true, new int[]{40}, () -> {
            var o = MinecraftClient.getInstance().options; o.forwardKey.setPressed(false); o.sprintKey.setPressed(false); o.sneakKey.setPressed(true);
        }, null));
        }
        // 모델 자체 애니메이션: 입힌 뒤에 목록을 받아서 이어 붙임
        STEPS.add(new Step("목록", 10, false, new int[0], () -> {
            MinecraftClient.getInstance().options.sneakKey.setPressed(false);
            List<String> anims = animList(name);
            if (!namesMode.equals("std")) {
                List<String> found = YsmProbe.animNames(YsmProbe.skel);
                Set<String> std = new HashSet<>(anims);
                List<String> extra = new ArrayList<>();
                for (String a : found) {
                    if (std.contains(a) || a.isBlank() || a.contains("§") || a.contains("\u8bbe\u7f6e") || a.startsWith("——")) continue;
                    if (filter != null && !filter.matcher(a).find()) continue;
                    extra.add(a);
                }
                YsmProbe.LOG.info("[bbc.ysm] 관찰 {} 모델에서 찾은 이름 {}개 중 새 이름 {}개: {}", m, found.size(), extra.size(), extra);
                if (namesMode.equals("custom")) anims = extra; else anims.addAll(extra);
            }
            YsmProbe.LOG.info("[bbc.ysm] 관찰 {} 애니메이션 {}개: {}", m, anims.size(), anims);
            List<Step> add = new ArrayList<>();
            int[] shots = animShots <= 0 ? new int[0] : animShots == 1 ? new int[]{24} : new int[]{18, 48};
            for (String a : anims) {
                add.add(new Step("play_" + a, 240, true, shots, () -> cmd(playName.replace("%a", arg(a))), null));
                add.add(new Step("쉼", 30, false, new int[0], null, null));
            }
            add.add(new Step("모델끝", 1, false, new int[0], () -> {
                try { Files.writeString(new File(outDir, doneFile()).toPath(), m + "\n", StandardCharsets.UTF_8,
                        java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND); } catch (Exception ignored) {}
                YsmProbe.LOG.info("[bbc.ysm] 관찰 모델 끝: {}", m);
            }, null));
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
        if (!active) { autoTick(c); return; }
        if (c.player == null || c.getServer() == null) { finish(false); return; }
        // 모델 자체 애니메이션: 움직였다가 1.5초 넘게 조용하면 끝난 것으로 보고 다음으로 (반복 동작은 끝까지)
        if (cur != null && recording && cur.tag.startsWith("play_") && t > 40 && lastActiveT >= 0
                && (System.nanoTime() / 1e9f - startMs / 1000f) - lastActiveT > 1.5f) t = cur.ticks;
        if (cur == null || t >= cur.ticks) {
            if (cur != null && cur.rec) { recording = false; writeStats(cur.tag); }
            cur = STEPS.pollFirst();
            t = 0;
            if (cur == null) { finish(true); return; }
            Step s = cur;
            if (s.start != null) try { s.start.run(); } catch (Throwable e) { YsmProbe.LOG.warn("[bbc.ysm] 관찰 단계 오류 {}", s.tag, e); }
            if (!active || cur == null) return;     // 마지막 단계(끝)가 관찰을 닫았음
            if (s.rec) { BUF.clear(); PREV.clear(); nSample = 0; startMs = System.nanoTime() / 1_000_000L; lastActiveT = -1; lastSampleT = -1; recording = true; }
            return;
        }
        if (cur == null) return;
        if (cur.tick != null) cur.tick.run();
        for (int s : cur.shots) if (s == t) shot(c, cur.tag + "_" + t);
        t++;
    }

    private static void autoTick(MinecraftClient c) {
        if (c.player == null || c.getServer() == null) { joinedTicks = 0; return; }
        if (++joinedTicks != 200) return;
        File f = new File(c.runDirectory, "config/bbc_ysm_study_auto.txt");
        if (!f.exists()) return;
        Set<String> only = null, skip = new HashSet<>();
        restoreModel = null; animShots = 2; namesMode = "std";
        try {
            for (String l : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
                l = l.trim();
                if (l.startsWith("#") || !l.contains("=")) continue;
                String k = l.substring(0, l.indexOf('=')).trim(), v = l.substring(l.indexOf('=') + 1).trim();
                switch (k) {
                    case "models" -> { if (!v.equals("*")) { only = new HashSet<>(); for (String x : v.split(",")) if (!x.isBlank()) only.add(x.trim().toLowerCase(Locale.ROOT)); } }
                    case "exclude" -> { for (String x : v.split(",")) if (!x.isBlank()) skip.add(x.trim().toLowerCase(Locale.ROOT)); }
                    case "filter" -> filter = v.equals("*") ? null : java.util.regex.Pattern.compile(v);
                    case "restore" -> restoreModel = v.isBlank() ? null : v;
                    case "shots" -> animShots = Integer.parseInt(v);
                    case "names" -> namesMode = v;
                    default -> {}
                }
            }
        } catch (Exception e) { YsmProbe.LOG.warn("[bbc.ysm] 자동 관찰 설정 오류", e); return; }
        auto = true;
        String r = start(only, skip, true);
        YsmProbe.LOG.info("[bbc.ysm] 자동 관찰: {}", r);
        c.player.sendMessage(net.minecraft.text.Text.literal("[bbc] 자동 관찰 — " + r), false);
        if (!active) { auto = false; if (r.contains("이미 끝난")) finishAutoFile(c); }
    }

    private static String doneFile() { return namesMode.equals("std") ? "done_models.txt" : "done_models_" + namesMode + ".txt"; }

    private static void finishAutoFile(MinecraftClient c) {
        File f = new File(c.runDirectory, "config/bbc_ysm_study_auto.txt");
        if (f.exists() && !f.renameTo(new File(c.runDirectory, "config/bbc_ysm_study_auto.done.txt"))) f.delete();
    }

    /** 앞모습 작게 (가로 480) — bbc_ysm_study/shots */
    private static void shot(MinecraftClient c, String tag) {
        try (net.minecraft.client.texture.NativeImage full = ScreenshotRecorder.takeScreenshot(c.getFramebuffer())) {
            int w = 480, h = Math.max(1, full.getHeight() * w / Math.max(1, full.getWidth()));
            File dir = new File(outDir, "shots");
            dir.mkdirs();
            try (net.minecraft.client.texture.NativeImage small = new net.minecraft.client.texture.NativeImage(w, h, false)) {
                full.resizeSubRectTo(0, 0, full.getWidth(), full.getHeight(), small);
                small.writeTo(new File(dir, safe(model) + "__" + safe(tag) + ".png"));
            }
        } catch (Throwable e) { YsmProbe.LOG.warn("[bbc.ysm] 스크린샷 실패", e); }
    }

    // ───────────────────────── 표본 (렌더 창) ─────────────────────────

    /** 그리기 직전: 이 프레임의 뼈 슬롯 값을 잠깐 모아 둠 (단계가 끝나면 통계만 내고 버림) */
    static void sample(YsmProbe.Skel s) {
        if (!recording || nSample >= MAX_SAMPLES) return;
        float now = (System.nanoTime() / 1_000_000L - startMs) / 1000f;
        if (lastSampleT >= 0 && now - lastSampleT < 1f / 60f) return;       // 60Hz 로 고르게
        float dt = lastSampleT >= 0 ? now - lastSampleT : 0;
        lastSampleT = now;
        boolean act = false;
        for (YsmProbe.Bone b : s.bones.values()) {
            float[][] a = BUF.computeIfAbsent(b.name, k -> new float[10][MAX_SAMPLES]);
            for (int i = 0; i < 9; i++) a[i][nSample] = b.m[b.at + i];
            a[9][nSample] = now;
            if (majorCache.computeIfAbsent(b.name, k -> YsmCurveStats.major(YsmCurveStats.role(k)))) {
                float[] p = PREV.get(b.name);
                float x = b.m[b.at], y = b.m[b.at + 1], z = b.m[b.at + 2];
                if (p != null && dt > 0) {
                    double d = Math.sqrt((x - p[0]) * (x - p[0]) + (y - p[1]) * (y - p[1]) + (z - p[2]) * (z - p[2]));
                    if (Math.toDegrees(d) / dt > YsmCurveStats.ACTIVE_V) act = true;
                }
                PREV.put(b.name, new float[]{x, y, z});
            }
        }
        if (act) lastActiveT = now;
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
        try {
            String js = YsmCurveStats.analyze(model, phase.startsWith("play_") ? phase.substring(5) : phase, BUF, n);
            if (js != null) Files.writeString(new File(outDir, safe(model) + ".jsonl").toPath(), js + "\n", StandardCharsets.UTF_8,
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (Throwable e) { YsmProbe.LOG.warn("[bbc.ysm] 원리 통계 실패 {}", phase, e); }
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

    /** 명령 칸: 영문·숫자·_-.+ 만이면 그대로, 아니면 따옴표 (한자 · 공백 · # 들어간 이름) */
    private static String arg(String a) {
        if (a.matches("[0-9A-Za-z_.+-]+")) return a;
        return "\"" + a.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String safe(String s) { return s.replaceAll("[^0-9A-Za-z가-힣._-]", "_"); }
}
