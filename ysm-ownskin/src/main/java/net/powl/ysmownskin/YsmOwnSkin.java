package net.powl.ysmownskin;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.WorldSavePath;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/**
 * YSM Own Skin — Yes Steve Model 이 처음 들어온 사람에게 기본 모델을 입히는 대신, 자기 마인크래프트 스킨으로 시작하게 함.
 *
 * 접속하고 조금 뒤(YSM 이 접속 처리를 끝낸 뒤) 플레이어 기록을 봄:
 *  - 기록 없음: mode 가 first_join 이면 처음 들어온 한 번만, always 면 들어올 때마다 YSM 모델을 끔 → 자기 스킨
 *  - "vanilla" 기록: 들어올 때마다 YSM 모델을 끔
 *  - 모델 기록: 들어올 때마다 YSM 모델을 켜고 그 모델 · 텍스처로
 * 실제 변경은 YSM 자체 명령(/ysm model disable · set)을 조용히 실행해서 함. YSM 이 없으면 아무것도 안 함.
 *
 * 명령: /ownskin vanilla [대상] · /ownskin set <대상> <모델> <텍스처> · /ownskin clear <대상> · /ownskin reload
 * 다른 모드에서: YsmOwnSkin.vanilla(p) · set(p, model, tex) · clear(p)
 */
public final class YsmOwnSkin implements ModInitializer {
    public static final String MOD_ID = "ysm_ownskin";
    public static final Logger LOG = LoggerFactory.getLogger("ysm-ownskin");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** config/ysm_ownskin.json */
    public static final class Config {
        /** first_join: 기록 없는 사람은 처음 한 번만 자기 스킨으로 (이후 YSM 메뉴에서 고른 건 그대로 둠) · always: 들어올 때마다 */
        public String mode = "first_join";
        /** 접속 후 몇 틱 뒤에 적용할지 (YSM 이 기본 모델을 입힌 다음에 덮어써야 함) */
        public int delayTicks = 40;
        /** OP 가 아니어도 /ownskin vanilla · /ownskin ysm 으로 자기 자신을 바꿀 수 있음 */
        public boolean allowSelfVanilla = true;
        /** 처음 들어와 자기 스킨으로 바뀔 때 "YSM 모델을 쓰려면 /ownskin ysm" 안내를 보냄 */
        public boolean notify = true;
        /**
         * 자기 스킨으로 시작하는 방법.
         *  skin_model: YSM 내장 Alex(슬림 스킨) / Steve(기본 스킨) 모델에 본인 스킨을 입힘 — 모습은 바닐라와 같고 뼈대는 YSM 표준
         *              (팔꿈치 · 무릎 · 허리 · 눈이 따로 움직임 → 도시 능력자 모드의 YSM 모션이 그대로 들어감)
         *  vanilla:    YSM 모델을 끔 (바닐라 렌더러)
         */
        public String start = "skin_model";
        /** skin_model 에 쓸 YSM 모델 · 텍스처 ('-' = 본인 스킨) */
        public String slimModel = "misc/1_alex", classicModel = "misc/2_steve", skinTexture = "-";
    }

    /** 월드 폴더/ysm_ownskin.json */
    static final class Data {
        Set<String> seen = new HashSet<>();
        Map<String, Rec> records = new HashMap<>();
    }

    static final class Rec {
        String model;   // null = vanilla
        String texture;
        /** true = 본인이 YSM 을 쓰겠다고 함 → 접속할 때 손대지 않음 */
        boolean free;
        Rec(String model, String texture) { this.model = model; this.texture = texture; }
    }

    static Config config = new Config();
    static Data data = new Data();
    private static MinecraftServer server;
    private static final List<long[]> DUE = new ArrayList<>();          // [실행 틱, 큐 번호]
    private static final Map<Long, Runnable> JOBS = new HashMap<>();
    private static long tick, nextJob;
    private static boolean warned;

