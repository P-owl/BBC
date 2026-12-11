package bbc.client.ysm;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.Identifier;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * YSM 뼈에 직접 거는 우리 모션 ("ysm:이름" — assets/bbc/ysm_motions/이름.json).
 *
 * 원리 (받은 YSM 모델들의 애니메이션 구조에서 가져옴):
 *  - 필요한 뼈만 덮음. 키가 없는 뼈는 모델 자체 애니메이션(대기·걷기·머리카락 물리)이 그대로 돎 → 레이어처럼 자연스럽게 섞임
 *  - 값은 Bedrock 애니메이션 파일과 같은 약속 (회전 도, 위치 픽셀) — 모델 기본 회전 위에 더함. YSM 슬롯에는 (-x, -y, z) 라디안 · 위치는 (-x, y, z)
 *  - 키 사이는 Catmull-Rom (모델 이모트 대부분이 이 보간), 채널에 "lerp":"linear" 면 직선
 *  - 들어올 때 · 나갈 때 섞는 시간 (blend_in · blend_out), hold 면 마지막 자세 유지
 *  - 표정: 표정 뼈의 위치(앞으로 0.25 = 보임, 뒤로 = 숨김) · 크기(0/1)를 같은 방식으로 키로 넣음
 */
public final class YsmMotionPlayer {
    private YsmMotionPlayer() {}

    /** 재생 중: 엔티티 id → [모션, 시작 시각(ns)] */
    private static final Map<Integer, Playing> PLAYING = new HashMap<>();
    private static final Map<String, Motion> CACHE = new HashMap<>();

    private record Playing(Motion m, long start) {}

    static final class Channel {
        final float[] t; final float[][] v; final boolean linear;
        Channel(float[] t, float[][] v, boolean linear) { this.t = t; this.v = v; this.linear = linear; }
        float[] at(float time) {
            int n = t.length;
            if (n == 1 || time <= t[0]) return v[0];
            if (time >= t[n - 1]) return v[n - 1];
            int i = 0;
            while (i < n - 2 && time > t[i + 1]) i++;
            float u = (time - t[i]) / Math.max(1e-6f, t[i + 1] - t[i]);
            float[] out = new float[3];
            if (linear) { for (int k = 0; k < 3; k++) out[k] = v[i][k] + (v[i + 1][k] - v[i][k]) * u; return out; }
            float[] p0 = v[Math.max(0, i - 1)], p1 = v[i], p2 = v[i + 1], p3 = v[Math.min(n - 1, i + 2)];
            float u2 = u * u, u3 = u2 * u;
            for (int k = 0; k < 3; k++)
                out[k] = 0.5f * ((2 * p1[k]) + (-p0[k] + p2[k]) * u + (2 * p0[k] - 5 * p1[k] + 4 * p2[k] - p3[k]) * u2 + (-p0[k] + 3 * p1[k] - 3 * p2[k] + p3[k]) * u3);
            return out;
        }
    }

    static final class Motion {
        float length, blendIn = 0.08f, blendOut = 0.15f;
        boolean hold;
        /** 손에 드는 소품 (그 시간 동안 손 아이템을 이걸로 보여 줌 — YSM 이 손 위치에 그려 줌) */
        net.minecraft.item.ItemStack prop; float propFrom, propTo;
        /** 모션 동안 옷 · 소품 덮기 ("kotone:hat=1") */
        String outfitModel; Map<String, String> outfit; float outfitFrom, outfitTo;
        final Map<String, Channel[]> bones = new LinkedHashMap<>();   // [rot, pos, scl]
    }

    // ───────────────────────── 재생 ─────────────────────────

    /** 패킷 처리: "ysm:이름" 이면 재생, "ysm:stop" 이면 멈춤 */
    public static boolean handle(int entityId, String motion) {
        if (!motion.startsWith("ysm:")) return false;
        String name = motion.substring(4);
        if (name.equals("stop")) { PLAYING.remove(entityId); return true; }
        Motion m = load(name);
        if (m != null) PLAYING.put(entityId, new Playing(m, System.nanoTime()));
        return true;
    }

    public static boolean any() { return !PLAYING.isEmpty(); }

    /** 지금 이 엔티티가 손에 든 것으로 보여야 할 소품 (없으면 null) */
    public static net.minecraft.item.ItemStack prop(int entityId) {
        Playing pl = PLAYING.get(entityId);
        if (pl == null || pl.m.prop == null) return null;
        float t = (System.nanoTime() - pl.start) / 1e9f;
        if (!pl.m.hold && t > pl.m.length + 0.5f) { PLAYING.remove(entityId); return null; }
        return t >= pl.m.propFrom && t <= pl.m.propTo ? pl.m.prop : null;
    }

    public static boolean playing(int entityId) { return PLAYING.containsKey(entityId); }

