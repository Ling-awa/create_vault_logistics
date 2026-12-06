package io.github.Ling.create_varied_vaults.vault.inbound;

import com.simibubi.create.content.logistics.stockTicker.StockTickerBlock;
import com.simibubi.create.content.logistics.stockTicker.StockTickerBlockEntity;
import com.simibubi.create.content.logistics.stockTicker.StockTickerInteractionHandler;

import io.github.Ling.create_varied_vaults.vault.registry.AllVaults;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** 仓库管理员：完全复用 Stock Ticker 的管理员/菜单/UI，只替换库存和下单逻辑。 */
public class WarehouseManagerBlock extends StockTickerBlock {

    public WarehouseManagerBlock(Properties properties) {
        super(properties);
    }

    @Override
    public Class<StockTickerBlockEntity> getBlockEntityClass() {
        return StockTickerBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends StockTickerBlockEntity> getBlockEntityType() {
        return AllVaults.WAREHOUSE_MANAGER_BE.get();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WarehouseManagerBlockEntity(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                               Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (!level.isClientSide) {
            if (level.getBlockEntity(pos) instanceof WarehouseManagerBlockEntity manager
                && !manager.isKeeperPresent()) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "create_varied_vaults.manager.keeper_missing"), true);
                return ItemInteractionResult.SUCCESS;
            }
            StockTickerInteractionHandler.interactWithLogisticsManagerAt(player, level, pos);
        }
        return ItemInteractionResult.SUCCESS;
    }
}
