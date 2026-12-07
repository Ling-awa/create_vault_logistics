package io.github.Ling.create_varied_vaults.vault.warehouse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import io.github.Ling.create_varied_vaults.vault.storage.StorageTestSupport;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

import org.junit.jupiter.api.Test;

class WarehouseTaskSavedDataTest {

    private static final HolderLookup.Provider REGISTRIES = StorageTestSupport.registries();

    @Test
    void roundTripPreservesTaskFields() {
        WarehouseTaskSavedData data = new WarehouseTaskSavedData();
        WarehouseTask task = new WarehouseTask(
            UUID.randomUUID(),
            UUID.randomUUID(),
            new BlockPos(10, 64, -20),
            WarehouseTaskType.HIGH_COUNT_TO_BRASS,
            1024,
            "frogport_staging",
            12345,
            WarehouseTaskState.PLANNED);
        data.put(task);

        CompoundTag saved = data.save(new CompoundTag(), REGISTRIES);
        WarehouseTaskSavedData loaded = WarehouseTaskSavedData.load(saved, REGISTRIES);
        WarehouseTask restored = loaded.task(task.id());

        assertNotNull(restored);
        assertEquals(task.network(), restored.network());
        assertEquals(task.checkpointPos(), restored.checkpointPos());
        assertEquals(task.type(), restored.type());
        assertEquals(1024, restored.threshold());
        assertEquals("frogport_staging", restored.stagingAddress());
        assertEquals(task.createdAt(), restored.createdAt());
        assertEquals(WarehouseTaskState.PLANNED, restored.state());
        assertEquals(1, loaded.tasksAt(task.checkpointPos()).size());
    }

    @Test
    void deleteOnlyRemovesTasksOfThatCheckpoint() {
        WarehouseTaskSavedData data = new WarehouseTaskSavedData();
        BlockPos checkpoint = new BlockPos(1, 2, 3);
        WarehouseTask task = new WarehouseTask(
            UUID.randomUUID(), UUID.randomUUID(), checkpoint,
            WarehouseTaskType.CONSOLIDATE, 0, "staging", 1,
            WarehouseTaskState.PLANNED);
        data.put(task);

        assertTrue(data.delete(checkpoint, task.id()));
        assertEquals(0, data.tasksAt(checkpoint).size());
        assertTrue(!data.delete(checkpoint.east(), task.id()));
    }

    @Test
    void loadMigratesLegacyMultipleTasksToTheNewestOne() {
        WarehouseTaskSavedData data = new WarehouseTaskSavedData();
        BlockPos checkpoint = new BlockPos(4, 5, 6);
        WarehouseTask older = new WarehouseTask(
            UUID.randomUUID(), UUID.randomUUID(), checkpoint,
            WarehouseTaskType.CONSOLIDATE, 0, "old", 10,
            WarehouseTaskState.PLANNED);
        WarehouseTask newer = new WarehouseTask(
            UUID.randomUUID(), UUID.randomUUID(), checkpoint,
            WarehouseTaskType.HIGH_COUNT_TO_BRASS, 128, "new", 20,
            WarehouseTaskState.PLANNED);
        data.put(older);
        data.put(newer);

        WarehouseTaskSavedData loaded = WarehouseTaskSavedData.load(
            data.save(new CompoundTag(), REGISTRIES), REGISTRIES);

        assertEquals(1, loaded.tasksAt(checkpoint).size());
        assertEquals(newer.id(), loaded.tasksAt(checkpoint).get(0).id());
    }
}
