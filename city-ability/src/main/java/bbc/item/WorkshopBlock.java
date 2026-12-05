package bbc.item;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** 부엉이 공방: 장비 감정 · 강화, 유물 장착 · 강화, 임플란트 시술 · 제작 */
public class WorkshopBlock extends Block {
    public static final MapCodec<WorkshopBlock> CODEC = createCodec(WorkshopBlock::new);
    public WorkshopBlock(Settings s) { super(s); }
    @Override protected MapCodec<? extends Block> getCodec() { return CODEC; }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (!world.isClient && player instanceof ServerPlayerEntity p) WorkshopMenu.open(p);
        return ActionResult.SUCCESS;
    }
}
