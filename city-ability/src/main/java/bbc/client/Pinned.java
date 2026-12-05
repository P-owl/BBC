package bbc.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 체술 세례영창: 얼굴을 잡혀 땅에 박힌 대상은 등을 대고 누운 모습으로 그림 (몹 · 플레이어 모두, LivingEntityRendererMixin).
 * 서버가 모션 신호 "#pin:on" / "#pin:off" 로 알림 (오래 소식이 없으면 70초 뒤 저절로 풀림)
 */
public final class Pinned {
    private Pinned() {}
    private static final Map<Integer, Long> ON = new ConcurrentHashMap<>();
    public static boolean handle(int id, String motion) {
        if (motion.equals("#pin:on")) { ON.put(id, System.currentTimeMillis()); return true; }
        if (motion.equals("#pin:off")) { ON.remove(id); return true; }
        return false;
    }
    public static boolean is(int id) {
        Long t = ON.get(id);
        if (t == null) return false;
        if (System.currentTimeMillis() - t > 70_000) { ON.remove(id); return false; }
        return true;
    }
    public static void clear() { ON.clear(); }
}
