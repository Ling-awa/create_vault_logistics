package io.github.Ling.create_vault_logistics.vault.client;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.network.VaultSnapshotRequestPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 创造模式里区分两种中键（用户 2026-12-04 定）：
 * <ul>
 *   <li><b>普通中键</b>：不拦，走 vanilla → 得到一个**干净的空保险库**；</li>
 *   <li><b>Ctrl+中键</b>：拦下来，请服务端**当场存快照**并把带引用的物品发过来。</li>
 * </ul>
 *
 * <p>为什么 Ctrl 这条路要自己接管：vanilla 的 Ctrl+中键是 {@code addCustomNbtData(be.saveWithFullMetadata())}，
 * 而我们的方块实体只序列化 {@code VaultId}——那是一个"活引用"，原件一拆就指向不存在的记录。
 * 只有让服务端在选取瞬间把内容存成快照，物品才能在原件被拆之后仍然完整（PLAN §4.11.2）。
 */
@EventBusSubscriber(modid = CreateVaultLogistics.MODID, value = Dist.CLIENT)
public final class VaultPickBlockClient {

    private VaultPickBlockClient() {
    }

    @SubscribeEvent
    static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isPickBlock()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }
        if (!minecraft.player.isCreative() || !Screen.hasControlDown()) {
            return;
        }
        if (!(minecraft.hitResult instanceof BlockHitResult hit)) {
            return;
        }
        if (!(minecraft.level.getBlockEntity(hit.getBlockPos()) instanceof VaultBlockEntity)) {
            return;
        }

        event.setCanceled(true);
        PacketDistributor.sendToServer(new VaultSnapshotRequestPayload(hit.getBlockPos()));
    }
}
