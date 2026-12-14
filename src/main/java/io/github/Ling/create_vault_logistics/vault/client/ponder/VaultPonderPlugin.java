package io.github.Ling.create_vault_logistics.vault.client.ponder;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;

import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.minecraft.resources.ResourceLocation;

/** Registers the single Inbound Checkpoint Ponder scene. */
public final class VaultPonderPlugin implements PonderPlugin {

    @Override
    public String getModId() {
        return CreateVaultLogistics.MODID;
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.addStoryBoard(
            CreateVaultLogistics.asResource("inbound_checkpoint"),
            "inbound_checkpoint",
            VaultPonderScenes::inboundCheckpoint);
    }
}
