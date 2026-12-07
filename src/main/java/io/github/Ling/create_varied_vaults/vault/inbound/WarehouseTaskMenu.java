package io.github.Ling.create_varied_vaults.vault.inbound;

import com.simibubi.create.foundation.gui.menu.MenuBase;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

/**
 * 仓储管理员（检查站旁的烈焰人/坐骑）打开的整理任务界面。
 *
 * <p>这个界面与检查站方块的整理阈值界面分开：这里管 staging 和后续任务，
 * 检查站方块潜行右键仍然只改排序阈值。
 */
public class WarehouseTaskMenu extends MenuBase<InboundCheckpointBlockEntity> {

    public String stagingAddress = "";

    public WarehouseTaskMenu(MenuType<?> type, int id, Inventory inv, RegistryFriendlyByteBuf data) {
        super(type, id, inv, data);
    }

    public WarehouseTaskMenu(MenuType<?> type, int id, Inventory inv,
                             InboundCheckpointBlockEntity checkpoint) {
        super(type, id, inv, checkpoint);
    }

    @Override
    protected void initAndReadInventory(InboundCheckpointBlockEntity checkpoint) {
        stagingAddress = checkpoint.stagingAddress();
    }

    @Override
    protected InboundCheckpointBlockEntity createOnClient(RegistryFriendlyByteBuf data) {
        BlockPos pos = data.readBlockPos();
        stagingAddress = data.readUtf();
        return Minecraft.getInstance().level.getBlockEntity(pos) instanceof InboundCheckpointBlockEntity checkpoint
            ? checkpoint : null;
    }

    @Override
    protected void addSlots() {
    }

    @Override
    protected void saveData(InboundCheckpointBlockEntity checkpoint) {
    }

    @Override
    public boolean stillValid(Player player) {
        return contentHolder != null && !contentHolder.isRemoved()
            && player.canInteractWithBlock(contentHolder.getBlockPos(), 4);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
