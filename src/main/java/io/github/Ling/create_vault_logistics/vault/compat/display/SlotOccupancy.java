package io.github.Ling.create_vault_logistics.vault.compat.display;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

/** Shared slot-occupancy calculation for vaults and ordinary containers. */
public final class SlotOccupancy {

    private SlotOccupancy() {
    }

    /** @return {occupied, total}, or {0, 0} when the target has no slot view. */
    public static int[] of(Level level, BlockEntity target) {
        if (target == null) {
            return new int[] {0, 0};
        }
        if (target instanceof VaultSlotOccupancy vault) {
            return new int[] {vault.getSlotCurrentValue(), vault.getSlotMaxValue()};
        }
        if (level == null) {
            return new int[] {0, 0};
        }
        IItemHandler items = level.getCapability(
            Capabilities.ItemHandler.BLOCK, target.getBlockPos(), null);
        if (items != null) {
            int occupied = 0;
            for (int slot = 0; slot < items.getSlots(); slot++) {
                if (!items.getStackInSlot(slot).isEmpty()) {
                    occupied++;
                }
            }
            return new int[] {occupied, items.getSlots()};
        }
        IFluidHandler fluids = level.getCapability(
            Capabilities.FluidHandler.BLOCK, target.getBlockPos(), null);
        if (fluids != null) {
            int occupied = 0;
            for (int tank = 0; tank < fluids.getTanks(); tank++) {
                FluidStack fluid = fluids.getFluidInTank(tank);
                if (!fluid.isEmpty()) {
                    occupied++;
                }
            }
            return new int[] {occupied, fluids.getTanks()};
        }
        return new int[] {0, 0};
    }
}
