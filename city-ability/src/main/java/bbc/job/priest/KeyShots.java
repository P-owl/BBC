package bbc.job.priest;

import bbc.combat.Awaken;
import bbc.core.PlayerData;
import bbc.job.Jobs;
import net.minecraft.server.network.ServerPlayerEntity;

/** 시험 촬영 (client/ShotRig, -Dbbc.shots) 이 서버 쪽에서 부르는 것 — 흑건 사수로 만들고 기술 · 각성 · 각성기를 바로 씀 (재사용 대기 · 자원 무시). 평소 게임에선 안 쓰임 */
public final class KeyShots {
    private KeyShots() {}
    public static void setup(ServerPlayerEntity p) {
        Jobs.set(p, Jobs.byId(PriestJob.ID));
        PlayerData.Entry e = Jobs.entry(p);
        e.num(PriestJob.P + "rank", 3);
        e.str(PriestJob.P + "style", PriestJob.Style.KEYS.id);
        e.num(PriestJob.P + "faith", 90);
        e.flag(PriestJob.P + "faithInit", true);
        Jobs.dirty(p);
    }
    public static boolean awakened(ServerPlayerEntity p) { return Awaken.active(p); }
    /** 각성 (게이지 채우고 G) */
    public static void awaken(ServerPlayerEntity p) { Awaken.add(p, Awaken.MAX * 2); Awaken.press(p); Awaken.extend(p, 4000); }   // 촬영이 끝날 때까지 각성 유지
    /** 각성기 (각성 중 G) */
    public static void ult(ServerPlayerEntity p) { Awaken.press(p); }
    /** 기술 i (각성 중이면 각성 카드). 땅에서 쓰는 기본형 */
    public static void skill(ServerPlayerEntity p, int i) { KeyArts.use(p, Jobs.entry(p), i); }
    public static int count(ServerPlayerEntity p) { return KeyArts.list(p, Jobs.entry(p)).length; }
    public static String name(ServerPlayerEntity p, int i) { return KeyArts.list(p, Jobs.entry(p))[i].name(); }
}
