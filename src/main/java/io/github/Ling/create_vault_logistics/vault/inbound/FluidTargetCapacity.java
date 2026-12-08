package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.List;

import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.data.VaultKind;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * Mutable simulation of a target's fluid tanks for one checkpoint dispatch.
 *
 * <p>Using the live handler for several {@code fill(SIMULATE)} calls is not enough:
 * two different fluids can both look valid against the same empty tank. This class
 * reserves each tank as soon as it is claimed, so the combined demand of all chunks
 * in this dispatch cannot exceed the real target capacity.
 *
 * <p>Fluid Logistics' multi-fluid tank is not N independent tanks: it has one shared
 * capacity and N type slots. It is simulated as a single pool; a new fluid uses one
 * type slot, an existing fluid only uses capacity.
 */
final class FluidTargetCapacity {

    private final List<Tank> tanks;
    private final boolean shared;
    private final int typeSlots;
    private final int sharedCapacity;
    private long sharedUsed;
    private final List<FluidStack> sharedFluids;

    private FluidTargetCapacity(List<Tank> tanks) {
        this.tanks = tanks;
        this.shared = false;
        this.typeSlots = 0;
        this.sharedCapacity = 0;
        this.sharedUsed = 0;
        this.sharedFluids = List.of();
    }

    private FluidTargetCapacity(int typeSlots, int capacity, List<FluidStack> fluids) {
        this.tanks = List.of();
        this.shared = true;
        this.typeSlots = Math.max(0, typeSlots);
        this.sharedCapacity = Math.max(0, capacity);
        this.sharedFluids = new ArrayList<>();
        long used = 0;
        if (fluids != null) {
            for (FluidStack fluid : fluids) {
                if (fluid == null || fluid.isEmpty()) {
                    continue;
                }
                this.sharedFluids.add(fluid.copy());
                used += fluid.getAmount();
            }
        }
        this.sharedUsed = used;
    }

    /** Snapshot used to try one source package without committing a partial allocation. */
    FluidTargetCapacity copy() {
        if (shared) {
            List<FluidStack> copies = new ArrayList<>(sharedFluids.size());
            for (FluidStack fluid : sharedFluids) {
                copies.add(fluid.copy());
            }
            return new FluidTargetCapacity(typeSlots, sharedCapacity, copies);
        }
        List<Tank> copies = new ArrayList<>(tanks.size());
        for (Tank tank : tanks) {
            copies.add(new Tank(tank.capacity, tank.fluid.copy()));
        }
        return new FluidTargetCapacity(copies);
    }

    static FluidTargetCapacity of(IFluidHandler... handlers) {
        if (handlers.length == 1 && FluidTankCompat.isSharedCapacity(handlers[0])) {
            return ofShared(handlers[0]);
        }
        List<Tank> tanks = new ArrayList<>();
        for (IFluidHandler handler : handlers) {
            for (int i = 0; i < handler.getTanks(); i++) {
                tanks.add(new Tank(handler.getTankCapacity(i),
                    handler.getFluidInTank(i).copy()));
            }
        }
        return new FluidTargetCapacity(tanks);
    }

    /** Pure entry point for tests: a shared pool with a fixed type slot count. */
    static FluidTargetCapacity shared(int typeSlots, int capacity, List<FluidStack> fluids) {
        return new FluidTargetCapacity(typeSlots, capacity, fluids);
    }

    private static FluidTargetCapacity ofShared(IFluidHandler handler) {
        int slots = Math.max(0, handler.getTanks());
        if (slots == 0) {
            return new FluidTargetCapacity(List.of());
        }
        int capacity = Math.max(0, handler.getTankCapacity(0));
        List<FluidStack> fluids = new ArrayList<>();
        for (int i = 0; i < slots; i++) {
            FluidStack fluid = handler.getFluidInTank(i);
            if (fluid != null && !fluid.isEmpty()) {
                fluids.add(fluid.copy());
            }
        }
        return new FluidTargetCapacity(slots, capacity, fluids);
    }

    /**
     * Capture real per-block tanks. CombinedFluidVaultHandler merges all empty copper
     * blocks into one virtual tank, which would let the first fluid reserve the whole
     * vault and make every later fluid look unable to fit.
     */
    static FluidTargetCapacity of(WarehouseStationBlockEntity station) {
        if (station.target() instanceof VaultBlockEntity vault
            && vault.variant().kind() == VaultKind.COPPER) {
            VaultBlockEntity controller = vault.getControllerBE() instanceof VaultBlockEntity resolved
                ? resolved : vault;
            List<Tank> tanks = new ArrayList<>();
            for (VaultBlockEntity part : controller.parts()) {
                IFluidHandler handler = part.storage().asFluidHandler();
                if (handler == null) {
                    continue;
                }
                for (int i = 0; i < handler.getTanks(); i++) {
                    tanks.add(new Tank(handler.getTankCapacity(i),
                        handler.getFluidInTank(i).copy()));
                }
            }
            if (!tanks.isEmpty()) {
                return new FluidTargetCapacity(tanks);
            }
        }
        IFluidHandler handler = station.targetFluidHandler();
        return handler == null ? new FluidTargetCapacity(List.of()) : of(handler);
    }

    /** Reserve up to {@code amount} of this fluid; returns the amount actually reserved. */
    int reserve(FluidStack fluid, int amount) {
        if (fluid == null || fluid.isEmpty() || amount <= 0) {
            return 0;
        }
        if (shared) {
            return reserveShared(fluid, amount);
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

    private int reserveShared(FluidStack fluid, int amount) {
        int index = -1;
        for (int i = 0; i < sharedFluids.size(); i++) {
            if (FluidStack.isSameFluidSameComponents(sharedFluids.get(i), fluid)) {
                index = i;
                break;
            }
        }
        if (index < 0 && sharedFluids.size() >= typeSlots) {
            return 0;
        }
        long space = sharedCapacity - sharedUsed;
        if (space <= 0) {
            return 0;
        }
        int take = (int) Math.min(amount, space);
        if (take <= 0) {
            return 0;
        }
        if (index < 0) {
            sharedFluids.add(fluid.copyWithAmount(take));
        } else {
            sharedFluids.get(index).grow(take);
        }
        sharedUsed += take;
        return take;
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
