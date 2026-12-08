package io.github.Ling.create_vault_logistics.vault;

import com.simibubi.create.infrastructure.config.AllConfigs;

import io.github.Ling.create_vault_logistics.vault.data.VaultKind;
import io.github.Ling.create_vault_logistics.vault.data.VaultTier;

/**
 * 一个具体变体 = 功能类型 × 容量等级。方块 id 规则：{@code <tier>_<function>_vault}。
 *
 * <p>每方块槽位数沿用 Create 的服务端配置 {@code vaultCapacity}（默认 20）作为铁档基准，
 * 金/钻石/下界合金分别是它的 2/3/5 倍——这样管理员调了配置，整族一起变，不会出现"原版保险库比金框还大"。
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
            case BRASS -> tier.multiplier();
            case STURDY -> sturdyBudget();
            case COPPER -> 1;
            case AIR -> 1;
            default -> baseSlotsPerBlock() * tier.multiplier();
        };
    }

    /** 坚固板每方块的计件额度（400/800/1200/2000）。 */
    public int sturdyBudget() {
        return 400 * tier.multiplier();
    }

    /** 黄铜每方块的种类数（1/2/3/5）。 */
    public int brassTypes() {
        return tier.multiplier();
    }

    /** 铜每方块（= 每个流体槽）的容量，P3 用（20,000/40,000/60,000/100,000 mB）。 */
    public int fluidCapacityMb() {
        return 20_000 * tier.multiplier();
    }

    /** 气密库每方块（= 每个气体槽）的容量，与铜库同倍率。 */
    /** Nominal gas volume of one block in liters; actual GU capacity depends on ambient pressure. */
    public long gasCapacityUnits() {
        return 80_000L * tier.multiplier();
    }

    /** 提示文案用的桶数（1 B = 1,000 mB）。 */
    public int fluidCapacityBuckets() {
        return fluidCapacityMb() / 1_000;
    }

    private static int baseSlotsPerBlock() {
        return AllConfigs.server().logistics.vaultCapacity.get();
    }
}
