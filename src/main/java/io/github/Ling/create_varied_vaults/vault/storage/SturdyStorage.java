package io.github.Ling.create_varied_vaults.vault.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/**
 * 坚固板：**计件额度**模型（PLAN §4.2，用户 2026-12-04 口径）。
 *
 * <p>规则只有三条，但每一条都不能含糊：
 * <ol>
 *   <li>每方块有 N 件的总额度（400/800/1200/2000），任何物品**一件算 1**——10 个圆石算 10，
 *       10 本不同的附魔书也算 10，不看能不能堆叠；</li>
 *   <li>一格仍然放一组（可堆叠 64，不可堆叠 1），所以"所有格子的件数之和 ≤ 总额度"；</li>
 *   <li>格数 = 额度：最坏情况（全是不可堆叠物）刚好一格一件占满。</li>
 * </ol>
 *
 * <p>额度是**跨格共享**的：{@link #insertItem} 每次都先看 {@link #usedUnits()} 还剩多少，
 * 所以机器逐个格子塞也超不了。序列化沿用 {@code ItemStackHandler} 的稀疏 {@code Items} 列表
 * （它本来就只写非空格），不需要自定义格式。
 */
public final class SturdyStorage extends VaultStorage {

    private final int budget;
    private int usedCache = -1;

    public SturdyStorage(int budget) {
        super(Math.max(1, budget));
        this.budget = Math.max(1, budget);
    }

    public int budget() {
        return budget;
    }

    /** 已经用掉的件数（缓存，内容一变就失效）。 */
    @Override
    public int usedUnits() {
        if (usedCache < 0) {
            int sum = 0;
            for (int slot = 0; slot < getSlots(); slot++) {
                sum += getStackInSlot(slot).getCount();
            }
            usedCache = sum;
        }
        return usedCache;
    }

    @Override
    public int capacityUnits() {
        return budget;
    }

    @Override
    protected void onContentsChanged(int slot) {
        usedCache = -1;
        super.onContentsChanged(slot);
    }

    @Override
    protected void onLoad() {
        usedCache = -1;
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        validateSlotIndex(slot);
        if (!isItemValid(slot, stack)) {
            return stack;
        }

        int remainingBudget = budget - usedUnits();
        if (remainingBudget <= 0) {
            return stack;
        }

        ItemStack existing = getStackInSlot(slot);
        int limit;
        if (existing.isEmpty()) {
            limit = Math.min(getStackLimit(slot, stack), remainingBudget);
        } else {
            if (!ItemStack.isSameItemSameComponents(stack, existing)) {
                return stack;
            }
            limit = Math.min(getStackLimit(slot, stack) - existing.getCount(), remainingBudget);
        }
        if (limit <= 0) {
            return stack;
        }

        int added = Math.min(stack.getCount(), limit);
        if (!simulate) {
            if (existing.isEmpty()) {
                stacks.set(slot, stack.copyWithCount(added));
            } else {
                existing.grow(added);
            }
            onContentsChanged(slot);
        }
        return added == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - added);
    }

    @Override
    public CompoundTag save(HolderLookup.Provider registries) {
        return serializeNBT(registries);
    }

    @Override
    public void load(CompoundTag payload, HolderLookup.Provider registries) {
        CompoundTag tag = payload.copy();
        tag.putInt("Size", budget);
        deserializeNBT(registries, tag);
        usedCache = -1;
    }

    @Override
    public void dropContents(ServerLevel level, BlockPos pos) {
        for (int slot = 0; slot < getSlots(); slot++) {
            ItemStack stack = getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            Block.popResource(level, pos, stack);
            setStackInSlot(slot, ItemStack.EMPTY);
        }
    }
}
