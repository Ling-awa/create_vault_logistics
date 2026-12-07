package io.github.Ling.create_varied_vaults.vault.warehouse;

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
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packager.PackagingRequest;

import org.apache.commons.lang3.mutable.MutableBoolean;

/**
 * 同类归并的第一版执行器。
 *
 * <p>每个任务一次只发一包到 staging；staging 检查站用现有分拣逻辑把包送到过滤/优先级最合适的目标。
 * 这样源仓库不会直接进目标仓库，且暂时只依赖一个在途包，避免没有账本时重复超发。
 */
@EventBusSubscriber(modid = CreateVariedVaults.MODID)
public final class WarehouseTaskExecutor {

    private static final int SCAN_INTERVAL_TICKS = 20;
    private static final int SEND_COOLDOWN_TICKS = 200;
    private static final int COMPLETION_GRACE_TICKS = 600;
    private static final long NEVER_SENT = Long.MIN_VALUE / 2;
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

        // Let the staging checkpoint drain what has already arrived before sending more.
        if (checkpoint.hasStagingWork()) {
            checkpoint.dispatch(null);
            return;
        }

        long now = level.getGameTime();
        long last = LAST_SEND.getOrDefault(task.id(), NEVER_SENT);
        if (now - last < SEND_COOLDOWN_TICKS) {
            return;
        }

        ConsolidationPlanner.Move move = ConsolidationPlanner.findMove(level, checkpoint);
        if (move == null) {
            // Give the last package time to arrive at staging and be sorted before declaring done.
            if (last != NEVER_SENT && now - last < COMPLETION_GRACE_TICKS) {
                return;
            }
            data.updateState(task.id(), WarehouseTaskState.COMPLETED);
            LAST_SEND.remove(task.id());
            CreateVariedVaults.LOGGER.info("[tasks] {} completed at {}", task.id(), task.checkpointPos());
            return;
        }

        if (!sendToStaging(level, checkpoint, task, move)) {
            return;
        }
        data.updateState(task.id(), WarehouseTaskState.RUNNING);
        LAST_SEND.put(task.id(), now);
        CreateVariedVaults.LOGGER.info("[tasks] {} moving {} x{} from {} to staging {}",
            task.id(), move.stack().getHoverName().getString(), move.amount(),
            move.sourceAddress(), task.stagingAddress());
    }

    private static boolean sendToStaging(ServerLevel level, InboundCheckpointBlockEntity checkpoint,
                                         WarehouseTask task, ConsolidationPlanner.Move move) {
        WarehouseBinding binding = checkpoint.bindings().stream()
            .filter(candidate -> candidate.address().equals(move.sourceAddress()))
            .filter(candidate -> candidate.status() == WarehouseBindingStatus.READY)
            .findFirst().orElse(null);
        if (binding == null) {
            return false;
        }
        PackagerBlockEntity packager = binding.packagers().stream().findFirst().orElse(null);
        if (packager == null) {
            return false;
        }
        PackagingRequest request = PackagingRequest.create(
            move.stack().copyWithCount(1), move.amount(), task.stagingAddress(), 0,
            new MutableBoolean(false), 1, level.random.nextInt(), null);
        // PackagerBlockEntity mutates this list (remove/advance requests).
        List<PackagingRequest> requests = new java.util.ArrayList<>();
        requests.add(request);
        packager.attemptToSend(requests);
        return request.getCount() < move.amount();
    }
}
