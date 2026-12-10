package io.github.Ling.create_vault_logistics.vault.compat.display;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;
import com.simibubi.create.content.redstone.thresholdSwitch.ThresholdSwitchBlock;
import com.simibubi.create.content.redstone.thresholdSwitch.ThresholdSwitchBlockEntity;

import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.data.VaultKind;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Numeric counterpart to Create's percentage-only "Container Fill Level" source.
 *
 * <p>The stockpile switch already resolves our vault through
 * {@code ThresholdSwitchObservable}; this source turns the same values into explicit
 * rows for a flap display:
 *
 * <pre>
 * item / andesite / general: slots used / slots, then group amount / group capacity
 * sturdy:                   items used / item capacity
 * brass:                    type slots used / type capacity
 * fluid:                    mB used / mB capacity
 * gas:                      GU used / GU capacity
 * </pre>
 */
public class VaultOccupancyDisplaySource extends DisplaySource {

    @Override
    public List<MutableComponent> provideText(DisplayLinkContext context,
                                               DisplayTargetStats stats) {
        if (!(context.getSourceBlockEntity() instanceof ThresholdSwitchBlockEntity threshold)) {
            return EMPTY;
        }
        int current = threshold.getStockLevel();
        int max = threshold.getMaxLevel();
        if (current < 0 || max <= 0) {
            return EMPTY;
        }
        BlockEntity target = threshold.getLevel().getBlockEntity(
            threshold.getBlockPos().relative(
                ThresholdSwitchBlock.getTargetDirection(threshold.getBlockState())));
        if (target instanceof VaultBlockEntity vault) {
            VaultKind kind = vault.variant().kind();
            if (kind == VaultKind.ITEM) {
                return itemOccupancy(vault);
            }
            return List.of(vault.format(current));
        }
        IItemHandler items = threshold.getLevel()
            .getCapability(Capabilities.ItemHandler.BLOCK, target.getBlockPos(), null);
        if (items != null) {
            return slotOccupancy(items);
        }
        IFluidHandler fluids = threshold.getLevel()
            .getCapability(Capabilities.FluidHandler.BLOCK, target.getBlockPos(), null);
        if (fluids != null) {
            return fluidOccupancy(fluids);
        }
        return List.of(threshold.format(current, false).copy()
            .append(" / ").append(Integer.toString(max)));
    }

    private static List<MutableComponent> itemOccupancy(VaultBlockEntity vault) {
        double groups = 0;
        int slots = 0;
        int occupied = 0;
        for (VaultBlockEntity part : vault.parts()) {
            for (int slot = 0; slot < part.storage().getSlots(); slot++) {
                slots++;
                ItemStack stack = part.storage().getStackInSlot(slot);
                if (!stack.isEmpty()) {
                    occupied++;
                    groups += (double) stack.getCount()
                        / Math.max(1, stack.getMaxStackSize());
                }
            }
        }
        return groupRows(groups, slots, occupied);
    }

    private static List<MutableComponent> slotOccupancy(IItemHandler handler) {
        int occupied = 0;
        double groups = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            occupied++;
            groups += (double) stack.getCount() / Math.max(1, stack.getMaxStackSize());
        }
        return groupRows(groups, handler.getSlots(), occupied);
    }

    private static List<MutableComponent> groupRows(double groups, int slots,
                                                    int occupiedSlots) {
        List<MutableComponent> lines = new ArrayList<>(2);
        lines.add(Component.literal("格 " + occupiedSlots + "/" + slots));
        lines.add(Component.literal("组 " + String.format(Locale.ROOT, "%.1f", groups)
            + "/" + slots));
        return lines;
    }

    private static List<MutableComponent> fluidOccupancy(IFluidHandler handler) {
        long amount = 0;
        long capacity = 0;
        int occupied = 0;
        for (int tank = 0; tank < handler.getTanks(); tank++) {
            capacity += Math.max(0, handler.getTankCapacity(tank));
            FluidStack fluid = handler.getFluidInTank(tank);
            if (!fluid.isEmpty()) {
                occupied++;
                amount += fluid.getAmount();
            }
        }
        List<MutableComponent> lines = new ArrayList<>(2);
        lines.add(Component.literal("mB " + amount + "/" + capacity));
        lines.add(Component.literal("槽 " + occupied + "/" + handler.getTanks()));
        return lines;
    }

    @Override
    protected String getTranslationKey() {
        return "vault_occupancy";
    }

    @Override
    public int getPassiveRefreshTicks() {
        return 20;
    }

    @Override
    public boolean shouldPassiveReset() {
        return false;
    }
}
