package io.github.Ling.create_vault_logistics.vault.warehouse;

import net.minecraft.world.item.ItemStack;

/**
 * A gas entry rendered as CCB's virtual item for core-safe ledger/UI storage.
 * Capacity is the summed capacity of the tanks holding that gas (0 when unknown).
 */
public record GasContent(ItemStack stack, long amount, long capacity) {

    public GasContent(ItemStack stack, long amount) {
        this(stack, amount, 0);
    }

    public GasContent {
        stack = stack.copyWithCount(1);
        amount = Math.max(0, amount);
        capacity = Math.max(0, capacity);
    }
}
