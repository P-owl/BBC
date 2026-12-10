package bbc.skin;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * YSM 외형 — 실제 처리는 별도 모드 "YSM Own Skin"(ysm_ownskin)이 맡음:
 * 기록 없는 사람은 접속할 때 자기 스킨으로, 기록 있는 사람은 그 모델로. 여기서는 전용 직업 · 스킨 상점이 기록만 바꿈.
 * 그 모드가 없으면 YSM 명령으로 바로 바꾸기만 함 (접속 때 유지는 안 됨).
 */
public final class YsmSkin {
    private YsmSkin() {}

    public static boolean ysm() { return FabricLoader.getInstance().isModLoaded("yes_steve_model"); }
    static boolean ownSkin() { return FabricLoader.getInstance().isModLoaded("ysm_ownskin"); }

    /** 이 사람의 외형을 YSM 모델로 (전용 직업 · 스킨 구매) */
    public static void set(ServerPlayerEntity p, String model, String tex) {
        String name = p.getGameProfile().getName(), t = tex == null || tex.isBlank() ? "default" : tex;
        if (ownSkin()) run(p, "ownskin set " + name + " " + model + " " + t);
        else if (ysm()) { run(p, "ysm model disable " + name + " false"); run(p, "ysm model set " + name + " " + model + " " + t + " true"); }
    }

    /** 자기 스킨으로 되돌림 */
    public static void clear(ServerPlayerEntity p) {
        String name = p.getGameProfile().getName();
        if (ownSkin()) run(p, "ownskin vanilla " + name);
        else if (ysm()) run(p, "ysm model disable " + name + " true");
    }

    private static void run(ServerPlayerEntity p, String cmd) {
        var server = p.getServer();
        if (server == null) return;
        try { server.getCommandManager().executeWithPrefix(server.getCommandSource().withSilent(), cmd); }
        catch (Throwable t) { System.out.println("[bbc.skin] 명령 실패: /" + cmd + " — " + t); }
    }
}
