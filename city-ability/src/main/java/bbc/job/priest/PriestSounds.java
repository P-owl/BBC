package bbc.job.priest;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 신부 소리. priest_se.* = 직접 합성한 효과음 (모드 안). priest_voice.* = 목소리 — 소리 파일은 모드에 없고
 * 따로 받는 리소스팩(BBC_Priest_Voice)에만 있음. 팩이 없으면 목소리만 안 남.
 */
public final class PriestSounds {
    private PriestSounds() {}

    private static SoundEvent snd(String path) {
        Identifier id = Identifier.of("bbc", path);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }
    public static final SoundEvent PALM = snd("priest_se.palm"), PALM_BIG = snd("priest_se.palm_big"), KEY = snd("priest_se.key"),
            ROCK = snd("priest_se.rock"), MUD = snd("priest_se.mud"), DARK = snd("priest_se.dark");

    /** 목소리 줄 (리소스팩 sounds.json 의 이벤트 이름과 같음) */
    public static final String[] VOICES = {"hx_awaken", "hx_kill", "hx_cross", "hx_go", "hx_ram", "hx_hard", "hx_flee", "hx_iron", "chant1", "chant2", "chant_end", "chant_now", "awaken", "flash", "slam", "keys", "combo", "ult_start", "ult_end", "fall", "fall_ult", "fall_end", "kill", "death", "kiai", "f_transform", "f_welcome", "f_awaken", "f_skill", "f_atk", "f_laugh", "heart1", "heart2", "heart3", "f_kill", "f_death", "hk_fan", "hk_slide", "hk_rise", "hk_lunge", "hk_pillar", "hk_rain", "hk_wall", "hk_atk", "hk_kill", "hk_death", "hk_chant", "hp_awaken", "hp_fire", "hp_smash", "hp_pile", "hp_glide", "hp_spin", "hp_air", "hp_buff", "hp_atk", "hp_kill", "bchant1", "bchant2", "bchant3", "bchant4", "bchant5", "bchant6", "bchant7", "bchant8", "bchant9", "bchant0", "bchant_fin", "fist_awaken", "fist_taunt", "fist_shout", "fist_name", "fist_end", "fist_hit", "fist_big", "fk1", "fk3", "fk4"};
    private static final Map<String, SoundEvent> V = new HashMap<>();
    static { for (String k : VOICES) V.put(k, snd("priest_voice." + k)); }
    /** 줄 길이 (틱, 팩의 가장 긴 변형 기준 — 팩을 다시 만들면 build.py 의 .lens.json 으로 갱신) */
    private static final Map<String, Integer> LEN = new HashMap<>();
    static { Object[] l = {"hx_awaken", 86, "hx_kill", 90, "hx_cross", 66, "hx_go", 80, "hx_ram", 30, "hx_hard", 25, "hx_flee", 36, "hx_iron", 112, "chant1", 37, "chant2", 80, "chant_end", 93, "chant_now", 25, "awaken", 25, "flash", 18, "slam", 15, "keys", 25, "combo", 25, "ult_start", 28, "ult_end", 18, "fall", 56, "fall_ult", 47, "fall_end", 57, "kill", 60, "death", 35, "kiai", 13, "f_transform", 65, "f_welcome", 85, "f_awaken", 42, "f_skill", 30, "f_atk", 27, "f_laugh", 57, "heart1", 64, "heart2", 23, "heart3", 44, "f_kill", 80, "f_death", 39, "hk_fan", 38, "hk_slide", 18, "hk_rise", 17, "hk_lunge", 18, "hk_pillar", 15, "hk_rain", 40, "hk_wall", 17, "hk_atk", 11, "hk_kill", 67, "hk_death", 60, "hk_chant", 29, "hp_awaken", 88, "hp_fire", 22, "hp_smash", 20, "hp_pile", 23, "hp_glide", 16, "hp_spin", 27, "hp_air", 18, "hp_buff", 41, "hp_atk", 10, "hp_kill", 32, "bchant1", 154, "bchant2", 136, "bchant3", 46, "bchant4", 82, "bchant5", 86, "bchant6", 204, "bchant7", 128, "bchant8", 110, "bchant9", 92, "bchant0", 37, "bchant_fin", 66, "fist_awaken", 96, "fist_taunt", 45, "fist_shout", 90, "fist_name", 28, "fist_end", 110, "fist_hit", 10, "fist_big", 15, "fk1", 120, "fk3", 60, "fk4", 228}; for (int i = 0; i < l.length; i += 2) LEN.put((String) l[i], (Integer) l[i + 1]); }
    /** 우선순위: 3 = 영창 · 각성 · 각성기 · 변신 · 죽음 (말하던 걸 끊고 바로), 2 = 기술 이름 · 처치 · 웃음, 1 = 잡담(평타 기합) — 다른 말 중이면 안 함 */
    private static int prio(String k) {
        if (k.startsWith("chant") || k.startsWith("bchant") || k.startsWith("fist_") || k.startsWith("ult") || k.startsWith("heart") || k.equals("awaken") || k.equals("f_awaken")
                || k.startsWith("fall") || k.equals("f_transform") || k.equals("f_welcome") || k.endsWith("death")) return 3;
        if (k.equals("combo") || k.equals("f_atk") || k.equals("kiai") || k.equals("hk_atk") || k.equals("hp_atk")) return 1;
        if (k.equals("hp_awaken") || k.equals("hk_chant") || k.equals("hx_awaken") || k.equals("hx_flee")) return 3;
        return 2;
    }
    private record Talk(String key, int prio, long until) {}
    private static final Map<UUID, Talk> TALK = new HashMap<>();