    /** 그리기 직전 (이 플레이어의 뼈대 계산이 끝난 뒤) */
    static void apply(AbstractClientPlayerEntity player, YsmProbe.Skel s) {
        Playing pl = PLAYING.get(player.getId());
        if (pl == null || s == null) return;
        Motion m = pl.m;
        float time = (System.nanoTime() - pl.start) / 1e9f;
        float w;
        if (time < m.blendIn) w = smooth(time / m.blendIn);
        else if (!m.hold && time > m.length - m.blendOut) w = smooth(Math.max(0f, (m.length - time) / m.blendOut));
        else w = 1f;
        if (!m.hold && time >= m.length) { PLAYING.remove(player.getId()); return; }
        float tt = Math.min(time, m.length);
        if (m.outfit != null && time >= m.outfitFrom && time <= m.outfitTo) YsmOutfit.apply(s, m.outfitModel, m.outfit);
        for (var en : m.bones.entrySet()) {
            YsmProbe.Bone b = s.get(en.getKey());
            if (b == null) continue;
            Channel[] c = en.getValue();
            if (c[0] != null) {
                float[] r = c[0].at(tt);
                float[] target = {b.rx + (float) Math.toRadians(-r[0]), b.ry + (float) Math.toRadians(-r[1]), b.rz + (float) Math.toRadians(r[2])};
                for (int k = 0; k < 3; k++) b.m[b.at + k] = (1 - w) * b.m[b.at + k] + w * target[k];
            }
            if (c[1] != null) {
                float[] p = c[1].at(tt);
                float[] target = {-p[0], p[1], p[2]};
                for (int k = 0; k < 3; k++) b.m[b.at + 3 + k] = (1 - w) * b.m[b.at + 3 + k] + w * target[k];
            }
            if (c[2] != null) {
                float[] sc = c[2].at(tt);
                for (int k = 0; k < 3; k++) b.m[b.at + 6 + k] = (1 - w) * b.m[b.at + 6 + k] + w * sc[k];
            }
        }
    }

    private static float smooth(float x) { x = Math.max(0, Math.min(1, x)); return x * x * (3 - 2 * x); }

    // ───────────────────────── 불러오기 ─────────────────────────

    static Motion load(String name) {
        if (CACHE.containsKey(name)) return CACHE.get(name);
        Motion m = null;
        try {
            var res = MinecraftClient.getInstance().getResourceManager().getResource(Identifier.of("bbc", "ysm_motions/" + name + ".json"));
            if (res.isPresent()) try (var in = new InputStreamReader(res.get().getInputStream(), StandardCharsets.UTF_8)) { m = parse(JsonParser.parseReader(in).getAsJsonObject()); }
            else YsmProbe.LOG.warn("[bbc.ysm] 모션 없음: {}", name);
        } catch (Exception e) { YsmProbe.LOG.warn("[bbc.ysm] 모션 읽기 실패: {}", name, e); }
        CACHE.put(name, m);
        return m;
    }

    /** 자원 다시 읽기 (F3+T) 때 캐시 비움 */
    public static void clearCache() { CACHE.clear(); }

    private static Motion parse(JsonObject o) {
        Motion m = new Motion();
        m.length = o.get("length").getAsFloat();
        if (o.has("blend_in")) m.blendIn = o.get("blend_in").getAsFloat();
        if (o.has("blend_out")) m.blendOut = o.get("blend_out").getAsFloat();
        if (o.has("hold")) m.hold = o.get("hold").getAsBoolean();
        if (o.has("outfit")) {
            JsonObject of = o.getAsJsonObject("outfit");
            var sp = YsmOutfit.parse(of.get("spec").getAsString());
            if (sp != null) { m.outfitModel = sp.model(); m.outfit = sp.choose(); }
            m.outfitFrom = of.has("from") ? of.get("from").getAsFloat() : 0f;
            m.outfitTo = of.has("to") ? of.get("to").getAsFloat() : m.length;
        }
        if (o.has("prop")) {
            JsonObject pr = o.getAsJsonObject("prop");
            var item = net.minecraft.registry.Registries.ITEM.get(Identifier.of(pr.get("item").getAsString()));
            m.prop = new net.minecraft.item.ItemStack(item);
            m.propFrom = pr.has("from") ? pr.get("from").getAsFloat() : 0f;
            m.propTo = pr.has("to") ? pr.get("to").getAsFloat() : m.length;
        }
        JsonObject bones = o.getAsJsonObject("bones");
        for (var en : bones.entrySet()) {
            JsonObject bo = en.getValue().getAsJsonObject();
            boolean lin = bo.has("lerp") && bo.get("lerp").getAsString().equals("linear");
            m.bones.put(en.getKey(), new Channel[]{ch(bo, "rot", lin), ch(bo, "pos", lin), ch(bo, "scl", lin)});
        }
        return m;
    }

    private static Channel ch(JsonObject bo, String key, boolean lin) {
        if (!bo.has(key)) return null;
        JsonObject k = bo.getAsJsonObject(key);
        List<Map.Entry<String, JsonElement>> list = new ArrayList<>(k.entrySet());
        list.sort(Comparator.comparingDouble(e -> Double.parseDouble(e.getKey())));
        float[] t = new float[list.size()];
        float[][] v = new float[list.size()][3];
        for (int i = 0; i < list.size(); i++) {
            t[i] = Float.parseFloat(list.get(i).getKey());
            var a = list.get(i).getValue().getAsJsonArray();
            for (int j = 0; j < 3; j++) v[i][j] = a.get(j).getAsFloat();
        }
        return new Channel(t, v, lin);
    }
}
