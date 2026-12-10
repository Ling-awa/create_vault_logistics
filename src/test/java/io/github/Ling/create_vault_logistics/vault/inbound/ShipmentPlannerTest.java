package io.github.Ling.create_vault_logistics.vault.inbound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshots;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.junit.jupiter.api.Test;

class ShipmentPlannerTest {

    @Test
    void splitsOnePackageAcrossTwoWarehouses() {
        WarehouseCandidate a = new WarehouseCandidate(
            "A", 10, 0, ItemStack.EMPTY, List.of(), CapacitySnapshots.sturdy(64));
        WarehouseCandidate b = new WarehouseCandidate(
            "B", 1, 1, ItemStack.EMPTY, List.of(), CapacitySnapshots.sturdy(400));

        ShipmentPlan plan = ShipmentPlanner.plan(null, List.of(
            new ItemStack(Items.STONE, 64),
            new ItemStack(Items.OAK_LOG, 64),
            new ItemStack(Items.DIRT, 64)
        ), List.of(a, b));

        assertEquals(2, plan.packagesByAddress().size());
        assertEquals(1, plan.packagesByAddress().get("A").size());
        assertEquals(1, plan.packagesByAddress().get("B").size());
        assertEquals(Items.STONE, plan.packagesByAddress().get("A").get(0).contents().get(0).getItem());
        assertTrue(plan.unassigned().isEmpty());
    }

    @Test
    void affinityBeatsHigherPriorityWhenNoFilters() {
        WarehouseCandidate highPriorityEmpty = new WarehouseCandidate(
            "A", 100, 0, ItemStack.EMPTY, List.of(), CapacitySnapshots.sturdy(400));
        WarehouseCandidate lowerPriorityWithStone = new WarehouseCandidate(
            "B", 1, 1, ItemStack.EMPTY, List.of(new ItemStack(Items.STONE, 10)),
            CapacitySnapshots.sturdy(400));

        ShipmentPlan plan = ShipmentPlanner.plan(null,
            List.of(new ItemStack(Items.STONE, 32)),
            List.of(highPriorityEmpty, lowerPriorityWithStone));

        assertEquals(1, plan.packagesByAddress().get("B").size());
        assertTrue(plan.packagesByAddress().get("A") == null);
    }

    @Test
    void equalPriorityUsesListOrder() {
        WarehouseCandidate first = new WarehouseCandidate(
            "first", 5, 0, ItemStack.EMPTY, List.of(), CapacitySnapshots.sturdy(64));
        WarehouseCandidate second = new WarehouseCandidate(
            "second", 5, 1, ItemStack.EMPTY, List.of(), CapacitySnapshots.sturdy(64));

        ShipmentPlan plan = ShipmentPlanner.plan(null,
            List.of(new ItemStack(Items.STONE, 32)),
            List.of(second, first));

        assertEquals(List.of("first"), List.copyOf(plan.packagesByAddress().keySet()));
    }

    @Test
    void packagesContainAtMostNineStacks() {
        WarehouseCandidate big = new WarehouseCandidate(
            "big", 1, 0, ItemStack.EMPTY, List.of(), CapacitySnapshots.sturdy(64 * 20));
        List<ItemStack> incoming = new java.util.ArrayList<>();
        for (int i = 0; i < 20; i++) {
            incoming.add(new ItemStack(Items.COBBLESTONE, 64));
        }

        ShipmentPlan plan = ShipmentPlanner.plan(null, incoming, List.of(big));
        List<ShipmentPlan.PackagePlan> packages = plan.packagesByAddress().get("big");
        assertEquals(3, packages.size());
        assertEquals(9, packages.get(0).contents().size());
        assertEquals(9, packages.get(1).contents().size());
        assertEquals(2, packages.get(2).contents().size());
    }

    @Test
    void noCapacityLeavesItemsUnassigned() {
        WarehouseCandidate full = new WarehouseCandidate(
            "full", 1, 0, ItemStack.EMPTY, List.of(), CapacitySnapshots.sturdy(0));

        ShipmentPlan plan = ShipmentPlanner.plan(null,
            List.of(new ItemStack(Items.STONE, 64)), List.of(full));

        assertTrue(plan.packagesByAddress().isEmpty());
        assertEquals(1, plan.unassigned().size());
        assertEquals(64, plan.unassigned().get(0).getCount());
    }

    @Test
    void rebalanceContentsAreNotReservedTwiceAtStaging() {
        WarehouseCandidate target = new WarehouseCandidate(
            "A", 1, 0, ItemStack.EMPTY, List.of(), CapacitySnapshots.sturdy(400));
        ItemStack taskStack = new ItemStack(Items.STONE, 64);
        taskStack.set(io.github.Ling.create_vault_logistics.vault.registry.AllVaults
            .REBALANCE_TARGET.get(), "A");

        ShipmentPlan plan = ShipmentPlanner.plan(null, List.of(
            taskStack, new ItemStack(Items.DIRT, 64)), List.of(target));

        ShipmentPlan.PackagePlan pkg = plan.packagesByAddress().get("A").get(0);
        assertEquals(2, pkg.contents().size());
        assertEquals(1, pkg.unreservedContents().size(),
            "only the normal stack still needs a staging reservation");
        assertEquals(Items.DIRT, pkg.unreservedContents().get(0).getItem());
    }

    @Test
    void allRebalancePackagesSkipStagingReservation() {
        WarehouseCandidate target = new WarehouseCandidate(
            "A", 1, 0, ItemStack.EMPTY, List.of(), CapacitySnapshots.sturdy(400));
        ItemStack taskStack = new ItemStack(Items.STONE, 64);
        taskStack.set(io.github.Ling.create_vault_logistics.vault.registry.AllVaults
            .REBALANCE_TARGET.get(), "A");

        ShipmentPlan plan = ShipmentPlanner.plan(null, List.of(taskStack), List.of(target));

        ShipmentPlan.PackagePlan pkg = plan.packagesByAddress().get("A").get(0);
        assertTrue(pkg.unreservedContents().isEmpty());
    }

    @Test
    void preallocatedTargetWinsOverNormalAffinity() {
        WarehouseCandidate affinity = new WarehouseCandidate(
            "A", 1, 0, ItemStack.EMPTY, List.of(new ItemStack(Items.OAK_PLANKS, 64)),
            CapacitySnapshots.sturdy(400));
        WarehouseCandidate preallocated = new WarehouseCandidate(
            "B", 0, 1, ItemStack.EMPTY, List.of(), CapacitySnapshots.sturdy(400));

        ShipmentPlan plan = ShipmentPlanner.plan(null,
            List.of(new ItemStack(Items.OAK_PLANKS, 64)),
            List.of(affinity, preallocated), stack -> "B");

        assertEquals(List.of("B"), List.copyOf(plan.packagesByAddress().keySet()));
        assertTrue(plan.unassigned().isEmpty());
    }
}

