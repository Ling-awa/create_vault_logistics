package io.github.Ling.create_varied_vaults.vault.warehouse;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import io.github.Ling.create_varied_vaults.CreateVariedVaults;
import io.github.Ling.create_varied_vaults.vault.inbound.InboundCheckpointBlockEntity;
import io.github.Ling.create_varied_vaults.vault.inbound.InboundNetwork;
import io.github.Ling.create_varied_vaults.vault.inbound.SendPortBlockEntity;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseBinding;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseBindingStatus;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseStationBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.items.IItemHandler;

import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;

/**
 * 同类归并的批量执行器。
 *
 * <p>任务第一次执行时一次性算出完整 {@link ConsolidationPlanner.Plan}，之后按规划好的批次发送；
 * 每个批次最多 9 格，因此一个包裹会尽量装满。不同源仓库可以在同一轮各自发包。
 */
@EventBusSubscriber(modid = CreateVariedVaults.MODID)
public final class WarehouseTaskExecutor {

    private static final int SCAN_INTERVAL_TICKS = 20;
    private static final int COMPLETION_GRACE_TICKS = 600;
    private static final int IN_FLIGHT_TIMEOUT_TICKS = 1200;
    private static final int MAX_PACKAGES_PER_CYCLE = 16;
    private static final long NEVER_SENT = Long.MIN_VALUE / 2;

    private static final Map<UUID, WarehouseRebalancePlanner.Plan> PLANS = new HashMap<>();
    private static final Map<UUID, Long> LAST_SEND = new HashMap<>();
    /** Tasks that sent a cycle and wait for those packages to reach staging before sending more. */
    private static final Map<UUID, Long> WAITING_FOR_STAGING = new HashMap<>();

