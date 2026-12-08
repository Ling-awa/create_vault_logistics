package io.github.Ling.create_vault_logistics.vault.client;

import io.github.Ling.create_vault_logistics.vault.network.InboundConfigNetwork;

import net.minecraft.client.Minecraft;

/** Client-only receiver for the periodic warehouse-task state snapshot. */
public final class WarehouseTaskClientHandler {

    private WarehouseTaskClientHandler() {
    }

    public static void handle(InboundConfigNetwork.WarehouseTaskListPayload payload) {
        if (Minecraft.getInstance().screen instanceof WarehouseTaskScreen screen) {
            screen.acceptTaskSnapshot(payload.pos(), payload.tasks());
        }
    }
}
