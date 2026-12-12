package bbc.job.kotone;

import bbc.combat.Combat;
import bbc.combat.Fx;
import bbc.combat.Hit;
import bbc.combat.Motion;
import bbc.core.Money;
import bbc.core.Tasks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ItemStackParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * 코토네 소품 기술 — 꿀꿀 저금통 내리찍기, P드링크.
 * 모션은 YSM 뼈 직접 모션(ysm:kt_piggy / ysm:kt_drink, 클라이언트 YsmMotionPlayer)이고, 손에 든 소품도 그쪽이 보여 줌.
 * 코토네 직업에선 카드(꿀꿀 저금통)와 P드링크 칸(5)이 이 함수들을 부른다.
 */
public final class KotoneProps {
    private KotoneProps() {}

    /** 모션에서 저금통이 바닥에 닿는 틱 (kt_piggy 0.45초) */
    static final int PIGGY_HIT_TICK = 9;
    static final float PIGGY_BASE = 6f;
    static final float PIGGY_MAX_MUL = 4f;

    /** 잔고에 따른 배율: 1 + 0.6·log10(1 + 잔고/100), 최대 ×4 (0원 ×1, 1천원 ×1.6, 1만원 ×2.2, 10만원 ×2.8, 100만원 ×3.4) */
    public static float piggyMul(long money) {
        return (float) Math.min(PIGGY_MAX_MUL, 1 + 0.6 * Math.log10(1 + money / 100.0));
    }

    public static void piggySlam(ServerPlayerEntity p) { piggySlam(p, PIGGY_BASE * piggyMul(Money.get(p))); }

    /** 피해를 정해서 (코토네 카드: 어필 → 피해) */
    public static void piggySlam(ServerPlayerEntity p, float dmg) {
        ServerWorld w = p.getServerWorld();
        long money = Money.get(p);
        Motion.play(p, "ysm:kt_piggy");
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, PIGGY_HIT_TICK + 8, 3, false, false));
        w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_PIG_AMBIENT, SoundCategory.PLAYERS, 1f, 1.3f);
        Tasks.later(5, () -> w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 0.9f, 0.7f));
        Tasks.later(PIGGY_HIT_TICK, () -> {
            if (!p.isAlive()) return;
            Vec3d look = p.getRotationVec(1f); Vec3d flat = new Vec3d(look.x, 0, look.z);
            flat = flat.lengthSquared() < 1e-4 ? new Vec3d(0, 0, 1) : flat.normalize();
            Vec3d at = p.getPos().add(flat.multiply(1.3));
            double r = 2.8 + Math.min(1.2, money / 200000.0);   // 잔고가 많으면 충격파도 조금 넓게
            Hit h = new Hit(dmg, Hit.Kind.DOWN, 30, 0.35, 0.3, 30, true, true);
            int n = 0;
            for (Entity en : w.getOtherEntities(p, new Box(at, at).expand(r, 1.5, r), x -> x instanceof LivingEntity && x.isAlive() && !(x instanceof ArmorStandEntity))) {
                LivingEntity t = (LivingEntity) en;
                if (t.getPos().squaredDistanceTo(at) > r * r || !bbc.job.alchemy.Targets.canHit(p, t)) continue;
                if (Combat.hit(p, t, h) != Combat.Result.MISS) n++;
            }
            // 연출: 바닥 충격파 · 흙먼지 · 동전 튐 · 만화 글자 · 흔들림
            Fx.wave(w, at.add(0, 0.05, 0), 0.4, r, Fx.GOLD, 10);
            Fx.debris(w, at, 10, 0.8);
            int coins = 8 + (int) Math.min(24, Math.log10(1 + money) * 4);
            w.spawnParticles(new ItemStackParticleEffect(ParticleTypes.ITEM, new ItemStack(Items.GOLD_NUGGET)), at.x, at.y + 0.4, at.z, coins, 0.5, 0.2, 0.5, 0.25);
            w.spawnParticles(new ItemStackParticleEffect(ParticleTypes.ITEM, new ItemStack(Items.PINK_DYE)), at.x, at.y + 0.4, at.z, 6, 0.3, 0.2, 0.3, 0.15);
            Fx.word(w, at.add(0, 1.2, 0), Fx.SLAM, 1.1f);
            Fx.shakeAround(w, at, 6, 0.6f);
            w.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.PLAYERS, 0.8f, 1.4f);
            w.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 1f, 0.8f);
            w.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_CHAIN_BREAK, SoundCategory.PLAYERS, 1f, 1.6f);
            p.sendMessage(Text.literal(String.format(java.util.Locale.ROOT, "꿀꿀! 잔고 %s → 피해 %.1f (×%.2f) · %d명", Money.fmt(money), dmg, piggyMul(money), n)).formatted(Formatting.LIGHT_PURPLE), true);
        });
    }

    /** 모션에서 다 마시고 "푸핫" 하는 틱 (kt_drink 1.12초) */
    static final int DRINK_DONE_TICK = 22;

    public static void drink(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Motion.play(p, "ysm:kt_drink");
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, DRINK_DONE_TICK, 2, false, false));
        for (int t = 10; t <= 20; t += 4) { int tt = t; Tasks.later(tt, () -> w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_GENERIC_DRINK, SoundCategory.PLAYERS, 0.8f, 1.15f + tt * 0.01f)); }
        Tasks.later(DRINK_DONE_TICK, () -> {
            if (!p.isAlive()) return;
            p.heal(6);
            Stage st = KotoneJob.stage(p);
            if (st != null) st.addGenki(7, true);   // 코토네 무대 중: 고정 원기 +7
            else p.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, 20 * 20, 1, false, true));
            w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_PLAYER_BURP, SoundCategory.PLAYERS, 0.7f, 1.4f);
            w.spawnParticles(ParticleTypes.HAPPY_VILLAGER, p.getX(), p.getY() + 1.6, p.getZ(), 8, 0.4, 0.3, 0.4, 0.05);
            p.sendMessage(Text.literal(st != null ? "푸핫! 체력 +6 · 원기 +7" : "푸핫! 체력 +6 · 흡수 20초").formatted(Formatting.YELLOW), true);
        });
    }
}
