package bbc.job;

import bbc.combat.Awaken;
import bbc.combat.Combat;
import bbc.combat.CombatMode;
import bbc.core.PlayerData;
import bbc.core.Tasks;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 시험 촬영 (client/ShotRig, -Dbbc.shots=<묶음>) 의 서버 쪽: 묶음마다 직업 · 갈래를 만들고, 대기 · 평타 연타 · 기술 하나하나 · 각성 · 각성 기술 · 각성기를
 * 여러 방향에서 찍을 단계 목록. 기술은 재사용 · 자원 · 등급 검사 없이 바로 씀 (JobSkills.Set.use). 평소 게임에선 안 쓰임.
 * 묶음: trainee · alch · vam · heat · wind · light · ultimate · body · fallen · mud · keys · seal
 */
public final class Shots {
    private Shots() {}

    /** 카메라: 플레이어 정면 기준 각 (도) — 앞 비스듬히 · 오른쪽 · 뒤 · 왼쪽 */
    public static final double[][] CAMS = {{58, 0.3, 3.4, 1.0}, {95, 0.25, 3.4, 1.0}, {195, 0.55, 3.6, 1.0}, {265, 0.25, 3.4, 1.0}};
    public static final String[] CAM_NAMES = {"front", "right", "back", "left"};

    /** 한 단계: act 가 false 를 돌려주면 (그 기술이 없음 등) 찍지 않고 넘어감. cam = CAMS 번호 (-1 = 게임 카메라 · 컷신) */
    public record Step(String label, Predicate<ServerPlayerEntity> act, int cam, int[] shots, int len) {}

    private static final int[] SKILL_T = {2, 4, 6, 8, 11, 14, 18, 24, 30};
    private static final int[] M1_T = {2, 4, 6, 8, 10, 12, 14, 16, 18, 20, 22, 24, 26, 28, 30, 33, 36, 40, 44};

    /** 모션만 (기술 효과 없이) — 묶음 "mot_<무리>": 그 무리의 직업 · 자세로 만들고 모션 하나씩 네 방향에서 2틱마다 */
    private static final java.util.Map<String, String[]> MOT = java.util.Map.of(
            "mot_common", new String[]{"trainee", "m1_1", "m1_2", "m1_3", "m1_4", "m1_5", "barrage", "barrage_end", "dash_attack"},
            "mot_body", new String[]{"body", "prb_1", "prb_2", "prb_3", "prb_4", "prb_5", "prb_a1", "prb_a2", "prb_a3", "prb_rise", "prb_flash", "prb_helix", "prb_back", "prb_rush", "prb_slam", "prb_dive", "prb_aspin"},
            "mot_fist", new String[]{"mud", "prk_1", "prk_2", "prk_3", "prk_4", "prk_5", "prk_x", "prk_x2", "prk_pull", "prk_flurry", "prk_flurry_s", "prk_hammer", "prk_hay", "prk_counter", "prk_grab"},
            "mot_fallen", new String[]{"fallen", "prfb_palm", "prfb_flurry", "prfb_flurry_s", "prfb_burst", "prfb_dash", "prfb_pass", "prfb_leap", "prfb_shot"},
            "mot_vam", new String[]{"vam", "vm_1", "vm_2", "vm_3", "vm_4", "vm_5", "vm_a1", "vm_a2", "vm_a3", "vm_muda", "vm_kua", "vm_rise", "vm_slam", "vm_lunge", "vm_stab"},
            "mot_heat", new String[]{"heat", "ph_1", "ph_2", "ph_3", "ph_4", "ph_5", "ph_a1", "ph_a2", "ph_a3", "ph_barrage", "ph_palm", "ph_rise", "ph_slam", "ph_rage"},
            "mot_alch", new String[]{"alch", "al_1", "al_2", "al_3", "al_4", "al_5", "al_punch", "al_rise", "al_slam"},
            "mot_pex", new String[]{"seal", "stance_pex", "pex_combo", "pex_punch", "pex_aircut", "pex_cleave", "pex_arc", "pex_ram", "pex_kick", "pex_throw", "pex_cross", "pex_cross_cut", "pex_blade", "pex_leap", "pex_fire", "pex_dodge_r", "pex_iron"});

