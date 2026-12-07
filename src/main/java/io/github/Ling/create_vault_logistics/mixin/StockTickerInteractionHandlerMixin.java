package io.github.Ling.create_vault_logistics.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.simibubi.create.content.logistics.stockTicker.StockTickerInteractionHandler;

import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** 潜行右键管理员时让检查站自己打开整理设置，而不是原版仓储 UI。 */
@Mixin(StockTickerInteractionHandler.class)
public class StockTickerInteractionHandlerMixin {

    @Inject(method = "interactWithLogisticsManager", at = @At("HEAD"), cancellable = true)
    private static void createVaultLogistics$skipSneak(PlayerInteractEvent.EntityInteractSpecific event,
                                                      CallbackInfo ci) {
        if (event.getEntity() != null && event.getEntity().isShiftKeyDown()) {
            ci.cancel();
        }
    }
}
