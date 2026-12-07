package io.github.Ling.create_varied_vaults.vault.inbound;

import com.simibubi.create.foundation.gui.menu.MenuBase;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

/** 潜行右键管理员打开的整理阈值配置。 */
public class SortingConfigMenu extends MenuBase<InboundCheckpointBlockEntity> {

    public int arrivalLower;
    public int arrivalUpper;
    public int packagesLower;
    public int packagesUpper;
    public int groupsLower;
    public int groupsUpper;
    public String stagingAddress = "";

    public SortingConfigMenu(MenuType<?> type, int id, Inventory inv, RegistryFriendlyByteBuf data) {
        super(type, id, inv, data);
    }

    public SortingConfigMenu(MenuType<?> type, int id, Inventory inv, InboundCheckpointBlockEntity checkpoint) {
        super(type, id, inv, checkpoint);
    }

    @Override
    protected void initAndReadInventory(InboundCheckpointBlockEntity checkpoint) {
        arrivalLower = checkpoint.sortArrivalLower();
        arrivalUpper = checkpoint.sortArrivalUpper();
        packagesLower = checkpoint.sortPackagesLower();
        packagesUpper = checkpoint.sortPackagesUpper();
        groupsLower = checkpoint.sortGroupsLower();
        groupsUpper = checkpoint.sortGroupsUpper();
        stagingAddress = checkpoint.stagingAddress();
    }

    @Override
    protected InboundCheckpointBlockEntity createOnClient(RegistryFriendlyByteBuf data) {
        BlockPos pos = data.readBlockPos();
        arrivalLower = data.readVarInt();
        arrivalUpper = data.readVarInt();
        packagesLower = data.readVarInt();
        packagesUpper = data.readVarInt();
        groupsLower = data.readVarInt();
        groupsUpper = data.readVarInt();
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
