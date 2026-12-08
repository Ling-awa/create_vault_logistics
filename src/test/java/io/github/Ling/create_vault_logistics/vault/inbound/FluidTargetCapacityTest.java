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
}
