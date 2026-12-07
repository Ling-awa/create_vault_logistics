package io.github.Ling.create_vault_logistics.vault.capacity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import io.github.Ling.create_vault_logistics.vault.storage.BrassStorage;
import io.github.Ling.create_vault_logistics.vault.storage.CopperStorage;
import io.github.Ling.create_vault_logistics.vault.storage.SturdyStorage;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.ItemStackHandler;

import org.junit.jupiter.api.Test;

class CapacitySnapshotTest {

    @Test
    void itemSlotsFillAndRespectStackLimits() {
        ItemStackHandler handler = new ItemStackHandler(2);
        handler.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 60));
        CapacitySnapshot snapshot = CapacitySnapshots.forItemHandler(handler);

        assertEquals(68, snapshot.insert(new ItemStack(Items.COBBLESTONE, 100)));
        assertEquals(0, snapshot.insert(new ItemStack(Items.DIRT, 1)),
            "one slot is used and the other is full");
    }

    @Test
    void sturdyOnlyCaresAboutRemainingCount() {
        SturdyStorage storage = new SturdyStorage(400);
        CapacitySnapshot snapshot = storage.capacitySnapshot();

        assertEquals(300, snapshot.insert(new ItemStack(Items.COBBLESTONE, 300)));
        assertEquals(100, snapshot.insert(new ItemStack(Items.DIAMOND_SWORD, 100)),
            "any item type is accepted, one item each");
        assertEquals(0, snapshot.insert(new ItemStack(Items.DIAMOND, 1)));
    }

    @Test
    void brassUsesTypeSlotsForNewTypesAndHugeSpaceForExistingTypes() {
        BrassStorage storage = new BrassStorage(2);
        CapacitySnapshot snapshot = storage.capacitySnapshot();

        assertEquals(1_000, snapshot.insert(new ItemStack(Items.COBBLESTONE, 1_000)));
        assertEquals(1_000, snapshot.insert(new ItemStack(Items.DIRT, 1_000)));
        assertEquals(0, snapshot.insert(new ItemStack(Items.SAND, 1)),
            "two type slots already used");
        assertEquals(5, snapshot.insert(new ItemStack(Items.COBBLESTONE, 5)),
            "existing type has effectively unlimited space");
    }

    @Test
    void compositeAllocatesAcrossParts() {
        SturdyStorage first = new SturdyStorage(400);
        SturdyStorage second = new SturdyStorage(400);
        CapacitySnapshot composite = CapacitySnapshots.composite(List.of(
            first.capacitySnapshot(), second.capacitySnapshot()));

        assertEquals(600, composite.insert(new ItemStack(Items.COBBLESTONE, 600)));
        assertEquals(200, composite.insert(new ItemStack(Items.COBBLESTONE, 300)));
    }

    @Test
    void copperHasNoItemCapacity() {
        CopperStorage storage = new CopperStorage(20_000);
        assertEquals(0, storage.capacitySnapshot().insert(new ItemStack(Items.COBBLESTONE, 1)));
    }
}
