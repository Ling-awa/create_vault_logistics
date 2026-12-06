package io.github.Ling.create_varied_vaults.vault.inbound;

import com.simibubi.create.content.logistics.stockTicker.StockTickerBlock;
import com.simibubi.create.content.logistics.stockTicker.StockTickerBlockEntity;
import com.simibubi.create.content.logistics.stockTicker.StockTickerInteractionHandler;

import io.github.Ling.create_varied_vaults.vault.registry.AllVaults;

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
import net.minecraft.world.phys.BlockHitResult;

/** 检查站：有管理员时复用原版仓储管理员 UI，没有管理员时打开检查站配置。 */
public class InboundCheckpointBlock extends StockTickerBlock {

    public InboundCheckpointBlock(Properties properties) {
        super(properties);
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
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                               Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof InboundCheckpointBlockEntity checkpoint) {
            boolean keeper = checkpoint.isKeeperPresent();
            checkpoint.refreshCategories();
            checkpoint.sync();
            if (keeper && !player.isShiftKeyDown()) {
                StockTickerInteractionHandler.interactWithLogisticsManagerAt(player, level, pos);
            } else {
                InboundMenus.openCheckpoint(player, checkpoint);
            }
        }
        return ItemInteractionResult.SUCCESS;
    }
}
