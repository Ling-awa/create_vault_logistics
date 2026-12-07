package io.github.Ling.create_vault_logistics.vault.data;

import java.util.Arrays;
import java.util.Optional;

/**
 * 容量等级（决定边框材质与每方块容量倍率）。倍率与用户 2026-12-04 的口径一致：1 / 2 / 3 / 5。
 * 升级只能"相邻升一档"，这个顺序由 {@link #next()} 与配方原料共同保证。
 */
public enum VaultTier {
    IRON("iron", 1),
    GOLD("gold", 2),
    DIAMOND("diamond", 3),
    NETHERITE("netherite", 5);

    private final String id;
    private final int multiplier;

    VaultTier(String id, int multiplier) {
        this.id = id;
        this.multiplier = multiplier;
    }

    public String id() {
        return id;
    }

    /** 每方块容量的倍率（相对铁档）。 */
    public int multiplier() {
        return multiplier;
    }

    public Optional<VaultTier> next() {
        VaultTier[] all = values();
        int next = ordinal() + 1;
        return next < all.length ? Optional.of(all[next]) : Optional.empty();
    }

    public static Optional<VaultTier> byId(String id) {
        return Arrays.stream(values())
            .filter(tier -> tier.id.equals(id))
            .findFirst();
    }
}
