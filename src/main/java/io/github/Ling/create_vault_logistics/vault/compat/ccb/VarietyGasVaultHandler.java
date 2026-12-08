package io.github.Ling.create_vault_logistics.vault.compat.ccb;

import net.ty.createcraftedbeginning.api.gas.GasAction;
import net.ty.createcraftedbeginning.api.gas.GasStack;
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
}
