package io.github.Ling.create_vault_logistics.vault.network;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.inbound.InboundCheckpointBlockEntity;
import io.github.Ling.create_vault_logistics.vault.inbound.InboundCheckpointMenu;
import io.github.Ling.create_vault_logistics.vault.inbound.CheckpointAddressSettings;
import io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity;
import io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseMergeMode;
import io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseTask;
import io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseTaskSavedData;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 检查站/站点 UI 的保存包。 */
@EventBusSubscriber(modid = CreateVaultLogistics.MODID)
public final class InboundConfigNetwork {

    private static final double MAX_DISTANCE_SQR = 8 * 8;

    private InboundConfigNetwork() {
    }

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(CheckpointConfigPayload.TYPE, CheckpointConfigPayload.STREAM_CODEC,
            InboundConfigNetwork::handleCheckpoint);
        registrar.playToServer(FilterEditPayload.TYPE, FilterEditPayload.STREAM_CODEC,
            InboundConfigNetwork::handleFilterEdit);
        registrar.playToServer(StationAddressPayload.TYPE, StationAddressPayload.STREAM_CODEC,
            InboundConfigNetwork::handleStation);
        registrar.playToServer(SortingConfigPayload.TYPE, SortingConfigPayload.STREAM_CODEC,
            InboundConfigNetwork::handleSorting);
        registrar.playToServer(WarehouseTaskConfigPayload.TYPE, WarehouseTaskConfigPayload.STREAM_CODEC,
            InboundConfigNetwork::handleWarehouseTask);
        registrar.playToServer(WarehouseTaskSettingsPayload.TYPE,
            WarehouseTaskSettingsPayload.STREAM_CODEC,
            InboundConfigNetwork::handleWarehouseTaskSettings);
        registrar.playToServer(CreateWarehouseTaskPayload.TYPE, CreateWarehouseTaskPayload.STREAM_CODEC,
            InboundConfigNetwork::handleCreateWarehouseTask);
        registrar.playToServer(DeleteWarehouseTaskPayload.TYPE, DeleteWarehouseTaskPayload.STREAM_CODEC,
            InboundConfigNetwork::handleDeleteWarehouseTask);
        registrar.playToServer(WarehouseTaskListRequestPayload.TYPE,
            WarehouseTaskListRequestPayload.STREAM_CODEC,
            InboundConfigNetwork::handleWarehouseTaskListRequest);
        registrar.playToClient(WarehouseTaskListPayload.TYPE, WarehouseTaskListPayload.STREAM_CODEC,
            InboundConfigNetwork::handleWarehouseTaskList);
    }

    private static void handleCheckpoint(CheckpointConfigPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            ServerLevel level = player.serverLevel();
            if (player.getEyePosition().distanceToSqr(Vec3.atCenterOf(payload.pos())) > MAX_DISTANCE_SQR) {
                return;
            }
            if (!(level.getBlockEntity(payload.pos()) instanceof InboundCheckpointBlockEntity checkpoint)) {
                return;
            }
            ListTag list = payload.config().getList("Addresses", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entry = list.getCompound(i);
                String address = entry.getString("Address");
                if (address.isBlank()) {
                    continue;
                }
                CheckpointAddressSettings old = checkpoint.addressSettings(address);
                ItemStack filter = ItemStack.parseOptional(level.registryAccess(), entry.getCompound("Filter"));
                int maxWorkers = entry.contains("MaxWorkers") ? entry.getInt("MaxWorkers") : old.maxWorkers();
                checkpoint.setAddressSettings(address, new CheckpointAddressSettings(
                    0, Math.max(1, maxWorkers), filter, old.enabled(), entry.getInt("Order")));
            }
            checkpoint.sync();
        });
    }

    private static void handleFilterEdit(FilterEditPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            ServerLevel level = player.serverLevel();
            if (player.getEyePosition().distanceToSqr(Vec3.atCenterOf(payload.pos())) > MAX_DISTANCE_SQR) {
                return;
            }
            if (!(level.getBlockEntity(payload.pos()) instanceof InboundCheckpointBlockEntity checkpoint)) {
                return;
            }
            if (!(player.containerMenu instanceof InboundCheckpointMenu menu)
                || menu.contentHolder != checkpoint || menu.proxyInventory == null) {
                return;
            }
            // The filter slot is a ghost slot; keep the server-side proxy in sync with
            // the address being edited. Without this, taking a previously saved filter
            // only removes the client-side copy and the item vanishes.
            ItemStack filter = payload.address() == null || payload.address().isBlank()
                ? ItemStack.EMPTY
                : checkpoint.addressSettings(payload.address()).filter().copy();
            menu.proxyInventory.setStackInSlot(0, filter);
            menu.slotsActive = true;
            menu.broadcastChanges();
        });
    }

    private static void handleSorting(SortingConfigPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            ServerLevel level = player.serverLevel();
            if (player.getEyePosition().distanceToSqr(Vec3.atCenterOf(payload.pos())) > MAX_DISTANCE_SQR) {
                return;
            }
            if (!(level.getBlockEntity(payload.pos()) instanceof InboundCheckpointBlockEntity checkpoint)) {
                return;
            }
            checkpoint.setSortingSettings(payload.arrivalLower(), payload.arrivalUpper(),
                payload.packagesLower(), payload.packagesUpper(),
                payload.groupsLower(), payload.groupsUpper());
            checkpoint.sync();
        });
    }

    private static void handleWarehouseTask(WarehouseTaskConfigPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            ServerLevel level = player.serverLevel();
            if (player.getEyePosition().distanceToSqr(Vec3.atCenterOf(payload.pos())) > MAX_DISTANCE_SQR) {
                return;
            }
            if (!(level.getBlockEntity(payload.pos()) instanceof InboundCheckpointBlockEntity checkpoint)) {
                return;
            }
            checkpoint.setStagingAddress(payload.stagingAddress());
            checkpoint.sync();
        });
    }

    private static void handleWarehouseTaskSettings(WarehouseTaskSettingsPayload payload,
                                                    IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            ServerLevel level = player.serverLevel();
            if (player.getEyePosition().distanceToSqr(Vec3.atCenterOf(payload.pos())) > MAX_DISTANCE_SQR) {
                return;
            }
            if (!(level.getBlockEntity(payload.pos()) instanceof InboundCheckpointBlockEntity checkpoint)) {
                return;
            }
            checkpoint.setTaskDefaults(payload.modeId(), payload.sturdyThreshold(),
                payload.brassThreshold(), payload.maxInFlight());
        });
    }

    private static void handleCreateWarehouseTask(CreateWarehouseTaskPayload payload,
                                                  IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            ServerLevel level = player.serverLevel();
            if (player.getEyePosition().distanceToSqr(Vec3.atCenterOf(payload.pos())) > MAX_DISTANCE_SQR) {
                return;
            }
            if (!(level.getBlockEntity(payload.pos()) instanceof InboundCheckpointBlockEntity checkpoint)) {
                return;
            }
            checkpoint.setStagingAddress(payload.stagingAddress());
            if (payload.stagingAddress().isBlank()) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "create_vault_logistics.task.no_staging"), true);
                checkpoint.sync();
                return;
            }
            WarehouseMergeMode mode = WarehouseMergeMode.byId(payload.modeId()).orElse(null);
            if (mode == null) {
                return;
            }
            checkpoint.setTaskDefaults(payload.modeId(), payload.sturdyThreshold(),
                payload.brassThreshold(), payload.maxInFlight());
            var task = WarehouseTaskSavedData.get(level).create(
                level, checkpoint, mode, payload.sturdyThreshold(),
                payload.brassThreshold(), payload.maxInFlight());
            if (task == null) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "create_vault_logistics.task.limit"), true);
            } else {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "create_vault_logistics.task.created",
                    net.minecraft.network.chat.Component.translatable(mode.translationKey())), true);
            }
            checkpoint.sync();
            player.closeContainer();
        });
    }

    private static void handleDeleteWarehouseTask(DeleteWarehouseTaskPayload payload,
                                                  IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            ServerLevel level = player.serverLevel();
            if (player.getEyePosition().distanceToSqr(Vec3.atCenterOf(payload.pos())) > MAX_DISTANCE_SQR) {
                return;
            }
            if (!(level.getBlockEntity(payload.pos()) instanceof InboundCheckpointBlockEntity checkpoint)) {
                return;
            }
            if (WarehouseTaskSavedData.get(level).delete(checkpoint.getBlockPos(), payload.taskId())) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "create_vault_logistics.task.deleted"), true);
            }
            player.closeContainer();
        });
    }

    private static void handleWarehouseTaskListRequest(WarehouseTaskListRequestPayload payload,
                                                       IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            ServerLevel level = player.serverLevel();
            if (player.getEyePosition().distanceToSqr(Vec3.atCenterOf(payload.pos())) > MAX_DISTANCE_SQR) {
                return;
            }
            if (!(level.getBlockEntity(payload.pos()) instanceof InboundCheckpointBlockEntity)) {
                return;
            }
            PacketDistributor.sendToPlayer(player,
                new WarehouseTaskListPayload(payload.pos(), taskListTag(level, payload.pos())));
        });
    }

    private static CompoundTag taskListTag(ServerLevel level, BlockPos pos) {
        ListTag list = new ListTag();
        for (WarehouseTask task : WarehouseTaskSavedData.get(level).tasksAt(pos)) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Id", task.id());
            entry.putString("Mode", task.mergeMode().id());
            entry.putInt("Sturdy", task.sturdyThreshold());
            entry.putInt("Brass", task.brassThreshold());
            entry.putInt("Max", task.maxInFlight());
            entry.putString("State", task.state().name());
            entry.putString("Staging", task.stagingAddress());
            list.add(entry);
        }
        CompoundTag tasks = new CompoundTag();
        tasks.put("Tasks", list);
        return tasks;
    }

    private static void handleWarehouseTaskList(WarehouseTaskListPayload payload,
                                                IPayloadContext context) {
        context.enqueueWork(() -> {
            // Reflection keeps this common class free of client-only types; on a
            // dedicated server the class is absent and the payload is never handled.
            try {
                Class<?> handler = Class.forName(
                    "io.github.Ling.create_vault_logistics.vault.client.WarehouseTaskClientHandler");
                handler.getMethod("handle", WarehouseTaskListPayload.class)
                    .invoke(null, payload);
            } catch (ReflectiveOperationException ignored) {
                // Client UI is absent or closing; nothing to refresh.
            }
        });
    }

    private static void handleStation(StationAddressPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            ServerLevel level = player.serverLevel();
            if (player.getEyePosition().distanceToSqr(Vec3.atCenterOf(payload.pos())) > MAX_DISTANCE_SQR) {
                return;
            }
            if (!(level.getBlockEntity(payload.pos()) instanceof WarehouseStationBlockEntity station)) {
                return;
            }
            station.setAddress(payload.address());
        });
    }

    public record SortingConfigPayload(BlockPos pos, int arrivalLower, int arrivalUpper,
                                       int packagesLower, int packagesUpper,
                                       int groupsLower, int groupsUpper) implements CustomPacketPayload {
        public static final Type<SortingConfigPayload> TYPE =
            new Type<>(CreateVaultLogistics.asResource("sorting_config"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SortingConfigPayload> STREAM_CODEC =
            StreamCodec.of((buffer, payload) -> {
                buffer.writeBlockPos(payload.pos());
                buffer.writeVarInt(payload.arrivalLower());
                buffer.writeVarInt(payload.arrivalUpper());
                buffer.writeVarInt(payload.packagesLower());
                buffer.writeVarInt(payload.packagesUpper());
                buffer.writeVarInt(payload.groupsLower());
                buffer.writeVarInt(payload.groupsUpper());
            }, buffer -> new SortingConfigPayload(
                buffer.readBlockPos(), buffer.readVarInt(), buffer.readVarInt(),
                buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record WarehouseTaskConfigPayload(BlockPos pos,
                                             String stagingAddress) implements CustomPacketPayload {
        public static final Type<WarehouseTaskConfigPayload> TYPE =
            new Type<>(CreateVaultLogistics.asResource("warehouse_task_config"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WarehouseTaskConfigPayload> STREAM_CODEC =
            StreamCodec.composite(
                BlockPos.STREAM_CODEC, WarehouseTaskConfigPayload::pos,
                ByteBufCodecs.STRING_UTF8, WarehouseTaskConfigPayload::stagingAddress,
                WarehouseTaskConfigPayload::new
            );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record WarehouseTaskSettingsPayload(BlockPos pos, String modeId, int sturdyThreshold,
                                               int brassThreshold, int maxInFlight)
        implements CustomPacketPayload {
        public static final Type<WarehouseTaskSettingsPayload> TYPE =
            new Type<>(CreateVaultLogistics.asResource("warehouse_task_settings"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WarehouseTaskSettingsPayload> STREAM_CODEC =
            StreamCodec.composite(
                BlockPos.STREAM_CODEC, WarehouseTaskSettingsPayload::pos,
                ByteBufCodecs.STRING_UTF8, WarehouseTaskSettingsPayload::modeId,
                ByteBufCodecs.VAR_INT, WarehouseTaskSettingsPayload::sturdyThreshold,
                ByteBufCodecs.VAR_INT, WarehouseTaskSettingsPayload::brassThreshold,
                ByteBufCodecs.VAR_INT, WarehouseTaskSettingsPayload::maxInFlight,
                WarehouseTaskSettingsPayload::new
            );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record CreateWarehouseTaskPayload(BlockPos pos, String modeId, int sturdyThreshold,
                                             int brassThreshold, int maxInFlight,
                                             String stagingAddress) implements CustomPacketPayload {
        public static final Type<CreateWarehouseTaskPayload> TYPE =
            new Type<>(CreateVaultLogistics.asResource("warehouse_task_create"));
        public static final StreamCodec<RegistryFriendlyByteBuf, CreateWarehouseTaskPayload> STREAM_CODEC =
            StreamCodec.composite(
                BlockPos.STREAM_CODEC, CreateWarehouseTaskPayload::pos,
                ByteBufCodecs.STRING_UTF8, CreateWarehouseTaskPayload::modeId,
                ByteBufCodecs.VAR_INT, CreateWarehouseTaskPayload::sturdyThreshold,
                ByteBufCodecs.VAR_INT, CreateWarehouseTaskPayload::brassThreshold,
                ByteBufCodecs.VAR_INT, CreateWarehouseTaskPayload::maxInFlight,
                ByteBufCodecs.STRING_UTF8, CreateWarehouseTaskPayload::stagingAddress,
                CreateWarehouseTaskPayload::new
            );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record DeleteWarehouseTaskPayload(BlockPos pos, java.util.UUID taskId)
        implements CustomPacketPayload {
        public static final Type<DeleteWarehouseTaskPayload> TYPE =
            new Type<>(CreateVaultLogistics.asResource("warehouse_task_delete"));
        public static final StreamCodec<RegistryFriendlyByteBuf, DeleteWarehouseTaskPayload> STREAM_CODEC =
            StreamCodec.of((buffer, payload) -> {
                buffer.writeBlockPos(payload.pos());
                buffer.writeUUID(payload.taskId());
            }, buffer -> new DeleteWarehouseTaskPayload(buffer.readBlockPos(), buffer.readUUID()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record WarehouseTaskListRequestPayload(BlockPos pos) implements CustomPacketPayload {
        public static final Type<WarehouseTaskListRequestPayload> TYPE =
            new Type<>(CreateVaultLogistics.asResource("warehouse_task_list_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WarehouseTaskListRequestPayload> STREAM_CODEC =
            StreamCodec.composite(
                BlockPos.STREAM_CODEC, WarehouseTaskListRequestPayload::pos,
                WarehouseTaskListRequestPayload::new
            );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record WarehouseTaskListPayload(BlockPos pos, CompoundTag tasks) implements CustomPacketPayload {
        public static final Type<WarehouseTaskListPayload> TYPE =
            new Type<>(CreateVaultLogistics.asResource("warehouse_task_list"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WarehouseTaskListPayload> STREAM_CODEC =
            StreamCodec.composite(
                BlockPos.STREAM_CODEC, WarehouseTaskListPayload::pos,
                ByteBufCodecs.COMPOUND_TAG, WarehouseTaskListPayload::tasks,
                WarehouseTaskListPayload::new
            );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record FilterEditPayload(BlockPos pos, String address) implements CustomPacketPayload {
        public static final Type<FilterEditPayload> TYPE =
            new Type<>(CreateVaultLogistics.asResource("filter_edit"));
        public static final StreamCodec<RegistryFriendlyByteBuf, FilterEditPayload> STREAM_CODEC =
            StreamCodec.composite(
                BlockPos.STREAM_CODEC, FilterEditPayload::pos,
                ByteBufCodecs.STRING_UTF8, FilterEditPayload::address,
                FilterEditPayload::new
            );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record CheckpointConfigPayload(BlockPos pos, CompoundTag config) implements CustomPacketPayload {
        public static final Type<CheckpointConfigPayload> TYPE =
            new Type<>(CreateVaultLogistics.asResource("inbound_checkpoint_config"));
        public static final StreamCodec<RegistryFriendlyByteBuf, CheckpointConfigPayload> STREAM_CODEC =
            StreamCodec.composite(
                BlockPos.STREAM_CODEC, CheckpointConfigPayload::pos,
                ByteBufCodecs.COMPOUND_TAG, CheckpointConfigPayload::config,
                CheckpointConfigPayload::new
            );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record StationAddressPayload(BlockPos pos, String address) implements CustomPacketPayload {
        public static final Type<StationAddressPayload> TYPE =
            new Type<>(CreateVaultLogistics.asResource("warehouse_station_address"));
        public static final StreamCodec<RegistryFriendlyByteBuf, StationAddressPayload> STREAM_CODEC =
            StreamCodec.composite(
                BlockPos.STREAM_CODEC, StationAddressPayload::pos,
                ByteBufCodecs.STRING_UTF8, StationAddressPayload::address,
                StationAddressPayload::new
            );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
