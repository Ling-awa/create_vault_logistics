package io.github.Ling.create_vault_logistics.vault.warehouse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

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
}
