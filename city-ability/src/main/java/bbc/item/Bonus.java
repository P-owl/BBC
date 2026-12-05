package bbc.item;

import bbc.core.PlayerData;
import bbc.job.Jobs;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.registry.tag.EntityTypeTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 장비 옵션 · 유물 · 임플란트 · 소모품 버프를 한곳에 모아 더한 값. 각 시스템(전투 엔진 · 스태미나 · 기술 재사용 …)은 여기만 물어봄.
 * 1초마다 다시 계산 (장비를 바꾸면 바로 다시 계산하도록 dirty 도 있음). 값은 비율(0.1 = 10%) 또는 수치.
 */
public final class Bonus {
    private Bonus() {}

    public enum Key {
        DMG("주는 피해", true), M1_DMG("평타 피해", true), SKILL_DMG("기술 피해", true), FIST_DMG("맨손 평타 피해", true),
        LOW_HP_DMG("체력 30% 이하일 때 피해", true), COMBO_DMG("콤보 10타 이상 피해", true), STUN_DMG("경직 중인 적에게 피해", true),
        UNDEAD_DMG("언데드에게 피해", true), AIR_DMG("공중 공격 피해", true),
        TAKEN("받는 피해 감소", true), FIRE_TAKEN("화염 피해 감소", true), FALL_TAKEN("낙하 피해 감소", true),
        HP("최대 체력", false), HP_PCT("최대 체력", true), SPEED("이동 속도", true), NIGHT_SPEED("밤 이동 속도", true), KB_RES("넉백 저항", true),
        SKILL_CD("기술 재사용 감소", true), DASH_CD("대시 재사용 감소", true), EVADE_CD("회피기 재사용 감소", true),
        PARRY_TICKS("패링 창 (틱)", false), STAMINA_REGEN("스태미나 회복", true), AWAKEN_GAIN("각성 게이지 획득", true),
        GUARD_GAUGE("가드 게이지", true), KILL_HEAL("처치 시 체력 회복", false),
        // 재능 카드에서 더 생긴 것
        FIRST_HIT("체력이 가득한 적에게 피해", true), BACK_DMG("등 뒤 공격 피해", true), NIGHT_DMG("밤 피해", true), FULL_HP_DMG("체력이 가득할 때 피해", true),
        BOSS_DMG("보스에게 피해", true), PLAYER_DMG("플레이어에게 피해", true), LIFESTEAL("흡혈", true),
        PARRY_STAMINA("패링 시 스태미나", false), PARRY_HEAL("패링 시 체력", false), GUARD_DR("가드 중 받는 피해 감소", true), AWAKEN_TIME("각성 지속", true),
        KILL_STAMINA("처치 시 스태미나", false), KILL_AWAKEN("처치 시 각성 게이지", false), REGEN("초당 체력 회복", false), HEAL_MUL("받는 회복", true),
        PROJ_TAKEN("투사체 피해 감소", true), EXPLO_TAKEN("폭발 피해 감소", true), MOB_TAKEN("몬스터 피해 감소", true), PLAYER_TAKEN("플레이어 피해 감소", true),
        LOW_HP_TAKEN("체력 30% 이하 받는 피해 감소", true), THORNS("근접 피해 반사", true), STAMINA_MAX("최대 스태미나", false),
        ARMOR("방어", false), LUCK("행운", false), JUMP("점프", true), MINE("채굴 속도", true), REACH("닿는 거리", false), STEP("턱 오르기", false),
        SAFE_FALL("안전 낙하", false), OXYGEN("물속 숨", false), WATER("물속 이동", false), SNEAK("웅크려 걷기", true), BURN_TIME("불타는 시간 감소", true),
        LOOT("몬스터 드롭 확률", true), STAT_EXP("스탯 경험치", true), EP_GAIN("존재치", true);
        public final String label; public final boolean pct;
        Key(String label, boolean pct) { this.label = label; this.pct = pct; }
        public String fmt(double v) {
            if (pct) return (v >= 0 ? "+" : "") + Math.round(v * 1000) / 10.0 + "%";
            return (v >= 0 ? "+" : "") + (Math.abs(v - Math.round(v)) < 0.05 ? String.valueOf(Math.round(v)) : String.valueOf(Math.round(v * 10) / 10.0));
        }
    }

