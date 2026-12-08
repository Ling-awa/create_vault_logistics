package io.github.Ling.create_vault_logistics.vault.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import io.github.Ling.create_vault_logistics.vault.storage.CopperStorage;

import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import org.junit.jupiter.api.Test;

class FluidBarSummaryTest {

    private static CopperStorage tank(int capacity, FluidStack fluid) {
        CopperStorage tank = new CopperStorage(capacity);
        if (!fluid.isEmpty()) {
            tank.fill(fluid, FluidAction.EXECUTE);
        }
        return tank;
    }

    @Test
    void fluidBarUsesOnlyTheTanksThatHoldThatFluid() {
        // 20B water, 5B water, 20B empty, 20B empty.
        List<CopperStorage> tanks = List.of(
            tank(20_000, new FluidStack(Fluids.WATER, 20_000)),
            tank(20_000, new FluidStack(Fluids.WATER, 5_000)),
            tank(20_000, FluidStack.EMPTY),
            tank(20_000, FluidStack.EMPTY));

        FluidBarSummary.Summary summary = FluidBarSummary.summarize(tanks);

        assertEquals(1, summary.bars().size());
        FluidBarSummary.Bar water = summary.bars().get(0);
        assertTrue(FluidStack.isSameFluid(water.fluid(), new FluidStack(Fluids.WATER, 1)));
        assertEquals(25_000, water.fluid().getAmount());
        assertEquals(40_000, water.capacity());
        assertEquals(40_000, summary.emptyCapacity());
    }

    @Test
    void differentFluidsKeepTheirOwnTankCapacity() {
        List<CopperStorage> tanks = List.of(
            tank(20_000, new FluidStack(Fluids.WATER, 20_000)),
            tank(20_000, new FluidStack(Fluids.LAVA, 17_000)),
            tank(20_000, new FluidStack(Fluids.FLOWING_WATER, 20_000)));

        FluidBarSummary.Summary summary = FluidBarSummary.summarize(tanks);

        assertEquals(3, summary.bars().size());
        for (FluidBarSummary.Bar bar : summary.bars()) {
            assertEquals(20_000, bar.capacity());
        }
        assertEquals(0, summary.emptyCapacity());
    }

    @Test
    void partiallyFilledTankStillShowsItsFullCapacity() {
        FluidBarSummary.Summary summary = FluidBarSummary.summarize(List.of(
            tank(20_000, new FluidStack(Fluids.WATER, 5_000))));

        assertEquals(1, summary.bars().size());
        assertEquals(5_000, summary.bars().get(0).fluid().getAmount());
        assertEquals(20_000, summary.bars().get(0).capacity());
    }

    @Test
    void onlyEmptyTanksProducesAnEmptySummary() {
        FluidBarSummary.Summary summary = FluidBarSummary.summarize(List.of(
            tank(20_000, FluidStack.EMPTY),
            tank(20_000, FluidStack.EMPTY)));

        assertTrue(summary.bars().isEmpty());
        assertEquals(40_000, summary.emptyCapacity());
    }
}