    private static int motLen(String name) {
        try (var in = Shots.class.getClassLoader().getResourceAsStream("assets/bbc/player_animations/" + name + ".json")) {
            if (in == null) return 30;
            var m = java.util.regex.Pattern.compile("\"endTick\"\\s*:\\s*(\\d+)").matcher(new String(in.readAllBytes()));
            return m.find() ? Integer.parseInt(m.group(1)) : 30;
        } catch (Exception e) { return 30; }
    }

    public static List<Step> plan(String set) {
        List<Step> out = new ArrayList<>();
        String[] mot = MOT.get(set);
        if (mot != null) {
            Consumer<ServerPlayerEntity> su = setup(mot[0]);
            out.add(new Step("setup", p -> { su.accept(p); CombatMode.set(p, true); return true; }, -1, new int[]{}, 10));
            for (int k = 1; k < mot.length; k++) {
                final String mo = mot[k]; int len = Math.min(60, motLen(mo));
                int[] ts = range(1, len + 4, 2);
                for (int c = 0; c < CAMS.length; c++)
                    out.add(new Step(String.format("%s_%s", mo, CAM_NAMES[c]), p -> { bbc.combat.Motion.play(p, mo); System.out.println("[bbc.shots] 모션 " + mo); return true; }, c, ts, len + 8));
            }
            return out;
        }
        if (set.equals("ysm")) return ysmPlan();
        Consumer<ServerPlayerEntity> setup = setup(set);
        if (setup == null) return out;
        out.add(new Step("setup", p -> { setup.accept(p); CombatMode.set(p, true); return true; }, -1, new int[]{}, 10));
        for (int c = 0; c < CAMS.length; c++) out.add(new Step("stance_" + CAM_NAMES[c], p -> true, c, new int[]{6}, 8));
        for (int c = 0; c < CAMS.length; c++) out.add(new Step("m1_" + CAM_NAMES[c], Shots::m1Chain, c, M1_T, 48));
        skills(out, "s", 12);
        int aw = set.equals("mud") ? 1500 : set.equals("fallen") ? 400 : 210;   // 각성 컷신 길이만큼 기다림 (주먹뿐 1484틱 · 타락 382틱) — 짧으면 다음 단계가 컷신 이펙트에 묻힘
        out.add(new Step("awaken", Shots::awaken, 0, range(4, aw - 10, aw > 400 ? 30 : 8), aw));
        for (int c = 0; c < CAMS.length; c++) out.add(new Step("am1_" + CAM_NAMES[c], Shots::m1Chain, c, M1_T, 48));
        skills(out, "a", 12);
        if (set.equals("seal")) {   // 의체 집행자: 각성기 '처단 선고' (1102틱 장면) — 카메라 넷 대신 한 번만, 20틱마다
            int[] ct = range(2, 62, 3);   // 흑건 연격 58틱 (아홉 번 베기 + 차올리기) · 철완 사출 56틱
            out.replaceAll(st -> st.label().startsWith("s00_") || st.label().startsWith("a00_") || st.label().startsWith("a07_") ? new Step(st.label(), st.act(), st.cam(), ct, 72) : st);
            out.add(new Step("ult", p -> { Awaken.press(p); return true; }, 0, range(4, 1108, 20), 1120));
        } else
        out.add(new Step("ult", p -> { Awaken.press(p); return true; }, 0, range(4, 300, 8), 310));
        return out;
    }

    private static void skills(List<Step> out, String pre, int max) {
        for (int i = 0; i < max; i++) {
            final int k = i;
            for (int c = 0; c < CAMS.length; c++)
                out.add(new Step(String.format("%s%02d_%s", pre, k, CAM_NAMES[c]), p -> skill(p, k), c, SKILL_T, 36));
        }
    }

