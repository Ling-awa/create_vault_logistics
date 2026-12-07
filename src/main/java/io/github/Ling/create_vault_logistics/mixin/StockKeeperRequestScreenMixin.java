package io.github.Ling.create_vault_logistics.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.stockTicker.StockKeeperRequestScreen;

import io.github.Ling.create_vault_logistics.vault.inbound.WarehouseRef;

import java.util.List;

/** 防止不可出库的仓库物品进入/保留在 StockKeeper 订单里。 */
@Mixin(StockKeeperRequestScreen.class)
public abstract class StockKeeperRequestScreenMixin {

    @Shadow
    public List<BigItemStack> itemsToOrder;

    @Inject(method = "revalidateOrders", at = @At("HEAD"))
    private void createVaultLogistics$removeUnsellable(CallbackInfo ci) {
        itemsToOrder.removeIf(entry -> WarehouseRef.isUnsellable(entry.stack));
    }
}
