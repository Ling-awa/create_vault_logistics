package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

import io.github.Ling.create_vault_logistics.vault.warehouse.FluidKey;

import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Fluid packages queued to a warehouse but not unpacked yet.
 *
 * <p>A target still looks empty while its package travels, so checking only the live
 * handler lets two dispatches send two different fluids into the same empty tank. Each
 * entry remembers the amount that went in flight and the target's amount at that time:
 * once the target actually contains that much, the reservation is dropped instead of
 * being counted twice.
 */
final class FluidReservations {

    static final long DEFAULT_TTL_TICKS = 600;

    private final Map<String, List<Entry>> byAddress = new HashMap<>();

    void reserve(String address, FluidStack fluid, int amount, int currentAmount, long now) {
        if (address == null || address.isBlank() || fluid == null || fluid.isEmpty() || amount <= 0) {
            return;
        }
        List<Entry> entries = byAddress.computeIfAbsent(address, ignored -> new ArrayList<>());
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            if (!entry.key().matches(fluid)) {
                continue;
            }
            if (entry.expires() <= now) {
                entries.set(i, new Entry(entry.key(), amount, Math.max(0, currentAmount),
                    now + DEFAULT_TTL_TICKS));
                return;
            }
            entries.set(i, new Entry(entry.key(), entry.amount() + amount,
                entry.baseline(), now + DEFAULT_TTL_TICKS));
            return;
        }
        entries.add(new Entry(FluidKey.of(fluid), amount, Math.max(0, currentAmount),
            now + DEFAULT_TTL_TICKS));
    }

    /**
     * Return how much of this fluid is still in flight for a target, dropping entries
     * that have been delivered or expired. {@code currentAmount} must be the target's
     * real amount, read before any simulated capacity is applied.
     */
    long outstanding(String address, FluidStack fluid, int currentAmount, long now) {
        List<Entry> entries = byAddress.get(address);
        if (entries == null || fluid == null || fluid.isEmpty()) {
            return 0;
        }
        long outstanding = 0;
        for (Iterator<Entry> iterator = entries.iterator(); iterator.hasNext();) {
            Entry entry = iterator.next();
            if (entry.expires() <= now) {
                iterator.remove();
                continue;
            }
            if (!entry.key().matches(fluid)) {
                continue;
            }
            long predicted = entry.baseline() + (long) entry.amount();
            long remaining = predicted - currentAmount;
            if (remaining <= 0) {
                // The target already contains the package (or more); stop reserving.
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

    /**
     * Overlay every still-in-flight reservation onto a target capacity simulation.
     * This is what prevents two dispatches from claiming the same empty tank.
     */
    void applyTo(String address, FluidTargetCapacity capacity,
                 ToIntFunction<FluidStack> currentAmount, long now) {
        List<FluidStack> types = new ArrayList<>(types(address));
        for (FluidStack fluid : types) {
            int current = currentAmount.applyAsInt(fluid);
            long outstanding = outstanding(address, fluid, current, now);
            if (outstanding <= 0) {
                continue;
            }
            int reserve = (int) Math.min(Integer.MAX_VALUE, outstanding);
            capacity.reserve(fluid, reserve);
        }
    }

    List<FluidStack> types(String address) {
        List<Entry> entries = byAddress.get(address);
        if (entries == null) {
            return List.of();
        }
        List<FluidStack> result = new ArrayList<>(entries.size());
        for (Entry entry : entries) {
            result.add(entry.key().prototype());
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

    private record Entry(FluidKey key, long amount, long baseline, long expires) {
    }
}
