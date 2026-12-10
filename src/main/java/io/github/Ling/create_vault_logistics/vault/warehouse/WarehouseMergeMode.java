package io.github.Ling.create_vault_logistics.vault.warehouse;

import java.util.Locale;
import java.util.Optional;

/**
 * 流体/气体整理任务的合并强度。
 *
 * <p>物品整理已改为“过滤域 + 阈值疏散”，不再使用弱/强合并；这里的模式只影响铜流体和
 * 气密库的气体归并。弱合并只处理能清空一个源槽的整槽搬移，强合并会把同类资源尽量收进
 * 同一个目标槽。两种模式都先满足过滤约束。
 */
public enum WarehouseMergeMode {

    WEAK("weak"),
    STRONG("strong");

    private final String id;

    WarehouseMergeMode(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public String translationKey() {
        return "create_vault_logistics.task.mode." + id;
    }

    public static Optional<WarehouseMergeMode> byId(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        String normalized = id.toLowerCase(Locale.ROOT);
        for (WarehouseMergeMode mode : values()) {
            if (mode.id.equals(normalized)) {
                return Optional.of(mode);
            }
        }
        return Optional.empty();
    }
}
