package bbc.client.ysm;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.Identifier;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * YSM 모델 옷 · 소품 덮어쓰기 — 모델 설정 화면(옷 갈아입기 · 모자 등)이 하는 일을 뼈 크기 0/1 로 똑같이 한다.
 * 어떤 뼈가 어떤 옷인지는 모델마다 다르고 남의 모델에서 나온 정보라 모드에 넣지 않는다:
 *  자원 팩 assets/bbc/ysm_outfits/<모델>.json 또는 config/bbc_ysm_outfits/<모델>.json
 *  { "groups": { "clothes": { "casual": [뼈...], "stage": [뼈...] } }, "toggles": { "crown": [뼈...] } }
 * 서버 → "ysmfit:<모델>:clothes=stage,crown=1;ticks=400"  ("ysmfit:off" 로 끔). 모션 JSON 의 "outfit" 도 같은 꼴.
 * 매 프레임 모델이 자기 옷을 정한 뒤(렌더 창)에 덮으니, 덮는 동안만 바뀌고 끝나면 원래 옷으로 돌아간다.
 */
public final class YsmOutfit {
    private YsmOutfit() {}

    record Spec(String model, Map<String, String> choose, long until) {}
    private static final Map<Integer, Spec> ACTIVE = new HashMap<>();
    private static final Map<String, JsonObject> DATA = new HashMap<>();

    public static boolean any() { return !ACTIVE.isEmpty(); }
    public static boolean active(int id) { return ACTIVE.containsKey(id); }

    /** "ysmfit:..." 처리 */
    public static boolean handle(int entityId, String msg) {
        if (msg.startsWith("#")) msg = msg.substring(1);
        if (!msg.startsWith("ysmfit:")) return false;
        String body = msg.substring(7);
        if (body.equals("off")) { ACTIVE.remove(entityId); return true; }
        Spec s = parse(body);
        if (s != null) ACTIVE.put(entityId, s);
        return true;
    }

    /** "<모델>:a=b,c=1;ticks=N" */
    static Spec parse(String body) {
        int c = body.indexOf(':');
        if (c < 0) return null;
        String model = body.substring(0, c), rest = body.substring(c + 1);
        long ticks = 20L * 60 * 60;
        int semi = rest.indexOf(';');
        if (semi >= 0) {
            for (String kv : rest.substring(semi + 1).split(",")) if (kv.startsWith("ticks=")) try { ticks = Long.parseLong(kv.substring(6)); } catch (NumberFormatException ignored) {}
            rest = rest.substring(0, semi);
        }
        Map<String, String> ch = new LinkedHashMap<>();
        for (String kv : rest.split(",")) { int e = kv.indexOf('='); if (e > 0) ch.put(kv.substring(0, e).trim(), kv.substring(e + 1).trim()); }
        return new Spec(model, ch, System.currentTimeMillis() + ticks * 50);
    }

    static void apply(AbstractClientPlayerEntity player, YsmProbe.Skel s) {
        Spec sp = ACTIVE.get(player.getId());
        if (sp == null || s == null) return;
        if (System.currentTimeMillis() > sp.until) { ACTIVE.remove(player.getId()); return; }
        apply(s, sp.model, sp.choose);
    }

    /** 모델 데이터대로 뼈 크기를 덮음 (모션에서도 부름) */
    static void apply(YsmProbe.Skel s, String model, Map<String, String> choose) {
        JsonObject d = load(model);
        if (d == null) return;
        JsonObject groups = d.has("groups") ? d.getAsJsonObject("groups") : new JsonObject();
        JsonObject toggles = d.has("toggles") ? d.getAsJsonObject("toggles") : new JsonObject();
        for (var en : choose.entrySet()) {
            String key = en.getKey(), val = en.getValue();
            if (groups.has(key)) {
                JsonObject g = groups.getAsJsonObject(key);
                if (!g.has(val)) continue;
                Set<String> on = new HashSet<>();
                for (var b : g.getAsJsonArray(val)) on.add(b.getAsString());
                for (var opt : g.entrySet()) for (var b : opt.getValue().getAsJsonArray()) scale(s, b.getAsString(), on.contains(b.getAsString()) ? 1f : 0f);
            } else if (toggles.has(key)) {
                float v = val.equals("1") || val.equalsIgnoreCase("true") || val.equalsIgnoreCase("on") ? 1f : 0f;
                for (var b : toggles.getAsJsonArray(key)) scale(s, b.getAsString(), v);
            }
        }
    }

    private static void scale(YsmProbe.Skel s, String bone, float v) {
        YsmProbe.Bone b = s.get(bone);
        if (b == null) return;
        b.m[b.at + 6] = v; b.m[b.at + 7] = v; b.m[b.at + 8] = v;
    }

