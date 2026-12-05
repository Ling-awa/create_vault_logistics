package io.github.Ling.create_varied_vaults.vault.inbound;

import com.simibubi.create.AllShapes;
import com.simibubi.create.foundation.block.IBE;

import io.github.Ling.create_varied_vaults.vault.registry.AllVaults;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 入库检查站方块：读取相邻中转仓库的包裹，规划到同频率的仓库站点。 */
public class InboundCheckpointBlock extends Block implements IBE<InboundCheckpointBlockEntity> {

    public InboundCheckpointBlock(Properties properties) {
        super(properties);
    }

    @Override
    public Class<InboundCheckpointBlockEntity> getBlockEntityClass() {
        return InboundCheckpointBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends InboundCheckpointBlockEntity> getBlockEntityType() {
        return AllVaults.INBOUND_CHECKPOINT_BE.get();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new InboundCheckpointBlockEntity(pos, state);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return AllShapes.STOCK_TICKER;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof InboundCheckpointBlockEntity checkpoint) {
            if (player.isShiftKeyDown()) {
                checkpoint.dispatch(player);
            } else {
                InboundMenus.openCheckpoint(player, checkpoint);
            }
        }
        return InteractionResult.SUCCESS;
    }
}
