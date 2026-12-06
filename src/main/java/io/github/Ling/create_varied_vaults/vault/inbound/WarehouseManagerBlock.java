package io.github.Ling.create_varied_vaults.vault.inbound;

import com.simibubi.create.foundation.block.IBE;

import io.github.Ling.create_varied_vaults.vault.registry.AllVaults;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** 旧版仓库管理员方块，仅为兼容旧存档保留；不再打开任何 UI。 */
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
}
