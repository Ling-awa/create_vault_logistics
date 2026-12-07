package io.github.Ling.create_vault_logistics.vault.capacity;

import net.minecraft.world.item.ItemStack;

/**
 * 某一时刻、某个仓库的**可插入容量模拟器**。
 *
 * <p>注意：这是模拟器，不是真实库存。检查站/理包机应该先 {@link #copy()} 多份，
 * 在副本上尝试分配，确认能放下后才真正发货。
 *
 * <p>{@link #insert(ItemStack)} 会改变当前快照并返回接受数量；同一个快照可以连续插入多个 stack，
 * 用来模拟一个包裹/一个目标仓库的完整分配。
 */
public interface CapacitySnapshot {

    /** 模拟插入，返回接受的数量；会修改当前快照。 */
    long insert(ItemStack stack);

    /** 复制一份独立快照，用于方案推演而不影响原快照。 */
    CapacitySnapshot copy();

    /** 只试算不修改；默认用副本。 */
    default long freeFor(ItemStack stack) {
        return copy().insert(stack);
    }
}
