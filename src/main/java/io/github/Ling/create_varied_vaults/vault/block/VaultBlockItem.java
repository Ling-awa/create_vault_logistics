package io.github.Ling.create_varied_vaults.vault.block;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.api.connectivity.ConnectivityHandler;
import com.simibubi.create.content.logistics.vault.ItemVaultItem;

import io.github.Ling.create_varied_vaults.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_varied_vaults.vault.registry.AllVaults;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 保险库物品。除了父类的放置行为，补两件事：
 *
 * <ol>
 *   <li><b>2×2 / 3×3 一次性放置</b>：贴着已有保险库的端面放，会把整个截面（宽 × 宽）一次铺满，
 *       和 Create 原版保险库的手感一致；安山合金因为最大长宽比是 8:1，所以能一路铺到 24 长。</li>
 *   <li>放置时剔除连接信息，保留 {@code VaultId} / {@code CreativeSnapshot}（只有 Ctrl+中键物品才有）。</li>
 * </ol>
 *
 * <p>为什么不能直接用父类的 {@code ItemVaultItem.tryMultiPlace}：它是 private 的，而且内部
 * {@code ItemVaultBlock.isVault(...)} 只认 {@code create:item_vault}，对我们的方块一律 false。
 */
public class VaultBlockItem extends ItemVaultItem {

    public VaultBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        InteractionResult result = super.place(context);
        if (!result.consumesAction()) {
            return result;
        }
        tryMultiPlace(context);
        return result;
    }

    private void tryMultiPlace(BlockPlaceContext context) {
        Player player = context.getPlayer();
        if (player == null || player.isShiftKeyDown()) {
            return;
        }
        List<BlockPos> targets = computeMultiPlaceTargets(
            context.getLevel(), context.getClickedPos(), context.getClickedFace(), context.getItemInHand()
        );
        if (targets.isEmpty()) {
            return;
        }
        if (!player.isCreative() && context.getItemInHand().getCount() < targets.size()) {
            return;
        }

        for (BlockPos target : targets) {
            BlockPlaceContext at = BlockPlaceContext.at(context, target, context.getClickedFace());
            player.getPersistentData().putBoolean("SilenceVaultSound", true);
            // 调父类（ItemVaultItem）的 place，绕开本类的多放逻辑，避免递归。
            super.place(at);
            player.getPersistentData().remove("SilenceVaultSound");
        }
    }

    /**
     * 计算"贴着这个端面再铺一整层"的目标位置。不满足条件返回空表。
     *
     * <p>条件与 Create 原版一致：被点击的是我们的保险库、多方块截面已经是 2 或 3、点击面沿长轴、
     * 且新方块正好落在端面那一层；多一条我们自己的：**已经到变体的最大长度就不再铺**，
     * 否则新的一层连不进去、会变成一个独立的单方块。
     */
    public static List<BlockPos> computeMultiPlaceTargets(Level level, BlockPos pos, Direction face, ItemStack stack) {
        if (!(stack.getItem() instanceof VaultBlockItem item)
            || !(item.getBlock() instanceof VaultBlock vaultBlock)) {
            return List.of();
        }
        BlockPos placedOnPos = pos.relative(face.getOpposite());
        BlockState placedOnState = level.getBlockState(placedOnPos);
        if (!(placedOnState.getBlock() instanceof VaultBlock)) {
            return List.of();
        }

        VaultBlockEntity part = ConnectivityHandler.partAt(
            AllVaults.blockEntityType(vaultBlock.variant()), level, placedOnPos
        );
        if (part == null || !(part.getControllerBE() instanceof VaultBlockEntity controller)) {
            return List.of();
        }
        int width = controller.getWidth();
        if (width <= 1) {
            return List.of();
        }

        Axis axis = VaultBlock.axisOf(placedOnState);
        if (axis == null || face.getAxis() != axis) {
            return List.of();
        }
        if (controller.getHeight() >= controller.getMaxLength(axis, width)) {
            return List.of();
        }

        Direction vaultFacing = Direction.fromAxisAndDirection(axis, AxisDirection.POSITIVE);
        BlockPos startPos = face == vaultFacing.getOpposite()
            ? controller.getBlockPos().relative(vaultFacing.getOpposite())
            : controller.getBlockPos().relative(vaultFacing, controller.getHeight());
        if (coordinate(startPos, axis) != coordinate(pos, axis)) {
            return List.of();
        }

        List<BlockPos> targets = new ArrayList<>(width * width);
        for (int a = 0; a < width; a++) {
            for (int b = 0; b < width; b++) {
                BlockPos target = axis == Axis.X ? startPos.offset(0, a, b) : startPos.offset(a, b, 0);
                BlockState state = level.getBlockState(target);
                if (state.getBlock() instanceof VaultBlock) {
                    continue;
                }
                if (!state.canBeReplaced()) {
                    return List.of();
                }
                targets.add(target);
            }
        }
        return targets;
    }

    private static int coordinate(BlockPos pos, Axis axis) {
        return switch (axis) {
            case X -> pos.getX();
            case Y -> pos.getY();
            case Z -> pos.getZ();
        };
    }

    @Override
    protected boolean updateCustomBlockEntityTag(BlockPos pos, Level level, Player player, ItemStack stack,
                                                 BlockState state) {
        CustomData data = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        if (data != null) {
            CompoundTag tag = data.copyTag();
            // 连接信息必须清掉；VaultId / CreativeSnapshot 留着给方块实体判断"从快照复制"。
            tag.remove("Size");
            tag.remove("Length");
            tag.remove("Controller");
            tag.remove("LastKnownPos");
            BlockEntity.addEntityType(tag, ((com.simibubi.create.foundation.block.IBE<?>) getBlock()).getBlockEntityType());
            stack.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(tag));
        }
        return super.updateCustomBlockEntityTag(pos, level, player, stack, state);
    }
}
