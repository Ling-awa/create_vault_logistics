package io.github.Ling.create_varied_vaults.vault.client;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;

import io.github.Ling.create_varied_vaults.CreateVariedVaults;
import io.github.Ling.create_varied_vaults.vault.inbound.InboundCheckpointBlock;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** 客户端让检查站旁的烈焰人燃烧室显示仓储管理员帽子。 */
@EventBusSubscriber(modid = CreateVariedVaults.MODID, value = Dist.CLIENT)
public final class CheckpointKeeperClient {

    private CheckpointKeeperClient() {
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.level.getGameTime() % 10 != 0) {
            return;
        }
        BlockPos center = mc.player.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-16, -8, -16), center.offset(16, 8, 16))) {
            if (!(mc.level.getBlockEntity(pos) instanceof BlazeBurnerBlockEntity blaze)) {
                continue;
            }
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                if (mc.level.getBlockState(pos.relative(direction)).getBlock() instanceof InboundCheckpointBlock) {
                    blaze.stockKeeper = true;
                    break;
                }
            }
        }
    }
}
