package bbc.client.ysm;

import net.fabricmc.loader.api.FabricLoader;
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
 * 시험: YSM 이 메모리에 들고 있는 뼈대를 찾아 로그로 (뼈 이름 · 뼈 객체 모양 · 행렬 배열). -Dbbc.ysmProbe=true 일 때만.
 * YSM 은 클래스 이름이 버전마다 섞여서, 이름 대신 '모양' 으로 찾음 — 문자열 1 · float 3+ · int 2+ · Vector3f 1+ 인 객체가 뼈.
 * 착안: EpicYSM (Argorice, MIT) 의 YsmLiveSkeleton. 파일을 풀지 않고 YSM 이 이미 불러 둔 객체만 봄.
 */
public final class YsmProbe {
    public static final Logger LOG = LoggerFactory.getLogger("bbc-ysm");
    public static final boolean ON = Boolean.getBoolean("bbc.ysmProbe");
    /** 게임 안에서 /bbcysm dump 로 켬 — 다음 렌더 몇 번을 덤프 */
    public static int armed;
    public static boolean wanted() { return (ON || armed > 0) && ysm(); }

    /** 클라이언트 명령 /bbcysm dump */
    public static void registerCommand() {
        net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback.EVENT.register((d, reg) ->
            d.register(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("bbcysm")
                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("dump").executes(c -> {
                    armed = 2; dumps = 0; lastDump = 0;
                    c.getSource().sendFeedback(net.minecraft.text.Text.literal("[bbc] YSM " + (ysm() ? "있음" : "없음") + " — 다음 렌더에서 뼈대를 로그로 (logs/latest.log)"));
                    return 1;
                }))));
    }
    private static final String PKG = "com.elfmcys.";
    private static List<String> classNames;
    private static int dumps;
    private static long lastDump;

    private YsmProbe() {}

    public static boolean ysm() { return FabricLoader.getInstance().isModLoaded("yes_steve_model"); }

    /** 렌더 창이 열린 순간 (뼈대 자세가 계산된 뒤) — 몇 번만 덤프 */
    public static void onWindow(AbstractClientPlayerEntity player, Object renderer) {
        long now = System.currentTimeMillis();
        if (dumps >= 6 || now - lastDump < 3000) return;
        lastDump = now;
        dumps++;
        if (armed > 0) armed--;
        LOG.info("[bbc.ysm] ===== 덤프 {} : 플레이어 {} · 렌더러 {}", dumps, player.getName().getString(), renderer.getClass().getName());
        StackTraceElement[] st = Thread.currentThread().getStackTrace();
        StringBuilder sb = new StringBuilder();
        for (int i = 2; i < Math.min(st.length, 45); i++) sb.append(" <- ").append(st[i].getClassName().replace("net.minecraft.client.render.", "mc.")).append('.').append(st[i].getMethodName());
        LOG.info("[bbc.ysm] 호출 경로:{}", sb);
        try { walk(player, renderer); } catch (Throwable t) { LOG.warn("[bbc.ysm] 걷기 실패", t); }
    }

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

    /** 렌더러 · 플레이어 · YSM 정적 필드에서 시작해 너비 우선으로 내려가며 뼈 모양 객체를 모은 묶음을 찾음 */
    private static void walk(AbstractClientPlayerEntity player, Object renderer) {
        long t0 = System.nanoTime();
        Deque<Object> q = new ArrayDeque<>();
        Map<Object, Object> parent = new IdentityHashMap<>();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        q.add(renderer); q.add(player); seen.add(renderer); seen.add(player);
        ClassLoader cl = renderer.getClass().getClassLoader();
        for (String n : classNames()) {
            try {
                Class<?> c = Class.forName(n, false, cl);
                for (Field fd : fields(c))
                    if (Modifier.isStatic(fd.getModifiers()) && !fd.getType().isPrimitive() && fd.trySetAccessible()) {
                        Object v = fd.get(null);
                        if (v != null && seen.add(v)) q.add(v);
                    }
            } catch (Throwable ignored) {}
        }
        int nodes = 0;
        Map<Object, List<Object>> groups = new IdentityHashMap<>();   // 뼈를 담은 묶음 → 뼈들
        Map<Object, Object> groupOwner = new IdentityHashMap<>();
        Set<Class<?>> boneClasses = new LinkedHashSet<>();
        while (!q.isEmpty() && nodes < 150_000) {
            Object v = q.poll();
            nodes++;
            Class<?> c = v.getClass();
            if (v instanceof Map<?, ?> m) {
                List<Object> bones = new ArrayList<>();
                int n = 0;
                for (Object e : m.values()) { if (++n > 2048) break; if (e != null && boneShaped(e.getClass())) bones.add(e); if (e != null && seen.add(e)) { parent.put(e, v); q.add(e); } }
                if (bones.size() >= 6) { groups.put(v, bones); groupOwner.put(v, parent.get(v)); }
                continue;
            }
            if (v instanceof Collection<?> col) {
                List<Object> bones = new ArrayList<>();
                int n = 0;
                for (Object e : col) { if (++n > 2048) break; if (e != null && boneShaped(e.getClass())) bones.add(e); if (e != null && seen.add(e)) { parent.put(e, v); q.add(e); } }
                if (bones.size() >= 6) { groups.put(v, bones); groupOwner.put(v, parent.get(v)); }
                continue;
            }
            if (c.isArray()) {
                if (c.getComponentType().isPrimitive()) continue;
                int len = Math.min(Array.getLength(v), 2048);
                List<Object> bones = new ArrayList<>();
                for (int i = 0; i < len; i++) { Object e = Array.get(v, i); if (e != null && boneShaped(e.getClass())) bones.add(e); if (e != null && seen.add(e)) { parent.put(e, v); q.add(e); } }
                if (bones.size() >= 6) { groups.put(v, bones); groupOwner.put(v, parent.get(v)); }
                continue;
            }
            if (boneShaped(c)) boneClasses.add(c);
            boolean descend = v == renderer || v == player || ysmClass(c) || c.getName().startsWith("java.util.") || c.getName().startsWith("it.unimi.") || c.getName().startsWith("com.google.common.collect.");
            if (!descend) continue;
            for (Class<?> t = c; t != null && t != Object.class; t = t.getSuperclass()) {
                if (v == player && !ysmClass(t) && t != c && !t.getName().startsWith("net.minecraft.client.network")) { /* 플레이어는 YSM 이 붙인 필드만 */ }
                for (Field fd : fields(t)) {
                    if (Modifier.isStatic(fd.getModifiers()) || fd.getType().isPrimitive()) continue;
                    if (v == player && !fd.getType().getName().startsWith(PKG) && !fd.getName().contains("ysm") && !ysmClass(t)) continue;
                    if (!fd.trySetAccessible()) continue;
                    try { Object ch = fd.get(v); if (ch != null && seen.add(ch)) { parent.put(ch, v); q.add(ch); } } catch (Throwable ignored) {}
                }
            }
        }
        LOG.info("[bbc.ysm] 걸음 {} 객체 · {} ms · 뼈 클래스 {} · 뼈 묶음 {}", nodes, (System.nanoTime() - t0) / 1_000_000, boneClasses.size(), groups.size());
        for (Class<?> bc : boneClasses) LOG.info("[bbc.ysm] 뼈 클래스 모양: {}", shape(bc));
        int gi = 0;
        for (var en : groups.entrySet()) {
            if (++gi > 12) break;
            List<Object> bones = en.getValue();
            List<String> names = new ArrayList<>();
            for (Object b : bones) names.add(nameOf(b));
            Object owner = groupOwner.get(en.getKey());
            LOG.info("[bbc.ysm] 묶음 {}: {} · 뼈 {}개 · 주인 {} · 이름 {}", gi, en.getKey().getClass().getSimpleName(), bones.size(),
                    owner == null ? "?" : owner.getClass().getName(), names.size() > 60 ? names.subList(0, 60) + "…" : names);
            if (gi <= 3) {
                for (Object b : bones) {
                    String n = nameOf(b);
                    if (n != null && (n.equals("UpBody") || n.equals("RightArm") || n.equals("RightForeArm") || n.equals("Head") || n.equals("RightLeg")))
                        LOG.info("[bbc.ysm]    {} → {}", n, values(b));
                }
                if (owner != null) LOG.info("[bbc.ysm]    주인 값: {}", values(owner));
                if (owner != null) LOG.info("[bbc.ysm]    주인 모양: {}", shape(owner.getClass()));
            }
        }
    }
}
