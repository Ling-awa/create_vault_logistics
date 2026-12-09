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

        assertTrue(plan.batches().isEmpty());
        assertFalse(plan.unresolved().isEmpty());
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
    void filteredAirVaultKeepsExistingGasTypesWithoutPausing() {
        // H: 3 gases and a filter that only accepts STONE. I: one STONE tank.
        // DIRT/GRAVEL cannot enter H through the filter, but they already live there;
        // they must not be reported as unresolved and pause the task.
        WarehouseGasPlanner.Station h = new WarehouseGasPlanner.Station("H", true,
            List.of(
                new WarehouseGasPlanner.Tank(100, new ItemStack(Items.STONE), 10),
                new WarehouseGasPlanner.Tank(100, new ItemStack(Items.DIRT), 10),
                new WarehouseGasPlanner.Tank(100, new ItemStack(Items.GRAVEL), 10)),
            key -> key.is(Items.STONE));
        WarehouseGasPlanner.Station i = new WarehouseGasPlanner.Station("I", true,
            List.of(new WarehouseGasPlanner.Tank(100, new ItemStack(Items.STONE), 5)));

        WarehouseGasPlanner.Plan plan = WarehouseGasPlanner.plan(
            List.of(h, i), WarehouseMergeMode.WEAK);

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

        assertTrue(plan.batches().isEmpty());
        assertFalse(plan.unresolved().isEmpty());
    }
}
