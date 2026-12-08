package bbc.job.priest;

import bbc.combat.Awaken;
import bbc.combat.Combat;
import bbc.combat.Hit;
import bbc.combat.Motion;
import bbc.combat.WorldFx;
import bbc.core.PlayerData;
import bbc.core.Tasks;
import bbc.job.JobSkills;
import bbc.job.Jobs;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static bbc.job.priest.BodyArts.*;

/**
 * 대행자 · 흑건 사수 (참고: 받은 대전 게임 영상 — 흑건을 손가락 사이에 끼워 부채꼴로 던지고, 낮게 미끄러져 걷어차고, 초승달로 올려 베고,
 * 흑건을 내밀고 몸을 던지고, 뛰어올라 빛기둥으로 내리꽂고, 하늘에서 흑건을 비처럼). 목소리는 받은 음성 (시엘).
 * 각성: 빛 속에서 '제7성전' (팔뚝에 붙는 커다란 말뚝 포신, 3D 모델 ScriptureModel) 을 꺼내 쥐고 — 기술 7장이 통째로 바뀜 (포격 · 내리찍기 · 말뚝 사출 · 질주 · 회전 베기 · 공중 포격 · 안전장치 해제).
 * 각성기: 하늘로 쏘아 올린 탄두가 빛기둥으로 쏟아짐 (받은 각성 영상 65.8~78.4초 그대로 컷신 · 장면 소리).
 */
public final class KeyArts {
    private KeyArts() {}
    private static final String P = PriestJob.P;

    public static boolean keys(PlayerData.Entry e) {
        return PriestJob.is(e) && PriestJob.rank(e) >= 3 && PriestJob.Style.of(e) == PriestJob.Style.KEYS && !e.flag(P + "fallen");
    }
    static final String EQV_KEYS = "prh2";

    // ═════════ 기술 카드 ═════════
    static final JobSkills.Skill[] K_LIST = {
            new JobSkills.Skill("흑건 부채", "부채", 3, 14, 4, "손가락 사이 흑건 다섯 자루를 부채꼴로 던짐 (12칸) · 평타 중: 세 자루 빠르게 · 공중: 비스듬히 아래로 네 자루"),
            new JobSkills.Skill("미끄러져 걷어차기", "걷어차기", 3, 18, 6, "낮게 5칸 미끄러지며 발에 걸린 적을 띄움 · 평타 중: 짧게 · 공중: 비스듬히 내리꽂는 발차기"),
            new JobSkills.Skill("초승달 올려베기", "초승달", 3, 18, 7, "흑건으로 초승달을 그리며 솟구쳐 벰 (같이 뜸) · 평타 중: 제자리 · 공중: 한 번 더 솟구침"),
            new JobSkills.Skill("흑건 돌격", "돌격", 3, 22, 8, "흑건을 내밀고 6칸 몸을 던져 꿰뚫음 — 끝에 보랏빛 터짐 · 평타 중: 3칸 · 공중: 비스듬히 아래로"),
            new JobSkills.Skill("빛기둥 낙하", "빛기둥", 3, 26, 10, "뛰어올랐다 내리꽂음 — 하늘에서 빛기둥 · 3칸 넘어뜨림 · 평타 중: 앞 3칸에 빛기둥 · 공중: 바로 내리꽂음"),
            new JobSkills.Skill("흑건의 비", "비", 3, 26, 12, "흑건을 하늘로 던져 14칸 안 겨눈 자리에 열 자루가 쏟아짐 · 평타 중: 앞 2칸에 다섯 · 공중: 발밑으로"),
            new JobSkills.Skill("벽 튀기", "튀기", 3, 20, 8, "뒤로 높이 튀어 오르며 가장 가까운 적에게 흑건 셋을 내리꽂음"),
            new JobSkills.Skill("세례영창", "영창", 3, 30, 25, "[신앙심 " + PriestJob.FAITH_CHANT + "↑] 서서 영창 — 8칸 안 흡혈 계열 · 언데드가 셀수록 아파하고 끝에서 정화"),
    };
    static final JobSkills.Skill[] K_AWAKE = {
            new JobSkills.Skill("성전 포격", "포격", 3, 14, 5, "제7성전을 겨눠 22칸 꿰뚫는 푸른 포격 (반동으로 밀림) · 평타 중: 10칸 짧게 · 공중: 비스듬히 아래로"),
            new JobSkills.Skill("성전 내리찍기", "내리찍기", 3, 18, 7, "머리 위로 들어 내리찍음 — 땅이 갈라지며 4칸 넘어뜨림 · 평타 중: 작게 · 공중: 떨어지며 내리찍음"),
            new JobSkills.Skill("말뚝 사출", "말뚝", 3, 22, 8, "4칸 파고들어 말뚝을 박고 터뜨림 (두 번 · 멀리 날림) · 평타 중: 제자리 · 공중: 비스듬히 아래로"),
            new JobSkills.Skill("질주 사격", "질주", 3, 18, 6, "낮게 7칸 질주하며 지나간 적을 치고 끝에 한 발 · 평타 중: 4칸 · 공중: 비스듬히 아래로"),
            new JobSkills.Skill("회전 베기", "회전", 3, 22, 8, "성전을 크게 두 번 휘둘러 둘레 3.5칸을 날림 · 평타 중: 한 번 · 공중: 같음"),
            new JobSkills.Skill("공중 포격", "공중", 3, 24, 10, "높이 뛰어 발밑으로 쏨 — 땅에서 3.5칸 터짐 · 공중: 바로"),
            new JobSkills.Skill("안전장치 해제", "해제", 3, 30, 24, "10초 동안 주는 피해 +25% · 받는 피해 −25% · 이동 +15% (각종 장비, 마력 충전)"),
    };

