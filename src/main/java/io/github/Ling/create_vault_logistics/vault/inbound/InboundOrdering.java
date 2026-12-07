package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

import net.minecraft.world.item.ItemStack;

/** Pure ordering helpers for the checkpoint; kept free of block-entity dependencies for tests. */
final class InboundOrdering {

    private InboundOrdering() {
    }

    /**
     * Copy first: {@code readInput()} returns immutable snapshots, and sorting them directly
     * throws {@link UnsupportedOperationException}.
     */
    static List<ItemStack> normalFirst(List<ItemStack> incoming, Predicate<ItemStack> rebalance) {
        List<ItemStack> result = new ArrayList<>(incoming);
        result.sort(Comparator.comparingInt(stack -> rebalance.test(stack) ? 1 : 0));
        return result;
    }
}
