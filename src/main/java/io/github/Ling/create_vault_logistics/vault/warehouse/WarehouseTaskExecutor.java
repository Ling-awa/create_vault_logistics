package io.github.Ling.create_vault_logistics.vault.warehouse;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.inbound.FluidPackageCompat;
import io.github.Ling.create_vault_logistics.vault.inbound.CheckpointAddressSettings;
import io.github.Ling.create_vault_logistics.vault.inbound.InboundCheckpointBlockEntity;
import io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork;
import io.github.Ling.create_vault_logistics.vault.inbound.SendPortBlockEntity;
import io.github.Ling.create_vault_logistics.vault.inbound.WarehouseBinding;
import io.github.Ling.create_vault_logistics.vault.inbound.WarehouseBindingStatus;
import io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity;
import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;
import io.github.Ling.create_vault_logistics.vault.compat.ccb.GasCompatLoader;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;

/**
 * 统一仓库整理任务的执行器。
 *
 * <p>任务第一次执行时一次性算出完整的物品/流体计划，之后按规划好的批次发送；
 * 每个物品包裹最多 9 格，流体包裹一种流体且不超过单包上限。不同源仓库可以在同一轮各自发包。
 */
@EventBusSubscriber(modid = CreateVaultLogistics.MODID)
public final class WarehouseTaskExecutor {

    private static final int SCAN_INTERVAL_TICKS = 20;
    private static final int COMPLETION_GRACE_TICKS = 600;
    private static final int IN_FLIGHT_TIMEOUT_TICKS = 1200;
    private static final int MAX_PACKAGES_PER_CYCLE = 64;

    private static final Map<UUID, WarehouseRebalancePlanner.Plan> PLANS = new HashMap<>();
    /** Unsent target reservations per task; sent batches keep theirs in the ledger until arrival. */
    private static final Map<UUID, Map<WarehouseRebalancePlanner.Batch, ReservationRef>>
        BATCH_RESERVATIONS = new HashMap<>();
    private static final Map<UUID, WarehouseFluidPlanner.Plan> FLUID_PLANS = new HashMap<>();
    private static final Map<UUID, WarehouseGasPlanner.Plan> GAS_PLANS = new HashMap<>();
    /** Tasks that sent a cycle and wait for those packages to reach staging before sending more. */
    private static final Map<UUID, Long> WAITING_FOR_STAGING = new HashMap<>();
    /** First tick a task saw only rebalance staging work that would not drain. */
    private static final Map<UUID, Long> STAGING_STUCK_SINCE = new HashMap<>();
    /** Paused tasks rebuild their cached plans periodically so fixed targets can resume them. */
    private static final Map<UUID, Long> PAUSED_REPLAN_AT = new HashMap<>();
    private static final Set<UUID> FLUID_REPLAN = new HashSet<>();

