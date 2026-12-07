package io.github.Ling.create_vault_logistics.vault;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.data.VaultDataStore;
import io.github.Ling.create_vault_logistics.vault.data.VaultDataStores;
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
 *   <li>坐标上重新出现了任意保险库方块（装置把同 uuid 的方块放回来了）→ 内容已经被它认领，跳过；</li>
 *   <li>坐标上是空气/别的方块（爆炸、命令、真正被摧毁）→ 像普通容器一样把内容掉出来，再删记录。</li>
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
            // 装置把方块放回来了：内容已经由新方块认领，不能再掉一份。
            if (pending.level.getBlockEntity(pending.pos) instanceof VaultBlockEntity) {
                continue;
            }
            VaultDataStore store = VaultDataStores.of(pending.level);
            VaultRecord record = store.get(pending.uuid).orElse(null);
            if (record == null) {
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
