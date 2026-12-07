package io.github.Ling.create_vault_logistics.vault.storage;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;

/**
 * 单测的最小环境：把原版注册表 bootstrap 起来，才能 new {@code ItemStack(Items.X)}、才能走
 * {@code ItemStack.save} 的 codec。只做一次（注册表是全局的）。
 */
public final class StorageTestSupport {

    private static HolderLookup.Provider registries;

    private StorageTestSupport() {
    }

    public static HolderLookup.Provider registries() {
        if (registries == null) {
            Bootstrap.bootStrap();
            registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        }
        return registries;
    }
}
