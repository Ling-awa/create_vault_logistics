package io.github.Ling.create_vault_logistics.vault.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.ItemStackHandler;

import org.junit.jupiter.api.Test;

/**
 * 黄铜的**类型表**（PLAN §4.3）：同种合并、异种占位、类型位满拒收、每种饱和到 int 上限、
 * 读取真实数量但抽取一次最多一组、序列化往返，以及从 P1 的物品槽 payload 迁移。
 */
class BrassStorageTest {

    @Test
    void sameTypeMergesIntoOneSlot() {
        BrassStorage storage = new BrassStorage(2);
        assertTrue(storage.insertItem(0, new ItemStack(Items.DIAMOND, 100), false).isEmpty());
        assertEquals(100, storage.amountInSlot(0));
        assertEquals(1, storage.usedUnits());

        storage.insertItem(0, new ItemStack(Items.DIAMOND, 50), false);
        assertEquals(150, storage.amountInSlot(0), "同种继续加，不会占第二个类型位");
        assertEquals(1, storage.usedUnits());
    }

    @Test
    void theVisibleStackIsTheRealCount() {
        BrassStorage storage = new BrassStorage(2);
        storage.insertItem(0, new ItemStack(Items.DIAMOND, 100), false);
        assertEquals(100, storage.getStackInSlot(0).getCount(),
            "读取要报真实数量：库存摘要/股票机/工厂面板读的就是 getCount()");
        assertEquals(100, storage.amountInSlot(0));
        assertEquals(Integer.MAX_VALUE, storage.getSlotLimit(0), "槽上限也要跟着说真话");
    }

    @Test
    void readingIsRealButExtractionIsOneStack() {
        BrassStorage storage = new BrassStorage(1);
        storage.insertItem(0, new ItemStack(Items.DIAMOND, 1000), false);
        assertEquals(1000, storage.getStackInSlot(0).getCount(), "读 1000");
        assertEquals(64, storage.extractItem(0, 1000, false).getCount(), "但一次最多抽一组");
        assertEquals(936, storage.amountInSlot(0));
        assertEquals(936, storage.getStackInSlot(0).getCount(), "抽完再读，剩多少就报多少");
    }

    @Test
    void differentTypesTakeDifferentSlotsAndRejectWhenFull() {
        BrassStorage storage = new BrassStorage(2);
        storage.insertItem(0, new ItemStack(Items.DIAMOND, 1), false);
        storage.insertItem(1, new ItemStack(Items.APPLE, 1), false);
        assertEquals(2, storage.usedUnits());

        ItemStack bread = new ItemStack(Items.BREAD, 1);
        assertEquals(1, storage.insertItem(0, bread, false).getCount(), "两种已经占满，第三种收不了");
        assertEquals(1, storage.insertItem(1, bread, false).getCount());
        assertEquals(2, storage.usedUnits());
    }

    @Test
    void componentsDistinguishTypes() {
        BrassStorage storage = new BrassStorage(2);
        storage.insertItem(0, new ItemStack(Items.DIAMOND, 1), false);

        ItemStack named = new ItemStack(Items.DIAMOND, 1);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("shiny"));
        // 只有 2 个类型位：命名钻石是"另一种"，会占第 2 位。
        assertTrue(storage.insertItem(1, named, false).isEmpty());
        assertEquals(1, storage.amountInSlot(0));
        assertEquals(1, storage.amountInSlot(1));

        ItemStack namedAgain = named.copy();
        assertTrue(storage.insertItem(1, namedAgain, false).isEmpty(), "组件全等才算同一种");
        assertEquals(2, storage.amountInSlot(1));
    }

    @Test
    void extractionNeverHandsOutMoreThanOneStack() {
        BrassStorage storage = new BrassStorage(1);
        storage.insertItem(0, new ItemStack(Items.DIAMOND, 1000), false);

        ItemStack extracted = storage.extractItem(0, 500, false);
        assertEquals(64, extracted.getCount(), "一次调用最多一组，避免把 1000 件的堆叠漏给别的模组");
        assertEquals(936, storage.amountInSlot(0));
    }

    @Test
    void saturatesAtIntegerMax() {
        BrassStorage storage = new BrassStorage(1);
        ItemStack huge = new ItemStack(Items.DIAMOND, Integer.MAX_VALUE);
        assertTrue(storage.insertItem(0, huge, false).isEmpty());
        assertEquals(Integer.MAX_VALUE, storage.amountInSlot(0));

        assertEquals(1, storage.insertItem(0, new ItemStack(Items.DIAMOND, 1), false).getCount(),
            "到顶之后一件也收不了");
        assertEquals(Integer.MAX_VALUE, storage.amountInSlot(0));
    }

    @Test
    void comparatorFollowsTypeOccupancy() {
        BrassStorage storage = new BrassStorage(2);
        assertEquals(0, storage.comparatorLevel());
        storage.insertItem(0, new ItemStack(Items.DIAMOND, 1), false);
        assertEquals(7, storage.comparatorLevel(), "1/2 种");
        storage.insertItem(1, new ItemStack(Items.APPLE, 1), false);
        assertEquals(15, storage.comparatorLevel());
    }

    @Test
    void survivesSaveAndLoad() {
        HolderLookup.Provider registries = StorageTestSupport.registries();
        BrassStorage storage = new BrassStorage(3);
        storage.insertItem(0, new ItemStack(Items.DIAMOND, 70_000), false);
        storage.insertItem(1, new ItemStack(Items.APPLE, 3), false);
        CompoundTag payload = storage.save(registries);
        assertTrue(payload.contains("Types"));

        BrassStorage loaded = new BrassStorage(3);
        loaded.load(payload, registries);
        assertEquals(70_000, loaded.amountInSlot(0));
        assertEquals(3, loaded.amountInSlot(1));
        assertEquals(2, loaded.usedUnits());
        assertEquals(ItemStack.EMPTY, loaded.getStackInSlot(2));
    }

    @Test
    void importsLegacyItemPayload() {
        HolderLookup.Provider registries = StorageTestSupport.registries();
        // P1 的临时形态：黄铜方块里存的是物品槽 NBT。升级后第一次读要把它并进类型表。
        ItemStackHandler legacy = new ItemStackHandler(2);
        legacy.setStackInSlot(0, new ItemStack(Items.DIAMOND, 10));
        legacy.setStackInSlot(1, new ItemStack(Items.DIAMOND, 5));
        CompoundTag payload = legacy.serializeNBT(registries);

        BrassStorage storage = new BrassStorage(2);
        storage.load(payload, registries);
        assertEquals(15, storage.amountInSlot(0), "同种的两叠并进同一个类型位");
        assertEquals(1, storage.usedUnits());
    }
}
