package io.github.Ling.create_varied_vaults.vault.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.junit.jupiter.api.Test;

/**
 * 坚固板的**计件额度**（PLAN §4.2）：额度跨格共享、一件算 1、超额度拒收、序列化往返。
 */
class SturdyStorageTest {

    private static final int BUDGET = 400;

    @Test
    void budgetIsSharedAcrossSlots() {
        SturdyStorage storage = new SturdyStorage(BUDGET);
        storage.insertStacked(new ItemStack(Items.COBBLESTONE, 300));
        assertEquals(300, storage.usedUnits(), "300 个圆石就是 300 点额度");

        // 还剩 100 点额度：150 个圆石只能收 100，退 50。
        ItemStack leftover = insertAcross(storage, new ItemStack(Items.COBBLESTONE, 150));
        assertEquals(50, leftover.getCount(), "额度跨格共享，不是每格 64 各自算");
        assertEquals(BUDGET, storage.usedUnits());
    }

    @Test
    void rejectsOnceBudgetIsFull() {
        SturdyStorage storage = new SturdyStorage(BUDGET);
        storage.insertStacked(new ItemStack(Items.COBBLESTONE, BUDGET));
        assertEquals(BUDGET, storage.usedUnits());

        ItemStack rejected = storage.insertItem(0, new ItemStack(Items.COBBLESTONE, 1), false);
        assertEquals(1, rejected.getCount(), "额度满了就一件都不收");
        assertEquals(BUDGET, storage.usedUnits());
    }

    @Test
    void nonStackableItemsCostOneEach() {
        SturdyStorage storage = new SturdyStorage(BUDGET);
        ItemStack leftover = insertAcross(storage, new ItemStack(Items.IRON_PICKAXE, 5));
        assertTrue(leftover.isEmpty());
        assertEquals(5, storage.usedUnits(), "5 把铁镐 = 5 件");
        assertEquals(5, count(storage, Items.IRON_PICKAXE));
    }

    @Test
    void extractionFreesBudgetAgain() {
        SturdyStorage storage = new SturdyStorage(BUDGET);
        storage.insertStacked(new ItemStack(Items.COBBLESTONE, BUDGET));

        ItemStack extracted = storage.extractItem(0, 64, false);
        assertEquals(64, extracted.getCount());
        assertEquals(BUDGET - 64, storage.usedUnits());

        assertTrue(storage.insertItem(0, new ItemStack(Items.COBBLESTONE, 64), false).isEmpty(),
            "腾出来的额度应该能再塞回去");
        assertEquals(BUDGET, storage.usedUnits());
    }

    @Test
    void comparatorFollowsItemCountNotSlotCount() {
        SturdyStorage storage = new SturdyStorage(BUDGET);
        assertEquals(0, storage.comparatorLevel());
        storage.insertStacked(new ItemStack(Items.COBBLESTONE, 200));
        assertEquals(7, storage.comparatorLevel(), "200/400 = 7.5 → 7");
        storage.insertStacked(new ItemStack(Items.COBBLESTONE, 200));
        assertEquals(15, storage.comparatorLevel());
    }

    @Test
    void survivesSaveAndLoad() {
        HolderLookup.Provider registries = StorageTestSupport.registries();
        SturdyStorage storage = new SturdyStorage(BUDGET);
        storage.insertStacked(new ItemStack(Items.COBBLESTONE, 130));
        storage.insertStacked(new ItemStack(Items.IRON_PICKAXE, 3));
        CompoundTag payload = storage.save(registries);

        SturdyStorage loaded = new SturdyStorage(BUDGET);
        loaded.load(payload, registries);
        assertEquals(133, loaded.usedUnits());
        assertEquals(130, count(loaded, Items.COBBLESTONE));
        assertEquals(3, count(loaded, Items.IRON_PICKAXE));
    }

    @Test
    void loadNeverExceedsTheBudget() {
        HolderLookup.Provider registries = StorageTestSupport.registries();
        SturdyStorage source = new SturdyStorage(64);
        source.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 64));
        CompoundTag payload = source.save(registries);

        SturdyStorage loaded = new SturdyStorage(64);
        loaded.load(payload, registries);
        assertEquals(64, loaded.usedUnits());
        assertTrue(insertAcross(loaded, new ItemStack(Items.COBBLESTONE, 1)).getCount() == 1,
            "读进来的记录已经占满额度");
    }

    // ------------------------------------------------------------------ helpers

    /** 一格一格试，返回塞不进去的余量。 */
    private static ItemStack insertAcross(SturdyStorage storage, ItemStack stack) {
        ItemStack remaining = stack;
        for (int slot = 0; slot < storage.getSlots() && !remaining.isEmpty(); slot++) {
            remaining = storage.insertItem(slot, remaining, false);
        }
        return remaining;
    }

    private static int count(SturdyStorage storage, Item item) {
        int total = 0;
        for (int slot = 0; slot < storage.getSlots(); slot++) {
            ItemStack stack = storage.getStackInSlot(slot);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }
}
