package io.github.Ling.create_varied_vaults.vault.inbound;

import com.simibubi.create.content.contraptions.actors.seat.SeatEntity;

import io.github.Ling.create_varied_vaults.CreateVariedVaults;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** 右键坐在座位上的管理员实体时，打开它旁边的仓库管理员。 */
@EventBusSubscriber(modid = CreateVariedVaults.MODID)
public final class WarehouseManagerInteractionHandler {

    private WarehouseManagerInteractionHandler() {
    }

    @SubscribeEvent
    static void interact(PlayerInteractEvent.EntityInteractSpecific event) {
        Player player = event.getEntity();
        Entity target = event.getTarget();
        if (player == null || target == null || player.isSpectator()) {
            return;
        }
        Level level = event.getLevel();
        BlockPos managerPos = managerPosition(target);
        if (managerPos == null) {
            return;
        }
        if (level.isClientSide) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }
        if (level.getBlockEntity(managerPos) instanceof WarehouseManagerBlockEntity manager
            && manager.isKeeperPresent()) {
            InboundMenus.openManager(player, manager);
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    private static BlockPos managerPosition(Entity entity) {
        if (!(entity.getRootVehicle() instanceof SeatEntity)
            || !(entity instanceof LivingEntity)
            || entity instanceof Player) {
            return null;
        }
        BlockPos pos = entity.blockPosition();
        BlockPos found = null;
        int count = 0;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            for (int y = 0; y <= 1; y++) {
                BlockPos candidate = pos.relative(direction).above(y);
                if (entity.level().getBlockState(candidate).getBlock() instanceof WarehouseManagerBlock) {
                    found = candidate;
                    count++;
                }
            }
        }
        return count == 1 ? found : null;
    }
}
