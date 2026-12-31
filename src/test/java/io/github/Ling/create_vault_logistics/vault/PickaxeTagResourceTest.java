package io.github.Ling.create_vault_logistics.vault;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.github.Ling.create_vault_logistics.vault.data.VaultTier;

import org.junit.jupiter.api.Test;

/**
 * Guards the optional CCB block tags.
 *
 * <p>The air vault blocks only exist when Create: Crafted Beginning is loaded. If their
 * {@code minecraft:mineable/pickaxe} entries are required, the entire vanilla pickaxe tag
 * fails to load in packs without CCB and every pickaxe loses mining ability.
 */
class PickaxeTagResourceTest {

    private static final String TAG = "/data/minecraft/tags/block/mineable/pickaxe.json";

    @Test
    void airVaultEntriesAreOptionalInThePickaxeTag() throws Exception {
        Map<String, Boolean> entries = new HashMap<>();
        try (InputStream stream = PickaxeTagResourceTest.class.getResourceAsStream(TAG)) {
            assertNotNull(stream, "pickaxe tag resource is missing: " + TAG);
            JsonObject root = JsonParser.parseReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            for (JsonElement value : root.getAsJsonArray("values")) {
                if (value.isJsonPrimitive()) {
                    entries.put(value.getAsString(), true);
                } else {
                    JsonObject entry = value.getAsJsonObject();
                    String id = entry.get("id").getAsString();
                    boolean required = !entry.has("required") || entry.get("required").getAsBoolean();
                    entries.put(id, required);
                }
            }
        }

        for (VaultTier tier : VaultTier.values()) {
            for (VaultOrientation orientation : VaultOrientation.values()) {
                String id = "create_vault_logistics:" + tier.id() + "_air_vault" + orientation.suffix();
                assertTrue(entries.containsKey(id), id + " is missing from the pickaxe tag");
                assertFalse(entries.get(id), id + " must be optional because its block is CCB-only");
            }
        }
    }
}
