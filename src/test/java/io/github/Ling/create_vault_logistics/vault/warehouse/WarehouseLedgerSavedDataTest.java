package io.github.Ling.create_vault_logistics.vault.warehouse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import io.github.Ling.create_vault_logistics.vault.storage.StorageTestSupport;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.junit.jupiter.api.Test;

class WarehouseLedgerSavedDataTest {

    private static final HolderLookup.Provider REGISTRIES = StorageTestSupport.registries();

    @Test
    void roundTripKeepsSnapshotsAndMarksThemDirtyForRestartReconciliation() {
        WarehouseLedgerSavedData data = new WarehouseLedgerSavedData();
        UUID network = UUID.randomUUID();
        WarehouseLedgerSavedData.LedgerKey key =
            new WarehouseLedgerSavedData.LedgerKey(network, "vault_a");
        data.put(key, WarehouseSnapshot.builder()
            .add(new ItemStack(Items.DIAMOND, 42))
            .build(100, 3, true));

        CompoundTag saved = data.save(new CompoundTag(), REGISTRIES);
        WarehouseLedgerSavedData loaded = WarehouseLedgerSavedData.load(saved, REGISTRIES);
        WarehouseSnapshot snapshot = loaded.snapshot(key);

        assertNotNull(snapshot);
        assertEquals(42, snapshot.count(new ItemStack(Items.DIAMOND)));
        assertEquals(3, snapshot.version());
        assertTrue(loaded.isDirty(key), "all records should be re-audited after restart");
    }
}