    // ── 동작 ──
    public static String skillName(ServerPlayerEntity p, int i) {
        PlayerData.Entry e = Jobs.entry(p);
        JobSkills.Set set = JobSkills.of(e);
        JobSkills.Skill[] sk = set == null ? new JobSkills.Skill[0] : set.skills(p, e);
        return i < sk.length && sk[i] != null ? sk[i].name() : null;
    }
    static boolean skill(ServerPlayerEntity p, int i) {
        PlayerData.Entry e = Jobs.entry(p);
        JobSkills.Set set = JobSkills.of(e);
        if (set == null) return false;
        JobSkills.Skill[] sk = set.skills(p, e);
        if (i >= sk.length || sk[i] == null) return false;
        System.out.println("[bbc.shots] 기술 " + i + " = " + sk[i].name());
        if (set.intercept(p, e, i)) return true;
        bbc.combat.CombatMode.fakeHold(p, 20);   // 꾹 누르는 기술은 1초 누른 셈
        try { set.use(p, e, i); } catch (RuntimeException ex) { System.out.println("[bbc.shots] 기술 " + i + " 오류: " + ex); }
        return true;
    }
    static boolean m1Chain(ServerPlayerEntity p) {
        for (int k = 0; k < 5; k++) Tasks.later(k * 8, () -> Combat.m1(p, false));
        return true;
    }
    static boolean awaken(ServerPlayerEntity p) {
        String no = Jobs.type(Jobs.entry(p)) == null ? null : Jobs.type(Jobs.entry(p)).noAwaken(p);
        if (no != null) { System.out.println("[bbc.shots] 각성 못 함: " + no); return false; }
        Awaken.add(p, Awaken.MAX * 3); Awaken.press(p);
        Tasks.later(2, () -> Awaken.extend(p, 8000));   // 촬영이 끝날 때까지 유지
        return true;
    }
    private static int[] range(int a, int b, int step) { int n = (b - a) / step + 1; int[] o = new int[n]; for (int i = 0; i < n; i++) o[i] = a + i * step; return o; }

