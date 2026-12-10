package io.github.Ling.create_vault_logistics.vault.warehouse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import org.junit.jupiter.api.Test;

class WarehouseFluidPlannerTest {

    @Test
    void sharedMultiFluidTankIsNeverAReorderTarget() {
        WarehouseFluidPlanner.Station shared = new WarehouseFluidPlanner.Station(
            "S", false, List.of(
                new WarehouseFluidPlanner.Tank(40_000, FluidStack.EMPTY)), true, true);
        WarehouseFluidPlanner.Station source = new WarehouseFluidPlanner.Station(
            "D", false, List.of(
                new WarehouseFluidPlanner.Tank(20_000, fluid(Fluids.WATER, 10_000))));

        WarehouseFluidPlanner.Plan plan = WarehouseFluidPlanner.planWithStations(
            List.of(source, shared));

        assertTrue(plan.batches().isEmpty());
        assertFalse(plan.unresolved().isEmpty());
    }

    @Test
    void sharedMultiFluidTankCanStillBeAReorderSource() {
        WarehouseFluidPlanner.Station shared = new WarehouseFluidPlanner.Station(
            "S", false, List.of(
                new WarehouseFluidPlanner.Tank(40_000, fluid(Fluids.WATER, 10_000))), false, true);
        WarehouseFluidPlanner.Station target = new WarehouseFluidPlanner.Station(
            "C", true, List.of(
                new WarehouseFluidPlanner.Tank(20_000, FluidStack.EMPTY)));

        WarehouseFluidPlanner.Plan plan = WarehouseFluidPlanner.planWithStations(
            List.of(shared, target));

        assertFalse(plan.batches().isEmpty());
        assertTrue(plan.unresolved().isEmpty());
        assertEquals(10_000, plan.batches().stream()
            .mapToInt(batch -> batch.fluid().getAmount()).sum());
    }

    @Test
    void genericIndependentTankCanBeATarget() {
        WarehouseFluidPlanner.Station target = new WarehouseFluidPlanner.Station(
            "G", false, List.of(
                new WarehouseFluidPlanner.Tank(20_000, FluidStack.EMPTY)), true, false);
        WarehouseFluidPlanner.Station source = new WarehouseFluidPlanner.Station(
            "D", false, List.of(
                new WarehouseFluidPlanner.Tank(20_000, fluid(Fluids.WATER, 10_000))));

        WarehouseFluidPlanner.Plan plan = WarehouseFluidPlanner.planWithStations(
            List.of(source, target));

        assertFalse(plan.batches().isEmpty());
        assertTrue(plan.unresolved().isEmpty());
        assertEquals(10_000, plan.batches().stream()
            .mapToInt(batch -> batch.fluid().getAmount()).sum());
    }

    @Test
    void forcedFilterMismatchesCanSwapTanks() {
        WarehouseFluidPlanner.Station h = new WarehouseFluidPlanner.Station(
            "H", true, List.of(
                new WarehouseFluidPlanner.Tank(100_000, fluid(Fluids.WATER, 10_000))),
            true, false, true, fluid -> fluid.getFluid() == Fluids.LAVA);
        WarehouseFluidPlanner.Station i = new WarehouseFluidPlanner.Station(
            "I", true, List.of(
                new WarehouseFluidPlanner.Tank(100_000, fluid(Fluids.LAVA, 20_000))),
            true, false, true, fluid -> fluid.getFluid() == Fluids.WATER);

        WarehouseFluidPlanner.Plan plan = WarehouseFluidPlanner.planWithStations(
            List.of(h, i), WarehouseMergeMode.WEAK);

        assertTrue(plan.unresolved().isEmpty());
        assertEquals(10_000, plan.batches().stream()
            .filter(batch -> batch.sourceAddress().equals("H"))
            .filter(batch -> batch.targetAddress().equals("I"))
            .mapToInt(batch -> batch.fluid().getAmount()).sum());
        assertEquals(20_000, plan.batches().stream()
            .filter(batch -> batch.sourceAddress().equals("I"))
            .filter(batch -> batch.targetAddress().equals("H"))
            .mapToInt(batch -> batch.fluid().getAmount()).sum());
    }

    @Test
    void forcedFluidCanSwapWithUnfilteredOccupiedTank() {
        WarehouseFluidPlanner.Station h = new WarehouseFluidPlanner.Station(
            "H", true, List.of(
                new WarehouseFluidPlanner.Tank(100_000, fluid(Fluids.WATER, 10_000))),
            true, false);
        WarehouseFluidPlanner.Station i = new WarehouseFluidPlanner.Station(
            "I", true, List.of(
                new WarehouseFluidPlanner.Tank(100_000, fluid(Fluids.LAVA, 20_000))),
            true, false, true, fluid -> fluid.getFluid() == Fluids.WATER);

        WarehouseFluidPlanner.Plan plan = WarehouseFluidPlanner.planWithStations(
            List.of(h, i), WarehouseMergeMode.WEAK);

        assertTrue(plan.unresolved().isEmpty());
        assertEquals(10_000, plan.batches().stream()
            .filter(batch -> batch.sourceAddress().equals("H"))
            .filter(batch -> batch.targetAddress().equals("I"))
            .mapToInt(batch -> batch.fluid().getAmount()).sum());
        assertEquals(20_000, plan.batches().stream()
            .filter(batch -> batch.sourceAddress().equals("I"))
            .filter(batch -> batch.targetAddress().equals("H"))
            .mapToInt(batch -> batch.fluid().getAmount()).sum());
    }

