package io.github.Ling.create_vault_logistics.vault.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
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

    @Test
    void deduplicatesIdenticalComplexStacksOnDisk() {
        HolderLookup.Provider registries = StorageTestSupport.registries();
        SturdyStorage storage = new SturdyStorage(BUDGET);
        ItemStack namedSword = new ItemStack(Items.DIAMOND_SWORD);
        namedSword.set(DataComponents.CUSTOM_NAME, Component.literal("same sturdy stack"));
        for (int i = 0; i < 100; i++) {
            assertTrue(storage.insertItem(0, namedSword.copy(), false).isEmpty());
        }
        assertEquals(100, storage.usedUnits());

        CompoundTag payload = storage.save(registries);
        ListTag entries = payload.getList("Entries", Tag.TAG_COMPOUND);
        assertEquals(1, entries.size(), "100 份相同 components 的物品应该只写一条 NBT");
        assertEquals(100, entries.getCompound(0).getInt("Count"));

        SturdyStorage loaded = new SturdyStorage(BUDGET);
        loaded.load(payload, registries);
        assertEquals(100, loaded.usedUnits());
        assertEquals(100, count(loaded, Items.DIAMOND_SWORD),
            "读回后应该仍然有 100 把，而不是一条 Count=100 被当成一份");
    }

    @Test
    void differentComponentsStaySeparate() {
        HolderLookup.Provider registries = StorageTestSupport.registries();
        SturdyStorage storage = new SturdyStorage(BUDGET);
        ItemStack first = new ItemStack(Items.DIAMOND_SWORD);
        first.set(DataComponents.CUSTOM_NAME, Component.literal("first"));
        ItemStack second = new ItemStack(Items.DIAMOND_SWORD);
        second.set(DataComponents.CUSTOM_NAME, Component.literal("second"));
        assertTrue(storage.insertItem(0, first, false).isEmpty());
        assertTrue(storage.insertItem(1, second, false).isEmpty());

        CompoundTag payload = storage.save(registries);
        assertEquals(2, payload.getList("Entries", Tag.TAG_COMPOUND).size(),
            "components 不同的物品不能合并成同一条");
        SturdyStorage loaded = new SturdyStorage(BUDGET);
        loaded.load(payload, registries);
        assertEquals(2, loaded.usedUnits());
        assertEquals(2, count(loaded, Items.DIAMOND_SWORD));
    }

    @Test
    void legacySlotPayloadStillLoads() {
        HolderLookup.Provider registries = StorageTestSupport.registries();
        CompoundTag legacy = new CompoundTag();
        legacy.putInt("Size", BUDGET);
        ListTag items = new ListTag();
        CompoundTag entry = new CompoundTag();
        entry.putInt("Slot", 3);
        items.add(new ItemStack(Items.COBBLESTONE, 64).save(registries, entry));
        legacy.put("Items", items);

        SturdyStorage loaded = new SturdyStorage(BUDGET);
        loaded.load(legacy, registries);
        assertEquals(64, loaded.usedUnits(), legacy.toString());
        assertEquals(64, count(loaded, Items.COBBLESTONE));
    }

    @Test
    void compactViewHasOneSlotPerTypePlusOneEmpty() {
        SturdyStorage storage = new SturdyStorage(BUDGET);
        assertEquals(1, storage.getSlots(), "empty sturdy has one empty slot");
        storage.insertStacked(new ItemStack(Items.COBBLESTONE, 300));
        assertEquals(2, storage.getSlots(), "one type + one empty slot");
        storage.insertStacked(new ItemStack(Items.DIAMOND_SWORD));
        assertEquals(3, storage.getSlots(), "two types + one empty slot");
        assertEquals(2, storage.typeCount());
    }

    @Test
    void combinedHandlerMapsCompactParts() {
        SturdyStorage first = new SturdyStorage(BUDGET);
        SturdyStorage second = new SturdyStorage(BUDGET);
        SturdyCombinedItemHandler combined = new SturdyCombinedItemHandler(
            new net.neoforged.neoforge.items.IItemHandlerModifiable[] {first, second});

        assertEquals(2, combined.getSlots());
        assertTrue(combined.insertItem(0, new ItemStack(Items.COBBLESTONE, 300), false).isEmpty());
        assertTrue(combined.insertItem(1, new ItemStack(Items.DIAMOND_SWORD), false).isEmpty());
        assertEquals(300, first.getStackInSlot(0).getCount());
        assertEquals(1, combined.getStackInSlot(1).getCount());
        assertEquals(64, combined.extractItem(0, 64, false).getCount());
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
