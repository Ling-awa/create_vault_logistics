package io.github.Ling.create_vault_logistics.vault.block;

import com.simibubi.create.content.logistics.vault.ItemVaultBlock;

import io.github.Ling.create_vault_logistics.vault.VaultVariant;

import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * 竖向保险库方块：长轴固定为 Y，没有横向的 axis 属性，只保留 large 状态。
 *
 * <p>为什么单独一个方块类：Create 的 {@link ItemVaultBlock} 在状态定义里把
 * {@code HORIZONTAL_AXIS} 写死了，而它只有 x/z 两个值，无法表示“竖向”。像 Create:
 * Connected 的纵向物品保险库那样，把竖向做成另一种方块，再用工作台配方和横向互相转换。
 */
public class VerticalVaultBlock extends VaultBlock {

    public VerticalVaultBlock(Properties properties, VaultVariant variant) {
        super(properties, variant);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        // Do not call super: ItemVaultBlock would add HORIZONTAL_AXIS, which has no Y value.
        builder.add(ItemVaultBlock.LARGE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState();
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        // A vertical vault has no horizontal axis/facing to rotate.
        return state;
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state;
    }
}
