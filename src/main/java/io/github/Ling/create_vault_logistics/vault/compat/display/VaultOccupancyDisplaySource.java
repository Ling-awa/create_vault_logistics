package io.github.Ling.create_vault_logistics.vault.compat.display;

import java.util.List;

import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.source.PercentOrProgressBarDisplaySource;
import com.simibubi.create.content.redstone.thresholdSwitch.ThresholdSwitchBlock;
import com.simibubi.create.content.redstone.thresholdSwitch.ThresholdSwitchBlockEntity;
import com.simibubi.create.foundation.gui.ModularGuiLineBuilder;

import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.data.VaultKind;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * "Slot occupancy" source for Create's threshold switch + display link.
 *
 * <p>It sits next to Create's original "Container Fill Level":
 * <ul>
 *   <li>original source: content amount / capacity;</li>
 *   <li>this source: occupied slots / total slots.</li>
 * </ul>
 *
 * <p>Both expose the usual label field and the percentage / progress-bar selector.
 * Sturdy vaults deliberately have no slot-occupancy value; only their content amount
 * is meaningful. Brass vaults use type slots.
 */
public class VaultOccupancyDisplaySource extends PercentOrProgressBarDisplaySource {

    @Override
    protected Float getProgress(DisplayLinkContext context) {
        if (!(context.getSourceBlockEntity() instanceof ThresholdSwitchBlockEntity threshold)) {
            return null;
        }
        BlockEntity target = threshold.getLevel().getBlockEntity(
            threshold.getBlockPos().relative(
                ThresholdSwitchBlock.getTargetDirection(threshold.getBlockState())));
        // The switch may point at an unloaded/removed block; Create's display link
        // ticks even when its source has no valid target.
        if (target == null) {
            return null;
        }
        if (target instanceof VaultBlockEntity vault) {
            return switch (vault.variant().kind()) {
                // Sturdy has no meaningful slot count; use the original fill-level source.
                case STURDY -> null;
                // Brass's scarce resource is a type slot, which is exactly this value.
                case BRASS -> ratio(threshold.getStockLevel(), threshold.getMaxLevel());
                // Item / andesite: the original source tracks item amount; this source
                // tracks how many slots are physically occupied.
                case ITEM -> itemSlots(vault);
                case COPPER -> fluidSlots(target, threshold);
                case GAS -> gasSlots(vault);
            };
        }
        IItemHandler items = threshold.getLevel()
            .getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                target.getBlockPos(), null);
        if (items != null) {
            return ratio(occupiedSlots(items), items.getSlots());
        }
        IFluidHandler fluids = threshold.getLevel()
            .getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,
                target.getBlockPos(), null);
        if (fluids != null) {
            return fluidSlots(fluids);
        }
        return null;
    }

    private static Float ratio(int current, int max) {
        if (max <= 0) {
            return null;
        }
        return Math.max(0, Math.min(1, (float) current / max));
    }

    private static int occupiedSlots(IItemHandler handler) {
        int occupied = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            if (!handler.getStackInSlot(slot).isEmpty()) {
                occupied++;
            }
        }
        return occupied;
    }

    private static Float itemSlots(VaultBlockEntity vault) {
        int occupied = 0;
        int slots = 0;
        for (VaultBlockEntity part : vault.parts()) {
            for (int slot = 0; slot < part.storage().getSlots(); slot++) {
                slots++;
                if (!part.storage().getStackInSlot(slot).isEmpty()) {
                    occupied++;
                }
            }
        }
        return ratio(occupied, slots);
    }

    private static Float fluidSlots(BlockEntity target, ThresholdSwitchBlockEntity threshold) {
        IFluidHandler handler = threshold.getLevel()
            .getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,
                target.getBlockPos(), null);
        return handler == null ? null : fluidSlots(handler);
    }

    private static Float fluidSlots(IFluidHandler handler) {
        int tanks = handler.getTanks();
        if (tanks <= 0) {
            return null;
        }
        int occupied = 0;
        for (int tank = 0; tank < tanks; tank++) {
            FluidStack fluid = handler.getFluidInTank(tank);
            if (!fluid.isEmpty()) {
                occupied++;
            }
        }
        return ratio(occupied, tanks);
    }

    private static Float gasSlots(VaultBlockEntity vault) {
        int tanks = vault.parts().size();
        if (tanks <= 0) {
            return null;
        }
        int occupied = io.github.Ling.create_vault_logistics.vault.compat.ccb
            .GasCompatLoader.gasOccupiedTanksAt(vault.getLevel(), vault.getBlockPos());
        return ratio(occupied, tanks);
    }

    @Override
    protected boolean progressBarActive(DisplayLinkContext context) {
        return context.sourceConfig().getInt("Mode") != 0;
    }

    @Override
    protected String getTranslationKey() {
        return "slot_occupancy";
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void initConfigurationWidgets(DisplayLinkContext context,
                                         ModularGuiLineBuilder builder,
                                         boolean isFirstLine) {
        super.initConfigurationWidgets(context, builder, isFirstLine);
        if (isFirstLine) {
            return;
        }
        builder.addSelectionScrollInput(0, 120, (input, label) ->
            input.forOptions(List.of(
                    Component.translatable(
                        "create_vault_logistics.display_source.slot_occupancy.percent"),
                    Component.translatable(
                        "create_vault_logistics.display_source.slot_occupancy.progress_bar")))
                .titled(Component.translatable(
                    "create_vault_logistics.display_source.slot_occupancy.display")),
            "Mode");
    }

    @Override
    protected boolean allowsLabeling(DisplayLinkContext context) {
        return true;
    }
}
