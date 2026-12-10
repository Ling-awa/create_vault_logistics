package io.github.Ling.create_vault_logistics.vault.command;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.simibubi.create.api.contraption.storage.fluid.MountedFluidStorage;
import com.simibubi.create.api.contraption.storage.item.MountedItemStorage;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.contraptions.MountedStorageManager;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.VaultVariant;
import io.github.Ling.create_vault_logistics.vault.VaultVariants;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.compat.mounted.VaultMountedFluidStorage;
import io.github.Ling.create_vault_logistics.vault.compat.mounted.VaultMountedItemStorage;
import io.github.Ling.create_vault_logistics.vault.data.VaultDataStore;
import io.github.Ling.create_vault_logistics.vault.data.VaultDataStores;
import io.github.Ling.create_vault_logistics.vault.data.VaultOwner;
import io.github.Ling.create_vault_logistics.vault.data.VaultRecord;
import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;
import io.github.Ling.create_vault_logistics.vault.inbound.InboundCheckpointBlockEntity;
import io.github.Ling.create_vault_logistics.vault.storage.VaultStorage;
import io.github.Ling.create_vault_logistics.vault.storage.VaultStorages;
import io.github.Ling.create_vault_logistics.vault.warehouse.ChainPackageIndex;
import io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseLedger;
import io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseSnapshot;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * 孤儿记录的人工清理入口（PLAN §10.16）。
 *
 * <pre>
 * /vaultlogistics records list             列出当前维度所有记录 + 状态（live / mounted / orphan / unknown）
 * /vaultlogistics records orphans [days]   只列候选孤儿（坐标已加载且没有对应方块、也没有被装置引用）
 * /vaultlogistics records delete &lt;uuid&gt;     明确删除一条记录（权限 2）
 * /vaultlogistics records restore &lt;uuid&gt; &lt;variant&gt;  在脚下放一个带内容的新保险库（权限 2）
 * /vaultlogistics records gc [days] [force] 清理候选孤儿：默认只删空记录，force 才删有内容的（权限 2）
 * /vaultlogistics inbound [pos]            检查站分拣诊断
 * /vaultlogistics inbound force [pos]      强制分拣一次
 * /vaultlogistics inbound log start|stop|status [pos]  启用/停止/查看检查站日志（权限 2）
 * </pre>
 *
 * <p><b>安全边界</b>：装置实体在区块里 → 能被扫描到（标 mounted，不动）；但"装配矿车物品"放在箱子/背包里时，
 * 世界上没有实体可查，grep 不到引用。因此 {@code gc} 默认只删空记录，有内容的必须显式 {@code force}；
 * {@code unknown}（owner 区块未加载）永远不碰。
 */
@EventBusSubscriber(modid = CreateVaultLogistics.MODID)
public final class VaultRecordsCommand {

    private VaultRecordsCommand() {
    }

    private enum Status {
        LIVE, MOUNTED, ORPHAN, UNKNOWN, OTHER_DIM
    }

