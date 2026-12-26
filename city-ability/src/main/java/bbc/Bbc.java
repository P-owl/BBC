package bbc;

import bbc.combat.Combat;
import bbc.combat.CombatMode;
import bbc.core.Commands;
import bbc.core.Tasks;
import bbc.job.Jobs;
import bbc.job.Stamina;
import bbc.job.TraineeJob;
import bbc.net.CombatStatePayload;
import bbc.net.KeyPayload;
import bbc.net.MotionPayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 도시 능력자 서버 모드 진입점 */
public class Bbc implements ModInitializer {
    public static final String MOD_ID = "bbc";
    public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playC2S().register(KeyPayload.ID, KeyPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(CombatStatePayload.ID, CombatStatePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(bbc.net.SkillHudPayload.ID, bbc.net.SkillHudPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(bbc.net.TargetPayload.ID, bbc.net.TargetPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(bbc.net.StatusPayload.ID, bbc.net.StatusPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(bbc.net.CombatTagPayload.ID, bbc.net.CombatTagPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(bbc.net.GrowthSyncPayload.ID, bbc.net.GrowthSyncPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(bbc.net.GrowthActionPayload.ID, bbc.net.GrowthActionPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(MotionPayload.ID, MotionPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(bbc.net.StunPayload.ID, bbc.net.StunPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(bbc.net.ComboPayload.ID, bbc.net.ComboPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(bbc.net.AwakenPayload.ID, bbc.net.AwakenPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(bbc.net.FxPayload.ID, bbc.net.FxPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(bbc.net.CutscenePayload.ID, bbc.net.CutscenePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(bbc.net.WorldFxPayload.ID, bbc.net.WorldFxPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(bbc.net.StepPayload.ID, bbc.net.StepPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(bbc.net.StepPayload.ID,
                (payload, ctx) -> ctx.server().execute(() -> bbc.move.Travel.step(ctx.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(KeyPayload.ID,
                (payload, ctx) -> ctx.server().execute(() -> CombatMode.onKey(ctx.player(), payload.action())));

        Jobs.register(TraineeJob.INSTANCE);
        // 연금술사 (무현버스에서 이식)
        bbc.job.alchemy.AlchemyItems.register();
        bbc.job.alchemy.AlchemySounds.register();
        bbc.job.vampire.VampireSounds.register();
        Jobs.register(bbc.job.alchemy.AlchemistJob.INSTANCE);
        bbc.job.alchemy.Alch.register();
        bbc.job.alchemy.AlchemyValues.register();
        bbc.job.alchemy.AlchemyCommand.register();
        bbc.job.alchemy.WishCommand.register();
        bbc.job.alchemy.StoneDuel.register();
        bbc.job.alchemy.AlchemyGolem.register();
        bbc.job.alchemy.AutomailSkill.register();
        bbc.job.alchemy.AlchemistJob.register();
        bbc.job.vampire.VampireJob.register();   // 석가면 뱀파이어 (직업 등록·석가면 아이템·하인)
        Jobs.register(bbc.job.kotone.KotoneJob.INSTANCE);   // 코토네 (숨은 직업 · YSM 전용)
        bbc.job.kotone.KotoneJob.register();
        bbc.boss.Bosses.register();               // 보스 (바람의 전사)
        bbc.item.BbcItems.register();             // 장비 등급 · 유물 · 임플란트 · 소모품 · 부엉이 공방
        bbc.job.priest.PriestJob.register();      // 신부 (성당교회)

        Tasks.register();
        Stamina.register();
        Combat.register();
        bbc.combat.MobAI.register();
        bbc.combat.Awaken.register();
        bbc.combat.Channel.register();
        CombatMode.register();
        bbc.move.Travel.register();              // 직업 이동기 (V)
        bbc.grow.GrowthEvents.register();
        bbc.core.Money.register();              // 돈 (처치로 벎) — 꿀꿀 저금통 피해 배율
        bbc.combat.CombatTag.register();
        bbc.grow.GrowthNet.register();
        Commands.register();
        LOG.info("BBC 도시 능력자 로드됨");
    }
}
