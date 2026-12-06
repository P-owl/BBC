package bbc.boss;

import bbc.combat.Motion;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.World;

import java.util.EnumSet;

/**
 * 기둥 사내 보스 (서버 쪽 몸). 클라이언트는 이 몸을 그리지 않고 같은 자리에 플레이어 모델 꼭두각시(client/BossPuppets)를 세워
 * 플레이어와 똑같은 모션 · 굽힘 · 뿔 · 칼날을 그대로 씀. 평타 · 가드 · 패링 · 대시 · 회피는 MobAI 보스 단계(bbc_ai_boss),
 * 보스 기술 · 예고 장판 · 페이즈는 BossWind 가 맡음. 체력은 화면 위 보스 막대.
 */
public class PillarBossEntity extends HostileEntity {
    public static final String TAG = "bbc_pillar_boss";
    /** 0 = 바람 (지금은 바람만) */
    private static final TrackedData<Integer> KIND = DataTracker.registerData(PillarBossEntity.class, TrackedDataHandlerRegistry.INTEGER);

    public final ServerBossBar bar = new ServerBossBar(Text.literal("바람의 전사").formatted(Formatting.BOLD), BossBar.Color.WHITE, BossBar.Style.NOTCHED_10);
    // ── 패턴 상태 (BossWind 가 씀) ──
    public int phase = 1;
    public long busyUntil, nextSkillAt, invulnUntil, rainUntil, lastStance;
    public float lockYaw = Float.NaN;
    // ── 버팀 (슈퍼아머): 기술 쓰는 중엔 맞아도 안 끊기고 안 밀림, 짧은 사이에 많이 맞으면 잠깐 버티며 둘레를 밀어냄 ──
    public long armorUntil, poiseFrom;
    public int poiseHits;
    /** 이번 타격에 경직 · 밀림을 무시하는가 (피해는 들어감) */
    public boolean armored() {
        long now = bbc.combat.Combat.now();
        if (busy() || now < armorUntil) return true;
        if (now - poiseFrom > 60) { poiseFrom = now; poiseHits = 0; }
        poiseHits++;
        int limit = phase == 1 ? 8 : phase == 2 ? 6 : 4;
        if (poiseHits >= limit) {
            poiseHits = 0;
            armorUntil = now + (phase == 1 ? 40 : 60);
            if (getWorld() instanceof net.minecraft.server.world.ServerWorld w) bbc.job.vampire.BossWind.breakFree(this, w);
            return true;
        }
        return false;
    }
    public String lastSkill = "";

    public PillarBossEntity(EntityType<? extends HostileEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 150;
        addCommandTag("bbc_ai_boss");   // 평타 · 가드 · 패링은 MobAI 보스 단계
        addCommandTag(TAG);
        setPersistent();
    }

    public static DefaultAttributeContainer.Builder attributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 1000)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3)
                .add(EntityAttributes.GENERIC_ARMOR, 10)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.8)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(KIND, 0);
    }
    public int kind() { return dataTracker.get(KIND); }

    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(2, new Chase(this));
        goalSelector.add(8, new LookAroundGoal(this));
        targetSelector.add(1, new RevengeGoal(this));
        targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
    }

    /** 기술을 쓰는 중 (예고 · 시전) — MobAI 평타와 쫓아가기를 쉼 */
    public boolean busy() { return bbc.combat.Combat.now() < busyUntil; }

    /** 상대에게 다가감 (가까우면 멈추고 평타는 MobAI 가) */
    static final class Chase extends Goal {
        final PillarBossEntity b; int repath;
        Chase(PillarBossEntity b) { this.b = b; setControls(EnumSet.of(Control.MOVE, Control.LOOK)); }
        @Override public boolean canStart() { return b.getTarget() != null && b.getTarget().isAlive() && !b.busy(); }
        @Override public boolean shouldContinue() { return canStart(); }
        @Override public void tick() {
            var t = b.getTarget();
            if (t == null) return;
            b.getLookControl().lookAt(t, 30, 30);
            double d = b.squaredDistanceTo(t);
            if (d < 2.4 * 2.4) { b.getNavigation().stop(); return; }
            if (--repath <= 0) { repath = 8; b.getNavigation().startMovingTo(t, d > 64 ? 1.25 : 1.05); }
        }
        @Override public void stop() { b.getNavigation().stop(); }
    }

    @Override public boolean tryAttack(Entity target) { return false; }   // 바닐라 근접 공격 대신 전투 엔진

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) return;
        bbc.job.vampire.BossWind.tick(this);
        bar.setPercent(Math.max(0f, getHealth() / getMaxHealth()));
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (!getWorld().isClient && bbc.combat.Combat.now() < invulnUntil && !source.isOf(net.minecraft.entity.damage.DamageTypes.OUT_OF_WORLD)) return false;
        return super.damage(source, amount);
    }

    @Override
    public void onStartedTrackingBy(ServerPlayerEntity player) {
        super.onStartedTrackingBy(player);
        bar.addPlayer(player);
        Motion.play(this, "#stance:stance_pw");   // 꼭두각시에 싸움 자세
    }

    @Override
    public void onStoppedTrackingBy(ServerPlayerEntity player) {
        super.onStoppedTrackingBy(player);
        bar.removePlayer(player);
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (getWorld() instanceof ServerWorld w) bbc.job.vampire.BossWind.onDeath(this, w, source);
        bar.clearPlayers();
    }

    @Override
    protected void dropLoot(DamageSource source, boolean causedByPlayer) {
        super.dropLoot(source, causedByPlayer);
        bbc.job.vampire.BossWind.dropLoot(this);
    }

    @Override public boolean canImmediatelyDespawn(double distance) { return false; }
    @Override public boolean cannotDespawn() { return true; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.ENTITY_PLAYER_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.ENTITY_PLAYER_DEATH; }
    @Override protected SoundEvent getAmbientSound() { return null; }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("BossKind", kind());
        nbt.putInt("BossPhase", phase);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        dataTracker.set(KIND, nbt.getInt("BossKind"));
        phase = Math.max(1, nbt.getInt("BossPhase"));
        if (hasCustomName()) bar.setName(getDisplayName());
    }
}
