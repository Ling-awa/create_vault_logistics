package io.github.Ling.create_vault_logistics.vault.inbound;

import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBlockItem;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 仓库站点物品：必须先在物流网络（例如 Stock Link）上绑定频率，才能放置。
 * 频率存储沿用 Create 的 {@code Freq} + BLOCK_ENTITY_DATA 机制。
 */
public class WarehouseStationBlockItem extends LogisticallyLinkedBlockItem {

    public WarehouseStationBlockItem(net.minecraft.world.level.block.Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        boolean client = context.getLevel().isClientSide;
        if (networkFromStack(context.getItemInHand()) == null) {
            Player player = context.getPlayer();
            BlockEntity target = context.getLevel().getBlockEntity(context.getClickedPos());
            boolean clickedLink = target != null
                && target.getLevel() != null
                && com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour
                    .get(context.getLevel(), context.getClickedPos(), LogisticallyLinkedBehaviour.TYPE) != null;
            if (player != null && !player.isShiftKeyDown() && clickedLink) {
                // Create's normal behavior: right-click a Stock Link to tune this item.
                return super.useOn(context);
            }
            if (!client && player != null) {
                player.displayClientMessage(Component.translatable(
                    "create_vault_logistics.station.no_frequency"), true);
            }
            return InteractionResult.FAIL;
        }
        if (client) {
            // Placement is server-authoritative. If the client predicts a placement that
            // getStateForPlacement() rejects (e.g. a second station on the same container),
            // the block briefly appears and is then removed by the server correction.
            return InteractionResult.SUCCESS;
        }
        if (WarehouseStationBlockEntity.hasStationOn(context.getLevel(), context.getClickedPos())) {
            Player player = context.getPlayer();
            if (player != null) {
                player.displayClientMessage(Component.translatable(
                    "create_vault_logistics.station.container_occupied"), true);
            }
            return InteractionResult.FAIL;
        }
        return super.useOn(context);
    }
}
