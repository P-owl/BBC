package bbc.item;

import bbc.core.PlayerData;
import bbc.item.Bonus.Key;
import bbc.job.Jobs;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/**
 * 공용 임플란트 (직업 무관). 부위 다섯 곳(팔 · 다리 · 눈 · 심장 · 척추)에 하나씩, 부엉이 공방(시술대)에서 시술 · 제거.
 * 저장: PlayerData "im.arm" 등 = 아이디. 액티브가 있는 임플란트는 H 키 (직업 임플란트가 먼저).
 */
public enum Implant {
    MUSCLE_FIBER("muscle_fiber", "강화 근섬유", Part.ARM, 0, "맨손 평타 피해 +10%", null, 0),
    MONO_BLADE("mono_blade", "단분자 칼날", Part.ARM, 1, "—", "4초 동안 평타 피해 +40%", 25),
    PISTON_ARM("piston_arm", "피스톤 완드", Part.ARM, 1, "—", "앞으로 가드를 깨는 일격 (넉백)", 15),
    ACHILLES("achilles", "아킬레스 스프링", Part.LEG, 0, "이동 속도 +6%", null, 0),
    SHOCK_ABSORBER("shock_absorber", "충격 흡수 관절", Part.LEG, 0, "낙하 피해 −70%", null, 0),
    DASH_SPRING("dash_spring", "도약 코일", Part.LEG, 1, "대시 재사용 −25%", null, 0),
    WEAK_SCANNER("weak_scanner", "약점 스캐너", Part.EYE, 0, "경직 중인 적에게 피해 +6%", null, 0),
    THERMAL_EYE("thermal_eye", "열화상 렌즈", Part.EYE, 1, "—", "20칸 안 생명체를 8초 동안 빛나게 함", 30),
    REFLEX_NERVE("reflex_nerve", "반사 신경 칩", Part.EYE, 1, "패링 판정 +2틱", null, 0),
    SUB_HEART("sub_heart", "보조 심장", Part.HEART, 0, "최대 체력 +4", null, 0),
    ADRENALINE("adrenaline", "아드레날린 펌프", Part.HEART, 1, "체력 30% 이하가 되면 5초 신속 II · 저항 I (60초마다)", null, 0),
    COOLER("cooler", "냉각 순환기", Part.HEART, 0, "화염 피해 −40%", null, 0),
    REFLEX_WEB("reflex_web", "반사 신경망", Part.SPINE, 1, "회피기 재사용 −20%", null, 0),
    STEEL_SPINE("steel_spine", "강철 척추", Part.SPINE, 0, "넉백 저항 +30% · 가드 게이지 +20%", null, 0),
    OVERCLOCK("overclock", "오버클럭 코어", Part.SPINE, 2, "—", "6초 동안 피해 +15% · 속도 +15%, 끝나면 2초 둔화", 40);

    public enum Part {
        ARM("팔"), LEG("다리"), EYE("눈"), HEART("심장"), SPINE("척추");
        public final String name;
        Part(String name) { this.name = name; }
        String key() { return "im." + name().toLowerCase(); }
    }

    public final String id, name, passive, active;
    public final Part part;
    public final int rarity, cooldown;
    Implant(String id, String name, Part part, int rarity, String passive, String active, int cooldown) {
        this.id = id; this.name = name; this.part = part; this.rarity = rarity; this.passive = passive; this.active = active; this.cooldown = cooldown;
    }
    public Formatting color() { return rarity == 2 ? Formatting.GOLD : rarity == 1 ? Formatting.AQUA : Formatting.WHITE; }
    public String rarityName() { return rarity == 2 ? "전설" : rarity == 1 ? "희귀" : "일반"; }
    public static Implant byId(String id) { for (Implant m : values()) if (m.id.equals(id)) return m; return null; }

    public static Implant installed(PlayerData.Entry e, Part part) { return byId(e.str(part.key())); }
    public static void install(ServerPlayerEntity p, Implant m) { Jobs.entry(p).str(m.part.key(), m.id); Jobs.dirty(p); Bonus.dirty(p); }
    public static void remove(ServerPlayerEntity p, Part part) { Jobs.entry(p).str(part.key(), ""); Jobs.dirty(p); Bonus.dirty(p); }
    public static boolean has(ServerPlayerEntity p, Implant m) { return installed(Jobs.entry(p), m.part) == m; }

    void addTo(EnumMap<Key, Double> m) {
        switch (this) {
            case MUSCLE_FIBER -> m.merge(Key.FIST_DMG, 0.10, Double::sum);
            case ACHILLES -> m.merge(Key.SPEED, 0.06, Double::sum);
            case SHOCK_ABSORBER -> m.merge(Key.FALL_TAKEN, 0.70, Double::sum);
            case DASH_SPRING -> m.merge(Key.DASH_CD, 0.25, Double::sum);
            case WEAK_SCANNER -> m.merge(Key.STUN_DMG, 0.06, Double::sum);
            case REFLEX_NERVE -> m.merge(Key.PARRY_TICKS, 2.0, Double::sum);
            case SUB_HEART -> m.merge(Key.HP, 4.0, Double::sum);
            case COOLER -> m.merge(Key.FIRE_TAKEN, 0.40, Double::sum);
            case REFLEX_WEB -> m.merge(Key.EVADE_CD, 0.20, Double::sum);
            case STEEL_SPINE -> { m.merge(Key.KB_RES, 0.30, Double::sum); m.merge(Key.GUARD_GAUGE, 0.20, Double::sum); }
            default -> { }
        }
    }