    @SubscribeEvent
    static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("vaultlogistics")
            .then(Commands.literal("inbound")
                .executes(ctx -> debugInbound(ctx.getSource(), null))
                .then(Commands.literal("force")
                    .executes(ctx -> forceInbound(ctx.getSource(), null))
                    .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(ctx -> forceInbound(ctx.getSource(),
                            BlockPosArgument.getLoadedBlockPos(ctx, "pos")))))
                .then(Commands.literal("log")
                    .requires(source -> source.hasPermission(2))
                    .then(Commands.literal("start")
                        .executes(ctx -> startInboundLog(ctx.getSource(), null))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                            .executes(ctx -> startInboundLog(ctx.getSource(),
                                BlockPosArgument.getLoadedBlockPos(ctx, "pos")))))
                    .then(Commands.literal("stop")
                        .executes(ctx -> stopInboundLog(ctx.getSource(), null))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                            .executes(ctx -> stopInboundLog(ctx.getSource(),
                                BlockPosArgument.getLoadedBlockPos(ctx, "pos")))))
                    .then(Commands.literal("status")
                        .executes(ctx -> inboundLogStatus(ctx.getSource(), null))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                            .executes(ctx -> inboundLogStatus(ctx.getSource(),
                                BlockPosArgument.getLoadedBlockPos(ctx, "pos"))))))
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                    .executes(ctx -> debugInbound(ctx.getSource(),
                        BlockPosArgument.getLoadedBlockPos(ctx, "pos")))))
            .then(Commands.literal("warehouse")
                .executes(ctx -> listWarehouses(ctx.getSource(), null))
                .then(Commands.literal("audit")
                    .executes(ctx -> auditWarehouses(ctx.getSource())))
                .then(Commands.literal("packages")
                    .executes(ctx -> listChainPackages(ctx.getSource())))
                .then(Commands.literal("tasks")
                    .executes(ctx -> listWarehouseTasks(ctx.getSource())))
                .then(Commands.literal("simulate")
                    .executes(ctx -> simulateWarehouse(ctx.getSource())))
                .then(Commands.argument("address", StringArgumentType.greedyString())
                    .executes(ctx -> listWarehouses(ctx.getSource(),
                        StringArgumentType.getString(ctx, "address")))))
            .then(Commands.literal("records")
                .then(Commands.literal("list")
                    .executes(ctx -> list(ctx.getSource(), false, 0)))
                .then(Commands.literal("orphans")
                    .executes(ctx -> list(ctx.getSource(), true, 0))
                    .then(Commands.argument("days", IntegerArgumentType.integer(0))
                        .executes(ctx -> list(ctx.getSource(), true, IntegerArgumentType.getInteger(ctx, "days")))))
                .then(Commands.literal("delete")
                    .requires(source -> source.hasPermission(2))
                    .then(Commands.argument("uuid", UuidArgument.uuid())
                        .executes(ctx -> delete(ctx.getSource(), UuidArgument.getUuid(ctx, "uuid")))))
                .then(Commands.literal("restore")
                    .requires(source -> source.hasPermission(2))
                    .then(Commands.argument("uuid", UuidArgument.uuid())
                        .then(Commands.argument("variant", StringArgumentType.word())
                            .suggests((ctx, builder) ->
                                SharedSuggestionProvider.suggest(
                                    VaultVariants.ALL.stream().map(VaultVariant::id).toList(), builder))
                            .executes(ctx -> restore(ctx.getSource(),
                                UuidArgument.getUuid(ctx, "uuid"),
                                StringArgumentType.getString(ctx, "variant"))))))
                .then(Commands.literal("gc")
                    .requires(source -> source.hasPermission(2))
                    .executes(ctx -> gc(ctx.getSource(), 7, false))
                    .then(Commands.literal("force")
                        .executes(ctx -> gc(ctx.getSource(), 7, true)))
                    .then(Commands.argument("days", IntegerArgumentType.integer(0))
                        .executes(ctx -> gc(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "days"), false))
                        .then(Commands.literal("force")
                            .executes(ctx -> gc(ctx.getSource(),
                                IntegerArgumentType.getInteger(ctx, "days"), true)))))));
    }

    // ------------------------------------------------------------------ commands

    private static int debugInbound(CommandSourceStack source,
                                    @javax.annotation.Nullable BlockPos pos)
        throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerLevel level = source.getLevel();
        pos = checkpointTarget(source, pos);
        if (!(level.getBlockEntity(pos) instanceof InboundCheckpointBlockEntity checkpoint)) {
            source.sendFailure(Component.literal("No inbound checkpoint at " + pos));
            return 0;
        }
        for (String line : checkpoint.debugLines()) {
            source.sendSuccess(() -> Component.literal(line), false);
        }
        return 1;
    }

    private static int forceInbound(CommandSourceStack source,
                                    @javax.annotation.Nullable BlockPos pos)
        throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerLevel level = source.getLevel();
        BlockPos target = checkpointTarget(source, pos);
        if (!(level.getBlockEntity(target) instanceof InboundCheckpointBlockEntity checkpoint)) {
            source.sendFailure(Component.literal("No inbound checkpoint at " + target));
            return 0;
        }
        boolean done = checkpoint.dispatch(source.getPlayer());
        boolean stagingWork = checkpoint.hasStagingWork();
        String failure = checkpoint.lastFailure();
        source.sendSuccess(() -> Component.literal(
            "forced dispatch at " + target + ": done=" + done
                + " sent=" + checkpoint.lastDispatchSent()
                + " stagingWork=" + stagingWork
                + " lastFailure=" + (failure.isBlank() ? "<none>" : failure)), false);
        if (!done) {
            source.sendSuccess(() -> Component.literal(
                "Run '/vaultlogistics inbound " + target.toShortString()
                    + "' to see dispatchWhy/work/plan/ports."), false);
        }
        return done ? 1 : 0;
    }

    private static int startInboundLog(CommandSourceStack source,
                                       @javax.annotation.Nullable BlockPos pos)
        throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerLevel level = source.getLevel();
        BlockPos target = checkpointTarget(source, pos);
        if (!(level.getBlockEntity(target) instanceof InboundCheckpointBlockEntity checkpoint)) {
            source.sendFailure(Component.literal("No inbound checkpoint at " + target));
            return 0;
        }
        try {
            checkpoint.startLogging();
            source.sendSuccess(() -> Component.literal(
                "Checkpoint log started at " + target + ": " + checkpoint.loggingStatus()), false);
            return 1;
        } catch (java.io.IOException failure) {
            source.sendFailure(Component.literal("Could not start checkpoint log: " + failure));
            return 0;
        }
    }

    private static int stopInboundLog(CommandSourceStack source,
                                      @javax.annotation.Nullable BlockPos pos)
        throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerLevel level = source.getLevel();
        BlockPos target = checkpointTarget(source, pos);
        if (!(level.getBlockEntity(target) instanceof InboundCheckpointBlockEntity checkpoint)) {
            source.sendFailure(Component.literal("No inbound checkpoint at " + target));
            return 0;
        }
        String file = checkpoint.logFileName();
        checkpoint.stopLogging();
        source.sendSuccess(() -> Component.literal(
            "Checkpoint log stopped at " + target + (file.isBlank() ? "" : ": " + file)), false);
        return 1;
    }

    private static int inboundLogStatus(CommandSourceStack source,
                                        @javax.annotation.Nullable BlockPos pos)
        throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerLevel level = source.getLevel();
        BlockPos target = checkpointTarget(source, pos);
        if (!(level.getBlockEntity(target) instanceof InboundCheckpointBlockEntity checkpoint)) {
            source.sendFailure(Component.literal("No inbound checkpoint at " + target));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(
            target + ": " + checkpoint.loggingStatus()), false);
        return 1;
    }

    /** Resolve an explicit pos, or raycast up to 8 blocks from the executing player. */
    private static BlockPos checkpointTarget(CommandSourceStack source, BlockPos pos)
        throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if (pos != null) {
            return pos;
        }
        ServerPlayer player = source.getPlayerOrException();
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(8.0));
        BlockHitResult hit = source.getLevel().clip(new ClipContext(eye, end,
            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        return hit.getBlockPos();
    }

    private static int listWarehouses(CommandSourceStack source, @javax.annotation.Nullable String address) {
        ServerLevel level = source.getLevel();
        List<WarehouseLedger.Entry> entries = WarehouseLedger.entries(level);
        if (address != null && !address.isBlank()) {
            entries.removeIf(entry -> !entry.key().address().equals(address));
        }
        if (entries.isEmpty()) {
            source.sendFailure(Component.literal(address == null
                ? "No warehouse snapshots in " + level.dimension().location()
                : "No warehouse snapshot for '" + address + "' in " + level.dimension().location()));
            return 0;
        }

        if (address != null && !address.isBlank()) {
            WarehouseLedger.Entry entry = entries.get(0);
            WarehouseSnapshot snapshot = entry.snapshot();
            long age = Math.max(0, level.getGameTime() - snapshot.auditedAt());
            source.sendSuccess(() -> Component.literal(String.format(
                "warehouse %s network=%s present=%s items=%d types=%d fluids=%d fluidTypes=%d "
                    + "gases=%d gasTypes=%d version=%d age=%dt%s",
                entry.key().address(), entry.key().shortNetwork(), snapshot.present(),
                snapshot.totalItems(), snapshot.itemTypes(), snapshot.totalFluidAmount(),
                snapshot.fluidTypes(), snapshot.totalGasAmount(), snapshot.gasTypes(),
                snapshot.version(), age, entry.dirty() ? " DIRTY" : "")), false);

            var items = new ArrayList<>(snapshot.items().entrySet());
            items.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
            int shown = 0;
            for (var item : items) {
                if (shown++ >= 20) {
                    source.sendSuccess(() -> Component.literal("  ..."), false);
                    break;
                }
                source.sendSuccess(() -> Component.literal(String.format("  %s x%d",
                    item.getKey().prototype().getHoverName().getString(), item.getValue())), false);
            }
            var fluids = new ArrayList<>(snapshot.fluids().entrySet());
            fluids.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
            int fluidShown = 0;
            for (var fluid : fluids) {
                if (fluidShown++ >= 10) {
                    source.sendSuccess(() -> Component.literal("  ..."), false);
                    break;
                }
                source.sendSuccess(() -> Component.literal(String.format("  %s x%dmB",
                    fluid.getKey().prototype().getHoverName().getString(), fluid.getValue())), false);
            }
            var gases = new ArrayList<>(snapshot.gases().entrySet());
            gases.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
            int gasShown = 0;
            for (var gas : gases) {
                if (gasShown++ >= 10) {
                    source.sendSuccess(() -> Component.literal("  ..."), false);
                    break;
                }
                source.sendSuccess(() -> Component.literal(String.format("  %s x%d",
                    gas.getKey().getHoverName().getString(), gas.getValue())), false);
            }
            return 1;
        }

        int shown = 0;
        int dirty = 0;
        for (WarehouseLedger.Entry entry : entries) {
            if (entry.dirty()) {
                dirty++;
            }
            if (shown++ >= 40) {
                continue;
            }
            WarehouseSnapshot snapshot = entry.snapshot();
            long age = Math.max(0, level.getGameTime() - snapshot.auditedAt());
            source.sendSuccess(() -> Component.literal(String.format(
                "%-24s net=%s items=%d types=%d fluids=%d/%d gases=%d/%d v=%d age=%dt%s",
                entry.key().address(), entry.key().shortNetwork(),
                snapshot.totalItems(), snapshot.itemTypes(),
                snapshot.totalFluidAmount(), snapshot.fluidTypes(),
                snapshot.totalGasAmount(), snapshot.gasTypes(),
                snapshot.version(), age, entry.dirty() ? " DIRTY" : "")), false);
        }
        int total = entries.size();
        int finalDirty = dirty;
        int finalShown = Math.min(shown, total);
        source.sendSuccess(() -> Component.literal(String.format(
            "%d/%d warehouse snapshot(s) in %s, %d dirty; chain packages=%d",
            finalShown, total, level.dimension().location(), finalDirty,
            ChainPackageIndex.packages(level).size())), false);
        return total;
    }

    private static int auditWarehouses(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        int audited = WarehouseLedger.auditAll(level);
        source.sendSuccess(() -> Component.literal(
            "Audited " + audited + " warehouse(s) in " + level.dimension().location()), true);
        return audited;
    }

    private static int listWarehouseTasks(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        var tasks = io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseTaskSavedData
            .get(level).all();
        int shown = 0;
        for (var task : tasks) {
            if (shown++ >= 40) {
                break;
            }
            source.sendSuccess(() -> Component.literal(String.format(
                "%s mode=%s state=%s checkpoint=%s sturdy<%d brass>%d inFlight=%d staging=%s",
                shortId(task.id()), task.mergeMode().id(), task.state(),
                task.checkpointPos().toShortString(), task.sturdyThreshold(),
                task.brassThreshold(), task.maxInFlight(),
                task.stagingAddress().isBlank() ? "<unset>" : task.stagingAddress())), false);
            if (task.state() == io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseTaskState.PAUSED) {
                String reason = task.pauseReason();
                source.sendSuccess(() -> Component.literal("  reason: "
                    + (reason.isBlank() ? "<not evaluated yet; wait ~10s or check latest.log>" : reason)), false);
            }
        }
        source.sendSuccess(() -> Component.literal(
            tasks.size() + " warehouse task(s) in " + level.dimension().location()), false);
        return tasks.size();
    }

    private static int simulateWarehouse(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        var tasks = io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseTaskSavedData
            .get(level).all();
        var task = tasks.stream()
            .filter(candidate -> candidate.state()
                != io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseTaskState.COMPLETED
                && candidate.state()
                != io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseTaskState.CANCELLED
                && candidate.state()
                != io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseTaskState.FAILED)
            .findFirst().orElse(null);
        if (task == null) {
            source.sendFailure(Component.literal("No active warehouse task to simulate"));
            return 0;
        }
        if (!(level.getBlockEntity(task.checkpointPos())
            instanceof InboundCheckpointBlockEntity checkpoint)) {
            source.sendFailure(Component.literal(
                "No checkpoint at " + task.checkpointPos().toShortString()));
            return 0;
        }
        var item = io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseRebalancePlanner
            .planEvacuation(level, checkpoint, task);
        var fluid = io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseFluidPlanner
            .plan(level, checkpoint, task);
        source.sendSuccess(() -> Component.literal(String.format(
            "simulate %s mode=%s itemBatches=%d itemUnresolved=%d fluidBatches=%d fluidUnresolved=%d",
            shortId(task.id()), task.mergeMode().id(), item.batches().size(),
            item.unresolved().size(), fluid.batches().size(), fluid.unresolved().size())), false);
        source.sendSuccess(() -> Component.literal(
            "Simulation only: no packages were sent, no items/fluids were moved."), false);
        return 1;
    }

    private static int listChainPackages(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        List<ChainPackageIndex.PackageInfo> packages = ChainPackageIndex.packages(level);
        int shown = 0;
        for (ChainPackageIndex.PackageInfo pack : packages) {
            if (shown++ >= 30) {
                break;
            }
            String address = pack.address().isBlank() ? "<no-address>" : pack.address();
            source.sendSuccess(() -> Component.literal(String.format(
                "chain package netId=%d address=%s at=%s",
                pack.netId(), address, pack.conveyorPos().toShortString())), false);
        }
        source.sendSuccess(() -> Component.literal(
            packages.size() + " chain package(s) currently loaded in "
                + level.dimension().location()), false);
        return packages.size();
    }


    private static int list(CommandSourceStack source, boolean orphansOnly, int days) {
        ServerLevel level = source.getLevel();
        List<VaultRecord> records = new ArrayList<>(VaultDataStores.of(level).loadAll());
        records.sort(Comparator.comparingLong(VaultRecord::savedAt));
        long now = System.currentTimeMillis();
        int shown = 0;
        for (VaultRecord record : records) {
            Status status = statusOf(level, record);
            long ageDays = Math.max(0, (now - record.savedAt()) / 86_400_000L);
            if (orphansOnly && (status != Status.ORPHAN || ageDays < days)) {
                continue;
            }
            if (shown++ >= 20) {
                break;
            }
            VaultOwner owner = record.owner();
            source.sendSuccess(() -> Component.literal(String.format(
                "%s %s/%s slots=%d owner=%s %d,%d,%d age=%dd size=%dB %s",
                shortId(record.uuid()), record.kind(), record.tier(), record.slots(),
                owner.dimension(), owner.x(), owner.y(), owner.z(), ageDays,
                record.payload().sizeInBytes(), status)), false);
        }
        int finalShown = shown;
        int total = records.size();
        source.sendSuccess(() -> Component.literal(
            String.format("%d/%d record(s) shown in %s; status: live=block present, mounted=loaded contraption, "
                + "orphan=no block & no loaded contraption, unknown=owner chunk unloaded",
                finalShown, total, level.dimension().location())), false);
        return finalShown;
    }

    private static int delete(CommandSourceStack source, UUID uuid) {
        VaultDataStore store = VaultDataStores.of(source.getLevel());
        if (store.get(uuid).isEmpty()) {
            source.sendFailure(Component.literal("No record " + uuid));
            return 0;
        }
        store.delete(uuid);
        source.sendSuccess(() -> Component.literal("Deleted vault record " + uuid), true);
        return 1;
    }

    private static int restore(CommandSourceStack source, UUID uuid, String variantId) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerLevel level = source.getLevel();
        VaultVariant variant = VaultVariants.byId(variantId).orElse(null);
        if (variant == null) {
            source.sendFailure(Component.literal("Unknown variant: " + variantId));
            return 0;
        }
        VaultDataStore store = VaultDataStores.of(level);
        VaultRecord record = store.get(uuid).orElse(null);
        if (record == null) {
            source.sendFailure(Component.literal("No record " + uuid));
            return 0;
        }
        if (record.slots() != variant.slotsPerBlock()) {
            source.sendFailure(Component.literal("Slot mismatch: record has " + record.slots()
                + ", variant " + variantId + " has " + variant.slotsPerBlock()));
            return 0;
        }
        ServerPlayer player = source.getPlayerOrException();
        BlockPos pos = player.blockPosition().relative(player.getDirection());
        if (!level.getBlockState(pos).canBeReplaced()) {
            pos = player.blockPosition().above(2);
        }
        if (!level.getBlockState(pos).canBeReplaced()) {
            source.sendFailure(Component.literal("No room to place the restored vault"));
            return 0;
        }
        level.setBlockAndUpdate(pos, AllVaults.block(variant).defaultBlockState());
        if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity vault)) {
            source.sendFailure(Component.literal("Failed to create the restored vault block entity"));
            return 0;
        }
        vault.ensureContents();
        VaultStorage temp = VaultStorages.create(variant);
        temp.load(io.github.Ling.create_vault_logistics.vault.data.VaultTemplateStores.of(level)
            .decode(record.payload().copy()), level.registryAccess());
        vault.replaceContents(temp);
        store.delete(uuid);
        final BlockPos placedPos = pos;
        source.sendSuccess(() -> Component.literal("Restored " + shortId(uuid) + " as " + variantId
            + " at " + placedPos.toShortString()), true);
        return 1;
    }

    private static int gc(CommandSourceStack source, int days, boolean force) {
        ServerLevel level = source.getLevel();
        VaultDataStore store = VaultDataStores.of(level);
        long now = System.currentTimeMillis();
        int deleted = 0;
        int kept = 0;
        for (VaultRecord record : store.loadAll()) {
            Status status = statusOf(level, record);
            long ageDays = Math.max(0, (now - record.savedAt()) / 86_400_000L);
            if (status != Status.ORPHAN || ageDays < days) {
                continue;
            }
            if (!force && !record.isEmpty()) {
                kept++;
                continue;
            }
            store.delete(record.uuid());
            deleted++;
        }
        int finalDeleted = deleted;
        int finalKept = kept;
        source.sendSuccess(() -> Component.literal(String.format(
            "GC removed %d orphan record(s); kept %d non-empty (use 'gc %d force'); "
                + "unknown/mounted/other-dimension records are never touched",
            finalDeleted, finalKept, days)), true);
        return deleted;
    }

    // ------------------------------------------------------------------ helpers

    private static Status statusOf(ServerLevel level, VaultRecord record) {
        VaultOwner owner = record.owner();
        if (!owner.dimension().equals(level.dimension().location())) {
            return Status.OTHER_DIM;
        }
        BlockPos pos = new BlockPos(owner.x(), owner.y(), owner.z());
        if (!level.isLoaded(pos)) {
            return Status.UNKNOWN;
        }
        if (level.getBlockEntity(pos) instanceof VaultBlockEntity vault) {
            vault.ensureContents();
            if (record.uuid().equals(vault.getVaultId())) {
                return Status.LIVE;
            }
        }
        return referencedByContraption(level, record.uuid()) ? Status.MOUNTED : Status.ORPHAN;
    }

    /** 扫描已加载的装置实体；装配矿车物品在箱子里时查不到（见类注释的安全边界）。 */
    private static boolean referencedByContraption(ServerLevel level, UUID uuid) {
        AABB everything = new AABB(-3.0E7, -3.0E7, -3.0E7, 3.0E7, 3.0E7, 3.0E7);
        for (net.minecraft.world.entity.Entity entity : level.getEntities(
            (net.minecraft.world.entity.Entity) null, everything, e -> e instanceof AbstractContraptionEntity)) {
            Contraption contraption = ((AbstractContraptionEntity) entity).getContraption();
            if (contraption == null) {
                continue;
            }
            MountedStorageManager storage = contraption.getStorage();
            if (storage == null) {
                continue;
            }
            for (MountedItemStorage item : storage.getAllItemStorages().values()) {
                if (item instanceof VaultMountedItemStorage vault && uuid.equals(vault.vaultId())) {
                    return true;
                }
            }
            for (MountedFluidStorage fluid : storage.getFluids().storages.values()) {
                if (fluid instanceof VaultMountedFluidStorage vault && uuid.equals(vault.vaultId())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String shortId(UUID uuid) {
        return uuid.toString().substring(0, 8);
    }
}
