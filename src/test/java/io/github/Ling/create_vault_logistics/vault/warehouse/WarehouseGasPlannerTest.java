package io.github.Ling.create_vault_logistics.vault.warehouse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.junit.jupiter.api.Test;

class WarehouseGasPlannerTest {

    @Test
    void fillsAirVaultTanksByCapacity() {
        WarehouseGasPlanner.Station source = new WarehouseGasPlanner.Station("D", false, List.of(
            new WarehouseGasPlanner.Tank(200, new ItemStack(Items.STONE), 120)));
        WarehouseGasPlanner.Station target = new WarehouseGasPlanner.Station("F", true, List.of(
            new WarehouseGasPlanner.Tank(100, ItemStack.EMPTY, 0),
            new WarehouseGasPlanner.Tank(40, ItemStack.EMPTY, 0)));

        WarehouseGasPlanner.Plan plan = WarehouseGasPlanner.plan(List.of(source, target));

        assertEquals(120, plan.batches().stream().mapToLong(WarehouseGasPlanner.Batch::amount).sum());
        assertTrue(plan.unresolved().isEmpty());
    }

    @Test
    void fullAirVaultDoesNotAcceptAnotherGasType() {
        WarehouseGasPlanner.Station source = new WarehouseGasPlanner.Station("D", false, List.of(
            new WarehouseGasPlanner.Tank(100, new ItemStack(Items.GRAVEL), 50)));
        WarehouseGasPlanner.Station target = new WarehouseGasPlanner.Station("F", true, List.of(
            new WarehouseGasPlanner.Tank(100, new ItemStack(Items.STONE), 10),
            new WarehouseGasPlanner.Tank(100, new ItemStack(Items.DIRT), 10)));

        WarehouseGasPlanner.Plan plan = WarehouseGasPlanner.plan(List.of(source, target));

        assertEquals(1, plan.batches().size());
        assertEquals("", plan.batches().get(0).targetAddress());
        assertTrue(plan.unresolved().isEmpty());
    }

    @Test
    void consolidatesGasIntoTheLargestTankFirst() {
        WarehouseGasPlanner.Station station = new WarehouseGasPlanner.Station("A", true,
            List.of(
                new WarehouseGasPlanner.Tank(20, new ItemStack(Items.STONE), 20),
                new WarehouseGasPlanner.Tank(100, ItemStack.EMPTY, 0)));

        WarehouseGasPlanner.Plan plan = WarehouseGasPlanner.plan(List.of(station));

        assertEquals(1, plan.batches().size());
        assertEquals(20, plan.batches().get(0).amount());
        assertEquals("A", plan.batches().get(0).sourceAddress());
        assertEquals("A", plan.batches().get(0).targetAddress());
        assertTrue(plan.unresolved().isEmpty());
    }

    @Test
    void strongMergeMovesTwoSmallTanksIntoOneLargerTank() {
        WarehouseGasPlanner.Station station = new WarehouseGasPlanner.Station("A", true,
            List.of(
                new WarehouseGasPlanner.Tank(20, new ItemStack(Items.STONE), 20),
                new WarehouseGasPlanner.Tank(20, new ItemStack(Items.STONE), 20),
                new WarehouseGasPlanner.Tank(40, ItemStack.EMPTY, 0)));
        List<WarehouseGasPlanner.Station> stations = List.of(station);

        assertTrue(WarehouseGasPlanner.plan(stations, WarehouseMergeMode.WEAK).batches().isEmpty());

        WarehouseGasPlanner.Plan strong = WarehouseGasPlanner.plan(
            stations, WarehouseMergeMode.STRONG);
        assertEquals(40, strong.batches().stream().mapToLong(WarehouseGasPlanner.Batch::amount).sum());
        assertFalse(strong.batches().isEmpty());
    }

