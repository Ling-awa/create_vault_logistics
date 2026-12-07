package io.github.Ling.create_vault_logistics.vault.warehouse;

import java.util.Locale;
import java.util.Optional;

/**
 * 整理任务的合并强度。
 *
 * <p>弱合并只处理“不完整的堆叠/条目”，目标是回收槽位；强合并会把同类物品尽量收进同一个
 * 目标容器，即使要搬动完整堆叠。两种模式都先满足过滤与分类约束。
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
