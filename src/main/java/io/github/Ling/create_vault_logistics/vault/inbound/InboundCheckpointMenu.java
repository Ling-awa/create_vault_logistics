package io.github.Ling.create_vault_logistics.vault.inbound;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.content.logistics.filter.FilterItem;
import com.simibubi.create.foundation.gui.menu.MenuBase;

import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;
import io.github.Ling.create_vault_logistics.vault.compat.ccb.GasCompatLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

/** 检查站配置界面：地址列表 + 当前地址的过滤槽。 */
public class InboundCheckpointMenu extends MenuBase<InboundCheckpointBlockEntity> {

    public boolean slotsActive;
    public ItemStackHandler proxyInventory;
    /** Staging address is configured on the checkpoint itself, not on the station screen. */
    public String stagingAddress;
    private List<AddressView> clientAddresses;

    public record AddressView(String address, ItemStack filter, int maxWorkers, ItemStack icon,
                              java.util.Set<InboundNetwork.ConflictReason> conflicts) {
    }

    public List<AddressView> clientAddresses() {
        return clientAddresses == null ? List.of() : List.copyOf(clientAddresses);
    }

    public InboundCheckpointMenu(MenuType<?> type, int id, Inventory inv, RegistryFriendlyByteBuf data) {
        super(type, id, inv, data);
    }

    public InboundCheckpointMenu(MenuType<?> type, int id, Inventory inv, InboundCheckpointBlockEntity checkpoint) {
        super(type, id, inv, checkpoint);
    }

    @Override
    protected void initAndReadInventory(InboundCheckpointBlockEntity checkpoint) {
        proxyInventory = new ItemStackHandler(1);
        // 服务端保持槽位可用；客户端 Screen 打开时再把它设为 false，编辑时设回 true。
        slotsActive = true;
        if (checkpoint != null && checkpoint.getLevel() instanceof ServerLevel) {
            stagingAddress = checkpoint.stagingAddress();
        }
    }

    @Override
    protected InboundCheckpointBlockEntity createOnClient(RegistryFriendlyByteBuf data) {
        BlockPos pos = data.readBlockPos();
        stagingAddress = data.readUtf();
        int count = data.readVarInt();
        List<AddressView> views = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String address = data.readUtf();
            ItemStack filter = ItemStack.OPTIONAL_STREAM_CODEC.decode(data);
            int maxWorkers = data.readVarInt();
            ItemStack icon = ItemStack.OPTIONAL_STREAM_CODEC.decode(data);
            int conflictMask = data.readVarInt();
            views.add(new AddressView(address, filter, maxWorkers, icon,
                InboundNetwork.ConflictReason.fromMask(conflictMask)));
        }
        clientAddresses = List.copyOf(views);
        return Minecraft.getInstance().level.getBlockEntity(pos) instanceof InboundCheckpointBlockEntity checkpoint
            ? checkpoint : null;
    }

    @Override
    protected void addSlots() {
        addSlot(new FilterSlot(proxyInventory, 0, 16, 24));
        addPlayerSlots(18, 106);
    }

    @Override
    protected void saveData(InboundCheckpointBlockEntity checkpoint) {
    }

    @Override
    protected Slot createPlayerSlot(Inventory inventory, int index, int x, int y) {
        return new InactiveSlot(inventory, index, x, y);
    }

    @Override
    public boolean stillValid(Player player) {
        return contentHolder != null && !contentHolder.isRemoved()
            && player.canInteractWithBlock(contentHolder.getBlockPos(), 4);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = getSlot(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        boolean success;
        if (index == 0) {
            success = !moveItemStackTo(stack, 1, slots.size(), true);
        } else {
            success = !moveItemStackTo(stack, 0, 1, false);
        }
        return success ? ItemStack.EMPTY : stack;
    }

    private class InactiveSlot extends Slot {
        InactiveSlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean isActive() {
            return slotsActive;
        }
    }

    private class FilterSlot extends SlotItemHandler {
        FilterSlot(IItemHandler handler, int index, int x, int y) {
            super(handler, index, x, y);
        }

        @Override
        public boolean mayPlace(@NotNull ItemStack stack) {
            return stack.isEmpty() || stack.getItem() instanceof FilterItem
                || GasCompatLoader.isGasFilterItem(stack);
        }

        @Override
        public boolean isActive() {
            return slotsActive;
        }
    }
}
