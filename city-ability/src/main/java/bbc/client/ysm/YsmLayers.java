package bbc.client.ysm;

import net.minecraft.client.network.AbstractClientPlayerEntity;

import java.util.HashMap;
import java.util.Map;

/**
 * YSM 표준 뼈대(본인 스킨 Alex/Steve 등)에서 우리 모든 모션을 YSM 뼈로 직접 재생 — playerAnimator 와 같은 층 구조.
 *   BASE  = 싸움 자세 · 걷기 · 달리기 · 날기 (되풀이, 재생 속도 = 이동 속도)
 *   LEGS  = 공중 다리 (air_up · air_fall)
 *   ACT   = 평타 · 기술 · 맞기 · 다운 (한 번)
 * 위 층일수록 나중에 써서 덮음. 키가 없는 뼈는 아래 층 → 끝내 YSM 모델 자체 애니메이션(대기 · 걷기 · 머리카락)이 그대로.
 * 층마다 모션이 바뀌면 앞 모션이 빠지는 동안 새 모션이 들어오며 섞임 (playerAnimator replaceAnimationWithFade 와 같은 느낌).
 * 모션 파일: assets/bbc/ysm_motions/<playerAnimator 와 같은 이름>.json (tools/pa_convert.py · tools/ysm_motions.py 가 만듦)
 */
public final class YsmLayers {
    private YsmLayers() {}

    static final int BASE = 0, LEGS = 1, ACT = 2;

    private static final class Track {
        final String name; final YsmMotionPlayer.Motion m; float t; float speed = 1f;
        Track(String name, YsmMotionPlayer.Motion m) { this.name = name; this.m = m; }
    }

    private static final class Layer {
        Track cur, old;
        float fade = 1f, fadeLen = 0.15f;     // cur 이 들어온 정도 (0→1), old 는 1-fade 로 빠짐
    }

    private static final class State {
        final Layer[] l = {new Layer(), new Layer(), new Layer()};
        double last = -1;
        boolean any() { for (Layer x : l) if (x.cur != null || x.old != null) return true; return false; }
    }

    private static final Map<Integer, State> ST = new HashMap<>();
    /** /bbcysm layers — 끄면 YSM 에선 우리 모션 안 보임 (비교용) */
    public static boolean on = true;

    public static boolean any() { return on && !ST.isEmpty(); }
    public static boolean active(int id) { State s = ST.get(id); return on && s != null && s.any(); }

    /** 이 이름의 YSM 판이 있는가 */
    public static boolean has(String name) { return name != null && YsmMotionPlayer.load(name) != null; }

    private static void set(int id, int layer, String name, float fadeSec) {
        State s = ST.computeIfAbsent(id, k -> new State());
        Layer L = s.l[layer];
        String now = L.cur == null ? null : L.cur.name;
        if (java.util.Objects.equals(now, name)) return;
        YsmMotionPlayer.Motion m = name == null ? null : YsmMotionPlayer.load(name);
        Track nt = m == null ? null : new Track(name, m);
        if (layer == BASE && nt != null && L.cur != null && L.cur.m.loop && nt.m.loop) nt.t = phase(L.cur, nt);   // 걷기 ↔ 달리기: 발 위상 이어 받기
        L.old = L.cur != null ? L.cur : L.old;
        L.cur = nt;
        L.fade = 0f;
        L.fadeLen = Math.max(0.02f, nt != null ? Math.max(fadeSec, nt.m.blendIn) : fadeSec);
        if (!s.any()) ST.remove(id);
    }

    private static float phase(Track a, Track b) {
        if (a.m.length <= 0 || b.m.length <= 0) return 0f;
        float f = (a.t % a.m.length) / a.m.length;
        return f * b.m.length;
    }

    /** 자세 층 (null = 끔) · 재생 속도 */
    public static void base(int id, String name, float speed) {
        if (!on) return;
        set(id, BASE, name, 0.2f);
        State s = ST.get(id);
        if (s != null && s.l[BASE].cur != null) s.l[BASE].cur.speed = speed;
    }

    public static void legs(int id, String name) { if (on) set(id, LEGS, name, 0.2f); }

    /** 동작 층: 이름 · "stop" (빠지며 멈춤) */
    public static void action(int id, String name) {
        if (!on) return;
        if (name == null || name.equals("stop")) { set(id, ACT, null, 0.2f); return; }
        // 같은 모션을 다시 틀면 처음부터 (연타)
        State s = ST.computeIfAbsent(id, k -> new State());
        Layer L = s.l[ACT];
        if (L.cur != null && L.cur.name.equals(name)) { L.old = L.cur; L.cur = null; }
        set(id, ACT, name, 0.1f);
    }

    /** 움직이기 시작함: 동작이 여운 구간("free" 이후)이면 풀어 줌 */
    public static void moved(int id) {
        State s = ST.get(id);
        Track tr = s == null ? null : s.l[ACT].cur;
        if (tr != null && tr.m.free > 0 && tr.t >= tr.m.free) set(id, ACT, null, 0.2f);
    }

