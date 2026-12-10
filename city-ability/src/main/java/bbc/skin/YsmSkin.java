package bbc.skin;

import bbc.core.PlayerData;
import bbc.core.Tasks;
import bbc.job.Jobs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * YSM 외형 관리 (서버). YSM 은 처음 들어온 사람에게 기본 모델을 입히므로, 접속할 때마다 우리 쪽 기록대로 맞춤:
 *  - 기록 없음 → YSM 모델 끔 (/ysm model disable … true) = 자기 마인크래프트 스킨 그대로
 *  - 기록 있음 (전용 직업 · 산 스킨) → 모델 켜고 그 모델로 (/ysm model set … true)
 * 기록: PlayerData 의 "skin.model" · "skin.tex". 직업·상점은 set / clear 만 부르면 됨.
 * YSM 이 없으면 아무것도 안 함.
 */
public final class YsmSkin {
    private YsmSkin() {}

    public static boolean ysm() { return FabricLoader.getInstance().isModLoaded("yes_steve_model"); }

    public static void register() {
        // YSM 이 접속 처리(기본 모델 입히기)를 끝낸 뒤에 덮어쓰도록 2초 뒤
        ServerPlayConnectionEvents.JOIN.register((h, sender, server) -> {
            ServerPlayerEntity p = h.getPlayer();
            Tasks.later(40, () -> { if (!p.isRemoved()) apply(p); });
        });
    }

    /** 기록대로 외형을 맞춤 */
    public static void apply(ServerPlayerEntity p) {
        if (!ysm()) return;
        PlayerData.Entry e = Jobs.entry(p);
        String model = e.str("skin.model");
        String name = p.getGameProfile().getName();
        if (model.isEmpty()) {
            run(p, "ysm model disable " + name + " true");
        } else {
            String tex = e.str("skin.tex");
            run(p, "ysm model disable " + name + " false");
            run(p, "ysm model set " + name + " " + model + " " + (tex.isEmpty() ? "default" : tex) + " true");
        }
    }

    /** 이 사람의 외형을 YSM 모델로 (전용 직업 · 스킨 구매) */
    public static void set(ServerPlayerEntity p, String model, String tex) {
        PlayerData.Entry e = Jobs.entry(p);
        e.str("skin.model", model);
        e.str("skin.tex", tex == null ? "" : tex);
        PlayerData.get(p.getServer()).markDirty();
        apply(p);
    }

    /** 자기 스킨으로 되돌림 */
    public static void clear(ServerPlayerEntity p) {
        PlayerData.Entry e = Jobs.entry(p);
        e.jd.remove("skin.model");
        e.jd.remove("skin.tex");
        PlayerData.get(p.getServer()).markDirty();
        apply(p);
    }

    private static void run(ServerPlayerEntity p, String cmd) {
        var server = p.getServer();
        if (server == null) return;
        try { server.getCommandManager().executeWithPrefix(server.getCommandSource().withSilent(), cmd); }
        catch (Throwable t) { System.out.println("[bbc.skin] YSM 명령 실패: /" + cmd + " — " + t); }
    }
}
