package io.github.Ling.create_vault_logistics.vault.warehouse;

import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;

import net.minecraft.world.item.ItemStack;

/**
 * 物品库存键：只比较“物品 + 数据组件”，不比较数量。
 *
 * <p>不同 NBT/组件 = 不同键；这是整理任务里“不可堆叠/低数量物品”判断的基础。
 * {@code rebalance_target} 是包裹路由用的内部标记，不属于物品身份，因此比较前会剥掉；
 * 否则同一个物品从整理任务回到仓库后会变成一个“新物品”，永远无法与普通库存归并。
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
        clean.remove(AllVaults.REBALANCE_TARGET.get());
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
