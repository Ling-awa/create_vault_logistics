package io.github.Ling.create_vault_logistics.vault.client;

import java.util.ArrayList;
import java.util.List;

import io.github.Ling.create_vault_logistics.vault.storage.CopperStorage;

import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Per-tank grouping for the copper vault Jade overlay.
 *
 * <p>A fluid bar must use the capacity of the tanks that actually hold that fluid,
 * not the whole vault: a 20B lava tank, a 17B milk tank and a 20B chocolate tank
 * are three independent 20B slots, not three 60B slots. Empty tanks are reported
 * separately so the player can still see the remaining room.
 */
public final class FluidBarSummary {

    private FluidBarSummary() {
    }

    public record Bar(FluidStack fluid, long capacity) {
        public Bar {
            fluid = fluid.copy();
            capacity = Math.max(0, capacity);
        }
    }

    public record Summary(List<Bar> bars, long emptyCapacity) {
        public Summary {
            bars = List.copyOf(bars);
            emptyCapacity = Math.max(0, emptyCapacity);
        }
    }

    public static Summary summarize(List<CopperStorage> tanks) {
        List<Accumulator> accumulators = new ArrayList<>();
        long emptyCapacity = 0;
        for (CopperStorage tank : tanks) {
            long capacity = Math.max(0, tank.capacityMb());
            FluidStack fluid = tank.fluid();
            if (fluid.isEmpty() || fluid.getAmount() <= 0) {
                emptyCapacity += capacity;
                continue;
            }
            Accumulator found = null;
            for (Accumulator candidate : accumulators) {
                if (FluidStack.isSameFluidSameComponents(candidate.fluid, fluid)) {
                    found = candidate;
                    break;
                }
            }
            if (found == null) {
                found = new Accumulator(fluid.copy(), 0);
                accumulators.add(found);
            } else {
                found.fluid.grow(fluid.getAmount());
            }
            found.capacity += capacity;
        }
        List<Bar> bars = new ArrayList<>(accumulators.size());
        for (Accumulator accumulator : accumulators) {
            if (accumulator.capacity > 0) {
                bars.add(new Bar(accumulator.fluid, accumulator.capacity));
            }
        }
        return new Summary(bars, emptyCapacity);
    }

    private static final class Accumulator {
        private final FluidStack fluid;
        private long capacity;

        private Accumulator(FluidStack fluid, long capacity) {
            this.fluid = fluid;
            this.capacity = capacity;
        }
    }
}
