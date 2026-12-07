package io.github.Ling.create_vault_logistics.vault.data;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 记录的持久化边界。
 *
 * <p>之所以抽成接口：单元测试要用内存实现，而生产实现（{@link FileVaultRecordIo}）负责
 * 原子替换、坏档隔离、空记录不落盘这些"出错就丢数据"的部分。
 */
public interface VaultRecordIo {

    /** 读一条记录；文件不存在或无法解析都返回 {@link Optional#empty()}。 */
    Optional<VaultRecord> read(UUID uuid);

    /** 覆盖写一条记录（调用方保证非空）。 */
    void write(VaultRecord record);

    void delete(UUID uuid);

    boolean exists(UUID uuid);

    /** 列出持久化层里所有记录 id（不加载内容），给 {@code /vaultlogistics records} 用。 */
    List<UUID> list();
}
