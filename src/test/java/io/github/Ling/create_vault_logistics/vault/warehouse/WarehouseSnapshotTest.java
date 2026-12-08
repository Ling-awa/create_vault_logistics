package io.github.Ling.create_vault_logistics.vault.warehouse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.Ling.create_vault_logistics.vault.storage.StorageTestSupport;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import org.junit.jupiter.api.Test;

class WarehouseSnapshotTest {

    private static final HolderLookup.Provider REGISTRIES = StorageTestSupport.registries();

    @Test
    void mergesSameItemAndKeepsDifferentComponentsApart() {
        WarehouseSnapshot snapshot = WarehouseSnapshot.builder()
            .add(new ItemStack(Items.STONE, 64))
            .add(new ItemStack(Items.STONE, 5))
            .add(named(Items.DIAMOND_SWORD, "alpha"))
            .add(named(Items.DIAMOND_SWORD, "beta"))
            .build(100, 1, true);

        assertEquals(69, snapshot.count(new ItemStack(Items.STONE)));
        assertEquals(3, snapshot.itemTypes());
        assertEquals(1, snapshot.count(named(Items.DIAMOND_SWORD, "alpha")));
        assertEquals(1, snapshot.count(named(Items.DIAMOND_SWORD, "beta")));
        assertEquals(0, snapshot.count(named(Items.DIAMOND_SWORD, "gamma")));
    }

    @Test
    void mergesSameFluidAndKeepsAmountAsLong() {
        WarehouseSnapshot snapshot = WarehouseSnapshot.builder()
            .add(new FluidStack(Fluids.WATER, 1000))
            .add(new FluidStack(Fluids.WATER, 250))
            .build(100, 1, true);

        assertEquals(1, snapshot.fluidTypes());
        assertEquals(1250, snapshot.totalFluidAmount());
        assertEquals(1250, snapshot.amount(new FluidStack(Fluids.WATER, 1)));
    }

    @Test
    void versionOnlyChangesWhenContentsChange() {
        WarehouseSnapshot snapshot = WarehouseSnapshot.builder()
            .add(new ItemStack(Items.STONE, 10))
            .build(100, 7, true);

        WarehouseSnapshot refreshed = snapshot.refreshed(200, true);
        assertEquals(7, refreshed.version());
        assertTrue(snapshot.sameContents(refreshed));

        WarehouseSnapshot changed = snapshot.withVersion(8, 300, true);
        assertEquals(8, changed.version());
        assertTrue(snapshot.sameContents(changed));

        WarehouseSnapshot different = WarehouseSnapshot.builder()
            .add(new ItemStack(Items.STONE, 11))
            .build(300, 7, true);
        assertFalse(snapshot.sameContents(different));
    }

    @Test
    void nbtRoundTripPreservesItemsFluidsAndVersion() {
        WarehouseSnapshot snapshot = WarehouseSnapshot.builder()
            .add(new ItemStack(Items.STONE, 64))
            .add(new ItemStack(Items.STONE, 5))
            .add(named(Items.DIAMOND_SWORD, "alpha"))
            .add(new FluidStack(Fluids.WATER, 1250))
            .addGas(named(Items.PAPER, "gas_a"), 100)
            .addGas(named(Items.PAPER, "gas_a"), 50)
            .build(12345, 9, true);

        CompoundTag tag = snapshot.save(REGISTRIES);
        WarehouseSnapshot loaded = WarehouseSnapshot.load(tag, REGISTRIES);

        assertEquals(9, loaded.version());
        assertEquals(12345, loaded.auditedAt());
        assertEquals(69, loaded.count(new ItemStack(Items.STONE)));
        assertEquals(1, loaded.fluidTypes());
        assertEquals(1250, loaded.totalFluidAmount());
        assertEquals(1, loaded.gasTypes());
        assertEquals(150, loaded.totalGasAmount());
        assertEquals(150, loaded.gasAmount(named(Items.PAPER, "gas_a")));
        assertTrue(snapshot.sameContents(loaded));
    }

    private static ItemStack named(net.minecraft.world.item.Item item, String name) {
        ItemStack stack = new ItemStack(item, 1);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }
}
