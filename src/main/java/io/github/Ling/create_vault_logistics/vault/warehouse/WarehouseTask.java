package io.github.Ling.create_vault_logistics.vault.warehouse;

import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

/**
 * 一条仓库整理任务。
 *
 * <p>统一任务不再区分“同类归并 / 低数量 / 高数量”类型：一次任务完成物品的过滤归位和
 * 坚固板/黄铜分类，并顺带整理流体/气体。任务只保存玩家意图（两个物品阈值、在途上限、
 * staging），真正的移动计划由规划器从实时库存重新计算。
 *
 * <p>流体/气体固定使用弱合并：只把同种资源并进已经装着它的槽，不为了“合并”主动占用
 * 空槽；只有过滤器拒绝的内容可以强制占用空槽，否则它没有地方可去。
 *
 * <p>{@code lastSentAt} 和 {@code pauseReason} 是跨重启需要的少量运行状态：前者避免
 * 重启后把仍有包裹在途的任务立刻标成完成，后者让 PAUSED 的诊断原因不会因重启消失。
 */
public record WarehouseTask(UUID id, UUID network, BlockPos checkpointPos,
                            int sturdyThreshold, int brassThreshold, int maxInFlight,
                            String stagingAddress, long createdAt, WarehouseTaskState state,
                            long lastSentAt, String pauseReason) {

    public static final int DEFAULT_STURDY_THRESHOLD = 20;
    public static final int DEFAULT_BRASS_THRESHOLD = 1280;
    public static final int DEFAULT_MAX_IN_FLIGHT = 8;
    public static final int MAX_IN_FLIGHT_LIMIT = 64;

    public WarehouseTask {
        sturdyThreshold = Math.max(-1, sturdyThreshold);
        brassThreshold = Math.max(-1, brassThreshold);
        maxInFlight = Math.max(1, Math.min(MAX_IN_FLIGHT_LIMIT, maxInFlight));
        stagingAddress = stagingAddress == null ? "" : stagingAddress;
        state = state == null ? WarehouseTaskState.PLANNED : state;
        lastSentAt = Math.max(0L, lastSentAt);
        pauseReason = pauseReason == null ? "" : pauseReason;
    }

    /** Backwards-compatible constructor for new tasks and older call sites. */
    public WarehouseTask(UUID id, UUID network, BlockPos checkpointPos,
                         int sturdyThreshold, int brassThreshold, int maxInFlight,
                         String stagingAddress, long createdAt, WarehouseTaskState state) {
        this(id, network, checkpointPos, sturdyThreshold, brassThreshold,
            maxInFlight, stagingAddress, createdAt, state, 0L, "");
    }

    public WarehouseTask withState(WarehouseTaskState next) {
        return new WarehouseTask(id, network, checkpointPos,
            sturdyThreshold, brassThreshold, maxInFlight, stagingAddress, createdAt, next,
            lastSentAt, pauseReason);
    }

    public WarehouseTask withLastSentAt(long tick) {
        return new WarehouseTask(id, network, checkpointPos,
            sturdyThreshold, brassThreshold, maxInFlight, stagingAddress, createdAt, state,
            tick, pauseReason);
    }

    public WarehouseTask withPauseReason(String reason) {
        return new WarehouseTask(id, network, checkpointPos,
            sturdyThreshold, brassThreshold, maxInFlight, stagingAddress, createdAt, state,
            lastSentAt, reason);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", id);
        tag.putUUID("Network", network);
        tag.putInt("CheckpointX", checkpointPos.getX());
        tag.putInt("CheckpointY", checkpointPos.getY());
        tag.putInt("CheckpointZ", checkpointPos.getZ());
        tag.putInt("SturdyThreshold", sturdyThreshold);
        tag.putInt("BrassThreshold", brassThreshold);
        tag.putInt("MaxInFlight", maxInFlight);
        tag.putString("Staging", stagingAddress);
        tag.putLong("CreatedAt", createdAt);
        tag.putString("State", state.name());
        tag.putLong("LastSentAt", lastSentAt);
        tag.putString("PauseReason", pauseReason);
        return tag;
    }

    public static WarehouseTask load(CompoundTag tag) {
        if (!tag.hasUUID("Id") || !tag.hasUUID("Network")) {
            return null;
        }
        BlockPos checkpoint = new BlockPos(
            tag.getInt("CheckpointX"), tag.getInt("CheckpointY"), tag.getInt("CheckpointZ"));
        // Tasks saved before the unified task format only have the old Type/Threshold
        // fields. MergeMode is no longer read; fluid/gas always use weak merge.
        WarehouseTask task = tag.contains("SturdyThreshold") || tag.contains("MaxInFlight")
            ? new WarehouseTask(
                tag.getUUID("Id"),
                tag.getUUID("Network"),
                checkpoint,
                tag.getInt("SturdyThreshold"),
                tag.getInt("BrassThreshold"),
                tag.getInt("MaxInFlight"),
                tag.getString("Staging"),
                tag.getLong("CreatedAt"),
                WarehouseTaskState.byName(tag.getString("State")))
            : loadLegacy(tag, checkpoint);
        if (task == null) {
            return null;
        }
        return task.withLastSentAt(tag.getLong("LastSentAt"))
            .withPauseReason(tag.getString("PauseReason"));
    }

    /**
     * P5 的旧任务没有双阈值。按旧类型给出一组能继续工作的默认值：
     * 低数量/高数量把旧 threshold 放到对应一侧。
     */
    private static WarehouseTask loadLegacy(CompoundTag tag, BlockPos checkpoint) {
        String legacyType = tag.getString("Type");
        int legacyThreshold = Math.max(0, tag.getInt("Threshold"));
        int sturdy = DEFAULT_STURDY_THRESHOLD;
        int brass = DEFAULT_BRASS_THRESHOLD;
        if (legacyThreshold > 0) {
            if ("low_count_to_sturdy".equals(legacyType)) {
                sturdy = legacyThreshold;
            } else if ("high_count_to_brass".equals(legacyType)) {
                brass = legacyThreshold;
            }
        }
        return new WarehouseTask(
            tag.getUUID("Id"),
            tag.getUUID("Network"),
            checkpoint,
            sturdy,
            brass,
            DEFAULT_MAX_IN_FLIGHT,
            tag.getString("Staging"),
            tag.getLong("CreatedAt"),
            WarehouseTaskState.byName(tag.getString("State")));
    }
}