    @Test
    void weakMergeEmptiesTheSmallestMatchingTankIntoSameStation() {
        WarehouseFluidPlanner.Station station = new WarehouseFluidPlanner.Station(
            "A", true, List.of(
                new WarehouseFluidPlanner.Tank(100_000, fluid(Fluids.WATER, 20_000)),
                new WarehouseFluidPlanner.Tank(100_000, fluid(Fluids.WATER, 10_000))));

        WarehouseFluidPlanner.Plan plan = WarehouseFluidPlanner.planWithStations(
            List.of(station), WarehouseMergeMode.WEAK);

        assertFalse(plan.batches().isEmpty());
        assertEquals("A", plan.batches().get(0).sourceAddress());
        assertEquals("A", plan.batches().get(0).targetAddress());
        assertEquals(1, plan.batches().get(0).sourceTank());
        assertEquals(0, plan.batches().get(0).targetTank());
        assertEquals(10_000, plan.batches().stream()
            .mapToInt(batch -> batch.fluid().getAmount()).sum());
        assertTrue(plan.unresolved().isEmpty());
    }

    @Test
    void weakMergeDoesNotUseAnEmptyFluidTankForANormalSource() {
        WarehouseFluidPlanner.Station source = new WarehouseFluidPlanner.Station(
            "A", true, List.of(
                new WarehouseFluidPlanner.Tank(100_000, fluid(Fluids.WATER, 10_000))));
        WarehouseFluidPlanner.Station empty = new WarehouseFluidPlanner.Station(
            "B", true, List.of(
                new WarehouseFluidPlanner.Tank(100_000, FluidStack.EMPTY)));

        WarehouseFluidPlanner.Plan plan = WarehouseFluidPlanner.planWithStations(
            List.of(source, empty), WarehouseMergeMode.WEAK);

        assertTrue(plan.batches().isEmpty());
    }

    @Test
    void filteredFluidTargetIsPreferredOverUnfiltered() {

        WarehouseFluidPlanner.Station source = new WarehouseFluidPlanner.Station(
            "D", false, List.of(
                new WarehouseFluidPlanner.Tank(20_000, fluid(Fluids.WATER, 10_000))));
        WarehouseFluidPlanner.Station filtered = new WarehouseFluidPlanner.Station(
            "F", true, List.of(
                new WarehouseFluidPlanner.Tank(20_000, FluidStack.EMPTY)),
            true, false, true, fluid -> fluid.getFluid() == Fluids.WATER);
        WarehouseFluidPlanner.Station unfiltered = new WarehouseFluidPlanner.Station(
            "G", true, List.of(
                new WarehouseFluidPlanner.Tank(20_000, FluidStack.EMPTY)));

        WarehouseFluidPlanner.Plan plan = WarehouseFluidPlanner.planWithStations(
            List.of(source, filtered, unfiltered), WarehouseMergeMode.STRONG);

        assertFalse(plan.batches().isEmpty());
        assertEquals("F", plan.batches().get(0).targetAddress());
        assertTrue(plan.unresolved().isEmpty());
    }

    @Test
    void fluidRejectedByItsCurrentFilterMovesToAnAcceptedTarget() {
        WarehouseFluidPlanner.Station current = new WarehouseFluidPlanner.Station(
            "H", true, List.of(
                new WarehouseFluidPlanner.Tank(20_000, fluid(Fluids.WATER, 10_000))),
            true, false, true, fluid -> false);
        WarehouseFluidPlanner.Station target = new WarehouseFluidPlanner.Station(
            "I", true, List.of(
                new WarehouseFluidPlanner.Tank(20_000, FluidStack.EMPTY)));

        WarehouseFluidPlanner.Plan plan = WarehouseFluidPlanner.planWithStations(
            List.of(current, target), WarehouseMergeMode.WEAK);

        assertTrue(plan.unresolved().isEmpty());
        assertEquals(10_000, plan.batches().stream()
            .filter(batch -> batch.sourceAddress().equals("H"))
            .filter(batch -> batch.targetAddress().equals("I"))
            .mapToInt(batch -> batch.fluid().getAmount()).sum());
    }