    @Test
    void forcedGasFilterMismatchesCanSwapSlots() {
        WarehouseGasPlanner.Station h = new WarehouseGasPlanner.Station("H", true,
            List.of(new WarehouseGasPlanner.Tank(100, new ItemStack(Items.STONE), 10)),
            key -> key.is(Items.DIRT), true);
        WarehouseGasPlanner.Station i = new WarehouseGasPlanner.Station("I", true,
            List.of(new WarehouseGasPlanner.Tank(100, new ItemStack(Items.DIRT), 20)),
            key -> key.is(Items.STONE), true);

        WarehouseGasPlanner.Plan plan = WarehouseGasPlanner.plan(
            List.of(h, i), WarehouseMergeMode.WEAK);

        assertTrue(plan.unresolved().isEmpty());
        assertEquals(2, plan.batches().size());
        assertEquals(10, plan.batches().stream()
            .filter(batch -> batch.sourceAddress().equals("H"))
            .filter(batch -> batch.targetAddress().equals("I"))
            .mapToLong(WarehouseGasPlanner.Batch::amount).sum());
        assertEquals(20, plan.batches().stream()
            .filter(batch -> batch.sourceAddress().equals("I"))
            .filter(batch -> batch.targetAddress().equals("H"))
            .mapToLong(WarehouseGasPlanner.Batch::amount).sum());
    }

    @Test
    void forcedGasCanSwapWithUnfilteredOccupiedTank() {
        WarehouseGasPlanner.Station h = new WarehouseGasPlanner.Station("H", true,
            List.of(
                new WarehouseGasPlanner.Tank(100, new ItemStack(Items.STONE), 10),
                new WarehouseGasPlanner.Tank(100, new ItemStack(Items.DIRT), 10),
                new WarehouseGasPlanner.Tank(100, new ItemStack(Items.GRAVEL), 10)));
        WarehouseGasPlanner.Station i = new WarehouseGasPlanner.Station("I", true,
            List.of(new WarehouseGasPlanner.Tank(100, new ItemStack(Items.APPLE), 50)),
            key -> key.is(Items.STONE), true);

        WarehouseGasPlanner.Plan plan = WarehouseGasPlanner.plan(
            List.of(h, i), WarehouseMergeMode.WEAK);

        assertTrue(plan.unresolved().isEmpty());
        assertEquals(2, plan.batches().size());
        assertEquals(10, plan.batches().stream()
            .filter(batch -> batch.sourceAddress().equals("H"))
            .filter(batch -> batch.targetAddress().equals("I"))
            .mapToLong(WarehouseGasPlanner.Batch::amount).sum());
        assertEquals(50, plan.batches().stream()
            .filter(batch -> batch.sourceAddress().equals("I"))
            .filter(batch -> batch.targetAddress().equals("H"))
            .mapToLong(WarehouseGasPlanner.Batch::amount).sum());
    }

    @Test
    void weakMergeEmptiesTheFirstMatchingTankIntoSameStation() {
        WarehouseGasPlanner.Station station = new WarehouseGasPlanner.Station("A", true,
            List.of(
                new WarehouseGasPlanner.Tank(100, new ItemStack(Items.STONE), 20),
                new WarehouseGasPlanner.Tank(100, new ItemStack(Items.STONE), 10)));

        WarehouseGasPlanner.Plan plan = WarehouseGasPlanner.plan(
            List.of(station), WarehouseMergeMode.WEAK);

        assertFalse(plan.batches().isEmpty());
        assertEquals("A", plan.batches().get(0).sourceAddress());
        assertEquals("A", plan.batches().get(0).targetAddress());
        assertEquals(0, plan.batches().get(0).sourceTank());
        assertEquals(1, plan.batches().get(0).targetTank());
        assertEquals(20, plan.batches().stream()
            .mapToLong(WarehouseGasPlanner.Batch::amount).sum());
        assertTrue(plan.unresolved().isEmpty());
    }

    @Test
    void weakMergeDoesNotUseAnEmptyAirTankForANormalSource() {
        WarehouseGasPlanner.Station source = new WarehouseGasPlanner.Station("A", true,
            List.of(new WarehouseGasPlanner.Tank(100, new ItemStack(Items.STONE), 10)));
        WarehouseGasPlanner.Station empty = new WarehouseGasPlanner.Station("B", true,
            List.of(new WarehouseGasPlanner.Tank(100, ItemStack.EMPTY, 0)));

        WarehouseGasPlanner.Plan plan = WarehouseGasPlanner.plan(
            List.of(source, empty), WarehouseMergeMode.WEAK);

        assertTrue(plan.batches().isEmpty());
    }

