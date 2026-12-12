package bbc.item;

import bbc.core.PlayerData;
import bbc.item.Bonus.Key;
import bbc.job.Jobs;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 유물: 칸 3개에 장착 (PlayerData r.slot0~2 = 아이디, r.lv0~2 = 강화). 장착하면 패시브, 액티브가 있는 유물은 T 키 (앞 칸부터 첫 번째 것).
 * 강화 +0~+5 (공방, 유물 파편): 패시브 수치 +15%/단계, 액티브 재사용 −5%/단계.
 */
public enum Relic {
    // ── 공통 (계열 없음) ──
    POCKET_WATCH("pocket_watch", "부서진 회중시계", 1, "회피기 재사용 −15%", null, 0),
    RED_THREAD("red_thread", "붉은 실타래", 0, "콤보 10타 이상일 때 주는 피해 +6%", null, 0),
    SILVER_CROSS("silver_cross", "은 십자가", 0, "언데드 · 뱀파이어에게 주는 피해 +15%", null, 0),
    WITCH_LAMP("witch_lamp", "마녀의 등불", 1, "밤에 이동 속도 +8%", "16칸 안 적을 8초 동안 빛나게 함", 40),
    ALCHEMY_RING("alchemy_ring", "연성 반지", 1, "직업 기술 재사용 −8%", null, 0),
    FANG_NECKLACE("fang_necklace", "맹수의 이빨 목걸이", 0, "적을 쓰러뜨리면 3초 신속", null, 0),
    OLD_TELEGRAM("old_telegram", "낡은 전보", 0, "각성 게이지 획득 +10%", null, 0),
    GRAIL_SHARD("grail_shard", "성배 조각", 2, "최대 체력 +10%", "체력 30% 즉시 회복", 90),
    SWORDSMAN_BAND("swordsman_band", "무명 검사의 머리끈", 1, "패링에 성공하면 4초 동안 평타 피해 +30%", null, 0),
    OWL_FEATHER("owl_feather", "부엉이 깃털", 0, "낙하 피해 −50% · 공중 공격 피해 +8%", null, 0),
    BLACK_SUN("black_sun", "검은 태양 부적", 2, "체력 30% 이하일 때 주는 피해 +20%", "5초 동안 받는 피해 −50%", 60),
    CIRCUIT_CRYSTAL("circuit_crystal", "마력 회로 결정", 1, "스태미나 회복 +15%", "스태미나를 가득 채움", 45),
    WIND_HORN("wind_horn", "바람의 뿔 파편", 2, "대시 재사용 −20% · 이동 속도 +5%", "앞으로 바람 칼날 세 갈래 (보스 '바람의 전사')", 20),
    // ── 연금술 계열 ──
    IGNITE_GLOVE("ignite_glove", "발화 장갑", 1, Family.ALCHEMY, "때린 적에게 2초 불을 붙임", "앞 6칸 불꽃 폭발", 25),
    STATE_WATCH("state_watch", "국가연금술사 은시계", 2, Family.ALCHEMY, "기술 피해 +8% · 기술 재사용 −6%", "10초 동안 기술 피해 +20%", 60),
    // ── 파문 · 기둥의 민족 계열 ──
    RIPPLE_MUFFLER("ripple_muffler", "파문 전도 머플러", 1, Family.PILLAR, "언데드에게 +15% · 스태미나 회복 +10%", null, 0),
    BREATH_MASK("breath_mask", "호흡 수련 마스크", 0, Family.PILLAR, "최대 스태미나 +25 · 물속 숨 +2", null, 0),
    WHIRL_WIRE("whirl_wire", "회오리 와이어", 1, Family.PILLAR, "공중 공격 피해 +8%", "앞 8칸 적 하나를 끌어당김", 15),
    // ── 성당교회 계열 ──
    BLACK_KEYS("black_keys", "흑건 다발", 1, Family.CHURCH, "언데드에게 +10%", "검 세 자루를 던짐 (10칸)", 12),
    RED_SHROUD("red_shroud", "붉은 성의 조각", 2, Family.CHURCH, "받는 피해 −4%", "6칸 안 적을 3초 동안 묶음", 35),
    BAPTISM_ROSARY("baptism_rosary", "세례 묵주", 1, Family.CHURCH, "받는 회복 +15% · 언데드에게 +8%", "8칸 안 언데드에 큰 피해 · 아군 체력 4 회복", 50),
    MUD("mud", "진흙", 2, Family.CHURCH, "맨손 평타 피해 +15% · 체력 30% 이하일 때 주는 피해 +15% · 체술 대행자는 각성이 '주먹뿐'으로 (상대 하나와 마주 서서 모든 걸 내려놓고 주먹으로만)", "발밑에서 검은 진흙이 넘쳐 6칸 안 적을 붙잡음 — 2.5초 묶고 피해, 그동안 나는 받는 피해 −20%", 40),
    // ── 마술협회 · 사도 계열 ──
    MANA_GEM("mana_gem", "마력 보석", 1, Family.MAGE, "기술 피해 +6%", "보석을 터뜨려 앞 부채꼴 큰 피해", 30),
    MERCURY_VEIL("mercury_veil", "수은 예장", 2, Family.MAGE, "가드 게이지 +15%", "4초 동안 받는 피해 −40%", 45),
    DRAGON_GLOVE("dragon_glove", "화룡 장갑", 1, Family.MAGE, "맨손 평타 +12% · 화염 피해 −30%", "불붙은 주먹 일격", 18),
    TRUE_BLOOD("true_blood", "진조의 피", 2, Family.MAGE, "준 피해의 5% 회복 · 밤에 피해 +10%", null, 0),
    // ── 도시 계열 ──
    UV_LAMP("uv_lamp", "자외선 조사기", 1, Family.CITY, "언데드에게 +5%", "앞 8칸에 자외선 — 언데드 · 흡혈 계열에 큰 피해 + 실명", 30),
    CIRCUIT_BREAKER("circuit_breaker", "회로 파괴탄", 1, Family.CITY, "—", "맞힌 대상의 기술을 5초 봉인", 40),
    BALL_CROSSBOW("ball_crossbow", "쇠구슬 쇠뇌", 0, Family.CITY, "투사체 피해 −8%", "쇠구슬 세 발 (12칸)", 10),
    MOLOTOV("molotov", "화염병", 0, Family.CITY, "—", "던진 자리 3칸에 불 (5초)", 20),
    // ── 아이돌 계열 (코토네 루트를 정하는 전용 유물: 장착한 것이 루트) ──
    HAPPY_SOURCE("happy_source", "해피의 원천", 2, Family.IDOL, "코토네 루트 '해피 원천' — 호조 · 절호조 덱, 벚꽃 화보. 고유 카드를 쓰면 고정 원기 +5 · 호조 3턴", null, 0),
    PIG_DREAM("pig_dream", "돼지꿈 저금통", 2, Family.IDOL, "코토네 루트 '저금통' — 호인상 덱, 알바 옷. 호인상 6 이상에서 카드를 쓰면 호인상 +3 · 한 장 더 (무대에 한 번)", null, 0),
    AFTER_RAIN("after_rain", "비 갠 뒤의 무지개", 2, Family.IDOL, "코토네 루트 '비 갠 뒤 무지개' — 온존 · 강기 · 전력 덱, 초등 교복. 온존 2단계에서 멘탈 카드를 쓰면 열의 +4 (체력 1, 네 번)", null, 0);

