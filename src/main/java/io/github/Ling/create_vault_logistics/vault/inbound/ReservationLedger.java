package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

import io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshot;

import net.minecraft.world.item.ItemStack;

/**
 * 在途容量预留账本。检查站发出包裹前先 reserve；仓库容量快照先减去所有未释放预留，
 * 再交给 ShipmentPlanner，避免多个在途包裹同时超卖。
 *
 * <p>预留在目标真正收到物品后不再重复扣减：每条预留记住发出时目标的已有数量，
 * {@link #adjust(String, List, CapacitySnapshot)} 只扣“还没到达”的差额。否则包裹到达后
 * 实际库存和预留会被算两遍，仓库会凭空变满。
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
    }

    public int inFlight() {
        return reservations.size();
    }

    public List<Reservation> all() {
        return List.copyOf(reservations.values());
    }

    public void releaseExpired(long now) {
        reservations.values().removeIf(reservation -> reservation.expiresAt() <= now);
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
        CapacitySnapshot adjusted = actual.copy();
        for (Aggregate aggregate : aggregates(address, -1L)) {
            long current = count(actualContents, aggregate.item);
            long outstanding = aggregate.baseline + aggregate.amount - current;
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
        List<ItemStack> result = new ArrayList<>();
        for (Aggregate aggregate : aggregates(address, now)) {
            long current = count(actualContents, aggregate.item);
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

    public record Reservation(long id, String address, List<ReservedStack> contents, long expiresAt) {
    }
}
