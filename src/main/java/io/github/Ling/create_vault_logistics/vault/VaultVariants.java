package io.github.Ling.create_vault_logistics.vault;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.github.Ling.create_vault_logistics.vault.compat.ccb.GasCompatLoader;
import io.github.Ling.create_vault_logistics.vault.data.VaultTier;

/**
 * 变体清单：4 个容量等级 × 5 种功能类型，每种功能再分横向与竖向两个方块。
 * 铁档物品保险库的横向形态就是原版 {@code create:item_vault}（不由我们注册），
 * 但它的竖向形态由我们注册；其余组合横竖两种都由我们注册。
 *
 * <p>顺序是「等级为主序、功能为次序、横向在竖向之前」，创造页直接按这个顺序摆。
 * 这是**唯一**的变体清单：注册、资源、能力、打包机标识、自检、创造页全部遍历它。
 * 想加变体只改这里（外加 {@link VaultFunction} / {@link VaultTier} / {@link VaultOrientation} 的枚举）。
 */
public final class VaultVariants {

    /** 铁框 + 安山合金主体：容量同铁档（20 组/方块），但最长能到 3×3×24。 */
    public static final VaultVariant IRON_ANDESITE = new VaultVariant(VaultFunction.ANDESITE, VaultTier.IRON);

    /** 下界合金 + 坚固板：矩阵里最“满”的一格，创造页图标用它。 */
    public static final VaultVariant NETHERITE_STURDY = new VaultVariant(VaultFunction.STURDY, VaultTier.NETHERITE);

    /** 铁档物品保险库的原版横向形态（能力/升级计算用；不是我们的方块）。 */
    public static final VaultVariant IRON_ITEM = new VaultVariant(VaultFunction.ITEM, VaultTier.IRON);

    /** 铁档物品保险库的竖向形态（由我们注册，可用工作台与原版保险库互相转换）。 */
    public static final VaultVariant IRON_ITEM_VERTICAL =
        new VaultVariant(VaultFunction.ITEM, VaultTier.IRON, VaultOrientation.VERTICAL);

    /** 横竖全部形态，顺序即创造页顺序。 */
    public static final List<VaultVariant> ALL = buildAll();

    private static final Map<String, VaultVariant> BY_ID = buildIndex();

    private VaultVariants() {
    }

    private static List<VaultVariant> buildAll() {
        List<VaultVariant> all = new ArrayList<>(47);
        for (VaultTier tier : VaultTier.values()) {
            for (VaultFunction function : VaultFunction.values()) {
                // 气密库需要 CCB 的 GasStack/GasTank API；没有 CCB 时整组都不注册。
                if (function == VaultFunction.AIR
                    && !GasCompatLoader.available()) {
                    continue;
                }
                // 铁 + 原版功能 = create:item_vault，横向不是我们的方块；竖向仍然是。
                if (tier == VaultTier.IRON && function == VaultFunction.ITEM) {
                    all.add(IRON_ITEM_VERTICAL);
                    continue;
                }
                all.add(new VaultVariant(function, tier, VaultOrientation.HORIZONTAL));
                all.add(new VaultVariant(function, tier, VaultOrientation.VERTICAL));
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

    /** 按方块 id 反查（读旧命令/兼容旧存档用）。 */
    public static Optional<VaultVariant> byId(String id) {
        return Optional.ofNullable(BY_ID.get(id));
    }

    /** 某一等级下的全部形态（生成配方/语言时按档分组）。 */
    public static List<VaultVariant> ofTier(VaultTier tier) {
        return ALL.stream().filter(variant -> variant.tier() == tier).toList();
    }

    /** 某一等级、某一方向下的全部形态（升级时保持方向）。 */
    public static List<VaultVariant> ofTier(VaultTier tier, VaultOrientation orientation) {
        return ALL.stream()
            .filter(variant -> variant.tier() == tier && variant.orientation() == orientation)
            .toList();
    }

    public static int count() {
        return ALL.size();
    }

    /** CCB is optional; the air variants only exist when its gas API is present. */
    public static boolean airEnabled() {
        return GasCompatLoader.available();
    }
}
