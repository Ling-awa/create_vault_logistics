package io.github.Ling.create_varied_vaults.vault.inbound;

import com.simibubi.create.content.logistics.stockTicker.StockTickerInteractionHandler;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;

import io.github.Ling.create_varied_vaults.CreateVariedVaults;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** 右键作为管理员的烈焰人燃烧室时，打开旁边检查站的仓储管理员 UI。 */
@EventBusSubscriber(modid = CreateVariedVaults.MODID)
public final class CheckpointKeeperInteractionHandler {

    private CheckpointKeeperInteractionHandler() {
    }

    @SubscribeEvent
    static void rightClickBlaze(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (!(level.getBlockEntity(pos) instanceof BlazeBurnerBlockEntity)) {
            return;
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockEntity neighbor = level.getBlockEntity(pos.relative(direction));
            if (neighbor instanceof InboundCheckpointBlockEntity checkpoint) {
                if (!level.isClientSide) {
                    checkpoint.refreshCategories();
                    checkpoint.sync();
                    StockTickerInteractionHandler.interactWithLogisticsManagerAt(
                        event.getEntity(), level, checkpoint.getBlockPos());
                }
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
                return;
            }
        }
    }
}
