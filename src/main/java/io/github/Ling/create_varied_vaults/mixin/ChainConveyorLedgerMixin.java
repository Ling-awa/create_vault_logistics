package io.github.Ling.create_varied_vaults.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.simibubi.create.content.kinetics.chainConveyor.ChainConveyorBlockEntity;

import io.github.Ling.create_varied_vaults.vault.warehouse.ChainPackageIndex;

/**
 * 只维护“当前已加载的锁链传送带”索引，不碰 Create 自己的包裹逻辑。
 *
 * <p>初始化/区块加载后注册，销毁/卸载时注销；读取包裹仍在 {@link ChainPackageIndex} 里按需完成。
 */
@Mixin(ChainConveyorBlockEntity.class)
public abstract class ChainConveyorLedgerMixin {

    @Inject(method = "tick", at = @At("HEAD"))
    private void createVariedVaults$registerConveyor(CallbackInfo ci) {
        ChainPackageIndex.register((ChainConveyorBlockEntity) (Object) this);
    }

    @Inject(method = "invalidate", at = @At("HEAD"))
    private void createVariedVaults$unregisterConveyor(CallbackInfo ci) {
        ChainPackageIndex.unregister((ChainConveyorBlockEntity) (Object) this);
    }
}
