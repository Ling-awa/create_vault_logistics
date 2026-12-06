package io.github.Ling.create_varied_vaults.vault.inbound;

import java.util.List;

import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.foundation.gui.menu.MenuBase;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

/** 仓库管理员只读列表；具体下单下一步接。 */
public class WarehouseManagerMenu extends MenuBase<WarehouseManagerBlockEntity> {

    private List<BindingView> views;

    public record BindingView(String address, BlockPos containerPos, WarehouseBindingStatus status,
                              int packagerCount, List<ItemStack> stock) {
        public BindingView {
            stock = List.copyOf(stock);
        }
    }

    public List<BindingView> views() {
        return views == null ? List.of() : views;
    }

    public WarehouseManagerMenu(MenuType<?> type, int id, Inventory inv, RegistryFriendlyByteBuf data) {
        super(type, id, inv, data);
    }

    public WarehouseManagerMenu(MenuType<?> type, int id, Inventory inv, WarehouseManagerBlockEntity manager) {
        super(type, id, inv, manager);
    }

    @Override
    protected void initAndReadInventory(WarehouseManagerBlockEntity manager) {
    }

    @Override
    protected WarehouseManagerBlockEntity createOnClient(RegistryFriendlyByteBuf data) {
        BlockPos pos = data.readBlockPos();
        int count = data.readVarInt();
        java.util.List<BindingView> list = new java.util.ArrayList<>();
        for (int i = 0; i < count; i++) {
            String address = data.readUtf();
            BlockPos container = data.readBlockPos();
            int status = data.readVarInt();
            int packagers = data.readVarInt();
            int stockCount = data.readVarInt();
            java.util.List<ItemStack> stock = new java.util.ArrayList<>();
            for (int s = 0; s < stockCount; s++) {
                stock.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(data));
            }
            list.add(new BindingView(address, container,
                WarehouseBindingStatus.values()[Math.max(0, Math.min(status,
                    WarehouseBindingStatus.values().length - 1))], packagers, stock));
        }
        views = List.copyOf(list);
        return Minecraft.getInstance().level.getBlockEntity(pos) instanceof WarehouseManagerBlockEntity manager
            ? manager : null;
    }

    @Override
    protected void addSlots() {
    }

    @Override
    protected void saveData(WarehouseManagerBlockEntity manager) {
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
