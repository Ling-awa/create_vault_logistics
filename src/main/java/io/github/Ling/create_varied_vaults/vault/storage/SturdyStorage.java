package io.github.Ling.create_varied_vaults.vault.storage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/**
 * 坚固板：**计件额度**模型（PLAN §4.2，用户 2026-12-04 口径）。
 * <p>规则只有三条，但每一条都不能含糊：
 * <ol>
 *   <li>每方块有 N 件的总额度（400/800/1200/2000），任何物品**一件算 1**——10 个圆石算 10，
 *       10 本不同的附魔书也算 10，不看能不能堆叠；</li>
 *   <li>一格仍然放一组（可堆叠 64，不可堆叠 1），所以所有格子的件数之和 ≤ 总额度；</li>
 *   <li>格数 = 额度：最坏情况（全是不可堆叠物）刚好一格一件占满。</li>
 * </ol>
 *
 * <p>额度是**跨格共享**的：{@link #insertItem} 每次都先看 {@link #usedUnits()} 还剩多少，
 * 所以机器逐个格子填也超不过。
 *
 * <p><b>v1.34 的存档去重</b>：运行时仍是普通槽位（Create 管道/打包机要的就是这个视图），
 * 但保存时按 {@code ItemStack.isSameItemSameComponents} 聚合成
 * {@code {Item, Count}} 列表——2000 本**相同**的复杂 NBT 书只写一份 NBT + Count=2000，
 * 不再像旧格式那样每个槽位重复一份。不同的复杂 NBT 仍然各存一份（这是 AE2/Omini Cells
 * 也绕不开的字节数）。旧版本的 {@code Items}/{@code Slot} 格式仍能读入。
 */
public final class SturdyStorage extends VaultStorage {

    /** 新存档格式版本；没有这个标记的 payload 按旧 ItemStackHandler 格式读。 */
    private static final int FORMAT_VERSION = 2;
    private static final String TAG_FORMAT = "SturdyFormat";
    private static final String TAG_ENTRIES = "Entries";
    private static final String TAG_ITEM = "Item";
    private static final String TAG_COUNT = "Count";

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

    /**
     * 按 {@code item + components} 聚合当前槽位。哈希只用来分桶，最终仍用
     * {@link ItemStack#isSameItemSameComponents} 精确比较，碰撞不会合并错。
     */
    private List<CountedStack> countedStacks() {
        List<CountedStack> entries = new ArrayList<>();
        Map<Integer, List<CountedStack>> buckets = new HashMap<>();
        for (int slot = 0; slot < getSlots(); slot++) {
            ItemStack stack = getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            int hash = ItemStack.hashItemAndComponents(stack);
            List<CountedStack> bucket = buckets.computeIfAbsent(hash, key -> new ArrayList<>());
            CountedStack found = null;
            for (CountedStack candidate : bucket) {
                if (ItemStack.isSameItemSameComponents(candidate.prototype, stack)) {
                    found = candidate;
                    break;
                }
            }
            if (found == null) {
                found = new CountedStack(stack.copyWithCount(1));
                bucket.add(found);
                entries.add(found);
            }
            found.count += stack.getCount();
        }
        return entries;
    }

    @Override
    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Size", budget);
        tag.putInt(TAG_FORMAT, FORMAT_VERSION);

        ListTag list = new ListTag();
        for (CountedStack entry : countedStacks()) {
            CompoundTag encoded = new CompoundTag();
            encoded.put(TAG_ITEM, entry.prototype.save(registries));
            encoded.putInt(TAG_COUNT, entry.count);
            list.add(encoded);
        }
        tag.put(TAG_ENTRIES, list);
        return tag;
    }

    @Override
    public void load(CompoundTag payload, HolderLookup.Provider registries) {
        for (int slot = 0; slot < getSlots(); slot++) {
            stacks.set(slot, ItemStack.EMPTY);
        }
        usedCache = -1;

        if (payload.contains(TAG_ENTRIES, Tag.TAG_LIST)) {
            ListTag list = payload.getList(TAG_ENTRIES, Tag.TAG_COMPOUND);
            int slot = 0;
            for (int i = 0; i < list.size() && slot < getSlots(); i++) {
                CompoundTag encoded = list.getCompound(i);
                ItemStack prototype = io.github.Ling.create_varied_vaults.vault.data.MissingItemHelper
                    .parseOrPlaceholder(registries, encoded.getCompound(TAG_ITEM), false);
                int count = encoded.getInt(TAG_COUNT);
                if (prototype.isEmpty() || count <= 0) {
                    continue;
                }
                int max = Math.max(1, prototype.getMaxStackSize());
                while (count > 0 && slot < getSlots()) {
                    int put = Math.min(count, max);
                    stacks.set(slot++, prototype.copyWithCount(put));
                    count -= put;
                }
            }
            usedCache = -1;
            return;
        }

        // 旧格式：ItemStackHandler 的 Size + Items[{Slot, Item}]；仍然读，避免旧存档丢内容。
        CompoundTag legacy = payload.copy();
        legacy.putInt("Size", budget);
        io.github.Ling.create_varied_vaults.vault.data.MissingItemHelper.rewriteLegacyItems(legacy, registries);
        deserializeNBT(registries, legacy);
        usedCache = -1;
    }

    @Override
    public void dropContents(ServerLevel level, BlockPos pos) {
        // 先聚合再掉：2000 本相同的书不会变成 2000 个实体；不同的物品仍按各自数量掉。
        for (CountedStack entry : countedStacks()) {
            dropStack(level, pos, entry.prototype, entry.count);
        }
        for (int slot = 0; slot < getSlots(); slot++) {
            stacks.set(slot, ItemStack.EMPTY);
        }
        usedCache = 0;
    }

    private static final class CountedStack {
        private final ItemStack prototype;
        private int count;

        private CountedStack(ItemStack prototype) {
            this.prototype = prototype;
            this.count = 0;
        }
    }
}