    /** 계열: 같은 계열 직업 · 종족이 쓰면 효과 ×1.3 */
    public enum Family {
        NONE(""), ALCHEMY("연금술"), PILLAR("파문 · 기둥의 민족"), CHURCH("성당교회"), MAGE("마술협회 · 사도"), CITY("도시"), IDOL("아이돌");
        public final String name;
        Family(String n) { name = n; }
        public boolean affine(PlayerData.Entry e) {
            bbc.grow.Race r = bbc.grow.Growth.race(e);
            return switch (this) {
                case ALCHEMY -> "alchemist".equals(e.job) || r == bbc.grow.Race.HOMUNCULUS;
                case PILLAR -> "vampire".equals(e.job) || r == bbc.grow.Race.HAMON;
                case CHURCH -> "priest".equals(e.job) || r == bbc.grow.Race.STIGMATA;
                case MAGE -> "mage".equals(e.job) || "apostle".equals(e.job) || r == bbc.grow.Race.MAGE_BLOOD;
                case CITY -> "trainee".equals(e.job) || r == bbc.grow.Race.HUMAN;
                case IDOL -> "kotone".equals(e.job);
                default -> false;
            };
        }
        public String who() {
            return switch (this) {
                case ALCHEMY -> "연금술사 · 호문쿨루스"; case PILLAR -> "뱀파이어 · 파문 계승자"; case CHURCH -> "신부 · 성흔자";
                case MAGE -> "마술사 · 사도 · 마술 가계의 피"; case CITY -> "수련생 · 인간"; case IDOL -> "코토네"; default -> "";
            };
        }
    }

