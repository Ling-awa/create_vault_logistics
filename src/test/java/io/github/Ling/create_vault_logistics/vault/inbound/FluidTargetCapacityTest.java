package io.github.Ling.create_vault_logistics.vault.inbound;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.Ling.create_vault_logistics.vault.storage.CopperStorage;

import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import org.junit.jupiter.api.Test;

class FluidTargetCapacityTest {

    @Test
    void differentFluidsCanClaimDifferentEmptyTanks() {
        CopperStorage first = new CopperStorage(20_000);
        CopperStorage second = new CopperStorage(20_000);
        CopperStorage third = new CopperStorage(20_000);
        FluidTargetCapacity capacity = FluidTargetCapacity.of(first, second, third);

        assertEquals(16_000, capacity.reserve(new FluidStack(Fluids.WATER, 1), 16_000));
        assertEquals(16_000, capacity.reserve(new FluidStack(Fluids.LAVA, 1), 16_000));
        assertEquals(16_000, capacity.reserve(
            new FluidStack(Fluids.FLOWING_WATER, 1), 16_000));
        assertEquals(0, capacity.reserve(new FluidStack(Fluids.FLOWING_LAVA, 1), 16_000));
    }

    @Test
    void failedWaterTrialDoesNotBlockLavaThatFits() {
        // Tank 0 is full of water; tank 1 already has some lava. Water cannot be sent,
        // but lava still fits. The checkpoint must try each source package independently.
        CopperStorage waterTank = new CopperStorage(20_000);
        waterTank.fill(new FluidStack(Fluids.WATER, 20_000),
            net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        CopperStorage lavaTank = new CopperStorage(20_000);
        lavaTank.fill(new FluidStack(Fluids.LAVA, 5_000),
            net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        FluidTargetCapacity capacity = FluidTargetCapacity.of(waterTank, lavaTank);

        FluidTargetCapacity waterTrial = capacity.copy();
        assertEquals(0, waterTrial.reserve(new FluidStack(Fluids.WATER, 1), 10_000));

        // The water trial was discarded; the lava package sees the untouched capacity.
        FluidTargetCapacity lavaTrial = capacity.copy();
        assertEquals(10_000, lavaTrial.reserve(new FluidStack(Fluids.LAVA, 1), 10_000));
        assertEquals(5_000, lavaTrial.reserve(new FluidStack(Fluids.LAVA, 1), 5_000));
    }
}
