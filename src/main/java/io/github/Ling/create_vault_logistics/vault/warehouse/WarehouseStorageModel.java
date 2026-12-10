package io.github.Ling.create_vault_logistics.vault.warehouse;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;

import net.minecraft.world.item.ItemStack;

/**
 * 规划期使用的可模拟库存。它和真实容器分开，允许先“抽走”要搬的物品、再尝试插入目标，
 * 从而在不碰真实库存的情况下算出完整方案。
 *
 * <p>模型同时维护两层占用：
 * <ul>
 *   <li>真实库存：用于统计总量、判断阈值、抽取源物品；</li>
 *   <li>容量占用：真实库存 + 本轮计划搬入的物品 + 检查站已经承诺给目标的在途预留。</li>
 * </ul>
 * 预留只占容量，不会出现在真实库存或全库总量里，所以不会把物品误判成“已经到货”。
 *
 * <p>三种物品容器语义不同：
 * <ul>
 *   <li>普通槽位：每格最多一组，插入会先补同类未满格，再占空格；</li>
 *   <li>坚固板：所有物品按件数共用一个额度，没有类型上限；</li>
 *   <li>黄铜：每种物品占一个类型位，同种数量最多 {@link Integer#MAX_VALUE}。</li>
 * </ul>
 */
abstract class WarehouseStorageModel {

    abstract long amount(StockKey key);

    abstract long freeFor(ItemStack stack);

    abstract long insert(ItemStack stack);

    abstract long extract(StockKey key, long amount);

    abstract List<ItemStack> stacks(StockKey key);

    abstract Set<StockKey> keys();

    /**
     * 预留未来会到达的数量：只减少可用容量，不改变真实库存、总量或类型数量。
     * 调用方已经保证这些物品会被送到该容器。
     */
    abstract void reserve(ItemStack stack);

    /** 普通槽位才有“部分堆叠”概念；坚固板/黄铜返回空。 */
    List<ItemStack> slots() {
        return List.of();
    }

    static WarehouseStorageModel general(List<ItemStack> contents, int slots) {
        return new General(contents, slots);
    }

    static WarehouseStorageModel sturdy(int budget, List<ItemStack> contents) {
        return new Sturdy(budget, contents);
    }

    static WarehouseStorageModel brass(int types, List<ItemStack> contents) {
        return new Brass(types, contents);
    }

    private static final class General extends WarehouseStorageModel {

        private final List<ItemStack> slots;
        /** 真实槽位 + 计划搬入 + 在途预留；只用于容量判断。 */
        private final List<ItemStack> capacity;

        private General(List<ItemStack> contents, int slotCount) {
            slots = new ArrayList<>(Math.max(0, slotCount));
            for (int i = 0; i < slotCount; i++) {
                slots.add(ItemStack.EMPTY);
            }
            // Preserve the real slot layout. Linking two vaults does not merge
            // existing partial stacks, so constructing the model must not call
            // insert() here: doing so would compact 10+20 into one 30 stack and
            // overestimate the number of free slots.
            for (int i = 0; i < Math.min(slotCount, contents.size()); i++) {
                ItemStack stack = contents.get(i);
                if (!stack.isEmpty()) {
                    slots.set(i, stack.copy());
                }
            }
            capacity = new ArrayList<>(slots.size());
            for (ItemStack stack : slots) {
                capacity.add(clean(stack));
            }
        }

        @Override
        long amount(StockKey key) {
            long total = 0;
            for (ItemStack stack : slots) {
                if (key.matches(stack)) {
                    total += stack.getCount();
                }
            }
            return total;
        }

        @Override
        long freeFor(ItemStack stack) {
            return freeIn(capacity, stack);
        }

        @Override
        long insert(ItemStack stack) {
            return insertInto(capacity, stack);
        }

        @Override
        long extract(StockKey key, long amount) {
            long removed = extractFrom(slots, key, amount);
            if (removed > 0) {
                extractFrom(capacity, key, removed);
            }
            return removed;
        }

        @Override
        void reserve(ItemStack stack) {
            insertInto(capacity, stack);
        }

