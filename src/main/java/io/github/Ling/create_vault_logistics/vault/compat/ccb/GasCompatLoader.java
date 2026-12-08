package io.github.Ling.create_vault_logistics.vault.compat.ccb;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

import io.github.Ling.create_vault_logistics.vault.VaultVariant;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.storage.VaultStorage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/**
 * Loads the CCB-only bridge reflectively. Core classes must never link against
 * createcraftedbeginning types, otherwise a missing CCB would fail class loading
 * before the optional-dependency guard can run.
 */
public final class GasCompatLoader {

    private static final String BRIDGE = "io.github.Ling.create_vault_logistics.vault.compat.ccb.CCBGasCompat";
    private static final String GAS_BE = "io.github.Ling.create_vault_logistics.vault.compat.ccb.GasVaultBlockEntity";

    private GasCompatLoader() {
    }

    public static boolean available() {
        return ModList.get().isLoaded("createcraftedbeginning");
    }

    public static VaultStorage createStorage(VaultVariant variant) {
        if (!available()) {
            throw new IllegalStateException("CCB is not loaded");
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("createStorage", VaultVariant.class);
            return (VaultStorage) method.invoke(null, variant);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Could not create CCB gas storage", failure);
        }
    }

    public static VaultBlockEntity createGasBlockEntity(BlockEntityType<?> type,
                                                        BlockPos pos, BlockState state) {
        try {
            Constructor<?> constructor = Class.forName(GAS_BE)
                .getConstructor(BlockEntityType.class, BlockPos.class, BlockState.class);
            return (VaultBlockEntity) constructor.newInstance(type, pos, state);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Could not create CCB gas block entity", failure);
        }
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        if (!available()) {
            return;
        }
        try {
            Method method = Class.forName(BRIDGE)
                .getMethod("registerCapabilities", RegisterCapabilitiesEvent.class);
            method.invoke(null, event);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Could not register CCB gas capabilities", failure);
        }
    }

    public static void copyGasContents(IItemHandler source, VaultStorage target,
                                       HolderLookup.Provider registries) {
        if (!available()) {
            return;
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("copyGasContents",
                IItemHandler.class, VaultStorage.class, HolderLookup.Provider.class);
            method.invoke(null, source, target, registries);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Could not copy CCB gas contents", failure);
        }
    }

    public static boolean isGasBalloon(net.minecraft.world.item.ItemStack stack) {
        if (!available()) {
            return false;
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("isGasBalloon",
                net.minecraft.world.item.ItemStack.class);
            return (boolean) method.invoke(null, stack);
        } catch (ReflectiveOperationException failure) {
            return false;
        }
    }

    public static boolean fillStationFromBalloon(
        io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity station,
        net.minecraft.world.item.ItemStack balloon) {
        if (!available()) {
            return false;
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("fillStationFromBalloon",
                io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity.class,
                net.minecraft.world.item.ItemStack.class);
            return (boolean) method.invoke(null, station, balloon);
        } catch (ReflectiveOperationException failure) {
            return false;
        }
    }

    public static boolean isGasStation(
        io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity station) {
        if (!available()) {
            return false;
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("isGasStation",
                io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity.class);
            return (boolean) method.invoke(null, station);
        } catch (ReflectiveOperationException failure) {
            return false;
        }
    }
}
