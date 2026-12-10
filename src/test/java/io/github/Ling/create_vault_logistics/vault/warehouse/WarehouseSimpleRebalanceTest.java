package io.github.Ling.create_vault_logistics.vault.warehouse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import io.github.Ling.create_vault_logistics.vault.inbound.CheckpointAddressSettings;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.junit.jupiter.api.Test;

class WarehouseSimpleRebalanceTest {

    @Test
    void generalContainersAreNotRearranged() {
        WarehouseRebalancePlanner.Plan plan = WarehouseRebalancePlanner.planSimpleWithContainers(
            List.of(general("a", 2, stack(10)), general("b", 2, stack(20))),
            task(WarehouseMergeMode.WEAK));

        assertTrue(plan.batches().isEmpty());
        assertTrue(plan.unresolved().isEmpty());
    }

    @Test
    void brassContainersStillMergeInSimpleMode() {
        WarehouseRebalancePlanner.Plan plan = WarehouseRebalancePlanner.planSimpleWithContainers(
            List.of(brass("a", 5, stack(10)), brass("b", 5, stack(3))),
            task(WarehouseMergeMode.WEAK));

        assertEquals(3, moved(plan, "b", "a"));
    }

    @Test
    void sturdyMergeIsStrongOnly() {
        List<WarehouseRebalancePlanner.Container> containers = List.of(
            sturdy("a", 100, stack(10)), sturdy("b", 100, stack(10)));

        assertTrue(WarehouseRebalancePlanner.planSimpleWithContainers(
            containers, task(WarehouseMergeMode.WEAK)).batches().isEmpty());
        assertEquals(10, moved(WarehouseRebalancePlanner.planSimpleWithContainers(
            containers, task(WarehouseMergeMode.STRONG)), "b", "a"));
    }

    private static WarehouseTask task(WarehouseMergeMode mode) {
        return new WarehouseTask(UUID.randomUUID(), UUID.randomUUID(), BlockPos.ZERO,
            mode, 64, 1024, 8, "staging", 1, WarehouseTaskState.PLANNED);
    }

    private static WarehouseRebalancePlanner.Container general(String address, int slots,
                                                               ItemStack... contents) {
        return new WarehouseRebalancePlanner.Container(address, null,
            CheckpointAddressSettings.defaults(0), WarehouseRebalancePlanner.Kind.GENERAL,
            WarehouseStorageModel.general(List.of(contents), slots));
    }

    private static WarehouseRebalancePlanner.Container sturdy(String address, int budget,
                                                              ItemStack... contents) {
        return new WarehouseRebalancePlanner.Container(address, null,
            CheckpointAddressSettings.defaults(0), WarehouseRebalancePlanner.Kind.STURDY,
            WarehouseStorageModel.sturdy(budget, List.of(contents)));
    }

    private static WarehouseRebalancePlanner.Container brass(String address, int types,
                                                             ItemStack... contents) {
        return new WarehouseRebalancePlanner.Container(address, null,
            CheckpointAddressSettings.defaults(0), WarehouseRebalancePlanner.Kind.BRASS,
            WarehouseStorageModel.brass(types, List.of(contents)));
    }

    private static ItemStack stack(int count) {
        return new ItemStack(Items.OAK_PLANKS, count);
    }

    private static int moved(WarehouseRebalancePlanner.Plan plan, String source, String target) {
        int total = 0;
        for (WarehouseRebalancePlanner.Batch batch : plan.batches()) {
            if (!batch.sourceAddress().equals(source) || !batch.targetAddress().equals(target)) {
                continue;
            }
            for (ItemStack stack : batch.contents()) {
                total += stack.getCount();
            }
        }
        return total;
    }
}