    static JobSkills.Skill[] list(ServerPlayerEntity p, PlayerData.Entry e) { return Awaken.active(p) ? K_AWAKE : K_LIST; }

    /** 시엘 목소리로 바꿈 (흑건 사수일 때) — 키레이 쪽 대사는 맞는 것으로, 없으면 null (말 안 함) */
    static String remap(ServerPlayerEntity p, String key) {
        if (key.startsWith("hk_") || key.startsWith("hp_") || key.startsWith("hx_") || key.startsWith("bchant") || key.startsWith("fist_")) return key;
        PlayerData.Entry e = Jobs.entry(p);
        if (ExecArts.exec(e)) return key.equals("kill") ? "hx_kill" : null;   // 의체 집행자: 받은 영상의 한자 대사만 (다른 인물 목소리를 쓰지 않음)
        if (!keys(e)) return key;
        boolean aw = Awaken.active(p);
        return switch (key) {
            case "combo", "kiai" -> aw ? "hp_atk" : "hk_atk";
            case "keys" -> "hk_fan";
            case "kill" -> aw ? "hp_kill" : "hk_kill";
            case "death" -> "hk_death";
            case "chant_now", "chant1" -> "hk_chant";
            case "awaken", "ult_start", "ult_end", "flash", "slam", "chant2", "chant_end" -> null;
            default -> key;
        };
    }

    // ═════════ 피해 ═════════
    static final Hit K_KEY = new Hit(2.2f, Hit.Kind.HIT, 12, 0.2, 0, 6, false, false), K_SLIDE = new Hit(3f, Hit.Kind.AIR, 22, 0.2, 0.7, 14, false, false);
    static final Hit K_RISE = new Hit(4f, Hit.Kind.AIR, 24, 0.15, 0.95, 18, false, false), K_LUNGE = new Hit(4.5f, Hit.Kind.KNOCK, 24, 1.4, 0.3, 20, false, false);
    static final Hit K_PILLAR = new Hit(5.5f, Hit.Kind.DOWN, 30, 0.4, 0.3, 26, true, false), K_RAIN = new Hit(1.8f, Hit.Kind.HIT, 14, 0.05, 0, 6, false, false);
    static final Hit P_SHOT = new Hit(6f, Hit.Kind.KNOCK, 26, 1.6, 0.35, 26, false, false), P_SMASH = new Hit(6.5f, Hit.Kind.DOWN, 30, 0.6, 0.3, 34, true, false);
    static final Hit P_PILE = new Hit(5f, Hit.Kind.HIT, 26, 0.1, 0, 30, true, false), P_BLAST = new Hit(7f, Hit.Kind.KNOCK, 30, 2.6, 0.5, 30, true, false);
    static final Hit P_GLIDE = new Hit(4f, Hit.Kind.AIR, 22, 0.2, 0.75, 18, false, false), P_SPIN = new Hit(5f, Hit.Kind.KNOCK, 26, 1.9, 0.45, 26, false, false);
    static final Hit P_AIR = new Hit(6.5f, Hit.Kind.DOWN, 30, 0.6, 0.4, 30, true, false);
    static final Hit P_ULT = new Hit(9f, Hit.Kind.HIT, 30, 0.1, 0, 40, true, false).noParry(), P_ULT_END = new Hit(16f, Hit.Kind.KNOCK, 40, 1.8, 0.9, 50, true, false).noParry();
    private static final int VIOLET = 0xA070FF, CYAN = 0x9ADCFF, BLUE = 0x4A8CFF, WHITE = 0xEEF4FF;

    // ═════════ 쓰기 ═════════
    static boolean use(ServerPlayerEntity p, PlayerData.Entry e, int i) {
        int m = !p.isOnGround() ? 2 : Combat.inM1Chain(p) ? 1 : 0;
        if (Awaken.active(p)) return switch (i) {
            case 0 -> fire(p, m);
            case 1 -> smash(p, m);
            case 2 -> pile(p, m);
            case 3 -> glide(p, m);
            case 4 -> spin(p, m);
            case 5 -> airFire(p, m);
            case 6 -> safety(p);
            default -> false;
        };
        return switch (i) {
            case 0 -> fan(p, m);
            case 1 -> slide(p, m);
            case 2 -> rise(p, m);
            case 3 -> lunge(p, m);
            case 4 -> pillar(p, m);
            case 5 -> rain(p, m);
            case 6 -> wall(p);
            case 7 -> { if (PriestJob.chanting(p)) yield false; PriestSounds.voice(p, "hk_chant"); PriestJob.chant(p); yield true; }
            default -> false;
        };
    }
    private static boolean holy(LivingEntity t) { return PriestJob.unholy(t); }
    private static void keyHit(ServerPlayerEntity p, LivingEntity t, Hit h) { Combat.hit(p, t, holy(t) ? h.withDamage(h.damage() * 1.6f) : h); }

