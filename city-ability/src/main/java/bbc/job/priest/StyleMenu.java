package bbc.job.priest;

import bbc.core.ButtonMenu;
import bbc.core.PlayerData;
import bbc.job.Jobs;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Items;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** 대행자 스타일 고르기 (한 번 고르면 고정, 관리자는 다시 열 수 있음) */
public class StyleMenu extends ButtonMenu {
    public static void open(ServerPlayerEntity p) {
        PlayerData.Entry e = Jobs.entry(p);
        if (PriestJob.rank(e) < 3) { bbc.job.JobSkills.bar(p, "대행자만 스타일을 고릅니다", Formatting.GRAY); return; }
        if (PriestJob.Style.of(e) != null && !p.hasPermissionLevel(2)) { bbc.job.JobSkills.bar(p, "스타일은 이미 정해졌습니다", Formatting.GRAY); return; }
        p.openHandledScreen(new SimpleNamedScreenHandlerFactory((id, inv, x) -> new StyleMenu(id, inv, p), Text.literal("대행자 스타일")));
    }

    private StyleMenu(int syncId, PlayerInventory inv, ServerPlayerEntity player) {
        super(syncId, inv, player, 1);
        button(1, icon(Items.IRON_INGOT, PriestJob.Style.BODY.name, Formatting.GOLD, PriestJob.Style.BODY.desc, "기술: 성흔 연타 · 무릎 올려치기"));
        button(3, icon(Items.IRON_SWORD, PriestJob.Style.KEYS.name, Formatting.DARK_GRAY, PriestJob.Style.KEYS.desc, "기술: 흑건 난사 · 벽 튀기"));
        button(5, icon(Items.IRON_INGOT, PriestJob.Style.SEAL.name, Formatting.GRAY, PriestJob.Style.SEAL.desc, "기술: 흑건 연격 · 돌진 강타 · 팔뚝 칼날 … (3단계부터) · 각성: 의수 해방"));
        button(7, icon(Items.BARRIER, PriestJob.Style.HERETIC.name, Formatting.DARK_PURPLE, PriestJob.Style.HERETIC.desc, "아직 열리지 않음"));
        refresh();
    }

    @Override
    protected boolean onPick(int slot) {
        PriestJob.Style st = switch (slot) { case 1 -> PriestJob.Style.BODY; case 3 -> PriestJob.Style.KEYS; case 5 -> PriestJob.Style.SEAL; default -> null; };
        if (st == null) return false;
        PlayerData.Entry e = Jobs.entry(player);
        e.str(PriestJob.P + "style", st.id);
        Jobs.dirty(player);
        bbc.item.Bonus.dirty(player);
        player.sendMessage(Text.literal("✝ " + st.name + " — " + st.desc).formatted(Formatting.GOLD), false);
        player.playSoundToPlayer(SoundEvents.BLOCK_BELL_USE, SoundCategory.PLAYERS, 1f, 1.3f);
        return true;
    }
}
