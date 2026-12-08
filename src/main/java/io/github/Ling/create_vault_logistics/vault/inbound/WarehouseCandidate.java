package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.content.logistics.filter.FilterItemStack;

import io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshot;
import io.github.Ling.create_vault_logistics.vault.compat.ccb.GasCompatLoader;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 一个可入库的仓库目标（通常是站点发布出来的）。
 *
 * @param address  站点地址
 * @param priority 越大越优先
 * @param order    同优先级时的列表顺序，越小越靠前
 * @param filter   Create FilterItem；空 = 接受全部
 * @param contents 仓库当前已有物品（用于"同类亲和"）
 * @param capacity 容量快照；规划时会先复制
 */
public record WarehouseCandidate(String address, int priority, int order, ItemStack filter,
                                 List<ItemStack> contents, CapacitySnapshot capacity) {

    public WarehouseCandidate {
        filter = filter == null ? ItemStack.EMPTY : filter.copy();
        contents = copyStacks(contents);
        capacity = capacity.copy();
    }

    public boolean hasItem(ItemStack stack) {
        for (ItemStack present : contents) {
            if (!present.isEmpty() && ItemStack.isSameItemSameComponents(present, stack)) {
                return true;
            }
        }
        return false;
    }

    public boolean hasFilter() {
        return !filter.isEmpty();
    }

    public boolean accepts(Level level, ItemStack stack) {
        if (filter.isEmpty()) {
            return true;
        }
        if (GasCompatLoader.isGasFilterItem(filter)) {
            return false;
        }
        return FilterItemStack.of(filter).test(level, stack, false);
    }

    private static List<ItemStack> copyStacks(List<ItemStack> source) {
        List<ItemStack> copies = new ArrayList<>(source.size());
        for (ItemStack stack : source) {
            if (!stack.isEmpty()) {
                copies.add(stack.copy());
            }
        }
        return List.copyOf(copies);
    }
}
