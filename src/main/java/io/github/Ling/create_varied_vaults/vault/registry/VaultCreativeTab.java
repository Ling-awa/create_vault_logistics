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
 * 我们自己的创造页（PLAN §7.7）：一格不落地摆出 20 种保险库。
 *
 * <ul>
 *   <li>内容 = 原版 {@code create:item_vault}（矩阵里"铁 + 原版功能"那一格）+ 我们的 19 个，
 *       顺序就是 {@link VaultVariants#ALL}（等级为主序、功能为次序）；</li>
 *   <li>位置：用 {@code withTabsBefore} 钉在 Create 的"基础"与"调色板"两页**之后**
 *       ——不声明的话，无约束的页只会排在最后一个原版页之后，和 Create 的页谁先谁后是按名字排的，不可靠；</li>
 *   <li>图标用矩阵里最满的一格（下界合金坚固板保险库），一眼能看出这个页是"保险库全家桶"。</li>
 * </ul>
 *
 * <p>原版保险库的物品用 {@link BuiltInRegistries#ITEM} 现查，而不是碰 Create 的
 * {@code AllBlocks.ITEM_VAULT}：Create 的类签名里带 Registrate 类型（我们没这个依赖），
 * 直接引用字段会编译不过（PLAN §10.3 的坑 1）。
 */
public final class VaultCreativeTab {

    /** 标签页 id：{@code create_varied_vaults:varied_vaults}。 */
    public static final String TAB_NAME = "varied_vaults";

    /** 语言键（en_us / zh_cn 里都有）。 */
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
            })
            .build());

    private VaultCreativeTab() {
    }

    public static void register(IEventBus modEventBus) {
        TABS.register(modEventBus);
    }
}
