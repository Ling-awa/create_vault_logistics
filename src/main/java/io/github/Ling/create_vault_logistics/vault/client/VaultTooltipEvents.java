package io.github.Ling.create_vault_logistics.vault.client;

import com.simibubi.create.foundation.item.ItemDescription;
import com.simibubi.create.infrastructure.config.AllConfigs;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.VaultTooltips;
import io.github.Ling.create_vault_logistics.vault.block.VaultBlock;
import io.github.Ling.create_vault_logistics.vault.block.VaultBlockItem;
import io.github.Ling.create_vault_logistics.vault.upgrade.VaultUpgradeKitItem;

import net.createmod.catnip.lang.FontHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Create 风格的物品描述：平时显示“按住 Shift 查看描述”，按住 Shift 才显示摘要。
 * 用 Create 自己的 {@link ItemDescription.Builder} 生成提示行，颜色/换行与护目镜等物品一致。
 */
@EventBusSubscriber(modid = CreateVaultLogistics.MODID, value = Dist.CLIENT)
public final class VaultTooltipEvents {

    private static final ResourceLocation CREATE_ITEM_VAULT =
        ResourceLocation.fromNamespaceAndPath("create", "item_vault");

    private VaultTooltipEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void onItemTooltip(ItemTooltipEvent event) {
        if (!AllConfigs.client().tooltips.get() || event.getEntity() == null) {
            return;
        }
        ItemStack stack = event.getItemStack();
        String summary = null;
        if (stack.getItem() instanceof VaultBlockItem item && item.getBlock() instanceof VaultBlock vault) {
            summary = VaultTooltips.summary(vault.variant());
        } else if (stack.getItem() instanceof VaultUpgradeKitItem) {
            summary = VaultTooltips.summaryUpgradeKit();
        } else if (CREATE_ITEM_VAULT.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))) {
            summary = VaultTooltips.summaryCreateItemVault();
        }
        if (summary == null || summary.isEmpty()) {
            return;
        }

        ItemDescription description = new ItemDescription.Builder(FontHelper.Palette.STANDARD_CREATE)
            .addSummary(summary)
            .build();
        // Create's own description also inserts at index 1; our items have no Create modifier.
        event.getToolTip().addAll(1, description.getCurrentLines());
    }
}
