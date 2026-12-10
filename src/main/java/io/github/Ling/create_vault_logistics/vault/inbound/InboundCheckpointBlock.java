package io.github.Ling.create_vault_logistics.vault.inbound;

import com.simibubi.create.content.logistics.stockTicker.StockTickerBlock;
import com.simibubi.create.content.logistics.stockTicker.StockTickerBlockEntity;
import com.simibubi.create.AllShapes;

import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.BlockHitResult;

/** 检查站：普通右键打开检查站配置；潜行右键打开检查站自己的排序阈值。整理任务由检查站旁的仓储管理员打开。 */
public class InboundCheckpointBlock extends StockTickerBlock {

    public InboundCheckpointBlock(Properties properties) {
        super(properties);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return AllShapes.CONTRAPTION_CONTROLS.get(state.getValue(FACING));
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos,
                                        CollisionContext context) {
        return AllShapes.CONTRAPTION_CONTROLS_COLLISION.get(state.getValue(FACING));
    }

    @Override
    public Class<StockTickerBlockEntity> getBlockEntityClass() {
        return StockTickerBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends StockTickerBlockEntity> getBlockEntityType() {
        return AllVaults.INBOUND_CHECKPOINT_BE.get();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new InboundCheckpointBlockEntity(pos, state);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                         boolean isMoving) {
        if (level instanceof net.minecraft.server.level.ServerLevel server
            && state.getBlock() != newState.getBlock()) {
            CheckpointLogManager.stop(server, pos);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                               Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof InboundCheckpointBlockEntity checkpoint) {
            checkpoint.sync();
            if (player.isShiftKeyDown()) {
                InboundMenus.openSorting(player, checkpoint);
            } else {
                InboundMenus.openCheckpoint(player, checkpoint);
            }
        }
        return ItemInteractionResult.SUCCESS;
    }
}
