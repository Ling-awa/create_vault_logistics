package io.github.Ling.create_varied_vaults.vault.warehouse;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import io.github.Ling.create_varied_vaults.CreateVariedVaults;
import io.github.Ling.create_varied_vaults.vault.inbound.InboundCheckpointBlockEntity;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseBinding;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseBindingStatus;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packager.PackagingRequest;

import org.apache.commons.lang3.mutable.MutableBoolean;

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
    private static final int MAX_PACKAGES_PER_CYCLE = 16;
    private static final long NEVER_SENT = Long.MIN_VALUE / 2;

    private static final Map<UUID, ConsolidationPlanner.Plan> PLANS = new HashMap<>();
    private static final Map<UUID, Long> LAST_SEND = new HashMap<>();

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
                if (task.type() == WarehouseTaskType.CONSOLIDATE) {
                    try {
                        tickTask(level, data, task);
                    } catch (RuntimeException failure) {
                        CreateVariedVaults.LOGGER.error("[tasks] task {} failed", task.id(), failure);
                        data.updateState(task.id(), WarehouseTaskState.FAILED);
                    }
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

        // Drain what has arrived before sending the next batch.
        if (checkpoint.hasStagingWork()) {
            checkpoint.dispatch(null);
            return;
        }

        ConsolidationPlanner.Plan plan = PLANS.get(task.id());
        if (plan == null) {
            plan = ConsolidationPlanner.plan(level, checkpoint);
            if (plan.isEmpty()) {
                data.updateState(task.id(), WarehouseTaskState.COMPLETED);
                LAST_SEND.remove(task.id());
                PLANS.remove(task.id());
                CreateVariedVaults.LOGGER.info("[tasks] {} completed (nothing to consolidate) at {}",
                    task.id(), task.checkpointPos());
                return;
            }
            PLANS.put(task.id(), plan);
            for (ConsolidationPlanner.Batch batch : plan.batches()) {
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
            CreateVariedVaults.LOGGER.info("[tasks] {} completed at {}", task.id(), task.checkpointPos());
            return;
        }

        List<ConsolidationPlanner.Batch> remaining = new ArrayList<>(plan.batches());
        int sent = 0;
        int budget = MAX_PACKAGES_PER_CYCLE;
        for (ConsolidationPlanner.Batch batch : plan.batches()) {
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
        PLANS.put(task.id(), new ConsolidationPlanner.Plan(remaining));
        if (sent > 0) {
            data.updateState(task.id(), WarehouseTaskState.RUNNING);
            LAST_SEND.put(task.id(), level.getGameTime());
            CreateVariedVaults.LOGGER.info("[tasks] {} sent {} package(s), {} remaining",
                task.id(), sent, remaining.size());
        }
    }

    private static boolean sendBatch(ServerLevel level, InboundCheckpointBlockEntity checkpoint,
                                     WarehouseTask task, ConsolidationPlanner.Batch batch) {
        WarehouseBinding binding = checkpoint.bindings().stream()
            .filter(candidate -> candidate.address().equals(batch.sourceAddress()))
            .filter(candidate -> candidate.status() == WarehouseBindingStatus.READY)
            .findFirst().orElse(null);
        if (binding == null) {
            return false;
        }
        PackagerBlockEntity packager = binding.packagers().stream().findFirst().orElse(null);
        if (packager == null) {
            return false;
        }

        List<PackagingRequest> requests = new ArrayList<>();
        for (var stack : batch.contents()) {
            requests.add(PackagingRequest.create(
                stack.copyWithCount(1), stack.getCount(), task.stagingAddress(), 0,
                new MutableBoolean(false), 1, level.random.nextInt(), null));
        }
        int before = requests.stream().mapToInt(PackagingRequest::getCount).sum();
        packager.attemptToSend(requests);
        int after = requests.stream().mapToInt(PackagingRequest::getCount).sum();
        return after < before;
    }
}
