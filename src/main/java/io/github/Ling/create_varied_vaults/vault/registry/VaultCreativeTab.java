package io.github.Ling.create_varied_vaults.vault.registry;

import com.simibubi.create.AllCreativeModeTabs;

import io.github.Ling.create_varied_vaults.CreateVariedVaults;
import io.github.Ling.create_varied_vaults.vault.VaultVariant;
import io.github.Ling.create_varied_vaults.vault.VaultVariants;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 鎴戜滑鑷繁鐨勫垱閫犻〉锛圥LAN 搂7.7锛夛細涓€鏍间笉钀藉湴鎽嗗嚭 20 绉嶄繚闄╁簱銆? *
 * <ul>
 *   <li>鍐呭 = 鍘熺増 {@code create:item_vault}锛堢煩闃甸噷"閾?+ 鍘熺増鍔熻兘"閭ｄ竴鏍硷級+ 鎴戜滑鐨?19 涓紝
 *       椤哄簭灏辨槸 {@link VaultVariants#ALL}锛堢瓑绾т负涓诲簭銆佸姛鑳戒负娆″簭锛夛紱</li>
 *   <li>浣嶇疆锛氱敤 {@code withTabsBefore} 閽夊湪 Create 鐨?鍩虹"涓?璋冭壊鏉?涓ら〉**涔嬪悗**
 *       鈥斺€斾笉澹版槑鐨勮瘽锛屾棤绾︽潫鐨勯〉鍙細鎺掑湪鏈€鍚庝竴涓師鐗堥〉涔嬪悗锛屽拰 Create 鐨勯〉璋佸厛璋佸悗鏄寜鍚嶅瓧鎺掔殑锛屼笉鍙潬锛?/li>
 *   <li>鍥炬爣鐢ㄧ煩闃甸噷鏈€婊＄殑涓€鏍硷紙涓嬬晫鍚堥噾鍧氬浐鏉夸繚闄╁簱锛夛紝涓€鐪艰兘鐪嬪嚭杩欎釜椤垫槸"淇濋櫓搴撳叏瀹舵《"銆?/li>
 * </ul>
 *
 * <p>鍘熺増淇濋櫓搴撶殑鐗╁搧鐢?{@link BuiltInRegistries#ITEM} 鐜版煡锛岃€屼笉鏄 Create 鐨? * {@code AllBlocks.ITEM_VAULT}锛欳reate 鐨勭被绛惧悕閲屽甫 Registrate 绫诲瀷锛堟垜浠病杩欎釜渚濊禆锛夛紝
 * 鐩存帴寮曠敤瀛楁浼氱紪璇戜笉杩囷紙PLAN 搂10.3 鐨勫潙 1锛夈€? */
public final class VaultCreativeTab {

    /** 鏍囩椤?id锛歿@code create_varied_vaults:varied_vaults}銆?*/
    public static final String TAB_NAME = "varied_vaults";

    /** 璇█閿紙en_us / zh_cn 閲岄兘鏈夛級銆?*/
    public static final String TITLE_KEY = "itemGroup.create_varied_vaults.varied_vaults";

    private static final DeferredRegister<CreativeModeTab> TABS =
        DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CreateVariedVaults.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register(TAB_NAME,
        () -> CreativeModeTab.builder()
            .title(Component.translatable(TITLE_KEY))
            .icon(() -> new ItemStack(AllVaults.item(VaultVariants.NETHERITE_STURDY)))
            .withTabsBefore(
                AllCreativeModeTabs.BASE_CREATIVE_TAB.getKey(),
                AllCreativeModeTabs.PALETTES_CREATIVE_TAB.getKey()
            )
            .displayItems((parameters, output) -> {
                Item vanillaVault = BuiltInRegistries.ITEM.get(
                    ResourceLocation.fromNamespaceAndPath("create", "item_vault")
                );
                if (vanillaVault != Items.AIR) {
                    output.accept(vanillaVault);
                }
                for (VaultVariant variant : VaultVariants.ALL) {
                    output.accept(AllVaults.item(variant));
                }
                output.accept(VaultUpgradeKits.GOLD.get());
                output.accept(VaultUpgradeKits.DIAMOND.get());
                output.accept(VaultUpgradeKits.NETHERITE.get());
                output.accept(AllVaults.WAREHOUSE_STATION_ITEM.get());
                output.accept(AllVaults.INBOUND_CHECKPOINT_ITEM.get());
                output.accept(AllVaults.SEND_PORT_ITEM.get());
                output.accept(AllVaults.WAREHOUSE_MANAGER_ITEM.get());
            })
            .build());

    private VaultCreativeTab() {
    }

    public static void register(IEventBus modEventBus) {
        TABS.register(modEventBus);
    }
}

