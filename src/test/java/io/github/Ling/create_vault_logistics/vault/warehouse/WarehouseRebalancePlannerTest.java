package io.github.Ling.create_vault_logistics.vault.warehouse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.github.Ling.create_vault_logistics.vault.inbound.CheckpointAddressSettings;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.junit.jupiter.api.Test;

class WarehouseRebalancePlannerTest {

    @Test
    void lowCountStackableMovesToSturdy() {
        WarehouseRebalancePlanner.Plan plan = plan(
            WarehouseMergeMode.WEAK, 64, 1024,
            List.of(general("chest", 9, stack(Items.OAK_PLANKS, 10)),
                sturdy("sturdy", 100)));

        assertFalse(plan.isEmpty());
        assertEquals(10, moved(plan, "chest", "sturdy"));
        assertTrue(plan.unresolved().isEmpty());
    }

    @Test
    void highCountStackableMovesToBrass() {
        WarehouseRebalancePlanner.Plan plan = plan(
            WarehouseMergeMode.WEAK, 64, 1024,
            List.of(general("chest", 32, stack(Items.OAK_PLANKS, 2000)),
                brass("brass", 5)));

        assertFalse(plan.isEmpty());
        assertEquals(2000, moved(plan, "chest", "brass"));
    }

    @Test
    void nonStackableAboveBrassThresholdPrefersBrass() {
        WarehouseRebalancePlanner.Plan plan = plan(
            WarehouseMergeMode.WEAK, 64, 10,
            List.of(general("chest", 20, stack(Items.IRON_SWORD, 20)),
                brass("brass", 5), sturdy("sturdy", 100)));

        assertFalse(plan.isEmpty());
        assertEquals(20, moved(plan, "chest", "brass"));
        assertEquals(0, moved(plan, "chest", "sturdy"));
    }

    @Test
    void nonStackableFallsBackToSturdyWhenBrassHasNoTypeSlot() {
        WarehouseRebalancePlanner.Plan plan = plan(
            WarehouseMergeMode.WEAK, 64, 10,
            List.of(general("chest", 20, stack(Items.IRON_SWORD, 20)),
                brassFull("brass"), sturdy("sturdy", 100)));

        assertFalse(plan.isEmpty());
        assertEquals(20, moved(plan, "chest", "sturdy"));
    }

    @Test
    void weakMergeFillsPartialStacksButStrongMergeMovesWholeType() {
        List<WarehouseRebalancePlanner.Container> containers = List.of(
            general("a", 2, stack(Items.OAK_PLANKS, 32)),
            general("b", 2, stack(Items.OAK_PLANKS, 32)));
        WarehouseRebalancePlanner.Plan weak = WarehouseRebalancePlanner.planWithContainers(
            containers, task(WarehouseMergeMode.WEAK, 0, 0));
        assertFalse(weak.isEmpty());
        assertEquals(32, moved(weak, "a", "b") + moved(weak, "b", "a"));

        WarehouseRebalancePlanner.Plan strong = WarehouseRebalancePlanner.planWithContainers(
            List.of(general("a", 2, stack(Items.OAK_PLANKS, 50)),
                general("b", 2, stack(Items.OAK_PLANKS, 10))),
            task(WarehouseMergeMode.STRONG, 0, 0));
        assertFalse(strong.isEmpty());
        assertEquals(10, moved(strong, "b", "a"));
    }

    @Test
    void sturdyWeakMergeDoesNothingButStrongMergeCombines() {
        List<WarehouseRebalancePlanner.Container> containers = List.of(
            sturdy("a", 100, stack(Items.OAK_PLANKS, 10)),
            sturdy("b", 100, stack(Items.OAK_PLANKS, 10)));

        WarehouseRebalancePlanner.Plan weak = WarehouseRebalancePlanner.planWithContainers(
            containers, task(WarehouseMergeMode.WEAK, 64, 1024));
        assertTrue(weak.isEmpty());

        WarehouseRebalancePlanner.Plan strong = WarehouseRebalancePlanner.planWithContainers(
            containers, task(WarehouseMergeMode.STRONG, 64, 1024));
        assertFalse(strong.isEmpty());
        assertEquals(10, moved(strong, "b", "a"));
    }

