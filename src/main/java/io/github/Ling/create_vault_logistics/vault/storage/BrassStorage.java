package io.github.Ling.create_vault_logistics.vault.storage;

import java.util.Arrays;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * 黄铜：**类型表 + 大整数计数**（PLAN §4.3，用户 2026-12-04 口径）。
 *
 * <p>一格 = 一种物品（按 {@code ItemStack.isSameItemSameComponents} 判同，1.21 的组件即"区分 NBT"），
 * 每方块 1/2/3/5 种，每种最多 {@link Integer#MAX_VALUE} 件。
 *
 * <p>对外是普通 {@code IItemHandler}，**读取和抽取刻意不对称**（用户 2026-12-04 定，参考
 * Create Specialized Infinite Vaults 的做法）：
 * <ul>
 *   <li>{@link #getStackInSlot} 返回**真实数量**（最多 {@link Integer#MAX_VALUE}）——库存摘要/股票机/
 *       工厂面板读的就是 {@code getCount()}，封顶成一组会让它们以为这里只有 64 个；</li>
 *   <li>{@link #extractItem} 一次最多给一组——这样 {@code amount = 10^9} 不会变成一个 10^9 件的
 *       非法 ItemStack 漏给别的模组，吞吐也不会突然变成"一 tick 搬走一千万"。</li>
 * </ul>
 * Create 的 {@code ItemHelper.extract} 本来也只按 {@code slotStack.getMaxStackSize()} 一组一组地要，
 * 所以"读得多、取得少"不会让它的抽取路径出问题。自己人（tooltip / 自检 / 以后护目镜）用
 * {@link #amountInSlot} 拿精确数字。
 *
 * <p>不塞进父类的格子数组：这里真正的存储是 {@link Entry} 表，继承 {@code ItemStackHandler}
 * 只是为了满足父类 {@code getInventoryOfBlock()} 的签名（见 {@link VaultStorage} 的说明）。
 */
public final class BrassStorage extends VaultStorage {

    /** 一种最多能存多少件。 */
    public static final int MAX_AMOUNT = Integer.MAX_VALUE;

    private static final String KEY_TYPES = "Types";

    private record Entry(ItemStack prototype, int amount) {
    }

    private final int types;
    private final Entry[] entries;

    public BrassStorage(int types) {
        super(Math.max(1, types));
        this.types = Math.max(1, types);
        this.entries = new Entry[this.types];
    }

    /** 真实数量（内部接口：tooltip / 自检 / 以后护目镜用）。 */
    public int amountInSlot(int slot) {
        checkSlot(slot);
        Entry entry = entries[slot];
        return entry == null ? 0 : entry.amount;
    }

    /** 该种的样板（数量固定 1，带全部组件）；空格返回空。 */
    public ItemStack prototypeInSlot(int slot) {
        checkSlot(slot);
        Entry entry = entries[slot];
        return entry == null ? ItemStack.EMPTY : entry.prototype.copy();
    }

    @Override
    public int getSlots() {
        return types;
    }

    @Override
    public int getSlotLimit(int slot) {
        // 一格最多能装到种类上限：读真实数量时，槽上限也得跟着说真话。
        return MAX_AMOUNT;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        checkSlot(slot);
        Entry entry = entries[slot];
        if (entry == null) {
            return ItemStack.EMPTY;
        }
        // 真实数量（可能 > 64）：库存摘要、股票机、工厂面板都靠这个数字。
        return entry.prototype.copyWithCount(entry.amount);
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        checkSlot(slot);
        entries[slot] = stack.isEmpty()
            ? null
            : new Entry(stack.copyWithCount(1), Math.min(stack.getCount(), MAX_AMOUNT));
        notifyChanged();
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        checkSlot(slot);
        Entry entry = entries[slot];
        return entry == null || ItemStack.isSameItemSameComponents(entry.prototype, stack);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        checkSlot(slot);
        Entry entry = entries[slot];

        if (entry == null) {
            int added = Math.min(stack.getCount(), MAX_AMOUNT);
            if (!simulate) {
                entries[slot] = new Entry(stack.copyWithCount(1), added);
                notifyChanged();
            }
            return added >= stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - added);
        }

        if (!ItemStack.isSameItemSameComponents(entry.prototype, stack)) {
            return stack;
        }

        int space = MAX_AMOUNT - entry.amount;
        int added = Math.min(stack.getCount(), Math.max(0, space));
        if (added <= 0) {
            return stack;
        }
        if (!simulate) {
            entries[slot] = new Entry(entry.prototype, entry.amount + added);
            notifyChanged();
        }
        return added >= stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - added);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (amount <= 0) {
            return ItemStack.EMPTY;
        }
        checkSlot(slot);
        Entry entry = entries[slot];
        if (entry == null) {
            return ItemStack.EMPTY;
        }
        int extracted = Math.min(Math.min(amount, entry.amount), Math.max(1, entry.prototype.getMaxStackSize()));
        if (extracted <= 0) {
            return ItemStack.EMPTY;
        }
        if (!simulate) {
            if (entry.amount == extracted) {
                entries[slot] = null;
            } else {
                entries[slot] = new Entry(entry.prototype, entry.amount - extracted);
            }
            notifyChanged();
        }
        return entry.prototype.copyWithCount(extracted);
    }

    @Override
    public int usedUnits() {
        int used = 0;
        for (Entry entry : entries) {
            if (entry != null) {
                used++;
            }
        }
        return used;
    }

    @Override
    public int capacityUnits() {
        return types;
    }

    /** Total items currently held across all brass type slots. */
    public long itemCount() {
        long total = 0;
        for (Entry entry : entries) {
            if (entry != null) {
                total += entry.amount;
            }
        }
        return total;
    }

    /** The theoretical item capacity of all type slots. */
    public long itemCapacity() {
        return (long) types * MAX_AMOUNT;
    }

    @Override
    public io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshot capacitySnapshot() {
        java.util.List<ItemStack> prototypes = new java.util.ArrayList<>();
        java.util.List<Integer> amounts = new java.util.ArrayList<>();
        int used = 0;
        for (Entry entry : entries) {
            if (entry != null) {
                prototypes.add(entry.prototype);
                amounts.add(entry.amount);
                used++;
            }
        }
        return io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshots
            .brass(prototypes, amounts, types - used);
    }

    // ------------------------------------------------------------------ 存盘

    @Override
    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (int slot = 0; slot < types; slot++) {
            Entry entry = entries[slot];
            if (entry == null) {
                continue;
            }
            CompoundTag entryTag = new CompoundTag();
            entryTag.putInt("Slot", slot);
            // 注意：ItemStack#save 会把结果**返回**（可能是一个新 tag），不能只依赖传进去的那个。
            entryTag.put("Item", entry.prototype.save(registries, new CompoundTag()));
            entryTag.putInt("Amount", entry.amount);
            list.add(entryTag);
        }
        tag.put(KEY_TYPES, list);
        return tag;
    }

    @Override
    public void load(CompoundTag payload, HolderLookup.Provider registries) {
        Arrays.fill(entries, null);
        if (payload.contains(KEY_TYPES)) {
            readTypes(payload, registries);
        } else if (payload.contains("Items")) {
            // P1 的临时形态（物品槽）留下的记录：把每叠并进类型表，别让升级开局丢内容。
            importItemSlots(payload, registries);
        }
        notifyChanged();
    }

    private void readTypes(CompoundTag payload, HolderLookup.Provider registries) {
        ListTag list = payload.getList(KEY_TYPES, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entryTag = list.getCompound(i);
            int slot = entryTag.getInt("Slot");
            if (slot < 0 || slot >= types || entries[slot] != null) {
                continue;
            }
            ItemStack prototype = io.github.Ling.create_vault_logistics.vault.data.MissingItemHelper
                .parseOrPlaceholder(registries, entryTag.getCompound("Item"), false);
            if (prototype.isEmpty()) {
                continue;
            }
            int amount = Math.max(1, Math.min(entryTag.getInt("Amount"), MAX_AMOUNT));
            entries[slot] = new Entry(prototype.copyWithCount(1), amount);
        }
    }

    private void importItemSlots(CompoundTag payload, HolderLookup.Provider registries) {
        CompoundTag rewritten = io.github.Ling.create_vault_logistics.vault.data.MissingItemHelper
            .rewriteLegacyItems(payload.copy(), registries);
        ItemStackHandler legacy = new ItemStackHandler(0);
        legacy.deserializeNBT(registries, rewritten);
        for (int slot = 0; slot < legacy.getSlots(); slot++) {
            absorb(legacy.getStackInSlot(slot));
        }
    }

    /**
     * 把一叠并进类型表：同种累加、否则占一个空类型位。
     * 类型位不够时这一叠只能丢——P1 的临时形态（物品槽）本来就可能有几十种，而黄铜只有 1–5 个位；
     * 这是开发期存档的迁移路径，正常存档不会走到。
     */
    private void absorb(ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        for (int slot = 0; slot < types; slot++) {
            Entry entry = entries[slot];
            if (entry != null && ItemStack.isSameItemSameComponents(entry.prototype, stack)) {
                long sum = (long) entry.amount + stack.getCount();
                entries[slot] = new Entry(entry.prototype, (int) Math.min(sum, MAX_AMOUNT));
                return;
            }
        }
        for (int slot = 0; slot < types; slot++) {
            if (entries[slot] == null) {
                entries[slot] = new Entry(stack.copyWithCount(1), Math.min(stack.getCount(), MAX_AMOUNT));
                return;
            }
        }
    }

    @Override
    public void dropContents(ServerLevel level, BlockPos pos) {
        for (int slot = 0; slot < types; slot++) {
            Entry entry = entries[slot];
            if (entry == null) {
                continue;
            }
            dropStack(level, pos, entry.prototype, entry.amount);
            entries[slot] = null;
        }
        notifyChanged();
    }

    private void checkSlot(int slot) {
        if (slot < 0 || slot >= types) {
            throw new RuntimeException("Brass type slot " + slot + " not in [0," + types + ")");
        }
    }
}
