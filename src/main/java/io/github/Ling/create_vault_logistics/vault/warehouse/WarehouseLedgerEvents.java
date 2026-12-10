package io.github.Ling.create_vault_logistics.vault.warehouse;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.inbound.CheckpointLogManager;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** 仓库账本的运行时事件入口。 */
@EventBusSubscriber(modid = CreateVaultLogistics.MODID)
public final class WarehouseLedgerEvents {

    private WarehouseLedgerEvents() {
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        WarehouseLedger.tick(event.getServer());
    }

    @SubscribeEvent
    static void onServerStopped(ServerStoppedEvent event) {
        WarehouseLedger.clearCursors();
        ChainPackageIndex.clearAll();
        CheckpointLogManager.stopAll();
    }

    /**
     * 保险库内容变化：对应站点标脏，下一次审计会重新读取真实库存。
     *
     * <p>这里只处理我们自己的保险库。箱子/桶没有统一的变化事件，靠低频轮流审计兜底。
     */
    public static void onVaultChanged(VaultBlockEntity vault) {
        if (!(vault.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockEntity controller = vault.getControllerBE();
        BlockPos changed = controller == null ? vault.getBlockPos() : controller.getBlockPos();
        WarehouseLedger.markDirtyForVault(level, changed);
    }
}
