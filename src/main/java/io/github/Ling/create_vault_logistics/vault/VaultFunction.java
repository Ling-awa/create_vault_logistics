package io.github.Ling.create_vault_logistics.vault;

import io.github.Ling.create_vault_logistics.vault.data.VaultKind;

/**
 * 5 种功能类型（PLAN §3.1）。决定"内容物怎么存"和"多方块能拉多长"，是与容量等级交叉的另一半。
 */
public enum VaultFunction {
    /** 原版行为：每方块 20 组、长度 3 倍于截面。横向这一格就是 {@code create:item_vault}，我们不注册；竖向形态由我们注册。 */
    ITEM("item", VaultKind.ITEM, 3),
    /** 安山合金：容量同铁档，但最大长宽比放宽到 8:1（3×3×24）。 */
    ANDESITE("andesite", VaultKind.ITEM, 8),
    COPPER("copper", VaultKind.COPPER, 3),
    BRASS("brass", VaultKind.BRASS, 3),
    STURDY("sturdy", VaultKind.STURDY, 3),
    /** Create: Crafted Beginning gas vault: one gas type per block. Only registered when CCB is present. */
    AIR("air", VaultKind.GAS, 3);

    private final String id;
    private final VaultKind kind;
    private final int maxLengthFactor;

    VaultFunction(String id, VaultKind kind, int maxLengthFactor) {
        this.id = id;
        this.kind = kind;
        this.maxLengthFactor = maxLengthFactor;
    }

    public String id() {
        return id;
    }

    public VaultKind kind() {
        return kind;
    }

    /** 长度上限 = 截面宽 × 这个系数（原版 3，安山合金 8）。 */
    public int maxLengthFactor() {
        return maxLengthFactor;
    }
}
