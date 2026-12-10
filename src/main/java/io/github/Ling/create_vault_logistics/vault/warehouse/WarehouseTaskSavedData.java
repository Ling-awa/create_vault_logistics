package io.github.Ling.create_vault_logistics.vault.warehouse;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import io.github.Ling.create_vault_logistics.vault.inbound.InboundCheckpointBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * 每个维度一份的整理任务账本。
 *
 * <p>任务以检查站坐标为归属；即使检查站暂时没有频率或区块未加载，任务本身仍然保留。
 * 创建时把当时的 staging 地址快照进任务，之后修改检查站默认 staging 不会改老任务。
 */
public final class WarehouseTaskSavedData extends SavedData {

    private static final String DATA_NAME = "create_vault_logistics_warehouse_tasks";
    /** 每个检查站只保留一条任务；新建前必须先删除旧任务。 */
    public static final int MAX_TASKS_PER_CHECKPOINT = 1;

    private final Map<UUID, WarehouseTask> tasks = new LinkedHashMap<>();

    public static WarehouseTaskSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
            new SavedData.Factory<>(WarehouseTaskSavedData::new, WarehouseTaskSavedData::load),
            DATA_NAME);
    }

    public static WarehouseTaskSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        WarehouseTaskSavedData data = new WarehouseTaskSavedData();
        ListTag list = tag.getList("Tasks", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            WarehouseTask task = WarehouseTask.load(list.getCompound(i));
            if (task != null) {
                data.tasks.put(task.id(), task);
            }
        }
        data.normalizeSingleTaskPerCheckpoint();
        return data;
    }

    /**
     * 旧版本允许每个检查站多条任务；现在规则是每个检查站只有一条。
     * 迁移时保留该检查站最新创建的一条，避免旧数据让 UI 出现无法删除的隐藏任务。
     */
    private void normalizeSingleTaskPerCheckpoint() {
        Map<BlockPos, WarehouseTask> latest = new LinkedHashMap<>();
        for (WarehouseTask task : tasks.values()) {
            WarehouseTask current = latest.get(task.checkpointPos());
            if (current == null || task.createdAt() > current.createdAt()) {
                latest.put(task.checkpointPos(), task);
            }
        }
        tasks.clear();
        for (WarehouseTask task : latest.values()) {
            tasks.put(task.id(), task);
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (WarehouseTask task : tasks.values()) {
            list.add(task.save());
        }
        tag.put("Tasks", list);
        return tag;
    }

    public List<WarehouseTask> all() {
        return List.copyOf(tasks.values());
    }

    public List<WarehouseTask> tasksAt(BlockPos checkpointPos) {
        List<WarehouseTask> result = new ArrayList<>();
        for (WarehouseTask task : tasks.values()) {
            if (task.checkpointPos().equals(checkpointPos)) {
                result.add(task);
            }
        }
        result.sort(Comparator.comparingLong(WarehouseTask::createdAt)
            .thenComparing(task -> task.id().toString()));
        return result;
    }

    public WarehouseTask task(UUID id) {
        return tasks.get(id);
    }

    /** Drop completed/cancelled/failed tasks so they do not block a new task. */
    public void removeFinished(BlockPos checkpointPos) {
        boolean removed = tasks.values().removeIf(task ->
            task.checkpointPos().equals(checkpointPos) && isFinished(task.state()));
        if (removed) {
            setDirty(true);
        }
    }

    private static boolean isFinished(WarehouseTaskState state) {
        return state == WarehouseTaskState.COMPLETED
            || state == WarehouseTaskState.CANCELLED
            || state == WarehouseTaskState.FAILED;
    }

    public WarehouseTask create(ServerLevel level, InboundCheckpointBlockEntity checkpoint,
                                WarehouseMergeMode mergeMode, int sturdyThreshold,
                                int brassThreshold, int maxInFlight) {
        if (mergeMode == null || checkpoint.frequency() == null
            || checkpoint.stagingAddress().isBlank()) {
            return null;
        }
        // A finished task must not block the next one; creating a new task closes it.
        removeFinished(checkpoint.getBlockPos());
        if (tasksAt(checkpoint.getBlockPos()).size() >= MAX_TASKS_PER_CHECKPOINT) {
            return null;
        }
        WarehouseTask task = new WarehouseTask(
            UUID.randomUUID(),
            checkpoint.frequency(),
            checkpoint.getBlockPos(),
            mergeMode,
            Math.max(0, sturdyThreshold),
            Math.max(0, brassThreshold),
            Math.max(1, Math.min(WarehouseTask.MAX_IN_FLIGHT_LIMIT, maxInFlight)),
            checkpoint.stagingAddress(),
            level.getGameTime(),
            WarehouseTaskState.PLANNED);
        tasks.put(task.id(), task);
        setDirty(true);
        checkpoint.log("TASK", "created id=" + task.id() + " mode=" + mergeMode.id()
            + " sturdy=" + task.sturdyThreshold() + " brass=" + task.brassThreshold()
            + " inFlight=" + task.maxInFlight() + " staging=" + task.stagingAddress());
        return task;
    }

    /** 只允许删除属于该检查站的任务。 */
    public boolean delete(BlockPos checkpointPos, UUID taskId) {
        WarehouseTask task = tasks.get(taskId);
        if (task == null || !task.checkpointPos().equals(checkpointPos)) {
            return false;
        }
        tasks.remove(taskId);
        setDirty(true);
        return true;
    }

    /** 测试/恢复用；正常 UI 走 {@link #create}. */
    public void put(WarehouseTask task) {
        tasks.put(task.id(), task);
        setDirty(true);
    }

    public void updateState(UUID taskId, WarehouseTaskState state) {
        WarehouseTask task = tasks.get(taskId);
        if (task != null && task.state() != state) {
            tasks.put(taskId, task.withState(state));
            setDirty(true);
        }
    }

    /** Persist the last cycle that actually queued packages; survives a restart. */
    public void updateLastSent(UUID taskId, long tick) {
        WarehouseTask task = tasks.get(taskId);
        if (task != null && task.lastSentAt() != tick) {
            tasks.put(taskId, task.withLastSentAt(tick));
            setDirty(true);
        }
    }

    /** Persist the current PAUSED diagnostic; an empty string clears it. */
    public void updatePauseReason(UUID taskId, String reason) {
        WarehouseTask task = tasks.get(taskId);
        String next = reason == null ? "" : reason;
        if (task != null && !task.pauseReason().equals(next)) {
            tasks.put(taskId, task.withPauseReason(next));
            setDirty(true);
        }
    }
}
