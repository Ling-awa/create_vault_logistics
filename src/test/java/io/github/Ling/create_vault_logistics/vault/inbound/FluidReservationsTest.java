package io.github.Ling.create_vault_logistics.vault.inbound;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.Ling.create_vault_logistics.vault.storage.CopperStorage;
import io.github.Ling.create_vault_logistics.vault.storage.StorageTestSupport;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import org.junit.jupiter.api.Test;

class FluidReservationsTest {

    private static final FluidStack WATER = new FluidStack(Fluids.WATER, 1);
    private static final FluidStack LAVA = new FluidStack(Fluids.LAVA, 1);

    @Test
    void inFlightFluidClaimsTheLastEmptyTank() {
        FluidReservations reservations = new FluidReservations();
        reservations.reserve("A", WATER, 1_000, 0, 100);

        FluidTargetCapacity capacity = FluidTargetCapacity.of(new CopperStorage(20_000));
        reservations.applyTo("A", capacity, fluid -> 0, 100);

        // The travelling water already owns the only tank, so lava cannot claim it.
        assertEquals(0, capacity.reserve(LAVA, 1_000));
        // More of the same fluid can still use the rest of that tank.
        assertEquals(1_000, capacity.reserve(WATER, 1_000));
    }

    @Test
    void deliveredAmountReleasesTheReservation() {
        FluidReservations reservations = new FluidReservations();
        reservations.reserve("A", WATER, 1_000, 0, 100);

        assertEquals(1_000, reservations.outstanding("A", WATER, 0, 110));
        assertEquals(0, reservations.outstanding("A", WATER, 1_000, 120));
        // Once released, a different fluid may claim the tank again.
        assertEquals(0, reservations.outstanding("A", WATER, 0, 130));
    }

    @Test
    void reservationUsesTheAmountAtForwardingTimeAsBaseline() {
        FluidReservations reservations = new FluidReservations();
        reservations.reserve("A", WATER, 1_000, 500, 100);

        assertEquals(1_000, reservations.outstanding("A", WATER, 500, 110));
        assertEquals(0, reservations.outstanding("A", WATER, 1_500, 120));
    }

    @Test
    void severalPacketsOfTheSameFluidAccumulate() {
        FluidReservations reservations = new FluidReservations();
        reservations.reserve("A", WATER, 1_000, 0, 100);
        reservations.reserve("A", WATER, 500, 0, 101);

        assertEquals(1_500, reservations.outstanding("A", WATER, 0, 110));
    }

    @Test
    void reservationsAreIsolatedByAddressAndExpire() {
        FluidReservations reservations = new FluidReservations();
        reservations.reserve("A", WATER, 1_000, 0, 100);

        assertEquals(0, reservations.outstanding("B", WATER, 0, 110));
        assertEquals(0, reservations.outstanding("A", WATER, 0,
            100 + FluidReservations.DEFAULT_TTL_TICKS + 1));
    }

    @Test
    void reservationTopsUpTheExistingTankInsteadOfClaimingANewOne() {
        CopperStorage storage = new CopperStorage(20_000);
        storage.fill(new FluidStack(Fluids.WATER, 5_000),
            net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        FluidReservations reservations = new FluidReservations();
        reservations.reserve("A", WATER, 10_000, 5_000, 100);

        FluidTargetCapacity capacity = FluidTargetCapacity.of(storage);
        reservations.applyTo("A", capacity, fluid -> 5_000, 100);

        // Water now owns 15,000 of the single tank; lava still cannot enter.
        assertEquals(0, capacity.reserve(LAVA, 1_000));
        assertEquals(5_000, capacity.reserve(WATER, 10_000));
    }

    @Test
    void reservationSurvivesRestart() {
        HolderLookup.Provider registries = StorageTestSupport.registries();
        FluidReservations reservations = new FluidReservations();
        reservations.reserve("A", WATER, 1_000, 500, 100);

        CompoundTag tag = new CompoundTag();
        reservations.save(tag, registries);
        FluidReservations loaded = new FluidReservations();
        loaded.read(tag, registries);

        assertEquals(1, loaded.inFlight());
        assertEquals(1_000, loaded.outstanding("A", WATER, 500, 110));
        assertEquals(0, loaded.outstanding("A", LAVA, 0, 110));
    }
}
