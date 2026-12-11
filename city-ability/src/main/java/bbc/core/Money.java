package bbc.core;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.entity.mob.Monster;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * 돈 (원). PlayerData 의 jd "money" 에 둔다 — 직업을 바꿔도 남음.
 * 버는 곳: 처치 (몬스터 최대 체력의 절반, 플레이어 50, 보스 ×6, 연습 인형 0). 관리자 명령으로 주기·정하기.
 */
public final class Money {
    private Money() {}
    static final String KEY = "money";

    public static long get(ServerPlayerEntity p) { return (long) PlayerData.get(p.getServer()).of(p.getUuid()).num(KEY); }

    public static void set(ServerPlayerEntity p, long v) {
        PlayerData d = PlayerData.get(p.getServer());
        d.of(p.getUuid()).num(KEY, Math.max(0, v));
        d.markDirty();
    }

    public static void add(ServerPlayerEntity p, long v, String why) {
        if (v == 0) return;
        set(p, get(p) + v);
        if (why != null) p.sendMessage(Text.literal((v > 0 ? "+" : "") + fmt(v) + " (" + why + ") · 잔고 " + fmt(get(p))).formatted(v > 0 ? Formatting.GOLD : Formatting.GRAY), true);
    }

    /** 모자라면 false (안 뺌) */
    public static boolean take(ServerPlayerEntity p, long v) {
        if (get(p) < v) return false;
        set(p, get(p) - v);
        return true;
    }

    public static String fmt(long v) { return String.format(java.util.Locale.ROOT, "%,d원", v); }

    public static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register((dead, src) -> {
            if (!(src.getAttacker() instanceof ServerPlayerEntity p) || dead == p) return;
            if (dead.getCommandTags().contains("bbc_dummy")) return;
            double v;
            if (dead instanceof ServerPlayerEntity) v = 50;
            else if (dead instanceof Monster) v = dead.getMaxHealth() * 0.5;
            else v = dead.getMaxHealth() * 0.1;
            if (dead.getCommandTags().contains("bbc_ai_boss")) v *= 6;
            long n = Math.round(v);
            if (n > 0) add(p, n, "처치");
        });
    }
}
