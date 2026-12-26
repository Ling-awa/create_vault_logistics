package io.github.Ling.create_vault_logistics.vault.compat.ccb;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GasCompatLoaderVersionTest {

    @Test
    void requiresCcb021ForPipeCompatibleGasApi() {
        assertTrue(GasCompatLoader.isAtLeastVersion("0.2.1", 0, 2, 1));
        assertTrue(GasCompatLoader.isAtLeastVersion("0.2.1-beta", 0, 2, 1));
        assertTrue(GasCompatLoader.isAtLeastVersion("0.3.0", 0, 2, 1));
        assertFalse(GasCompatLoader.isAtLeastVersion("0.2", 0, 2, 1));
        assertFalse(GasCompatLoader.isAtLeastVersion("0.2.0", 0, 2, 1));
        assertFalse(GasCompatLoader.isAtLeastVersion("0.1.1", 0, 2, 1));
    }
}
