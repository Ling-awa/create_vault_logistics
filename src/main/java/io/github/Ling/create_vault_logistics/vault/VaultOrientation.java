package io.github.Ling.create_vault_logistics.vault;

/**
 * 保险库的摆放方向。横向是 Create 传统的行为（长轴沿 X/Z），竖向是额外注册的
 * 独立方块（长轴沿 Y，截面仍是 3×3）。
 *
 * <p>两种方向使用不同方块、物品和方块实体类型，这样 Create 的多方块连通扫描
 * 不会把横竖两种库拼在一起；工作台配方只负责在两种方块物品之间转换。
 */
public enum VaultOrientation {
    HORIZONTAL(""),
    VERTICAL("_vertical");

    private final String suffix;

    VaultOrientation(String suffix) {
        this.suffix = suffix;
    }

    public String suffix() {
        return suffix;
    }

    public boolean isVertical() {
        return this == VERTICAL;
    }
}
