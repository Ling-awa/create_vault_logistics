package io.github.Ling.create_varied_vaults.vault.inbound;

import io.github.Ling.create_varied_vaults.vault.registry.AllVaults;

import net.minecraft.world.item.ItemStack;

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

    public static String address(ItemStack stack) {
        return stack.get(AllVaults.WAREHOUSE_REF.get());
    }

    public static ItemStack strip(ItemStack stack) {
        ItemStack copy = stack.copy();
        copy.remove(AllVaults.WAREHOUSE_REF.get());
        return copy;
    }
}
