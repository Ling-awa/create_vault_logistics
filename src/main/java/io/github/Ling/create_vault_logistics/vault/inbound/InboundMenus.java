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

    /** 仓储管理员（烈焰人/坐骑）专用：整理任务设置，与检查站排序阈值界面分开。 */
    public static void openTasks(Player player, InboundCheckpointBlockEntity checkpoint) {
        checkpoint.sync();
        player.openMenu(new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return Component.translatable("create_vault_logistics.gui.tasks_title");
            }

            @Override
            public AbstractContainerMenu createMenu(int id, Inventory inventory, Player p) {
                return new WarehouseTaskMenu(AllVaults.WAREHOUSE_TASK_MENU.get(), id, inventory, checkpoint);
            }

            @Override
            public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
                buffer.writeBlockPos(checkpoint.getBlockPos());
                buffer.writeUtf(checkpoint.stagingAddress());
                buffer.writeUtf(checkpoint.taskMergeMode().id());
                buffer.writeVarInt(checkpoint.taskSturdyThreshold());
                buffer.writeVarInt(checkpoint.taskBrassThreshold());
                buffer.writeVarInt(checkpoint.taskMaxInFlight());
                java.util.List<io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseTask> tasks =
                    java.util.List.of();
                if (checkpoint.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
                    tasks = io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseTaskSavedData
                        .get(level).tasksAt(checkpoint.getBlockPos());
                }
                buffer.writeVarInt(tasks.size());
                for (var task : tasks) {
                    buffer.writeUUID(task.id());
                    buffer.writeUtf(task.mergeMode().id());
                    buffer.writeVarInt(task.sturdyThreshold());
                    buffer.writeVarInt(task.brassThreshold());
                    buffer.writeVarInt(task.maxInFlight());
                    buffer.writeUtf(task.state().name());
                    buffer.writeUtf(task.stagingAddress());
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
                return Component.translatable("block.create_vault_logistics.warehouse_station");
            }

            @Override
            public AbstractContainerMenu createMenu(int id, Inventory inventory, Player p) {
                return new InboundStationMenu(AllVaults.WAREHOUSE_STATION_MENU.get(), id, inventory, station);
            }

            @Override
            public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
                buffer.writeBlockPos(station.getBlockPos());
                buffer.writeUtf(station.address());
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, station.icon());
            }
        });
    }
}
