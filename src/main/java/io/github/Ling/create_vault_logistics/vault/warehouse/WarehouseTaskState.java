package io.github.Ling.create_vault_logistics.vault.warehouse;

/** 任务生命周期；P5 只创建 PLANNED，执行器在后续阶段推进。 */
public enum WarehouseTaskState {

    PLANNED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED;

    public String translationKey() {
        return "create_vault_logistics.task.state." + name().toLowerCase(java.util.Locale.ROOT);
    }

    public static WarehouseTaskState byName(String name) {
        if (name != null) {
            try {
                return valueOf(name);
            } catch (IllegalArgumentException ignored) {
                // fall through to PLANNED
            }
        }
        return PLANNED;
    }
}
