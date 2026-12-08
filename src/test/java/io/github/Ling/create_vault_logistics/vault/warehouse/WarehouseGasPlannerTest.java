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
