package io.github.Ling.create_vault_logistics.vault.compat.ccb;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

import net.ty.createcraftedbeginning.api.gas.GasAction;
import net.ty.createcraftedbeginning.api.gas.GasStack;
import net.ty.createcraftedbeginning.api.gas.handler.GasHandler;
import net.ty.createcraftedbeginning.compat.jade.JadePlugin;
import net.ty.createcraftedbeginning.compat.jade.gas.GasStorageDataProvider;
import net.ty.createcraftedbeginning.gas.storage.GasTank;
import net.ty.createcraftedbeginning.gas.storage.handler.CombinedGasStorageHandler;

import snownee.jade.api.view.ViewGroup;

/**
 * Jade-only bridge: replace CCB's per-block gas entries with one merged entry per gas
 * type. This class is only loaded when both CCB and Jade are present.
 */
public final class CCBGasJadeCompat {

    private CCBGasJadeCompat() {
    }

    public static void appendData(ServerLevel level, BlockPos pos, CompoundTag tag) {
        GasHandler handler = level.getCapability(
            net.ty.createcraftedbeginning.api.gas.GasCapabilities.BLOCK, pos, null);
        if (handler == null) {
            return;
        }

        List<GasStack> gases = new ArrayList<>();
        List<Long> capacities = new ArrayList<>();
        for (int tank = 0; tank < handler.getTanks(); tank++) {
            GasStack gas = handler.getGasInTank(tank);
            if (gas.isEmpty()) {
                continue;
            }
            long capacity = handler instanceof
                net.ty.createcraftedbeginning.api.gas.handler.GasStorageHandler storage
                ? storage.getTankMaxAmount(tank) : gas.getAmount();
            int index = -1;
            for (int i = 0; i < gases.size(); i++) {
                if (GasStack.isSameGasSameComponents(gases.get(i), gas)) {
                    index = i;
                    break;
                }
            }
            if (index < 0) {
                gases.add(gas.copy());
                capacities.add(capacity);
            } else {
                gases.get(index).grow(gas.getAmount());
                capacities.set(index, capacities.get(index) + capacity);
            }
        }
        if (gases.isEmpty()) {
            return;
        }

        List<GasTank> mergedTanks = new ArrayList<>();
        for (int i = 0; i < gases.size(); i++) {
            long capacity = Math.max(gases.get(i).getAmount(), capacities.get(i));
            GasTank tank = new GasTank(capacity, 100_000L);
            tank.fill(gases.get(i).copyWithAmount(
                Math.min(gases.get(i).getAmount(), capacity)), GasAction.EXECUTE);
            mergedTanks.add(tank);
        }
        CombinedGasStorageHandler merged = new CombinedGasStorageHandler(
            mergedTanks.toArray(net.ty.createcraftedbeginning.api.gas.handler.GasStorageHandler[]::new));
        List<ViewGroup<CompoundTag>> groups = GasStorageDataProvider.fromGasHandler(
            merged, false, true, false);
        ViewGroup.saveList(tag, GasStorageDataProvider.COMPOUND_KEY_STORAGE, groups,
            Function.identity());
        tag.putString(GasStorageDataProvider.COMPOUND_KEY_STORAGE_UID,
            JadePlugin.GAS_STORAGE_BLOCK_TOOLTIP.toString());
    }
}
