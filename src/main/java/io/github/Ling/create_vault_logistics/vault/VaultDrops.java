package io.github.Ling.create_vault_logistics.vault;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.data.VaultDataStore;
import io.github.Ling.create_vault_logistics.vault.data.VaultDataStores;
import io.github.Ling.create_vault_logistics.vault.data.VaultOwner;
import io.github.Ling.create_vault_logistics.vault.data.VaultRecord;
import io.github.Ling.create_vault_logistics.vault.storage.VaultStorage;
import io.github.Ling.create_vault_logistics.vault.storage.VaultStorages;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * 非玩家破坏的延迟结算（§10.15）。
 *
 * <p>Create 的装置放置会先 {@code destroyBlock(targetPos)} 再放下方块；如果目标位置还立着一个旧保险库，
 * 立即掉内容会误伤"被装置搬走的那个"。所以非玩家破坏先记一笔，**同一 tick 末**再判断：
 *
 * <ul>
 *   <li>坐标上重新出现了同一 UUID 的保险库方块（装置把原方块放回来了）→ 内容已经被它认领，跳过；</li>
 *   <li>坐标上是空气、别的方块，或换成了另一座保险库 → 旧内容不再被认领，像普通容器一样掉出来并删记录；</li>
 *   <li>记录已被搬到别的坐标/维度 → 不再处理，避免误删已被接管的内容。</li>
 * </ul>
 *
 * <p>玩家自己破坏不走这里，立即结算（§10.14）。
 */
public final class VaultDrops {

    private record Pending(ServerLevel level, BlockPos pos, UUID uuid, VaultVariant variant) {
    }

    private static final List<Pending> PENDING = new ArrayList<>();

    private VaultDrops() {
    }

    public static void defer(ServerLevel level, BlockPos pos, UUID uuid, VaultVariant variant) {
        if (uuid != null) {
            PENDING.add(new Pending(level, pos, uuid, variant));
        }
    }

    public static void process() {
        if (PENDING.isEmpty()) {
            return;
        }
        List<Pending> snapshot = new ArrayList<>(PENDING);
        PENDING.clear();
        for (Pending pending : snapshot) {
            // 只有同一 UUID 的保险库回到原位才算是认领；换了另一座保险库时旧内容仍应掉落。
            if (pending.level.getBlockEntity(pending.pos) instanceof VaultBlockEntity vault
                && pending.uuid.equals(vault.getVaultId())) {
                continue;
            }
            VaultDataStore store = VaultDataStores.of(pending.level);
            VaultRecord record = store.get(pending.uuid).orElse(null);
            if (record == null) {
                continue;
            }
            VaultOwner owner = record.owner();
            if (!owner.dimension().equals(pending.level.dimension().location())
                || owner.x() != pending.pos.getX()
                || owner.y() != pending.pos.getY()
                || owner.z() != pending.pos.getZ()) {
                // 记录已被搬走/接管；旧坐标的拆除不能删掉别处仍在使用的记录。
                continue;
            }
            VaultStorage storage = VaultStorages.create(pending.variant);
            storage.load(io.github.Ling.create_vault_logistics.vault.data.VaultTemplateStores.of(pending.level)
                .decode(record.payload()), pending.level.registryAccess());
            storage.dropContents(pending.level, pending.pos);
            store.delete(pending.uuid);
        }
    }
}
