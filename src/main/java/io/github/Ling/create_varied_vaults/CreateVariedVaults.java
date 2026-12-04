package io.github.Ling.create_varied_vaults;

import com.mojang.logging.LogUtils;

import io.github.Ling.create_varied_vaults.vault.registry.AllVaults;
import io.github.Ling.create_varied_vaults.vault.registry.VaultCreativeTab;
import io.github.Ling.create_varied_vaults.vault.registry.VaultUpgradeKits;
import io.github.Ling.create_varied_vaults.vault.compat.mounted.VaultMountedStorages;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

import org.slf4j.Logger;

/**
 * Create: Varied Vaults —— 机械动力附属，把「容量等级 × 功能类型」交叉成 20 种保险库。
 *
 * <p>20 格里 {@code iron_item} 就是原版 {@code create:item_vault}（按用户要求保持原样、不注册也不改），
 * 我们注册其余 19 个，见 {@link AllVaults} 与 {@code VaultVariants}。
 *
 * <p>内容物持久化见 {@code vault/data}：区块里只存 {@code VaultId}，真正的内容在
 * {@code <world>/data/create_varied_vaults/} 下的侧车记录里。
 */
@Mod(CreateVariedVaults.MODID)
public class CreateVariedVaults {

    /** 模组 id，必须与 gradle.properties 的 mod_id、mods.toml 的 modId 完全一致。 */
    public static final String MODID = "create_varied_vaults";

    public static final Logger LOGGER = LogUtils.getLogger();

    public CreateVariedVaults(IEventBus modEventBus, ModContainer modContainer) {
        AllVaults.register(modEventBus);
        VaultUpgradeKits.init();
        VaultCreativeTab.register(modEventBus);
        // Registrate 只用于注册装置搬运的 mounted storage type（§10.13）。
        VaultMountedStorages.register(modEventBus);
    }

    /** 统一用这个拼资源位置，避免各处重复写命名空间字符串。 */
    public static ResourceLocation asResource(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
