package io.github.Ling.create_varied_vaults.vault.warehouse;

import java.util.Locale;
import java.util.Optional;

/** 整理任务类型；阈值只对低数量/高数量策略有意义。 */
public enum WarehouseTaskType {

    CONSOLIDATE("consolidate", false),
    LOW_COUNT_TO_STURDY("low_count_to_sturdy", true),
    FILTER_MISMATCH("filter_mismatch", false),
    HIGH_COUNT_TO_BRASS("high_count_to_brass", true);

    private final String id;
    private final boolean usesThreshold;

    WarehouseTaskType(String id, boolean usesThreshold) {
        this.id = id;
        this.usesThreshold = usesThreshold;
    }

    public String id() {
        return id;
    }

    public boolean usesThreshold() {
        return usesThreshold;
    }

    public String translationKey() {
        return "create_varied_vaults.task.type." + id;
    }

    public static Optional<WarehouseTaskType> byId(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        String normalized = id.toLowerCase(Locale.ROOT);
        for (WarehouseTaskType type : values()) {
            if (type.id.equals(normalized)) {
                return Optional.of(type);
            }
        }
        return Optional.empty();
    }
}