        @Override
        List<ItemStack> stacks(StockKey key) {
            List<ItemStack> result = new ArrayList<>();
            for (ItemStack stack : slots) {
                if (key.matches(stack)) {
                    result.add(stack.copy());
                }
            }
            return result;
        }

        @Override
        Set<StockKey> keys() {
            Set<StockKey> result = new LinkedHashSet<>();
            for (ItemStack stack : slots) {
                if (!stack.isEmpty()) {
                    result.add(StockKey.of(stack));
                }
            }
            return result;
        }

        @Override
        List<ItemStack> slots() {
            return slots;
        }
    }

    private static long freeIn(List<ItemStack> slots, ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        ItemStack wanted = clean(stack);
        long free = 0;
        int max = Math.max(1, wanted.getMaxStackSize());
        for (ItemStack slot : slots) {
            if (slot.isEmpty()) {
                free += max;
            } else if (ItemStack.isSameItemSameComponents(slot, wanted)) {
                free += Math.max(0, max - slot.getCount());
            }
        }
        return free;
    }

    private static long insertInto(List<ItemStack> slots, ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        ItemStack wanted = clean(stack);
        long remaining = wanted.getCount();
        int max = Math.max(1, wanted.getMaxStackSize());
        // Fill matching partial slots first, exactly like ItemStackHandler.
        for (ItemStack slot : slots) {
            if (remaining <= 0) {
                break;
            }
            if (slot.isEmpty() || !ItemStack.isSameItemSameComponents(slot, wanted)) {
                continue;
            }
            int space = Math.max(0, max - slot.getCount());
            int moved = (int) Math.min(remaining, space);
            if (moved > 0) {
                slot.grow(moved);
                remaining -= moved;
            }
        }
        for (int i = 0; i < slots.size() && remaining > 0; i++) {
            if (!slots.get(i).isEmpty()) {
                continue;
            }
            int moved = (int) Math.min(remaining, max);
            slots.set(i, wanted.copyWithCount(moved));
            remaining -= moved;
        }
        return wanted.getCount() - remaining;
    }

    private static ItemStack clean(ItemStack stack) {
        ItemStack clean = stack.copy();
        clean.remove(AllVaults.REBALANCE_TARGET.get());
        return clean;
    }

    private static long extractFrom(List<ItemStack> slots, StockKey key, long amount) {
        if (amount <= 0) {
            return 0;
        }
        long remaining = amount;
        for (int i = 0; i < slots.size() && remaining > 0; i++) {
            ItemStack slot = slots.get(i);
            if (!key.matches(slot)) {
                continue;
            }
            int moved = (int) Math.min(remaining, slot.getCount());
            if (moved <= 0) {
                continue;
            }
            slot.shrink(moved);
            remaining -= moved;
            if (slot.isEmpty()) {
                slots.set(i, ItemStack.EMPTY);
            }
        }
        return amount - remaining;
    }

    private static final class Sturdy extends WarehouseStorageModel {

        private final int budget;
        private final Map<StockKey, Long> counts = new LinkedHashMap<>();
        /** 已承诺但还没到货的件数。 */
        private long reserved;

        private Sturdy(int budget, List<ItemStack> contents) {
            this.budget = Math.max(0, budget);
            for (ItemStack stack : contents) {
                if (!stack.isEmpty()) {
                    insert(stack.copy());
                }
            }
        }

        private long used() {
            long total = 0;
            for (long count : counts.values()) {
                total += count;
            }
            return total;
        }

        @Override
        long amount(StockKey key) {
            return counts.getOrDefault(key, 0L);
        }

        @Override
        long freeFor(ItemStack stack) {
            return stack.isEmpty() ? 0 : Math.max(0, budget - used() - reserved);
        }

        @Override
        long insert(ItemStack stack) {
            if (stack.isEmpty()) {
                return 0;
            }
            long accepted = Math.min(stack.getCount(), freeFor(stack));
            if (accepted <= 0) {
                return 0;
            }
            counts.merge(StockKey.of(stack), accepted, Long::sum);
            return accepted;
        }

        @Override
        void reserve(ItemStack stack) {
            if (stack.isEmpty()) {
                return;
            }
            reserved += Math.min(stack.getCount(), freeFor(stack));
        }

