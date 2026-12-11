package io.github.Ling.create_vault_logistics.vault.inbound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import io.github.Ling.create_vault_logistics.vault.storage.StorageTestSupport;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.junit.jupiter.api.Test;

class GasReservationsTest {

    private static final ItemStack AIR = new ItemStack(Items.STONE);
    private static final ItemStack STEAM = new ItemStack(Items.DIRT);

    @Test
    void inFlightBalloonsAccumulateForTheSameGas() {
        GasReservations reservations = new GasReservations();
        reservations.reserve("A", AIR, 80_000, 0, 100);
        reservations.reserve("A", AIR, 30_000, 0, 101);

        assertEquals(110_000, reservations.outstanding("A", AIR, 0, 110));
        assertEquals(30_000, reservations.outstanding("A", AIR, 80_000, 120));
        assertEquals(0, reservations.outstanding("A", AIR, 110_000, 130));
    }

    @Test
    void deliveredGasDropsOutOfTheReservedTypes() {
        GasReservations reservations = new GasReservations();
        reservations.reserve("A", AIR, 80_000, 0, 100);
        reservations.reserve("A", STEAM, 10_000, 0, 101);

        List<ItemStack> before = reservations.types("A", gas -> 0, 110);
        assertEquals(2, before.size());

        List<ItemStack> afterAirArrived = reservations.types("A",
            gas -> gas.is(Items.STONE) ? 80_000 : 0, 120);
        assertEquals(1, afterAirArrived.size());
        assertTrue(afterAirArrived.get(0).is(Items.DIRT));
    }

    @Test
    void reservationsAreIsolatedByAddressAndExpire() {
        GasReservations reservations = new GasReservations();
        reservations.reserve("A", AIR, 80_000, 0, 100);

        assertEquals(0, reservations.outstanding("B", AIR, 0, 110));
        assertEquals(0, reservations.outstanding("A", AIR, 0,
            100 + GasReservations.DEFAULT_TTL_TICKS + 1));
    }

    @Test
    void reservationSurvivesRestart() {
        HolderLookup.Provider registries = StorageTestSupport.registries();
        GasReservations reservations = new GasReservations();
        reservations.reserve("A", AIR, 80_000, 0, 100);

        CompoundTag tag = new CompoundTag();
        reservations.save(tag, registries);
        GasReservations loaded = new GasReservations();
        loaded.read(tag, registries);

        assertEquals(1, loaded.inFlight());
        assertEquals(80_000, loaded.outstanding("A", AIR, 0, 110));
        assertEquals(1, loaded.types("A", gas -> 0, 110).size());
    }

    @Test
    void threeTankVaultRejectsAFourthGasType() {
        // The reproduction from the report: a 1x1x3 air vault, six gases offered.
        List<ItemStack> installed = List.of();
        List<ItemStack> reserved = List.of(
            new ItemStack(Items.STONE),
            new ItemStack(Items.DIRT),
            new ItemStack(Items.APPLE));

        assertTrue(GasReservations.acceptsType(3, 0, installed, reserved,
            new ItemStack(Items.STONE)));
        assertTrue(GasReservations.acceptsType(3, 0, installed, reserved,
            new ItemStack(Items.APPLE)));
        assertFalse(GasReservations.acceptsType(
            3, 0, installed, reserved, new ItemStack(Items.STICK)));
    }

    @Test
    void duplicateReservationsOfTheSameGasUseOneTypeSlot() {
        List<ItemStack> reserved = List.of(
            new ItemStack(Items.STONE),
            new ItemStack(Items.STONE),
            new ItemStack(Items.DIRT));

        // Duplicate stone reservations are one type; dirt is the second, so a third
        // type does not fit a two-slot vault.
        assertTrue(GasReservations.acceptsType(2, 0, List.of(), reserved,
            new ItemStack(Items.STONE)));
        assertFalse(GasReservations.acceptsType(
            2, 0, List.of(), reserved, new ItemStack(Items.APPLE)));
    }

    @Test
    void duplicateInstalledGasConsumesTwoTankSlots() {
        // Two blocks hold the same gas, so only one block is free. The old distinct-type
        // count saw one used type and wrongly allowed a second new gas.
        List<ItemStack> installed = List.of(new ItemStack(Items.STONE));

        assertTrue(GasReservations.acceptsType(3, 2, installed, List.of(),
            new ItemStack(Items.DIRT)));
        assertFalse(GasReservations.acceptsType(3, 2, installed,
            List.of(new ItemStack(Items.DIRT)), new ItemStack(Items.APPLE)));
        // Topping up the duplicated gas never needs a new slot.
        assertTrue(GasReservations.acceptsType(3, 2, installed,
            List.of(new ItemStack(Items.DIRT)), new ItemStack(Items.STONE)));
    }
}
