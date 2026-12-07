package bbc.client;

import bbc.job.priest.KeyShots;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.screen.world.WorldCreator;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.math.Vec3d;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 시험 촬영 장치 — 실제 게임으로 모션 · 무기 · 이펙트 · 컷신을 찍음. JVM 옵션 -Dbbc.shots=<묶음> 일 때만 켜짐 (평소엔 아무것도 안 함).
 * 흐름: 타이틀 → 평지 창작 월드를 만들어 들어감 → 서버 쪽에서 흑건 사수로 만들고 (KeyShots) → 목록대로 기술을 쓰며 정해 둔 카메라 · 틱에 스크린샷 → 게임 끔.
 * 결과: <게임 폴더>/screenshots/<묶음>_NN_이름_각도_tTT.png (GitHub Actions 'shots' 가 묶어서 올림)
 * 시간은 /tick rate 로 늦춰 소프트웨어 렌더링에서도 틱마다 그림이 나오게 함.
 */
public final class ShotRig {
    private ShotRig() {}
    private static String set;
    private static int phase, wait;
    private static long tick;
    /** 카메라 덮어쓰기: {플레이어 정면 기준 각 (도, 0 = 앞, 90 = 플레이어 오른쪽), 높이, 거리, 바라볼 높이} — null 이면 게임 카메라 (컷신 포함) */
    static double[] cam;
    private static final List<Step> steps = new ArrayList<>();
    private static int si;
    private static int stepTick;
    private static final int RATE = 5;   // 서버 틱 속도 (20 = 보통)

    record Step(String label, Consumer<ServerPlayerEntity> act, double[] cam, int[] shots, int len) {}

    public static boolean on() { return set != null; }
    /** 무기 '쥐고 있음' 신호가 끊겼다고 볼 시간 (ms) — 촬영 땐 게임 시간을 늦추니 그만큼 길게 */
    public static long msPerTick() { return set == null ? 50 : 1000L / RATE; }
    public static long holdMs() { return set == null ? 2500 : 2500L * 20 / RATE; }

    public static void init() {
        set = System.getProperty("bbc.shots");
        if (set == null || set.isBlank()) { set = null; return; }
        ClientTickEvents.END_CLIENT_TICK.register(ShotRig::tick);
    }

