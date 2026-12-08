package io.github.Ling.create_vault_logistics.vault.inbound;

import com.simibubi.create.content.logistics.filter.FilterItemStack;

import io.github.Ling.create_vault_logistics.vault.compat.ccb.GasCompatLoader;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** 检查站对某个仓库地址的配置；UI 在 P5 编辑，P4 先用默认值/API。 */
public record CheckpointAddressSettings(int priority, int maxWorkers, ItemStack filter, boolean enabled, int order) {

    public CheckpointAddressSettings {
        filter = filter == null ? ItemStack.EMPTY : filter.copy();
        maxWorkers = Math.max(1, maxWorkers);
    }

    public static CheckpointAddressSettings defaults(int order) {
        return new CheckpointAddressSettings(0, 1, ItemStack.EMPTY, true, order);
    }

    public boolean accepts(Level level, ItemStack stack) {
        if (!enabled) {
            return false;
        }
        if (filter.isEmpty()) {
            return true;
        }
        if (GasCompatLoader.isGasFilterItem(filter)) {
            return false;
        }
        return FilterItemStack.of(filter).test(level, stack, false);
    }

    /** Gas filter slot uses CCB's GasFilterItem; an item filter does not accept gases. */
    public boolean acceptsGas(ItemStack virtualGas) {
        if (!enabled) {
            return false;
        }
        if (filter.isEmpty()) {
            return true;
        }
        return GasCompatLoader.gasFilterMatches(filter, virtualGas);
    }
}
