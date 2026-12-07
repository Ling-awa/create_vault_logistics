package io.github.Ling.create_vault_logistics.vault.inbound;

import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import java.util.ArrayList;

/** 虚拟仓库来源标记：只用于 UI/订单，不写入真实库存。 */
public final class WarehouseRef {

    private WarehouseRef() {
    }

    public static ItemStack mark(ItemStack stack, String address) {
        if (stack.isEmpty() || address == null || address.isBlank()) {
            return stack.copy();
        }
        ItemStack copy = stack.copy();
        copy.set(AllVaults.WAREHOUSE_REF.get(), address);
        return copy;
    }

    public static ItemStack markUnsellable(ItemStack stack) {
        ItemStack copy = stack.copy();
        copy.set(AllVaults.WAREHOUSE_UNSELLABLE.get(), true);
        java.util.List<Component> lines = new ArrayList<>(
            copy.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        lines.add(Component.translatable("create_vault_logistics.tooltip.unsellable")
            .withStyle(ChatFormatting.RED));
        copy.set(DataComponents.LORE, new ItemLore(lines));
        return copy;
    }

    public static boolean isUnsellable(ItemStack stack) {
        return Boolean.TRUE.equals(stack.get(AllVaults.WAREHOUSE_UNSELLABLE.get()));
    }

    public static String address(ItemStack stack) {
        return stack.get(AllVaults.WAREHOUSE_REF.get());
    }

    public static ItemStack strip(ItemStack stack) {
        ItemStack copy = stack.copy();
        boolean unsellable = isUnsellable(copy);
        copy.remove(AllVaults.WAREHOUSE_REF.get());
        copy.remove(AllVaults.WAREHOUSE_UNSELLABLE.get());
        if (unsellable && copy.has(DataComponents.LORE)) {
            ItemLore lore = copy.get(DataComponents.LORE);
            java.util.List<Component> lines = new ArrayList<>(lore.lines());
            if (!lines.isEmpty()) {
                lines.remove(lines.size() - 1);
            }
            if (lines.isEmpty()) copy.remove(DataComponents.LORE);
            else copy.set(DataComponents.LORE, new ItemLore(lines));
        }
        return copy;
    }
}
