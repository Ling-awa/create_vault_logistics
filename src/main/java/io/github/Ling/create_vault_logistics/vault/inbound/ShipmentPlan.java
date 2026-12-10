package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.List;
import java.util.Map;

import net.minecraft.world.item.ItemStack;

/** 检查站计算出的发货方案；只是数据，不生成真实包裹。 */
public record ShipmentPlan(Map<String, List<PackagePlan>> packagesByAddress, List<ItemStack> unassigned) {

    /**
     * @param contents           everything the package will carry
     * @param unreservedContents the part that still needs a capacity reservation at the
     *                           destination; rebalance packages already reserved their
     *                           target before leaving the source warehouse
     */
    public record PackagePlan(String address, List<ItemStack> contents,
                              List<ItemStack> unreservedContents) {

        public PackagePlan {
            contents = List.copyOf(contents);
            unreservedContents = List.copyOf(unreservedContents);
        }

        public PackagePlan(String address, List<ItemStack> contents) {
            this(address, contents, contents);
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
