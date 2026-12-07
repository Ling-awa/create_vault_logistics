package io.github.Ling.create_vault_logistics.vault.data;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

/**
 * 每维度一个 {@link VaultDataStore}，记录落在 {@code <world>/data/create_vault_logistics/<dimension>/}
 * （PLAN §4.9.3）。之所以按维度分开：记录天然属于某个维度，跨维度没有任何合法路径。
 *
 * <p>本类同时是 {@link VaultDataStore.OwnerProbe} 的世界侧实现：判断"原件还在不在"
 * 靠的是"那个坐标的区块是否加载 + 那里是否还立着同一个 uuid 的方块"（PLAN §4.11.1）。
 */
public final class VaultDataStores {

    private static final String DATA_DIR = "create_vault_logistics";
    private static final String CREATIVE_DIR = "creative_snapshots";
    private static final Map<ResourceKey<Level>, VaultDataStore> STORES = new HashMap<>();
    private static final Map<ResourceKey<Level>, VaultDataStore> CREATIVE_STORES = new HashMap<>();

    /** 快照不属于任何方块，所以探针永远回答"没人持有"。 */
    private static final VaultDataStore.OwnerProbe NEVER_OWNED = new VaultDataStore.OwnerProbe() {
        @Override
        public boolean isLoaded(VaultOwner owner) {
            return false;
        }

        @Override
        public boolean holds(UUID uuid, VaultOwner owner) {
            return false;
        }
    };

    private VaultDataStores() {
    }

    public static VaultDataStore of(Level level) {
        Objects.requireNonNull(level, "level");
        if (level.isClientSide) {
            throw new IllegalStateException("Vault data store is server-only");
        }
        return STORES.computeIfAbsent(level.dimension(), key -> new VaultDataStore(
            new FileVaultRecordIo(rootFor(level)),
            new LevelOwnerProbe(level)
        ));
    }

    /**
     * 创造中键用的快照仓（PLAN §4.11.2）。跟正常记录分开目录：
     * 快照没有主人、不参与归属判定、<b>永远不会被自动删除</b>（清理留给 {@code /vaultlogistics gc}）。
     */
    public static VaultDataStore creative(Level level) {
        Objects.requireNonNull(level, "level");
        if (level.isClientSide) {
            throw new IllegalStateException("Vault data store is server-only");
        }
        return CREATIVE_STORES.computeIfAbsent(level.dimension(), key -> new VaultDataStore(
            new FileVaultRecordIo(rootFor(level).resolve(CREATIVE_DIR)),
            NEVER_OWNED
        ));
    }

    /** 把所有脏记录落盘（普通记录 + 创造快照）；返回本次真正写出去的条数。 */
    public static int flushAll() {
        // 模板表必须先于引用它的记录落盘，否则崩溃/重载后记录会指向不存在的模板。
        int templates = VaultTemplateStores.flushAll();
        int written = 0;
        for (VaultDataStore store : STORES.values()) {
            written += store.flush();
        }
        for (VaultDataStore store : CREATIVE_STORES.values()) {
            written += store.flush();
        }
        return templates + written;
    }

    /** 服务器停止时清掉内存引用（磁盘上是持久数据，不需要也不应该在这里删）。 */
    public static void onServerStopped() {
        STORES.clear();
        CREATIVE_STORES.clear();
        VaultTemplateStores.onServerStopped();
    }

    private static Path rootFor(Level level) {
        MinecraftServer server = level.getServer();
        String dimensionPath = level.dimension().location().toString().replace(':', '_').replace('/', '_');
        // vanilla 的 data/ 不是一个 LevelResource，只能从世界根目录拼。
        return server.getWorldPath(LevelResource.ROOT)
            .resolve("data")
            .resolve(DATA_DIR)
            .resolve(dimensionPath);
    }

    private record LevelOwnerProbe(Level level) implements VaultDataStore.OwnerProbe {

        @Override
        public boolean isLoaded(VaultOwner owner) {
            if (!owner.dimension().equals(level.dimension().location())) {
                return false;
            }
            return level.isLoaded(new BlockPos(owner.x(), owner.y(), owner.z()));
        }

        @Override
        public boolean holds(UUID uuid, VaultOwner owner) {
            if (!isLoaded(owner)) {
                return false;
            }
            return level.getBlockEntity(new BlockPos(owner.x(), owner.y(), owner.z())) instanceof VaultBlockEntity vault
                && uuid.equals(vault.getVaultId());
        }
    }
}
