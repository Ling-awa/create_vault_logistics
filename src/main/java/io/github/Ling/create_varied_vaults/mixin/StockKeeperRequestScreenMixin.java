package io.github.Ling.create_varied_vaults.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.stockTicker.StockKeeperRequestScreen;

import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseRef;

import java.util.List;

/** 防止不可出库的仓库物品进入/保留在 StockKeeper 订单里。 */
@Mixin(StockKeeperRequestScreen.class)
public abstract class StockKeeperRequestScreenMixin {

    @Shadow
    public List<BigItemStack> itemsToOrder;

    @Inject(method = "revalidateOrders", at = @At("HEAD"))
    private void createVariedVaults$removeUnsellable(CallbackInfo ci) {
        itemsToOrder.removeIf(entry -> WarehouseRef.isUnsellable(entry.stack));
    }
}
