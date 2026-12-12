package bbc.job.kotone;

import bbc.combat.WorldFx;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;

import java.util.Locale;

/** 코토네 이펙트 (서버 → 클라이언트 KotoneFx 가 그림): 하트 · 하트 탄 · 반짝 · 스포트라이트 */
final class KtFx {
    private KtFx() {}

    static final int PINK = 0xFF7EB3, YELLOW = 0xFFD84A, WHITE = 0xFFFFFF, RAIN = 0x9AD8FF;

    static String n(double v) { return String.format(Locale.ROOT, "%.2f", v); }
    static String v(Vec3d v) { return n(v.x) + "," + n(v.y) + "," + n(v.z); }

    /** 하트 탄: from → to 로 ticks 동안 날아감 (뒤에 반짝 꼬리) */
    static void heartShot(ServerWorld w, Vec3d from, Vec3d to, int ticks) {
        WorldFx.send(w, from, "kshot:" + v(from) + "," + v(to) + "," + ticks);
        w.playSound(null, from.x, from.y, from.z, SoundEvents.ENTITY_ALLAY_ITEM_THROWN, SoundCategory.PLAYERS, 0.9f, 1.5f);
    }

    /** 하트 여러 개가 퐁 터져 위로 떠오름 */
    static void hearts(ServerWorld w, Vec3d c, int count, double size) {
        WorldFx.send(w, c, "khearts:" + v(c) + "," + count + "," + n(size) + "," + w.getRandom().nextInt(100000));
    }

    static void sparkle(ServerWorld w, Vec3d c, double size) {
        WorldFx.glint(w, c, size, PINK);
        hearts(w, c, 3, 0.25);
        w.playSound(null, c.x, c.y, c.z, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1f, 1.4f);
    }

    /** 돌며 포즈: 분홍 고리 + 주위로 하트 */
    static void poseBurst(ServerWorld w, Vec3d c, double r, boolean big) {
        WorldFx.ring(w, c, new Vec3d(0, 1, 0), 0.4, r, big ? 0.35 : 0.25, 9, PINK);
        if (big) WorldFx.ring(w, c.add(0, 0.4, 0), new Vec3d(0, 1, 0), 0.3, r * 0.8, 0.2, 11, YELLOW);
        for (int i = 0; i < (big ? 8 : 5); i++) {
            double a = Math.PI * 2 * i / (big ? 8 : 5);
            hearts(w, c.add(Math.cos(a) * r * 0.7, 0.2, Math.sin(a) * r * 0.7), 1, 0.3);
        }
        w.playSound(null, c.x, c.y, c.z, SoundEvents.ENTITY_ALLAY_AMBIENT_WITH_ITEM, SoundCategory.PLAYERS, 1f, 1.3f);
    }

    /** 시선 고정: 분홍 물결 두 겹 */
    static void allure(ServerWorld w, ServerPlayerEntity p, double r) {
        Vec3d c = p.getPos().add(0, 1.0, 0);
        WorldFx.ring(w, c, new Vec3d(0, 1, 0), 0.5, r, 0.3, 14, PINK);
        WorldFx.ring(w, c.add(0, 0.3, 0), new Vec3d(0, 1, 0), 0.5, r * 0.75, 0.2, 18, WHITE);
        hearts(w, p.getEyePos().add(0, 0.5, 0), 8, 0.35);
        w.playSound(null, c.x, c.y, c.z, SoundEvents.ENTITY_ALLAY_ITEM_GIVEN, SoundCategory.PLAYERS, 1f, 1.2f);
        w.playSound(null, c.x, c.y, c.z, SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.PLAYERS, 1f, 1.5f);
    }

    /** 멘탈 카드: 머리 위 작은 반짝 (버프 색) */
    static void mental(ServerPlayerEntity p, int rgb) {
        ServerWorld w = p.getServerWorld();
        Vec3d c = p.getEyePos().add(0, 0.55, 0);
        WorldFx.glint(w, c, 0.55, rgb);
        w.playSound(null, c.x, c.y, c.z, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.8f, 1.7f);
    }

    /** 전력 돌입 */
    static void full(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Vec3d c = p.getPos().add(0, 1, 0);
        WorldFx.ring(w, c, new Vec3d(0, 1, 0), 0.3, 2.8, 0.3, 10, RAIN);
        WorldFx.glint(w, p.getEyePos().add(0, 0.6, 0), 1.1, RAIN);
        w.playSound(null, c.x, c.y, c.z, SoundEvents.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 0.8f, 1.6f);
        bbc.job.JobSkills.bar(p, "✦ 전력! 이번 턴 어필 ×3 · 한 장 더", Formatting.AQUA);
    }

    /** 루트 유물 발동 */
    static void relic(ServerPlayerEntity p, int rgb) {
        ServerWorld w = p.getServerWorld();
        WorldFx.glint(w, p.getEyePos().add(0.35, 0.35, 0), 0.8, rgb);
        w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.7f, 1.5f);
    }

    /** 스포트라이트: 위에서 c 로 내리꽂는 빛 원뿔 (life 틱) */
    static void spot(ServerWorld w, Vec3d c, double r, int life) {
        WorldFx.send(w, c, "kspot:" + v(c) + "," + n(r) + "," + life);
    }

    static void tell(ServerPlayerEntity p, Cards.Card c, double v) {
        bbc.job.JobSkills.bar(p, "♪ " + c.name() + " — 어필 " + (int) v, Formatting.LIGHT_PURPLE);
    }

}
