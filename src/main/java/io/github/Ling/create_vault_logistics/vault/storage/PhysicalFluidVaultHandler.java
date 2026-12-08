package io.github.Ling.create_vault_logistics.vault.storage;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * Physical multiblock view: every copper block is a real 20B tank. This is what the
 * block capability exposes to pipes, packagers and other mods. Jade/UI aggregation is
 * a separate display concern.
 */
public final class PhysicalFluidVaultHandler implements IFluidHandler {

    private final IFluidHandler[] tanks;

    public PhysicalFluidVaultHandler(IFluidHandler[] tanks) {
        this.tanks = tanks;
    }

    @Override
    public int getTanks() {
        return tanks.length;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        return tank >= 0 && tank < tanks.length ? tanks[tank].getFluidInTank(0) : FluidStack.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        return tank >= 0 && tank < tanks.length ? tanks[tank].getTankCapacity(0) : 0;
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        return tank >= 0 && tank < tanks.length && tanks[tank].isFluidValid(0, stack);
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (resource.isEmpty()) {
            return 0;
        }
        int filled = 0;
        // Same-fluid top-ups first, then empty tanks.
        for (IFluidHandler tank : tanks) {
            int remaining = resource.getAmount() - filled;
            if (remaining <= 0) {
                break;
            }
            FluidStack inside = tank.getFluidInTank(0);
            if (inside.isEmpty() || !FluidStack.isSameFluidSameComponents(inside, resource)) {
                continue;
            }
            filled += tank.fill(resource.copyWithAmount(remaining), action);
        }
        for (IFluidHandler tank : tanks) {
            int remaining = resource.getAmount() - filled;
            if (remaining <= 0) {
                break;
            }
            if (!tank.getFluidInTank(0).isEmpty()) {
                continue;
            }
            filled += tank.fill(resource.copyWithAmount(remaining), action);
        }
        return filled;
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        if (resource.isEmpty()) {
            return FluidStack.EMPTY;
        }
        return drainMatching(resource, Math.max(0, resource.getAmount()), action);
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        if (maxDrain <= 0) {
            return FluidStack.EMPTY;
        }
        for (IFluidHandler tank : tanks) {
            FluidStack inside = tank.getFluidInTank(0);
            if (!inside.isEmpty()) {
                return drainMatching(inside, maxDrain, action);
            }
        }
        return FluidStack.EMPTY;
    }

    private FluidStack drainMatching(FluidStack resource, int maxAmount, FluidAction action) {
        List<IFluidHandler> matching = new ArrayList<>();
        for (IFluidHandler tank : tanks) {
            FluidStack inside = tank.getFluidInTank(0);
            if (!inside.isEmpty() && FluidStack.isSameFluidSameComponents(inside, resource)) {
                matching.add(tank);
            }
        }
        matching.sort(Comparator.comparingInt(tank -> tank.getFluidInTank(0).getAmount()));
        int remaining = maxAmount;
        FluidStack result = FluidStack.EMPTY;
        for (IFluidHandler tank : matching) {
            if (remaining <= 0) {
                break;
            }
            FluidStack drained = tank.drain(remaining, action);
            if (drained.isEmpty()) {
                continue;
            }
            remaining -= drained.getAmount();
            result = result.isEmpty()
                ? drained.copy()
                : result.copyWithAmount(result.getAmount() + drained.getAmount());
        }
        return result;
    }
}
