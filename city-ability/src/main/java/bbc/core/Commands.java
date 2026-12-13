package bbc.core;

import bbc.combat.CombatMode;
import bbc.job.JobType;
import bbc.job.Jobs;
import bbc.job.SkillMenu;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * /bbc skills                      기술 장착 창
 * /bbc grow                        성장 창 (키: K)
 * /bbc admin ep <플레이어> <양>      존재치 주기 · admin stat <플레이어> <스탯> <점> 확정 대기 점수 주기 · admin tool <스탯> [개수] 수련 도구
 * /bbc combat                      전투 모드 켜기/끄기 (키: `)
 * /bbc info [플레이어]             직업·등급 보기
 * /bbc admin job <플레이어> <직업>  직업 주기 (관리자)
 * /bbc admin quit <플레이어>        직업 없애기 (관리자)
 * /bbc admin rank <플레이어> <등급> 등급 바꾸기 (관리자)
 * /bbc admin pillar <플레이어> <heat|wind|light|none> 기둥 속 사내 루트 주기 (관리자)
 * /bbc admin dummy               콤보 연습용 허수아비 소환 (관리자)
 * /bbc admin opponent <단계>      전투 AI 연습 상대 소환: grunt(하급) / skilled(숙련) / boss(보스)
 */
public final class Commands {
    private Commands() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((d, reg, env) -> d.register(CommandManager.literal("bbc")
                .then(CommandManager.literal("skills").executes(c -> { SkillMenu.open(c.getSource().getPlayerOrThrow()); return 1; }))
                .then(CommandManager.literal("pick").executes(c -> { bbc.job.PickMenu.open(c.getSource().getPlayerOrThrow()); return 1; }))
                .then(CommandManager.literal("grow").executes(c -> { bbc.grow.GrowthNet.open(c.getSource().getPlayerOrThrow()); return 1; }))
                .then(CommandManager.literal("style").executes(c -> { bbc.job.priest.StyleMenu.open(c.getSource().getPlayerOrThrow()); return 1; }))
                .then(CommandManager.literal("combat").executes(c -> { CombatMode.toggle(c.getSource().getPlayerOrThrow()); return 1; }))
                .then(CommandManager.literal("money").executes(c -> { var p = c.getSource().getPlayerOrThrow(); c.getSource().sendFeedback(() -> Text.literal("잔고 " + Money.fmt(Money.get(p))), false); return 1; }))
                .then(CommandManager.literal("kotone").executes(c -> { bbc.job.kotone.KotoneJob.describe(c.getSource().getPlayerOrThrow()); return 1; }))
                .then(CommandManager.literal("info")
                        .executes(c -> info(c, c.getSource().getPlayerOrThrow()))
                        .then(CommandManager.argument("player", EntityArgumentType.player())
                                .executes(c -> info(c, EntityArgumentType.getPlayer(c, "player")))))
                .then(CommandManager.literal("admin").requires(s -> s.hasPermissionLevel(2))
                        .then(CommandManager.literal("job")
                                .then(CommandManager.argument("player", EntityArgumentType.player())
                                        .then(CommandManager.argument("job", StringArgumentType.word())
                                                .suggests((c, b) -> { Jobs.all().forEach(t -> b.suggest(t.id())); return b.buildFuture(); })
                                                .executes(Commands::setJob))))
                        .then(CommandManager.literal("quit")
                                .then(CommandManager.argument("player", EntityArgumentType.player())
                                        .executes(c -> { ServerPlayerEntity p = EntityArgumentType.getPlayer(c, "player"); CombatMode.set(p, false); Jobs.quit(p); ok(c, p.getName().getString() + " 직업 없앰"); return 1; })))
                        .then(CommandManager.literal("ep")
                                .then(CommandManager.argument("player", EntityArgumentType.player())
                                        .then(CommandManager.argument("amount", IntegerArgumentType.integer(1, 1000000))
                                                .executes(c -> { ServerPlayerEntity p = EntityArgumentType.getPlayer(c, "player"); bbc.grow.Growth.gainEp(p, IntegerArgumentType.getInteger(c, "amount"), "관리자"); ok(c, "존재치 지급"); return 1; }))))
                        .then(CommandManager.literal("stat")
                                .then(CommandManager.argument("player", EntityArgumentType.player())
                                        .then(CommandManager.argument("stat", StringArgumentType.word())
                                                .suggests((c, b) -> { for (bbc.grow.Stat s : bbc.grow.Stat.values()) b.suggest(s.id); return b.buildFuture(); })
                                                .then(CommandManager.argument("points", IntegerArgumentType.integer(1, 100))
                                                        .executes(Commands::giveStat)))))
                        .then(CommandManager.literal("tool")
                                .then(CommandManager.argument("stat", StringArgumentType.word())
                                        .suggests((c, b) -> { for (bbc.grow.Stat s : bbc.grow.Stat.values()) b.suggest(s.id); return b.buildFuture(); })
                                        .executes(c -> giveTool(c, 16))
                                        .then(CommandManager.argument("count", IntegerArgumentType.integer(1, 64)).executes(c -> giveTool(c, IntegerArgumentType.getInteger(c, "count"))))))
                        .then(CommandManager.literal("skin")
                                .then(CommandManager.literal("vanilla").executes(c -> { bbc.skin.YsmSkin.clear(c.getSource().getPlayerOrThrow()); c.getSource().sendFeedback(() -> net.minecraft.text.Text.literal("[bbc] 자기 스킨으로 되돌림"), false); return 1; }))
                                .then(CommandManager.argument("model", com.mojang.brigadier.arguments.StringArgumentType.word())
                                        .then(CommandManager.argument("tex", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(c -> {
                                            bbc.skin.YsmSkin.set(c.getSource().getPlayerOrThrow(), com.mojang.brigadier.arguments.StringArgumentType.getString(c, "model"), com.mojang.brigadier.arguments.StringArgumentType.getString(c, "tex"));
                                            c.getSource().sendFeedback(() -> net.minecraft.text.Text.literal("[bbc] YSM 외형 지정함 (YSM Own Skin 모드가 있으면 접속할 때마다 유지)"), false); return 1;
                                        }))))
                        .then(CommandManager.literal("money")
                                .then(CommandManager.literal("give").then(CommandManager.argument("targets", net.minecraft.command.argument.EntityArgumentType.players())
                                        .then(CommandManager.argument("amount", com.mojang.brigadier.arguments.LongArgumentType.longArg()).executes(c -> {
                                            long a = com.mojang.brigadier.arguments.LongArgumentType.getLong(c, "amount");
                                            for (var p : net.minecraft.command.argument.EntityArgumentType.getPlayers(c, "targets")) Money.add(p, a, "관리자");
                                            ok(c, "돈 " + Money.fmt(a) + " 줌"); return 1; }))))
                                .then(CommandManager.literal("set").then(CommandManager.argument("targets", net.minecraft.command.argument.EntityArgumentType.players())
                                        .then(CommandManager.argument("amount", com.mojang.brigadier.arguments.LongArgumentType.longArg(0)).executes(c -> {
                                            long a = com.mojang.brigadier.arguments.LongArgumentType.getLong(c, "amount");
                                            for (var p : net.minecraft.command.argument.EntityArgumentType.getPlayers(c, "targets")) Money.set(p, a);
                                            ok(c, "잔고 " + Money.fmt(a) + " 로"); return 1; })))))
                        .then(CommandManager.literal("outfit")
                                .then(CommandManager.literal("off").executes(c -> { bbc.skin.YsmOutfits.off(c.getSource().getPlayerOrThrow()); ok(c, "옷 덮기 끔"); return 1; }))
                                .then(CommandManager.argument("spec", com.mojang.brigadier.arguments.StringArgumentType.greedyString()).executes(c -> {
                                    String sp = com.mojang.brigadier.arguments.StringArgumentType.getString(c, "spec");
                                    bbc.skin.YsmOutfits.set(c.getSource().getPlayerOrThrow(), sp, 20 * 60); ok(c, "옷 덮기 60초: " + sp); return 1; })))
                        .then(CommandManager.literal("kotone")
                                .then(CommandManager.literal("piggy").executes(c -> { bbc.job.kotone.KotoneProps.piggySlam(c.getSource().getPlayerOrThrow()); return 1; }))
                                .then(CommandManager.literal("drink").executes(c -> { bbc.job.kotone.KotoneProps.drink(c.getSource().getPlayerOrThrow()); return 1; }))
                                .then(CommandManager.literal("hold").executes(c -> { ok(c, bbc.job.kotone.KotoneJob.adminHold(c.getSource().getPlayerOrThrow())); return 1; }))
                                .then(CommandManager.literal("awaken").executes(c -> { bbc.combat.Awaken.add(c.getSource().getPlayerOrThrow(), 1000); ok(c, "각성 게이지 가득"); return 1; }))
                                .then(CommandManager.literal("relic").then(CommandManager.argument("route", StringArgumentType.word())
                                        .suggests((c, b) -> { for (String r : new String[]{"sense", "logic", "anomaly", "none"}) b.suggest(r); return b.buildFuture(); })
                                        .executes(c -> { ok(c, bbc.job.kotone.KotoneJob.adminRoute(c.getSource().getPlayerOrThrow(), StringArgumentType.getString(c, "route"))); return 1; })))
                                .executes(c -> {
                            var p = c.getSource().getPlayerOrThrow();
                            bbc.item.Inv.give(p, new net.minecraft.item.ItemStack(bbc.item.BbcItems.PIGGY_BANK));
                            bbc.item.Inv.give(p, new net.minecraft.item.ItemStack(bbc.item.BbcItems.P_DRINK, 8));
                            ok(c, "꿀꿀 저금통 · P드링크 8개"); return 1; }))
                        .then(CommandManager.literal("dummy").executes(c -> { bbc.combat.Combat.spawnDummy(c.getSource().getPlayerOrThrow()); return 1; }))
                        .then(CommandManager.literal("pillarboss").executes(c -> { bbc.boss.Bosses.spawnWind(c.getSource().getPlayerOrThrow()); return 1; }))
                        .then(CommandManager.literal("workshop").executes(c -> { bbc.item.WorkshopMenu.open(c.getSource().getPlayerOrThrow()); return 1; }))
                        .then(CommandManager.literal("gear").then(CommandManager.argument("luck", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 5))
                                .executes(c -> { var p = c.getSource().getPlayerOrThrow();
                                    bbc.item.Inv.give(p, bbc.item.Loot.randomGear(p.getRandom(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "luck"))); return 1; })))
                        .then(CommandManager.literal("kit").executes(c -> { bbc.item.BbcItems.kit(c.getSource().getPlayerOrThrow()); return 1; }))
                        .then(CommandManager.literal("bosscard").executes(c -> { bbc.grow.Growth.bossCard(c.getSource().getPlayerOrThrow(), "wind"); return 1; }))
                        .then(CommandManager.literal("cards").executes(c -> { bbc.grow.Growth.rollCards(c.getSource().getPlayerOrThrow()); return 1; }))
                        .then(CommandManager.literal("opponent")
                                .then(CommandManager.literal("grunt").executes(c -> { bbc.combat.MobAI.spawnOpponent(c.getSource().getPlayerOrThrow(), bbc.combat.MobAI.Tier.GRUNT); return 1; }))
                                .then(CommandManager.literal("skilled").executes(c -> { bbc.combat.MobAI.spawnOpponent(c.getSource().getPlayerOrThrow(), bbc.combat.MobAI.Tier.SKILLED); return 1; }))
                                .then(CommandManager.literal("boss").executes(c -> { bbc.combat.MobAI.spawnOpponent(c.getSource().getPlayerOrThrow(), bbc.combat.MobAI.Tier.BOSS); return 1; })))
                        .then(CommandManager.literal("pillar")
                                .then(CommandManager.argument("player", EntityArgumentType.player())
                                        .then(CommandManager.argument("route", StringArgumentType.word())
                                                .suggests((c, b) -> { b.suggest("heat"); b.suggest("wind"); b.suggest("light"); b.suggest("none"); return b.buildFuture(); })
                                                .executes(Commands::setPillar))))
                        .then(CommandManager.literal("ultimate")   // 완전생물로 (의식 없이, 변신 장면은 그대로)
                                .then(CommandManager.argument("player", EntityArgumentType.player())
                                        .executes(c -> { ServerPlayerEntity t = EntityArgumentType.getPlayer(c, "player"); CombatMode.set(t, false); bbc.job.vampire.UltimateLife.become(t, true); ok(c, t.getName().getString() + " → 완전생물"); return 1; })))
                        .then(CommandManager.literal("aja").executes(c -> { bbc.job.vampire.UltimateLife.give(c.getSource().getPlayerOrThrow()); ok(c, "에이자의 적석"); return 1; }))
                        .then(CommandManager.literal("rank")
                                .then(CommandManager.argument("player", EntityArgumentType.player())
                                        .then(CommandManager.argument("rank", IntegerArgumentType.integer(1, 99))
                                                .executes(Commands::setRank)))))));
    }

    private static int info(CommandContext<ServerCommandSource> c, ServerPlayerEntity p) {
        PlayerData.Entry e = Jobs.entry(p);
        JobType t = Jobs.type(e);
        ok(c, p.getName().getString() + ": " + (t == null ? "무직" : t.name() + " · " + t.rankName(Jobs.rank(e)) + " (등급 " + Jobs.rank(e) + ")"));
        return 1;
    }

    private static int giveStat(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        ServerPlayerEntity p = EntityArgumentType.getPlayer(c, "player");
        bbc.grow.Stat s = bbc.grow.Stat.byId(StringArgumentType.getString(c, "stat"));
        if (s == null) { c.getSource().sendError(Text.literal("없는 스탯")); return 0; }
        int n = IntegerArgumentType.getInteger(c, "points");
        PlayerData.Entry e = Jobs.entry(p);
        e.addNum("g.p." + s.id, n);
        Jobs.dirty(p);
        ok(c, p.getName().getString() + " " + s.name + " 확정 대기 +" + n);
        return 1;
    }

    private static int giveTool(CommandContext<ServerCommandSource> c, int count) throws CommandSyntaxException {
        ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
        bbc.grow.Stat s = bbc.grow.Stat.byId(StringArgumentType.getString(c, "stat"));
        if (s == null) { c.getSource().sendError(Text.literal("없는 스탯")); return 0; }
        for (int i = 0; i < Math.max(1, Math.min(count, 36)); i++) p.giveItemStack(bbc.grow.GrowthEvents.tool(s));
        return 1;
    }

    private static int setJob(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        ServerPlayerEntity p = EntityArgumentType.getPlayer(c, "player");
        JobType t = Jobs.byId(StringArgumentType.getString(c, "job"));
        if (t == null) { c.getSource().sendError(Text.literal("없는 직업입니다")); return 0; }
        CombatMode.set(p, false);
        Jobs.set(p, t);
        ok(c, p.getName().getString() + " → " + t.name());
        return 1;
    }

    /** 기둥 속 사내 (뱀파이어 3단계) 루트 주기: heat(열) · wind(바람) · light(빛) / none(숙련된 뱀파이어로 되돌림) */
    private static int setPillar(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        ServerPlayerEntity p = EntityArgumentType.getPlayer(c, "player");
        String route = StringArgumentType.getString(c, "route");
        if (!route.equals("heat") && !route.equals("wind") && !route.equals("light") && !route.equals("none")) { c.getSource().sendError(Text.literal("heat(열)·wind(바람)·light(빛)·none 만 됩니다")); return 0; }
        PlayerData.Entry e = Jobs.entry(p);
        if (!bbc.job.vampire.VampireJob.is(e)) { CombatMode.set(p, false); Jobs.set(p, bbc.job.vampire.VampireJob.INSTANCE); e = Jobs.entry(p); }
        CombatMode.set(p, false);
        e.num(bbc.job.vampire.VampireJob.P + "rank", route.equals("none") ? 2 : 3);
        e.str(bbc.job.vampire.VampireJob.P + "route", route.equals("none") ? "" : route);
        Jobs.dirty(p);
        ok(c, p.getName().getString() + (route.equals("none") ? " → 숙련된 뱀파이어" : route.equals("wind") ? " → 기둥 속 사내 · 바람" : route.equals("light") ? " → 기둥 속 사내 · 빛" : " → 기둥 속 사내 · 열"));
        return 1;
    }

    private static int setRank(CommandContext<ServerCommandSource> c) throws CommandSyntaxException {
        ServerPlayerEntity p = EntityArgumentType.getPlayer(c, "player");
        PlayerData.Entry e = Jobs.entry(p);
        JobType t = Jobs.type(e);
        if (t == null) { c.getSource().sendError(Text.literal("직업이 없습니다")); return 0; }
        int r = Math.min(t.maxRank(), IntegerArgumentType.getInteger(c, "rank"));
        e.num(t.prefix() + "rank", r);
        Jobs.dirty(p);
        ok(c, p.getName().getString() + " 등급 " + r);
        return 1;
    }

    private static void ok(CommandContext<ServerCommandSource> c, String m) {
        c.getSource().sendFeedback(() -> Text.literal(m).formatted(Formatting.GREEN), true);
    }
}
