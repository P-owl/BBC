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

        /** 되풀이 모션: 처음 · 끝 키가 같은 자리면 이웃을 반대편에서 가져와 이음매가 꺾이지 않게 */
        float[] atLoop(float time, float length) {
            int n = t.length;
            if (n < 3 || linear || Math.abs(t[0]) > 1e-4f || Math.abs(t[n - 1] - length) > 1e-3f) return at(time);
            if (time <= 0) return v[0];
            if (time >= t[n - 1]) return v[n - 1];
            int i = 0;
            while (i < n - 2 && time > t[i + 1]) i++;
            float u = (time - t[i]) / Math.max(1e-6f, t[i + 1] - t[i]);
            float[] p0 = i == 0 ? v[n - 2] : v[i - 1], p1 = v[i], p2 = v[i + 1], p3 = i + 2 >= n ? v[1] : v[i + 2];
            float u2 = u * u, u3 = u2 * u;
            float[] out = new float[3];
            for (int k = 0; k < 3; k++)
                out[k] = 0.5f * ((2 * p1[k]) + (-p0[k] + p2[k]) * u + (2 * p0[k] - 5 * p1[k] + 4 * p2[k] - p3[k]) * u2 + (-p0[k] + 3 * p1[k] - 3 * p2[k] + p3[k]) * u3);
            return out;
        }
    }

    static final class Motion {
        float length, blendIn = 0.08f, blendOut = 0.15f;
        boolean hold, loop;
        /** 이 시각(초)부터는 걷거나 뛰면 풀림 (공격 뒤 여운 포즈). 0 = 끝까지 */
        float free;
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
        FOLLOW.remove(entityId);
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
        if (!m.hold && time >= m.length) { PLAYING.remove(player.getId()); FOLLOW.remove(player.getId()); YsmCloth.clear(player.getId()); return; }
        float tt = Math.min(time, m.length);
        if (m.outfit != null && time >= m.outfitFrom && time <= m.outfitTo) YsmOutfit.apply(s, m.outfitModel, m.outfit);
        for (var en : m.bones.entrySet()) {
            YsmProbe.Bone b = s.get(en.getKey());
            if (b == null) continue;
            Channel[] c = en.getValue();
            if (c[0] != null) {
                float[] r = c[0].at(tt);
                float[] target = {b.rx + (float) Math.toRadians(-r[0]), b.ry + (float) Math.toRadians(-r[1]), b.rz + (float) Math.toRadians(r[2])};
                // 섞는 동안은 가까운 쪽으로 (한 바퀴 돈 −360° 를 모델의 0° 와 섞을 때 거꾸로 한 바퀴 풀리지 않게)
                if (w < 1f) for (int k = 0; k < 3; k++) { float cur = b.m[b.at + k]; target[k] = cur + (float) Math.IEEEremainder(target[k] - cur, Math.PI * 2); }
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
        follow(player.getId(), s, m, tt, w);
        YsmCloth.apply(player.getId(), s, w, m.bones.keySet());
    }

    private static float smooth(float x) { x = Math.max(0, Math.min(1, x)); return x * x * (3 - 2 * x); }

    // ───────────────────────── 2차 움직임 (머리카락 · 리본 · 치마 따라오기) ─────────────────────────
    //  모델 물리는 우리가 덮은 자세를 모름 → 우리 모션이 돌리는 머리 · 몸통 각도를 스프링으로 늦게 따라가게 하고,
    //  그 늦음(따라간 값 − 실제 값)을 물리 뼈에 더함. 받은 모델들 물리 뼈: 몸통보다 0.1초(6프레임) 늦게 최고 속도,
    //  YSM second_order 흔한 값 f 2 · ζ 0.5 (머리카락), 1.5~1.8 · 0.55~0.6 (치마).

    /** 무리: 0 머리 (머리카락) · 1 몸통 (리본 · 넥타이) · 2 허리 아래 (치마) — {f, ζ, 세기, 최대 각도} */
    private static final float[][] FP = {{2.0f, 0.45f, 0.5f, 20f}, {2.2f, 0.5f, 0.5f, 12f}, {1.8f, 0.55f, 0.45f, 15f}};
    private static final java.util.regex.Pattern WULI = java.util.regex.Pattern.compile("wuli");
    private static final java.util.regex.Pattern SOFT = java.util.regex.Pattern.compile("hair|ponytail|mawei|skirt|qun|ribbon|sidai|lingjie|tail|cape");
    private static final java.util.regex.Pattern NOT_SOFT = java.util.regex.Pattern.compile("eye|brow|mouth|face|pin|clip|locator");

    private record FB(YsmProbe.Bone b, int group, float[] wrote) {}
    private static final class Follow {
        final float[] y = new float[6], yd = new float[6], xp = new float[6];
        long last; boolean init; YsmProbe.Skel skel; List<FB> bones;
    }
    private static final Map<Integer, Follow> FOLLOW = new HashMap<>();
    /** /bbcysm follow on|off|log — 켜고 끄기 (비교용), log 면 다음 모션 동안 늦음 각도를 기록 */
    public static boolean followOn = true;
    public static int followLog;
    private static int followFrame;

    private static List<FB> pickSoft(YsmProbe.Skel s, Motion m) {
        boolean wuli = false;
        for (YsmProbe.Bone b : s.bones.values()) if (WULI.matcher(b.name.toLowerCase(Locale.ROOT)).find()) { wuli = true; break; }
        YsmProbe.Bone head = s.get("Head"), upper = s.get("UpperBody"), up = s.get("UpBody");
        float headY = head != null ? head.py : 28f;
        float upperY = upper != null ? upper.py : up != null ? up.py + 4f : 21f;
        List<FB> out = new ArrayList<>();
        // 이름 규약 BBCFollow_무리_이름 (H 머리 · B 몸통 · W 허리 아래) 이 있으면 그 뼈만: 사슬 뿌리에서 한 번만 돌려야 마디마다 겹쳐 말리지 않음
        for (YsmProbe.Bone b : s.bones.values()) if (b.name.startsWith("BBCFollow_") && b.name.length() > 11) {
            float[] wr = new float[6]; wr[0] = Float.NaN;
            out.add(new FB(b, b.name.charAt(10) == 'H' ? 0 : b.name.charAt(10) == 'B' ? 1 : 2, wr));
        }
        if (!out.isEmpty()) return out;
        for (YsmProbe.Bone b : s.bones.values()) {
            if (m.bones.containsKey(b.name)) continue;
            String n = b.name.toLowerCase(Locale.ROOT);
            if (NOT_SOFT.matcher(n).find()) continue;
            if (!(wuli ? WULI.matcher(n).find() : SOFT.matcher(n).find())) continue;
            int g = b.py >= headY - 1f ? 0 : b.py >= upperY + 1f ? 1 : 2;
            float[] wr = new float[6]; wr[0] = Float.NaN;
            out.add(new FB(b, g, wr));
        }
        return out;
    }

    private static float rotOf(Motion m, String bone, int axis, float t) {
        Channel[] c = m.bones.get(bone);
        return c == null || c[0] == null ? 0f : c[0].at(t)[axis];
    }

    private static void follow(int id, YsmProbe.Skel s, Motion m, float t, float w) {
        if (!followOn) return;
        Follow f = FOLLOW.computeIfAbsent(id, k -> new Follow());
        if (f.skel != s) {
            f.skel = s; f.bones = pickSoft(s, m);
            if (followLog > 0) { StringBuilder sb = new StringBuilder(); for (FB fb : f.bones) sb.append(' ').append(fb.b.name).append('/').append(fb.group); YsmProbe.LOG.info("[bbc.ysm] 따라오기 뼈 {}개:{}", f.bones.size(), sb); }
        }
        if (f.bones.isEmpty()) return;
        // 끌개 각도 (Bedrock 도) — 무리마다 x(앞뒤) · z(옆)
        float ux = rotOf(m, "UpBody", 0, t) + rotOf(m, "UpperBody", 0, t), uz = rotOf(m, "UpBody", 2, t) + rotOf(m, "UpperBody", 2, t);
        float[] x = {ux + rotOf(m, "Head", 0, t), uz + rotOf(m, "Head", 2, t), ux, uz, ux * 0.6f, uz * 0.6f};
        long now = System.nanoTime();
        float dt = f.init ? Math.max(1e-4f, Math.min(0.05f, (now - f.last) / 1e9f)) : 0f;
        f.last = now;
        if (!f.init) { System.arraycopy(x, 0, f.y, 0, 6); System.arraycopy(x, 0, f.xp, 0, 6); f.init = true; return; }
        float[] off = new float[6];
        for (int i = 0; i < 6; i++) {
            float[] P = FP[i / 2];
            float k1 = P[1] / ((float) Math.PI * P[0]), k2 = 1f / (float) Math.pow(2 * Math.PI * P[0], 2);
            k2 = Math.max(k2, 1.1f * (dt * dt / 4 + dt * k1 / 2));
            f.y[i] += dt * f.yd[i];
            f.yd[i] += dt * (x[i] - f.y[i] - k1 * f.yd[i]) / k2;
            f.xp[i] = x[i];
            float raw = (f.y[i] - x[i]) * P[2];
            off[i] = P[3] * (float) Math.tanh(raw / P[3]) * w;     // 부드럽게 한계
        }
        if (followLog > 0 && (followFrame++ % 3) == 0) {
            followLog--;
            YsmProbe.LOG.info(String.format(Locale.ROOT, "[bbc.ysm] 따라오기 t=%.2f 머리(%.1f,%.1f) 몸통(%.1f,%.1f) 치마(%.1f,%.1f)", t, off[0], off[1], off[2], off[3], off[4], off[5]));
        }
        for (FB fb : f.bones) {
            YsmProbe.Bone b = fb.b;
            float[] wr = fb.wrote;
            float a = b.m[b.at], bb = b.m[b.at + 1], c = b.m[b.at + 2];
            // YSM 이 이번 프레임에 이 뼈를 다시 안 썼으면 (우리가 쓴 값 그대로) 지난 바탕값을 씀 — 덧셈이 쌓이지 않게
            boolean stale = !Float.isNaN(wr[0]) && a == wr[0] && bb == wr[1] && c == wr[2];
            if (stale) { a = wr[3]; bb = wr[4]; c = wr[5]; }
            float ox = off[fb.group * 2], oz = off[fb.group * 2 + 1];
            if (Math.abs(ox) + Math.abs(oz) < 0.05f) {
                if (stale) { b.m[b.at] = a; b.m[b.at + 1] = bb; b.m[b.at + 2] = c; }
                wr[0] = Float.NaN;
                continue;
            }
            float[] r = preRotate(a, bb, c, (float) Math.toRadians(-ox), (float) Math.toRadians(oz));
            b.m[b.at] = r[0]; b.m[b.at + 1] = r[1]; b.m[b.at + 2] = r[2];
            wr[0] = r[0]; wr[1] = r[1]; wr[2] = r[2]; wr[3] = a; wr[4] = bb; wr[5] = c;
        }
    }

    /** 슬롯 오일러 (Rz·Ry·Rx) 앞에 부모 쪽 작은 회전 (x축 ax, z축 az 라디안) 을 곱하고 다시 오일러로 */
    static float[] preRotate(float a, float b, float c, float ax, float az) {
        double ca = Math.cos(a), sa = Math.sin(a), cb = Math.cos(b), sb = Math.sin(b), cc = Math.cos(c), sc = Math.sin(c);
        double[][] R = {
                {cc * cb, cc * sb * sa - sc * ca, cc * sb * ca + sc * sa},
                {sc * cb, sc * sb * sa + cc * ca, sc * sb * ca - cc * sa},
                {-sb, cb * sa, cb * ca}};
        double cx = Math.cos(ax), sx = Math.sin(ax), cz = Math.cos(az), sz = Math.sin(az);
        double[][] Q = {{cz, -sz * cx, sz * sx}, {sz, cz * cx, -cz * sx}, {0, sx, cx}};   // Rz(az)·Rx(ax)
        double[][] M = new double[3][3];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) M[i][j] = Q[i][0] * R[0][j] + Q[i][1] * R[1][j] + Q[i][2] * R[2][j];
        double nb = Math.asin(Math.max(-1, Math.min(1, -M[2][0])));
        double na, nc;
        if (Math.abs(Math.cos(nb)) > 1e-4) { na = Math.atan2(M[2][1], M[2][2]); nc = Math.atan2(M[1][0], M[0][0]); }
        else { na = Math.atan2(-M[1][2], M[1][1]); nc = 0; }
        return new float[]{(float) na, (float) nb, (float) nc};
    }

    // ───────────────────────── 불러오기 ─────────────────────────

    static Motion load(String name) {
        if (CACHE.containsKey(name)) return CACHE.get(name);
        if (!name.matches("[a-z0-9_]+")) { CACHE.put(name, null); return null; }
        Motion m = null;
        try {
            var res = MinecraftClient.getInstance().getResourceManager().getResource(Identifier.of("bbc", "ysm_motions/" + name + ".json"));
            if (res.isPresent()) try (var in = new InputStreamReader(res.get().getInputStream(), StandardCharsets.UTF_8)) { m = parse(JsonParser.parseReader(in).getAsJsonObject()); }
            else YsmProbe.LOG.debug("[bbc.ysm] 모션 없음: {}", name);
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
        if (o.has("loop")) m.loop = o.get("loop").getAsBoolean();
        if (o.has("free")) m.free = o.get("free").getAsFloat();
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
