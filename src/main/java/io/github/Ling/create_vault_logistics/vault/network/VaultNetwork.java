package io.github.Ling.create_vault_logistics.vault.network;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 快照请求的注册与服务端处理。 */
@EventBusSubscriber(modid = CreateVaultLogistics.MODID)
public final class VaultNetwork {

    private static final double MAX_DISTANCE_SQR = 8.0 * 8.0;

    private VaultNetwork() {
    }

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(
            VaultSnapshotRequestPayload.TYPE,
            VaultSnapshotRequestPayload.STREAM_CODEC,
            VaultNetwork::handleSnapshotRequest
        );
    }

    private static void handleSnapshotRequest(VaultSnapshotRequestPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !player.isCreative()) {
                return;
            }
            ServerLevel level = player.serverLevel();
            BlockPos pos = payload.pos();
            if (!level.isLoaded(pos)) {
                return;
            }
            if (player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) > MAX_DISTANCE_SQR) {
                return;
            }
            if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity vault)) {
                return;
            }

            ItemStack stack = new ItemStack(vault.getBlockState().getBlock());
            vault.writePickBlockData(stack);
            if (!stack.isEmpty()) {
                player.getInventory().add(stack);
                player.containerMenu.broadcastChanges();
            }
        });
    }
}
