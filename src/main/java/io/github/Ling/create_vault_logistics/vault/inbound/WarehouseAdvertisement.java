package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.List;
import java.util.UUID;

import io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshot;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** 站点对外发布的只读快照；容量对象是副本，检查站可以随意模拟。 */
public record WarehouseAdvertisement(String address, UUID network, ResourceKey<Level> dimension, BlockPos pos,
                                     List<ItemStack> contents, CapacitySnapshot capacity, boolean loaded,
                                     long version) {
}