    static JsonObject load(String model) {
        if (DATA.containsKey(model)) return DATA.get(model);
        JsonObject o = null;
        try {
            var res = MinecraftClient.getInstance().getResourceManager().getResource(Identifier.of("bbc", "ysm_outfits/" + model + ".json"));
            if (res.isPresent()) try (Reader r = new InputStreamReader(res.get().getInputStream(), StandardCharsets.UTF_8)) { o = JsonParser.parseReader(r).getAsJsonObject(); }
            if (o == null) {
                Path p = FabricLoader.getInstance().getConfigDir().resolve("bbc_ysm_outfits").resolve(model + ".json");
                if (Files.exists(p)) try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) { o = JsonParser.parseReader(r).getAsJsonObject(); }
            }
            if (o == null) YsmProbe.LOG.warn("[bbc.ysm] 옷 데이터 없음: {} (자원 팩 bbc:ysm_outfits/{}.json 또는 config/bbc_ysm_outfits)", model, model);
        } catch (Exception e) { YsmProbe.LOG.warn("[bbc.ysm] 옷 데이터 읽기 실패: {}", model, e); }
        DATA.put(model, o);
        return o;
    }

    public static void clearCache() { DATA.clear(); }

    // ───────── 담기 도구: 모델 설정 화면에서 옷을 바꾸며 /bbcysm outfit capture <모델> <묶음> <이름> ─────────

    /** 지금 보이는 뼈(크기>0.5) 목록을 config/bbc_ysm_outfits/<모델>.capture.json 에 이름으로 담음 */
    static String capture(YsmProbe.Skel s, String model, String group, String name) {
        if (s == null) return "뼈대 없음 (/bbcysm dump 먼저)";
        List<String> vis = new ArrayList<>();
        for (YsmProbe.Bone b : s.bones.values()) if (Math.max(b.m[b.at + 6], Math.max(b.m[b.at + 7], b.m[b.at + 8])) > 0.5f) vis.add(b.name);
        Collections.sort(vis);
        try {
            Path dir = FabricLoader.getInstance().getConfigDir().resolve("bbc_ysm_outfits");
            Files.createDirectories(dir);
            Path cap = dir.resolve(model + ".capture.json");
            JsonObject all = Files.exists(cap) ? JsonParser.parseString(Files.readString(cap, StandardCharsets.UTF_8)).getAsJsonObject() : new JsonObject();
            JsonObject g = all.has(group) ? all.getAsJsonObject(group) : new JsonObject();
            var arr = new com.google.gson.JsonArray(); vis.forEach(arr::add);
            g.add(name, arr); all.add(group, g);
            Files.writeString(cap, new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(all), StandardCharsets.UTF_8);
            // 묶음마다: 모든 이름에 공통인 뼈는 빼고, 이름마다 다른 뼈만 남겨 <모델>.json 을 다시 만듦
            JsonObject out = new JsonObject(), groups = new JsonObject(), toggles = new JsonObject();
            for (var ge : all.entrySet()) {
                JsonObject gg = ge.getValue().getAsJsonObject();
                if (gg.size() < 2) continue;
                Set<String> common = null; Set<String> union = new HashSet<>();
                Map<String, Set<String>> sets = new LinkedHashMap<>();
                for (var ne : gg.entrySet()) { Set<String> st = new HashSet<>(); ne.getValue().getAsJsonArray().forEach(x -> st.add(x.getAsString())); sets.put(ne.getKey(), st); union.addAll(st); if (common == null) common = new HashSet<>(st); else common.retainAll(st); }
                if (ge.getKey().startsWith("toggle_")) {   // toggle_<이름> 묶음: off / on 두 장을 담으면 on 에만 있는 뼈가 그 소품
                    Set<String> on = sets.getOrDefault("on", Set.of()), off = sets.getOrDefault("off", Set.of());
                    var a = new com.google.gson.JsonArray(); on.stream().filter(x -> !off.contains(x)).sorted().forEach(a::add);
                    toggles.add(ge.getKey().substring(7), a);
                    continue;
                }
                JsonObject og = new JsonObject();
                for (var se : sets.entrySet()) { var a = new com.google.gson.JsonArray(); Set<String> c2 = common; se.getValue().stream().filter(x -> !c2.contains(x)).sorted().forEach(a::add); og.add(se.getKey(), a); }
                groups.add(ge.getKey(), og);
            }
            out.add("groups", groups); out.add("toggles", toggles);
            Files.writeString(dir.resolve(model + ".json"), new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(out), StandardCharsets.UTF_8);
            DATA.remove(model);
            return "담음: " + group + "/" + name + " (보이는 뼈 " + vis.size() + "개) → config/bbc_ysm_outfits/" + model + ".json";
        } catch (Exception e) { return "담기 실패: " + e; }
    }
}
