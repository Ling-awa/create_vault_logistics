package io.github.Ling.create_vault_logistics.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.simibubi.create.content.logistics.stockTicker.StockTickerBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;

import io.github.Ling.create_vault_logistics.vault.inbound.InboundCheckpointBlock;
import io.github.Ling.create_vault_logistics.vault.inbound.InboundCheckpointBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/** 让烈焰人燃烧室把相邻检查站识别为 Stock Ticker 工作台。 */
@Mixin(BlazeBurnerBlockEntity.class)
public class BlazeBurnerStockKeeperMixin {

    @Inject(method = "getStockTicker", at = @At("HEAD"), cancellable = true)
    private static void createVaultLogistics$findCheckpoint(LevelAccessor level, BlockPos pos,
                                                           CallbackInfoReturnable<StockTickerBlockEntity> cir) {
        if (!(level instanceof Level actualLevel)) {
            return;
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos candidate = pos.relative(direction);
            if (!(actualLevel.getBlockState(candidate).getBlock() instanceof InboundCheckpointBlock)) {
                continue;
            }
            if (actualLevel.getBlockEntity(candidate) instanceof InboundCheckpointBlockEntity checkpoint) {
                cir.setReturnValue(checkpoint);
                return;
            }
        }
    }
}