    // ═════════ H 키 ═════════
    private static final Map<String, Long> CD = new HashMap<>();

    /** 직업 임플란트가 없을 때 CombatMode 가 부름. 썼으면 true */
    public static boolean activate(ServerPlayerEntity p) {
        PlayerData.Entry e = Jobs.entry(p);
        for (Part part : Part.values()) {
            Implant m = installed(e, part);
            if (m == null || m.active == null) continue;
            String key = p.getUuid() + ":" + m.id;
            long now = Bonus.now(), until = CD.getOrDefault(key, 0L);
            if (now < until) { bbc.job.JobSkills.bar(p, m.name + " — " + (until - now + 19) / 20 + "초", Formatting.GRAY); return true; }
            CD.put(key, now + m.cooldown * 20L);
            m.use(p);
            bbc.job.JobSkills.bar(p, "⚙ " + m.name + " — " + m.active, m.color());
            return true;
        }
        return false;
    }

    private static final bbc.combat.Hit PISTON = new bbc.combat.Hit(6f, bbc.combat.Hit.Kind.HIT, 24, 1.8, 0.35, 40, true, false);

    void use(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        switch (this) {
            case MONO_BLADE -> {
                Bonus.buff(p, Key.M1_DMG, 0.40, 80);
                bbc.combat.WorldFx.glint(w, p.getPos().add(0, 1.1, 0), 0.9, 0xBFEFFF);
                w.playSound(null, p.getBlockPos(), SoundEvents.ITEM_TRIDENT_RETURN, SoundCategory.PLAYERS, 0.9f, 1.8f);
            }
            case PISTON_ARM -> {
                Vec3d fw = bbc.combat.Combat.horizontal(p.getRotationVec(1f));
                Vec3d c = p.getPos().add(0, 1, 0).add(fw.multiply(1.6));
                LivingEntity best = null; double bd = 9;
                for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, new Box(c, c).expand(1.6), x -> x != p && x.isAlive())) {
                    double d = t.squaredDistanceTo(c);
                    if (d < bd && bbc.job.alchemy.Targets.canHit(p, t)) { bd = d; best = t; }
                }
                if (best != null) bbc.combat.Combat.hit(p, best, PISTON);
                bbc.combat.WorldFx.burst(w, c, fw, 1.2, 0xD9D9D9, 0xFFB050);
                bbc.combat.Motion.play(p, "al_punch");
                w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.PLAYERS, 1.2f, 0.8f);
                w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.PLAYERS, 0.4f, 1.6f);
            }
            case THERMAL_EYE -> {
                for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, new Box(p.getBlockPos()).expand(20), x -> x != p && x.isAlive()))
                    t.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 160, 0, false, false));
                w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 0.7f, 1.8f);
            }
            case OVERCLOCK -> {
                Bonus.buff(p, Key.DMG, 0.15, 120);
                Bonus.buff(p, Key.SPEED, 0.15, 120);
                Bonus.dirty(p);
                bbc.combat.WorldFx.sparks(w, p.getPos().add(0, 1, 0), 0.7, 10, 8, 0xFF6A3A);
                w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 0.8f, 2f);
                java.util.UUID id = p.getUuid();
                bbc.core.Tasks.later(120, () -> {
                    ServerPlayerEntity q = p.getServer().getPlayerManager().getPlayer(id);
                    if (q == null) return;
                    Bonus.dirty(q);
                    q.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 40, 1, false, true));
                });
            }
            default -> { }
        }
    }

    // ═════════ 조건부 (아드레날린) ═════════
    private static final Map<java.util.UUID, Long> ADRENALINE_AT = new HashMap<>();
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Implant::tick);
    }
    private static void tick(MinecraftServer s) {
        if (Bonus.now() % 5 != 0) return;
        for (ServerPlayerEntity p : s.getPlayerManager().getPlayerList()) {
            if (!p.isAlive() || p.getHealth() > p.getMaxHealth() * 0.3f || !has(p, ADRENALINE)) continue;
            long last = ADRENALINE_AT.getOrDefault(p.getUuid(), -99999L);
            if (Bonus.now() - last < 1200) continue;
            ADRENALINE_AT.put(p.getUuid(), Bonus.now());
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 100, 1, false, true));
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 100, 0, false, true));
            p.getServerWorld().playSound(null, p.getBlockPos(), SoundEvents.ENTITY_WARDEN_HEARTBEAT, SoundCategory.PLAYERS, 1.2f, 1.3f);
            bbc.job.JobSkills.bar(p, "⚙ 아드레날린 펌프 작동", Formatting.RED);
        }
    }
}
