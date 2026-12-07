package io.github.Ling.create_vault_logistics.vault.item;

import java.util.List;

import io.github.Ling.create_vault_logistics.vault.data.MissingItemHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * 缺失模组物品的占位物（PLAN §14）。
 *
 * <p>物品本身只占一个格子，真正的原始 {@code ItemStack} NBT 存在
 * {@code CustomData.Original} 里。模组重新装回来后，存储加载时会把占位物还原成原物品。
 */
public class MissingItem extends Item {

    public MissingItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        String original = MissingItemHelper.originalId(stack);
        if (!original.isBlank()) {
            tooltip.add(Component.literal("Missing item: " + original).withStyle(ChatFormatting.RED));
            tooltip.add(Component.literal("NBT preserved; reinstall the mod and reload").withStyle(ChatFormatting.GRAY));
        }
    }
}
