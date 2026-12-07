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
 * 每个 controller 一张模板表文件 + 一份上一代备份（PLAN §12）。
 *
 * <pre>
 * &lt;root&gt;/&lt;uuid&gt;.dat
 * &lt;root&gt;/&lt;uuid&gt;.dat.bak
 * </pre>
 *
 * <p>写顺序：先写 .tmp，再把当前文件复制成 .bak，最后原子替换当前文件。
 * 当前文件损坏时 read() 回退到 .bak；如果 .bak 也坏，返回 empty，由上层保留记录而不是删内容。
 */
public final class ItemTemplateTableIo {

    public record ReadResult(CompoundTag tag, boolean fromBackup) {
    }

    private static final String SUFFIX = ".dat";
    private static final String TEMP_SUFFIX = ".dat.tmp";
    private static final String BACKUP_SUFFIX = ".dat.bak";

    private final Path root;

    public ItemTemplateTableIo(Path root) {
        this.root = root;
    }

    public Path pathFor(UUID id) {
        return root.resolve(id + SUFFIX);
    }

    public Path backupFor(UUID id) {
        return root.resolve(id + BACKUP_SUFFIX);
    }

    public Optional<ReadResult> read(UUID id) {
        Optional<CompoundTag> current = readFile(pathFor(id));
        if (current.isPresent()) {
            return Optional.of(new ReadResult(current.get(), false));
        }
        Optional<CompoundTag> backup = readFile(backupFor(id));
        return backup.map(tag -> new ReadResult(tag, true));
    }

    /**
     * @param backupCurrent 当前文件是否有效；如果当前文件是从 .bak 恢复出来的损坏文件，
     *                      传 false，避免把损坏内容覆盖到唯一的好备份上。
     */
    public void write(UUID id, CompoundTag tag, boolean backupCurrent) {
        Path path = pathFor(id);
        Path temp = root.resolve(id + TEMP_SUFFIX);
        Path backup = backupFor(id);
        try {
            Files.createDirectories(root);
            NbtIo.writeCompressed(tag, temp);
            if (backupCurrent && Files.isRegularFile(path)) {
                Files.copy(path, backup, StandardCopyOption.REPLACE_EXISTING);
            }
            moveAtomically(temp, path);
        } catch (IOException failure) {
            throw new UncheckedIOException("Failed to write item template table " + id, failure);
        }
    }

    private static Optional<CompoundTag> readFile(Path path) {
        if (!Files.isRegularFile(path)) {
            return Optional.empty();
        }
        try {
            return Optional.of(NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap()));
        } catch (IOException | RuntimeException broken) {
            return Optional.empty();
        }
    }

    private static void moveAtomically(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException fallback) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
