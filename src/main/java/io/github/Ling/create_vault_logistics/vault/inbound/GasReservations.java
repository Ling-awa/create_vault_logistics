package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.ToLongFunction;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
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
    /** True when a read/prune/reserve changed the persisted entries. */
    private boolean changed;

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
                changed = true;
                return;
            }
            entries.set(i, new Entry(entry.gas(), entry.amount() + amount,
                entry.baseline(), now + DEFAULT_TTL_TICKS));
            changed = true;
            return;
        }
        entries.add(new Entry(key, amount, Math.max(0, currentAmount), now + DEFAULT_TTL_TICKS));
        changed = true;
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
                changed = true;
                continue;
            }
            if (!sameGas(entry.gas(), gas)) {
                continue;
            }
            long predicted = entry.baseline() + entry.amount();
            long remaining = predicted - currentAmount;
            if (remaining <= 0) {
                iterator.remove();
                changed = true;
                continue;
            }
            outstanding += remaining;
        }
        if (entries.isEmpty()) {
            byAddress.remove(address);
            changed = true;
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
                changed = true;
                continue;
            }
            long predicted = entry.baseline() + entry.amount();
            if (currentAmount.applyAsLong(entry.gas()) >= predicted) {
                iterator.remove();
                changed = true;
                continue;
            }
            result.add(entry.gas().copyWithCount(1));
        }
        if (entries.isEmpty()) {
            byAddress.remove(address);
            changed = true;
        }
        return result;
    }

    boolean consumeChanged() {
        boolean value = changed;
        changed = false;
        return value;
    }

    int releaseExpired(long now) {
        int before = inFlight();
        for (Iterator<Map.Entry<String, List<Entry>>> addresses = byAddress.entrySet().iterator();
             addresses.hasNext();) {
            List<Entry> entries = addresses.next().getValue();
            entries.removeIf(entry -> entry.expires() <= now);
            if (entries.isEmpty()) {
                addresses.remove();
            }
        }
        int removed = before - inFlight();
        if (removed > 0) {
            changed = true;
        }
        return removed;
    }

    void save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<String, List<Entry>> address : byAddress.entrySet()) {
            for (Entry entry : address.getValue()) {
                CompoundTag item = new CompoundTag();
                item.putString("Address", address.getKey());
                item.put("Gas", entry.gas().saveOptional(registries));
                item.putLong("Amount", entry.amount());
                item.putLong("Baseline", entry.baseline());
                item.putLong("ExpiresAt", entry.expires());
                list.add(item);
            }
        }
        tag.put("GasReservations", list);
    }

    void read(CompoundTag tag, HolderLookup.Provider registries) {
        byAddress.clear();
        changed = false;
        ListTag list = tag.getList("GasReservations", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag item = list.getCompound(i);
            String address = item.getString("Address");
            ItemStack gas = ItemStack.parseOptional(registries, item.getCompound("Gas"));
            long amount = item.getLong("Amount");
            if (address.isBlank() || gas.isEmpty() || amount <= 0) {
                continue;
            }
            byAddress.computeIfAbsent(address, ignored -> new ArrayList<>())
                .add(new Entry(gas.copyWithCount(1), amount,
                    Math.max(0, item.getLong("Baseline")), item.getLong("ExpiresAt")));
        }
    }

    void clear() {
        byAddress.clear();
        changed = true;
    }

    int inFlight() {
        int count = 0;
        for (List<Entry> entries : byAddress.values()) {
            count += entries.size();
        }
        return count;
    }

    /**
     * Pure slot rule: a vault with {@code tankCount} blocks has that many type slots, and
     * {@code occupiedTanks} counts the blocks that already hold any gas. Two blocks
     * holding the same gas therefore consume two slots (the old distinct-type count
     * treated them as one and could oversell different gases into the same free block).
     *
     * <p>The same gas may always be topped up; a different gas needs a free slot beyond
     * the new types already claimed by in-flight balloons.
     */
    static boolean acceptsType(int tankCount, int occupiedTanks, List<ItemStack> installed,
                               List<ItemStack> reserved, ItemStack requested) {
        if (tankCount <= 0) {
            return true;
        }
        List<ItemStack> installedTypes = new ArrayList<>();
        for (ItemStack stack : installed) {
            addType(installedTypes, stack);
        }
        List<ItemStack> reservedTypes = new ArrayList<>();
        for (ItemStack stack : reserved) {
            addType(reservedTypes, stack);
        }
        if (containsType(installedTypes, requested) || containsType(reservedTypes, requested)) {
            return true;
        }
        int claimedNewTypes = 0;
        for (ItemStack type : reservedTypes) {
            if (!containsType(installedTypes, type)) {
                claimedNewTypes++;
            }
        }
        int occupied = Math.max(occupiedTanks, installedTypes.size());
        return occupied + claimedNewTypes < tankCount;
    }

    private static boolean containsType(List<ItemStack> types, ItemStack gas) {
        for (ItemStack type : types) {
            if (sameGas(type, gas)) {
                return true;
            }
        }
        return false;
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