    @Test
    void brassAlwaysMergesSmallerIntoLarger() {
        WarehouseRebalancePlanner.Plan plan = plan(
            WarehouseMergeMode.WEAK, 0, 1,
            List.of(brassWith("a", 5, stack(Items.OAK_PLANKS, 10)),
                brassWith("b", 5, stack(Items.OAK_PLANKS, 3))));

        assertFalse(plan.isEmpty());
        assertEquals(3, moved(plan, "b", "a"));
    }

    @Test
    void weakMergeMergesPartialsWheneverItFreesASlot() {
        WarehouseRebalancePlanner.Plan partial = plan(
            WarehouseMergeMode.WEAK, 0, 0,
            List.of(general("a", 1, stack(Items.OAK_PLANKS, 10)),
                general("b", 1, stack(Items.OAK_PLANKS, 20))));
        assertEquals(10, moved(partial, "a", "b"));

        WarehouseRebalancePlanner.Plan sameContainer = plan(
            WarehouseMergeMode.WEAK, 0, 0,
            List.of(general("a", 2,
                stack(Items.OAK_PLANKS, 10), stack(Items.OAK_PLANKS, 20))));
        assertEquals(10, moved(sameContainer, "a", "a"));

        WarehouseRebalancePlanner.Plan fullStack = plan(
            WarehouseMergeMode.WEAK, 0, 0,
            List.of(general("a", 1, stack(Items.OAK_PLANKS, 30)),
                general("b", 1, stack(Items.OAK_PLANKS, 34))));
        assertFalse(fullStack.isEmpty());
        assertEquals(30, moved(fullStack, "a", "b"));
    }

    @Test
    void weakMergeStillMergesGeneralPartialsWhenPreferredVaultIsFull() {
        WarehouseRebalancePlanner.Plan plan = plan(
            WarehouseMergeMode.WEAK, 64, 1024,
            List.of(general("a", 1, stack(Items.OAK_PLANKS, 10)),
                general("b", 1, stack(Items.OAK_PLANKS, 10)),
                sturdy("sturdy", 0)));

        assertEquals(10, moved(plan, "a", "b"));
    }

    @Test
    void fullPartialStacksAreLeftAloneByWeakMerge() {
        WarehouseRebalancePlanner.Plan plan = plan(
            WarehouseMergeMode.WEAK, 0, 0,
            List.of(general("a", 1, stack(Items.OAK_PLANKS, 64)),
                general("b", 1, stack(Items.OAK_PLANKS, 64))));

        assertTrue(plan.isEmpty());
    }

    private static WarehouseRebalancePlanner.Plan plan(WarehouseMergeMode mode, int sturdy,
                                                       int brass,
                                                       List<WarehouseRebalancePlanner.Container> containers) {
        return WarehouseRebalancePlanner.planWithContainers(
            containers, task(mode, sturdy, brass));
    }

    private static WarehouseTask task(WarehouseMergeMode mode, int sturdy, int brass) {
        return new WarehouseTask(UUID.randomUUID(), UUID.randomUUID(), BlockPos.ZERO,
            mode, sturdy, brass, 8, "staging", 1, WarehouseTaskState.PLANNED);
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

    private static WarehouseRebalancePlanner.Container brass(String address, int types) {
        return brassWith(address, types);
    }

    private static WarehouseRebalancePlanner.Container brassWith(String address, int types,
                                                                 ItemStack... contents) {
        return new WarehouseRebalancePlanner.Container(address, null,
            CheckpointAddressSettings.defaults(0), WarehouseRebalancePlanner.Kind.BRASS,
            WarehouseStorageModel.brass(types, List.of(contents)));
    }

    private static WarehouseRebalancePlanner.Container brassFull(String address) {
        return new WarehouseRebalancePlanner.Container(address, null,
            CheckpointAddressSettings.defaults(0), WarehouseRebalancePlanner.Kind.BRASS,
            WarehouseStorageModel.brass(1, List.of(stack(Items.STONE, 64))));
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
