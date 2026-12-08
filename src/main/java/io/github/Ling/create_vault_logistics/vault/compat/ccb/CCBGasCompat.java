package io.github.Ling.create_vault_logistics.vault.compat.ccb;

import java.util.ArrayList;
import java.util.List;

import io.github.Ling.create_vault_logistics.vault.VaultFunction;
import io.github.Ling.create_vault_logistics.vault.VaultVariant;
import io.github.Ling.create_vault_logistics.vault.VaultVariants;
import io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity;
import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;
import io.github.Ling.create_vault_logistics.vault.storage.VaultStorage;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

import net.ty.createcraftedbeginning.api.gas.GasAction;
import net.ty.createcraftedbeginning.api.gas.GasCapabilities;
import net.ty.createcraftedbeginning.api.gas.GasStack;
import net.ty.createcraftedbeginning.api.gas.handler.GasHandler;
import net.ty.createcraftedbeginning.content.airtights.balloon.BalloonFactory;
import net.ty.createcraftedbeginning.content.airtights.balloon.BalloonItem;

/** CCB-only bridge. This class is never loaded when createcraftedbeginning is absent. */
public final class CCBGasCompat {

    private CCBGasCompat() {
    }

    public static VaultStorage createStorage(VaultVariant variant) {
        return new GasVaultStorage(variant.gasCapacityUnits());
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        for (VaultVariant variant : VaultVariants.ALL) {
            if (variant.function() != VaultFunction.AIR) {
                continue;
            }
            event.registerBlockEntity(
                GasCapabilities.BLOCK,
                AllVaults.blockEntityType(variant),
                (vault, side) -> vault instanceof GasVaultBlockEntity gas
                    ? gas.getGasHandlerForSide() : null
            );
        }
    }

    public static boolean isGasStation(WarehouseStationBlockEntity station) {
        return station.target() instanceof GasVaultBlockEntity;
    }

    public static GasHandler gasHandler(WarehouseStationBlockEntity station) {
        return station.target() instanceof GasVaultBlockEntity gas
            ? gas.getGasHandlerForSide() : null;
    }

    public static List<GasStack> gasContents(WarehouseStationBlockEntity station) {
        GasHandler handler = gasHandler(station);
        List<GasStack> result = new ArrayList<>();
        if (handler == null) {
            return result;
        }
        for (int tank = 0; tank < handler.getTanks(); tank++) {
            GasStack gas = handler.getGasInTank(tank);
            if (gas.isEmpty()) {
                continue;
            }
            GasStack found = null;
            for (GasStack existing : result) {
                if (GasStack.isSameGasSameComponents(existing, gas)) {
                    found = existing;
                    break;
                }
            }
            if (found == null) {
                result.add(gas.copy());
            } else {
                found.grow(gas.getAmount());
            }
        }
        return result;
    }

    public static long fill(WarehouseStationBlockEntity station, GasStack gas) {
        GasHandler handler = gasHandler(station);
        return handler == null ? 0 : handler.fill(gas.copy(), GasAction.EXECUTE);
    }

    public static GasStack drain(WarehouseStationBlockEntity station, GasStack gas) {
        GasHandler handler = gasHandler(station);
        return handler == null ? GasStack.EMPTY : handler.drain(gas.copy(), GasAction.EXECUTE);
    }

    public static boolean isGasBalloon(ItemStack stack) {
        return !stack.isEmpty() && BalloonItem.isBalloon(stack) && BalloonItem.containsGas(stack);
    }

    public static GasStack gasOf(ItemStack balloon) {
        return isGasBalloon(balloon) ? BalloonItem.getGas(balloon) : GasStack.EMPTY;
    }

    public static ItemStack createBalloon(GasStack gas, String address, String targetHint) {
        ItemStack balloon = BalloonFactory.create(gas, address);
        if (!balloon.isEmpty() && targetHint != null && !targetHint.isBlank()) {
            balloon.set(AllVaults.REBALANCE_TARGET.get(), targetHint);
        }
        return balloon;
    }

    public static GasStack drainBalloon(ItemStack balloon) {
        GasStack gas = gasOf(balloon);
        if (gas.isEmpty()) {
            return GasStack.EMPTY;
        }
        BalloonItem.setGas(balloon, GasStack.EMPTY);
        return gas;
    }

    /**
     * Move a balloon's gas into a station's airtight vault. Returns false when the target
     * cannot accept any of it; partial fills leave the remainder on the balloon for retry.
     */
    public static boolean fillStationFromBalloon(WarehouseStationBlockEntity station,
                                                 ItemStack balloon) {
        GasStack gas = gasOf(balloon);
        GasHandler handler = gasHandler(station);
        if (gas.isEmpty() || handler == null) {
            return false;
        }
        long accepted = handler.fill(gas.copy(), GasAction.EXECUTE);
        if (accepted <= 0) {
            return false;
        }
        long remaining = gas.getAmount() - accepted;
        BalloonItem.setGas(balloon, remaining <= 0
            ? GasStack.EMPTY : gas.copyWithAmount(remaining));
        return true;
    }

    /** Copy gas contents when an air vault is upgraded to another tier. */
    public static void copyGasContents(IItemHandler source, VaultStorage target,
                                       HolderLookup.Provider registries) {
        if (!(source instanceof GasVaultStorage old)
            || !(target instanceof GasVaultStorage next)) {
            return;
        }
        GasHandler from = old.gasHandler();
        GasHandler to = next.gasHandler();
        for (int tank = 0; tank < from.getTanks(); tank++) {
            GasStack gas = from.getGasInTank(tank);
            if (!gas.isEmpty()) {
                to.fill(gas.copy(), GasAction.EXECUTE);
            }
        }
    }
}
