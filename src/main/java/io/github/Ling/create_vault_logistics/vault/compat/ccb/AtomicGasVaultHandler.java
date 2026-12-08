package io.github.Ling.create_vault_logistics.vault.compat.ccb;

import java.util.List;

import net.ty.createcraftedbeginning.api.gas.GasAction;
import net.ty.createcraftedbeginning.api.gas.GasStack;
import net.ty.createcraftedbeginning.api.gas.handler.GasHandler;
import net.ty.createcraftedbeginning.api.gas.handler.GasStorageHandler;
import net.ty.createcraftedbeginning.gas.storage.handler.CombinedGasStorageHandler;

/**
 * Combined air-vault handler with atomic fill support.
 *
 * <p>Each individual gas block still holds exactly one gas type (enforced by its
 * SmartGasTank). A connected multiblock may therefore use different gas types in
 * different blocks. CCB's gas packager uses FULL_ONLY atomic fill, while
 * CombinedGasStorageHandler does not override the atomic methods; this class supplies
 * that missing operation so a gas packager can input into a multiblock air vault.
 */
final class AtomicGasVaultHandler extends CombinedGasStorageHandler {

    AtomicGasVaultHandler(GasStorageHandler... handlers) {
        super(handlers);
    }

    /**
     * Fill all eligible tanks, not just the first matching one. The parent
     * CombinedGasStorageHandler returns after the first tank that already contained
     * this gas, which cannot represent a 71k + 10k fill spilling into an empty tank.
     */
    @Override
    public long fill(GasStack resource, GasAction action) {
        if (resource == null || resource.isEmpty()) {
            return 0;
        }
        long remaining = resource.getAmount();
        long filled = 0;
        for (GasStorageHandler handler : gasHandlers) {
            if (remaining <= 0) {
                break;
            }
            long got = handler.fill(resource.copyWithAmount(remaining), action);
            got = Math.max(0, Math.min(got, remaining));
            filled += got;
            remaining -= got;
        }
        return filled;
    }

    @Override
    public AtomicFillResult tryFillAtomicallyFromPressure(List<GasStack> gases,
                                                           long pressurePa,
                                                           GasAction action) {
        if (gases == null || gases.isEmpty()) {
            return AtomicFillResult.SUCCESS;
        }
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