    @Test
    void filteredAirVaultMovesRejectedGasToAnotherAirVault() {
        // H only accepts STONE. DIRT/GRAVEL are already in H but no longer match its
        // filter, so they must move out; I can accept both.
        WarehouseGasPlanner.Station h = new WarehouseGasPlanner.Station("H", true,
            List.of(
                new WarehouseGasPlanner.Tank(100, new ItemStack(Items.STONE), 10),
                new WarehouseGasPlanner.Tank(100, new ItemStack(Items.DIRT), 10),
                new WarehouseGasPlanner.Tank(100, new ItemStack(Items.GRAVEL), 10)),
            key -> key.is(Items.STONE), true);
        WarehouseGasPlanner.Station i = new WarehouseGasPlanner.Station("I", true,
            List.of(
                new WarehouseGasPlanner.Tank(100, ItemStack.EMPTY, 0),
                new WarehouseGasPlanner.Tank(100, ItemStack.EMPTY, 0)));

        WarehouseGasPlanner.Plan plan = WarehouseGasPlanner.plan(
            List.of(h, i), WarehouseMergeMode.WEAK);

        assertTrue(plan.unresolved().isEmpty());
        assertEquals(20, plan.batches().stream()
            .filter(batch -> batch.sourceAddress().equals("H"))
            .filter(batch -> batch.targetAddress().equals("I"))
            .mapToLong(WarehouseGasPlanner.Batch::amount).sum());
    }

    @Test
    void filteredAirVaultWithoutDestinationSendsGasToStaging() {
        WarehouseGasPlanner.Station h = new WarehouseGasPlanner.Station("H", true,
            List.of(
                new WarehouseGasPlanner.Tank(100, new ItemStack(Items.STONE), 10),
                new WarehouseGasPlanner.Tank(100, new ItemStack(Items.DIRT), 10)),
            key -> key.is(Items.STONE), true);

        WarehouseGasPlanner.Plan plan = WarehouseGasPlanner.plan(
            List.of(h), WarehouseMergeMode.WEAK);

        assertEquals(1, plan.batches().size());
        assertEquals("", plan.batches().get(0).targetAddress());
        assertTrue(plan.unresolved().isEmpty());
    }

    @Test
    void filteredGasTargetIsPreferredOverUnfiltered() {
        WarehouseGasPlanner.Station source = new WarehouseGasPlanner.Station("I", true,
            List.of(new WarehouseGasPlanner.Tank(100, new ItemStack(Items.STONE), 10)));
        WarehouseGasPlanner.Station filtered = new WarehouseGasPlanner.Station("H", true,
            List.of(new WarehouseGasPlanner.Tank(100, ItemStack.EMPTY, 0)),
            key -> key.is(Items.STONE), true);
        WarehouseGasPlanner.Station unfiltered = new WarehouseGasPlanner.Station("F", true,
            List.of(new WarehouseGasPlanner.Tank(100, ItemStack.EMPTY, 0)));

        WarehouseGasPlanner.Plan plan = WarehouseGasPlanner.plan(
            List.of(source, filtered, unfiltered), WarehouseMergeMode.STRONG);

        assertEquals(1, plan.batches().size());
        assertEquals("H", plan.batches().get(0).targetAddress());
        assertTrue(plan.unresolved().isEmpty());
    }

    @Test
    void gasFilterRejectedTargetIsNotUsed() {
        WarehouseGasPlanner.Station source = new WarehouseGasPlanner.Station("D", false, List.of(
            new WarehouseGasPlanner.Tank(100, new ItemStack(Items.STONE), 50)));
        WarehouseGasPlanner.Station target = new WarehouseGasPlanner.Station("F", true,
            List.of(new WarehouseGasPlanner.Tank(100, ItemStack.EMPTY, 0)),
            key -> key.is(Items.DIRT));

        WarehouseGasPlanner.Plan plan = WarehouseGasPlanner.plan(List.of(source, target));

        assertEquals(1, plan.batches().size());
        assertEquals("", plan.batches().get(0).targetAddress());
        assertTrue(plan.unresolved().isEmpty());
    }
}
