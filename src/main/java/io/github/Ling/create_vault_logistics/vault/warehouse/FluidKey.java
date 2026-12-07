package io.github.Ling.create_vault_logistics.vault.warehouse;

import net.neoforged.neoforge.fluids.FluidStack;

/** 流体库存键：只比较流体 + 组件，不比较数量。 */
public final class FluidKey {

    private final FluidStack prototype;
    private final int hash;

    private FluidKey(FluidStack prototype) {
        this.prototype = prototype.copyWithAmount(1);
        this.hash = FluidStack.hashFluidAndComponents(this.prototype);
    }

    public static FluidKey of(FluidStack stack) {
        if (stack.isEmpty()) {
            throw new IllegalArgumentException("Cannot create a fluid key for an empty stack");
        }
        return new FluidKey(stack);
    }

    public FluidStack prototype() {
        return prototype.copy();
    }

    public boolean matches(FluidStack stack) {
        return !stack.isEmpty() && FluidStack.isSameFluidSameComponents(prototype, stack);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof FluidKey key
            && FluidStack.isSameFluidSameComponents(prototype, key.prototype);
    }

    @Override
    public int hashCode() {
        return hash;
    }

    @Override
    public String toString() {
        return prototype.getFluid().toString() + prototype.getComponents();
    }
}
