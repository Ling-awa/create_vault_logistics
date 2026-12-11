package io.github.Ling.create_vault_logistics.mixin.compat;

import java.util.Map;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.simibubi.create.AllSoundEvents;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour.RequestType;
import com.simibubi.create.content.logistics.packagerLink.WiFiEffectPacket;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.content.logistics.stockTicker.StockTickerBlockEntity;
import com.simibubi.create.foundation.advancement.AllAdvancements;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.inbound.InboundCheckpointBlockEntity;
import io.github.Ling.create_vault_logistics.vault.inbound.WarehouseRef;

import net.minecraft.server.level.ServerPlayer;

/**
 * Deployer compatibility: return Stock Keeper orders addressed to one of our warehouse
 * checkpoints to {@link InboundCheckpointBlockEntity#broadcastPackageRequest}.
 *
 * <p>Without this hook Deployer's {@code StockKeeperRequestScreenMixin} replaces Create's
 * {@code PackageOrderRequestPacket} with its own {@code GenericOrderRequestPacket}, and the
 * server-side handler goes through {@code LogisticsGenericManager} /
 * {@code LogisticsManager.findPackagersForRequest}.  That path never calls the virtual
 * {@code StockTickerBlockEntity#broadcastPackageRequest}, so our per-address staging and
 * station-port dispatch would be skipped entirely.
 *
 * <p>The target is referenced by name on purpose: Deployer is optional at compile time, and
 * the companion mixin config is only enabled by {@link DeployerCompatMixinPlugin} when the
 * mod is present.
 */
@Mixin(targets = "net.liukrast.deployer.lib.logistics.stockTicker.GenericOrderRequestPacket", remap = false)
public abstract class DeployerGenericOrderMixin {

    @Shadow
    @Final
    private PackageOrderWithCrafts defaultOrder;

    @Shadow
    @Final
    private Map<?, ?> types;

    @Shadow
    @Final
    private String address;

    @Shadow
    @Final
    private boolean encodeRequester;

    @Inject(
        method = "applySettings(Lnet/minecraft/server/level/ServerPlayer;Lcom/simibubi/create/content/logistics/stockTicker/StockTickerBlockEntity;)V",
        at = @At("HEAD"),
        cancellable = true,
        require = 0,
        remap = false
    )
    private void createVaultLogistics$routeThroughCheckpoint(ServerPlayer player, StockTickerBlockEntity ticker,
                                                             CallbackInfo ci) {
        // Encoding a requester must keep Deployer's/Create's programming path; no packages are sent.
        if (encodeRequester || !(ticker instanceof InboundCheckpointBlockEntity checkpoint)) {
            return;
        }
        if (defaultOrder == null || defaultOrder.isEmpty()) {
            return;
        }
        boolean warehouseOrder = defaultOrder.stacks().stream()
            .anyMatch(entry -> WarehouseRef.address(entry.stack) != null);
        if (!warehouseOrder) {
            return;
        }
        if (types != null && !types.isEmpty()) {
            // Deployer also carries non-item order types. Splitting them safely is not possible
            // here, so leave the packet to Deployer instead of silently dropping those orders.
            CreateVaultLogistics.LOGGER.warn(
                "[deployer] checkpoint order carries {} non-item order type(s); using Deployer's path",
                types.size());
            return;
        }
        boolean handled = checkpoint.broadcastPackageRequest(RequestType.PLAYER, defaultOrder, null,
            address == null ? "" : address);
        if (handled && player != null) {
            // Deployer's applySettings would normally play these before broadcasting; cancel()
            // skips them, so reproduce the stock-keeper feedback here.
            AllSoundEvents.STOCK_TICKER_REQUEST.playOnServer(player.serverLevel(), ticker.getBlockPos());
            WiFiEffectPacket.send(player.serverLevel(), ticker.getBlockPos());
            AllAdvancements.STOCK_TICKER.awardTo(player);
        }
        ci.cancel();
    }
}
