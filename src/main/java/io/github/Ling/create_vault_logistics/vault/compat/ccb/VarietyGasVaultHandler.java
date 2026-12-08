package io.github.Ling.create_vault_logistics.vault.compat.ccb;

import java.util.List;

import net.ty.createcraftedbeginning.api.gas.GasAction;
import net.ty.createcraftedbeginning.api.gas.GasStack;
import net.ty.createcraftedbeginning.api.gas.handler.GasHandler;
import net.ty.createcraftedbeginning.api.gas.handler.GasStorageHandler;
import net.ty.createcraftedbeginning.gas.storage.handler.CombinedGasStorageHandler;

/**
 * A combined air-vault handler that enforces one gas type across the whole multiblock
 * while still allowing gas to spill into the next empty block after the first one fills.
 */
final class VarietyGasVaultHandler extends CombinedGasStorageHandler {

    VarietyGasVaultHandler(GasStorageHandler... handlers) {
        super(handlers);
    }

    @Override
    public long fill(GasStack resource, GasAction action) {
        if (resource == null || resource.isEmpty()) {
            return 0;
        }
        // Reject a second gas type if any block already contains a different gas.
        for (GasStorageHandler handler : gasHandlers) {
            for (int tank = 0; tank < handler.getTanks(); tank++) {
                GasStack existing = handler.getGasInTank(tank);
                if (!existing.isEmpty()
                    && !GasStack.isSameGasSameComponents(existing, resource)) {
                    return 0;
                }
            }
        }
        // The base implementation will fill the current gas tank first, then move on
        // to the next empty tank when that tank is full.
        return super.fill(resource, action);
    }

    /**
     * CCB's gas packager uses FULL_ONLY packaging, which asks the handler for an
     * atomic pressure fill. The default GasHandler implementation returns UNSUPPORTED;
     * GasTank overrides it, but CombinedGasStorageHandler does not. That makes every
     * multiblock air vault look "unfillable" to a gas packager while a gas unpackager
     * (BEST_EFFORT) works. Implement atomic fill across the combined tanks here.
     */
    @Override
    public AtomicFillResult tryFillAtomicallyFromPressure(List<GasStack> gases,
                                                           long pressurePa,
                                                           GasAction action) {
        if (gases == null || gases.isEmpty()) {
            return AtomicFillResult.SUCCESS;
        }
        // Simulate every gas first so a multi-gas atomic request is all-or-nothing.
        for (GasStack gas : gases) {
            if (gas == null || gas.isEmpty()) {
                continue;
            }
            if (fill(gas.copy(), GasAction.SIMULATE) != gas.getAmount()) {
                return AtomicFillResult.REJECTED;
            }
        }
        if (action != null && action.execute()) {
            for (GasStack gas : gases) {
                if (gas != null && !gas.isEmpty()) {
                    fill(gas.copy(), GasAction.EXECUTE);
                }
            }
        }
        return AtomicFillResult.SUCCESS;
    }

    @Override
    public AtomicFillResult tryFillAtomically(List<GasStack> gases, GasAction action) {
        return tryFillAtomicallyFromPressure(gases, 100_000L, action);
    }
}