    // ── 기본 ──
    static boolean fan(ServerPlayerEntity p, int m) {
        PriestSounds.voice(p, "hk_fan");
        if (m == 2) {
            Motion.play(p, "prh_fan_air");
            PriestJob.hkeys(p, 5, 4, false, 2);
            Tasks.later(5, () -> { Vec3d d = look(p); throwKeys(p, new Vec3d(d.x * 0.7, -0.7, d.z * 0.7).normalize(), 4, 0.2, 10, false); });
            return true;
        }
        Motion.play(p, "prh_fan");
        PriestJob.hkeys(p, 5, 3, false, 2);
        int n = m == 1 ? 3 : 5;
        Tasks.later(m == 1 ? 3 : 5, () -> throwKeys(p, p.getRotationVec(1f), n, m == 1 ? 0.16 : 0.24, 12, false));
        return true;
    }
    static boolean slide(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        PriestSounds.voice(p, "hk_slide");
        if (m == 2) {   // 비스듬히 내리꽂는 발차기
            Motion.play(p, "dropkick");
            plunge(p, 0.7, 0.8, 12, at -> {
                for (LivingEntity t : near(p, at.add(0, 0.8, 0), 2.2)) Combat.hit(p, t, K_SLIDE);
                WorldFx.puff(w, at, 0.8, 10, 0xDDDDEE);
            });
            return true;
        }
        Motion.play(p, "prh_slide");
        int ticks = m == 1 ? 6 : 11;
        Set<UUID> got = new HashSet<>();
        Vec3d from = p.getPos();
        for (int k = 2; k <= ticks; k++) {
            Tasks.later(k, () -> {
                Vec3d f = look(p);
                Combat.move(p, new Vec3d(f.x * 0.55, -0.05, f.z * 0.55));
                for (LivingEntity t : near(p, p.getPos().add(f.multiply(0.6)).add(0, 0.4, 0), 1.6)) if (got.add(t.getUuid())) Combat.hit(p, t, K_SLIDE);
                WorldFx.puff(w, p.getPos().add(0, 0.1, 0), 0.4, 8, 0xD8D8E4);
            });
        }
        Tasks.later(ticks, () -> WorldFx.path(w, List.of(from.add(0, 0.25, 0), p.getPos().add(0, 0.25, 0)), 0.35, 8, CYAN, true));
        return true;
    }
    static boolean rise(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        PriestSounds.voice(p, "hk_rise");
        Motion.play(p, "prh_rise");
        PriestJob.hkeys(p, 10, 3, false, 0);
        Tasks.later(6, () -> {
            Vec3d f = look(p);
            Combat.move(p, new Vec3d(f.x * 0.2, m == 1 ? 0.45 : 0.85, f.z * 0.2));
            Vec3d c = p.getPos().add(0, 1.0, 0).add(f.multiply(1.1));
            WorldFx.slash(w, c, f, 2.2, 80, false, WHITE);
            WorldFx.slash(w, c.add(0, 0.1, 0), f, 2.0, 80, false, CYAN);
            for (LivingEntity t : Combat.targets(p, 3.2, 90, 4)) keyHit(p, t, K_RISE);
            WorldFx.sparks(w, c, 0.6, 10, 6, CYAN);
        });
        return true;
    }
    static boolean lunge(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        PriestSounds.voice(p, "hk_lunge");
        Motion.play(p, "prh_lunge");
        PriestJob.hkeys(p, 14, 3, false, 0);
        double len = m == 1 ? 3 : 6;
        Vec3d f0 = look(p), from = p.getPos();
        Vec3d dir = m == 2 ? new Vec3d(f0.x * 0.75, -0.6, f0.z * 0.75) : f0;
        Set<UUID> got = new HashSet<>();
        int steps = (int) Math.ceil(len / 0.75);
        for (int k = 0; k < steps; k++) {
            Tasks.later(4 + k, () -> {
                Combat.move(p, dir.multiply(0.75));
                for (LivingEntity t : near(p, p.getPos().add(f0.multiply(0.8)).add(0, 1, 0), 1.7)) if (got.add(t.getUuid())) keyHit(p, t, K_LUNGE);
            });
        }
        Tasks.later(4 + steps, () -> {
            Vec3d tip = p.getPos().add(0, 1.1, 0).add(f0.multiply(1.6));
            WorldFx.burst(w, tip, f0, 1.4, VIOLET, WHITE);
            WorldFx.beam(w, from.add(0, 1.1, 0), tip, 0.15, 8, VIOLET);
            WorldFx.ring(w, tip, f0, 0.2, 1.2, 0.1, 8, VIOLET);
        });
        return true;
    }
    static boolean pillar(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        PriestSounds.voice(p, "hk_pillar");
        java.util.function.Consumer<Vec3d> strike = at -> {
            Vec3d g = ground(p, at);
            WorldFx.beam(w, g.add(0, 14, 0), g, 1.1, 14, WHITE);
            WorldFx.beam(w, g.add(0, 14, 0), g, 0.5, 18, VIOLET);
            WorldFx.ring(w, g.add(0, 0.1, 0), new Vec3d(0, 1, 0), 0.3, 3.2, 0.14, 12, VIOLET);
            WorldFx.flash(w, g.add(0, 1, 0), 2.2);
            for (LivingEntity t : near(p, g.add(0, 1, 0), 3)) keyHit(p, t, K_PILLAR);
            bbc.combat.Fx.shakeAround(w, g, 10, 0.4f);
            for (int k = 0; k < 6; k++) { double a = k * Math.PI / 3; Vec3d o = g.add(Math.cos(a) * 1.6, 0, Math.sin(a) * 1.6);   // 둘레에 꽂힌 흑건
                fx(w, o.add(0, 3, 0), "keys:" + v(o.add(0, 3, 0)) + ",0,-1,0,1,0,3,6,-1"); }
        };
        if (m == 1) { Motion.play(p, "prh_rain"); Tasks.later(6, () -> strike.accept(p.getPos().add(look(p).multiply(3)))); return true; }
        Motion.play(p, "prh_pillar");
        if (m == 2) { Tasks.later(2, () -> plunge(p, 0.25, 1.4, 12, strike)); return true; }
        Tasks.later(4, () -> Combat.move(p, new Vec3d(look(p).x * 0.3, 0.95, look(p).z * 0.3)));
        Tasks.later(14, () -> plunge(p, 0.3, 1.5, 12, strike));
        return true;
    }
    static boolean rain(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        PriestSounds.voice(p, "hk_rain");
        Motion.play(p, "prh_rain");
        PriestJob.hkeys(p, 6, 4, false, 2);
        LivingEntity t = PriestJob.aimed(p, 14);
        Vec3d c = m == 2 ? ground(p, p.getPos()) : m == 1 ? ground(p, p.getPos().add(look(p).multiply(2))) : t != null ? t.getPos() : ground(p, p.getPos().add(look(p).multiply(7)));
        int n = m == 1 ? 5 : 10;
        WorldFx.warn(w, 1, c.add(0, 0.05, 0), look(p), m == 1 ? 1.6 : 3, 0, 12);
        for (int k = 0; k < 4; k++) { Vec3d o = p.getEyePos(); fx(w, o, "keys:" + v(o) + "," + n((w.random.nextDouble() - 0.5) * 0.3) + ",1," + n((w.random.nextDouble() - 0.5) * 0.3) + ",1,0,8,5,-1"); }
        for (int k = 0; k < n; k++) {
            Tasks.later(12 + k, () -> {
                double a = w.random.nextDouble() * Math.PI * 2, r = w.random.nextDouble() * (m == 1 ? 1.4 : 2.8);
                Vec3d g = c.add(Math.cos(a) * r, 0, Math.sin(a) * r), top = g.add(0.4, 9, 0.2);
                Vec3d d = g.subtract(top).normalize();
                fx(w, top, "keys:" + v(top) + "," + n(d.x) + "," + n(d.y) + "," + n(d.z) + ",1,0," + n(top.distanceTo(g)) + ",4,-1");
                for (LivingEntity x : near(p, g.add(0, 1, 0), 1.3)) keyHit(p, x, K_RAIN);
                WorldFx.sparks(w, g.add(0, 0.1, 0), 0.25, 4, 4, WHITE);
            });
        }
        return true;
    }
    static boolean wall(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        PriestSounds.voice(p, "hk_wall");
        Vec3d look = look(p);
        Motion.play(p, "air_up");
        PriestJob.hkeys(p, 9, 3, false, 2);
        Combat.move(p, new Vec3d(-look.x * 0.7, 0.85, -look.z * 0.7));
        Tasks.later(8, () -> {
            LivingEntity best = closest(p, 14);
            Motion.play(p, "prh_fan_air");
            if (best == null) return;
            Vec3d o = p.getEyePos(), to = chest(best);
            throwKeys(p, to.subtract(o).normalize(), 3, 0.08, 16, false);
        });
        return true;
    }

