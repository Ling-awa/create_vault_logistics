package io.github.Ling.create_vault_logistics.vault.network;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 客户端 Ctrl+中键 → 服务端：给这个坐标的保险库拍一份创造快照，并把带引用物品发给玩家。
 *
 * <p>为什么需要这个包：vanilla 的 Ctrl+中键会把方块实体的**完整 NBT**直接塞进物品，而我们的方块实体
 * 只存 {@code VaultId}（内容在侧车文件里），照搬 vanilla 的结果是"物品拿着一个活的 uuid"——
 * 原件一拆，记录删除，物品放下就空了。所以 Ctrl+中键必须由服务端在**选取的瞬间**存快照（PLAN §4.11.2）。
 *
 * <p>普通中键不经过这里：它走 vanilla 的 {@code getCloneItemStack}，得到的就是一个干净的空保险库。
 */
public record VaultSnapshotRequestPayload(BlockPos pos) implements CustomPacketPayload {

    public static final Type<VaultSnapshotRequestPayload> TYPE =
        new Type<>(CreateVaultLogistics.asResource("vault_snapshot_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, VaultSnapshotRequestPayload> STREAM_CODEC =
        StreamCodec.composite(
            BlockPos.STREAM_CODEC,
            VaultSnapshotRequestPayload::pos,
            VaultSnapshotRequestPayload::new
        );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
