package io.github.Ling.create_vault_logistics.vault.inbound;

import com.simibubi.create.foundation.gui.menu.MenuBase;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

/** 仓库站点配置界面：只编辑地址，没有物品槽。 */
public class InboundStationMenu extends MenuBase<WarehouseStationBlockEntity> {

    private String initialAddress;
    private ItemStack icon;
    private List<String> occupiedAddresses;

    public String initialAddress() {
        return initialAddress == null ? "" : initialAddress;
    }

    public List<String> occupiedAddresses() {
        return occupiedAddresses == null ? List.of() : occupiedAddresses;
    }

    public ItemStack icon() {
        if (icon != null && !icon.isEmpty()) {
            return icon;
        }
        return contentHolder == null ? ItemStack.EMPTY : contentHolder.icon();
    }

    public InboundStationMenu(MenuType<?> type, int id, Inventory inv, RegistryFriendlyByteBuf data) {
        super(type, id, inv, data);
    }

    public InboundStationMenu(MenuType<?> type, int id, Inventory inv, WarehouseStationBlockEntity station,
                              List<String> occupiedAddresses) {
        super(type, id, inv, station);
        this.occupiedAddresses = List.copyOf(occupiedAddresses);
    }

    @Override
    protected void initAndReadInventory(WarehouseStationBlockEntity station) {
    }

    @Override
    protected WarehouseStationBlockEntity createOnClient(RegistryFriendlyByteBuf data) {
        BlockPos pos = data.readBlockPos();
        initialAddress = data.readUtf();
        icon = ItemStack.OPTIONAL_STREAM_CODEC.decode(data);
        int count = data.readVarInt();
        List<String> occupied = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            occupied.add(data.readUtf());
        }
        occupiedAddresses = List.copyOf(occupied);
        return Minecraft.getInstance().level.getBlockEntity(pos) instanceof WarehouseStationBlockEntity station
            ? station : null;
    }

    @Override
    protected void addSlots() {
    }

    @Override
    protected void saveData(WarehouseStationBlockEntity station) {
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
