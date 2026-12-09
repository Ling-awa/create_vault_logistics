package io.github.Ling.create_vault_logistics.vault.data;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

/**
 * 每个方块一个文件，gzip 压缩的 NBT，路径 {@code <root>/<uuid 前两位>/<uuid>.dat}。
 *
 * <p>三条硬规则（PLAN §4.9.5）：
 * <ol>
 *   <li><b>写不覆盖</b>：先写 {@code .tmp}，再原子替换——写到一半断电，旧文件仍然完整；</li>
 *   <li><b>坏档隔离</b>：解析失败就改名成 {@code .dat.broken-<时间戳>} 保留，绝不覆盖或删除；</li>
 *   <li><b>空记录不落盘</b>：{@link VaultDataStore#flush()} 在内容为空时调用 {@link #delete(UUID)}。</li>
 * </ol>
 */
public final class FileVaultRecordIo implements VaultRecordIo {

    private static final String SUFFIX = ".dat";
    private static final String TEMP_SUFFIX = ".dat.tmp";
    private static final String BROKEN_MARKER = ".dat.broken-";

    private final Path root;

    public FileVaultRecordIo(Path root) {
        this.root = root;
        cleanupEmptyDirectories();
    }

    public Path root() {
        return root;
    }

    /** 记录文件的绝对路径（也给 {@code /vaultlogistics stats} 用）。 */
    public Path pathFor(UUID uuid) {
        String name = uuid.toString();
        return root.resolve(name.substring(0, 2)).resolve(name + SUFFIX);
    }

    @Override
    public Optional<VaultRecord> read(UUID uuid) {
        Path path = pathFor(uuid);
        if (!Files.isRegularFile(path)) {
            return Optional.empty();
        }
        try {
            CompoundTag tag = NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap());
            Optional<VaultRecord> record = VaultRecord.fromTag(tag);
            if (record.isEmpty()) {
                quarantine(path);
            }
            return record;
        } catch (IOException | RuntimeException broken) {
            quarantine(path);
            return Optional.empty();
        }
    }

    @Override
    public void write(VaultRecord record) {
        Path path = pathFor(record.uuid());
        Path temp = path.resolveSibling(record.uuid() + TEMP_SUFFIX);
        try {
            Files.createDirectories(path.getParent());
            NbtIo.writeCompressed(record.toTag(), temp);
            moveAtomically(temp, path);
        } catch (IOException failure) {
            throw new UncheckedIOException("Failed to write vault record " + record.uuid(), failure);
        }
    }

    @Override
    public void delete(UUID uuid) {
        Path path = pathFor(uuid);
        try {
            Files.deleteIfExists(path);
            // Records live in a two-character hash directory. Once its last file is
            // gone, remove the empty directory too; otherwise data/ fills up with
            // hundreds of empty hashed folders.
            removeEmptyDirectory(path.getParent());
        } catch (IOException failure) {
            throw new UncheckedIOException("Failed to delete vault record " + uuid, failure);
        }
    }

    private static void removeEmptyDirectory(Path directory) {
        if (directory == null) {
            return;
        }
        try {
            if (!Files.isDirectory(directory)) {
                return;
            }
            try (var entries = Files.newDirectoryStream(directory)) {
                if (entries.iterator().hasNext()) {
                    return;
                }
            }
            Files.deleteIfExists(directory);
        } catch (java.nio.file.DirectoryNotEmptyException ignored) {
            // Another writer added a file between the check and the delete.
        } catch (IOException ignored) {
            // A directory cleanup failure must not make the record delete fail.
        }
    }

    /** Remove hash folders left empty by older versions (records deleted without cleanup). */
    private void cleanupEmptyDirectories() {
        if (!Files.isDirectory(root)) {
            return;
        }
        try (var dirs = Files.newDirectoryStream(root)) {
            for (Path dir : dirs) {
                if (Files.isDirectory(dir)) {
                    removeEmptyDirectory(dir);
                }
            }
        } catch (IOException ignored) {
            // Best-effort housekeeping only.
        }
    }

    @Override
    public boolean exists(UUID uuid) {
        return Files.isRegularFile(pathFor(uuid));
    }

    @Override
    public java.util.List<UUID> list() {
        if (!Files.isDirectory(root)) {
            return java.util.List.of();
        }
        java.util.List<UUID> uuids = new java.util.ArrayList<>();
        try (var dirs = Files.newDirectoryStream(root)) {
            for (Path dir : dirs) {
                if (!Files.isDirectory(dir)) {
                    continue;
                }
                try (var files = Files.newDirectoryStream(dir, "*" + SUFFIX)) {
                    for (Path file : files) {
                        String name = file.getFileName().toString();
                        if (!name.endsWith(SUFFIX)) {
                            continue;
                        }
                        try {
                            uuids.add(UUID.fromString(name.substring(0, name.length() - SUFFIX.length())));
                        } catch (IllegalArgumentException ignored) {
                            // 不是本模组命名的文件，跳过
                        }
                    }
                }
            }
        } catch (IOException failure) {
            throw new UncheckedIOException("Failed to list vault records under " + root, failure);
        }
        return uuids;
    }

    private static void moveAtomically(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException fallback) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void quarantine(Path path) {
        Path broken = path.resolveSibling(path.getFileName() + BROKEN_MARKER + System.currentTimeMillis());
        try {
            Files.move(path, broken, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) {
            // 隔离失败也不能挡住"当作空库"的降级路径，最多留在原地下次再试。
        }
    }
}
