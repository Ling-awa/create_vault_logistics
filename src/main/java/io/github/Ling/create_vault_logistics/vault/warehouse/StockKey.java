package io.github.Ling.create_vault_logistics.vault.warehouse;

import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;

import net.minecraft.world.item.ItemStack;

/**
 * 物品库存键：只比较“物品 + 数据组件”，不比较数量。
 *
 * <p>旧存档中的物品可能仍带有已移除的整理任务标记。该标记不属于物品身份，
 * 因此比较前会被剥掉，保证同一物品仍然归并到同一个库存键。
 */
public final class StockKey {

    private final ItemStack prototype;
    private final int hash;

    private StockKey(ItemStack prototype) {
        this.prototype = clean(prototype).copyWithCount(1);
        this.hash = ItemStack.hashItemAndComponents(this.prototype);
    }

    public static StockKey of(ItemStack stack) {
        if (stack.isEmpty()) {
            throw new IllegalArgumentException("Cannot create a stock key for an empty stack");
        }
        return new StockKey(stack);
    }

    private static ItemStack clean(ItemStack stack) {
        ItemStack clean = stack.copy();
        AllVaults.stripLegacyRebalanceTarget(clean);
        return clean;
    }

    public ItemStack prototype() {
        return prototype.copy();
    }

    public boolean matches(ItemStack stack) {
        return !stack.isEmpty() && ItemStack.isSameItemSameComponents(prototype, clean(stack));
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof StockKey key
            && ItemStack.isSameItemSameComponents(prototype, key.prototype);
    }

    @Override
    public int hashCode() {
        return hash;
    }

    @Override
    public String toString() {
        return prototype.getItem().toString() + prototype.getComponents();
    }
}
