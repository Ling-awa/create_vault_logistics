package io.github.Ling.create_vault_logistics.vault;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.github.Ling.create_vault_logistics.vault.compat.ccb.GasCompatLoader;
import io.github.Ling.create_vault_logistics.vault.data.VaultTier;

/**
 * 变体清单：4 个容量等级 × 5 个功能类型 = 20 格矩阵，**减去** {@code iron_item} 那一格
 * （它就是 {@code create:item_vault}，用户 2026-12-04 明确要求原样不动），剩下 19 个由我们注册。
 *
 * <p>顺序是「等级为主序、功能为次序」（PLAN §3.1 / §7.7），创造页直接按这个顺序摆：
 * 先铁档的 4 个，再金档的 5 个，再钻石档 5 个，最后下界合金档 5 个。
 *
 * <p>这里是**唯一**的变体清单：注册、资源生成、能力、打包机标识、自检、创造页全部遍历它。
 * 想加变体只改这里（外加 {@link VaultFunction} / {@link VaultTier} 的枚举），别在别处写死 id。
 */
public final class VaultVariants {

    /** 铁框 + 安山合金主体：容量同铁档（20 组/方块），但最长能到 3×3×24。 */
    public static final VaultVariant IRON_ANDESITE = new VaultVariant(VaultFunction.ANDESITE, VaultTier.IRON);

    /** 下界合金 + 坚固板：矩阵里最"满"的一格，创造页图标用它。 */
    public static final VaultVariant NETHERITE_STURDY = new VaultVariant(VaultFunction.STURDY, VaultTier.NETHERITE);

    /** 19 个变体，顺序即创造页顺序。 */
    public static final List<VaultVariant> ALL = buildAll();

    private static final Map<String, VaultVariant> BY_ID = buildIndex();

    private VaultVariants() {
    }

    private static List<VaultVariant> buildAll() {
        List<VaultVariant> all = new ArrayList<>(19);
        for (VaultTier tier : VaultTier.values()) {
            for (VaultFunction function : VaultFunction.values()) {
                // 铁 + 原版功能 = create:item_vault，不是我们的方块。
                if (tier == VaultTier.IRON && function == VaultFunction.ITEM) {
                    continue;
                }
                // 气密库需要 CCB 的 GasStack/GasTank API；没有 CCB 时整组都不注册。
                if (function == VaultFunction.AIR
                    && !GasCompatLoader.available()) {
                    continue;
                }
                all.add(new VaultVariant(function, tier));
            }
        }
        return List.copyOf(all);
    }

    private static Map<String, VaultVariant> buildIndex() {
        Map<String, VaultVariant> index = new LinkedHashMap<>();
        for (VaultVariant variant : ALL) {
            index.put(variant.id(), variant);
        }
        return Map.copyOf(index);
    }

    /** 按方块 id 反查（读盘/命令/兼容旧存档用）。 */
    public static Optional<VaultVariant> byId(String id) {
        return Optional.ofNullable(BY_ID.get(id));
    }

    /** 某一等级下的全部功能变体（生成配方/语言时按档分组）。 */
    public static List<VaultVariant> ofTier(VaultTier tier) {
        return ALL.stream().filter(variant -> variant.tier() == tier).toList();
    }

    public static int count() {
        return ALL.size();
    }

    /** CCB is optional; the air variants only exist when its gas API is present. */
    public static boolean airEnabled() {
        return GasCompatLoader.available();
    }
}
