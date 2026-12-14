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

class WarehouseEvacuationPlannerTest {

    @Test
    void lowCountItemsMoveToSturdy() {
        WarehouseRebalancePlanner.Plan plan = plan(
            general("general", 2, stack(Items.OAK_PLANKS, 10)),
            sturdy("sturdy", 100));

        assertEquals(10, moved(plan, "general", "sturdy"));
    }

    @Test
    void highCountItemsMoveToBrass() {
        WarehouseRebalancePlanner.Plan plan = plan(
            general("general", 64, stack(Items.OAK_PLANKS, 2000)),
            brass("brass", 5));

        assertEquals(2000, moved(plan, "general", "brass"));
    }

    @Test
    void thresholdViolationsLeaveSpecialVaults() {
        WarehouseRebalancePlanner.Plan plan = plan(
            sturdy("sturdy", 100, stack(Items.OAK_PLANKS, 30)),
            general("general", 1));

        assertEquals(30, moved(plan, "sturdy", "general"));
    }

    @Test
    void middleCountsStayInGeneral() {
        WarehouseRebalancePlanner.Plan plan = plan(
            general("general", 2, stack(Items.OAK_PLANKS, 20)));

        assertTrue(plan.batches().isEmpty());
    }

    @Test
    void generalContainersAreNotShuffled() {
        WarehouseRebalancePlanner.Plan plan = plan(
            general("a", 2, stack(Items.OAK_PLANKS, 10)),
            general("b", 2, stack(Items.OAK_PLANKS, 20)));

        assertTrue(plan.batches().isEmpty());
    }

    @Test
    void nonStackableItemsGoToSturdy() {
        WarehouseRebalancePlanner.Plan plan = plan(
            general("general", 4, stack(Items.IRON_SWORD, 3)),
            sturdy("sturdy", 100),
            brass("brass", 5));

        assertEquals(3, moved(plan, "general", "sturdy"));
        assertEquals(0, moved(plan, "general", "brass"));
    }

    @Test
    void noCompatibleTargetLeavesItemInPlace() {
        WarehouseRebalancePlanner.Plan plan = plan(
            sturdy("sturdy", 100, stack(Items.OAK_PLANKS, 30)),
            general("general", 0));

        assertTrue(plan.batches().isEmpty());
    }

    @Test
    void highCountDoesNotFallBackToGeneral() {
        WarehouseRebalancePlanner.Plan plan = plan(
            sturdy("sturdy", 2000, stack(Items.OAK_PLANKS, 2000)),
            general("general", 64));

        assertTrue(plan.batches().isEmpty());
    }

    @Test
    void highCountDoesNotFallBackToSturdy() {
        WarehouseRebalancePlanner.Plan plan = plan(
            general("general", 64, stack(Items.OAK_PLANKS, 2000)),
            sturdy("sturdy", 100));

        assertTrue(plan.batches().isEmpty());
    }

    @Test
    void sameItemContainerWinsBeforeAddressOrder() {
        WarehouseRebalancePlanner.Plan plan = plan(
            sturdy("A", 200,
                stack(Items.OAK_SIGN, 16),
                stack(Items.OAK_PLANKS, 64)),
            general("B", 2, stack(Items.OAK_PLANKS, 64)),
            general("C", 2, stack(Items.OAK_SIGN, 16)));

        assertEquals(16, moved(plan, "A", "C"), "signs should join the existing signs");
        assertEquals(64, moved(plan, "A", "B"), "planks should join the existing planks");
    }

    @Test
    void zeroThresholdsDisableClassification() {
        WarehouseRebalancePlanner.Plan plan = planWithThresholds(0, 0,
            general("general", 2, stack(Items.OAK_PLANKS, 2000)),
            sturdy("sturdy", 100));

        assertTrue(plan.batches().isEmpty());
    }

    @Test
    void negativeThresholdsMeanFilterOnly() {
        WarehouseRebalancePlanner.Plan plan = planWithThresholds(-1, -1,
            general("general", 2, stack(Items.OAK_PLANKS, 10)),
            sturdy("sturdy", 100),
            brass("brass", 5));

        assertTrue(plan.batches().isEmpty());
    }

    @Test
    void negativeSturdyKeepsUnstackablesOutOfSturdy() {
        WarehouseRebalancePlanner.Plan plan = planWithThresholds(-1, 1280,
            general("general", 4, stack(Items.IRON_SWORD, 3)),
            sturdy("sturdy", 100));

        assertTrue(plan.batches().isEmpty());
    }

    @Test
    void negativeSturdyLeavesBrassClassificationEnabled() {
        WarehouseRebalancePlanner.Plan plan = planWithThresholds(-1, 1280,
            general("general", 64, stack(Items.OAK_PLANKS, 2000)),
            brass("brass", 5));

        assertEquals(2000, moved(plan, "general", "brass"));
    }

    @Test
    void reservedCapacityCannotBePlannedTwice() {
        WarehouseRebalancePlanner.Container sturdy = sturdy("sturdy", 10);
        sturdy.reserve(stack(Items.OAK_PLANKS, 10));

        WarehouseRebalancePlanner.Plan plan = plan(
            general("general", 2, stack(Items.OAK_PLANKS, 10)), sturdy);

        assertEquals(0, moved(plan, "general", "sturdy"));
        assertTrue(plan.batches().isEmpty());
    }

    private static WarehouseRebalancePlanner.Plan plan(
        WarehouseRebalancePlanner.Container... containers) {
        return planWithThresholds(20, 1280, containers);
    }

    private static WarehouseRebalancePlanner.Plan planWithThresholds(
        int sturdyThreshold, int brassThreshold,
        WarehouseRebalancePlanner.Container... containers) {
        WarehouseTask task = new WarehouseTask(UUID.randomUUID(), UUID.randomUUID(),
            BlockPos.ZERO, sturdyThreshold, brassThreshold, 8,
            "staging", 1, WarehouseTaskState.PLANNED);
        return WarehouseRebalancePlanner.planEvacuationWithContainers(
            List.of(containers), task);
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

    private static ItemStack stack(net.minecraft.world.item.Item item, int count) {
        return new ItemStack(item, count);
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
