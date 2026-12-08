package io.github.Ling.create_vault_logistics.vault.inbound;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import io.github.Ling.create_vault_logistics.vault.storage.CopperStorage;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import org.junit.jupiter.api.Test;

class FluidTargetCapacityTest {

    private static FluidStack taggedWater() {
        return new FluidStack(Fluids.WATER.builtInRegistryHolder(), 1,
            DataComponentPatch.builder()
                .set(DataComponents.CUSTOM_NAME, Component.literal("tagged"))
                .build());
    }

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

    @Test
    void sharedMultiFluidPoolUsesOneCapacityAndLimitedTypeSlots() {
        // Fluid Logistics' brass tank: 40,000 mB total, 4 type slots.
        FluidTargetCapacity pool = FluidTargetCapacity.shared(4, 40_000, List.of(
            new FluidStack(Fluids.WATER, 10_000),
            new FluidStack(Fluids.LAVA, 5_000)));

        // New types can use the shared free space.
        assertEquals(20_000, pool.reserve(new FluidStack(Fluids.FLOWING_WATER, 1), 20_000));
        assertEquals(5_000, pool.reserve(new FluidStack(Fluids.FLOWING_LAVA, 1), 10_000));
        // Four type slots are used; a fifth type is rejected even though 0 mB is free.
        assertEquals(0, pool.reserve(taggedWater(), 1));
        // Existing types can still be topped up when space exists.
        assertEquals(0, pool.reserve(new FluidStack(Fluids.WATER, 1), 1));
    }

    @Test
    void sharedPoolTypeLimitRejectsFifthTypeEvenWithFreeCapacity() {
        FluidTargetCapacity pool = FluidTargetCapacity.shared(4, 100_000, List.of(
            new FluidStack(Fluids.WATER, 1_000),
            new FluidStack(Fluids.LAVA, 1_000),
            new FluidStack(Fluids.FLOWING_WATER, 1_000),
            new FluidStack(Fluids.FLOWING_LAVA, 1_000)));

        // The pool has plenty of free space, but all four type slots are taken.
        assertEquals(0, pool.reserve(taggedWater(), 10_000));
        // A fluid already present may grow.
        assertEquals(10_000, pool.reserve(new FluidStack(Fluids.WATER, 1), 10_000));
    }

    @Test
    void sharedPoolCopyDoesNotCommitAFailedPackage() {
        FluidTargetCapacity pool = FluidTargetCapacity.shared(4, 20_000, List.of(
            new FluidStack(Fluids.WATER, 10_000)));
        FluidTargetCapacity trial = pool.copy();
        assertEquals(10_000, trial.reserve(new FluidStack(Fluids.LAVA, 1), 10_000));
        // The original still has 10,000 mB free for a different package.
        assertEquals(10_000, pool.reserve(new FluidStack(Fluids.LAVA, 1), 10_000));
    }
}
