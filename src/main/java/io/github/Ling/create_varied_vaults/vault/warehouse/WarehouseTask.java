package io.github.Ling.create_varied_vaults.vault.warehouse;

import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

/**
 * 一条整理任务。
 *
 * <p>任务保存的是“意图”，不是当前库存：类型、阈值、staging 地址和来源检查站。
 * 真正的移动计划由规划器在执行阶段从 {@link WarehouseSnapshot} + 在途账本重新计算。
 */
public record WarehouseTask(UUID id, UUID network, BlockPos checkpointPos,
                            WarehouseTaskType type, int threshold, String stagingAddress,
                            long createdAt, WarehouseTaskState state) {

    public WarehouseTask {
        stagingAddress = stagingAddress == null ? "" : stagingAddress;
        threshold = Math.max(0, threshold);
        state = state == null ? WarehouseTaskState.PLANNED : state;
    }

    public WarehouseTask withState(WarehouseTaskState next) {
        return new WarehouseTask(id, network, checkpointPos, type, threshold,
            stagingAddress, createdAt, next);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", id);
        tag.putUUID("Network", network);
        tag.putInt("CheckpointX", checkpointPos.getX());
        tag.putInt("CheckpointY", checkpointPos.getY());
        tag.putInt("CheckpointZ", checkpointPos.getZ());
        tag.putString("Type", type.id());
        tag.putInt("Threshold", threshold);
        tag.putString("Staging", stagingAddress);
        tag.putLong("CreatedAt", createdAt);
        tag.putString("State", state.name());
        return tag;
    }

    public static WarehouseTask load(CompoundTag tag) {
        if (!tag.hasUUID("Id") || !tag.hasUUID("Network")) {
            return null;
        }
        WarehouseTaskType type = WarehouseTaskType.byId(tag.getString("Type"))
            .orElse(WarehouseTaskType.CONSOLIDATE);
        BlockPos checkpoint = new BlockPos(
            tag.getInt("CheckpointX"), tag.getInt("CheckpointY"), tag.getInt("CheckpointZ"));
        return new WarehouseTask(
            tag.getUUID("Id"),
            tag.getUUID("Network"),
            checkpoint,
            type,
            type.usesThreshold() ? Math.max(1, tag.getInt("Threshold")) : 0,
            tag.getString("Staging"),
            tag.getLong("CreatedAt"),
            WarehouseTaskState.byName(tag.getString("State")));
    }
}