    // ── 각성 (제7성전) ──
    /** 제7성전의 모습 (받은 설정 그림 · 3D 조형 · 영상): rifle 총 · pile 말뚝 기계 · pileX 말뚝을 뽑은 모습 · blade 큰 칼 · whip 마디가 풀린 뱀칼 · base 합체 상태.
     *  form = 기술 시작 (back 틱 뒤 총으로), stage = 기술 도중 바꿈 (그새 다른 기술이 시작됐으면 무시). 모습이 바뀔 때마다 손에서 푸른 빛 · 쇠 소리 (변형) */
    private static final java.util.Map<UUID, Long> FORM_AT = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<UUID, String> FORM_NOW = new java.util.concurrent.ConcurrentHashMap<>();
    /** 각성 연출 앞부분 (빛을 붙잡기 전): 제7성전을 아직 안 쥠 — 전엔 각성하자마자 총이 손에 보였음 (게임 촬영) */
    private static final java.util.Map<UUID, Long> HIDE = new java.util.concurrent.ConcurrentHashMap<>();
    static boolean hidden(ServerPlayerEntity p) { Long t = HIDE.get(p.getUuid()); return t != null && Combat.now() < t; }
    static long form(ServerPlayerEntity p, String f, int back) {
        setForm(p, f);
        long at = Combat.now(); FORM_AT.put(p.getUuid(), at);
        if (back > 0) Tasks.later(back, () -> { Long now = FORM_AT.get(p.getUuid()); if (now != null && now == at && Awaken.active(p)) setForm(p, "rifle"); });
        return at;
    }
    static void stage(ServerPlayerEntity p, long token, int tick, String f) {
        Tasks.later(tick, () -> { Long now = FORM_AT.get(p.getUuid()); if (now != null && now == token && Awaken.active(p)) setForm(p, f); });
    }
    private static void setForm(ServerPlayerEntity p, String f) {
        Motion.play(p, "#scripture:" + f);
        String was = FORM_NOW.put(p.getUuid(), f);
        if (f.equals(was)) return;
        ServerWorld w = p.getServerWorld();
        Vec3d hand = p.getPos().add(0, 1.0, 0).add(new Vec3d(-look(p).z, 0, look(p).x).multiply(-0.4)).add(look(p).multiply(0.5));
        boolean small = f.equals("pileX") || f.equals("whip") || "pileX".equals(was) || "whip".equals(was);   // 같은 무기 안의 변형은 작게
        WorldFx.sparks(w, hand, small ? 0.5 : 0.9, small ? 6 : 12, 6, CYAN);
        if (!small) { WorldFx.flash(w, hand, 0.9); WorldFx.ring(w, hand, look(p), 0.2, 1.1, 0.1, 7, CYAN); }
        PriestSounds.se(p, PriestSounds.KEY, small ? 0.8f : 1.1f, small ? 1.4f : 0.9f);
    }
    /** 성전 포신 끝 (오른손 앞) */
    private static Vec3d muzzle(ServerPlayerEntity p, Vec3d dir) {
        Vec3d r = new Vec3d(-look(p).z, 0, look(p).x).multiply(-0.35);
        return p.getPos().add(0, 1.25, 0).add(r).add(dir.multiply(1.8));
    }
    private static List<LivingEntity> line(ServerPlayerEntity p, Vec3d from, Vec3d dir, double len, double rad) {
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity t : near(p, from.add(dir.multiply(len / 2)), len / 2 + rad)) {
            Vec3d rel = chest(t).subtract(from); double a = rel.dotProduct(dir);
            if (a > -0.5 && a < len && rel.subtract(dir.multiply(a)).length() < rad + t.getWidth() * 0.5) out.add(t);
        }
        return out;
    }
    static boolean fire(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        PriestSounds.voice(p, "hp_fire");
        form(p, "rifle", 0);
        Motion.play(p, "prh_fire");
        Tasks.later(8, () -> {
            Vec3d d = p.getRotationVec(1f);
            if (m == 2) d = new Vec3d(d.x * 0.6, -0.8, d.z * 0.6).normalize();
            double len = m == 1 ? 10 : 22;
            Vec3d o = muzzle(p, d), end = o.add(d.multiply(len));
            WorldFx.beam(w, o, end, 0.55, 10, BLUE);
            WorldFx.beam(w, o, end, 0.22, 12, WHITE);
            WorldFx.helix(w, o, d, len, 0.6, len / 3, 0, 10, CYAN, 0.08);
            WorldFx.ring(w, o, d, 0.2, 1.3, 0.12, 8, CYAN);
            WorldFx.flash(w, o, 1.3);
            for (LivingEntity t : line(p, o, d, len, 0.9)) Combat.hit(p, t, P_SHOT);
            Combat.move(p, new Vec3d(-d.x * 0.6, 0.1, -d.z * 0.6));
            bbc.combat.Fx.shakeAround(w, p.getPos(), 8, 0.35f);
            PriestSounds.se(p, PriestSounds.PALM_BIG, 1.3f, 0.55f);
        });
        return true;
    }
    static boolean smash(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        PriestSounds.voice(p, "hp_smash");
        long tk = form(p, "pile", 40);
        stage(p, tk, 9, "pileX"); stage(p, tk, 17, "pile");   // 내리찍는 순간 말뚝이 튀어나와 땅에 박힘
        Motion.play(p, "prh_smash");
        java.util.function.Consumer<Vec3d> hit = at -> {
            Vec3d g = ground(p, at);
            double r = m == 1 ? 2.6 : 4;
            for (LivingEntity t : near(p, g.add(0, 1, 0), r)) Combat.hit(p, t, P_SMASH);
            fx(w, g, "crater:" + v(g) + ",0,1,0," + n(r * 0.6) + ",120," + seed(w));
            rocks(p, g, m == 1 ? 6 : 12, 0.8, 0);
            WorldFx.ring(w, g.add(0, 0.15, 0), new Vec3d(0, 1, 0), 0.4, r, 0.15, 12, CYAN);
            bbc.combat.Fx.shakeAround(w, g, 12, 0.6f);
            PriestSounds.se(p, PriestSounds.ROCK, 1.3f, 0.75f);
        };
        if (m == 2) { plunge(p, 0.2, 1.5, 12, hit); return true; }
        Tasks.later(10, () -> hit.accept(p.getPos().add(look(p).multiply(2.2))));
        return true;
    }
    static boolean pile(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        PriestSounds.voice(p, "hp_pile");
        long tk = form(p, "pile", 40);
        stage(p, tk, 8, "pileX"); stage(p, tk, 18, "pile");   // 밀어 올리며 말뚝 사출 → 터진 뒤 거둠
        Motion.play(p, "prh_pile");
        Vec3d f = look(p);
        Vec3d dir = m == 2 ? new Vec3d(f.x * 0.7, -0.7, f.z * 0.7) : f;
        if (m != 1) for (int k = 3; k <= 7; k++) Tasks.later(k, () -> Combat.move(p, dir.multiply(0.8)));
        Tasks.later(8, () -> {
            List<LivingEntity> ts = Combat.targets(p, 3.2, 50, 2);
            for (LivingEntity t : ts) Combat.hit(p, t, P_PILE);
            Vec3d tip = muzzle(p, f);
            WorldFx.beam(w, tip.subtract(f.multiply(1.2)), tip.add(f.multiply(1.0)), 0.12, 6, WHITE);
            Tasks.later(4, () -> {   // 말뚝이 터짐
                for (LivingEntity t : ts) if (t.isAlive()) Combat.hit(p, t, P_BLAST);
                WorldFx.burst(w, tip, f, 2.2, 0xFF5AC8, WHITE);
                WorldFx.ring(w, tip, f, 0.3, 2.6, 0.2, 10, 0xFF5AC8);
                WorldFx.flash(w, tip, 2.0);
                bbc.combat.Fx.shakeAround(w, tip, 12, 0.7f);
                PriestSounds.se(p, PriestSounds.PALM_BIG, 1.5f, 0.5f);
            });
        });
        return true;
    }
    static boolean glide(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        PriestSounds.voice(p, "hp_glide");
        form(p, "rifle", 0);
        Motion.play(p, "prh_glide");
        int steps = m == 1 ? 5 : 9;
        Vec3d f = look(p), from = p.getPos();
        Vec3d dir = m == 2 ? new Vec3d(f.x * 0.75, -0.55, f.z * 0.75) : f;
        Set<UUID> got = new HashSet<>();
        for (int k = 0; k < steps; k++) {
            Tasks.later(3 + k, () -> {
                Combat.move(p, dir.multiply(0.8).add(0, m == 2 ? 0 : -0.02, 0));
                for (LivingEntity t : near(p, p.getPos().add(f.multiply(0.7)).add(0, 0.8, 0), 1.6)) if (got.add(t.getUuid())) Combat.hit(p, t, P_GLIDE);
            });
        }
        Tasks.later(3 + steps, () -> {
            WorldFx.path(w, List.of(from.add(0, 0.6, 0), p.getPos().add(0, 0.6, 0)), 0.18, 8, CYAN, true);   // 가는 자국 (게임 촬영: 넓은 파란 판으로 보였음)
            Vec3d o = muzzle(p, f), end = o.add(f.multiply(9));
            WorldFx.beam(w, o, end, 0.3, 8, CYAN);
            for (LivingEntity t : line(p, o, f, 9, 0.7)) Combat.hit(p, t, P_SHOT.withDamage(4f));
            PriestSounds.se(p, PriestSounds.PALM_BIG, 1.0f, 0.7f);
        });
        return true;
    }
    static boolean spin(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        PriestSounds.voice(p, "hp_spin");
        long tk = form(p, "blade", 44);
        stage(p, tk, 5, "whip"); stage(p, tk, 11, "blade");   // 휘두를 때마다 마디가 풀려 채찍처럼 늘어남 (받은 영상의 뱀칼)
        if (m != 1) { stage(p, tk, 13, "whip"); stage(p, tk, 19, "blade"); }
        Motion.play(p, "prh_spin");
        int[] at = m == 1 ? new int[]{8} : new int[]{8, 16};
        for (int t0 : at) {
            Tasks.later(t0, () -> {
                Vec3d c = p.getPos().add(0, 1.0, 0);
                for (int k = 0; k < 4; k++) WorldFx.slash(w, c, new Vec3d(Math.cos(k * Math.PI / 2), 0, Math.sin(k * Math.PI / 2)), 3.4, 10, k % 2 == 0, k % 2 == 0 ? WHITE : CYAN);
                WorldFx.wave(w, p.getPos().add(0, 0.2, 0), 0.5, 3.6, 10, CYAN);
                for (LivingEntity t : near(p, c, 3.6)) Combat.hit(p, t, P_SPIN);
                for (int k = 0; k < 3; k++) { double a = w.random.nextDouble() * Math.PI * 2; Vec3d d = new Vec3d(Math.cos(a), 0.15, Math.sin(a));   // 풀린 마디가 휘도는 자국
                    fx(w, c, "keys:" + v(c) + "," + n(d.x) + "," + n(d.y) + "," + n(d.z) + ",3,0.5,3.2,5,-1"); }
                PriestSounds.se(p, PriestSounds.PALM, 1.2f, 0.7f);
            });
        }
        return true;
    }
    static boolean airFire(ServerPlayerEntity p, int m) {
        ServerWorld w = p.getServerWorld();
        PriestSounds.voice(p, "hp_air");
        form(p, "rifle", 0);
        int delay = m == 2 ? 2 : 10;
        if (m != 2) Combat.move(p, new Vec3d(0, 1.1, 0));
        Tasks.later(delay - 2, () -> Motion.play(p, "prh_airfire"));
        Tasks.later(delay + 6, () -> {
            Vec3d o = p.getPos().add(0, 0.6, 0), g = ground(p, p.getPos().add(look(p).multiply(1.5)));
            WorldFx.beam(w, o, g, 0.7, 10, BLUE);
            WorldFx.beam(w, o, g, 0.3, 12, WHITE);
            WorldFx.burst(w, g.add(0, 0.5, 0), new Vec3d(0, 1, 0), 2.4, CYAN, WHITE);
            WorldFx.ring(w, g.add(0, 0.15, 0), new Vec3d(0, 1, 0), 0.4, 3.6, 0.16, 12, CYAN);
            fx(w, g, "crater:" + v(g) + ",0,1,0,2.0,120," + seed(w));
            for (LivingEntity t : near(p, g.add(0, 1, 0), 3.5)) Combat.hit(p, t, P_AIR);
            Combat.move(p, new Vec3d(0, 0.5, 0));
            bbc.combat.Fx.shakeAround(w, g, 12, 0.6f);
            PriestSounds.se(p, PriestSounds.ROCK, 1.3f, 0.7f);
        });
        return true;
    }
    static boolean safety(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        PriestSounds.voice(p, "hp_buff");
        form(p, "rifle", 0);   // 받은 스프라이트: 무릎을 들고 총을 몸 옆에 곧게 세움
        Motion.play(p, "prh_buff");
        Tasks.later(10, () -> {
            bbc.item.Bonus.buff(p, bbc.item.Bonus.Key.DMG, 0.25, 200);
            bbc.item.Bonus.buff(p, bbc.item.Bonus.Key.TAKEN, 0.25, 200);
            bbc.item.Bonus.buff(p, bbc.item.Bonus.Key.SPEED, 0.15, 200);
            WorldFx.ring(w, p.getPos().add(0, 1, 0), new Vec3d(0, 1, 0), 0.6, 2.2, 0.12, 14, CYAN);
            WorldFx.helix(w, p.getPos(), new Vec3d(0, 1, 0), 2.6, 0.9, 3, 0, 14, BLUE, 0.06);
            WorldFx.sparks(w, p.getPos().add(0, 1.4, 0), 0.8, 14, 8, CYAN);
            PriestSounds.se(p, PriestSounds.KEY, 1.2f, 0.5f);
            JobSkills.bar(p, "◆ 안전장치 해제 — 10초 피해 +25% · 받는 피해 −25% · 이동 +15%", Formatting.AQUA);
        });
        return true;
    }

    // ═════════ 각성 · 각성기 ═════════
    static final int AWAKE_CUT = 120, ULT_CUT = 252;
    /** 각성: 빛 속에서 제7성전을 꺼내 쥐고 땅에 내리꽂음 (120틱 컷신) */
    static void awaken(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        Awaken.extend(p, AWAKE_CUT);
        Combat.invuln(p, AWAKE_CUT + 4);
        Combat.afterSkill(p, AWAKE_CUT);
        PriestSounds.quiet(p);
        List<ServerPlayerEntity> vs = List.of(p);
        HIDE.put(p.getUuid(), Combat.now() + 38);
        Motion.play(p, "#scripture:off");
        cut(vs, "prh_awaken", p, null);
        Motion.play(p, "prh_awaken");
        Tasks.later(4, () -> PriestSounds.voice(p, "hp_awaken"));
        sub(vs, "hp_awaken", 4, PriestSounds.len("hp_awaken") + 4);
        Vec3d start = p.getPos(); float yaw = p.getYaw();
        for (int i = 0; i < AWAKE_CUT; i += 2) Tasks.later(i, () -> { if (p.isAlive()) { p.networkHandler.requestTeleport(start.x, start.y, start.z, yaw, 0); p.setVelocity(0, 0, 0); } });
        for (LivingEntity t : near(p, p.getPos().add(0, 1, 0), 6)) { Vec3d out = t.getPos().subtract(p.getPos()).normalize().multiply(1.3); Combat.move(t, new Vec3d(out.x, 0.4, out.z)); }
        Vec3d hand = start.add(0, 2.3, 0).add(new Vec3d(-look(p).z, 0, look(p).x).multiply(-0.35));
        for (int k = 0; k < 6; k++) { final double r = 0.5 + 0.12 * k; Tasks.later(14 + k * 4, () -> { WorldFx.sunglow(w, hand, r, 8); WorldFx.sparks(w, hand, 0.9, 6, 6, CYAN); }); }
        Tasks.later(38, () -> {   // 빛 속에서 성전이 손에
            WorldFx.flash(w, hand, 2.8);
            WorldFx.ring(w, hand, new Vec3d(0, 1, 0), 0.3, 2.2, 0.14, 12, CYAN);
            Motion.play(p, "#hkeys:off");
            form(p, "base", 0);   // 빛 속에서 합체 상태의 성전이 손에
            PriestSounds.se(p, PriestSounds.KEY, 1.3f, 0.4f);
        });
        Tasks.later(64, () -> {   // 내리꽂음
            Vec3d g = ground(p, start.add(look(p).multiply(1.8)));
            fx(w, g, "crater:" + v(g) + ",0,1,0,2.4,140," + seed(w));
            rocks(p, g, 14, 0.9, 0);
            WorldFx.wave(w, g.add(0, 0.1, 0), 0.5, 6, 16, CYAN);
            WorldFx.ring(w, g.add(0, 0.2, 0), new Vec3d(0, 1, 0), 0.4, 5, 0.18, 14, BLUE);
            bbc.combat.Fx.shakeAround(w, g, 14, 0.8f);
            PriestSounds.se(p, PriestSounds.ROCK, 1.6f, 0.6f);
        });
        Tasks.later(86, () -> form(p, "rifle", 0));   // 합체 상태가 총으로 바뀌어 손에 (받은 각성 스프라이트: 팔을 옆으로 뻗어 가로로 듦 → 어깨에 멤)
        Tasks.later(96, () -> WorldFx.helix(w, start, new Vec3d(0, 1, 0), 2.6, 1.0, 3, 0, 18, BLUE, 0.07));
        Tasks.later(AWAKE_CUT + 2, () -> JobSkills.bar(p, "◆ 제7성전 — 기술 7장이 바뀜 (포격 · 내리찍기 · 말뚝 · 질주 · 회전 · 공중 · 해제) · 각성기: 하늘의 탄두", Formatting.AQUA));
    }

    static void awakenEnd(ServerPlayerEntity p) { Motion.play(p, "#scripture:off"); FORM_NOW.remove(p.getUuid()); FORM_AT.remove(p.getUuid()); }

    /** 각성기: 하늘로 쏘아 올린 탄두가 빛기둥으로 쏟아짐 (받은 각성 영상 65.8~78.4초 그대로, 252틱) */
    static boolean ult(ServerPlayerEntity p) {
        ServerWorld w = p.getServerWorld();
        LivingEntity t0 = PriestJob.aimed(p, 30);
        LivingEntity tg = t0 != null ? t0 : closest(p, 24);
        Vec3d at = tg != null ? tg.getPos() : ground(p, p.getPos().add(look(p).multiply(8)));
        List<ServerPlayerEntity> vs = viewers(p, tg);
        Combat.invuln(p, ULT_CUT + 4);
        Combat.afterSkill(p, ULT_CUT);
        PriestSounds.quiet(p);
        cut(vs, "prh_ult", p, tg);
        scene(vs, "keys_ult");
        sub(vs, "hku1", 16, 52); sub(vs, "hku2", 70, 60); sub(vs, "hku3", 132, 52);
        Motion.play(p, "prh_ult");
        long tk = form(p, "base", 0);
        stage(p, tk, 28, "rifle");   // 하늘을 겨눌 때 총으로 (받은 영상 각성기)
        Vec3d start = p.getPos(); float yaw = p.getYaw();
        Vec3d[] me = {start};
        for (int i = 0; i < ULT_CUT; i += 2) {
            final int k = i;
            Tasks.later(i, () -> {
                if (!p.isAlive()) return;
                if (k >= 56 && k < 70) me[0] = start.add(0, (k - 56) * 0.55, 0);          // 높이 뛰어오름
                if (k >= 190 && k < 206) me[0] = start.add(0, Math.max(0, 7.7 - (k - 190) * 0.5), 0);   // 내려섬
                p.networkHandler.requestTeleport(me[0].x, me[0].y, me[0].z, yaw, k >= 30 && k < 70 ? -60 : 0);
                p.setVelocity(0, 0, 0);
            });
        }
        if (tg != null) { for (int i = 0; i < 200; i += 2) Tasks.later(i, () -> { if (tg.isAlive()) hold(tg, at); }); }
        Tasks.later(2, () -> fx(w, start, "swirl:" + v(start.add(0, 1, 0)) + ",12,2.0," + seed(w)));
        Tasks.later(2, () -> WorldFx.helix(w, start, new Vec3d(0, 1, 0), 3, 1.2, 4, 0, 20, CYAN, 0.08));
        Tasks.later(44, () -> dim(w, start, 12, 0xFFFFFF, 0.8, 22));
        Tasks.later(66, () -> {   // 하늘로 쏨
            Vec3d o = me[0].add(0, 2.4, 0);
            WorldFx.beam(w, o, o.add(0, 60, 0), 0.9, 16, BLUE);
            WorldFx.beam(w, o, o.add(0, 60, 0), 0.4, 18, WHITE);
            WorldFx.flash(w, o, 2.6);
            PriestSounds.se(p, PriestSounds.PALM_BIG, 1.6f, 0.45f);
        });
        for (int k = 0; k < 7; k++) {   // 하늘에서 쏟아지는 푸른 별 (탄두)
            final int kk = k;
            Tasks.later(80 + k * 4, () -> {
                Vec3d s = at.add(18 - kk * 2.5, 40 - kk * 3, -6 + kk), e2 = at.add(0, 1, 0);
                WorldFx.beam(w, s, s.add(e2.subtract(s).normalize().multiply(14)), 0.35, 10, CYAN);
                WorldFx.glint(w, s, 1.4, WHITE);
            });
        }
        Tasks.later(110, () -> dim(w, at, 40, 0xFFFFFF, 0.9, 40));          // 하얗게
        Tasks.later(188, () -> {   // 빛기둥이 꽂힘
            Vec3d g = ground(p, at);
            WorldFx.beam(w, g.add(0, 80, 0), g, 3.2, 40, WHITE);
            WorldFx.beam(w, g.add(0, 80, 0), g, 1.8, 44, BLUE);
            WorldFx.beam(w, g.add(0, 80, 0), g, 5.0, 30, 0xC050FF);
            WorldFx.wave(w, g.add(0, 0.1, 0), 0.5, 9, 22, CYAN);
            WorldFx.ring(w, g.add(0, 0.3, 0), new Vec3d(0, 1, 0), 1, 8, 0.3, 20, 0xC050FF);
            fx(w, g, "crater:" + v(g) + ",0,1,0,4.0,200," + seed(w));
            rocks(p, g, 20, 1.1, 0);
            bbc.combat.Fx.shakeAround(w, g, 30, 1.0f);
        });
        for (int k = 0; k < 5; k++) Tasks.later(190 + k * 8, () -> { for (LivingEntity t : near(p, at.add(0, 1, 0), 6)) Combat.hit(p, t, P_ULT); });
        Tasks.later(232, () -> {
            dim(w, at, 14, 0xFFFFFF, 0.85, 40);
            for (LivingEntity t : near(p, at.add(0, 1, 0), 7)) Combat.hit(p, t, P_ULT_END);
            WorldFx.flash(w, at.add(0, 1, 0), 6);
            PriestSounds.se(p, PriestSounds.ROCK, 2f, 0.5f);
        });
        return true;
    }
}
