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
    public static final String[] VOICES = {"count1", "count2", "count3", "count4", "count5", "count6", "count7", "count8", "count9",
            "chant_end", "awaken", "flash", "slam", "keys", "combo", "ult_start", "ult_end", "fall", "fall_ult", "fall_end", "kill", "death",
            "f_skill", "f_atk", "f_laugh", "f_awaken", "f_transform", "f_welcome", "f_kill", "f_death", "heart1", "heart2", "heart3"};
    private static final Map<String, SoundEvent> V = new HashMap<>();
    static { for (String k : VOICES) V.put(k, snd("priest_voice." + k)); }

    private static final Map<UUID, Long> LAST = new HashMap<>();
    /** 목소리 (같은 사람은 0.8초에 한 번만 — 겹쳐 말하지 않게) */
    public static void voice(ServerPlayerEntity p, String key) {
        SoundEvent s = V.get(key);
        if (s == null) return;
        long now = p.getServerWorld().getTime();
        Long last = LAST.get(p.getUuid());
        if (last != null && now - last < 16) return;
        LAST.put(p.getUuid(), now);
        p.getServerWorld().playSound(null, p.getBlockPos(), s, SoundCategory.PLAYERS, 1.2f, 1f);
    }
    /** 가끔만 (확률) */
    public static void voiceMaybe(ServerPlayerEntity p, String key, float chance) { if (p.getRandom().nextFloat() < chance) voice(p, key); }

    public static void se(ServerPlayerEntity p, SoundEvent s, float vol, float pitch) {
        p.getServerWorld().playSound(null, p.getBlockPos(), s, SoundCategory.PLAYERS, vol, pitch);
    }

    public static void init() { }
}
