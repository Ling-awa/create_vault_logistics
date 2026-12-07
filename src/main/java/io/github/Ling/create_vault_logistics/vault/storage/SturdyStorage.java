package io.github.Ling.create_vault_logistics.vault.storage;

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
 *
 * <p>规则：
 * <ol>
 *   <li>每方块有 N 件的总额度（400/800/1200/2000），任何物品**一件算 1**；</li>
 *   <li>同一 {@code item+components} 在对外视图里只占**一个槽**，数量用 count 表示；</li>
 *   <li>对外再多一个空槽用于接收新类型；额度满时没有空槽。</li>
 * </ol>
 *
 * <p><b>为什么不是一个类型一个真实 ItemStackHandler 槽：</b>坚固板如果暴露 2,000 个槽，
 * 3×3×9 就是 162,000 个槽；Jade、Create 打包机、仓库管理员、AE2 Storage Bus 等
 * 按 {@code getSlots()} 全扫的消费者会随容量线性变慢。现在对外槽数 = 类型数 + 1。
 *
 * <p>数量可以超过物品最大堆叠（和 {@link BrassStorage} 一样），
 * {@link #extractItem} 一次最多给一组；管道/打包机重复调用即可。
 */
public final class SturdyStorage extends VaultStorage {

    /** 新存档格式版本；没有这个标记的 payload 按旧 ItemStackHandler 格式读。 */
    private static final int FORMAT_VERSION = 2;
    private static final String TAG_FORMAT = "SturdyFormat";
    private static final String TAG_ENTRIES = "Entries";
    private static final String TAG_ITEM = "Item";
    private static final String TAG_COUNT = "Count";

    private final int budget;
    private final List<Entry> entries = new ArrayList<>();
    private final Map<Integer, List<Entry>> byHash = new HashMap<>();
    private int usedCache = -1;

    public SturdyStorage(int budget) {
        // 不把 budget 当作 ItemStackHandler 的数组大小：对外槽位是动态的。
        super(0);
        this.budget = Math.max(1, budget);
    }

    public int budget() {
        return budget;
    }

    public int typeCount() {
        return entries.size();
    }

    /** 已经用掉的件数。 */
    @Override
    public int usedUnits() {
        if (usedCache < 0) {
            int sum = 0;
            for (Entry entry : entries) {
                sum += entry.count;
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
    public io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshot capacitySnapshot() {
        return io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshots
            .sturdy(budget - usedUnits());
    }

    @Override
    public int getSlots() {
        // 每个类型一个可见槽；额度没满时再给一个空槽接收新类型。
        return entries.size() + (usedUnits() < budget ? 1 : 0);
    }

    @Override
    public int getSlotLimit(int slot) {
        return budget;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        if (slot < 0 || slot >= entries.size()) {
            return ItemStack.EMPTY;
        }
        Entry entry = entries.get(slot);
        return entry.prototype.copyWithCount(entry.count);
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        if (slot < 0 || slot > entries.size()) {
            return;
        }
        if (slot < entries.size()) {
            removeEntryAt(slot);
        }
        if (!stack.isEmpty()) {
            addEntry(stack);
        }
        usedCache = -1;
        notifyChanged();
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        if (stack.isEmpty()) {
            return true;
        }
        if (slot < 0 || slot > entries.size()) {
            return false;
        }
        if (slot < entries.size()) {
            return ItemStack.isSameItemSameComponents(entries.get(slot).prototype, stack);
        }
        return usedUnits() < budget;
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (slot < 0 || slot > entries.size()) {
            return stack;
        }

        Entry existing = slot < entries.size() ? entries.get(slot) : findEntry(stack);
        if (slot < entries.size()
            && !ItemStack.isSameItemSameComponents(existing.prototype, stack)) {
            return stack;
        }

        int remaining = budget - usedUnits();
        if (remaining <= 0) {
            return stack;
        }
        int added = Math.min(stack.getCount(), remaining);
        if (added <= 0) {
            return stack;
        }
        if (!simulate) {
            if (existing != null) {
                existing.count += added;
            } else {
                addNewEntry(stack, added);
            }
            usedCache = -1;
            notifyChanged();
        }
        return added == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - added);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (slot < 0 || slot >= entries.size() || amount <= 0) {
            return ItemStack.EMPTY;
        }
        Entry entry = entries.get(slot);
        int max = Math.max(1, entry.prototype.getMaxStackSize());
        int extracted = Math.min(Math.min(amount, entry.count), max);
        if (extracted <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack out = entry.prototype.copyWithCount(extracted);
        if (!simulate) {
            entry.count -= extracted;
            if (entry.count <= 0) {
                removeEntryAt(slot);
            }
            usedCache = -1;
            notifyChanged();
        }
        return out;
    }

    @Override
    public void clearAll() {
        if (entries.isEmpty()) {
            return;
        }
        entries.clear();
        byHash.clear();
        usedCache = -1;
        notifyChanged();
    }

    @Override
    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Size", budget);
        tag.putInt(TAG_FORMAT, FORMAT_VERSION);

        ListTag list = new ListTag();
        for (Entry entry : entries) {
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
        entries.clear();
        byHash.clear();
        usedCache = -1;

        if (payload.contains(TAG_ENTRIES, Tag.TAG_LIST)) {
            ListTag list = payload.getList(TAG_ENTRIES, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag encoded = list.getCompound(i);
                ItemStack prototype = io.github.Ling.create_vault_logistics.vault.data.MissingItemHelper
                    .parseOrPlaceholder(registries, encoded.getCompound(TAG_ITEM), false);
                int count = encoded.getInt(TAG_COUNT);
                if (prototype.isEmpty() || count <= 0) {
                    continue;
                }
                addEntry(prototype.copyWithCount(count));
            }
            usedCache = -1;
            return;
        }

        // 旧格式：ItemStackHandler 的 Items[{Slot, Item}]；逐条读入，未知 id 走占位物。
        ListTag items = payload.getList("Items", Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) {
            CompoundTag encoded = items.getCompound(i);
            CompoundTag clean = encoded.copy();
            clean.remove("Slot");
            ItemStack stack = io.github.Ling.create_vault_logistics.vault.data.MissingItemHelper
                .parseOrPlaceholder(registries, clean, true);
            if (!stack.isEmpty()) {
                addEntry(stack);
            }
        }
        usedCache = -1;
    }

    @Override
    public void dropContents(ServerLevel level, BlockPos pos) {
        for (Entry entry : new ArrayList<>(entries)) {
            dropStack(level, pos, entry.prototype, entry.count);
        }
        entries.clear();
        byHash.clear();
        usedCache = 0;
    }

    // ------------------------------------------------------------------ 内部

    private Entry findEntry(ItemStack stack) {
        int hash = ItemStack.hashItemAndComponents(stack);
        for (Entry candidate : byHash.getOrDefault(hash, List.of())) {
            if (ItemStack.isSameItemSameComponents(candidate.prototype, stack)) {
                return candidate;
            }
        }
        return null;
    }

    private void addEntry(ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        int count = Math.min(stack.getCount(), budget - usedUnits());
        if (count <= 0) {
            return;
        }
        Entry existing = findEntry(stack);
        if (existing != null) {
            existing.count += count;
        } else {
            addNewEntry(stack, count);
        }
        usedCache = -1;
    }

    private void addNewEntry(ItemStack stack, int count) {
        Entry entry = new Entry(stack.copyWithCount(1), count);
        entries.add(entry);
        byHash.computeIfAbsent(ItemStack.hashItemAndComponents(entry.prototype), ignored -> new ArrayList<>())
            .add(entry);
        usedCache = -1;
    }

    private void removeEntryAt(int slot) {
        Entry removed = entries.remove(slot);
        List<Entry> bucket = byHash.get(ItemStack.hashItemAndComponents(removed.prototype));
        if (bucket != null) {
            bucket.remove(removed);
            if (bucket.isEmpty()) {
                byHash.remove(ItemStack.hashItemAndComponents(removed.prototype));
            }
        }
        usedCache = -1;
    }

    private static final class Entry {
        private final ItemStack prototype;
        private int count;

        private Entry(ItemStack prototype, int count) {
            this.prototype = prototype;
            this.count = count;
        }
    }
}