    // ── 묶음마다 직업 만들기 ──
    // ── YSM 시험 (-PwithYsm, 모델은 run-shots/config/yes_steve_model/custom 에 — 비공개 초안 릴리스에서 받아 옴) ──
    //    의체 집행자로 만들고 YSM 모델을 하나씩 입혀 대기 · 연격 · 평타를 찍음. 우리 모션이 YSM 모델에 어떻게 나오는지 보는 바탕
    private static final String[] BABY = {"baby", "warden", "小循声"};
    private static String ysmLastPick;
    private static List<Step> ysmPlan() {
        List<Step> out = new ArrayList<>();
        Consumer<ServerPlayerEntity> su = setup("seal");
        out.add(new Step("setup", p -> { su.accept(p); CombatMode.set(p, true); ysmCmd(p, "ysm model reload"); return true; }, -1, new int[]{}, 60));
        ysmShots(out, "baby", BABY);
        // 암호화 .ysm 도 되는지: YSM 의 내보내기로 같은 모델을 .ysm 으로 만들고, 폴더판을 빼고 그 .ysm 만 다시 불러와 입힘
        out.add(new Step("export", p -> { ysmCmd(p, "ysm export " + ysmLastPick); return true; }, -1, new int[]{}, 60));
        out.add(new Step("swap", p -> { ysmSwapToExported(); ysmCmd(p, "ysm model reload"); return true; }, -1, new int[]{}, 80));
        ysmShots(out, "babyysm", BABY);
        ysmShots(out, "kotone", new String[]{"kotone", "藤田", "琴音"});   // 비공개 초안에서 받았을 때만 (없으면 넘어감)
        return out;
    }
    private static void ysmShots(List<Step> out, String tag, String[] keys) {
        boolean[] ok = {false};
        out.add(new Step("pick_" + tag, p -> ok[0] = ysmPick(p, keys), -1, new int[]{}, 40));
        for (int c : new int[]{0, 1}) out.add(new Step(tag + "_stance_" + CAM_NAMES[c], p -> ok[0], c, new int[]{6}, 8));
        for (int c : new int[]{0, 1}) out.add(new Step(tag + "_s00_" + CAM_NAMES[c], p -> ok[0] && skill(p, 0), c, new int[]{4, 8, 14, 20, 28, 36, 44}, 64));
        out.add(new Step(tag + "_s04_front", p -> ok[0] && skill(p, 4), 0, new int[]{4, 8, 12, 16}, 24));
        out.add(new Step(tag + "_m1_front", p -> ok[0] && m1Chain(p), 0, new int[]{2, 6, 10, 14, 18, 22, 26}, 40));
    }
    private static void ysmSwapToExported() {
        java.nio.file.Path base = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("yes_steve_model");
        try (var s = java.nio.file.Files.walk(base, 3)) {
            List<java.nio.file.Path> all = s.toList();
            System.out.println("[bbc.shots] YSM 폴더: " + all);
            java.nio.file.Path ex = all.stream().filter(x -> x.toString().endsWith(".ysm") && x.toString().contains("export")).findFirst().orElse(null);
            if (ex == null) { System.out.println("[bbc.shots] 내보낸 .ysm 없음"); return; }
            java.nio.file.Files.deleteIfExists(base.resolve("custom").resolve("baby_warden.zip"));
            java.nio.file.Files.copy(ex, base.resolve("custom").resolve("baby_exported.ysm"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            System.out.println("[bbc.shots] 폴더판을 빼고 " + ex.getFileName() + " (" + java.nio.file.Files.size(ex) + " 바이트) 만 넣음");
        } catch (Exception e) { System.out.println("[bbc.shots] 바꿔 넣기 오류: " + e); }
    }
    private static void ysmCmd(ServerPlayerEntity p, String cmd) {
        System.out.println("[bbc.shots] 명령 " + cmd);
        try { p.getServer().getCommandManager().executeWithPrefix(p.getServer().getCommandSource(), cmd); }
        catch (Throwable t) { System.out.println("[bbc.shots] 명령 오류: " + t); }
    }
    /** YSM 명령의 자동 완성으로 모델 id · 텍스처 id 를 알아냄 (파일 이름과 id 가 다를 수 있어서) */
    private static List<String> ysmSuggest(ServerPlayerEntity p, String partial) {
        List<String> out = new ArrayList<>();
        try {
            var src = p.getServer().getCommandSource();
            var disp = p.getServer().getCommandManager().getDispatcher();
            var sg = disp.getCompletionSuggestions(disp.parse(partial, src)).get(5, java.util.concurrent.TimeUnit.SECONDS);
            for (var x : sg.getList()) out.add(x.getText());
        } catch (Throwable t) { System.out.println("[bbc.shots] 자동 완성 오류: " + t); }
        return out;
    }
    private static boolean ysmPick(ServerPlayerEntity p, String[] keys) {
        String name = p.getName().getString();
        List<String> models = ysmSuggest(p, "ysm model set " + name + " ");
        System.out.println("[bbc.shots] YSM 모델 목록: " + models);
        String pick = null;
        for (String id : models) for (String k : keys) if (pick == null && id.toLowerCase(java.util.Locale.ROOT).contains(k.toLowerCase(java.util.Locale.ROOT))) pick = id;
        if (pick == null) { System.out.println("[bbc.shots] YSM 모델 못 찾음: " + String.join("/", keys)); return false; }
        List<String> tex = ysmSuggest(p, "ysm model set " + name + " " + pick + " ");
        System.out.println("[bbc.shots] YSM 텍스처 목록 (" + pick + "): " + tex);
        ysmCmd(p, "ysm model set " + name + " " + pick + " " + (tex.isEmpty() ? "default" : tex.get(0)) + " true");
        ysmLastPick = pick;
        return true;
    }

    private static Consumer<ServerPlayerEntity> setup(String set) {
        return switch (set) {
            case "trainee" -> p -> job(p, "trainee", null);
            case "alch" -> p -> { job(p, "alchemist", null); bbc.job.alchemy.AlchemyData.get(p.getServer()).of(p.getUuid()).truth = true; };
            case "vam" -> p -> job(p, "vampire", e -> e.num("vam.rank", 2));
            case "heat", "wind", "light" -> p -> job(p, "vampire", e -> { e.num("vam.rank", 3); e.str("vam.route", set); });
            case "ultimate" -> p -> job(p, "vampire", e -> e.num("vam.rank", 4));
            case "body" -> p -> priest(p, "body", false, false);
            case "fallen" -> p -> priest(p, "body", true, false);
            case "mud" -> p -> priest(p, "body", false, true);
            case "keys" -> p -> priest(p, "keys", false, false);
            case "seal" -> p -> priest(p, "seal", false, false);
            default -> null;
        };
    }
    private static void job(ServerPlayerEntity p, String id, Consumer<PlayerData.Entry> more) {
        JobType t = Jobs.byId(id);
        Jobs.set(p, t);
        PlayerData.Entry e = Jobs.entry(p);
        e.num(t.prefix() + "rank", t.maxRank());
        if (more != null) more.accept(e);
        Jobs.dirty(p);
    }
    private static void priest(ServerPlayerEntity p, String style, boolean fallen, boolean mud) {
        job(p, "priest", e -> {
            e.num("pr.rank", 3); e.str("pr.style", style); e.num("pr.faith", 90); e.flag("pr.faithInit", true);
            if (fallen) e.flag("pr.fallen", true);
            if (mud) bbc.item.Relic.set(e, 0, bbc.item.Relic.MUD, 1);
        });
    }
}
