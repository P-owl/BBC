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
    WIND_HORN("wind_horn", "바람의 뿔 파편", 2, "대시 재사용 −20% · 이동 속도 +5%", "앞으로 바람 칼날 세 갈래 (보스 '바람의 전사')", 20);

    public static final int SLOTS = 3, MAX_LEVEL = 5;
    public final String id, name, passive, active;
    /** 0 일반 · 1 희귀 · 2 전설 */
    public final int rarity, cooldown;
    Relic(String id, String name, int rarity, String passive, String active, int cooldown) {
        this.id = id; this.name = name; this.rarity = rarity; this.passive = passive; this.active = active; this.cooldown = cooldown;
    }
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
        double k = 1 + 0.15 * lv;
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
            default -> { }
        }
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
            default -> { }
        }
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
