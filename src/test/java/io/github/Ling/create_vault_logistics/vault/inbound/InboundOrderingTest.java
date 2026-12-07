package io.github.Ling.create_vault_logistics.vault.inbound;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.junit.jupiter.api.Test;

class InboundOrderingTest {

    @Test
    void normalFirstCopiesImmutableIncomingBeforeSorting() {
        ItemStack rebalance = new ItemStack(Items.OAK_PLANKS);
        ItemStack normal = new ItemStack(Items.STONE);
        List<ItemStack> incoming = List.of(rebalance, normal);

        List<ItemStack> sorted = InboundOrdering.normalFirst(incoming,
            stack -> stack.is(Items.OAK_PLANKS));

        assertEquals(normal, sorted.get(0));
        assertEquals(rebalance, sorted.get(1));
        assertEquals(rebalance, incoming.get(0));
        assertEquals(normal, incoming.get(1));
    }
}
