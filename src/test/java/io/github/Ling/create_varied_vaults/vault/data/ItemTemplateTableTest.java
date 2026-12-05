package io.github.Ling.create_varied_vaults.vault.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import io.github.Ling.create_varied_vaults.vault.storage.StorageTestSupport;
import io.github.Ling.create_varied_vaults.vault.storage.SturdyStorage;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.junit.jupiter.api.Test;

class ItemTemplateTableTest {

    private static final HolderLookup.Provider REGISTRIES = StorageTestSupport.registries();

    private static ItemStack namedSword(String name) {
        ItemStack stack = new ItemStack(Items.DIAMOND_SWORD);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }

    @Test
    void sameComponentsShareOneTemplateAndDifferentComponentsDoNot() {
        ItemTemplateTable table = new ItemTemplateTable(UUID.randomUUID());
        int first = table.intern(namedSword("same"));
        int second = table.intern(namedSword("same"));
        int third = table.intern(namedSword("different"));

        assertEquals(first, second);
        assertFalse(first == third);
        assertEquals(2, table.size());
    }

    @Test
    void tableSurvivesSaveAndLoad() {
        ItemTemplateTable table = new ItemTemplateTable(UUID.randomUUID());
        int id = table.intern(namedSword("saved"));
        ItemTemplateTable loaded = ItemTemplateTable.load(table.id(), table.save(REGISTRIES), REGISTRIES);

        assertNotNull(loaded.template(id));
        assertEquals(1, loaded.size());
        assertEquals(id, loaded.intern(namedSword("saved")));
    }

    @Test
    void encodeAndDecodeKeepSturdyEntries() {
        SturdyStorage storage = new SturdyStorage(400);
        ItemStack sword = namedSword("encoded");
        for (int slot = 0; slot < 10; slot++) {
            assertTrue(storage.insertItem(slot, sword.copy(), false).isEmpty());
        }
        CompoundTag payload = storage.save(REGISTRIES);
        ItemTemplateTable table = new ItemTemplateTable(UUID.randomUUID());

        CompoundTag encoded = table.encode(payload, REGISTRIES);
        assertTrue(encoded.contains(ItemTemplateTable.TAG_TABLE));
        assertFalse(encoded.contains("Entries"));
        assertEquals(1, encoded.getList(ItemTemplateTable.TAG_TEMPLATES, net.minecraft.nbt.Tag.TAG_COMPOUND).size());

        CompoundTag decoded = table.decode(encoded, REGISTRIES);
        SturdyStorage reloaded = new SturdyStorage(400);
        reloaded.load(decoded, REGISTRIES);
        assertEquals(10, reloaded.usedUnits());
    }
}
