package bbc.client.ysm;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * 시험: YSM 이 메모리에 들고 있는 뼈대를 찾아 로그로 남기고, 뼈 슬롯 값을 직접 바꿔 봄 (게임 안 /bbcysm).
 * YSM 은 클래스 이름이 버전마다 섞여서, 이름 대신 '모양' 으로 찾음 — 문자열 1 · float 3+ · int 2+ · Vector3f 1+ 인 객체가 뼈.
 * 뼈마다 공유 float 배열 안의 12칸 슬롯(+ 옆 4칸)을 가리킴. 그리기 직전(첫 버퍼 요청)에 그 슬롯을 고치면 그 프레임 자세가 바뀜.
 * 착안: EpicYSM (Argorice, MIT) 의 YsmLiveSkeleton / YsmSkeletonOverlay. 파일을 풀지 않고 YSM 이 이미 불러 둔 객체만 봄.
 */
public final class YsmProbe {
    public static final Logger LOG = LoggerFactory.getLogger("bbc-ysm");
    public static final boolean ON = Boolean.getBoolean("bbc.ysmProbe");
    /** /bbcysm dump — 다음 렌더 몇 번을 덤프 */
    public static int armed;
    /** /bbcysm watch — 슬롯 값 로그 남은 횟수 */
    static int watch;
    /** /bbcysm bridge — 우리 모션(playerAnimator)을 YSM 뼈에 입힘 */
    public static boolean bridge;
    /** /bbcysm set · add — 뼈 이름 → 12칸 (NaN = 손대지 않음) */
    static final Map<String, float[]> SET = new LinkedHashMap<>(), ADD = new LinkedHashMap<>();

    public static boolean wanted() { return ysm() && (ON || armed > 0 || watch > 0 || bridge || listBones || surveyUntil > 0 || YsmStudy.active || YsmMotionPlayer.any() || YsmLayers.any() || YsmOutfit.any() || varsDump || findNeedle != null || !SET.isEmpty() || !ADD.isEmpty()); }
    /** /bbcysm vars — 다음 렌더에서 YSM 이 들고 있는 이름 → 숫자 묶음(몰랑 변수로 보이는 것)을 로그로 */
    static boolean varsDump;
    /** 다른 플레이어 뼈대 (UUID → 뼈대) */
    private static final Map<java.util.UUID, Skel> REMOTE = new HashMap<>();
    private static final Map<java.util.UUID, Long> REMOTE_SCAN = new HashMap<>();
    /** /bbcysm bones · survey — 뼈 목록, 몇 초 동안 각 뼈 슬롯 값의 최소·최대 (움직이는 뼈와 그 범위만, 곡선은 남기지 않음) */
    static boolean listBones;
    static long surveyUntil;
    static int surveyNo;
    static String surveyTag = "";
    static final Map<String, float[]> SURVEY = new LinkedHashMap<>();

    private static final String PKG = "com.elfmcys.";
    private static List<String> classNames;
    private static int dumps;
    private static long lastDump;
    static long lastScan;
    private static int frame;
    /** 지금 쓰는 뼈대 (내 플레이어) */
    static Skel skel;

    private YsmProbe() {}

    public static boolean ysm() { return FabricLoader.getInstance().isModLoaded("yes_steve_model"); }

    // ───────────────────────── 명령 ─────────────────────────