    public static final int SLOTS = 3, MAX_LEVEL = 5;
    public final String id, name, passive, active;
    /** 0 일반 · 1 희귀 · 2 전설 */
    public final int rarity, cooldown;
    public final Family family;
    Relic(String id, String name, int rarity, String passive, String active, int cooldown) { this(id, name, rarity, Family.NONE, passive, active, cooldown); }
    Relic(String id, String name, int rarity, Family family, String passive, String active, int cooldown) {
        this.id = id; this.name = name; this.rarity = rarity; this.family = family; this.passive = passive; this.active = active; this.cooldown = cooldown;
    }
    /** 강화 단계 + 계열 궁합 배율 */
    public double mul(PlayerData.Entry e, int lv) { return (1 + 0.15 * lv) * (family.affine(e) ? 1.3 : 1.0); }
    public Formatting color() { return rarity == 2 ? Formatting.GOLD : rarity == 1 ? Formatting.AQUA : Formatting.WHITE; }
    public String rarityName() { return rarity == 2 ? "전설" : rarity == 1 ? "희귀" : "일반"; }
    public static Relic byId(String id) { for (Relic r : values()) if (r.id.equals(id)) return r; return null; }

    // ── 저장 ──
    public static Relic slot(PlayerData.Entry e, int i) { return byId(e.str("r.slot" + i)); }
    public static int level(PlayerData.Entry e, int i) { return (int) e.num("r.lv" + i); }
    public static void set(PlayerData.Entry e, int i, Relic r, int lv) { e.str("r.slot" + i, r == null ? "" : r.id); e.num("r.lv" + i, r == null ? 0 : lv); }
    public static boolean equipped(ServerPlayerEntity p, Relic r) {
        PlayerData.Entry e = Jobs.entry(p);
        for (int i = 0; i < SLOTS; i++) if (slot(e, i) == r) return true;
        return false;
    }

    /** 패시브 → Bonus */
    void addTo(EnumMap<Key, Double> m, int lv, ServerPlayerEntity p) {
        double k = mul(Jobs.entry(p), lv);
        switch (this) {
            case POCKET_WATCH -> m.merge(Key.EVADE_CD, 0.15 * k, Double::sum);
            case RED_THREAD -> m.merge(Key.COMBO_DMG, 0.06 * k, Double::sum);
            case SILVER_CROSS -> m.merge(Key.UNDEAD_DMG, 0.15 * k, Double::sum);
            case WITCH_LAMP -> m.merge(Key.NIGHT_SPEED, 0.08 * k, Double::sum);
            case ALCHEMY_RING -> m.merge(Key.SKILL_CD, 0.08 * k, Double::sum);
            case OLD_TELEGRAM -> m.merge(Key.AWAKEN_GAIN, 0.10 * k, Double::sum);
            case GRAIL_SHARD -> m.merge(Key.HP_PCT, 0.10 * k, Double::sum);
            case OWL_FEATHER -> { m.merge(Key.FALL_TAKEN, Math.min(0.9, 0.5 * k), Double::sum); m.merge(Key.AIR_DMG, 0.08 * k, Double::sum); }
            case BLACK_SUN -> m.merge(Key.LOW_HP_DMG, 0.20 * k, Double::sum);
            case CIRCUIT_CRYSTAL -> m.merge(Key.STAMINA_REGEN, 0.15 * k, Double::sum);
            case WIND_HORN -> { m.merge(Key.DASH_CD, 0.20 * k, Double::sum); m.merge(Key.SPEED, 0.05 * k, Double::sum); }
            case STATE_WATCH -> { m.merge(Key.SKILL_DMG, 0.08 * k, Double::sum); m.merge(Key.SKILL_CD, 0.06 * k, Double::sum); }
            case RIPPLE_MUFFLER -> { m.merge(Key.UNDEAD_DMG, 0.15 * k, Double::sum); m.merge(Key.STAMINA_REGEN, 0.10 * k, Double::sum); }
            case BREATH_MASK -> { m.merge(Key.STAMINA_MAX, 25 * k, Double::sum); m.merge(Key.OXYGEN, 2 * k, Double::sum); }
            case WHIRL_WIRE -> m.merge(Key.AIR_DMG, 0.08 * k, Double::sum);
            case BLACK_KEYS -> m.merge(Key.UNDEAD_DMG, 0.10 * k, Double::sum);
            case RED_SHROUD -> m.merge(Key.TAKEN, 0.04 * k, Double::sum);
            case BAPTISM_ROSARY -> { m.merge(Key.HEAL_MUL, 0.15 * k, Double::sum); m.merge(Key.UNDEAD_DMG, 0.08 * k, Double::sum); }
            case MANA_GEM -> m.merge(Key.SKILL_DMG, 0.06 * k, Double::sum);
            case MERCURY_VEIL -> m.merge(Key.GUARD_GAUGE, 0.15 * k, Double::sum);
            case DRAGON_GLOVE -> { m.merge(Key.FIST_DMG, 0.12 * k, Double::sum); m.merge(Key.FIRE_TAKEN, Math.min(0.9, 0.30 * k), Double::sum); }
            case TRUE_BLOOD -> { m.merge(Key.LIFESTEAL, 0.05 * k, Double::sum); m.merge(Key.NIGHT_DMG, 0.10 * k, Double::sum); }
            case MUD -> { m.merge(Key.FIST_DMG, 0.15 * k, Double::sum); m.merge(Key.LOW_HP_DMG, 0.15 * k, Double::sum); }
            case UV_LAMP -> m.merge(Key.UNDEAD_DMG, 0.05 * k, Double::sum);
            case BALL_CROSSBOW -> m.merge(Key.PROJ_TAKEN, 0.08 * k, Double::sum);
            default -> { }
        }
    }