    @Override
    public void onInitialize() {
        loadConfig();
        ServerLifecycleEvents.SERVER_STARTED.register(s -> { server = s; loadData(); });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> { saveData(); server = null; });
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            tick++;
            for (Iterator<long[]> it = DUE.iterator(); it.hasNext(); ) {
                long[] d = it.next();
                if (d[0] <= tick) { it.remove(); Runnable r = JOBS.remove(d[1]); if (r != null) r.run(); }
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, s) -> {
            ServerPlayerEntity p = handler.getPlayer();
            later(Math.max(1, config.delayTicks), () -> { if (!p.isRemoved()) onJoin(p); });
        });
        CommandRegistrationCallback.EVENT.register((d, reg, env) -> commands(d));
    }

    // ───────────────────────── API (다른 모드용) ─────────────────────────

    /** YSM 이 깔려 있는지 */
    public static boolean ysm() { return FabricLoader.getInstance().isModLoaded("yes_steve_model"); }

    /** 이 사람은 앞으로 자기 스킨으로 (기록 남김 + 바로 적용) */
    public static void vanilla(ServerPlayerEntity p) {
        data.records.put(key(p), new Rec(null, null));
        data.seen.add(key(p));
        saveData();
        applyVanilla(p);
    }

    /** 이 사람은 앞으로 본인 스킨을 입힌 YSM Alex/Steve 로 (기록 남김 + 바로 적용) */
    public static void skinModel(ServerPlayerEntity p) {
        data.records.put(key(p), new Rec(SKIN, null));
        data.seen.add(key(p));
        saveData();
        applySkinModel(p);
    }

    /** 기록에서 '본인 스킨 YSM 모델' 표시 */
    static final String SKIN = "@skin";

    /** 이 사람은 앞으로 이 YSM 모델로 (기록 남김 + 바로 적용) */
    public static void set(ServerPlayerEntity p, String model, String texture) {
        data.records.put(key(p), new Rec(model, texture));
        data.seen.add(key(p));
        saveData();
        applyModel(p, model, texture);
    }

    /**
     * YSM 모델을 다시 켜고, 앞으로 접속할 때 손대지 않음 (YSM 메뉴에서 자유롭게 고름).
     * YSM 의 '모델 끔' 상태에서는 메뉴에서 모델을 골라도 보이지 않으므로, YSM 을 쓰려면 이걸 거쳐야 함.
     */
    public static void free(ServerPlayerEntity p) {
        Rec r = new Rec(null, null);
        r.free = true;
        data.records.put(key(p), r);
        data.seen.add(key(p));
        saveData();
        ysmCommand("ysm model disable " + name(p) + " false");
    }

    /** 기록을 지우고 YSM 모델을 다시 켬 (다음 접속부터는 설정의 mode 대로) */
    public static void clear(ServerPlayerEntity p) {
        data.records.remove(key(p));
        data.seen.add(key(p));
        saveData();
        ysmCommand("ysm model disable " + name(p) + " false");
    }

    /** 기록된 모델 (없거나 YSM 자유 사용이면 null, 자기 스킨 기록이면 "") */
    public static String recordedModel(ServerPlayerEntity p) {
        Rec r = data.records.get(key(p));
        return r == null || r.free ? null : r.model == null ? "" : r.model;
    }

    // ───────────────────────── 접속 ─────────────────────────

    private static void onJoin(ServerPlayerEntity p) {
        if (!ysm()) {
            if (!warned) { warned = true; LOG.warn("Yes Steve Model 이 없어서 아무것도 하지 않습니다"); }
            return;
        }
        Rec r = data.records.get(key(p));
        if (r != null) {
            if (r.free) return;
            if (r.model == null) applyVanilla(p);
            else if (SKIN.equals(r.model)) applySkinModel(p);
            else applyModel(p, r.model, r.texture);
            return;
        }
        boolean first = data.seen.add(key(p));
        if (first) saveData();
        if (first || "always".equalsIgnoreCase(config.mode)) {
            applyStart(p);
            if (config.notify) p.sendMessage(Text.literal("[YSM Own Skin] 자기 스킨으로 시작했습니다. 다른 YSM 모델을 쓰려면 ")
                    .append(Text.literal("/ownskin ysm").styled(st -> st.withColor(net.minecraft.util.Formatting.YELLOW)
                            .withClickEvent(new net.minecraft.text.ClickEvent(net.minecraft.text.ClickEvent.Action.SUGGEST_COMMAND, "/ownskin ysm"))))
                    .append(Text.literal(" 을 입력하세요.")), false);
        }
    }

    private static void applyVanilla(ServerPlayerEntity p) {
        ysmCommand("ysm model disable " + name(p) + " true");
    }

    /** 설정의 start 대로 자기 스킨 시작 */
    private static void applyStart(ServerPlayerEntity p) {
        if ("vanilla".equalsIgnoreCase(config.start)) applyVanilla(p); else applySkinModel(p);
    }

    /** 본인 스킨 Alex(슬림) / Steve(기본) — YSM 모델 켜고 텍스처 '-' (본인 스킨) */
    private static void applySkinModel(ServerPlayerEntity p) {
        String model = slim(p) ? config.slimModel : config.classicModel;
        ysmCommand("ysm model disable " + name(p) + " false");
        ysmCommand("ysm model set " + name(p) + " \"" + model + "\" " + config.skinTexture + " true");
    }

    /** 스킨이 슬림(Alex 팔)인지 — 접속 프로필의 textures 속성(base64 JSON)의 SKIN.metadata.model */
    static boolean slim(ServerPlayerEntity p) {
        try {
            for (var prop : p.getGameProfile().getProperties().get("textures")) {
                String js = new String(Base64.getDecoder().decode(prop.value()), StandardCharsets.UTF_8);
                var o = com.google.gson.JsonParser.parseString(js).getAsJsonObject();
                var skin = o.getAsJsonObject("textures").getAsJsonObject("SKIN");
                if (skin != null && skin.has("metadata") && skin.getAsJsonObject("metadata").has("model"))
                    return "slim".equals(skin.getAsJsonObject("metadata").get("model").getAsString());
                return false;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static void applyModel(ServerPlayerEntity p, String model, String texture) {
        ysmCommand("ysm model disable " + name(p) + " false");
        ysmCommand("ysm model set " + name(p) + " " + model + " " + (texture == null || texture.isBlank() ? "default" : texture) + " true");
    }

    private static void ysmCommand(String cmd) {
        if (server == null || !ysm()) return;
        try { server.getCommandManager().executeWithPrefix(server.getCommandSource().withSilent(), cmd); }
        catch (Throwable t) { LOG.warn("YSM 명령 실패: /{} — {}", cmd, t.toString()); }
    }

    // ───────────────────────── 명령 ─────────────────────────

    private static void commands(CommandDispatcher<ServerCommandSource> d) {
        d.register(CommandManager.literal("ownskin")
                .then(CommandManager.literal("vanilla")
                        .requires(s -> config.allowSelfVanilla || s.hasPermissionLevel(2))
                        .executes(c -> { ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); vanilla(p); ok(c, p.getName().getString() + ": 자기 스킨으로"); return 1; })
                        .then(CommandManager.argument("targets", EntityArgumentType.players()).requires(s -> s.hasPermissionLevel(2))
                                .executes(c -> { int n = 0; for (var p : EntityArgumentType.getPlayers(c, "targets")) { vanilla(p); n++; } ok(c, n + "명: 자기 스킨으로"); return n; })))
                .then(CommandManager.literal("skin")
                        .requires(s -> config.allowSelfVanilla || s.hasPermissionLevel(2))
                        .executes(c -> { ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); skinModel(p); ok(c, p.getName().getString() + ": 본인 스킨 YSM " + (slim(p) ? "Alex" : "Steve")); return 1; })
                        .then(CommandManager.argument("targets", EntityArgumentType.players()).requires(s -> s.hasPermissionLevel(2))
                                .executes(c -> { int n = 0; for (var p : EntityArgumentType.getPlayers(c, "targets")) { skinModel(p); n++; } ok(c, n + "명: 본인 스킨 YSM Alex/Steve"); return n; })))
                .then(CommandManager.literal("ysm")
                        .requires(s -> config.allowSelfVanilla || s.hasPermissionLevel(2))
                        .executes(c -> { ServerPlayerEntity p = c.getSource().getPlayerOrThrow(); free(p); ok(c, p.getName().getString() + ": YSM 모델 켬 — YSM 메뉴에서 고르세요"); return 1; })
                        .then(CommandManager.argument("targets", EntityArgumentType.players()).requires(s -> s.hasPermissionLevel(2))
                                .executes(c -> { int n = 0; for (var p : EntityArgumentType.getPlayers(c, "targets")) { free(p); n++; } ok(c, n + "명: YSM 모델 켬"); return n; })))
                .then(CommandManager.literal("set").requires(s -> s.hasPermissionLevel(2))
                        .then(CommandManager.argument("targets", EntityArgumentType.players())
                                .then(CommandManager.argument("model", StringArgumentType.word()).suggests((c, b) -> ysmSuggest(c, b, false))
                                        .then(CommandManager.argument("texture", StringArgumentType.word()).suggests((c, b) -> ysmSuggest(c, b, true))
                                                .executes(c -> {
                                                    String m = StringArgumentType.getString(c, "model"), t = StringArgumentType.getString(c, "texture");
                                                    int n = 0;
                                                    for (var p : EntityArgumentType.getPlayers(c, "targets")) { set(p, m, t); n++; }
                                                    ok(c, n + "명: " + m + " (" + t + ")"); return n;
                                                })))))
                .then(CommandManager.literal("clear").requires(s -> s.hasPermissionLevel(2))
                        .then(CommandManager.argument("targets", EntityArgumentType.players())
                                .executes(c -> { int n = 0; for (var p : EntityArgumentType.getPlayers(c, "targets")) { clear(p); n++; } ok(c, n + "명: 기록 지움 (YSM 메뉴에서 자유롭게)"); return n; })))
                .then(CommandManager.literal("reload").requires(s -> s.hasPermissionLevel(2))
                        .executes(c -> { loadConfig(); ok(c, "설정 다시 읽음 (mode=" + config.mode + ", delayTicks=" + config.delayTicks + ")"); return 1; })));
    }

    private static void ok(CommandContext<ServerCommandSource> c, String msg) {
        c.getSource().sendFeedback(() -> Text.literal("[YSM Own Skin] " + msg), true);
    }

    /** 모델 · 텍스처 자동 완성은 YSM 자체 명령의 제안을 그대로 빌려 옴 */
    private static CompletableFuture<Suggestions> ysmSuggest(CommandContext<ServerCommandSource> c, SuggestionsBuilder b, boolean texture) {
        if (!ysm()) return b.buildFuture();
        try {
            var disp = c.getSource().getServer().getCommandManager().getDispatcher();
            String partial = "ysm model set @s " + (texture ? StringArgumentType.getString(c, "model") + " " : "") + b.getRemaining();
            return disp.getCompletionSuggestions(disp.parse(partial, c.getSource())).thenApply(sg -> {
                for (var x : sg.getList()) b.suggest(x.getText());
                return b.build();
            });
        } catch (Throwable t) { return b.buildFuture(); }
    }

    // ───────────────────────── 저장 ─────────────────────────

    private static void loadConfig() {
        Path f = FabricLoader.getInstance().getConfigDir().resolve(MOD_ID + ".json");
        try {
            if (Files.exists(f)) {
                Config c = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), Config.class);
                if (c != null) config = c;
            }
            Files.writeString(f, GSON.toJson(config), StandardCharsets.UTF_8);   // 빠진 항목 채워서 다시 씀
        } catch (Exception e) { LOG.warn("설정을 읽지 못함: {}", e.toString()); }
    }

    private static Path dataFile() { return server == null ? null : server.getSavePath(WorldSavePath.ROOT).resolve(MOD_ID + ".json"); }

    private static void loadData() {
        data = new Data();
        Path f = dataFile();
        try {
            if (f != null && Files.exists(f)) {
                Data d = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), Data.class);
                if (d != null) { data = d; if (data.seen == null) data.seen = new HashSet<>(); if (data.records == null) data.records = new HashMap<>(); }
            }
        } catch (Exception e) { LOG.warn("기록을 읽지 못함: {}", e.toString()); }
    }

    static void saveData() {
        Path f = dataFile();
        if (f == null) return;
        try { Files.writeString(f, GSON.toJson(data), StandardCharsets.UTF_8); }
        catch (Exception e) { LOG.warn("기록을 저장하지 못함: {}", e.toString()); }
    }

    // ───────────────────────── 기타 ─────────────────────────

    private static void later(int ticks, Runnable r) {
        long id = nextJob++;
        JOBS.put(id, r);
        DUE.add(new long[]{tick + ticks, id});
    }

    private static String key(ServerPlayerEntity p) { return p.getUuidAsString(); }
    private static String name(ServerPlayerEntity p) { return p.getGameProfile().getName(); }
}
