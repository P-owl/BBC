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
    //   아이디 · 이름 · 부위 · 등급 · 계열 · 그림자 · 패시브 문구 · 액티브 문구 · 재사용 · 대가 문구 · (보너스 키, 값)…
    MUSCLE_FIBER("muscle_fiber", "강화 근섬유", Part.ARM, 0, "도시", false, "맨손 평타 피해 +10%", null, 0, null, Key.FIST_DMG, 0.10),
    MONO_BLADE("mono_blade", "단분자 칼날", Part.ARM, 1, "도시", false, "—", "4초 동안 평타 피해 +40%", 25, null),
    PISTON_ARM("piston_arm", "피스톤 팔", Part.ARM, 1, "기계", false, "—", "앞으로 가드를 깨는 일격 (넉백)", 15, null),
    HIDDEN_BLADE("hidden_blade", "암기 의수", Part.ARM, 1, "기계", false, "—", "손목 칼날로 3칸 돌진하며 찌르기", 12, "최대 체력 −2", Key.HP, -2.0),
    MECH_ARM("mech_arm", "기계 의수", Part.ARM, 0, "기계", false, "맨손 평타 +15% · 가드 게이지 +15%", null, 0, "스태미나 회복 −10%", Key.FIST_DMG, 0.15, Key.GUARD_GAUGE, 0.15, Key.STAMINA_REGEN, -0.10),
    ULTIMATE_NAIL("ultimate_nail", "궁극의 손톱", Part.ARM, 1, "생체", false, "맨손 평타 +18% · 경직 중인 적 +8%", null, 0, "가드 게이지 −15%", Key.FIST_DMG, 0.18, Key.STUN_DMG, 0.08, Key.GUARD_GAUGE, -0.15),
    ACHILLES("achilles", "아킬레스 스프링", Part.LEG, 0, "기계", false, "이동 속도 +6%", null, 0, null, Key.SPEED, 0.06),
    SHOCK_ABSORBER("shock_absorber", "충격 흡수 관절", Part.LEG, 0, "기계", false, "낙하 피해 −70%", null, 0, null, Key.FALL_TAKEN, 0.70),
    DASH_SPRING("dash_spring", "도약 코일", Part.LEG, 1, "기계", false, "대시 재사용 −25%", null, 0, null, Key.DASH_CD, 0.25),
    CHIMERA("chimera", "키메라 융합", Part.LEG, 2, "생체", false, "이동 속도 +10% · 점프 +25% · 낙하 피해 −50%", null, 0, "스탯 경험치 −15%", Key.SPEED, 0.10, Key.JUMP, 0.25, Key.FALL_TAKEN, 0.50, Key.STAT_EXP, -0.15),
    WEAK_SCANNER("weak_scanner", "약점 스캐너", Part.EYE, 0, "도시", false, "경직 중인 적에게 피해 +6%", null, 0, null, Key.STUN_DMG, 0.06),
    THERMAL_EYE("thermal_eye", "열화상 렌즈", Part.EYE, 1, "도시", false, "—", "20칸 안 생명체를 8초 동안 빛나게 함", 30, null),
    REFLEX_NERVE("reflex_nerve", "반사 신경 칩", Part.EYE, 1, "도시", false, "패링 판정 +2틱", null, 0, null, Key.PARRY_TICKS, 2.0),
    NEURO_ACCEL("neuro_accel", "신경 가속기", Part.EYE, 1, "도시", false, "패링 판정 +2틱 · 회피기 재사용 −10%", null, 0, "최대 스태미나 −15", Key.PARRY_TICKS, 2.0, Key.EVADE_CD, 0.10, Key.STAMINA_MAX, -15.0),
    GRAFT_EYE("graft_eye", "이식 마안", Part.EYE, 2, "마술", false, "—", "바라보는 적을 2.5초 동안 묶음 (16칸)", 30, "최대 스태미나 −20", Key.STAMINA_MAX, -20.0),
    SUB_HEART("sub_heart", "보조 심장", Part.HEART, 0, "도시", false, "최대 체력 +4", null, 0, null, Key.HP, 4.0),
    ADRENALINE("adrenaline", "아드레날린 펌프", Part.HEART, 1, "도시", false, "체력 30% 이하가 되면 5초 신속 II · 저항 I (60초마다)", null, 0, null),
    COOLER("cooler", "냉각 순환기", Part.HEART, 0, "기계", false, "화염 피해 −40%", null, 0, null, Key.FIRE_TAKEN, 0.40),
    HEART_PUMP("heart_pump", "심장 펌프", Part.HEART, 0, "도시", false, "스태미나 회복 +25%", null, 0, "최대 체력 −2", Key.STAMINA_REGEN, 0.25, Key.HP, -2.0),
    GHOUL_SERUM("ghoul_serum", "구울 혈청", Part.HEART, 1, "생체", false, "준 피해의 5% 회복 · 밤에 피해 +10%", null, 0, "받는 회복 −20% · 성인의 뼈와 상극", Key.LIFESTEAL, 0.05, Key.NIGHT_DMG, 0.10, Key.HEAL_MUL, -0.20),
    HOMUNCULUS_CORE("homunculus_core", "호문쿨루스 핵", Part.HEART, 2, "생체", true, "초당 체력 0.3 회복 · 받는 피해 −5%", null, 0, "최대 체력 −15%", Key.REGEN, 0.30, Key.TAKEN, 0.05, Key.HP_PCT, -0.15),
    REFLEX_WEB("reflex_web", "반사 신경망", Part.SPINE, 1, "도시", false, "회피기 재사용 −20%", null, 0, null, Key.EVADE_CD, 0.20),
    STEEL_SPINE("steel_spine", "강철 척추", Part.SPINE, 0, "기계", false, "넉백 저항 +30% · 가드 게이지 +20%", null, 0, null, Key.KB_RES, 0.30, Key.GUARD_GAUGE, 0.20),
    OVERCLOCK("overclock", "오버클럭 코어", Part.SPINE, 2, "기계", false, "—", "6초 동안 피해 +15% · 속도 +15%, 끝나면 2초 둔화", 40, null),
    CARBON_SKIN("carbon_skin", "탄소 경화 피부", Part.SPINE, 1, "생체", false, "방어 +4 · 받는 피해 −5%", null, 0, "이동 속도 −5%", Key.ARMOR, 4.0, Key.TAKEN, 0.05, Key.SPEED, -0.05),
    SAINT_BONE("saint_bone", "성인의 뼈", Part.SPINE, 1, "생체", false, "언데드 · 뱀파이어에게 +20% · 받는 피해 −5%", null, 0, "밤 이동 −5% · 구울 혈청과 상극", Key.UNDEAD_DMG, 0.20, Key.TAKEN, 0.05, Key.NIGHT_SPEED, -0.05),
    ARTIFICIAL_CIRCUIT("artificial_circuit", "인공 마술회로", Part.SPINE, 1, "마술", false, "기술 피해 +10% · 기술 재사용 −6%", null, 0, "최대 체력 −2", Key.SKILL_DMG, 0.10, Key.SKILL_CD, 0.06, Key.HP, -2.0),
    CREST_WORM("crest_worm", "각인충", Part.SPINE, 2, "마술", true, "기술 재사용 −15% · 각성 게이지 +15%", null, 0, "최대 체력 −4", Key.SKILL_CD, 0.15, Key.AWAKEN_GAIN, 0.15, Key.HP, -4.0),
    FULL_CONVERSION("full_conversion", "전신 개조", Part.SPINE, 2, "기계", true, "받는 피해 −12% · 이동 +8% · 넉백 저항 +40%", null, 0, "받는 회복 −30%", Key.TAKEN, 0.12, Key.SPEED, 0.08, Key.KB_RES, 0.40, Key.HEAL_MUL, -0.30);

    public enum Part {
        ARM("팔"), LEG("다리"), EYE("눈"), HEART("심장"), SPINE("몸통");
        public final String name;
        Part(String name) { this.name = name; }
        String key() { return "im." + name().toLowerCase(); }
    }

    public final String id, name, passive, active, family, cost;
    public final Part part;
    public final int rarity, cooldown;
    /** 그림자 임플란트: 한 사람당 하나 */
    public final boolean shadow;
    private final Object[] bonus;
    Implant(String id, String name, Part part, int rarity, String family, boolean shadow, String passive, String active, int cooldown, String cost, Object... bonus) {
        this.id = id; this.name = name; this.part = part; this.rarity = rarity; this.family = family; this.shadow = shadow;
        this.passive = passive; this.active = active; this.cooldown = cooldown; this.cost = cost; this.bonus = bonus;
    }
    public Formatting color() { return shadow ? Formatting.DARK_PURPLE : rarity == 2 ? Formatting.GOLD : rarity == 1 ? Formatting.AQUA : Formatting.WHITE; }
    public String rarityName() { return shadow ? "그림자" : rarity == 2 ? "전설" : rarity == 1 ? "희귀" : "일반"; }
    public static Implant byId(String id) { for (Implant m : values()) if (m.id.equals(id)) return m; return null; }

    /** 시술할 수 없으면 이유 (그림자 하나 · 상극) */
    public static String blocked(ServerPlayerEntity p, Implant m) {
        PlayerData.Entry e = Jobs.entry(p);
        for (Part part : Part.values()) {
            Implant cur = installed(e, part);
            if (cur == null || part == m.part) continue;
            if (m.shadow && cur.shadow) return "그림자 임플란트는 한 사람당 하나뿐입니다 (" + cur.name + ")";
            if ((m == GHOUL_SERUM && cur == SAINT_BONE) || (m == SAINT_BONE && cur == GHOUL_SERUM)) return "상극: " + cur.name + " 와 함께 쓸 수 없습니다";
        }
        return null;
    }

    public static Implant installed(PlayerData.Entry e, Part part) { return byId(e.str(part.key())); }
    public static void install(ServerPlayerEntity p, Implant m) { Jobs.entry(p).str(m.part.key(), m.id); Jobs.dirty(p); Bonus.dirty(p); }
    public static void remove(ServerPlayerEntity p, Part part) { Jobs.entry(p).str(part.key(), ""); Jobs.dirty(p); Bonus.dirty(p); }
    public static boolean has(ServerPlayerEntity p, Implant m) { return installed(Jobs.entry(p), m.part) == m; }

    void addTo(EnumMap<Key, Double> m) {
        for (int i = 0; i + 1 < bonus.length; i += 2) m.merge((Key) bonus[i], ((Number) bonus[i + 1]).doubleValue(), Double::sum);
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

    private static final bbc.combat.Hit STAB = new bbc.combat.Hit(5f, bbc.combat.Hit.Kind.HIT, 18, 0.6, 0.1, 12, false, false);
    private static final bbc.combat.Hit BIND = new bbc.combat.Hit(0.5f, bbc.combat.Hit.Kind.HIT, 50, 0, 0, 0, false, false).noParry();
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
            case HIDDEN_BLADE -> {
                Vec3d fw = bbc.combat.Combat.horizontal(p.getRotationVec(1f));
                p.setVelocity(fw.multiply(1.3).add(0, 0.1, 0)); p.velocityModified = true;
                bbc.combat.Motion.play(p, "dash_f");
                java.util.UUID id = p.getUuid();
                bbc.core.Tasks.later(4, () -> {
                    ServerPlayerEntity q = p.getServer().getPlayerManager().getPlayer(id);
                    if (q == null) return;
                    Vec3d c = q.getPos().add(0, 1, 0).add(fw.multiply(1.2));
                    LivingEntity best = null; double bd = 6;
                    for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, new Box(c, c).expand(1.6), x -> x != q && x.isAlive())) {
                        double d = t.squaredDistanceTo(c);
                        if (d < bd && bbc.job.alchemy.Targets.canHit(q, t)) { bd = d; best = t; }
                    }
                    if (best != null) bbc.combat.Combat.hit(q, best, STAB);
                    bbc.combat.WorldFx.slash(w, c, fw, 1.2, 0, false, 0xDDE6EE);
                });
                w.playSound(null, p.getBlockPos(), SoundEvents.ITEM_ARMOR_EQUIP_CHAIN.value(), SoundCategory.PLAYERS, 1f, 1.8f);
            }
            case GRAFT_EYE -> {
                Vec3d o = p.getEyePos(), d = p.getRotationVec(1f);
                LivingEntity best = null; double bt = 17;
                for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, new Box(o, o.add(d.multiply(16))).expand(1.2), x -> x != p && x.isAlive())) {
                    Vec3d c = t.getPos().add(0, t.getHeight() / 2, 0), rel = c.subtract(o);
                    double tt = rel.dotProduct(d);
                    if (tt < 0 || tt > 16 || c.distanceTo(o.add(d.multiply(tt))) > 1.2 || !bbc.job.alchemy.Targets.canHit(p, t)) continue;
                    if (tt < bt) { bt = tt; best = t; }
                }
                if (best != null) {
                    bbc.combat.Combat.hit(p, best, BIND);
                    best.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 50, 6, false, true));
                    bbc.combat.WorldFx.ring(w, best.getPos().add(0, 1, 0), new Vec3d(0, 1, 0), 0.5, 0.9, 0.08, 50, 0x8A5AE0);
                }
                w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_ILLUSIONER_CAST_SPELL, SoundCategory.PLAYERS, 1f, 1.4f);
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
