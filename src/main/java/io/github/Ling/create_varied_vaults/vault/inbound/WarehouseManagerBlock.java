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

/** 仓库管理员：贴检查站，右键打开按仓库分开的只读列表。 */
public class WarehouseManagerBlock extends Block implements IBE<WarehouseManagerBlockEntity> {

    public WarehouseManagerBlock(Properties properties) {
        super(properties);
    }

    @Override
    public Class<WarehouseManagerBlockEntity> getBlockEntityClass() {
        return WarehouseManagerBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends WarehouseManagerBlockEntity> getBlockEntityType() {
        return AllVaults.WAREHOUSE_MANAGER_BE.get();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WarehouseManagerBlockEntity(pos, state);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return AllShapes.STOCK_TICKER;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof WarehouseManagerBlockEntity manager) {
            if (!manager.isKeeperPresent()) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "create_varied_vaults.manager.keeper_missing"), true);
                return InteractionResult.SUCCESS;
            }
            InboundMenus.openManager(player, manager);
        }
        return InteractionResult.SUCCESS;
    }
}
