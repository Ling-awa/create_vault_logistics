package io.github.Ling.create_varied_vaults.vault.inbound;

import io.github.Ling.create_varied_vaults.vault.registry.AllVaults;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** 打开检查站/站点配置界面；额外数据只写 BlockPos。 */
public final class InboundMenus {

    private InboundMenus() {
    }

    public static void openCheckpoint(Player player, InboundCheckpointBlockEntity checkpoint) {
        checkpoint.sync();
        player.openMenu(new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return Component.translatable("block.create_varied_vaults.inbound_checkpoint");
            }

            @Override
            public AbstractContainerMenu createMenu(int id, Inventory inventory, Player p) {
                return new InboundCheckpointMenu(AllVaults.INBOUND_CHECKPOINT_MENU.get(), id, inventory, checkpoint);
            }

            @Override
            public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
                buffer.writeBlockPos(checkpoint.getBlockPos());
                java.util.List<String> addresses = checkpoint.addresses();
                buffer.writeVarInt(addresses.size());
                for (String address : addresses) {
                    buffer.writeUtf(address);
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer,
                        checkpoint.addressSettings(address).filter());
                    buffer.writeVarInt(checkpoint.addressSettings(address).maxWorkers());
                }
            }
        });
    }

    public static void openManager(Player player, WarehouseManagerBlockEntity manager) {
        java.util.List<WarehouseManagerMenu.BindingView> views = manager.views();
        player.openMenu(new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return Component.translatable("block.create_varied_vaults.warehouse_manager");
            }

            @Override
            public AbstractContainerMenu createMenu(int id, Inventory inventory, Player p) {
                return new WarehouseManagerMenu(AllVaults.WAREHOUSE_MANAGER_MENU.get(), id, inventory, manager);
            }

            @Override
            public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
                buffer.writeBlockPos(manager.getBlockPos());
                buffer.writeVarInt(views.size());
                for (WarehouseManagerMenu.BindingView view : views) {
                    buffer.writeUtf(view.address());
                    buffer.writeBlockPos(view.containerPos());
                    buffer.writeVarInt(view.status().ordinal());
                    buffer.writeVarInt(view.packagerCount());
                    buffer.writeVarInt(view.stock().size());
                    for (ItemStack stack : view.stock()) {
                        ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, stack);
                    }
                }
            }
        });
    }

    public static void openStation(Player player, WarehouseStationBlockEntity station) {
        station.setChanged();
        if (station.getLevel() != null) {
            station.getLevel().sendBlockUpdated(station.getBlockPos(), station.getBlockState(),
                station.getBlockState(), 3);
        }
        player.openMenu(new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return Component.translatable("block.create_varied_vaults.warehouse_station");
            }

            @Override
            public AbstractContainerMenu createMenu(int id, Inventory inventory, Player p) {
                return new InboundStationMenu(AllVaults.WAREHOUSE_STATION_MENU.get(), id, inventory, station);
            }

            @Override
            public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
                buffer.writeBlockPos(station.getBlockPos());
                buffer.writeUtf(station.address());
            }
        });
    }
}
