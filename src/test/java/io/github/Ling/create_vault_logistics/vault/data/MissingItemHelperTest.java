package io.github.Ling.create_vault_logistics.vault.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import io.github.Ling.create_vault_logistics.vault.storage.StorageTestSupport;
import io.github.Ling.create_vault_logistics.vault.storage.SturdyStorage;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MissingItemHelperTest {

    private static final HolderLookup.Provider REGISTRIES = StorageTestSupport.registries();

    @BeforeAll
    static void useBarrierAsPlaceholder() {
        MissingItemHelper.setPlaceholderItemForTesting(Items.BARRIER);
    }

    @AfterAll
    static void resetPlaceholder() {
        MissingItemHelper.setPlaceholderItemForTesting(null);
    }

    @Test
    void unknownItemBecomesPlaceholderAndKeepsOriginalId() {
        CompoundTag unknown = new CompoundTag();
        unknown.putString("id", "removed_mod:strange_item");
        unknown.putInt("count", 5);

        ItemStack stack = MissingItemHelper.parseOrPlaceholder(REGISTRIES, unknown, true);
        assertTrue(stack.is(Items.BARRIER));
        assertEquals(5, stack.getCount());
        assertEquals("removed_mod:strange_item", MissingItemHelper.originalId(stack));

        // 模组仍然不在：resolve 不会把内容变成空。
        assertTrue(MissingItemHelper.resolve(stack, REGISTRIES).is(Items.BARRIER));
    }

    @Test
    void placeholderResolvesBackToKnownItem() {
        CompoundTag diamond = new CompoundTag();
        diamond.putString("id", "minecraft:diamond");
        diamond.putInt("count", 5);

        ItemStack placeholder = MissingItemHelper.placeholder(diamond, true);
        assertTrue(placeholder.is(Items.BARRIER));
        ItemStack restored = MissingItemHelper.resolve(placeholder, REGISTRIES);
        assertTrue(restored.is(Items.DIAMOND));
        assertEquals(5, restored.getCount());
    }

    @Test
    void legacyItemHandlerPayloadGetsPlaceholderInsteadOfSilentDrop() {
        CompoundTag payload = new CompoundTag();
        payload.putInt("Size", 10);
        ListTag items = new ListTag();
        CompoundTag entry = new CompoundTag();
        entry.putInt("Slot", 2);
        entry.putString("id", "removed_mod:lost_item");
        entry.putInt("count", 7);
        items.add(entry);
        payload.put("Items", items);

        MissingItemHelper.rewriteLegacyItems(payload, REGISTRIES);
        ItemStackHandler handler = new ItemStackHandler(0);
        handler.deserializeNBT(REGISTRIES, payload);
        assertTrue(handler.getStackInSlot(2).is(Items.BARRIER));
        assertEquals(7, handler.getStackInSlot(2).getCount());
    }

    @Test
    void sturdyEntriesKeepMissingItemCount() {
        CompoundTag payload = new CompoundTag();
        ListTag entries = new ListTag();
        CompoundTag entry = new CompoundTag();
        CompoundTag item = new CompoundTag();
        item.putString("id", "removed_mod:lost_item");
        item.putInt("count", 1);
        entry.put("Item", item);
        entry.putInt("Count", 3);
        entries.add(entry);
        payload.put("Entries", entries);

        SturdyStorage storage = new SturdyStorage(10);
        storage.load(payload, REGISTRIES);
        assertEquals(3, storage.usedUnits());
        assertEquals(3, countBarriers(storage));
    }

    @Test
    void templateTableLoadsMissingItemAsPlaceholder() {
        CompoundTag tableTag = new CompoundTag();
        ListTag templates = new ListTag();
        CompoundTag entry = new CompoundTag();
        entry.putInt(ItemTemplateTable.TAG_ID, 0);
        CompoundTag item = new CompoundTag();
        item.putString("id", "removed_mod:lost_item");
        item.putInt("count", 1);
        entry.put(ItemTemplateTable.TAG_ITEM, item);
        templates.add(entry);
        tableTag.put(ItemTemplateTable.TAG_TEMPLATES, templates);

        ItemTemplateTable table = ItemTemplateTable.load(UUID.randomUUID(), tableTag, REGISTRIES);
        assertTrue(table.template(0).is(Items.BARRIER));
        assertEquals("removed_mod:lost_item", MissingItemHelper.originalId(table.template(0)));
    }

    private static int countBarriers(SturdyStorage storage) {
        int count = 0;
        for (int slot = 0; slot < storage.getSlots(); slot++) {
            ItemStack stack = storage.getStackInSlot(slot);
            if (stack.is(Items.BARRIER)) {
                count += stack.getCount();
            }
        }
        return count;
    }
}
