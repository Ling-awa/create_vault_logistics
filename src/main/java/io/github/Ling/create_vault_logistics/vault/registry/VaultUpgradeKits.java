package io.github.Ling.create_vault_logistics.vault.registry;

import io.github.Ling.create_vault_logistics.vault.data.VaultTier;
import io.github.Ling.create_vault_logistics.vault.upgrade.VaultUpgradeKitItem;

import net.neoforged.neoforge.registries.DeferredItem;

/** 三件容量升级工具（PLAN §7.6）。贴图暂时借用原版金锭/钻石/下界合金锭。 */
public final class VaultUpgradeKits {

    public static final DeferredItem<VaultUpgradeKitItem> GOLD = AllVaults.ITEMS.registerItem(
        "gold_vault_upgrade_kit", properties -> new VaultUpgradeKitItem(properties, VaultTier.GOLD));

    public static final DeferredItem<VaultUpgradeKitItem> DIAMOND = AllVaults.ITEMS.registerItem(
        "diamond_vault_upgrade_kit", properties -> new VaultUpgradeKitItem(properties, VaultTier.DIAMOND));

    public static final DeferredItem<VaultUpgradeKitItem> NETHERITE = AllVaults.ITEMS.registerItem(
        "netherite_vault_upgrade_kit", properties -> new VaultUpgradeKitItem(properties, VaultTier.NETHERITE));

    private VaultUpgradeKits() {
    }

    /** 触类初始化，确保上面的 DeferredItem 在注册事件之前登记。 */
    public static void init() {
    }
}
