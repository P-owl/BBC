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
        GUARD_GAUGE("가드 게이지", true), KILL_HEAL("처치 시 체력 회복", false);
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
        for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList()) { recompute(p); applyAttributes(p); }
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
        m *= Relic.parryEmpower(p, m1);
        return (float) Math.max(0.1, m);
    }

    /** 받는 피해 배율 (LivingEntity.modifyAppliedDamage 끝에서) */
    public static float taken(LivingEntity t, DamageSource src) {
        if (!(t instanceof ServerPlayerEntity p)) return 1f;
        double m = 1 - get(p, Key.TAKEN);
        if (src.isIn(DamageTypeTags.IS_FIRE)) m -= get(p, Key.FIRE_TAKEN);
        if (src.isOf(DamageTypes.FALL)) m -= get(p, Key.FALL_TAKEN);
        return (float) Math.max(0.05, m);
    }

    public static double cdMul(LivingEntity le, Key k) { return Math.max(0.3, 1 - get(le, k)); }

    // ═════════ 최대 체력 · 이동 · 넉백 저항 (속성 수정자) ═════════
    private static final Identifier HP_ID = Identifier.of("bbc", "bonus_hp"), HP_PCT_ID = Identifier.of("bbc", "bonus_hp_pct"),
            SPEED_ID = Identifier.of("bbc", "bonus_speed"), KB_ID = Identifier.of("bbc", "bonus_kb");

    static void applyAttributes(ServerPlayerEntity p) {
        double speed = get(p, Key.SPEED) + (p.getWorld().isNight() ? get(p, Key.NIGHT_SPEED) : 0);
        set(p, EntityAttributes.GENERIC_MAX_HEALTH, HP_ID, get(p, Key.HP), EntityAttributeModifier.Operation.ADD_VALUE);
        set(p, EntityAttributes.GENERIC_MAX_HEALTH, HP_PCT_ID, get(p, Key.HP_PCT), EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(p, EntityAttributes.GENERIC_MOVEMENT_SPEED, SPEED_ID, speed, EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(p, EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, KB_ID, get(p, Key.KB_RES), EntityAttributeModifier.Operation.ADD_VALUE);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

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
