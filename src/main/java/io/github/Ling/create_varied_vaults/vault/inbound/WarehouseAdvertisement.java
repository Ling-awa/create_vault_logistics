package io.github.Ling.create_varied_vaults.vault.inbound;

import java.util.List;

import io.github.Ling.create_varied_vaults.vault.capacity.CapacitySnapshot;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** 站点对外发布的只读快照；容量对象是副本，检查站可以随意模拟。 */
public record WarehouseAdvertisement(String address, ResourceKey<Level> dimension, BlockPos pos,
                                     List<ItemStack> contents, CapacitySnapshot capacity, boolean loaded,
                                     long version) {
}
