package bbc.skin;

import bbc.combat.Motion;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * YSM 옷 · 소품 덮기 (서버 → 보는 사람 모두). 실제 덮기는 클라이언트 YsmOutfit 이 뼈 크기로 한다.
 * spec 예: "kotone:clothes=stage,crown=1" — 어떤 뼈인지는 각자 자원 팩의 bbc:ysm_outfits/kotone.json.
 */
public final class YsmOutfits {
    private YsmOutfits() {}

    public static void set(ServerPlayerEntity p, String spec, int ticks) { Motion.play(p, "#" + "ysmfit:" + spec + ";ticks=" + ticks); }

    public static void off(ServerPlayerEntity p) { Motion.play(p, "#" + "ysmfit:off"); }
}
