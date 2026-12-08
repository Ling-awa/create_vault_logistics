package io.github.Ling.create_vault_logistics.vault.warehouse;

import net.minecraft.world.item.ItemStack;

/** A gas entry rendered as CCB's virtual item for core-safe ledger/UI storage. */
public record GasContent(ItemStack stack, long amount) {

    public GasContent {
        stack = stack.copyWithCount(1);
        amount = Math.max(0, amount);
    }
}
