package io.github.Ling.create_vault_logistics.vault.data;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

/**
 * 每个 controller 一张 {@link ItemTemplateTable}，按维度分目录：
 *
 * <pre>
 * &lt;world&gt;/data/create_vault_logistics/&lt;dimension&gt;/templates/&lt;controller-uuid&gt;.dat
 *                                                                  .dat.bak
 * </pre>
 *
 * <p>表只在有 dirty 时写盘；写文件前会把旧文件复制成 .bak。当前文件损坏时从 .bak 读，
 * 并把恢复出来的表重新写回当前文件（不再用损坏文件覆盖 .bak）。
 */
public final class VaultTemplateStores {

    private static final String DATA_DIR = "create_vault_logistics";
    private static final String TEMPLATE_DIR = "templates";
    private static final Map<ResourceKey<Level>, Store> STORES = new HashMap<>();

    private VaultTemplateStores() {
    }

    public static Store of(Level level) {
        Objects.requireNonNull(level, "level");
        if (level.isClientSide) {
            throw new IllegalStateException("Item template stores are server-only");
        }
        return STORES.computeIfAbsent(level.dimension(), key -> new Store(level, rootFor(level)));
    }

    /** 记录 flush 前调用，保证记录引用的模板先落盘。 */
    public static int flushAll() {
        int written = 0;
        for (Store store : STORES.values()) {
            written += store.flush();
        }
        return written;
    }

    public static void onServerStopped() {
        STORES.clear();
    }

    private static Path rootFor(Level level) {
        MinecraftServer server = level.getServer();
        // controller UUID is globally unique; keep tables global so a vault moved across
        // dimensions can still resolve its table.
        return server.getWorldPath(LevelResource.ROOT)
            .resolve("data")
            .resolve(DATA_DIR)
            .resolve(TEMPLATE_DIR);
    }

    public static final class Store {

        private final Level level;
        private final ItemTemplateTableIo io;
        private final Map<UUID, ItemTemplateTable> tables = new HashMap<>();
        private final Set<UUID> recoveredFromBackup = new HashSet<>();

        private Store(Level level, Path root) {
            this.level = level;
            this.io = new ItemTemplateTableIo(root);
        }

        public ItemTemplateTable getOrCreate(UUID tableId) {
            ItemTemplateTable table = tables.get(tableId);
            if (table != null) {
                return table;
            }
            var read = io.read(tableId);
            if (read.isPresent()) {
                table = ItemTemplateTable.load(tableId, read.get().tag(), level.registryAccess());
                if (read.get().fromBackup()) {
                    recoveredFromBackup.add(tableId);
                    // 下一轮 flush 把恢复出的内容写回当前文件。
                    table.markDirty();
                }
            } else {
                table = new ItemTemplateTable(tableId);
            }
            tables.put(tableId, table);
            return table;
        }

        public ItemTemplateTable get(UUID tableId) {
            ItemTemplateTable table = tables.get(tableId);
            if (table != null) {
                return table;
            }
            var read = io.read(tableId);
            if (read.isEmpty()) {
                return null;
            }
            table = ItemTemplateTable.load(tableId, read.get().tag(), level.registryAccess());
            if (read.get().fromBackup()) {
                recoveredFromBackup.add(tableId);
                table.markDirty();
            }
            tables.put(tableId, table);
            return table;
        }

        /** 把记录里的 Template 引用展开成 Item；表缺失时原样返回，由上层保留引用。 */
        public CompoundTag decode(CompoundTag payload) {
            if (!payload.contains(ItemTemplateTable.TAG_TABLE, net.minecraft.nbt.Tag.TAG_INT_ARRAY)) {
                return payload;
            }
            UUID tableId = payload.getUUID(ItemTemplateTable.TAG_TABLE);
            ItemTemplateTable table = get(tableId);
            if (table == null) {
                CreateVaultLogistics.LOGGER.warn(
                    "[vv] item template table {} is missing; vault record keeps unresolved template refs", tableId);
                return payload;
            }
            return table.decode(payload, level.registryAccess());
        }

        public int flush() {
            int written = 0;
            for (Map.Entry<UUID, ItemTemplateTable> entry : tables.entrySet()) {
                ItemTemplateTable table = entry.getValue();
                if (!table.isDirty()) {
                    continue;
                }
                boolean backupCurrent = !recoveredFromBackup.remove(entry.getKey());
                io.write(entry.getKey(), table.save(level.registryAccess()), backupCurrent);
                table.clearDirty();
                written++;
            }
            return written;
        }

        /** 仅自检/测试用：表文件的根目录。 */
        public Path root() {
            return io.pathFor(new UUID(0L, 0L)).getParent();
        }
    }
}
