package io.github.Ling.create_vault_logistics.vault.inbound;

import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBlockItem;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.entity.BlockEntity;

/** 发送端口物品：必须绑定物流网络频率才能放置。 */
public class SendPortBlockItem extends LogisticallyLinkedBlockItem {

    public SendPortBlockItem(net.minecraft.world.level.block.Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (networkFromStack(context.getItemInHand()) == null) {
            Player player = context.getPlayer();
            BlockEntity target = context.getLevel().getBlockEntity(context.getClickedPos());
            boolean clickedLink = target != null
                && com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour
                    .get(context.getLevel(), context.getClickedPos(), LogisticallyLinkedBehaviour.TYPE) != null;
            if (player != null && !player.isShiftKeyDown() && clickedLink) {
                return super.useOn(context);
            }
            if (player != null) {
                player.displayClientMessage(Component.translatable(
                    "create_vault_logistics.send_port.no_frequency"), true);
            }
            return InteractionResult.FAIL;
        }
        return super.useOn(context);
    }
}
