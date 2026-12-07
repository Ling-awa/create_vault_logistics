package io.github.Ling.create_vault_logistics.vault.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import io.github.Ling.create_vault_logistics.vault.storage.StorageTestSupport;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ItemTemplateTableIoTest {

    private static final HolderLookup.Provider REGISTRIES = StorageTestSupport.registries();

    @Test
    void corruptCurrentFallsBackToBackup(@TempDir Path temp) throws Exception {
        UUID id = UUID.randomUUID();
        ItemTemplateTableIo io = new ItemTemplateTableIo(temp);
        ItemTemplateTable table = new ItemTemplateTable(id);
        table.intern(namedSword("first"));
        io.write(id, table.save(REGISTRIES), false);

        table.intern(namedSword("second"));
        io.write(id, table.save(REGISTRIES), true);

        Files.writeString(io.pathFor(id), "not a valid nbt file");
        ItemTemplateTableIo.ReadResult result = io.read(id).orElseThrow();
        assertTrue(result.fromBackup());
        ItemTemplateTable recovered = ItemTemplateTable.load(id, result.tag(), REGISTRIES);
        assertEquals(1, recovered.size(), "backup should be the previous generation");
    }

    @Test
    void normalReadPrefersCurrent(@TempDir Path temp) {
        UUID id = UUID.randomUUID();
        ItemTemplateTableIo io = new ItemTemplateTableIo(temp);
        ItemTemplateTable table = new ItemTemplateTable(id);
        table.intern(namedSword("current"));
        io.write(id, table.save(REGISTRIES), false);

        ItemTemplateTableIo.ReadResult result = io.read(id).orElseThrow();
        assertEquals(false, result.fromBackup());
        assertEquals(1, ItemTemplateTable.load(id, result.tag(), REGISTRIES).size());
    }

    private static ItemStack namedSword(String name) {
        ItemStack stack = new ItemStack(Items.DIAMOND_SWORD);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }
}
