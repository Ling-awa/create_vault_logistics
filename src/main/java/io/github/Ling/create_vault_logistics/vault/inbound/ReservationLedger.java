package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshot;

import net.minecraft.world.item.ItemStack;

/**
 * 在途容量预留账本。检查站发出包裹前先 reserve；仓库容量快照先减去所有未释放预留，
 * 再交给 ShipmentPlanner，避免多个在途包裹同时超卖。
 */
public final class ReservationLedger {

    public static final long DEFAULT_TTL_TICKS = 600;

    private final Map<Long, Reservation> reservations = new LinkedHashMap<>();
    private long nextId = 1;

    public long reserve(String address, List<ItemStack> contents, long now, long ttlTicks) {
        long id = nextId++;
        List<ItemStack> copies = new ArrayList<>(contents.size());
        for (ItemStack stack : contents) {
            if (!stack.isEmpty()) {
                copies.add(stack.copy());
            }
        }
        reservations.put(id, new Reservation(id, address, List.copyOf(copies), now + Math.max(1, ttlTicks)));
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

    /** 当前仓库容量 - 所有未释放预留（用把预留物品再插入一份副本来模拟占用）。 */
    public CapacitySnapshot adjust(String address, CapacitySnapshot actual) {
        CapacitySnapshot adjusted = actual.copy();
        for (Reservation reservation : reservations.values()) {
            if (!reservation.address().equals(address)) {
                continue;
            }
            for (ItemStack stack : reservation.contents()) {
                adjusted.insert(stack.copy());
            }
        }
        return adjusted;
    }

    public record Reservation(long id, String address, List<ItemStack> contents, long expiresAt) {
    }
}
