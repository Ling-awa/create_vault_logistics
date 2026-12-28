package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

import io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshot;
import io.github.Ling.create_vault_logistics.vault.warehouse.StockKey;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * 在途容量预留：检查站发出包裹前先 reserve；仓库容量快照先减去所有未释放的预留，
 * 再交给 ShipmentPlanner，避免多个在途包裹同时超卖。
 *
 * <p>预留会在目标真正收到物品后不再重复扣量：每条预留在发出时记住目标已有数量，
 * {@link #adjust(String, List, CapacitySnapshot)} 只扣“还没到达”的差额。
 */
public final class ReservationLedger {

    public static final long DEFAULT_TTL_TICKS = 600;

    private final Map<Long, Reservation> reservations = new LinkedHashMap<>();
    private long nextId = 1;

    public long reserve(String address, List<ItemStack> contents, long now, long ttlTicks) {
        return reserve(address, contents, now, ttlTicks, stack -> 0);
    }

    /**
     * @param currentAmount target's existing amount of each stack at forwarding time
     */
    public long reserve(String address, List<ItemStack> contents, long now, long ttlTicks,
                        ToIntFunction<ItemStack> currentAmount) {
        long id = nextId++;
        List<ReservedStack> copies = new ArrayList<>(contents.size());
        for (ItemStack stack : contents) {
            if (stack.isEmpty()) {
                continue;
            }
            int baseline = currentAmount == null ? 0
                : Math.max(0, currentAmount.applyAsInt(stack));
            copies.add(new ReservedStack(stack.copy(), stack.getCount(), baseline));
        }
        reservations.put(id, new Reservation(id, address, List.copyOf(copies),
            now + Math.max(1, ttlTicks)));
        return id;
    }

    public void release(long id) {
        reservations.remove(id);
    }

    public void clear() {
        reservations.clear();
        nextId = 1;
    }

    public int inFlight() {
        return reservations.size();
    }

    public List<Reservation> all() {
        return List.copyOf(reservations.values());
    }

    /**
     * @return number of expired reservations that were removed
     */
    public int releaseExpired(long now) {
        int before = reservations.size();
        reservations.values().removeIf(reservation -> reservation.expiresAt() <= now);
        return before - reservations.size();
    }

    /**
     * 当前仓库容量 - 所有未释放预留。每条预留只扣“基线 + 在途量 - 目标现有量”的正数部分，
     * 所以已经到达的物品不会再次占容量。
     */
    public CapacitySnapshot adjust(String address, CapacitySnapshot actual) {
        return adjust(address, List.of(), actual);
    }

    public CapacitySnapshot adjust(String address, List<ItemStack> actualContents,
                                   CapacitySnapshot actual) {
        return adjust(address, actualContents, actual, Map.of());
    }

    /**
     * @param covered amounts already physically present in staging for this address;
     *                their own plan-time reservation must not reduce the capacity that
     *                is about to accept them
     */
    public CapacitySnapshot adjust(String address, List<ItemStack> actualContents,
                                   CapacitySnapshot actual, Map<StockKey, Long> covered) {
        return adjust(address, stack -> countInt(actualContents, stack), actual, covered);
    }

    /**
     * Count-function variant for callers that already hold a stock snapshot. Avoids
     * scanning the whole target stock list once per reserved item.
     */
    public CapacitySnapshot adjust(String address, ToIntFunction<ItemStack> currentAmount,
                                   CapacitySnapshot actual, Map<StockKey, Long> covered) {
        CapacitySnapshot adjusted = actual.copy();
        for (Aggregate aggregate : aggregates(address, -1L)) {
            long current = currentAmount == null ? 0L
                : Math.max(0, currentAmount.applyAsInt(aggregate.item));
            long alreadyInStaging = covered.getOrDefault(StockKey.of(aggregate.item), 0L);
            long outstanding = aggregate.baseline + aggregate.amount - current - alreadyInStaging;
            if (outstanding > 0) {
                adjusted.insert(aggregate.item.copyWithCount(
                    (int) Math.min(Integer.MAX_VALUE, outstanding)));
            }
        }
        return adjusted;
    }

    /**
     * The amount of each item that is still in flight to this address and not visible in
     * {@code actualContents} yet. This is the same baseline-aware calculation as
     * {@link #adjust}, exposed for planners that build their own capacity model.
     */
    public List<ItemStack> outstanding(String address, List<ItemStack> actualContents,
                                       long now) {
        return outstanding(address, stack -> countInt(actualContents, stack), now);
    }

    /** Count-function variant for callers that already hold a stock snapshot. */
    public List<ItemStack> outstanding(String address, ToIntFunction<ItemStack> currentAmount,
                                       long now) {
        List<ItemStack> result = new ArrayList<>();
        for (Aggregate aggregate : aggregates(address, now)) {
            long current = currentAmount == null ? 0L
                : Math.max(0, currentAmount.applyAsInt(aggregate.item));
            long outstanding = aggregate.baseline + aggregate.amount - current;
            if (outstanding > 0) {
                result.add(aggregate.item.copyWithCount(
                    (int) Math.min(Integer.MAX_VALUE, outstanding)));
            }
        }
        return result;
    }

    private List<Aggregate> aggregates(String address, long now) {
        List<Aggregate> aggregates = new ArrayList<>();
        for (Reservation reservation : reservations.values()) {
            if (!reservation.address().equals(address)) {
                continue;
            }
            if (now >= 0 && reservation.expiresAt() <= now) {
                continue;
            }
            for (ReservedStack reserved : reservation.contents()) {
                Aggregate aggregate = findAggregate(aggregates, reserved.stack());
                if (aggregate == null) {
                    aggregates.add(new Aggregate(reserved.stack(), reserved.amount(),
                        reserved.baseline()));
                } else {
                    aggregate.amount += reserved.amount();
                    aggregate.baseline = Math.min(aggregate.baseline, reserved.baseline());
                }
            }
        }
        return aggregates;
    }

    private static Aggregate findAggregate(List<Aggregate> aggregates, ItemStack item) {
        for (Aggregate aggregate : aggregates) {
            if (ItemStack.isSameItemSameComponents(aggregate.item, item)) {
                return aggregate;
            }
        }
        return null;
    }

    private static long count(List<ItemStack> contents, ItemStack item) {
        long total = 0;
        for (ItemStack stack : contents) {
            if (!stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static int countInt(List<ItemStack> contents, ItemStack item) {
        return (int) Math.min(Integer.MAX_VALUE, count(contents, item));
    }

    // ------------------------------------------------------------------ NBT

    /** Persist all in-flight reservations. */
    public void write(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Reservation reservation : reservations.values()) {
            CompoundTag item = new CompoundTag();
            item.putLong("Id", reservation.id());
            item.putString("Address", reservation.address());
            item.putLong("ExpiresAt", reservation.expiresAt());
            ListTag contents = new ListTag();
            for (ReservedStack reserved : reservation.contents()) {
                CompoundTag stack = new CompoundTag();
                stack.put("Stack", reserved.stack().saveOptional(registries));
                stack.putInt("Amount", reserved.amount());
                stack.putInt("Baseline", reserved.baseline());
                contents.add(stack);
            }
            item.put("Contents", contents);
            list.add(item);
        }
        tag.put("Reservations", list);
        tag.putLong("NextId", nextId);
    }

    public void read(CompoundTag tag, HolderLookup.Provider registries) {
        reservations.clear();
        nextId = Math.max(1L, tag.getLong("NextId"));
        ListTag list = tag.getList("Reservations", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag item = list.getCompound(i);
            long id = item.getLong("Id");
            String address = item.getString("Address");
            if (id <= 0 || address.isBlank()) {
                continue;
            }
            List<ReservedStack> contents = new ArrayList<>();
            ListTag stacks = item.getList("Contents", Tag.TAG_COMPOUND);
            for (int j = 0; j < stacks.size(); j++) {
                CompoundTag entry = stacks.getCompound(j);
                ItemStack stack = ItemStack.parseOptional(registries, entry.getCompound("Stack"));
                int amount = entry.getInt("Amount");
                if (stack.isEmpty() || amount <= 0) {
                    continue;
                }
                contents.add(new ReservedStack(stack, amount,
                    Math.max(0, entry.getInt("Baseline"))));
            }
            if (contents.isEmpty()) {
                continue;
            }
            if (item.contains("Sent") && !item.getBoolean("Sent")) {
                // Legacy unsent task-plan entries are not in flight and must not block space.
                continue;
            }
            reservations.put(id, new Reservation(id, address, List.copyOf(contents),
                item.getLong("ExpiresAt")));
            nextId = Math.max(nextId, id + 1);
        }
    }

    private static final class Aggregate {
        private final ItemStack item;
        private long amount;
        private long baseline;

        private Aggregate(ItemStack item, long amount, long baseline) {
            this.item = item.copyWithCount(1);
            this.amount = amount;
            this.baseline = baseline;
        }
    }

    public record ReservedStack(ItemStack stack, int amount, int baseline) {
        public ReservedStack {
            stack = stack.copyWithCount(1);
            amount = Math.max(0, amount);
            baseline = Math.max(0, baseline);
        }
    }

    public record Reservation(long id, String address, List<ReservedStack> contents,
                              long expiresAt) {
        public Reservation {
            contents = List.copyOf(contents);
        }
    }
}
