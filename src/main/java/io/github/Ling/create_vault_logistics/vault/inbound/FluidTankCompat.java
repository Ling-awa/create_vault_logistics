package io.github.Ling.create_vault_logistics.vault.inbound;

import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * Optional Fluid Logistics detection without linking the core classes against that mod.
 *
 * <p>The multi-fluid tank implements {@code SharedCapacityFluidHandler}: several fluid
 * type slots share one total capacity. Treating its {@code getTanks()} entries as
 * independent tanks overestimates capacity by the number of slots.
 */
public final class FluidTankCompat {

    private static final String SHARED_CAPACITY =
        "com.yision.fluidlogistics.content.fluids.multiFluidTank.SharedCapacityFluidHandler";
    private static final String SMART_MULTI_TANK =
        "com.yision.fluidlogistics.content.fluids.multiFluidTank.SmartMultiFluidTank";

    private static boolean resolved;
    private static Class<?> sharedCapacityType;

    private FluidTankCompat() {
    }

    public static boolean isSharedCapacity(IFluidHandler handler) {
        if (handler == null) {
            return false;
        }
        Class<?> type = sharedCapacityType();
        if (type != null && type.isInstance(handler)) {
            return true;
        }
        return SMART_MULTI_TANK.equals(handler.getClass().getName());
    }

    private static synchronized Class<?> sharedCapacityType() {
        if (!resolved) {
            resolved = true;
            try {
                sharedCapacityType = Class.forName(SHARED_CAPACITY);
            } catch (ClassNotFoundException | LinkageError ignored) {
                sharedCapacityType = null;
            }
        }
        return sharedCapacityType;
    }
}
