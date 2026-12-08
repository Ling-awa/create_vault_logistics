package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.ToLongFunction;

import net.minecraft.world.item.ItemStack;

/**
 * Gas balloons forwarded to an air vault but not unpacked yet.
 *
 * <p>The balloon still looks like free space in the target until it arrives. A type
 * reservation prevents different gases from claiming the same empty tank, while the
 * amount reservation prevents several balloons of the same gas from overselling the
 * remaining capacity. Delivered amounts cancel their reservation instead of counting
 * twice.
 */
final class GasReservations {

    static final long DEFAULT_TTL_TICKS = 600;

    private final Map<String, List<Entry>> byAddress = new HashMap<>();

    /**
     * @param gas           virtual gas item (amount 1) identifying the gas type
     * @param amount        gas amount in the forwarded balloon
     * @param currentAmount target amount of this gas at forwarding time
     */
    void reserve(String address, ItemStack gas, long amount, long currentAmount, long now) {
        if (address == null || address.isBlank() || gas == null || gas.isEmpty() || amount <= 0) {
            return;
        }
        ItemStack key = gas.copyWithCount(1);
        List<Entry> entries = byAddress.computeIfAbsent(address, ignored -> new ArrayList<>());
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            if (!sameGas(entry.gas(), key)) {
                continue;
            }
            if (entry.expires() <= now) {
                entries.set(i, new Entry(key, amount, Math.max(0, currentAmount),
                    now + DEFAULT_TTL_TICKS));
                return;
            }
            entries.set(i, new Entry(entry.gas(), entry.amount() + amount,
                entry.baseline(), now + DEFAULT_TTL_TICKS));
            return;
        }
        entries.add(new Entry(key, amount, Math.max(0, currentAmount), now + DEFAULT_TTL_TICKS));
    }

    /** In-flight amount of this gas for a target, dropping delivered/expired entries. */
    long outstanding(String address, ItemStack gas, long currentAmount, long now) {
        List<Entry> entries = byAddress.get(address);
        if (entries == null || gas == null || gas.isEmpty()) {
            return 0;
        }
        long outstanding = 0;
        for (Iterator<Entry> iterator = entries.iterator(); iterator.hasNext();) {
            Entry entry = iterator.next();
            if (entry.expires() <= now) {
                iterator.remove();
                continue;
            }
            if (!sameGas(entry.gas(), gas)) {
                continue;
            }
            long predicted = entry.baseline() + entry.amount();
            long remaining = predicted - currentAmount;
            if (remaining <= 0) {
                iterator.remove();
                continue;
            }
            outstanding += remaining;
        }
        if (entries.isEmpty()) {
            byAddress.remove(address);
        }
        return outstanding;
    }

    /** Reserved gas types that are still in flight for a target. */
    List<ItemStack> types(String address, ToLongFunction<ItemStack> currentAmount, long now) {
        List<Entry> entries = byAddress.get(address);
        if (entries == null) {
            return List.of();
        }
        List<ItemStack> result = new ArrayList<>(entries.size());
        for (Iterator<Entry> iterator = entries.iterator(); iterator.hasNext();) {
            Entry entry = iterator.next();
            if (entry.expires() <= now) {
                iterator.remove();
                continue;
            }
            long predicted = entry.baseline() + entry.amount();
            if (currentAmount.applyAsLong(entry.gas()) >= predicted) {
                iterator.remove();
                continue;
            }
            result.add(entry.gas().copyWithCount(1));
        }
        if (entries.isEmpty()) {
            byAddress.remove(address);
        }
        return result;
    }

    void clear() {
        byAddress.clear();
    }

    int inFlight() {
        int count = 0;
        for (List<Entry> entries : byAddress.values()) {
            count += entries.size();
        }
        return count;
    }

    /**
     * Pure type-slot rule: a vault with {@code tankCount} blocks holds at most that many
     * distinct gases. The same gas may always be topped up. Duplicate entries in the
     * installed/reserved lists are counted once, so two balloons of the same gas never
     * consume two type slots.
     */
    static boolean acceptsType(int tankCount, List<ItemStack> installed,
                               List<ItemStack> reserved, ItemStack requested) {
        if (tankCount <= 0) {
            return true;
        }
        List<ItemStack> types = new ArrayList<>();
        for (ItemStack stack : installed) {
            addType(types, stack);
        }
        for (ItemStack stack : reserved) {
            addType(types, stack);
        }
        for (ItemStack type : types) {
            if (sameGas(type, requested)) {
                return true;
            }
        }
        return types.size() < tankCount;
    }

    private static void addType(List<ItemStack> types, ItemStack gas) {
        if (gas == null || gas.isEmpty()) {
            return;
        }
        for (ItemStack existing : types) {
            if (sameGas(existing, gas)) {
                return;
            }
        }
        types.add(gas.copyWithCount(1));
    }

    private static boolean sameGas(ItemStack first, ItemStack second) {
        return !first.isEmpty() && !second.isEmpty()
            && ItemStack.isSameItemSameComponents(first, second);
    }

    private record Entry(ItemStack gas, long amount, long baseline, long expires) {
    }
}