    /** 때렸을 때 (Bonus.afterHit): 발화 장갑 */
    static void afterHit(ServerPlayerEntity p, LivingEntity t) {
        if (equipped(p, IGNITE_GLOVE) && t.isAlive()) t.setOnFireFor(2);
    }

    // ── 조건부 패시브 ──
    private static final Map<UUID, Long> PARRIED_AT = new HashMap<>();
    /** 패링 성공 (Combat.parry 에서) */
    public static void onParry(LivingEntity who) {
        if (who instanceof ServerPlayerEntity p && equipped(p, SWORDSMAN_BAND)) PARRIED_AT.put(p.getUuid(), Bonus.now());
    }
    static double parryEmpower(ServerPlayerEntity p, boolean m1) {
        if (!m1) return 1;
        Long at = PARRIED_AT.get(p.getUuid());
        if (at == null || Bonus.now() - at > 80) return 1;
        PlayerData.Entry e = Jobs.entry(p);
        for (int i = 0; i < SLOTS; i++) if (slot(e, i) == SWORDSMAN_BAND) return 1 + 0.30 * (1 + 0.15 * level(e, i));
        return 1;
    }
    /** 처치 (GrowthEvents AFTER_DEATH 에서) */
    public static void onKill(ServerPlayerEntity p) {
        if (equipped(p, FANG_NECKLACE)) p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 60, 0, false, true));
        double heal = Bonus.get(p, Key.KILL_HEAL), st = Bonus.get(p, Key.KILL_STAMINA), aw = Bonus.get(p, Key.KILL_AWAKEN);
        if (heal > 0) p.heal((float) heal);
        if (st > 0) bbc.job.Stamina.give(p, st);
        if (aw > 0) bbc.combat.Awaken.add(p, aw);
    }

    // ═════════ T 키 ═════════
    private static final Map<String, Long> CD = new HashMap<>();
    public static void activate(ServerPlayerEntity p) {
        PlayerData.Entry e = Jobs.entry(p);
        for (int i = 0; i < SLOTS; i++) {
            Relic r = slot(e, i);
            if (r == null || r.active == null) continue;
            String key = p.getUuid() + ":" + r.id;
            long now = Bonus.now(), until = CD.getOrDefault(key, 0L);
            if (now < until) { bbc.job.JobSkills.bar(p, r.name + " — " + (until - now + 19) / 20 + "초", Formatting.GRAY); return; }
            int cd = (int) Math.round(r.cooldown * 20 * (1 - 0.05 * level(e, i)));
            CD.put(key, now + cd);
            r.use(p);
            bbc.job.JobSkills.bar(p, "◆ " + r.name + " — " + r.active, r.color());
            return;
        }
        bbc.job.JobSkills.bar(p, "액티브가 있는 유물을 장착하지 않았습니다", Formatting.GRAY);
    }

    void use(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        switch (this) {
            case WITCH_LAMP -> {
                for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, new Box(p.getBlockPos()).expand(16), x -> x != p && x.isAlive()))
                    t.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 160, 0, false, false));
                w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 0.8f, 1.6f);
                bbc.combat.WorldFx.wave(w, p.getPos().add(0, 0.1, 0), 0.4, 16, 14, 0xFFC86A);
            }
            case GRAIL_SHARD -> {
                p.heal(p.getMaxHealth() * 0.3f);
                bbc.combat.WorldFx.glint(w, p.getEyePos(), 1.4, 0xFFE9A0);
                w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.PLAYERS, 1f, 1.4f);
            }
            case BLACK_SUN -> {
                Bonus.buff(p, Key.TAKEN, 0.5, 100);
                bbc.combat.WorldFx.ring(w, p.getPos().add(0, 1, 0), new Vec3d(0, 1, 0), 0.4, 1.6, 0.2, 100, 0x2A1A30);
                w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_WITHER_SHOOT, SoundCategory.PLAYERS, 0.6f, 0.6f);
            }
            case CIRCUIT_CRYSTAL -> {
                bbc.job.Stamina.refill(p);
                bbc.combat.WorldFx.sparks(w, p.getPos().add(0, 1, 0), 0.8, 6, 6, 0x7FD8FF);
                w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_RESPAWN_ANCHOR_CHARGE, SoundCategory.PLAYERS, 0.8f, 1.5f);
            }
            case WIND_HORN -> windBlades(p, w);
            case IGNITE_GLOVE -> {
                Vec3d c = front(p, 3.5);
                for (LivingEntity t : around(p, c, 3)) { bbc.combat.Combat.hit(p, t, FIRE_BURST); t.setOnFireFor(4); }
                bbc.combat.WorldFx.burst(w, c, look(p), 2.2, 0xFF7A2A, 0xFFD27A);
                bbc.combat.WorldFx.flash(w, c, 1.4);
                w.playSound(null, p.getBlockPos(), SoundEvents.ITEM_FIRECHARGE_USE, SoundCategory.PLAYERS, 1.2f, 0.8f);
            }
            case STATE_WATCH -> {
                Bonus.buff(p, Key.SKILL_DMG, 0.20, 200);
                bbc.combat.WorldFx.ring(w, p.getPos().add(0, 0.05, 0), new Vec3d(0, 1, 0), 0.4, 1.6, 0.12, 20, 0xDDE4EA);
                w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), SoundCategory.PLAYERS, 1f, 1.6f);
            }
            case WHIRL_WIRE -> {
                LivingEntity t = aimed(p, 8);
                if (t != null) {
                    Vec3d d = p.getPos().subtract(t.getPos());
                    t.setVelocity(d.multiply(0.22).add(0, 0.35, 0)); t.velocityModified = true;
                    bbc.combat.WorldFx.beam(w, p.getPos().add(0, 1.2, 0), t.getPos().add(0, 1, 0), 0.05, 8, 0xC8D8E0);
                }
                w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_FISHING_BOBBER_RETRIEVE, SoundCategory.PLAYERS, 1.2f, 1.2f);
            }
            case BLACK_KEYS -> {
                bbc.combat.Motion.play(p, "#hkeys:3,3,0,0");
                Vec3d fw = look(p);
                java.util.Set<Integer> got = new java.util.HashSet<>();
                for (int k = -1; k <= 1; k++) {
                    Vec3d d = rotY(fw, k * 0.12), o = p.getEyePos().add(0, -0.2, 0);
                    LivingEntity first = null; double fd = 10;
                    for (LivingEntity t : line(p, o, d, 10, 0.9)) {
                        if (got.add(t.getId())) bbc.combat.Combat.hit(p, t, undead(t) ? KEY_HOLY : KEY_HIT);
                        double dd = t.getPos().add(0, t.getHeight() / 2, 0).subtract(o).dotProduct(d);
                        if (dd < fd) { fd = dd; first = t; }
                    }
                    bbc.combat.WorldFx.send(w, o, String.format(java.util.Locale.ROOT, "keys:%.2f,%.2f,%.2f,%.3f,%.3f,%.3f,1,0,%.2f,4,%d", o.x, o.y, o.z, d.x, d.y, d.z, Math.max(0.5, fd), first != null ? first.getId() : -1));
                }
                w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_ARROW_SHOOT, SoundCategory.PLAYERS, 1f, 1.4f);
            }
            case MUD -> {   // 검은 진흙: 발밑에 늪이 번지고 진흙 팔이 솟아 붙잡음
                Vec3d c = p.getPos();
                bbc.combat.WorldFx.send(w, c, String.format(java.util.Locale.ROOT, "pool:%.2f,%.2f,%.2f,6,60,%d", c.x, c.y + 0.02, c.z, p.getRandom().nextInt(99999)));
                for (LivingEntity t : around(p, c, 6)) {
                    t.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 50, 6, false, true));
                    t.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 80, 0, false, true));
                    bbc.combat.Combat.hit(p, t, MUD_GRAB);
                    Vec3d g = new Vec3d(t.getX(), c.y, t.getZ()), tip = t.getPos().add(0, t.getHeight() * 0.7, 0);
                    bbc.combat.WorldFx.send(w, g, String.format(java.util.Locale.ROOT, "tendril:%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,0.13,50,%d", g.x, g.y, g.z, tip.x, tip.y, tip.z, p.getRandom().nextInt(99999)));
                }
                Bonus.buff(p, Key.TAKEN, 0.2, 50);
                w.playSound(null, p.getBlockPos(), bbc.job.priest.PriestSounds.MUD, SoundCategory.PLAYERS, 1.2f, 0.7f);
                w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_MUD_BREAK, SoundCategory.PLAYERS, 1.2f, 0.6f);
            }
            case RED_SHROUD -> {
                for (LivingEntity t : around(p, p.getPos(), 6)) {
                    t.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 60, 5, false, true));
                    bbc.combat.Combat.hit(p, t, SHROUD);
                    bbc.combat.WorldFx.beam(w, p.getPos().add(0, 1, 0), t.getPos().add(0, 1, 0), 0.08, 12, 0xB0202A);
                }
                w.playSound(null, p.getBlockPos(), SoundEvents.ITEM_ARMOR_EQUIP_LEATHER.value(), SoundCategory.PLAYERS, 1f, 0.6f);
            }
            case BAPTISM_ROSARY -> {
                for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, new Box(p.getBlockPos()).expand(8), x -> x.isAlive() && x != p)) {
                    if (undead(t) && bbc.job.alchemy.Targets.canHit(p, t)) bbc.combat.Combat.hit(p, t, BAPTISM);
                    else if (t instanceof ServerPlayerEntity ally && !bbc.job.alchemy.Targets.canHit(p, ally)) ally.heal(4);
                }
                p.heal(4);
                bbc.combat.WorldFx.halo(w, p.getPos().add(0, 0.1, 0), 8, 30);
                w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_BELL_USE, SoundCategory.PLAYERS, 1.2f, 1.2f);
            }
            case MANA_GEM -> {
                for (LivingEntity t : cone(p, 7, 0.6)) bbc.combat.Combat.hit(p, t, GEM);
                Vec3d c = front(p, 3);
                bbc.combat.WorldFx.burst(w, c, look(p), 2.6, 0x7AD8FF, 0xFFFFFF);
                bbc.combat.WorldFx.crystals(w, c, 0.4, 2.2, 8, 16);
                w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_BREAK, SoundCategory.PLAYERS, 1.4f, 0.7f);
            }
            case MERCURY_VEIL -> {
                Bonus.buff(p, Key.TAKEN, 0.40, 80);
                bbc.combat.WorldFx.ring(w, p.getPos().add(0, 1, 0), new Vec3d(0, 1, 0), 0.6, 1.1, 0.4, 80, 0xC8CCD4);
                w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_BREWING_STAND_BREW, SoundCategory.PLAYERS, 1f, 0.7f);
            }
            case DRAGON_GLOVE -> {
                Vec3d c = front(p, 1.8);
                LivingEntity best = null; double bd = 9;
                for (LivingEntity t : around(p, c, 1.8)) { double d = t.squaredDistanceTo(c); if (d < bd) { bd = d; best = t; } }
                if (best != null) { bbc.combat.Combat.hit(p, best, DRAGON); best.setOnFireFor(5); }
                bbc.combat.WorldFx.burst(w, c, look(p), 1.6, 0xFF5A1A, 0xFFE07A);
                bbc.combat.Motion.play(p, "al_punch");
                w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 1f, 0.8f);
            }
            case UV_LAMP -> {
                for (LivingEntity t : cone(p, 8, 0.75)) {
                    t.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 60, 0, false, true));
                    if (undead(t)) bbc.combat.Combat.hit(p, t, UV);
                }
                bbc.combat.WorldFx.beam(w, p.getEyePos(), p.getEyePos().add(look(p).multiply(8)), 0.9, 10, 0xB07AFF);
                w.playSound(null, p.getBlockPos(), SoundEvents.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 1f, 1.8f);
            }
            case CIRCUIT_BREAKER -> {
                LivingEntity t = aimed(p, 14);
                Vec3d o = p.getEyePos(), end = t != null ? t.getPos().add(0, 1, 0) : o.add(look(p).multiply(14));
                bbc.combat.WorldFx.bolt(w, o, end, 8, 0x7FD8FF);
                if (t != null) {
                    bbc.combat.Combat.hit(p, t, SHOT);
                    bbc.combat.Fighter f = bbc.combat.Combat.of(t);
                    f.sealedUntil = Math.max(f.sealedUntil, bbc.combat.Combat.now() + 100);
                    if (t instanceof ServerPlayerEntity tp) bbc.job.JobSkills.bar(tp, "⚡ 회로가 끊겼다 — 5초 동안 기술 봉인", Formatting.AQUA);
                }
                w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, SoundCategory.PLAYERS, 1f, 1.6f);
            }
            case BALL_CROSSBOW -> {
                Vec3d fw = look(p);
                java.util.Set<Integer> got = new java.util.HashSet<>();
                for (int k = -1; k <= 1; k++) {
                    Vec3d d = rotY(fw, k * 0.06), o = p.getEyePos().add(0, -0.15, 0);
                    bbc.combat.WorldFx.beam(w, o, o.add(d.multiply(12)), 0.04, 4, 0x9AA0A8);
                    for (LivingEntity t : line(p, o, d, 12, 0.7)) if (got.add(t.getId())) bbc.combat.Combat.hit(p, t, BALL);
                }
                w.playSound(null, p.getBlockPos(), SoundEvents.ITEM_CROSSBOW_SHOOT, SoundCategory.PLAYERS, 1.2f, 1f);
            }
            case MOLOTOV -> {
                Vec3d c = front(p, 6).subtract(0, 1, 0);
                net.minecraft.util.hit.HitResult hr = p.raycast(8, 1f, false);
                if (hr.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK) c = hr.getPos();
                final Vec3d at = c;
                bbc.combat.WorldFx.circle(w, at.add(0, 0.05, 0), 3, 100, 0xFF6A1A, 0);
                w.playSound(null, net.minecraft.util.math.BlockPos.ofFloored(at), SoundEvents.BLOCK_GLASS_BREAK, SoundCategory.PLAYERS, 1f, 1f);
                for (int k = 0; k < 5; k++) bbc.core.Tasks.later(k * 20, () -> {
                    for (LivingEntity t : around(p, at, 3)) { t.setOnFireFor(3); bbc.combat.Combat.hit(p, t, FIRE_TICK); }
                    bbc.combat.WorldFx.puff(w, at.add(0, 0.3, 0), 2.4, 20, 0xFF7A2A);
                });
            }
            default -> { }
        }
    }

    // ── 액티브 판정 도우미 ──
    private static final bbc.combat.Hit FIRE_BURST = new bbc.combat.Hit(4f, bbc.combat.Hit.Kind.HIT, 16, 1.0, 0.3, 10, false, false);
    private static final bbc.combat.Hit KEY_HIT = new bbc.combat.Hit(2.5f, bbc.combat.Hit.Kind.HIT, 10, 0.2, 0, 6, false, false);
    private static final bbc.combat.Hit KEY_HOLY = new bbc.combat.Hit(6f, bbc.combat.Hit.Kind.HIT, 16, 0.3, 0, 10, false, false);
    private static final bbc.combat.Hit MUD_GRAB = new bbc.combat.Hit(3f, bbc.combat.Hit.Kind.HIT, 50, 0, 0, 0, false, false).noParry();
    private static final bbc.combat.Hit SHROUD = new bbc.combat.Hit(0.5f, bbc.combat.Hit.Kind.HIT, 50, 0, 0, 0, false, false).noParry();
    private static final bbc.combat.Hit BAPTISM = new bbc.combat.Hit(10f, bbc.combat.Hit.Kind.HIT, 20, 0.8, 0.2, 20, false, false).noParry();
    private static final bbc.combat.Hit GEM = new bbc.combat.Hit(7f, bbc.combat.Hit.Kind.HIT, 18, 1.4, 0.4, 20, false, false);
    private static final bbc.combat.Hit DRAGON = new bbc.combat.Hit(6f, bbc.combat.Hit.Kind.HIT, 20, 1.6, 0.3, 30, true, false);
    private static final bbc.combat.Hit UV = new bbc.combat.Hit(8f, bbc.combat.Hit.Kind.HIT, 14, 0.3, 0, 10, false, false).noParry();
    private static final bbc.combat.Hit SHOT = new bbc.combat.Hit(2f, bbc.combat.Hit.Kind.HIT, 12, 0.2, 0, 6, false, false);
    private static final bbc.combat.Hit BALL = new bbc.combat.Hit(2.5f, bbc.combat.Hit.Kind.HIT, 8, 0.3, 0, 4, false, false);
    private static final bbc.combat.Hit FIRE_TICK = new bbc.combat.Hit(1f, bbc.combat.Hit.Kind.HIT, 4, 0, 0, 2, false, false).noParry();

    private static Vec3d look(ServerPlayerEntity p) { return bbc.combat.Combat.horizontal(p.getRotationVec(1f)); }
    private static Vec3d front(ServerPlayerEntity p, double d) { return p.getPos().add(0, 1, 0).add(look(p).multiply(d)); }
    private static Vec3d rotY(Vec3d v, double a) { double c = Math.cos(a), s = Math.sin(a); return new Vec3d(v.x * c - v.z * s, v.y, v.x * s + v.z * c); }
    static boolean undead(LivingEntity t) {
        return t.getType().isIn(net.minecraft.registry.tag.EntityTypeTags.UNDEAD) || (t instanceof ServerPlayerEntity tp && bbc.job.vampire.VampireJob.is(Jobs.entry(tp)));
    }
    private static java.util.List<LivingEntity> around(ServerPlayerEntity p, Vec3d c, double r) {
        return p.getServerWorld().getEntitiesByClass(LivingEntity.class, new Box(c, c).expand(r), x -> x != p && x.isAlive() && x.squaredDistanceTo(c) <= r * r + 1 && bbc.job.alchemy.Targets.canHit(p, x));
    }
    private static java.util.List<LivingEntity> cone(ServerPlayerEntity p, double range, double cosHalf) {
        Vec3d fw = look(p);
        return p.getServerWorld().getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(range), x -> {
            if (x == p || !x.isAlive() || !bbc.job.alchemy.Targets.canHit(p, x)) return false;
            Vec3d d = x.getPos().subtract(p.getPos()).multiply(1, 0, 1);
            double len = d.length();
            return len <= range && (len < 0.8 || d.normalize().dotProduct(fw) >= cosHalf);
        });
    }
    private static java.util.List<LivingEntity> line(ServerPlayerEntity p, Vec3d o, Vec3d d, double len, double width) {
        Vec3d e = o.add(d.multiply(len));
        return p.getServerWorld().getEntitiesByClass(LivingEntity.class, new Box(o, e).expand(width), x -> {
            if (x == p || !x.isAlive() || !bbc.job.alchemy.Targets.canHit(p, x)) return false;
            Vec3d c = x.getPos().add(0, x.getHeight() / 2, 0), rel = c.subtract(o);
            double t = Math.max(0, Math.min(len, rel.dotProduct(d)));
            return c.distanceTo(o.add(d.multiply(t))) <= width + x.getWidth() / 2;
        });
    }
    /** 바라보는 방향 range 칸 안 가장 가까운 적 */
    private static LivingEntity aimed(ServerPlayerEntity p, double range) {
        Vec3d o = p.getEyePos(), d = p.getRotationVec(1f);
        LivingEntity best = null; double bt = range + 1;
        for (LivingEntity x : line(p, o, d, range, 1.0)) { double t = x.getPos().subtract(o).dotProduct(d); if (t < bt) { bt = t; best = x; } }
        return best;
    }

    private static final bbc.combat.Hit WIND_BLADE = new bbc.combat.Hit(2.0f, bbc.combat.Hit.Kind.HIT, 14, 0.4, 0.1, 6, false, false);
    private static void windBlades(ServerPlayerEntity p, ServerWorld w) {
        Vec3d fw = bbc.combat.Combat.horizontal(p.getRotationVec(1f));
        java.util.Set<Integer> got = new java.util.HashSet<>();
        for (int k = -1; k <= 1; k++) {
            double a = k * 0.3, c = Math.cos(a), s = Math.sin(a);
            Vec3d d = new Vec3d(fw.x * c - fw.z * s, 0, fw.x * s + fw.z * c);
            Vec3d o = p.getPos().add(0, 1.1, 0);
            bbc.combat.WorldFx.beam(w, o, o.add(d.multiply(8)), 0.12, 6, 0xEAF4F7);
            for (LivingEntity t : w.getEntitiesByClass(LivingEntity.class, new Box(o, o.add(d.multiply(8))).expand(1.0), x -> x != p && x.isAlive()))
                if (bbc.job.alchemy.Targets.canHit(p, t) && got.add(t.getId())) bbc.combat.Combat.hit(p, t, WIND_BLADE);
        }
        w.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_BREEZE_SHOOT, SoundCategory.PLAYERS, 1.2f, 1.1f);
    }

    /** 유물 아이템 우클릭 → 빈 칸에 장착 */
    public static boolean equip(ServerPlayerEntity p, Relic r, int lv) {
        PlayerData.Entry e = Jobs.entry(p);
        for (int i = 0; i < SLOTS; i++) if (slot(e, i) == r) { p.sendMessage(Text.literal("같은 유물은 하나만 장착할 수 있습니다").formatted(Formatting.RED), true); return false; }
        for (int i = 0; i < SLOTS; i++) if (slot(e, i) == null) {
            set(e, i, r, lv);
            Jobs.dirty(p); Bonus.dirty(p);
            p.sendMessage(Text.literal("◆ " + r.name + " 장착 (" + (i + 1) + "번 칸)").formatted(r.color()), true);
            p.playSoundToPlayer(SoundEvents.ITEM_ARMOR_EQUIP_GOLD.value(), SoundCategory.PLAYERS, 1f, 1.2f);
            return true;
        }
        p.sendMessage(Text.literal("유물 칸이 가득 찼습니다 — 부엉이 공방에서 빼세요").formatted(Formatting.RED), true);
        return false;
    }
}
