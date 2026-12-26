package io.github.Ling.create_vault_logistics.vault;

import com.simibubi.create.infrastructure.config.AllConfigs;

import net.minecraft.network.chat.Component;

/** 物品提示文案（PLAN §16）。只在客户端 ItemDescription 里转成 Create 风格的行。 */
public final class VaultTooltips {

    private VaultTooltips() {
    }

    public static String summary(VaultVariant variant) {
        return switch (variant.function()) {
            case ITEM -> Component.translatable("create_vault_logistics.tooltip.item", variant.slotsPerBlock()).getString();
            case ANDESITE -> Component.translatable("create_vault_logistics.tooltip.andesite",
                variant.slotsPerBlock()).getString();
            case COPPER -> Component.translatable("create_vault_logistics.tooltip.copper",
                variant.fluidCapacityBuckets()).getString();
            case BRASS -> Component.translatable("create_vault_logistics.tooltip.brass", variant.brassTypes()).getString();
            case STURDY -> Component.translatable("create_vault_logistics.tooltip.sturdy", variant.sturdyBudget()).getString();
            case AIR -> Component.translatable("create_vault_logistics.tooltip.air",
                variant.gasCapacityUnits()).getString();
        };
    }

    /** 原版 {@code create:item_vault} 的说明，容量来自 Create 的服务端配置。 */
    public static String summaryCreateItemVault() {
        return Component.translatable("create_vault_logistics.tooltip.item",
            AllConfigs.server().logistics.vaultCapacity.get()).getString();
    }

    /** 三件升级工具共用一段说明。 */
    public static String summaryUpgradeKit() {
        return Component.translatable("create_vault_logistics.tooltip.upgrade_kit").getString();
    }
}
