package io.github.Ling.create_vault_logistics.vault.warehouse;


import net.minecraft.world.item.ItemStack;

/**
 * 物品库存键：只比较“物品 + 数据组件”，不比较数量。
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
        return stack.copy();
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