    public static void registerCommand() {
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(YsmStudy::tick);
        // 월드 · 서버를 옮기면 모델 인스턴스가 새로 생김 → 잡아 둔 뼈대 버림
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register((h, sender, client) -> { skel = null; lastScan = 0; REMOTE.clear(); REMOTE_SCAN.clear(); YsmLayers.clearAll(); });
        net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback.EVENT.register((d, reg) -> {
            var L = (java.util.function.Function<String, com.mojang.brigadier.builder.LiteralArgumentBuilder<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource>>)
                    net.fabricmc.fabric.api.client.command.v2.ClientCommandManager::literal;
            var word = com.mojang.brigadier.arguments.StringArgumentType.word();
            var flt = com.mojang.brigadier.arguments.FloatArgumentType.floatArg();
            var idx = com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 15);
            d.register(L.apply("bbcysm")
                .then(L.apply("dump").executes(c -> {
                    armed = 2; dumps = 0; lastDump = 0; skel = null;
                    say(c, "YSM " + (ysm() ? "있음" : "없음") + " — 다음 렌더에서 뼈대를 로그로 (logs/latest.log)");
                    return 1;
                }))
                .then(L.apply("rescan").executes(c -> { skel = null; lastScan = 0; say(c, "뼈대 다시 찾음 (다음 렌더)"); return 1; }))
                .then(L.apply("watch").executes(c -> { watch = 8; frame = 0; say(c, "슬롯 값 8번 로그"); return 1; }))
                .then(L.apply("set").then(arg("bone", word).then(arg("i", idx).then(arg("v", flt).executes(c -> {
                    put(SET, c.getArgument("bone", String.class), c.getArgument("i", Integer.class), c.getArgument("v", Float.class));
                    say(c, "set " + SET.keySet()); return 1;
                })))))
                .then(L.apply("add").then(arg("bone", word).then(arg("i", idx).then(arg("v", flt).executes(c -> {
                    put(ADD, c.getArgument("bone", String.class), c.getArgument("i", Integer.class), c.getArgument("v", Float.class));
                    say(c, "add " + ADD.keySet()); return 1;
                })))))
                .then(L.apply("clear").executes(c -> { SET.clear(); ADD.clear(); say(c, "set/add 지움"); return 1; }))
                .then(L.apply("study").executes(c -> { say(c, YsmStudy.start()); return 1; })
                    .then(L.apply("stop").executes(c -> { YsmStudy.stop(); return 1; }))
                    .then(L.apply("filter").then(arg("regex", com.mojang.brigadier.arguments.StringArgumentType.greedyString()).executes(c -> {
                        String r = c.getArgument("regex", String.class);
                        YsmStudy.filter = r.equals("*") ? null : java.util.regex.Pattern.compile(r);
                        say(c, "관찰할 애니메이션 필터: " + (YsmStudy.filter == null ? "전부" : r)); return 1;
                    })))
                    .then(L.apply("only").then(arg("model", com.mojang.brigadier.arguments.StringArgumentType.greedyString()).executes(c -> { say(c, YsmStudy.start(c.getArgument("model", String.class))); return 1; }))))
                .then(L.apply("motion").then(arg("name", word).executes(c -> {
                    var p = MinecraftClient.getInstance().player;
                    if (p != null) YsmMotionPlayer.handle(p.getId(), "ysm:" + c.getArgument("name", String.class));
                    return 1;
                })))
                .then(L.apply("reload").executes(c -> { YsmMotionPlayer.clearCache(); YsmOutfit.clearCache(); MinecraftClient.getInstance().reloadResources(); say(c, "모션 캐시 비우고 자원 다시 읽는 중"); return 1; }))
                .then(L.apply("outfit")
                        .then(L.apply("capture").then(arg("model", word).then(arg("group", word).then(arg("name", word).executes(c -> {
                            say(c, YsmOutfit.capture(skel, c.getArgument("model", String.class), c.getArgument("group", String.class), c.getArgument("name", String.class))); return 1; })))))
                        .then(L.apply("off").executes(c -> { var p = MinecraftClient.getInstance().player; if (p != null) YsmOutfit.handle(p.getId(), "ysmfit:off"); return 1; }))
                        .then(arg("spec", com.mojang.brigadier.arguments.StringArgumentType.greedyString()).executes(c -> {
                            var p = MinecraftClient.getInstance().player; if (p != null) YsmOutfit.handle(p.getId(), "ysmfit:" + c.getArgument("spec", String.class)); say(c, "옷 덮기 (내 화면만): " + c.getArgument("spec", String.class)); return 1; })))
                .then(L.apply("vars").executes(c -> { varsDump = true; say(c, "다음 렌더에서 변수 묶음을 로그로"); return 1; }))
                .then(L.apply("findstr").then(arg("text", com.mojang.brigadier.arguments.StringArgumentType.greedyString()).executes(c -> {
                    findNeedle = c.getArgument("text", String.class); say(c, "다음 렌더에서 '" + findNeedle + "' 를 가진 객체를 로그로"); return 1; })))
                .then(L.apply("faceatlas").executes(c -> { say(c, YsmStudy.atlas()); return 1; }))
                .then(L.apply("follow").then(arg("mode", word).executes(c -> {
                    String md = c.getArgument("mode", String.class);
                    if (md.equals("off")) YsmMotionPlayer.followOn = false;
                    else if (md.equals("on")) YsmMotionPlayer.followOn = true;
                    else if (md.equals("log")) YsmMotionPlayer.followLog = 60;
                    say(c, "따라오기 " + (YsmMotionPlayer.followOn ? "켬" : "끔") + (YsmMotionPlayer.followLog > 0 ? " · 기록 중" : "")); return 1;
                })))
                .then(L.apply("animnames").executes(c -> { List<String> n = animNames(skel); LOG.info("[bbc.ysm] 애니메이션 이름 {}", n); say(c, "애니메이션 이름 " + n.size() + "개 (로그)"); return 1; }))
                .then(L.apply("bones").executes(c -> { listBones = true; say(c, "다음 렌더에서 뼈 전체 목록을 로그로"); return 1; }))
                .then(L.apply("survey").then(arg("sec", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 120)).executes(c -> {
                    surveyUntil = System.currentTimeMillis() + 1000L * c.getArgument("sec", Integer.class); SURVEY.clear(); surveyTag = "s" + (++surveyNo);
                    say(c, "뼈 움직임 범위 기록 " + c.getArgument("sec", Integer.class) + "초 (" + surveyTag + ")"); return 1;
                })))
                .then(L.apply("act").then(arg("name", word).executes(c -> {   // 시험: 내 캐릭터에 모션 틀기 (YSM 층 + playerAnimator). /tick freeze · step 과 같이 쓰면 한 장씩
                    var p = MinecraftClient.getInstance().player;
                    String n = c.getArgument("name", String.class);
                    if (p != null) { if (bbc.client.BbcClient.anim()) bbc.client.BbcClient.playMotion(p, n); else YsmLayers.action(p.getId(), n); }
                    say(c, "모션 " + n + (YsmLayers.has(n) ? " (YSM 판)" : " (YSM 판 없음)")); return 1; })))
                .then(L.apply("layers").executes(c -> { YsmLayers.on = !YsmLayers.on; if (!YsmLayers.on) YsmLayers.clearAll(); say(c, "YSM 모션 층 " + (YsmLayers.on ? "켬" : "끔 (YSM 모델 자체 애니메이션만)")); return 1; }))
                .then(L.apply("bridge").executes(c -> {
                    bridge = !bridge;
                    if (!bridge && skel != null && bbc.client.BbcClient.anim()) YsmBridge.release(skel);
                    say(c, "모션 다리 " + (bridge ? "켬" : "끔") + (bbc.client.BbcClient.anim() ? "" : " (playerAnimator 없음)"));
                    return 1;
                }))
                .then(L.apply("sign").then(arg("x", flt).then(arg("y", flt).then(arg("z", flt).executes(c -> {
                    YsmBridge.SIGN[0] = c.getArgument("x", Float.class); YsmBridge.SIGN[1] = c.getArgument("y", Float.class); YsmBridge.SIGN[2] = c.getArgument("z", Float.class);
                    say(c, "팔다리 부호 " + Arrays.toString(YsmBridge.SIGN)); return 1;
                })))))
                .then(L.apply("bodysign").then(arg("x", flt).then(arg("y", flt).then(arg("z", flt).executes(c -> {
                    YsmBridge.BODY[0] = c.getArgument("x", Float.class); YsmBridge.BODY[1] = c.getArgument("y", Float.class); YsmBridge.BODY[2] = c.getArgument("z", Float.class);
                    say(c, "몸 회전 부호 " + Arrays.toString(YsmBridge.BODY)); return 1;
                })))))
                .then(L.apply("bodypos").then(arg("x", flt).then(arg("y", flt).then(arg("z", flt).executes(c -> {
                    YsmBridge.BODYPOS[0] = c.getArgument("x", Float.class); YsmBridge.BODYPOS[1] = c.getArgument("y", Float.class); YsmBridge.BODYPOS[2] = c.getArgument("z", Float.class);
                    say(c, "몸 위치 부호 " + Arrays.toString(YsmBridge.BODYPOS)); return 1;
                })))))
                .then(L.apply("bend").then(arg("arm", flt).then(arg("leg", flt).executes(c -> {
                    YsmBridge.ARM_BEND = c.getArgument("arm", Float.class); YsmBridge.LEG_BEND = c.getArgument("leg", Float.class);
                    say(c, "굽힘 부호 팔 " + YsmBridge.ARM_BEND + " 다리 " + YsmBridge.LEG_BEND); return 1;
                }))))
                .then(L.apply("play").then(arg("motion", com.mojang.brigadier.arguments.StringArgumentType.greedyString()).executes(c -> {
                    var p = MinecraftClient.getInstance().player;
                    if (p != null) bbc.client.BbcClient.playMotion(p, c.getArgument("motion", String.class));
                    return 1;
                }))));
        });
    }

    private static <T> com.mojang.brigadier.builder.RequiredArgumentBuilder<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource, T> arg(String n, com.mojang.brigadier.arguments.ArgumentType<T> t) {
        return net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument(n, t);
    }

    private static void say(com.mojang.brigadier.context.CommandContext<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource> c, String s) {
        c.getSource().sendFeedback(net.minecraft.text.Text.literal("[bbc] " + s));
    }

    private static void put(Map<String, float[]> m, String bone, int i, float v) {
        float[] a = m.computeIfAbsent(bone, k -> { float[] z = new float[12]; Arrays.fill(z, Float.NaN); return z; });
        if (i < 12) a[i] = v;
    }

    // ───────────────────────── 뼈 ─────────────────────────

    /** YSM 뼈 하나: 이름 · 피벗 · 기본 회전 · 슬롯(공유 배열 + 시작 칸) */
    public static final class Bone {
        public final String name;
        public final float[] m, aux;
        public final int at, auxAt;
        public final float px, py, pz, rx, ry, rz;
        Bone(String name, float[] m, int at, float[] aux, int auxAt, float px, float py, float pz, float rx, float ry, float rz) {
            this.name = name; this.m = m; this.at = at; this.aux = aux; this.auxAt = auxAt;
            this.px = px; this.py = py; this.pz = pz; this.rx = rx; this.ry = ry; this.rz = rz;
        }
        String slot() {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 12; i++) sb.append(i == 0 ? "" : " ").append(String.format(Locale.ROOT, "%.3f", m[at + i]));
            sb.append(" | aux");
            if (aux != null) for (int i = 0; i < 4 && auxAt + i < aux.length; i++) sb.append(' ').append(String.format(Locale.ROOT, "%.3f", aux[auxAt + i]));
            return sb.toString();
        }
    }

    /** 한 모델의 뼈대 (주인 객체 · 이름 → 뼈) */
    public static final class Skel {
        public final Object owner;
        public final Map<String, Bone> bones;
        final String path;
        /** 뼈 묶음 주인의 위 (엔티티 하나의 YSM 인스턴스로 보임) — 애니메이션 이름 찾기의 시작점 */
        Object entity;
        /** 지난 프레임 끝에 머리 회전 x 에 써 둔 값 (1ulp 만 다름) · YSM 이 마지막으로 다시 쓴 걸 본 시각 */
        float sentinel = Float.NaN;
        long aliveAt = System.currentTimeMillis();
        Skel(Object owner, Map<String, Bone> bones, String path) { this.owner = owner; this.bones = bones; this.path = path; }
        public Bone get(String n) { return bones.get(n); }
    }

    /** 뼈 객체 → Bone. 필드 순서: String 이름 · int · float×3 피벗 · float[] 슬롯 · int 시작 · float[] 옆칸 · int 시작 · Vector3f 기본 회전 */
    static Bone bone(Object o) {
        String name = null; List<Float> fl = new ArrayList<>(); List<float[]> arrs = new ArrayList<>(); List<Integer> after = new ArrayList<>();
        org.joml.Vector3f rest = null;
        float[] pending = null;
        for (Class<?> t = o.getClass(); t != null && ysmClass(t); t = t.getSuperclass())
            for (Field fd : fields(t)) {
                if (Modifier.isStatic(fd.getModifiers()) || !fd.trySetAccessible()) continue;
                try {
                    Class<?> ft = fd.getType();
                    if (ft == String.class) name = (String) fd.get(o);
                    else if (ft == float.class) fl.add(fd.getFloat(o));
                    else if (ft == float[].class) { pending = (float[]) fd.get(o); arrs.add(pending); after.add(-1); }
                    else if (ft == int.class) { if (pending != null) { after.set(after.size() - 1, fd.getInt(o)); pending = null; } }
                    else if (ft == org.joml.Vector3f.class && rest == null) rest = (org.joml.Vector3f) fd.get(o);
                } catch (Throwable ignored) {}
            }
        if (name == null || arrs.size() < 1 || fl.size() < 3) return null;
        int mi = 0;
        for (int i = 1; i < arrs.size(); i++) if (arrs.get(i) != null && (arrs.get(mi) == null || arrs.get(i).length > arrs.get(mi).length)) mi = i;
        float[] m = arrs.get(mi); int at = after.get(mi);
        if (m == null || at < 0 || at + 12 > m.length) return null;
        float[] aux = null; int auxAt = -1;
        for (int i = 0; i < arrs.size(); i++) if (i != mi) { aux = arrs.get(i); auxAt = after.get(i); }
        return new Bone(name, m, at, aux, auxAt, fl.get(0), fl.get(1), fl.get(2),
                rest == null ? 0 : rest.x, rest == null ? 0 : rest.y, rest == null ? 0 : rest.z);
    }

    // ───────────────────────── 렌더 창 ─────────────────────────

    /** 렌더 창이 열린 순간 (그 프레임 뼈대 계산이 끝나고 그리기 직전) */
    public static void onWindow(AbstractClientPlayerEntity player, Object renderer) {
        long now = System.currentTimeMillis();
        if (armed > 0 && dumps < 6 && now - lastDump >= 3000) {
            lastDump = now; dumps++; armed--;
            LOG.info("[bbc.ysm] ===== 덤프 {} : 플레이어 {} · 렌더러 {}", dumps, player.getName().getString(), renderer.getClass().getName());
            try { Skel s = walk(player, renderer, true); if (player == MinecraftClient.getInstance().player && s != null) skel = s; } catch (Throwable t) { LOG.warn("[bbc.ysm] 걷기 실패", t); }
        }
        boolean local = player == MinecraftClient.getInstance().player;
        if (!local) {
            if (YsmMotionPlayer.playing(player.getId()) || YsmLayers.active(player.getId()) || YsmOutfit.active(player.getId())) {
                Skel rs = REMOTE.get(player.getUuid());
                Long last = REMOTE_SCAN.get(player.getUuid());
                if (rs == null && (last == null || now - last > 5000)) {
                    REMOTE_SCAN.put(player.getUuid(), now);
                    try { rs = walk(player, renderer, false); } catch (Throwable t) { LOG.warn("[bbc.ysm] 걷기 실패", t); }
                    if (rs != null && !whole(rs)) { rs = null; REMOTE_SCAN.put(player.getUuid(), now - 4000); }
                    if (rs != null) { REMOTE.put(player.getUuid(), rs); LOG.info("[bbc.ysm] {} 뼈대 잡음: {}개 · 경로 {}", player.getName().getString(), rs.bones.size(), rs.path); }
                }
                if (rs != null && !fresh(rs, now)) { REMOTE.remove(player.getUuid()); REMOTE_SCAN.put(player.getUuid(), now - 4000); return; }
                YsmLayers.apply(player, rs);          // 우리 전투 모션 (자세 · 다리 · 동작 층)
                YsmOutfit.apply(player, rs);          // 긴 옷(루트 · 각성) 먼저,
                YsmMotionPlayer.apply(player, rs);    // 모션에 붙은 짧은 옷이 그 위를 덮음
                if (rs != null) mark(rs);
            }
            return;
        }
        if (varsDump) { varsDump = false; try { dumpVars(player, renderer); } catch (Throwable t) { LOG.warn("[bbc.ysm] 변수 덤프 실패", t); } }
        if (findNeedle != null) { String nd = findNeedle; findNeedle = null; try { findStr(player, renderer, nd); } catch (Throwable t) { LOG.warn("[bbc.ysm] 글자 찾기 실패", t); } }
        boolean work = watch > 0 || bridge || listBones || surveyUntil > 0 || YsmStudy.active || YsmMotionPlayer.playing(player.getId()) || YsmLayers.active(player.getId()) || YsmOutfit.active(player.getId()) || !SET.isEmpty() || !ADD.isEmpty();
        if (!work) return;
        if (skel == null) {
            if (now - lastScan < 5000) return;
            lastScan = now;
            try { skel = walk(player, renderer, false); } catch (Throwable t) { LOG.warn("[bbc.ysm] 걷기 실패", t); }
            if (skel == null) return;
            if (!whole(skel)) {   // 1인칭 팔 모델 같은 일부 뼈대를 잡으면 옷 · 모션이 안 먹음 → 1초 뒤 다시
                LOG.info("[bbc.ysm] 일부 뼈대만 잡힘 ({}개) — 다시 찾음", skel.bones.size());
                skel = null; lastScan = now - 4000;
                return;
            }
            LOG.info("[bbc.ysm] 뼈대 잡음: {}개 · 경로 {}", skel.bones.size(), skel.path);
        }
        Skel s = skel;
        if (!fresh(s, now)) {
            LOG.info("[bbc.ysm] 잡아 둔 뼈대({}개)를 YSM 이 더 안 씀 (모델이 바뀜) — 다시 찾음", s.bones.size());
            skel = null; lastScan = now - 4000;
            return;
        }
        if (watch > 0 && frame++ % 10 == 0) {
            watch--;
            for (String n : new String[]{"MRoot", "Root", "AllBody", "UpBody", "UpperBody", "Head", "RightArm", "RightForeArm", "LeftArm", "RightLeg", "RightLowerLeg"}) {
                Bone b = s.get(n);
                if (b != null) LOG.info("[bbc.ysm] 슬롯 {} 피벗({},{},{}) 기본({},{},{}) @{} = {}", n, b.px, b.py, b.pz, b.rx, b.ry, b.rz, b.at, b.slot());
            }
        }
        if (YsmStudy.recording) YsmStudy.sample(s);
        if (listBones) {
            listBones = false;
            LOG.info("[bbc.ysm] 뼈 전체 {}개 ─ 이름 피벗(x,y,z) 기본회전(라디안) | 지금 회전 위치 크기", s.bones.size());
            for (Bone b : s.bones.values())
                LOG.info(String.format(Locale.ROOT, "[bbc.ysm] 뼈 %-26s p(%.2f,%.2f,%.2f) r(%.2f,%.2f,%.2f) | %.2f %.2f %.2f  %.2f %.2f %.2f  %.2f %.2f %.2f",
                        b.name, b.px, b.py, b.pz, b.rx, b.ry, b.rz, b.m[b.at], b.m[b.at + 1], b.m[b.at + 2], b.m[b.at + 3], b.m[b.at + 4], b.m[b.at + 5], b.m[b.at + 6], b.m[b.at + 7], b.m[b.at + 8]));
        }
        if (surveyUntil > 0) {
            for (Bone b : s.bones.values()) {
                float[] r = SURVEY.computeIfAbsent(b.name, k -> { float[] z = new float[18]; for (int i = 0; i < 9; i++) { z[i] = Float.MAX_VALUE; z[9 + i] = -Float.MAX_VALUE; } return z; });
                for (int i = 0; i < 9; i++) { float v = b.m[b.at + i]; if (v < r[i]) r[i] = v; if (v > r[9 + i]) r[9 + i] = v; }
            }
            if (now > surveyUntil) {
                surveyUntil = 0;
                int moving = 0;
                for (var en : SURVEY.entrySet()) {
                    float[] r = en.getValue();
                    StringBuilder sb = new StringBuilder();
                    boolean mv = false;
                    String[] ch = {"rx", "ry", "rz", "px", "py", "pz", "sx", "sy", "sz"};
                    for (int i = 0; i < 9; i++) {
                        float span = r[9 + i] - r[i];
                        if (span > (i < 3 ? 0.02f : 0.05f)) { mv = true; sb.append(String.format(Locale.ROOT, " %s[%.2f..%.2f]", ch[i], r[i], r[9 + i])); }
                    }
                    if (mv) { moving++; LOG.info("[bbc.ysm] {} 움직임 {}:{}", surveyTag, en.getKey(), sb); }
                }
                LOG.info("[bbc.ysm] {} 끝 — 움직인 뼈 {}개 / {}", surveyTag, moving, SURVEY.size());
            }
        }
        if (bridge && bbc.client.BbcClient.anim()) YsmBridge.apply(player, s);
        else YsmLayers.apply(player, s);
        for (var en : SET.entrySet()) { Bone b = s.get(en.getKey()); if (b != null) for (int i = 0; i < 12; i++) if (!Float.isNaN(en.getValue()[i])) b.m[b.at + i] = en.getValue()[i]; }
        for (var en : ADD.entrySet()) { Bone b = s.get(en.getKey()); if (b != null) for (int i = 0; i < 12; i++) if (!Float.isNaN(en.getValue()[i])) b.m[b.at + i] += en.getValue()[i]; }
        YsmOutfit.apply(player, s);          // 긴 옷(루트 · 각성) 먼저,
        YsmMotionPlayer.apply(player, s);    // 모션에 붙은 짧은 옷이 그 위를 덮음
        mark(s);
    }

    // ───────────────────────── 찾기 ─────────────────────────

    static List<String> classNames() {
        if (classNames != null) return classNames;
        List<String> out = new ArrayList<>();
        FabricLoader.getInstance().getModContainer("yes_steve_model").ifPresent(mc -> {
            for (Path root : mc.getRootPaths()) {
                try (var s = Files.walk(root)) {
                    s.filter(p -> p.toString().endsWith(".class")).forEach(p -> {
                        String n = root.relativize(p).toString().replace('/', '.').replace('\\', '.');
                        n = n.substring(0, n.length() - 6);
                        if (n.startsWith(PKG)) out.add(n);
                    });
                } catch (Exception ignored) {}
            }
        });
        LOG.info("[bbc.ysm] YSM 클래스 {}개", out.size());
        classNames = out;
        return out;
    }

    static boolean ysmClass(Class<?> c) { return c != null && c.getName().startsWith(PKG); }

    static List<Field> fields(Class<?> c) {
        List<Field> out = new ArrayList<>();
        try { out.addAll(Arrays.asList(c.getDeclaredFields())); } catch (Throwable ignored) {}
        return out;
    }

    private static final Map<Class<?>, Boolean> BONE = new HashMap<>();
    static boolean boneShaped(Class<?> k) {
        return BONE.computeIfAbsent(k, kind -> {
            if (!ysmClass(kind)) return false;
            int s = 0, f = 0, i = 0, v = 0;
            for (Class<?> t = kind; t != null && ysmClass(t); t = t.getSuperclass())
                for (Field fd : fields(t)) {
                    if (Modifier.isStatic(fd.getModifiers())) continue;
                    Class<?> ft = fd.getType();
                    if (ft == String.class) s++; else if (ft == float.class) f++; else if (ft == int.class) i++; else if (ft == org.joml.Vector3f.class) v++;
                }
            return s == 1 && f >= 3 && i >= 2 && v >= 1;
        });
    }

    static String nameOf(Object bone) {
        for (Class<?> t = bone.getClass(); t != null && ysmClass(t); t = t.getSuperclass())
            for (Field fd : fields(t))
                if (!Modifier.isStatic(fd.getModifiers()) && fd.getType() == String.class)
                    try { if (fd.trySetAccessible() && fd.get(bone) instanceof String n) return n; } catch (Throwable ignored) {}
        return null;
    }

    static String shape(Class<?> c) {
        StringBuilder sb = new StringBuilder(c.getName());
        for (Class<?> t = c; t != null && ysmClass(t); t = t.getSuperclass())
            for (Field fd : fields(t)) if (!Modifier.isStatic(fd.getModifiers())) sb.append("\n      ").append(fd.getType().getSimpleName()).append(' ').append(fd.getName());
        return sb.toString();
    }

    static String values(Object bone) {
        StringBuilder sb = new StringBuilder();
        for (Class<?> t = bone.getClass(); t != null && ysmClass(t); t = t.getSuperclass())
            for (Field fd : fields(t)) {
                if (Modifier.isStatic(fd.getModifiers()) || !fd.trySetAccessible()) continue;
                try {
                    Object v = fd.get(bone);
                    String s = v == null ? "null" : v instanceof float[] a ? "float[" + a.length + "]" : v.getClass().isArray() ? v.getClass().getSimpleName() + "[" + Array.getLength(v) + "]" : String.valueOf(v);
                    if (s.length() > 60) s = s.substring(0, 60);
                    sb.append(fd.getName()).append('=').append(s).append("  ");
                } catch (Throwable ignored) {}
            }
        return sb.toString();
    }

    /**
     * 렌더러 · 플레이어 · YSM 정적 필드에서 시작해 너비 우선으로 내려가며 뼈 모양 객체를 모은 묶음을 찾음.
     * 뼈 20개 이상을 담은 Map 을 '뼈대' 로 보고, 가장 큰 것을 고름 (1인칭 팔 모델 같은 작은 뼈대 말고 몸 전체).
     */
    /**
     * 잡아 둔 뼈대가 아직 그려지는 모델 것인지. YSM 은 살아 있는 뼈대를 매 프레임 새로 계산해 덮어쓰므로,
     * 지난 프레임 끝에 남긴 표시(머리 회전 x 를 1ulp 올린 값)가 그대로면 아무도 안 쓰는 뼈대 —
     * YSM 메뉴에서 모델을 바꾸거나(기본 스킨 → 코토네) 월드를 옮기면 이렇게 됨. 2.5초 넘게 그러면 다시 찾음
     */
    static boolean fresh(Skel s, long now) {
        Bone h = s.get("Head");
        if (h == null) return true;
        if (Float.isNaN(s.sentinel) || Float.floatToRawIntBits(h.m[h.at]) != Float.floatToRawIntBits(s.sentinel)) s.aliveAt = now;
        return now - s.aliveAt < 2500;
    }

    static void mark(Skel s) {
        Bone h = s.get("Head");
        if (h == null) return;
        float v = Math.nextUp(h.m[h.at]);
        h.m[h.at] = v;
        s.sentinel = v;
    }

    /** 몸 전체 뼈대인지 (머리 · 팔 · 다리가 다 있어야) — 1인칭 팔 모델만 잡히는 경우 거름 */
    static boolean whole(Skel s) { return s.get("Head") != null && s.get("RightArm") != null && s.get("RightLeg") != null; }

    private static Skel walk(AbstractClientPlayerEntity player, Object renderer, boolean verbose) {
        long t0 = System.nanoTime();
        Deque<Object> q = new ArrayDeque<>();
        Map<Object, Object> parent = new IdentityHashMap<>();
        Map<Object, String> via = new IdentityHashMap<>();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        q.add(renderer); q.add(player); seen.add(renderer); seen.add(player);
        via.put(renderer, "renderer"); via.put(player, "player");
        ClassLoader cl = renderer.getClass().getClassLoader();
        for (String n : classNames()) {
            try {
                Class<?> c = Class.forName(n, false, cl);
                for (Field fd : fields(c))
                    if (Modifier.isStatic(fd.getModifiers()) && !fd.getType().isPrimitive() && fd.trySetAccessible()) {
                        Object v = fd.get(null);
                        if (v != null && seen.add(v)) { q.add(v); via.put(v, "static " + c.getSimpleName() + "." + fd.getName()); }
                    }
            } catch (Throwable ignored) {}
        }
        int nodes = 0;
        Map<Object, List<Object>> groups = new IdentityHashMap<>();
        List<Object> order = new ArrayList<>();
        Set<Class<?>> boneClasses = new LinkedHashSet<>();
        while (!q.isEmpty() && nodes < 150_000) {
            Object v = q.poll();
            nodes++;
            Class<?> c = v.getClass();
            Iterable<?> items = null;
            if (v instanceof Map<?, ?> m) items = m.values();
            else if (v instanceof Collection<?> col) items = col;
            else if (c.isArray()) {
                if (c.getComponentType().isPrimitive()) continue;
                int len = Math.min(Array.getLength(v), 2048);
                List<Object> l = new ArrayList<>(len);
                for (int i = 0; i < len; i++) l.add(Array.get(v, i));
                items = l;
            }
            if (items != null) {
                List<Object> bones = new ArrayList<>();
                int n = 0;
                for (Object e : items) {
                    if (++n > 2048) break;
                    if (e == null) continue;
                    if (boneShaped(e.getClass())) bones.add(e);
                    if (seen.add(e)) { parent.put(e, v); via.put(e, "[]"); q.add(e); }
                }
                if (bones.size() >= 6) { groups.put(v, bones); order.add(v); }
                continue;
            }
            if (boneShaped(c)) boneClasses.add(c);
            boolean descend = v == renderer || v == player || ysmClass(c) || c.getName().startsWith("java.util.") || c.getName().startsWith("it.unimi.") || c.getName().startsWith("com.google.common.collect.");
            if (!descend) continue;
            for (Class<?> t = c; t != null && t != Object.class; t = t.getSuperclass())
                for (Field fd : fields(t)) {
                    if (Modifier.isStatic(fd.getModifiers()) || fd.getType().isPrimitive()) continue;
                    if (v == player && !fd.getType().getName().startsWith(PKG) && !fd.getName().contains("ysm") && !ysmClass(t)) continue;
                    if (!fd.trySetAccessible()) continue;
                    try { Object ch = fd.get(v); if (ch != null && seen.add(ch)) { parent.put(ch, v); via.put(ch, t.getSimpleName() + "." + fd.getName()); q.add(ch); } } catch (Throwable ignored) {}
                }
        }
        // 뼈대 후보: 뼈 20개 이상 Map
        List<Skel> found = new ArrayList<>();
        Set<Object> owners = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Object g : order) {
            if (!(g instanceof Map<?, ?>) || groups.get(g).size() < 20) continue;
            Object owner = parent.get(g);
            if (owner == null || !owners.add(owner)) continue;
            Map<String, Bone> bones = new LinkedHashMap<>();
            for (Object b : groups.get(g)) { Bone bn = bone(b); if (bn != null) bones.putIfAbsent(bn.name, bn); }
            if (bones.size() >= 20) { Skel sk = new Skel(owner, bones, path(g, parent, via)); sk.entity = parent.get(owner); found.add(sk); }
        }
        // 가장 큰 뼈대 = 몸 전체 모델 (작은 것은 1인칭 팔 모델 등)
        Skel pick = null;
        for (Skel s : found) if (pick == null || s.bones.size() > pick.bones.size()) pick = s;
        if (verbose) {
            LOG.info("[bbc.ysm] 걸음 {} 객체 · {} ms · 뼈 클래스 {} · 뼈 묶음 {} · 뼈대 후보 {}", nodes, (System.nanoTime() - t0) / 1_000_000, boneClasses.size(), groups.size(), found.size());
            for (Class<?> bc : boneClasses) LOG.info("[bbc.ysm] 뼈 클래스 모양: {}", shape(bc));
            for (Skel s : found) {
                Bone ra = s.get("RightArm");
                LOG.info("[bbc.ysm] 뼈대 후보 {} 뼈 · 주인 {}@{} · 배열 {} · 경로 {}{}", s.bones.size(), s.owner.getClass().getSimpleName(), System.identityHashCode(s.owner),
                        ra == null ? "?" : System.identityHashCode(ra.m) + "[" + ra.m.length + "]", s.path, s == pick ? "  ← 고름" : "");
            }
            int gi = 0;
            for (Object g : order) {
                if (++gi > 14) break;
                List<String> names = new ArrayList<>();
                for (Object b : groups.get(g)) names.add(nameOf(b));
                LOG.info("[bbc.ysm] 묶음 {}: {} · 뼈 {}개 · 이름 {}", gi, g.getClass().getSimpleName(), names.size(), names.size() > 40 ? names.subList(0, 40) + "…" : names);
            }
            if (pick != null) for (String n : new String[]{"MRoot", "Root", "AllBody", "UpBody", "UpperBody", "Head", "RightArm", "RightForeArm", "LeftArm", "RightLeg", "RightLowerLeg"}) {
                Bone b = pick.get(n);
                if (b != null) LOG.info("[bbc.ysm] 슬롯 {} 피벗({},{},{}) 기본({},{},{}) @{} = {}", n, b.px, b.py, b.pz, b.rx, b.ry, b.rz, b.at, b.slot());
            }
        }
        return pick;
    }

    /** YSM 객체 안의 '문자열 → 숫자' 묶음 (몰랑 변수 · 모델 옵션으로 보이는 것) */
    private static void dumpVars(AbstractClientPlayerEntity player, Object renderer) {
        Deque<Object> q = new ArrayDeque<>();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        q.add(player); q.add(renderer); seen.add(player); seen.add(renderer);
        ClassLoader cl = renderer.getClass().getClassLoader();
        for (String n : classNames()) {
            try {
                Class<?> c = Class.forName(n, false, cl);
                for (Field fd : fields(c))
                    if (Modifier.isStatic(fd.getModifiers()) && !fd.getType().isPrimitive() && fd.trySetAccessible()) { Object v = fd.get(null); if (v != null && seen.add(v)) q.add(v); }
            } catch (Throwable ignored) {}
        }
        int nodes = 0, found = 0;
        while (!q.isEmpty() && nodes < 150_000 && found < 40) {
            Object v = q.poll(); nodes++;
            Class<?> c = v.getClass();
            if (v instanceof Map<?, ?> m) {
                if (m.size() > 0 && m.size() <= 400) {
                    int str = 0, num = 0;
                    for (var en : m.entrySet()) { if (en.getKey() instanceof CharSequence) str++; if (en.getValue() instanceof Number) num++; if (str > 20) break; }
                    if (str > 0 && num > 0) {
                        found++;
                        String txt = String.valueOf(m);
                        LOG.info("[bbc.ysm] 변수 묶음 {} ({}개): {}", c.getSimpleName(), m.size(), txt.length() > 1500 ? txt.substring(0, 1500) + "…" : txt);
                    }
                }
                for (Object e : m.values()) if (e != null && seen.add(e)) q.add(e);
                for (Object e : m.keySet()) if (e != null && !(e instanceof CharSequence) && seen.add(e)) q.add(e);
                continue;
            }
            if (v instanceof Collection<?> col) { int k = 0; for (Object e : col) { if (++k > 2048) break; if (e != null && seen.add(e)) q.add(e); } continue; }
            if (c.isArray()) { if (!c.getComponentType().isPrimitive()) { int len = Math.min(Array.getLength(v), 2048); for (int i = 0; i < len; i++) { Object e = Array.get(v, i); if (e != null && seen.add(e)) q.add(e); } } continue; }
            boolean descend = v == renderer || v == player || ysmClass(c) || c.getName().startsWith("java.util.") || c.getName().startsWith("it.unimi.");
            if (!descend) continue;
            for (Class<?> t = c; t != null && t != Object.class; t = t.getSuperclass())
                for (Field fd : fields(t)) {
                    if (Modifier.isStatic(fd.getModifiers()) || fd.getType().isPrimitive()) continue;
                    if (v == player && !fd.getType().getName().startsWith(PKG) && !fd.getName().contains("ysm") && !ysmClass(t)) continue;
                    if (!fd.trySetAccessible()) continue;
                    try { Object ch = fd.get(v); if (ch != null && seen.add(ch)) q.add(ch); } catch (Throwable ignored) {}
                }
        }
        LOG.info("[bbc.ysm] 변수 묶음 찾기 끝: {} 객체 · {}개", nodes, found);
    }

    static volatile String findNeedle;

    /** 모델 설정 화면 같은 데이터에서 글자를 찾아, 그 글자를 가진 객체(와 그 부모)의 필드를 로그로 — 런타임 관찰용 */
    private static void findStr(AbstractClientPlayerEntity player, Object renderer, String needle) {
        Deque<Object> q = new ArrayDeque<>();
        Map<Object, Object> parent = new IdentityHashMap<>();
        Map<Object, String> via = new IdentityHashMap<>();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        q.add(player); q.add(renderer); seen.add(player); seen.add(renderer);
        ClassLoader cl = renderer.getClass().getClassLoader();
        for (String n : classNames()) {
            try {
                Class<?> c = Class.forName(n, false, cl);
                for (Field fd : fields(c))
                    if (Modifier.isStatic(fd.getModifiers()) && !fd.getType().isPrimitive() && fd.trySetAccessible()) { Object v = fd.get(null); if (v != null && seen.add(v)) { q.add(v); via.put(v, c.getSimpleName() + "." + fd.getName()); } }
            } catch (Throwable ignored) {}
        }
        int nodes = 0, found = 0;
        while (!q.isEmpty() && nodes < 600_000 && found < 12) {
            Object v = q.poll(); nodes++;
            Class<?> c = v.getClass();
            if (v instanceof String str) {
                if (str.contains(needle)) {
                    found++;
                    Object h = parent.get(v);
                    LOG.info("[bbc.ysm] 찾음 '{}' 경로 {}", str, path(v, parent, via));
                    for (int up = 0; h != null && up < 3; up++, h = parent.get(h)) LOG.info("[bbc.ysm]   위{} {}", up, describe(h));
                }
                continue;
            }
            List<Object> kids = new ArrayList<>(); List<String> names = new ArrayList<>();
            if (v instanceof Map<?, ?> m) {
                for (var en : m.entrySet()) { if (en.getKey() != null) { kids.add(en.getKey()); names.add("key"); } if (en.getValue() != null) { kids.add(en.getValue()); names.add("[" + en.getKey() + "]"); } if (kids.size() > 8000) break; }
            } else if (v instanceof Collection<?> col) { int k = 0; for (Object e : col) { if (++k > 4096) break; if (e != null) { kids.add(e); names.add("[" + k + "]"); } } }
            else if (c.isArray()) { if (!c.getComponentType().isPrimitive()) { int len = Math.min(Array.getLength(v), 4096); for (int i = 0; i < len; i++) { Object e = Array.get(v, i); if (e != null) { kids.add(e); names.add("[" + i + "]"); } } } }
            else {
                boolean descend = v == renderer || v == player || ysmClass(c) || c.getName().startsWith("java.util.") || c.getName().startsWith("it.unimi.");
                if (!descend) continue;
                for (Class<?> t = c; t != null && t != Object.class; t = t.getSuperclass())
                    for (Field fd : fields(t)) {
                        if (Modifier.isStatic(fd.getModifiers()) || fd.getType().isPrimitive()) continue;
                        if (v == player && !fd.getType().getName().startsWith(PKG) && !fd.getName().contains("ysm") && !ysmClass(t)) continue;
                        if (!fd.trySetAccessible()) continue;
                        try { Object ch = fd.get(v); if (ch != null) { kids.add(ch); names.add(fd.getName()); } } catch (Throwable ignored) {}
                    }
            }
            for (int i = 0; i < kids.size(); i++) { Object ch = kids.get(i); if (seen.add(ch)) { q.add(ch); parent.put(ch, v); via.put(ch, names.get(i)); } }
        }
        LOG.info("[bbc.ysm] 글자 찾기 '{}' 끝: {} 객체 · {}개", needle, nodes, found);
    }

    private static final java.util.regex.Pattern STD_ANIM = java.util.regex.Pattern.compile("^(idle|walk|run|attacked|death|extra\\d+|swing_hand|use_mainhand|sneak|jump)$");

    /**
     * 지금 입은 모델의 애니메이션 '이름'만 모음 (룰렛에 보이는 이름과 같은 것). 엔티티 인스턴스에서 출발해 인스턴스 필드만 따라가며,
     * 기본 애니메이션 이름(idle · walk · extra0 …)이 열쇠로 들어 있는 묶음(Map)을 찾아 그 열쇠들을 돌려줌. 애니메이션 내용은 읽지 않음.
     */
    static List<String> animNames(Skel s) {
        List<String> out = new ArrayList<>();
        if (s == null) return out;
        Object root = s.entity != null ? s.entity : s.owner;
        Deque<Object> q = new ArrayDeque<>();
        Map<Object, Integer> depth = new IdentityHashMap<>();
        q.add(root); depth.put(root, 0);
        Set<String> keys = new LinkedHashSet<>();
        int nodes = 0, maps = 0;
        while (!q.isEmpty() && nodes < 300_000) {
            Object v = q.poll(); nodes++;
            int d = depth.get(v);
            Class<?> c = v.getClass();
            List<Object> kids = new ArrayList<>();
            if (v instanceof Map<?, ?> m) {
                boolean hit = false; int k = 0;
                for (Object key : m.keySet()) { if (++k > 4000) break; if (key instanceof String ks && STD_ANIM.matcher(ks).matches()) { hit = true; break; } }
                if (hit) { maps++; for (Object key : m.keySet()) if (key instanceof String ks) keys.add(ks); }
                k = 0;
                for (Object val : m.values()) { if (++k > 4000) break; if (val != null) kids.add(val); }
            } else if (v instanceof Collection<?> col) { int k = 0; for (Object e : col) { if (++k > 4000) break; if (e != null) kids.add(e); } }
            else if (c.isArray()) { if (!c.getComponentType().isPrimitive()) { int len = Math.min(Array.getLength(v), 4000); for (int i = 0; i < len; i++) { Object e = Array.get(v, i); if (e != null) kids.add(e); } } }
            else if (ysmClass(c) || c.getName().startsWith("java.util.") || c.getName().startsWith("it.unimi.") || c.getName().startsWith("com.google.common.collect.")) {
                for (Class<?> t = c; t != null && t != Object.class; t = t.getSuperclass())
                    for (Field fd : fields(t)) {
                        if (Modifier.isStatic(fd.getModifiers()) || fd.getType().isPrimitive() || !fd.trySetAccessible()) continue;
                        try { Object ch = fd.get(v); if (ch != null) kids.add(ch); } catch (Throwable ignored) {}
                    }
            }
            if (d >= 8) continue;
            for (Object ch : kids) if (!(ch instanceof String) && !depth.containsKey(ch)) { depth.put(ch, d + 1); q.add(ch); }
        }
        out.addAll(keys);
        LOG.info("[bbc.ysm] 애니메이션 이름 찾기: 객체 {} · 묶음 {} · 이름 {}개", nodes, maps, out.size());
        return out;
    }

    private static String describe(Object o) {
        StringBuilder sb = new StringBuilder(o.getClass().getSimpleName()).append(" {");
        if (o instanceof Collection<?> col) { sb.append("목록 ").append(col.size()).append(": ").append(trim(String.valueOf(col), 600)); return sb.append("}").toString(); }
        if (o instanceof Map<?, ?> m) { sb.append("묶음 ").append(m.size()).append(": ").append(trim(String.valueOf(m), 600)); return sb.append("}").toString(); }
        for (Class<?> t = o.getClass(); t != null && t != Object.class; t = t.getSuperclass())
            for (Field fd : fields(t)) {
                if (Modifier.isStatic(fd.getModifiers()) || !fd.trySetAccessible()) continue;
                try {
                    Object x = fd.get(o);
                    String val = x == null ? "null" : (x instanceof CharSequence || x instanceof Number || x instanceof Boolean || x instanceof Enum<?>) ? String.valueOf(x)
                            : x instanceof Collection<?> col ? "목록" + col.size() + trim(String.valueOf(col), 200) : x instanceof Map<?, ?> mm ? "묶음" + mm.size() + trim(String.valueOf(mm), 200) : x.getClass().getSimpleName();
                    sb.append(' ').append(fd.getName()).append('=').append(val);
                } catch (Throwable ignored) {}
            }
        return sb.append(" }").toString();
    }

    private static String trim(String s, int n) { return s.length() > n ? s.substring(0, n) + "…" : s; }

    private static String path(Object o, Map<Object, Object> parent, Map<Object, String> via) {
        List<String> parts = new ArrayList<>();
        for (Object at = o; at != null && parts.size() < 40; at = parent.get(at)) parts.add(via.getOrDefault(at, "?") + "(" + at.getClass().getSimpleName() + ")");
        Collections.reverse(parts);
        return String.join(" > ", parts);
    }
}
