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

    public static void openSorting(Player player, InboundCheckpointBlockEntity checkpoint) {
        checkpoint.sync();
        player.openMenu(new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return Component.translatable("create_varied_vaults.gui.sorting_title");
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
        io.github.Ling.create_varied_vaults.CreateVariedVaults.LOGGER.info(
            "[tasks] server open checkpoint={} staging='{}'",
            checkpoint.getBlockPos(), checkpoint.stagingAddress());
        player.openMenu(new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return Component.translatable("create_varied_vaults.gui.tasks_title");
            }

            @Override
            public AbstractContainerMenu createMenu(int id, Inventory inventory, Player p) {
                return new WarehouseTaskMenu(AllVaults.WAREHOUSE_TASK_MENU.get(), id, inventory, checkpoint);
            }

            @Override
            public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
                buffer.writeBlockPos(checkpoint.getBlockPos());
                java.util.List<io.github.Ling.create_varied_vaults.vault.warehouse.WarehouseTask> tasks =
                    java.util.List.of();
                if (checkpoint.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
                    tasks = io.github.Ling.create_varied_vaults.vault.warehouse.WarehouseTaskSavedData
                        .get(level).tasksAt(checkpoint.getBlockPos());
                }
                String staging = checkpoint.stagingAddress();
                if (staging.isBlank()) {
                    // A task already contains a staging snapshot; use it as a fallback when
                    // the checkpoint field was not loaded/synced.
                    for (int i = tasks.size() - 1; i >= 0; i--) {
                        String taskStaging = tasks.get(i).stagingAddress();
                        if (!taskStaging.isBlank()) {
                            staging = taskStaging;
                            break;
                        }
                    }
                }
                buffer.writeUtf(staging);
                buffer.writeVarInt(tasks.size());
                for (var task : tasks) {
                    buffer.writeUUID(task.id());
                    buffer.writeUtf(task.type().id());
                    buffer.writeVarInt(task.threshold());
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
