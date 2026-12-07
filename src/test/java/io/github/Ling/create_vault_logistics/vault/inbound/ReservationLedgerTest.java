package io.github.Ling.create_vault_logistics.vault.inbound;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshots;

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
}
