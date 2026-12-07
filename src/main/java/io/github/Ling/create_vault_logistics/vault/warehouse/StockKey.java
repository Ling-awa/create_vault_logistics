package io.github.Ling.create_vault_logistics.vault.warehouse;

import net.minecraft.world.item.ItemStack;

/**
 * 物品库存键：只比较“物品 + 数据组件”，不比较数量。
 *
 * <p>不同 NBT/组件 = 不同键；这是整理任务里“不可堆叠/低数量物品”判断的基础。
 */
public final class StockKey {

    private final ItemStack prototype;
    private final int hash;

    private StockKey(ItemStack prototype) {
        this.prototype = prototype.copyWithCount(1);
        this.hash = ItemStack.hashItemAndComponents(this.prototype);
    }

    public static StockKey of(ItemStack stack) {
        if (stack.isEmpty()) {
            throw new IllegalArgumentException("Cannot create a stock key for an empty stack");
        }
        return new StockKey(stack);
    }

    public ItemStack prototype() {
        return prototype.copy();
    }

    public boolean matches(ItemStack stack) {
        return !stack.isEmpty() && ItemStack.isSameItemSameComponents(prototype, stack);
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
