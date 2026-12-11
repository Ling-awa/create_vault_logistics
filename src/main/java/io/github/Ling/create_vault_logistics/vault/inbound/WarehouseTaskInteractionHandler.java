package io.github.Ling.create_vault_logistics.vault.inbound;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import com.simibubi.create.content.contraptions.actors.seat.SeatEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * 潜行右键仓储管理员（烈焰人燃烧室、CCB 旋风人冷冻室或坐骑）打开整理任务界面；
 * 检查站方块的整理阈值仍由方块自己处理。
 *
 * <p>CCB 的冷冻室不是 {@link BlazeBurnerBlockEntity} 的子类（它是独立的 SmartBlockEntity），
 * 所以只能按方块 id 做软兼容，避免对可选模组产生硬依赖。
 */
@EventBusSubscriber(modid = CreateVaultLogistics.MODID)
public final class WarehouseTaskInteractionHandler {

    private static final String CCB_NAMESPACE = "createcraftedbeginning";

    private WarehouseTaskInteractionHandler() {
    }

    @SubscribeEvent
    static void rightClickManager(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getEntity().isShiftKeyDown()) {
            return;
        }
        BlockEntity blockEntity = event.getLevel().getBlockEntity(event.getPos());
        if (!isWarehouseManager(blockEntity)) {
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

    private static boolean isWarehouseManager(BlockEntity blockEntity) {
        if (blockEntity instanceof BlazeBurnerBlockEntity) {
            return true;
        }
        if (blockEntity == null) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(blockEntity.getBlockState().getBlock());
        return CCB_NAMESPACE.equals(id.getNamespace())
            && ("breeze_cooler".equals(id.getPath())
                || "empty_breeze_cooler".equals(id.getPath()));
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
