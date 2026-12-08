package io.github.Ling.create_vault_logistics.vault.data;

import java.util.Arrays;
import java.util.Optional;

/** 保险库的"功能类型"（决定内容物怎么存），与 {@link VaultTier} 交叉出 20 格矩阵里的 5 行。 */
public enum VaultKind {
    ITEM("item"),
    STURDY("sturdy"),
    BRASS("brass"),
    COPPER("copper"),
    GAS("gas");

    private final String id;

    VaultKind(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static Optional<VaultKind> byId(String id) {
        return Arrays.stream(values())
            .filter(kind -> kind.id.equals(id))
            .findFirst();
    }
}