    public static void clear(int id) { ST.remove(id); YsmCloth.clear(id); }
    public static void clearAll() { ST.clear(); YsmCloth.clearAll(); }

    /** 그리기 직전, 뼈대 계산이 끝난 뒤 */
    static void apply(AbstractClientPlayerEntity player, YsmProbe.Skel sk) {
        State s = ST.get(player.getId());
        if (s == null || sk == null) return;
        // 게임 시간으로 (틱 + 틱 사이 비율) — /tick rate · freeze · step 으로 늦추거나 멈춰 한 장씩 볼 수 있고, 서버 판정 틱과 맞음
        double now = gameSeconds();
        float dt = s.last < 0 ? 0f : (float) Math.max(0.0, Math.min(0.1, now - s.last));
        s.last = now;
        float cover = 0f; OVER.clear();
        for (int i = 0; i < 3; i++) {
            Layer L = s.l[i];
            if (L.fade < 1f) L.fade = Math.min(1f, L.fade + dt / L.fadeLen);
            if (L.fade >= 1f) L.old = null;
            if (L.old != null) { advance(L.old, dt); float w = (L.cur != null ? 1f : 1f - smooth(L.fade)) * envelope(L.old); write(sk, L.old, w); cover = Math.max(cover, w); OVER.addAll(L.old.m.bones.keySet()); }   // 새 동작이 위에 덮이는 중이면 그대로 둠 (둘 다 줄이면 이어지는 타 사이에 대기 자세가 25% 비침)
            if (L.cur != null) {
                advance(L.cur, dt);
                if (!L.cur.m.loop && !L.cur.m.hold && L.cur.t >= L.cur.m.length) { L.cur = null; continue; }
                float w = smooth(L.fade) * envelope(L.cur);
                write(sk, L.cur, w); cover = Math.max(cover, w); OVER.addAll(L.cur.m.bones.keySet());
            }
        }
        YsmCloth.apply(player.getId(), sk, cover, OVER);       // 코트 · 치마가 다리를 피하고 발바닥이 바닥에 맞게 (이름 규약을 따르는 모델만)
        if (!s.any()) { ST.remove(player.getId()); YsmCloth.clear(player.getId()); }
    }
    private static final java.util.Set<String> OVER = new java.util.HashSet<>();

    private static void advance(Track tr, float dt) { tr.t += dt * tr.speed; }

    static double gameSeconds() {
        var c = net.minecraft.client.MinecraftClient.getInstance();
        if (c.world == null) return System.nanoTime() / 1e9;
        return (c.world.getTime() + (double) c.getRenderTickCounter().getTickDelta(false)) / 20.0;
    }

    /** 한 번 도는 모션은 끝에서 blend_out 동안 빠짐 */
    private static float envelope(Track tr) {
        YsmMotionPlayer.Motion m = tr.m;
        if (m.loop || m.hold) return 1f;
        if (tr.t > m.length - m.blendOut) return smooth(Math.max(0f, (m.length - tr.t) / m.blendOut));
        return 1f;
    }

    private static float smooth(float x) { x = Math.max(0, Math.min(1, x)); return x * x * (3 - 2 * x); }

    private static void write(YsmProbe.Skel sk, Track tr, float w) {
        if (w <= 0.001f) return;
        YsmMotionPlayer.Motion m = tr.m;
        float t = m.loop && m.length > 0 ? tr.t % m.length : Math.min(tr.t, m.length);
        for (var en : m.bones.entrySet()) {
            YsmProbe.Bone b = sk.get(en.getKey());
            if (b == null) continue;
            YsmMotionPlayer.Channel[] c = en.getValue();
            if (c[0] != null) {
                float[] r = m.loop ? c[0].atLoop(t, m.length) : c[0].at(t);
                float[] target = {b.rx + (float) Math.toRadians(-r[0]), b.ry + (float) Math.toRadians(-r[1]), b.rz + (float) Math.toRadians(r[2])};
                for (int k = 0; k < 3; k++) {
                    float cur = b.m[b.at + k];
                    if (w < 1f) target[k] = cur + (float) Math.IEEEremainder(target[k] - cur, Math.PI * 2);   // 가까운 쪽으로 섞음
                    b.m[b.at + k] = cur + (target[k] - cur) * w;
                }
            }
            if (c[1] != null) {
                float[] p = m.loop ? c[1].atLoop(t, m.length) : c[1].at(t);
                float[] target = {-p[0], p[1], p[2]};
                for (int k = 0; k < 3; k++) b.m[b.at + 3 + k] += (target[k] - b.m[b.at + 3 + k]) * w;
            }
            if (c[2] != null) {
                float[] sc = m.loop ? c[2].atLoop(t, m.length) : c[2].at(t);
                for (int k = 0; k < 3; k++) b.m[b.at + 6 + k] += (sc[k] - b.m[b.at + 6 + k]) * w;
            }
        }
    }
}
