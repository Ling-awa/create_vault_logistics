package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.List;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * Mutable simulation of a target's fluid tanks for one checkpoint dispatch.
 *
 * <p>Using the live handler for several {@code fill(SIMULATE)} calls is not enough:
 * two different fluids can both look valid against the same empty tank. This class
 * reserves each tank as soon as it is claimed, so the combined demand of all chunks
 * in this dispatch cannot exceed the real target capacity.
 */
final class FluidTargetCapacity {

    private final List<Tank> tanks;

    private FluidTargetCapacity(List<Tank> tanks) {
        this.tanks = tanks;
    }

    static FluidTargetCapacity of(IFluidHandler handler) {
        List<Tank> tanks = new ArrayList<>();
        for (int i = 0; i < handler.getTanks(); i++) {
            tanks.add(new Tank(handler.getTankCapacity(i),
                handler.getFluidInTank(i).copy()));
        }
        return new FluidTargetCapacity(tanks);
    }

    /** Reserve up to {@code amount} of this fluid; returns the amount actually reserved. */
    int reserve(FluidStack fluid, int amount) {
        if (fluid == null || fluid.isEmpty() || amount <= 0) {
            return 0;
        }
        int remaining = amount;
        for (Tank tank : tanks) {
            if (remaining <= 0) {
                break;
            }
            if (tank.fluid.isEmpty()) {
                int take = Math.min(remaining, Math.max(0, tank.capacity));
                if (take > 0) {
                    tank.fluid = fluid.copyWithAmount(take);
                    remaining -= take;
                }
            } else if (FluidStack.isSameFluidSameComponents(tank.fluid, fluid)) {
                int space = Math.max(0, tank.capacity - tank.fluid.getAmount());
                int take = Math.min(remaining, space);
                if (take > 0) {
                    tank.fluid = tank.fluid.copyWithAmount(tank.fluid.getAmount() + take);
                    remaining -= take;
                }
            }
        }
        return amount - remaining;
    }

    private static final class Tank {
        private final int capacity;
        private FluidStack fluid;

        private Tank(int capacity, FluidStack fluid) {
            this.capacity = Math.max(0, capacity);
            this.fluid = fluid == null ? FluidStack.EMPTY : fluid;
        }
    }
}
