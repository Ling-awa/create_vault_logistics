package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.List;
import java.util.Map;

import net.minecraft.world.item.ItemStack;

/** 检查站计算出的发货方案；只是数据，不生成真实包裹。 */
public record ShipmentPlan(Map<String, List<PackagePlan>> packagesByAddress, List<ItemStack> unassigned) {

    /** One planned package: the address and the stacks it will carry. */
    public record PackagePlan(String address, List<ItemStack> contents) {

        public PackagePlan {
            contents = List.copyOf(contents);
        }
    }

    public int packageCount() {
        int count = 0;
        for (List<PackagePlan> list : packagesByAddress.values()) {
            count += list.size();
        }
        return count;
    }
}