        @Override
        long extract(StockKey key, long amount) {
            long current = counts.getOrDefault(key, 0L);
            long removed = Math.min(current, Math.max(0, amount));
            if (removed <= 0) {
                return 0;
            }
            if (removed == current) {
                counts.remove(key);
            } else {
                counts.put(key, current - removed);
            }
            return removed;
        }

        @Override
        List<ItemStack> stacks(StockKey key) {
            long count = counts.getOrDefault(key, 0L);
            if (count <= 0) {
                return List.of();
            }
            List<ItemStack> result = new ArrayList<>();
            long remaining = count;
            int max = Math.max(1, key.prototype().getMaxStackSize());
            while (remaining > 0) {
                int part = (int) Math.min(remaining, max);
                result.add(key.prototype().copyWithCount(part));
                remaining -= part;
            }
            return result;
        }

        @Override
        Set<StockKey> keys() {
            return new LinkedHashSet<>(counts.keySet());
        }
    }

    private static final class Brass extends WarehouseStorageModel {

        private final int types;
        private final Map<StockKey, Long> counts = new LinkedHashMap<>();
        /** 已承诺但还没到货的类型位。 */
        private final Set<StockKey> reservedTypes = new LinkedHashSet<>();

        private Brass(int types, List<ItemStack> contents) {
            this.types = Math.max(0, types);
            for (ItemStack stack : contents) {
                if (!stack.isEmpty()) {
                    insert(stack.copy());
                }
            }
        }

        @Override
        long amount(StockKey key) {
            return counts.getOrDefault(key, 0L);
        }

        @Override
        long freeFor(ItemStack stack) {
            if (stack.isEmpty()) {
                return 0;
            }
            StockKey key = StockKey.of(stack);
            long current = counts.getOrDefault(key, 0L);
            if (current > 0 || reservedTypes.contains(key)) {
                return Math.max(0, Integer.MAX_VALUE - current);
            }
            return counts.size() + reservedTypes.size() < types
                ? Integer.MAX_VALUE : 0;
        }

        @Override
        long insert(ItemStack stack) {
            if (stack.isEmpty()) {
                return 0;
            }
            StockKey key = StockKey.of(stack);
            long current = counts.getOrDefault(key, 0L);
            if (current <= 0) {
                // A reservation for this exact type pre-claims the slot, so fulfilling
                // it must not be blocked by the remaining free type count.
                if (!reservedTypes.remove(key)
                    && counts.size() + reservedTypes.size() >= types) {
                    return 0;
                }
            }
            long accepted = Math.min(stack.getCount(),
                Math.max(0, Integer.MAX_VALUE - current));
            if (accepted <= 0) {
                return 0;
            }
            counts.put(key, current + accepted);
            return accepted;
        }

        @Override
        void reserve(ItemStack stack) {
            if (stack.isEmpty()) {
                return;
            }
            StockKey key = StockKey.of(stack);
            if (counts.containsKey(key) || reservedTypes.contains(key)) {
                return;
            }
            if (counts.size() + reservedTypes.size() < types) {
                reservedTypes.add(key);
            }
        }

        @Override
        long extract(StockKey key, long amount) {
            long current = counts.getOrDefault(key, 0L);
            long removed = Math.min(current, Math.max(0, amount));
            if (removed <= 0) {
                return 0;
            }
            if (removed == current) {
                counts.remove(key);
            } else {
                counts.put(key, current - removed);
            }
            return removed;
        }

        @Override
        List<ItemStack> stacks(StockKey key) {
            long count = counts.getOrDefault(key, 0L);
            if (count <= 0) {
                return List.of();
            }
            List<ItemStack> result = new ArrayList<>();
            long remaining = count;
            int max = Math.max(1, key.prototype().getMaxStackSize());
            while (remaining > 0) {
                int part = (int) Math.min(remaining, max);
                result.add(key.prototype().copyWithCount(part));
                remaining -= part;
            }
            return result;
        }

        @Override
        Set<StockKey> keys() {
            return new LinkedHashSet<>(counts.keySet());
        }
    }
}
