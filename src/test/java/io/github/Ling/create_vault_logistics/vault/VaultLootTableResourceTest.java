package io.github.Ling.create_vault_logistics.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.github.Ling.create_vault_logistics.vault.data.VaultTier;

import org.junit.jupiter.api.Test;

/**
 * Guards the vault block-item drops.
 *
 * <p>The vault item itself is controlled by the block loot table; contents remain
 * code-driven because they live in the side-car record. The air variants must keep
 * their CCB condition, otherwise packs without CCB get loot tables that reference
 * unregistered items.
 */
class VaultLootTableResourceTest {

    @Test
    void everyVaultDropsItselfThroughItsLootTable() throws Exception {
        int checked = 0;
        for (VaultTier tier : VaultTier.values()) {
            for (VaultFunction function : VaultFunction.values()) {
                for (VaultOrientation orientation : VaultOrientation.values()) {
                    if (tier == VaultTier.IRON && function == VaultFunction.ITEM
                        && orientation == VaultOrientation.HORIZONTAL) {
                        continue; // create:item_vault, not our block
                    }
                    String id = tier.id() + "_" + function.id() + "_vault" + orientation.suffix();
                    String itemId = "create_vault_logistics:" + id;
                    String path = "/data/create_vault_logistics/loot_table/blocks/" + id + ".json";
                    try (InputStream stream = VaultLootTableResourceTest.class.getResourceAsStream(path)) {
                        assertNotNull(stream, "vault loot table is missing: " + path);
                        JsonObject root = JsonParser.parseReader(
                            new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();

                        boolean dropsItself = false;
                        for (JsonElement pool : root.getAsJsonArray("pools")) {
                            for (JsonElement entry : pool.getAsJsonObject()
                                .getAsJsonArray("entries")) {
                                JsonObject object = entry.getAsJsonObject();
                                if ("minecraft:item".equals(object.get("type").getAsString())
                                    && itemId.equals(object.get("name").getAsString())) {
                                    dropsItself = true;
                                }
                            }
                        }
                        assertTrue(dropsItself, path + " must drop " + itemId);

                        if (function == VaultFunction.AIR) {
                            JsonArray conditions = root.getAsJsonArray("neoforge:conditions");
                            assertNotNull(conditions, path + " must be gated on CCB");
                            boolean gatedOnCcb = false;
                            for (JsonElement condition : conditions) {
                                JsonObject object = condition.getAsJsonObject();
                                if ("neoforge:mod_loaded".equals(object.get("type").getAsString())
                                    && "createcraftedbeginning".equals(object.get("modid").getAsString())) {
                                    gatedOnCcb = true;
                                }
                            }
                            assertTrue(gatedOnCcb, path + " must require createcraftedbeginning");
                        }
                    }
                    checked++;
                }
            }
        }
        assertEquals(47, checked, "every matrix variant except create:item_vault has one loot table");
    }
}