    /**
     * 목소리 — 한 사람은 한 번에 한 줄만. 말하는 중에 더 중요한 줄(같거나 높은 우선순위)이 오면 앞 줄을 끊고 바로,
     * 낮은 줄은 버림. (예전엔 0.8초 잠금 하나라 영창 · 각성기 대사가 앞의 기합에 막혀 통째로 안 나오는 일이 있었음)
     */
    public static void voice(ServerPlayerEntity p, String key) {
        key = KeyArts.remap(p, key);   // 흑건 사수는 시엘 목소리
        if (key == null) return;
        SoundEvent s = V.get(key);
        if (s == null) return;
        long now = p.getServerWorld().getTime();
        int pr = prio(key);
        Talk cur = TALK.get(p.getUuid());
        if (cur != null && now < cur.until()) {
            if (pr < cur.prio() || pr == 1) return;
            stop(p, cur.key());
        }
        TALK.put(p.getUuid(), new Talk(key, pr, now + LEN.getOrDefault(key, 30) + 2));
        p.getServerWorld().playSound(null, p.getX(), p.getY() + 1.5, p.getZ(), s, SoundCategory.PLAYERS, 1.4f, 1f);
        subtitle(p, key);
    }
    /** 대사 자막: 근처 사람 화면 아래에 (번역 키만 보냄 — 문장은 음성팩 언어 파일에만, 없으면 안 뜸) */
    static void subtitle(ServerPlayerEntity p, String key) {
        var pl = new bbc.net.CutscenePayload("#sub:bbc.sub.priest_voice." + key + ";" + LEN.getOrDefault(key, 40), p.getId(), -1);
        for (ServerPlayerEntity o : p.getServerWorld().getPlayers())
            if (o.squaredDistanceTo(p) < 24 * 24 && net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(o, bbc.net.CutscenePayload.ID))
                net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(o, pl);
    }
    /** 음성팩의 효과음 (목소리 줄 규칙 없이 바로) — 주먹 타격음 등 */
    public static void packSe(ServerPlayerEntity p, String key, float vol, float pitch) {
        SoundEvent s = V.get(key);
        if (s != null) p.getServerWorld().playSound(null, p.getX(), p.getY() + 1, p.getZ(), s, SoundCategory.PLAYERS, vol, pitch);
    }
    /** 하던 말 끊기 (근처 사람 모두에게) */
    private static void stop(ServerPlayerEntity p, String key) {
        var pkt = new net.minecraft.network.packet.s2c.play.StopSoundS2CPacket(Identifier.of("bbc", "priest_voice." + key), SoundCategory.PLAYERS);
        for (ServerPlayerEntity o : p.getServerWorld().getPlayers()) if (o.squaredDistanceTo(p) < 48 * 48) o.networkHandler.sendPacket(pkt);
    }
    public static int len(String k) { return LEN.getOrDefault(k, 40); }
    /** 지금 말하는 중인가 */
    public static boolean talking(ServerPlayerEntity p) { Talk t = TALK.get(p.getUuid()); return t != null && p.getServerWorld().getTime() < t.until(); }
    public static void quiet(ServerPlayerEntity p) { Talk t = TALK.remove(p.getUuid()); if (t != null) stop(p, t.key()); }
    /** 가끔만 (확률) */
    public static void voiceMaybe(ServerPlayerEntity p, String key, float chance) { if (p.getRandom().nextFloat() < chance) voice(p, key); }

    public static void se(ServerPlayerEntity p, SoundEvent s, float vol, float pitch) {
        p.getServerWorld().playSound(null, p.getBlockPos(), s, SoundCategory.PLAYERS, vol, pitch);
    }

    public static void init() { }
}
