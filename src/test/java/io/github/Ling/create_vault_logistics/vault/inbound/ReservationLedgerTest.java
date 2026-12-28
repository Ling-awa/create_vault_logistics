package io.github.Ling.create_vault_logistics.vault.inbound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshots;
import io.github.Ling.create_vault_logistics.vault.storage.StorageTestSupport;
import io.github.Ling.create_vault_logistics.vault.warehouse.StockKey;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.junit.jupiter.api.Test;

class ReservationLedgerTest {

    @Test
    void reservationReducesAvailableCapacityUntilReleased() {
        ReservationLedger ledger = new ReservationLedger();
        long token = ledger.reserve("A", List.of(new ItemStack(Items.STONE, 60)), 100, 50);

        assertEquals(40, ledger.adjust("A", CapacitySnapshots.sturdy(100))
            .insert(new ItemStack(Items.STONE, 100)));
        ledger.release(token);
        assertEquals(100, ledger.adjust("A", CapacitySnapshots.sturdy(100))
            .insert(new ItemStack(Items.STONE, 100)));
    }

    @Test
    void expirationReleasesReservation() {
        ReservationLedger ledger = new ReservationLedger();
        ledger.reserve("A", List.of(new ItemStack(Items.STONE, 60)), 100, 10);
        ledger.releaseExpired(109);
        assertEquals(1, ledger.inFlight());
        ledger.releaseExpired(110);
        assertEquals(0, ledger.inFlight());
    }

    @Test
    void onlyMatchingAddressIsAdjusted() {
        ReservationLedger ledger = new ReservationLedger();
        ledger.reserve("A", List.of(new ItemStack(Items.STONE, 60)), 0, 100);
        assertEquals(40, ledger.adjust("A", CapacitySnapshots.sturdy(100))
            .insert(new ItemStack(Items.STONE, 100)));
        assertEquals(100, ledger.adjust("B", CapacitySnapshots.sturdy(100))
            .insert(new ItemStack(Items.STONE, 100)));
    }

    @Test
    void arrivedItemsStopReducingCapacity() {
        ReservationLedger ledger = new ReservationLedger();
        ledger.reserve("A", List.of(new ItemStack(Items.STONE, 60)), 100, 50,
            stack -> 100);

        // Target still has the 100 stone it had before forwarding: all 60 are in flight.
        assertEquals(40, ledger.adjust("A", List.of(new ItemStack(Items.STONE, 100)),
            CapacitySnapshots.sturdy(100)).insert(new ItemStack(Items.STONE, 100)));
        // Target now has 160: the package arrived, so the reservation stops subtracting.
        assertEquals(100, ledger.adjust("A", List.of(new ItemStack(Items.STONE, 160)),
            CapacitySnapshots.sturdy(100)).insert(new ItemStack(Items.STONE, 100)));
    }

    @Test
    void severalPackagesShareOneBaselineAndReleaseTogether() {
        ReservationLedger ledger = new ReservationLedger();
        ledger.reserve("A", List.of(new ItemStack(Items.STONE, 60)), 100, 50,
            stack -> 100);
        ledger.reserve("A", List.of(new ItemStack(Items.STONE, 40)), 101, 50,
            stack -> 100);

        // 100 in flight on top of the existing 100; capacity is reduced by 100.
        assertEquals(0, ledger.adjust("A", List.of(new ItemStack(Items.STONE, 100)),
            CapacitySnapshots.sturdy(100)).insert(new ItemStack(Items.STONE, 100)));
        // 160 means 60 arrived; only the remaining 40 still occupy capacity.
        assertEquals(60, ledger.adjust("A", List.of(new ItemStack(Items.STONE, 160)),
            CapacitySnapshots.sturdy(100)).insert(new ItemStack(Items.STONE, 100)));
    }

    @Test
    void outstandingExposesTheAmountStillInFlight() {
        ReservationLedger ledger = new ReservationLedger();
        ledger.reserve("A", List.of(new ItemStack(Items.STONE, 60)), 100, 50,
            stack -> 100);

        assertEquals(60, amount(ledger.outstanding("A",
            List.of(new ItemStack(Items.STONE, 100)), 110), Items.STONE));
        assertEquals(0, amount(ledger.outstanding("A",
            List.of(new ItemStack(Items.STONE, 160)), 110), Items.STONE));
        assertEquals(0, amount(ledger.outstanding("A",
            List.of(new ItemStack(Items.STONE, 100)), 150), Items.STONE),
            "expired reservations are ignored");
    }

    @Test
    void countFunctionsMatchStockLists() {
        ReservationLedger ledger = new ReservationLedger();
        ledger.reserve("A", List.of(new ItemStack(Items.STONE, 60)), 100, 50,
            stack -> 100);

        assertEquals(40, ledger.adjust("A",
            stack -> stack.is(Items.STONE) ? 100 : 0,
            CapacitySnapshots.sturdy(100), Map.of())
            .insert(new ItemStack(Items.STONE, 100)));
        assertEquals(60, amount(ledger.outstanding("A",
            stack -> stack.is(Items.STONE) ? 100 : 0, 110), Items.STONE));
    }

    @Test
    void reservationsSurviveARestart() {
        HolderLookup.Provider registries = StorageTestSupport.registries();
        ReservationLedger ledger = new ReservationLedger();
        long marked = ledger.reserve("A", List.of(new ItemStack(Items.STONE, 60)), 100, 50);
        ledger.reserve("A", List.of(new ItemStack(Items.APPLE, 5)), 100, 50);

        CompoundTag tag = new CompoundTag();
        ledger.write(tag, registries);
        ReservationLedger loaded = new ReservationLedger();
        loaded.read(tag, registries);

        assertEquals(2, loaded.inFlight());
        assertEquals(60, amount(loaded.outstanding("A", List.of(), 110), Items.STONE));
        assertEquals(5, amount(loaded.outstanding("A", List.of(), 110), Items.APPLE));

        // The id counter is restored too, so a new reservation cannot reuse an old id.
        long next = loaded.reserve("B", List.of(new ItemStack(Items.STONE, 1)), 110, 50);
        assertTrue(next > marked, "next id must be beyond every persisted id");
    }

    @Test
    void stagedContentsCancelTheirOwnReservation() {
        ReservationLedger ledger = new ReservationLedger();
        ledger.reserve("A", List.of(new ItemStack(Items.STONE, 60)), 100, 50);

        ItemStack stone = new ItemStack(Items.STONE, 100);
        // Without the staged amount the reservation holds 60 back.
        assertEquals(40, ledger.adjust("A", List.of(), CapacitySnapshots.sturdy(100))
            .insert(stone.copy()));
        // The 60 stone is physically in staging for this address, so its own
        // reservation must not make the destination reject it.
        assertEquals(100, ledger.adjust("A", List.of(), CapacitySnapshots.sturdy(100),
            Map.of(StockKey.of(stone), 60L)).insert(stone.copy()));
    }

    private static int amount(List<ItemStack> stacks, net.minecraft.world.item.Item item) {
        int total = 0;
        for (ItemStack stack : stacks) {
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }
}