    private WarehouseTaskExecutor() {
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % SCAN_INTERVAL_TICKS != 0) {
            return;
        }
        Set<UUID> live = new HashSet<>();
        for (ServerLevel level : server.getAllLevels()) {
            for (WarehouseTask task : WarehouseTaskSavedData.get(level).all()) {
                live.add(task.id());
            }
        }
        PLANS.keySet().retainAll(live);
        FLUID_PLANS.keySet().retainAll(live);
        GAS_PLANS.keySet().retainAll(live);
        WAITING_FOR_STAGING.keySet().retainAll(live);
        STAGING_STUCK_SINCE.keySet().retainAll(live);
        PAUSED_REPLAN_AT.keySet().retainAll(live);
        FLUID_REPLAN.retainAll(live);
        for (UUID taskId : new ArrayList<>(BATCH_RESERVATIONS.keySet())) {
            if (!live.contains(taskId)) {
                releasePlanReservations(taskId);
            }
        }
        for (ServerLevel level : server.getAllLevels()) {
            WarehouseTaskSavedData data = WarehouseTaskSavedData.get(level);
            for (WarehouseTask task : data.all()) {
                try {
                    tickTask(level, data, task);
                } catch (RuntimeException failure) {
                    CreateVaultLogistics.LOGGER.error("[tasks] task {} failed", task.id(), failure);
                    if (level.getBlockEntity(task.checkpointPos())
                        instanceof InboundCheckpointBlockEntity checkpoint) {
                        checkpoint.log("ERROR", "task exception: " + failure);
                    }
                    data.updateState(task.id(), WarehouseTaskState.FAILED);
                }
            }
        }
    }

    private static void tickTask(ServerLevel level, WarehouseTaskSavedData data, WarehouseTask task) {
        if (task.state() == WarehouseTaskState.COMPLETED
            || task.state() == WarehouseTaskState.CANCELLED
            || task.state() == WarehouseTaskState.FAILED) {
            // Unsent plan reservations must not outlive a finished task.
            releasePlanReservations(task.id());
            return;
        }
        if (!(level.getBlockEntity(task.checkpointPos()) instanceof InboundCheckpointBlockEntity checkpoint)) {
            return;
        }
        if (task.stagingAddress().isBlank()) {
            data.updateState(task.id(), WarehouseTaskState.FAILED);
            return;
        }
        boolean wasPaused = task.state() == WarehouseTaskState.PAUSED;
        if (wasPaused) {
            // A paused task keeps its old plan. If the player fixes the destination
            // (frees capacity, changes a filter, adds a station), that cached plan
            // would keep reporting the same unresolved entries forever. Rebuild it
            // on a slow cadence so the task can recover by itself.
            long now = level.getGameTime();
            long next = PAUSED_REPLAN_AT.getOrDefault(task.id(), 0L);
            if (now >= next) {
                data.updatePauseReason(task.id(), "");
                releasePlanReservations(task.id());
                PLANS.remove(task.id());
                FLUID_PLANS.remove(task.id());
                GAS_PLANS.remove(task.id());
                PAUSED_REPLAN_AT.put(task.id(), now + 200);
            }
        } else {
            PAUSED_REPLAN_AT.remove(task.id());
        }

        Long waitingSince = WAITING_FOR_STAGING.get(task.id());
        if (waitingSince != null) {
            if (checkpoint.hasStagingWork()) {
                if (!checkpoint.hasItemStagingWork()) {
                    // Gas/fluid-only leftovers are buffered in staging. The checkpoint
                    // keeps retrying them; they must not stop the item/fluid task.
                    WAITING_FOR_STAGING.remove(task.id());
                    STAGING_STUCK_SINCE.remove(task.id());
                    checkpoint.log("TASK",
                        "staging has only gas/fluid work; continuing item/fluid task");
                } else {
                    drainStaging(level, checkpoint, data, task);
                    return;
                }
            } else {
                if (level.getGameTime() - waitingSince < IN_FLIGHT_TIMEOUT_TICKS) {
                    return;
                }
                WAITING_FOR_STAGING.remove(task.id());
                CreateVaultLogistics.LOGGER.warn(
                    "[tasks] {} timed out waiting for staging after {} ticks; continuing",
                    task.id(), IN_FLIGHT_TIMEOUT_TICKS);
            }
        }

        // Drain item work before sending the next batch. Gas/fluid-only leftovers are
        // deliberately left to the checkpoint tick so one stuck balloon cannot block
        // the rest of the warehouse.
        if (checkpoint.hasItemStagingWork()
            && !drainStaging(level, checkpoint, data, task)) {
            return;
        }

        WarehouseRebalancePlanner.Plan plan = PLANS.get(task.id());
        if (plan == null) {
            long started = System.nanoTime();
            plan = WarehouseRebalancePlanner.planEvacuation(level, checkpoint, task);
            long elapsedMs = (System.nanoTime() - started) / 1_000_000L;
            if (elapsedMs >= 10) {
                CreateVaultLogistics.LOGGER.info("[tasks] {} planning took {} ms", task.id(), elapsedMs);
            }
            PLANS.put(task.id(), plan);
            reservePlan(checkpoint, task.id(), plan);
            checkpoint.log("TASK", "planned itemBatches=" + plan.batches().size()
                + " unresolved=" + plan.unresolved().size());
            for (WarehouseRebalancePlanner.Batch batch : plan.batches()) {
                int items = batch.contents().stream().mapToInt(ItemStack::getCount).sum();
                CreateVaultLogistics.LOGGER.info(
                    "[tasks] {} plan {} -> {}: {} stack(s), {} item(s)",
                    task.id(), batch.sourceAddress(), batch.targetAddress(),
                    batch.contents().size(), items);
            }
            CreateVaultLogistics.LOGGER.info("[tasks] {} planned {} item package(s) at {}",
                task.id(), plan.batches().size(), task.checkpointPos());
        }

        WarehouseFluidPlanner.Plan fluidPlan = FLUID_PLANS.get(task.id());
        if (fluidPlan == null) {
            fluidPlan = WarehouseFluidPlanner.plan(level, checkpoint, task);
            FLUID_PLANS.put(task.id(), fluidPlan);
            checkpoint.log("TASK", "planned fluidBatches=" + fluidPlan.batches().size()
                + " unresolved=" + fluidPlan.unresolved().size());
            for (WarehouseFluidPlanner.FluidBatch batch : fluidPlan.batches()) {
                CreateVaultLogistics.LOGGER.info(
                    "[tasks] {} fluid plan {} -> {}: {} {} mB",
                    task.id(), batch.sourceAddress(), batch.targetAddress(),
                    batch.fluid().getHoverName().getString(), batch.fluid().getAmount());
            }
        }

        WarehouseGasPlanner.Plan gasPlan = GAS_PLANS.get(task.id());
        if (gasPlan == null) {
            gasPlan = WarehouseGasPlanner.plan(GasCompatLoader.snapshotGasStations(
                level, checkpoint, task.stagingAddress()), task.mergeMode());
            GAS_PLANS.put(task.id(), gasPlan);
            checkpoint.log("TASK", "planned gasBatches=" + gasPlan.batches().size()
                + " unresolved=" + gasPlan.unresolved().size());
            for (WarehouseGasPlanner.Batch batch : gasPlan.batches()) {
                CreateVaultLogistics.LOGGER.info(
                    "[tasks] {} gas plan {} -> {}: {} x{}",
                    task.id(), batch.sourceAddress(), batch.targetAddress(),
                    batch.gas().getHoverName().getString(), batch.amount());
            }
        }

        if (plan.isEmpty() && fluidPlan.isEmpty() && gasPlan.isEmpty()) {
            if (!plan.unresolved().isEmpty() || !fluidPlan.unresolved().isEmpty()
                || !gasPlan.unresolved().isEmpty()) {
                String reason = "no destination: " + unresolvedSummary(plan, fluidPlan, gasPlan);
                String gasFilters = gasFilterDiagnostics(checkpoint, gasPlan.unresolved());
                if (!gasFilters.isBlank()) {
                    reason += " | " + gasFilters;
                }
                data.updatePauseReason(task.id(), reason);
                if (!wasPaused) {
                    checkpoint.log("TASK", "paused: " + reason);
                    CreateVaultLogistics.LOGGER.warn(
                        "[tasks] {} blocked: {} item, {} fluid, {} gas type(s) have no legal destination ({})",
                        task.id(), plan.unresolved().size(), fluidPlan.unresolved().size(),
                        gasPlan.unresolved().size(), reason);
                }
                data.updateState(task.id(), WarehouseTaskState.PAUSED);
                return;
            }
            if (checkpoint.hasStagingWork()) {
                // A rejected gas/fluid balloon can be buffered after the vault-side
                // plans are empty. Keep the task PAUSED instead of reporting COMPLETED
                // while staging still contains work; the checkpoint keeps retrying it.
                String reason = "staging still has an unroutable gas/fluid package";
                data.updatePauseReason(task.id(), reason);
                if (!wasPaused) {
                    checkpoint.log("TASK", "paused: " + reason);
                    CreateVaultLogistics.LOGGER.warn(
                        "[tasks] {} paused: {}", task.id(), reason);
                }
                data.updateState(task.id(), WarehouseTaskState.PAUSED);
                return;
            }
            long now = level.getGameTime();
            long last = task.lastSentAt();
            if (last > 0 && now - last < COMPLETION_GRACE_TICKS) {
                return;
            }
            data.updateState(task.id(), WarehouseTaskState.COMPLETED);
            checkpoint.log("TASK", "completed after " + plan.batches().size()
                + " pending item batch(es)");
            releasePlanReservations(task.id());
            PLANS.remove(task.id());
            FLUID_PLANS.remove(task.id());
            GAS_PLANS.remove(task.id());
            WAITING_FOR_STAGING.remove(task.id());
            PAUSED_REPLAN_AT.remove(task.id());
            data.updatePauseReason(task.id(), "");
            CreateVaultLogistics.LOGGER.info("[tasks] {} completed at {}", task.id(), task.checkpointPos());
            return;
        }

        List<WarehouseRebalancePlanner.Batch> remaining = new ArrayList<>(plan.batches());
        List<WarehouseFluidPlanner.FluidBatch> remainingFluids = new ArrayList<>(fluidPlan.batches());
        List<WarehouseGasPlanner.Batch> remainingGases = new ArrayList<>(gasPlan.batches());
        int sent = 0;
        int budget = Math.min(MAX_PACKAGES_PER_CYCLE, task.maxInFlight());
        for (WarehouseRebalancePlanner.Batch batch : plan.batches()) {
            if (budget <= 0) {
                break;
            }
            if (!sendBatch(level, checkpoint, task, batch)) {
                checkpoint.log("TASK", "item batch failed source=" + batch.sourceAddress()
                    + " target=" + batch.targetAddress());
                continue;
            }
            checkpoint.log("TASK", "item batch sent source=" + batch.sourceAddress()
                + " target=" + batch.targetAddress() + " stacks=" + batch.contents().size()
                + " items=" + batch.contents().stream().mapToInt(ItemStack::getCount).sum()
                + " contents=" + contentSummary(batch.contents()));
            markBatchSent(task.id(), batch);
            remaining.remove(batch);
            budget--;
            sent++;
        }
        for (WarehouseFluidPlanner.FluidBatch batch : fluidPlan.batches()) {
            if (budget <= 0) {
                break;
            }
            if (!sendFluidBatch(level, checkpoint, task, batch)) {
                checkpoint.log("TASK", "fluid batch failed source=" + batch.sourceAddress()
                    + " target=" + batch.targetAddress());
                continue;
            }
            checkpoint.log("TASK", "fluid batch sent source=" + batch.sourceAddress()
                + " target=" + batch.targetAddress() + " "
                + batch.fluid().getHoverName().getString() + " "
                + batch.fluid().getAmount() + "mB");
            remainingFluids.remove(batch);
            budget--;
            sent++;
        }
        for (WarehouseGasPlanner.Batch batch : gasPlan.batches()) {
            if (budget <= 0) {
                break;
            }
            if (!sendGasBatch(level, checkpoint, task, batch)) {
                checkpoint.log("TASK", "gas batch failed source=" + batch.sourceAddress()
                    + " target=" + batch.targetAddress());
                continue;
            }
            checkpoint.log("TASK", "gas batch sent source=" + batch.sourceAddress()
                + " target=" + batch.targetAddress() + " "
                + batch.gas().getHoverName().getString() + " " + batch.amount() + " GU");
            remainingGases.remove(batch);
            budget--;
            sent++;
        }
        PLANS.put(task.id(), new WarehouseRebalancePlanner.Plan(remaining, plan.unresolved()));
        if (FLUID_REPLAN.remove(task.id())) {
            FLUID_PLANS.remove(task.id());
        } else {
            FLUID_PLANS.put(task.id(), new WarehouseFluidPlanner.Plan(
                remainingFluids, fluidPlan.unresolved()));
        }
        GAS_PLANS.put(task.id(), new WarehouseGasPlanner.Plan(
            remainingGases, gasPlan.unresolved()));
        if (sent > 0) {
            data.updateState(task.id(), WarehouseTaskState.RUNNING);
            data.updatePauseReason(task.id(), "");
            long now = level.getGameTime();
            data.updateLastSent(task.id(), now);
            WAITING_FOR_STAGING.put(task.id(), now);
            STAGING_STUCK_SINCE.remove(task.id());
            CreateVaultLogistics.LOGGER.info(
                "[tasks] {} sent {} package(s), {} item + {} fluid + {} gas remaining",
                task.id(), sent, remaining.size(), remainingFluids.size(), remainingGases.size());
            checkpoint.log("TASK", "cycle sent=" + sent + " remaining item=" + remaining.size()
                + " fluid=" + remainingFluids.size() + " gas=" + remainingGases.size());
        }
    }

    /**
     * Try to empty staging before sending the next cycle.
     *
     * @return true when staging is empty and the task may continue planning/sending
     */
    private static String unresolvedSummary(WarehouseRebalancePlanner.Plan itemPlan,
                                            WarehouseFluidPlanner.Plan fluidPlan,
                                            WarehouseGasPlanner.Plan gasPlan) {
        List<String> parts = new ArrayList<>();
        if (!itemPlan.unresolved().isEmpty()) {
            parts.add("item " + summarizeItems(itemPlan.unresolved()));
        }
        if (!fluidPlan.unresolved().isEmpty()) {
            parts.add("fluid " + summarizeFluids(fluidPlan.unresolved()));
        }
        if (!gasPlan.unresolved().isEmpty()) {
            parts.add("gas " + summarizeGases(gasPlan.unresolved()));
        }
        return String.join("; ", parts);
    }

    private static String summarizeItems(List<ItemStack> stacks) {
        StringBuilder text = new StringBuilder(stacks.size() + " type(s)");
        if (!stacks.isEmpty()) {
            text.append(" [");
            for (int i = 0; i < Math.min(3, stacks.size()); i++) {
                if (i > 0) {
                    text.append(", ");
                }
                ItemStack stack = stacks.get(i);
                text.append(stack.getHoverName().getString()).append(" x")
                    .append(stack.getCount()).append('/')
                    .append(Math.max(1, stack.getMaxStackSize()));
            }
            if (stacks.size() > 3) {
                text.append(", +").append(stacks.size() - 3).append(" more");
            }
            text.append(']');
        }
        return text.toString();
    }

    private static String summarizeFluids(List<FluidStack> fluids) {
        StringBuilder text = new StringBuilder(fluids.size() + " type(s)");
        if (!fluids.isEmpty()) {
            text.append(" [");
            for (int i = 0; i < Math.min(3, fluids.size()); i++) {
                if (i > 0) {
                    text.append(", ");
                }
                FluidStack fluid = fluids.get(i);
                text.append(fluid.getHoverName().getString())
                    .append(" ").append(fluid.getAmount()).append("mB");
            }
            if (fluids.size() > 3) {
                text.append(", +").append(fluids.size() - 3).append(" more");
            }
            text.append(']');
        }
        return text.toString();
    }

    private static String summarizeGases(List<GasContent> gases) {
        StringBuilder text = new StringBuilder(gases.size() + " type(s)");
        if (!gases.isEmpty()) {
            text.append(" [");
            for (int i = 0; i < Math.min(3, gases.size()); i++) {
                if (i > 0) {
                    text.append(", ");
                }
                GasContent gas = gases.get(i);
                text.append(gas.stack().getHoverName().getString())
                    .append(" x").append(gas.amount())
                    .append('/').append(gas.capacity() > 0 ? gas.capacity() : "?")
                    .append(" GU");
            }
            if (gases.size() > 3) {
                text.append(", +").append(gases.size() - 3).append(" more");
            }
            text.append(']');
        }
        return text.toString();
    }

    private static String gasFilterDiagnostics(InboundCheckpointBlockEntity checkpoint,
                                               List<GasContent> unresolved) {
        if (unresolved.isEmpty() || !(checkpoint.getLevel() instanceof ServerLevel level)
            || checkpoint.frequency() == null) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (GasContent gas : unresolved) {
            if (parts.size() >= 2) {
                parts.add("...");
                break;
            }
            List<String> stations = new ArrayList<>();
            for (String address : checkpoint.addresses()) {
                if (stations.size() >= 4) {
                    stations.add("...");
                    break;
                }
                WarehouseStationBlockEntity station =
                    InboundNetwork.station(level, checkpoint.frequency(), address);
                if (station == null || !GasCompatLoader.isGasStation(station)) {
                    continue;
                }
                CheckpointAddressSettings settings = checkpoint.addressSettings(address);
                boolean accepts = settings.acceptsGas(gas.stack());
                String filter = settings.filter().isEmpty() ? "none"
                    : settings.filter().getHoverName().getString();
                stations.add(address + (accepts ? " accepts" : " rejects")
                    + " filter=" + filter);
            }
            parts.add(gas.stack().getHoverName().getString()
                + (stations.isEmpty() ? " -> no gas stations" : " -> " + String.join(", ", stations)));
        }
        return "gas filters: " + String.join("; ", parts);
    }

    private static boolean drainStaging(ServerLevel level,
                                        InboundCheckpointBlockEntity checkpoint,
                                        WarehouseTaskSavedData data,
                                        WarehouseTask task) {
        if (!checkpoint.hasStagingWork()) {
            STAGING_STUCK_SINCE.remove(task.id());
            WAITING_FOR_STAGING.remove(task.id());
            return true;
        }
        checkpoint.dispatch(null);
        if (!checkpoint.hasStagingWork()) {
            STAGING_STUCK_SINCE.remove(task.id());
            WAITING_FOR_STAGING.remove(task.id());
            return true;
        }
        // Normal inbound has priority: while it occupies staging, the task must wait
        // rather than pause itself. Progress in any type also resets the stuck timer.
        if (checkpoint.hasNormalStagingWork() || checkpoint.lastDispatchSent() > 0) {
            STAGING_STUCK_SINCE.remove(task.id());
            return false;
        }
        long now = level.getGameTime();
        long since = STAGING_STUCK_SINCE.computeIfAbsent(task.id(), ignored -> now);
        if (now - since < IN_FLIGHT_TIMEOUT_TICKS) {
            return false;
        }
        STAGING_STUCK_SINCE.remove(task.id());
        WAITING_FOR_STAGING.remove(task.id());
        String failure = checkpoint.lastFailure();
        String reason = "staging stuck after " + IN_FLIGHT_TIMEOUT_TICKS + " ticks"
            + (failure.isBlank() ? "" : ": " + failure);
        data.updatePauseReason(task.id(), reason);
        checkpoint.log("TASK", "paused: " + reason);
        CreateVaultLogistics.LOGGER.warn(
            "[tasks] {} staging still has rebalance work after {} ticks; pausing until it drains ({})",
            task.id(), IN_FLIGHT_TIMEOUT_TICKS, reason);
        data.updateState(task.id(), WarehouseTaskState.PAUSED);
        return false;
    }

    private static boolean sendBatch(ServerLevel level, InboundCheckpointBlockEntity checkpoint,
                                     WarehouseTask task, WarehouseRebalancePlanner.Batch batch) {
        WarehouseBinding binding = checkpoint.bindings().stream()
            .filter(candidate -> candidate.address().equals(batch.sourceAddress()))
            .filter(candidate -> candidate.status() == WarehouseBindingStatus.READY)
            .findFirst().orElse(null);
        if (binding == null) {
            return false;
        }
        PackagerBlockEntity packager = binding.packagers().stream()
            .filter(candidate -> candidate.queuedExitingPackages.size() < 16)
            .findFirst().orElse(null);
        if (packager == null) {
            return false;
        }
        WarehouseStationBlockEntity station =
            InboundNetwork.station(level, checkpoint.frequency(), batch.sourceAddress());
        if (station == null) {
            return false;
        }
        IItemHandler source = station.itemHandler();
        if (source == null) {
            return false;
        }

        List<ItemStack> extracted = extractExact(level, station.getBlockPos(), source, batch.contents());
        if (extracted == null) {
            return false;
        }
        ItemStack box = SendPortBlockEntity.createPackage(
            task.stagingAddress(), extracted, batch.targetAddress());
        if (box.isEmpty()) {
            restore(level, station.getBlockPos(), source, extracted);
            return false;
        }
        // Queue the fully built package directly; do not let Packager choose/extract from a
        // possibly different adjacent inventory.
        packager.queuedExitingPackages.add(new BigItemStack(box, 1));
        packager.notifyUpdate();
        return true;
    }

    private static boolean sendFluidBatch(ServerLevel level, InboundCheckpointBlockEntity checkpoint,
                                          WarehouseTask task,
                                          WarehouseFluidPlanner.FluidBatch batch) {
        if (!FluidPackageCompat.available()) {
            return false;
        }
        WarehouseBinding binding = checkpoint.bindings().stream()
            .filter(candidate -> candidate.address().equals(batch.sourceAddress()))
            .filter(candidate -> candidate.status() == WarehouseBindingStatus.READY)
            .findFirst().orElse(null);
        if (binding == null) {
            return false;
        }
        ItemStack fluidKey = FluidPackageCompat.key(batch.fluid());
        if (fluidKey.isEmpty()) {
            return false;
        }
        PackagerBlockEntity packager = binding.packagers().stream()
            .filter(candidate -> candidate.queuedExitingPackages.size() < 16)
            .filter(candidate -> FluidPackageCompat.supports(candidate, fluidKey))
            .findFirst().orElse(null);
        if (packager == null) {
            return false;
        }
        WarehouseStationBlockEntity station =
            InboundNetwork.station(level, checkpoint.frequency(), batch.sourceAddress());
        if (station == null) {
            return false;
        }
        IFluidHandler source = station.targetFluidHandler();
        if (source == null) {
            return false;
        }
        int sourceTank = batch.sourceTank();
        FluidStack before = sourceTank >= 0 && sourceTank < source.getTanks()
            ? source.getFluidInTank(sourceTank).copy() : FluidStack.EMPTY;
        FluidStack drained = source.drain(batch.fluid().copy(), IFluidHandler.FluidAction.EXECUTE);
        if (drained.isEmpty()) {
            return false;
        }
        // The planner selected a specific tank so that it would become empty. If the
        // handler drained a different tank instead, put the fluid back and replan.
        if (!before.isEmpty() && before.getAmount() == batch.fluid().getAmount()) {
            FluidStack after = source.getFluidInTank(sourceTank);
            if (!after.isEmpty()) {
                source.fill(drained, IFluidHandler.FluidAction.EXECUTE);
                FLUID_REPLAN.add(task.id());
                return false;
            }
        }
        if (drained.getAmount() < batch.fluid().getAmount()) {
            // The source changed since planning; force a fresh fluid plan next cycle.
            FLUID_REPLAN.add(task.id());
        }
        ItemStack box = FluidPackageCompat.createPackage(drained);
        if (box.isEmpty()) {
            source.fill(drained, IFluidHandler.FluidAction.EXECUTE);
            return false;
        }
        PackageItem.addAddress(box, task.stagingAddress());
        if (!batch.targetAddress().isBlank()) {
            box.set(AllVaults.REBALANCE_TARGET.get(), batch.targetAddress());
        }
        packager.queuedExitingPackages.add(new BigItemStack(box, 1));
        packager.notifyUpdate();
        return true;
    }


    private static boolean sendGasBatch(ServerLevel level, InboundCheckpointBlockEntity checkpoint,
                                        WarehouseTask task, WarehouseGasPlanner.Batch batch) {
        if (!GasCompatLoader.available()) {
            return false;
        }
        WarehouseBinding binding = checkpoint.bindings().stream()
            .filter(candidate -> candidate.address().equals(batch.sourceAddress()))
            .filter(candidate -> candidate.status() == WarehouseBindingStatus.READY)
            .findFirst().orElse(null);
        if (binding == null) {
            return false;
        }
        PackagerBlockEntity packager = binding.packagers().stream()
            .filter(candidate -> candidate.queuedExitingPackages.size() < 16)
            .findFirst().orElse(null);
        if (packager == null) {
            return false;
        }
        WarehouseStationBlockEntity station =
            InboundNetwork.station(level, checkpoint.frequency(), batch.sourceAddress());
        if (station == null) {
            return false;
        }
        ItemStack balloon = GasCompatLoader.createGasBalloon(
            station, batch.gas(), batch.amount(), task.stagingAddress(), batch.targetAddress());
        if (balloon.isEmpty()) {
            return false;
        }
        packager.queuedExitingPackages.add(new BigItemStack(balloon, 1));
        packager.notifyUpdate();
        CreateVaultLogistics.LOGGER.info(
            "[gas] {} -> {} balloon {} GU via {}", batch.sourceAddress(),
            batch.targetAddress(), batch.amount(), task.stagingAddress());
        return true;
    }


    /** Reserve every planned target before any source package is sent. */
    private static void reservePlan(InboundCheckpointBlockEntity checkpoint, UUID taskId,
                                    WarehouseRebalancePlanner.Plan plan) {
        Map<WarehouseRebalancePlanner.Batch, ReservationRef> refs = new IdentityHashMap<>();
        for (WarehouseRebalancePlanner.Batch batch : plan.batches()) {
            if (batch.targetAddress().isBlank()) {
                continue;
            }
            long id = checkpoint.reserveRebalanceTarget(
                batch.targetAddress(), batch.contents());
            if (id >= 0) {
                refs.put(batch, new ReservationRef(checkpoint, id));
            }
        }
        if (!refs.isEmpty()) {
            BATCH_RESERVATIONS.put(taskId, refs);
        }
    }

    /**
     * A sent batch keeps its reservation in the ledger until the target contents catch up
     * or the TTL expires; it is no longer an unsent reservation that can be rolled back.
     */
    private static void markBatchSent(UUID taskId, WarehouseRebalancePlanner.Batch batch) {
        Map<WarehouseRebalancePlanner.Batch, ReservationRef> refs =
            BATCH_RESERVATIONS.get(taskId);
        if (refs != null) {
            ReservationRef ref = refs.remove(batch);
            if (ref != null) {
                ref.checkpoint().markItemReservationSent(ref.id());
            }
        }
    }

    /** Release reservations for batches that will never be sent (replan/cancel/delete). */
    private static void releasePlanReservations(UUID taskId) {
        Map<WarehouseRebalancePlanner.Batch, ReservationRef> refs =
            BATCH_RESERVATIONS.remove(taskId);
        if (refs == null) {
            return;
        }
        for (ReservationRef ref : refs.values()) {
            ref.checkpoint().releaseItemReservation(ref.id());
        }
    }

    private record ReservationRef(InboundCheckpointBlockEntity checkpoint, long id) {
    }

    /** Compare transfer stacks without the internal routing marker. */
    private static boolean sameForTransfer(ItemStack first, ItemStack second) {
        ItemStack a = first.copy();
        ItemStack b = second.copy();
        a.remove(AllVaults.REBALANCE_TARGET.get());
        b.remove(AllVaults.REBALANCE_TARGET.get());
        return ItemStack.isSameItemSameComponents(a, b);
    }

    private static String contentSummary(List<ItemStack> stacks) {
        StringBuilder text = new StringBuilder();
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) {
                continue;
            }
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append(stack.getHoverName().getString()).append(" x")
                .append(stack.getCount()).append('/')
                .append(Math.max(1, stack.getMaxStackSize()));
        }
        return text.length() == 0 ? "<empty>" : text.toString();
    }

    private static List<ItemStack> extractExact(ServerLevel level, BlockPos sourcePos,
                                                IItemHandler source, List<ItemStack> wanted) {
        List<ItemStack> extracted = new ArrayList<>();
        for (ItemStack target : wanted) {
            int remaining = target.getCount();
            for (int slot = 0; slot < source.getSlots() && remaining > 0; slot++) {
                ItemStack existing = source.getStackInSlot(slot);
                if (existing.isEmpty() || !sameForTransfer(existing, target)) {
                    continue;
                }
                int fromSlot = Math.min(existing.getCount(), remaining);
                while (fromSlot > 0) {
                    ItemStack got = source.extractItem(slot, fromSlot, false);
                    if (got.isEmpty()) {
                        break;
                    }
                    extracted.add(got);
                    remaining -= got.getCount();
                    fromSlot -= got.getCount();
                }
            }
            if (remaining > 0) {
                restore(level, sourcePos, source, extracted);
                return null;
            }
        }
        return extracted;
    }

    private static void restore(ServerLevel level, BlockPos sourcePos, IItemHandler handler,
                                List<ItemStack> stacks) {
        for (ItemStack stack : stacks) {
            ItemStack remaining = stack.copy();
            for (int slot = 0; slot < handler.getSlots() && !remaining.isEmpty(); slot++) {
                remaining = handler.insertItem(slot, remaining, false);
            }
            if (!remaining.isEmpty()) {
                Block.popResource(level, sourcePos, remaining);
            }
        }
    }
}
