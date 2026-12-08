package io.github.Ling.create_vault_logistics.vault.registry;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.VaultFunction;
import io.github.Ling.create_vault_logistics.vault.VaultVariant;
import io.github.Ling.create_vault_logistics.vault.VaultVariants;
import io.github.Ling.create_vault_logistics.vault.compat.ccb.GasCompatLoader;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/**
 * 能力注册。外层与 Create 的 {@code ItemVaultBlockEntity.registerCapabilities} 同构，
 * 只是每个变体注册到自己的方块实体类型上（Create 那份只注册 {@code AllBlockEntityTypes.ITEM_VAULT}）。
 *
 * <p>按功能类型分两种：
 * <ul>
 *   <li>item / andesite / brass / sturdy：{@code ItemHandler.BLOCK}；</li>
 *   <li>copper：{@code FluidHandler.BLOCK}（每方块一个流体槽），**不注册物品能力**——它是流体仓库。</li>
 * </ul>
 */
@EventBusSubscriber(modid = CreateVaultLogistics.MODID)
public final class VaultCapabilities {

    private VaultCapabilities() {
    }

    @SubscribeEvent
    static void register(RegisterCapabilitiesEvent event) {
        for (VaultVariant variant : VaultVariants.ALL) {
            if (variant.function() == VaultFunction.COPPER) {
                event.registerBlockEntity(
                    Capabilities.FluidHandler.BLOCK,
                    AllVaults.blockEntityType(variant),
                    (vault, side) -> vault.getFluidHandlerForSide()
                );
            } else if (variant.function() == VaultFunction.AIR) {
                // Gas capability is registered by the CCB bridge below; no item capability.
            } else {
                event.registerBlockEntity(
                    Capabilities.ItemHandler.BLOCK,
                    AllVaults.blockEntityType(variant),
                    (vault, side) -> vault.getItemHandlerForSide()
                );
            }
        }
        if (ModList.get().isLoaded("createcraftedbeginning")) {
            GasCompatLoader.registerCapabilities(event);
        }
        event.registerBlockEntity(
            Capabilities.ItemHandler.BLOCK,
            AllVaults.SEND_PORT_BE.get(),
            (port, side) -> port.inventory
        );
    }
}
