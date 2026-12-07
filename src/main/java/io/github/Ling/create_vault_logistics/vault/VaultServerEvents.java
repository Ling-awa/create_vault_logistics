package io.github.Ling.create_vault_logistics.vault;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.data.VaultDataStores;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 侧车落盘节奏（PLAN §4.9.5）：每 100 tick 一次增量 flush，关服前再阻塞 flush 一次。
 *
 * <p>崩溃窗口因此最多 5 秒——与原版区块保存同级，写进文档而不是假装没有。
 * 等 P1 收尾把同步写换成后台线程后，这里只负责"把脏记录交给写线程"。
 */
@EventBusSubscriber(modid = CreateVaultLogistics.MODID)
public final class VaultServerEvents {

    private static final int FLUSH_INTERVAL_TICKS = 100;

    private VaultServerEvents() {
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        // 非玩家破坏：先让"坐标上是否又出现保险库"判定完，再决定掉内容还是跳过（§10.15）。
        VaultDrops.process();
        if (event.getServer().getTickCount() % FLUSH_INTERVAL_TICKS == 0) {
            VaultDataStores.flushAll();
        }
    }

    @SubscribeEvent
    static void onServerStopping(ServerStoppingEvent event) {
        VaultDrops.process();
        VaultDataStores.flushAll();
    }

    @SubscribeEvent
    static void onServerStopped(ServerStoppedEvent event) {
        VaultDataStores.onServerStopped();
        io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork.clearAll();
    }
}
