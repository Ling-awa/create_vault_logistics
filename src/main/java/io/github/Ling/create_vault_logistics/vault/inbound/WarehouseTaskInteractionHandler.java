package io.github.Ling.create_vault_logistics.vault.inbound;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import com.simibubi.create.content.contraptions.actors.seat.SeatEntity;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** 潜行右键仓储管理员（烈焰人或坐骑）打开整理任务界面；检查站方块的整理阈值仍由方块自己处理。 */
@EventBusSubscriber(modid = CreateVaultLogistics.MODID)
public final class WarehouseTaskInteractionHandler {

    private WarehouseTaskInteractionHandler() {
    }

    @SubscribeEvent
    static void rightClickBlaze(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getEntity().isShiftKeyDown()) {
            return;
        }
        if (!(event.getLevel().getBlockEntity(event.getPos()) instanceof BlazeBurnerBlockEntity)) {
            return;
        }
        InboundCheckpointBlockEntity checkpoint = findAdjacent(event.getLevel(), event.getPos());
        if (checkpoint == null) {
            return;
        }
        if (!event.getLevel().isClientSide) {
            InboundMenus.openTasks(event.getEntity(), checkpoint);
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    @SubscribeEvent
    static void rightClickEntitySpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (!handle(event.getLevel(), event.getEntity(), event.getTarget())) {
            return;
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    private static boolean handle(Level level, Player player, Entity target) {
        if (target == null || !player.isShiftKeyDown()) {
            return false;
        }
        if (!(target instanceof SeatEntity) && target.getVehicle() == null) {
            return false;
        }
        InboundCheckpointBlockEntity checkpoint = findNear(level, target.blockPosition(), 2);
        if (checkpoint == null) {
            return false;
        }
        if (!level.isClientSide) {
            InboundMenus.openTasks(player, checkpoint);
        }
        return true;
    }

    private static InboundCheckpointBlockEntity findAdjacent(Level level, BlockPos pos) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (level.getBlockEntity(pos.relative(direction)) instanceof InboundCheckpointBlockEntity checkpoint) {
                return checkpoint;
            }
        }
        return null;
    }

    private static InboundCheckpointBlockEntity findNear(Level level, BlockPos center, int radius) {
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -2, -radius),
            center.offset(radius, 2, radius))) {
            if (level.getBlockEntity(pos) instanceof InboundCheckpointBlockEntity checkpoint) {
                return checkpoint;
            }
        }
        return null;
    }
}