    @Test
    void fluidRejectedByItsCurrentFilterWithoutTargetGoesToStaging() {
        WarehouseFluidPlanner.Station current = new WarehouseFluidPlanner.Station(
            "H", true, List.of(
                new WarehouseFluidPlanner.Tank(20_000, fluid(Fluids.WATER, 10_000))),
            true, false, true, fluid -> false);

        WarehouseFluidPlanner.Plan plan = WarehouseFluidPlanner.planWithStations(
            List.of(current), WarehouseMergeMode.WEAK);

        assertEquals(1, plan.batches().size());
        assertEquals("", plan.batches().get(0).targetAddress());
        assertTrue(plan.unresolved().isEmpty());
    }

    @Test
    void threeFluidTypeVaultDoesNotAcceptAFourthType() {
        WarehouseFluidPlanner.Station full = new WarehouseFluidPlanner.Station("F", true, List.of(
            new WarehouseFluidPlanner.Tank(20_000, fluid(Fluids.WATER)),
            new WarehouseFluidPlanner.Tank(20_000, fluid(Fluids.LAVA)),
            new WarehouseFluidPlanner.Tank(20_000, fluid(Fluids.FLOWING_WATER))));
        WarehouseFluidPlanner.Station source = new WarehouseFluidPlanner.Station("D", false, List.of(
            new WarehouseFluidPlanner.Tank(20_000, fluid(Fluids.FLOWING_LAVA))));

        WarehouseFluidPlanner.Plan plan = WarehouseFluidPlanner.planWithStations(
            List.of(source, full));

        assertTrue(plan.batches().isEmpty());
        assertFalse(plan.unresolved().isEmpty());
    }

    @Test
    void oneEmptyTankCannotBeClaimedByTwoDifferentFluids() {
        WarehouseFluidPlanner.Station target = new WarehouseFluidPlanner.Station("F", true, List.of(
            new WarehouseFluidPlanner.Tank(20_000, fluid(Fluids.WATER)),
            new WarehouseFluidPlanner.Tank(20_000, fluid(Fluids.LAVA)),
            new WarehouseFluidPlanner.Tank(20_000, FluidStack.EMPTY)));
        WarehouseFluidPlanner.Station source = new WarehouseFluidPlanner.Station("D", false, List.of(
            new WarehouseFluidPlanner.Tank(20_000, fluid(Fluids.FLOWING_WATER)),
            new WarehouseFluidPlanner.Tank(20_000, fluid(Fluids.FLOWING_LAVA))));

        WarehouseFluidPlanner.Plan plan = WarehouseFluidPlanner.planWithStations(
            List.of(source, target));

        assertFalse(plan.batches().isEmpty());
        assertFalse(plan.unresolved().isEmpty());
    }

    @Test
    void eachBlockContributesItsOwnTierCapacity() {
        WarehouseFluidPlanner.Station target = new WarehouseFluidPlanner.Station("F", true, List.of(
            new WarehouseFluidPlanner.Tank(100_000, FluidStack.EMPTY),
            new WarehouseFluidPlanner.Tank(40_000, FluidStack.EMPTY)));
        WarehouseFluidPlanner.Station source = new WarehouseFluidPlanner.Station("D", false, List.of(
            new WarehouseFluidPlanner.Tank(200_000, new FluidStack(Fluids.WATER, 120_000))));

        WarehouseFluidPlanner.Plan plan = WarehouseFluidPlanner.planWithStations(
            List.of(source, target));

        int moved = plan.batches().stream()
            .mapToInt(batch -> batch.fluid().getAmount())
            .sum();
        assertEquals(120_000, moved);
        assertTrue(plan.unresolved().isEmpty());
    }

    @Test
    void strongMergeMovesTwoSmallTanksIntoOneLargerTank() {
        WarehouseFluidPlanner.Station station = new WarehouseFluidPlanner.Station("A", true, List.of(
            new WarehouseFluidPlanner.Tank(20_000, fluid(Fluids.WATER, 20_000)),
            new WarehouseFluidPlanner.Tank(20_000, fluid(Fluids.WATER, 20_000)),
            new WarehouseFluidPlanner.Tank(40_000, FluidStack.EMPTY)));
        List<WarehouseFluidPlanner.Station> stations = List.of(station);

        assertTrue(WarehouseFluidPlanner.planWithStations(
            stations, WarehouseMergeMode.WEAK).batches().isEmpty());

        WarehouseFluidPlanner.Plan strong = WarehouseFluidPlanner.planWithStations(
            stations, WarehouseMergeMode.STRONG);
        assertEquals(40_000, strong.batches().stream()
            .mapToInt(batch -> batch.fluid().getAmount()).sum());
    }

    private static FluidStack fluid(net.minecraft.world.level.material.Fluid fluid) {
        return new FluidStack(fluid, 1_000);
    }

    private static FluidStack fluid(net.minecraft.world.level.material.Fluid fluid, int amount) {
        return new FluidStack(fluid, amount);
    }
}
