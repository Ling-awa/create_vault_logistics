package io.github.Ling.create_vault_logistics.vault.warehouse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import io.github.Ling.create_vault_logistics.vault.storage.StorageTestSupport;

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
            WarehouseMergeMode.STRONG,
            64,
            1024,
            8,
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
        assertEquals(task.mergeMode(), restored.mergeMode());
        assertEquals(64, restored.sturdyThreshold());
        assertEquals(1024, restored.brassThreshold());
        assertEquals(8, restored.maxInFlight());
        assertEquals("frogport_staging", restored.stagingAddress());
        assertEquals(task.createdAt(), restored.createdAt());
        assertEquals(WarehouseTaskState.PLANNED, restored.state());
        assertEquals(1, loaded.tasksAt(task.checkpointPos()).size());
    }

    @Test
    void runtimeStateSurvivesRoundTrip() {
        WarehouseTaskSavedData data = new WarehouseTaskSavedData();
        WarehouseTask task = new WarehouseTask(
            UUID.randomUUID(), UUID.randomUUID(), new BlockPos(1, 2, 3),
            WarehouseMergeMode.WEAK, 20, 1280, 8, "staging", 10,
            WarehouseTaskState.RUNNING)
            .withLastSentAt(4321)
            .withPauseReason("staging stuck");
        data.put(task);

        WarehouseTaskSavedData loaded = WarehouseTaskSavedData.load(
            data.save(new CompoundTag(), REGISTRIES), REGISTRIES);
        WarehouseTask restored = loaded.task(task.id());

        assertNotNull(restored);
        assertEquals(4321, restored.lastSentAt());
        assertEquals("staging stuck", restored.pauseReason());
    }

    @Test
    void runtimeUpdatesArePersisted() {
        WarehouseTaskSavedData data = new WarehouseTaskSavedData();
        WarehouseTask task = new WarehouseTask(
            UUID.randomUUID(), UUID.randomUUID(), new BlockPos(1, 2, 3),
            WarehouseMergeMode.WEAK, 20, 1280, 8, "staging", 10,
            WarehouseTaskState.PAUSED);
        data.put(task);

        data.updateLastSent(task.id(), 99);
        data.updatePauseReason(task.id(), "no destination");

        WarehouseTask restored = WarehouseTaskSavedData.load(
            data.save(new CompoundTag(), REGISTRIES), REGISTRIES).task(task.id());
        assertNotNull(restored);
        assertEquals(99, restored.lastSentAt());
        assertEquals("no destination", restored.pauseReason());
    }

    @Test
    void deleteOnlyRemovesTasksOfThatCheckpoint() {
        WarehouseTaskSavedData data = new WarehouseTaskSavedData();
        BlockPos checkpoint = new BlockPos(1, 2, 3);
        WarehouseTask task = new WarehouseTask(
            UUID.randomUUID(), UUID.randomUUID(), checkpoint,
            WarehouseMergeMode.WEAK, 64, 1024, 8, "staging", 1,
            WarehouseTaskState.PLANNED);
        data.put(task);

        assertTrue(data.delete(checkpoint, task.id()));
        assertEquals(0, data.tasksAt(checkpoint).size());
        assertTrue(!data.delete(checkpoint.east(), task.id()));
    }

    @Test
    void finishedTasksDoNotBlockANewTask() {
        WarehouseTaskSavedData data = new WarehouseTaskSavedData();
        BlockPos checkpoint = new BlockPos(7, 8, 9);
        WarehouseTask completed = new WarehouseTask(
            UUID.randomUUID(), UUID.randomUUID(), checkpoint,
            WarehouseMergeMode.WEAK, 20, 1280, 8, "staging", 1,
            WarehouseTaskState.COMPLETED);
        WarehouseTask running = new WarehouseTask(
            UUID.randomUUID(), UUID.randomUUID(), checkpoint,
            WarehouseMergeMode.STRONG, 20, 1280, 8, "staging", 2,
            WarehouseTaskState.RUNNING);
        data.put(completed);
        data.put(running);

        data.removeFinished(checkpoint);

        assertEquals(1, data.tasksAt(checkpoint).size());
        assertEquals(running.id(), data.tasksAt(checkpoint).get(0).id());
    }

    @Test
    void legacyTaskTypeAndThresholdMigrateToUnifiedFields() {
        CompoundTag legacy = new CompoundTag();
        legacy.putUUID("Id", UUID.randomUUID());
        legacy.putUUID("Network", UUID.randomUUID());
        legacy.putInt("CheckpointX", 1);
        legacy.putInt("CheckpointY", 2);
        legacy.putInt("CheckpointZ", 3);
        legacy.putString("Type", "high_count_to_brass");
        legacy.putInt("Threshold", 128);
        legacy.putString("Staging", "legacy");
        legacy.putLong("CreatedAt", 7);
        legacy.putString("State", "PLANNED");

        WarehouseTask task = WarehouseTask.load(legacy);

        assertNotNull(task);
        assertEquals(WarehouseMergeMode.WEAK, task.mergeMode());
        assertEquals(WarehouseTask.DEFAULT_STURDY_THRESHOLD, task.sturdyThreshold());
        assertEquals(128, task.brassThreshold());
        assertEquals(WarehouseTask.DEFAULT_MAX_IN_FLIGHT, task.maxInFlight());
        assertEquals("legacy", task.stagingAddress());
    }

    @Test
    void loadMigratesLegacyMultipleTasksToTheNewestOne() {
        WarehouseTaskSavedData data = new WarehouseTaskSavedData();
        BlockPos checkpoint = new BlockPos(4, 5, 6);
        WarehouseTask older = new WarehouseTask(
            UUID.randomUUID(), UUID.randomUUID(), checkpoint,
            WarehouseMergeMode.WEAK, 64, 1024, 8, "old", 10,
            WarehouseTaskState.PLANNED);
        WarehouseTask newer = new WarehouseTask(
            UUID.randomUUID(), UUID.randomUUID(), checkpoint,
            WarehouseMergeMode.STRONG, 64, 128, 4, "new", 20,
            WarehouseTaskState.PLANNED);
        data.put(older);
        data.put(newer);

        WarehouseTaskSavedData loaded = WarehouseTaskSavedData.load(
            data.save(new CompoundTag(), REGISTRIES), REGISTRIES);

        assertEquals(1, loaded.tasksAt(checkpoint).size());
        assertEquals(newer.id(), loaded.tasksAt(checkpoint).get(0).id());
    }
}
