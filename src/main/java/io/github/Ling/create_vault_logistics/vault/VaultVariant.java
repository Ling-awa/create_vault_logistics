package io.github.Ling.create_vault_logistics.vault;

import com.simibubi.create.infrastructure.config.AllConfigs;

import io.github.Ling.create_vault_logistics.VaultConfig;
import io.github.Ling.create_vault_logistics.vault.data.VaultKind;
import io.github.Ling.create_vault_logistics.vault.data.VaultTier;

/**
 * 一个具体变体 = 功能类型 × 容量等级。方块 id 规则：{@code <tier>_<function>_vault}。
 *
 * <p>每方块槽位数沿用 Create 的服务端配置 {@code vaultCapacity}（默认 20）作为铁档基准，
 * 金/钻石/下界合金的倍率来自 {@link VaultConfig}（默认 2/3/5）；功能基础容量也各自独立配置。
 */
public record VaultVariant(VaultFunction function, VaultTier tier) {

    public String id() {
        return tier.id() + "_" + function.id() + "_vault";
    }

    public VaultKind kind() {
        return function.kind();
    }

    public int maxLengthFactor() {
        return function.maxLengthFactor();
    }

    /** Configurable tier multiplier; iron is fixed at 1. */
    public int tierMultiplier() {
        return VaultConfig.multiplier(tier());
    }

    /**
     * 每方块的存储单位数，含义随功能变（PLAN §3.2 / §4.6）：
     *
     * <ul>
     *   <li>item / andesite：槽位数 = {@code vaultCapacity × 倍率}，一格一组；</li>
     *   <li>sturdy：**件数额度** = 400 × 倍率（400/800/1200/2000），格数等于额度；</li>
     *   <li>brass：**种类数** = 1/2/3/5（正好等于倍率）；</li>
     *   <li>copper：**每方块 1 个流体槽**，槽容量 = 20,000 × 倍率 mB（见 {@link #fluidCapacityMb()}）。</li>
     * </ul>
     */
    public int slotsPerBlock() {
        return switch (function()) {
            case BRASS -> VaultConfig.brassTypes() * tierMultiplier();
            case STURDY -> sturdyBudget();
            case COPPER -> 1;
            case AIR -> 1;
            default -> baseSlotsPerBlock() * tierMultiplier();
        };
    }

    /** 坚固板每方块的计件额度（基础 400 × 倍率）。 */
    public int sturdyBudget() {
        return VaultConfig.sturdyItems() * tierMultiplier();
    }

    /** 黄铜每方块的种类数（基础 1 × 倍率）。 */
    public int brassTypes() {
        return VaultConfig.brassTypes() * tierMultiplier();
    }

    /** 铜每方块（= 每个流体槽）的容量，基础 20 B × 倍率。 */
    public int fluidCapacityMb() {
        return VaultConfig.copperCapacityMb() * tierMultiplier();
    }

    /** Nominal gas volume of one block in liters; actual GU capacity depends on ambient pressure. */
    public long gasCapacityUnits() {
        return VaultConfig.airVolumeLiters() * tierMultiplier();
    }

    /** 提示文案用的桶数（1 B = 1,000 mB）。 */
    public int fluidCapacityBuckets() {
        return fluidCapacityMb() / 1_000;
    }

    private static int baseSlotsPerBlock() {
        return AllConfigs.server().logistics.vaultCapacity.get();
    }
}
