package io.github.Ling.create_vault_logistics.vault.warehouse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.junit.jupiter.api.Test;

class WarehouseStorageModelTest {

    @Test
    void linkedVaultKeepsPartialStacksInSeparateSlots() {
        ItemStack ten = new ItemStack(Items.OAK_PLANKS, 10);
        ItemStack twenty = new ItemStack(Items.OAK_PLANKS, 20);

        WarehouseStorageModel model = WarehouseStorageModel.general(
            List.of(ten, twenty), 3);

        long nonEmpty = model.slots().stream().filter(stack -> !stack.isEmpty()).count();
        assertEquals(2, nonEmpty, "10 + 20 must stay in two slots, not merge into one");
        assertEquals(30, model.amount(StockKey.of(ten)));
        assertFalse(model.slots().get(0).isEmpty());
        assertFalse(model.slots().get(1).isEmpty());
        // 54 + 44 + 64. Merging would report 34 + 64 = 98 and overestimate
        // free space by one whole slot.
        assertEquals(162, model.freeFor(ten));
    }

    @Test
    void reservedItemsReduceFreeSpaceWithoutCountingAsStock() {
        ItemStack ten = new ItemStack(Items.OAK_PLANKS, 10);
        ItemStack twenty = new ItemStack(Items.OAK_PLANKS, 20);
        WarehouseStorageModel model = WarehouseStorageModel.general(
            List.of(ten, twenty), 3);

        model.reserve(new ItemStack(Items.OAK_PLANKS, 30));

        // 30 reserved planks fill the first partial slot (10 -> 40), so 24 remain there.
        assertEquals(24 + 44 + 64, model.freeFor(ten));
        assertEquals(30, model.amount(StockKey.of(ten)),
            "reserved items must not appear as current stock");
        assertEquals(2, model.slots().stream().filter(stack -> !stack.isEmpty()).count(),
            "reserving must not change the real slot layout");
    }

    @Test
    void sturdyReservationConsumesTheSharedBudget() {
        WarehouseStorageModel model = WarehouseStorageModel.sturdy(100, List.of());
        ItemStack stone = new ItemStack(Items.STONE, 60);

        model.reserve(stone);

        assertEquals(40, model.freeFor(stone));
        assertEquals(0, model.amount(StockKey.of(stone)));
    }

    @Test
    void brassReservationHoldsATypeSlotForThatItemOnly() {
        WarehouseStorageModel model = WarehouseStorageModel.brass(1, List.of());
        ItemStack stone = new ItemStack(Items.STONE, 64);
        ItemStack dirt = new ItemStack(Items.DIRT, 64);

        model.reserve(stone);

        assertEquals(Integer.MAX_VALUE, model.freeFor(stone));
        assertEquals(0, model.freeFor(dirt), "the only type slot is already promised");
        assertEquals(0, model.insert(dirt), "an unrelated item cannot steal the type slot");
        assertEquals(64, model.insert(stone), "the reserved item can still arrive");
    }

    @Test
    void variableMaxStackSizesUseTheStacksOwnLimit() {
        ItemStack fullSign = new ItemStack(Items.OAK_SIGN, 16);
        ItemStack partialSign = new ItemStack(Items.OAK_SIGN, 4);
        WarehouseStorageModel model = WarehouseStorageModel.general(
            List.of(fullSign, partialSign), 3);

        // 16-limit item: full slot has 0, 4/16 slot has 12, empty slot has 16.
        assertEquals(28, model.freeFor(new ItemStack(Items.OAK_SIGN, 16)));

        assertEquals(20, model.insert(new ItemStack(Items.OAK_SIGN, 20)));
        assertEquals(8, model.freeFor(new ItemStack(Items.OAK_SIGN, 1)));
        assertEquals(2, model.slots().stream().filter(stack -> !stack.isEmpty()).count());
    }

    @Test
    void routingMarkerDoesNotChangeItemIdentity() {
        ItemStack clean = new ItemStack(Items.OAK_PLANKS, 64);
        ItemStack tagged = clean.copy();
        tagged.set(io.github.Ling.create_vault_logistics.vault.registry.AllVaults
            .REBALANCE_TARGET.get(), "B");

        assertEquals(StockKey.of(clean), StockKey.of(tagged));
        assertTrue(StockKey.of(clean).matches(tagged));
    }
}