    // ── 카메라 (CameraMixin 이 부름) ──
    public static double[] camera(float delta) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (cam == null || c.player == null) return null;
        Vec3d at = c.player.getLerpedPos(delta).add(0, cam[3], 0);
        double a = Math.toRadians(cam[0]);
        Vec3d f = new Vec3d(0, 0, 1), r = new Vec3d(-1, 0, 0);   // 플레이어는 남쪽 (yaw 0) 을 봄 · 오른쪽 = 서쪽
        Vec3d pos = at.add(f.multiply(Math.cos(a) * cam[2])).add(r.multiply(Math.sin(a) * cam[2])).add(0, cam[1], 0);
        Vec3d d = at.subtract(pos);
        double yaw = Math.toDegrees(Math.atan2(-d.x, d.z));
        double pitch = -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        return new double[]{pos.x, pos.y, pos.z, yaw, pitch};
    }

    // ── 촬영 목록 ──
    private static final double[] FRONT = {35, 0.3, 3.3, 1.0}, SIDE = {90, 0.2, 3.4, 1.0}, BACK = {200, 0.6, 3.6, 1.0};
    private static void plan(MinecraftServer s, ServerPlayerEntity p0) {
        steps.clear();
        int[] skillTicks = {3, 6, 9, 12, 16, 22};
        steps.add(new Step("setup", KeyShots::setup, null, new int[]{}, 10));
        if (set.contains("base") || set.equals("keys")) {
            for (int i = 0; i < 7; i++) {
                final int k = i;
                for (double[] cm : new double[][]{FRONT, SIDE})
                    steps.add(new Step(String.format("b%d_%s", k, cm == FRONT ? "front" : "side"), p -> KeyShots.skill(p, k), cm, skillTicks, 34));
            }
        }
        steps.add(new Step("awaken", KeyShots::awaken, null, range(4, 124, 8), 130));
        for (int i = 0; i < 7; i++) {
            final int k = i;
            for (double[] cm : new double[][]{FRONT, SIDE, BACK})
                steps.add(new Step(String.format("a%d_%s", k, cm == FRONT ? "front" : cm == SIDE ? "side" : "back"), p -> KeyShots.skill(p, k), cm, skillTicks, 34));
        }
        steps.add(new Step("ult", KeyShots::ult, null, range(4, 250, 10), 262));
    }
    private static int[] range(int a, int b, int step) { int n = (b - a) / step + 1; int[] o = new int[n]; for (int i = 0; i < n; i++) o[i] = a + i * step; return o; }

    // ── 진행 ──
    private static void tick(MinecraftClient c) {
        tick++;
        if (tick % 100 == 0 && phase < 4) {   // 진단: 어디서 멈췄는지 (화면 · 월드 · 서버) + 그때 화면 한 장
            log("상태 phase=" + phase + " tick=" + tick + " screen=" + (c.currentScreen == null ? "-" : c.currentScreen.getClass().getSimpleName())
                    + " overlay=" + (c.getOverlay() == null ? "-" : c.getOverlay().getClass().getSimpleName()) + " world=" + (c.world != null) + " server=" + (c.getServer() != null) + " player=" + (c.player != null));
            if (tick % 400 == 0) shot(c, String.format("diag_%05d", tick));
            if (tick > 12000) { log("너무 오래 걸려 그만둠"); c.scheduleStop(); phase = 10; }
        }
        if (wait > 0) { wait--; return; }
        if (phase < 4 && c.currentScreen instanceof net.minecraft.client.gui.screen.ConfirmScreen cs   // '실험적 설정' 경고 등: 예
                && (press(cs, "gui.yes") || press(cs, "gui.proceed") || press(cs, "gui.continue"))) { log("확인 창 넘김"); wait = 20; return; }
        try {
            switch (phase) {
                case 0 -> {   // 타이틀 화면이 뜨면 월드 만들기 화면으로
                    if (c.getOverlay() == null && c.currentScreen instanceof TitleScreen) { CreateWorldScreen.create(c, c.currentScreen); phase = 1; wait = 20; }
                }
                case 1 -> {   // 평지 · 창작으로 정하고 만들기
                    if (c.currentScreen instanceof CreateWorldScreen cws) {
                        WorldCreator wc = cws.getWorldCreator();
                        wc.setWorldName("shots");
                        wc.setGameMode(WorldCreator.Mode.CREATIVE);
                        for (WorldCreator.WorldType t : wc.getNormalWorldTypes())
                            if (t.preset() != null && t.preset().getKey().map(k -> k.getValue().getPath().equals("flat")).orElse(false)) wc.setWorldType(t);
                        if (press(cws, "selectWorld.create")) { phase = 2; wait = 40; log("월드 만드는 중"); }
                    }
                }
                case 2 -> {   // 들어가서 땅이 그려질 때까지
                    if (c.world != null && c.player != null && c.getServer() != null) { phase = 3; wait = 100; }
                }
                case 3 -> {
                    MinecraftServer s = c.getServer();
                    c.options.hudHidden = true;
                    s.execute(() -> {
                        ServerPlayerEntity p = s.getPlayerManager().getPlayer(c.player.getUuid());
                        run(s, "gamerule doDaylightCycle false"); run(s, "gamerule doWeatherCycle false"); run(s, "gamerule doMobSpawning false");
                        run(s, "time set 6000"); run(s, "weather clear"); run(s, "difficulty peaceful");
                        run(s, "tick rate " + RATE);
                        run(s, "gamemode survival " + p.getGameProfile().getName());
                        run(s, "effect give @a minecraft:resistance infinite 10 true");
                        plan(s, p);
                    });
                    phase = 4; wait = 20;
                }
                case 4 -> {   // 단계 하나: 제자리로 → 카메라 → 동작 → 정해 둔 틱마다 찍음
                    if (si >= steps.size()) { phase = 9; wait = 20; log("끝 (" + steps.size() + " 단계)"); return; }
                    Step st = steps.get(si);
                    MinecraftServer s = c.getServer();
                    s.execute(() -> {
                        ServerPlayerEntity p = s.getPlayerManager().getPlayer(c.player.getUuid());
                        p.networkHandler.requestTeleport(0.5, p.getServerWorld().getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING, 0, 0), 0.5, 0, 0);
                        p.setVelocity(0, 0, 0); p.velocityModified = true;
                        // 맞을 상대: 앞 4칸 (움직이지 않는 좀비, 기술마다 새로)
                        run(s, "kill @e[type=!player]");
                        run(s, "summon minecraft:zombie 0.5 ~ 7.5 {NoAI:1b,PersistenceRequired:1b,Rotation:[180f,0f],Health:1000f,attributes:[{id:\"minecraft:generic.max_health\",base:1000}]}".replace("~", String.valueOf(p.getY())));
                    });
                    cam = st.cam(); phase = 5; stepTick = -4; wait = 6;
                }
                case 5 -> {
                    Step st = steps.get(si);
                    if (stepTick == -4) {
                        MinecraftServer s = c.getServer();
                        s.execute(() -> st.act().accept(s.getPlayerManager().getPlayer(c.player.getUuid())));
                        stepTick = 0; return;
                    }
                    stepTick++;
                    for (int t : st.shots()) if (t == stepTick) shot(c, String.format("%02d_%s_t%03d", si, st.label(), t));
                    if (stepTick >= st.len()) { si++; phase = 4; wait = 4; cam = null; }
                }
                case 9 -> { log("게임 끔"); c.scheduleStop(); phase = 10; }
                default -> {}
            }
        } catch (Throwable t) {
            log("오류: " + t); t.printStackTrace();
            if (phase >= 4) { si++; phase = 4; cam = null; }
        }
    }

    private static void run(MinecraftServer s, String cmd) { s.getCommandManager().executeWithPrefix(s.getCommandSource().withSilent(), cmd); }

    private static boolean press(Screen sc, String key) {
        for (var el : sc.children())
            if (el instanceof ButtonWidget b && b.getMessage().getContent() instanceof TranslatableTextContent tc && tc.getKey().equals(key)) { b.onPress(); return true; }
        return false;
    }

    private static void shot(MinecraftClient c, String name) {
        File dir = c.runDirectory;
        ScreenshotRecorder.saveScreenshot(dir, set + "_" + name + ".png", c.getFramebuffer(), msg -> {});
    }

    private static void log(String s) { System.out.println("[bbc.shots] " + s); }

}