    private static final Map<UUID, EnumMap<Key, Double>> CACHE = new HashMap<>();
    /** 시간 제한 버프 (소모품 · 유물 · 임플란트 액티브): 플레이어 → 키 → {값, 끝 틱} */
    private static final Map<UUID, EnumMap<Key, double[]>> TIMED = new HashMap<>();
    private static long clock;

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Bonus::tick);
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> clear(h.getPlayer().getUuid()));
    }

    private static void tick(MinecraftServer s) {
        clock++;
        if (clock % 20 != 0) return;
        for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList()) {
            recompute(p); applyAttributes(p);
            double regen = get(p, Key.REGEN);
            if (regen > 0 && p.isAlive() && p.getHealth() < p.getMaxHealth()) p.heal((float) regen);
        }
    }

    public static long now() { return clock; }

    /** 장비 · 유물 · 임플란트가 바뀜 → 바로 다시 계산 */
    public static void dirty(ServerPlayerEntity p) { recompute(p); applyAttributes(p); }

    public static double get(LivingEntity le, Key k) {
        if (!(le instanceof ServerPlayerEntity p)) return 0;
        EnumMap<Key, Double> m = CACHE.get(p.getUuid());
        double v = m == null ? 0 : m.getOrDefault(k, 0.0);
        EnumMap<Key, double[]> t = TIMED.get(p.getUuid());
        if (t != null) { double[] b = t.get(k); if (b != null && clock < b[1]) v += b[0]; }
        return v;
    }

    public static void buff(ServerPlayerEntity p, Key k, double v, int ticks) {
        TIMED.computeIfAbsent(p.getUuid(), x -> new EnumMap<>(Key.class)).put(k, new double[]{v, clock + ticks});
    }

    static void recompute(ServerPlayerEntity p) {
        EnumMap<Key, Double> m = new EnumMap<>(Key.class);
        PlayerData.Entry e = Jobs.entry(p);
        // 장비: 손의 무기 + 갑옷 네 칸
        Gear.addTo(m, p.getMainHandStack(), true);
        for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) Gear.addTo(m, p.getEquippedStack(s), false);
        for (int i = 0; i < Relic.SLOTS; i++) { Relic r = Relic.slot(e, i); if (r != null) r.addTo(m, Relic.level(e, i), p); }
        for (Implant.Part part : Implant.Part.values()) { Implant im = Implant.installed(e, part); if (im != null) im.addTo(m); }
        for (bbc.grow.Talent t : bbc.grow.Growth.cards(e)) t.addTo(m);
        if (bbc.job.priest.PriestJob.is(e)) {   // 신부 상시: 퇴마 · 체술 대행자 맨손
            m.merge(Key.UNDEAD_DMG, 0.2 + 0.05 * bbc.job.priest.PriestJob.rank(e), Double::sum);
            if (bbc.job.priest.PriestJob.Style.of(e) == bbc.job.priest.PriestJob.Style.BODY) m.merge(Key.FIST_DMG, 0.15, Double::sum);
        }
        CACHE.put(p.getUuid(), m);
    }

    // ═════════ 전투 엔진이 부르는 곳 ═════════

    /** 주는 피해 배율 (Combat.hit) */
    public static float dealt(LivingEntity atk, LivingEntity t, boolean m1, boolean weapon) {
        if (!(atk instanceof ServerPlayerEntity p)) return 1f;
        double m = 1 + get(p, Key.DMG) + (m1 ? get(p, Key.M1_DMG) : get(p, Key.SKILL_DMG));
        if (m1 && !weapon) m += get(p, Key.FIST_DMG);
        if (p.getHealth() <= p.getMaxHealth() * 0.3f) m += get(p, Key.LOW_HP_DMG);
        bbc.combat.Fighter mf = bbc.combat.Combat.peek(p), tf = bbc.combat.Combat.peek(t);
        if (mf != null && mf.comboHits() >= 10) m += get(p, Key.COMBO_DMG);
        if (tf != null && tf.stunned()) m += get(p, Key.STUN_DMG);
        if (t.getType().isIn(EntityTypeTags.UNDEAD) || (t instanceof ServerPlayerEntity tp && bbc.job.vampire.VampireJob.is(Jobs.entry(tp)))) m += get(p, Key.UNDEAD_DMG);
        if (!p.isOnGround()) m += get(p, Key.AIR_DMG);
        if (t.getHealth() >= t.getMaxHealth() - 0.01f) m += get(p, Key.FIRST_HIT);
        if (p.getHealth() >= p.getMaxHealth() - 0.01f) m += get(p, Key.FULL_HP_DMG);
        if (p.getWorld().isNight()) m += get(p, Key.NIGHT_DMG);
        if (t instanceof net.minecraft.entity.player.PlayerEntity) m += get(p, Key.PLAYER_DMG);
        if (bbc.combat.Awaken.isBoss(t) || t.getCommandTags().contains("bbc_pillar_boss")) m += get(p, Key.BOSS_DMG);
        {   // 등 뒤: 맞는 쪽이 보는 방향과 때린 쪽 방향이 반대
            net.minecraft.util.math.Vec3d look = t.getRotationVec(1f).multiply(1, 0, 1), to = p.getPos().subtract(t.getPos()).multiply(1, 0, 1);
            if (look.lengthSquared() > 1e-4 && to.lengthSquared() > 1e-4 && look.normalize().dotProduct(to.normalize()) < -0.35) m += get(p, Key.BACK_DMG);
        }
        m *= Relic.parryEmpower(p, m1);
        return (float) Math.max(0.1, m);
    }

    /** 받는 피해 배율 (LivingEntity.modifyAppliedDamage 끝에서) */
    public static float taken(LivingEntity t, DamageSource src) {
        if (!(t instanceof ServerPlayerEntity p)) return 1f;
        double m = 1 - get(p, Key.TAKEN);
        if (src.isIn(DamageTypeTags.IS_FIRE)) m -= get(p, Key.FIRE_TAKEN);
        if (src.isOf(DamageTypes.FALL)) m -= get(p, Key.FALL_TAKEN);
        if (src.isIn(DamageTypeTags.IS_PROJECTILE)) m -= get(p, Key.PROJ_TAKEN);
        if (src.isIn(DamageTypeTags.IS_EXPLOSION)) m -= get(p, Key.EXPLO_TAKEN);
        if (src.getAttacker() instanceof net.minecraft.entity.mob.Monster) m -= get(p, Key.MOB_TAKEN);
        if (src.getAttacker() instanceof net.minecraft.entity.player.PlayerEntity) m -= get(p, Key.PLAYER_TAKEN);
        if (p.getHealth() <= p.getMaxHealth() * 0.3f) m -= get(p, Key.LOW_HP_TAKEN);
        return (float) Math.max(0.05, m);
    }

    public static double cdMul(LivingEntity le, Key k) { return Math.max(0.3, 1 - get(le, k)); }

    /** 맞은 뒤 (최종 피해): 가시 피부 반사 */
    public static void reflect(LivingEntity t, DamageSource src, float amount) {
        if (!(t instanceof ServerPlayerEntity p) || amount <= 0 || src.isOf(DamageTypes.THORNS)) return;
        double k = get(p, Key.THORNS);
        if (k <= 0 || !(src.getAttacker() instanceof LivingEntity a) || src.getSource() != a || a == p) return;
        a.damage(p.getDamageSources().thorns(p), (float) (amount * k));
    }

    /** 피해를 준 뒤 (Combat.hit): 흡혈 */
    public static void afterHit(LivingEntity atk, LivingEntity t, float dmg) {
        if (!(atk instanceof ServerPlayerEntity p)) return;
        Relic.afterHit(p, t);
        double ls = get(p, Key.LIFESTEAL);
        if (ls > 0) p.heal((float) (dmg * ls));
    }

    /** 패링 성공 (Combat.parry) */
    public static void onParry(LivingEntity who) {
        Relic.onParry(who);
        if (!(who instanceof ServerPlayerEntity p)) return;
        double st = get(p, Key.PARRY_STAMINA), hp = get(p, Key.PARRY_HEAL);
        if (st > 0) bbc.job.Stamina.give(p, st);
        if (hp > 0) p.heal((float) hp);
    }

    /** 받는 회복 배율 (LivingEntity.heal) */
    public static float healMul(LivingEntity le) { return (float) (1 + get(le, Key.HEAL_MUL)); }

    // ═════════ 최대 체력 · 이동 · 넉백 저항 (속성 수정자) ═════════
    private static final Identifier HP_ID = Identifier.of("bbc", "bonus_hp"), HP_PCT_ID = Identifier.of("bbc", "bonus_hp_pct"),
            SPEED_ID = Identifier.of("bbc", "bonus_speed"), KB_ID = Identifier.of("bbc", "bonus_kb");

    static void applyAttributes(ServerPlayerEntity p) {
        double speed = get(p, Key.SPEED) + (p.getWorld().isNight() ? get(p, Key.NIGHT_SPEED) : 0);
        set(p, EntityAttributes.GENERIC_MAX_HEALTH, HP_ID, get(p, Key.HP), EntityAttributeModifier.Operation.ADD_VALUE);
        set(p, EntityAttributes.GENERIC_MAX_HEALTH, HP_PCT_ID, get(p, Key.HP_PCT), EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(p, EntityAttributes.GENERIC_MOVEMENT_SPEED, SPEED_ID, speed, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(p, EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, KB_ID, get(p, Key.KB_RES), EntityAttributeModifier.Operation.ADD_VALUE);
        set(p, EntityAttributes.GENERIC_ARMOR, id("armor"), get(p, Key.ARMOR), EntityAttributeModifier.Operation.ADD_VALUE);
        set(p, EntityAttributes.GENERIC_LUCK, id("luck"), get(p, Key.LUCK), EntityAttributeModifier.Operation.ADD_VALUE);
        set(p, EntityAttributes.GENERIC_JUMP_STRENGTH, id("jump"), get(p, Key.JUMP), EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(p, EntityAttributes.PLAYER_BLOCK_BREAK_SPEED, id("mine"), get(p, Key.MINE), EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(p, EntityAttributes.PLAYER_BLOCK_INTERACTION_RANGE, id("reach"), get(p, Key.REACH), EntityAttributeModifier.Operation.ADD_VALUE);
        set(p, EntityAttributes.GENERIC_STEP_HEIGHT, id("step"), get(p, Key.STEP), EntityAttributeModifier.Operation.ADD_VALUE);
        set(p, EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, id("safe_fall"), get(p, Key.SAFE_FALL), EntityAttributeModifier.Operation.ADD_VALUE);
        set(p, EntityAttributes.GENERIC_OXYGEN_BONUS, id("oxygen"), get(p, Key.OXYGEN), EntityAttributeModifier.Operation.ADD_VALUE);
        set(p, EntityAttributes.GENERIC_WATER_MOVEMENT_EFFICIENCY, id("water"), Math.min(1, get(p, Key.WATER)), EntityAttributeModifier.Operation.ADD_VALUE);
        set(p, EntityAttributes.PLAYER_SNEAKING_SPEED, id("sneak"), get(p, Key.SNEAK), EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(p, EntityAttributes.GENERIC_BURNING_TIME, id("burn"), -Math.min(0.9, get(p, Key.BURN_TIME)), EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    private static final Map<String, Identifier> IDS = new HashMap<>();
    private static Identifier id(String k) { return IDS.computeIfAbsent(k, x -> Identifier.of("bbc", "bonus_" + x)); }

    private static void set(ServerPlayerEntity p, RegistryEntry<EntityAttribute> attr, Identifier id, double v, EntityAttributeModifier.Operation op) {
        EntityAttributeInstance inst = p.getAttributeInstance(attr);
        if (inst == null) return;
        EntityAttributeModifier cur = inst.getModifier(id);
        if (cur != null && Math.abs(cur.value() - v) < 1e-6) return;
        inst.removeModifier(id);
        if (Math.abs(v) > 1e-6) inst.addTemporaryModifier(new EntityAttributeModifier(id, v, op));
    }

    public static void clear(UUID id) { CACHE.remove(id); TIMED.remove(id); }
}
