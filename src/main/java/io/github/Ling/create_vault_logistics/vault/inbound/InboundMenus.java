package io.github.Ling.create_vault_logistics.vault.inbound;

import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;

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
                return Component.translatable("block.create_vault_logistics.inbound_checkpoint");
            }

            @Override
            public AbstractContainerMenu createMenu(int id, Inventory inventory, Player p) {
                return new InboundCheckpointMenu(AllVaults.INBOUND_CHECKPOINT_MENU.get(), id, inventory, checkpoint);
            }

            @Override
            public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
                buffer.writeBlockPos(checkpoint.getBlockPos());
                buffer.writeUtf(checkpoint.stagingAddress());
                java.util.List<String> addresses = checkpoint.addresses();
                buffer.writeVarInt(addresses.size());
                for (String address : addresses) {
                    buffer.writeUtf(address);
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer,
                        checkpoint.addressSettings(address).filter());
                    buffer.writeVarInt(checkpoint.addressSettings(address).maxWorkers());
                    WarehouseStationBlockEntity station =
                        InboundNetwork.station(checkpoint.getLevel(), checkpoint.frequency(), address);
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer,
                        station == null ? ItemStack.EMPTY : station.icon());
                    buffer.writeVarInt(InboundNetwork.ConflictReason.mask(
                        InboundNetwork.conflictsForAddress(checkpoint.getLevel(),
                            checkpoint.frequency(), address)));
                }
            }
        });
    }

    public static void openSorting(Player player, InboundCheckpointBlockEntity checkpoint) {
        checkpoint.sync();
        player.openMenu(new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return Component.translatable("create_vault_logistics.gui.sorting_title");
            }

            @Override
            public AbstractContainerMenu createMenu(int id, Inventory inventory, Player p) {
                return new SortingConfigMenu(AllVaults.SORTING_CONFIG_MENU.get(), id, inventory, checkpoint);
            }

            @Override
            public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
                buffer.writeBlockPos(checkpoint.getBlockPos());
                buffer.writeVarInt(checkpoint.sortArrivalLower());
                buffer.writeVarInt(checkpoint.sortArrivalUpper());
                buffer.writeVarInt(checkpoint.sortPackagesLower());
                buffer.writeVarInt(checkpoint.sortPackagesUpper());
                buffer.writeVarInt(checkpoint.sortGroupsLower());
                buffer.writeVarInt(checkpoint.sortGroupsUpper());
            }
        });
    }

    public static void openStation(Player player, WarehouseStationBlockEntity station) {
        station.setChanged();
        if (station.getLevel() != null) {
            station.getLevel().sendBlockUpdated(station.getBlockPos(), station.getBlockState(),
                station.getBlockState(), 3);
        }
        java.util.List<String> occupiedAddresses = station.getLevel()
            instanceof net.minecraft.server.level.ServerLevel level
            ? StationAddressCandidates.occupiedAddresses(level, station)
            : java.util.List.of();
        player.openMenu(new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return Component.translatable("block.create_vault_logistics.warehouse_station");
            }

            @Override
            public AbstractContainerMenu createMenu(int id, Inventory inventory, Player p) {
                return new InboundStationMenu(AllVaults.WAREHOUSE_STATION_MENU.get(), id, inventory,
                    station, occupiedAddresses);
            }

            @Override
            public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
                buffer.writeBlockPos(station.getBlockPos());
                buffer.writeUtf(station.address());
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, station.icon());
                buffer.writeVarInt(occupiedAddresses.size());
                for (String address : occupiedAddresses) {
                    buffer.writeUtf(address);
                }
            }
        });
    }
}