    private WarehouseTaskExecutor() {
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % SCAN_INTERVAL_TICKS != 0) {
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            WarehouseTaskSavedData data = WarehouseTaskSavedData.get(level);
            for (WarehouseTask task : data.all()) {
                try {
                    tickTask(level, data, task);
                } catch (RuntimeException failure) {
                    CreateVariedVaults.LOGGER.error("[tasks] task {} failed", task.id(), failure);
                    data.updateState(task.id(), WarehouseTaskState.FAILED);
                }
            }
        }
    }

    private static void tickTask(ServerLevel level, WarehouseTaskSavedData data, WarehouseTask task) {
        if (task.state() == WarehouseTaskState.COMPLETED
            || task.state() == WarehouseTaskState.CANCELLED
            || task.state() == WarehouseTaskState.FAILED) {
            return;
        }
        if (!(level.getBlockEntity(task.checkpointPos()) instanceof InboundCheckpointBlockEntity checkpoint)) {
            return;
        }
        if (task.stagingAddress().isBlank()) {
            data.updateState(task.id(), WarehouseTaskState.FAILED);
            return;
        }

        Long waitingSince = WAITING_FOR_STAGING.get(task.id());
        if (waitingSince != null) {
            if (checkpoint.hasStagingWork()) {
                checkpoint.dispatch(null);
                WAITING_FOR_STAGING.remove(task.id());
                return;
            }
            if (level.getGameTime() - waitingSince < IN_FLIGHT_TIMEOUT_TICKS) {
                return;
            }
            WAITING_FOR_STAGING.remove(task.id());
            CreateVariedVaults.LOGGER.warn(
                "[tasks] {} timed out waiting for staging after {} ticks; continuing",
                task.id(), IN_FLIGHT_TIMEOUT_TICKS);
        }

        // Drain what has arrived before sending the next batch.
        if (checkpoint.hasStagingWork()) {
            checkpoint.dispatch(null);
            return;
        }

        WarehouseRebalancePlanner.Plan plan = PLANS.get(task.id());
        if (plan == null) {
            long started = System.nanoTime();
            plan = WarehouseRebalancePlanner.plan(level, checkpoint, task);
            long elapsedMs = (System.nanoTime() - started) / 1_000_000L;
            if (elapsedMs >= 10) {
                CreateVariedVaults.LOGGER.info("[tasks] {} planning took {} ms", task.id(), elapsedMs);
            }
            if (plan.isEmpty()) {
                if (!plan.unresolved().isEmpty()) {
                    data.updateState(task.id(), WarehouseTaskState.PAUSED);
                    CreateVariedVaults.LOGGER.warn(
                        "[tasks] {} blocked: {} item type(s) have no legal destination",
                        task.id(), plan.unresolved().size());
                    return;
                }
                data.updateState(task.id(), WarehouseTaskState.COMPLETED);
                LAST_SEND.remove(task.id());
                WAITING_FOR_STAGING.remove(task.id());
                PLANS.remove(task.id());
                CreateVariedVaults.LOGGER.info("[tasks] {} completed (nothing to consolidate) at {}",
                    task.id(), task.checkpointPos());
                return;
            }
            PLANS.put(task.id(), plan);
            for (WarehouseRebalancePlanner.Batch batch : plan.batches()) {
                int items = batch.contents().stream().mapToInt(ItemStack::getCount).sum();
                CreateVariedVaults.LOGGER.info(
                    "[tasks] {} plan {} -> {}: {} stack(s), {} item(s)",
                    task.id(), batch.sourceAddress(), batch.targetAddress(),
                    batch.contents().size(), items);
            }
            CreateVariedVaults.LOGGER.info("[tasks] {} planned {} package(s) at {}",
                task.id(), plan.batches().size(), task.checkpointPos());
        }

        if (plan.isEmpty()) {
            long now = level.getGameTime();
            long last = LAST_SEND.getOrDefault(task.id(), NEVER_SENT);
            if (last != NEVER_SENT && now - last < COMPLETION_GRACE_TICKS) {
                return;
            }
            data.updateState(task.id(), WarehouseTaskState.COMPLETED);
            PLANS.remove(task.id());
            LAST_SEND.remove(task.id());
            WAITING_FOR_STAGING.remove(task.id());
            CreateVariedVaults.LOGGER.info("[tasks] {} completed at {}", task.id(), task.checkpointPos());
            return;
        }

        List<WarehouseRebalancePlanner.Batch> remaining = new ArrayList<>(plan.batches());
        int sent = 0;
        int budget = Math.min(MAX_PACKAGES_PER_CYCLE, task.maxInFlight());
        for (WarehouseRebalancePlanner.Batch batch : plan.batches()) {
            if (budget <= 0) {
                break;
            }
            if (!sendBatch(level, checkpoint, task, batch)) {
                continue;
            }
            remaining.remove(batch);
            budget--;
            sent++;
        }
        PLANS.put(task.id(), new WarehouseRebalancePlanner.Plan(remaining, plan.unresolved()));
        if (sent > 0) {
            data.updateState(task.id(), WarehouseTaskState.RUNNING);
            LAST_SEND.put(task.id(), level.getGameTime());
            WAITING_FOR_STAGING.put(task.id(), level.getGameTime());
            CreateVariedVaults.LOGGER.info("[tasks] {} sent {} package(s), {} remaining",
                task.id(), sent, remaining.size());
        }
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
        PackagerBlockEntity packager = binding.packagers().stream().findFirst().orElse(null);
        if (packager == null || packager.queuedExitingPackages.size() >= 16) {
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

    private static List<ItemStack> extractExact(ServerLevel level, BlockPos sourcePos,
                                                IItemHandler source, List<ItemStack> wanted) {
        List<ItemStack> extracted = new ArrayList<>();
        for (ItemStack target : wanted) {
            int remaining = target.getCount();
            for (int slot = 0; slot < source.getSlots() && remaining > 0; slot++) {
                ItemStack existing = source.getStackInSlot(slot);
                if (existing.isEmpty() || !ItemStack.isSameItemSameComponents(existing, target)) {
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
