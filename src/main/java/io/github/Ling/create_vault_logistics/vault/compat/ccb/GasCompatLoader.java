package io.github.Ling.create_vault_logistics.vault.compat.ccb;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.List;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.VaultVariant;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity;
import io.github.Ling.create_vault_logistics.vault.storage.VaultStorage;
import io.github.Ling.create_vault_logistics.vault.warehouse.GasContent;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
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
    private static boolean warnedIncompatibleVersion;

    private GasCompatLoader() {
    }

    public static boolean available() {
        if (!ModList.get().isLoaded("createcraftedbeginning")) {
            return false;
        }
        boolean compatible = ModList.get().getModContainerById("createcraftedbeginning")
            .map(container -> isAtLeastVersion(
                container.getModInfo().getVersion().toString(), 0, 2, 1))
            .orElse(false);
        if (!compatible && !warnedIncompatibleVersion) {
            warnedIncompatibleVersion = true;
            CreateVaultLogistics.LOGGER.warn(
                "[gas] Create: Crafted Beginning 0.2.1 or newer is required; "
                    + "air vaults and gas cooperation are disabled");
        }
        return compatible;
    }

    /** CCB 0.2.1 introduced the gas storage-port/pressure API used by our pipe bridge. */
    static boolean isAtLeastVersion(String version, int major, int minor, int patch) {
        int[] actual = new int[3];
        int index = 0;
        for (String part : version.split("[^0-9]+")) {
            if (part.isEmpty()) {
                continue;
            }
            if (index < 3) {
                try {
                    actual[index] = Integer.parseInt(part);
                } catch (NumberFormatException ignored) {
                    actual[index] = 0;
                }
                index++;
            }
            if (index >= 3) {
                break;
            }
        }
        int[] wanted = {major, minor, patch};
        for (int i = 0; i < 3; i++) {
            if (actual[i] != wanted[i]) {
                return actual[i] > wanted[i];
            }
        }
        return true;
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

    public static VaultStorage createStorage(VaultVariant variant, long volumeLiters) {
        if (!available()) {
            throw new IllegalStateException("CCB is not loaded");
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("createStorage",
                VaultVariant.class, long.class);
            return (VaultStorage) method.invoke(null, variant, volumeLiters);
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

    @SuppressWarnings("unchecked")
    public static List<GasContent> gasVirtualContents(WarehouseStationBlockEntity station) {
        if (!available()) {
            return List.of();
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("gasVirtualContents",
                WarehouseStationBlockEntity.class);
            return (List<GasContent>) method.invoke(null, station);
        } catch (ReflectiveOperationException failure) {
            return List.of();
        }
    }

    public static int gasTankCount(WarehouseStationBlockEntity station) {
        if (!available()) {
            return 0;
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("gasTankCount",
                WarehouseStationBlockEntity.class);
            return (int) method.invoke(null, station);
        } catch (ReflectiveOperationException failure) {
            return 0;
        }
    }

    public static int gasOccupiedTanksAt(Level level, BlockPos pos) {
        if (!available()) {
            return 0;
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("gasOccupiedTanksAt",
                Level.class, BlockPos.class);
            return (int) method.invoke(null, level, pos);
        } catch (ReflectiveOperationException failure) {
            return 0;
        }
    }

    @SuppressWarnings("unchecked")
    public static List<GasContent> gasVirtualContentsAt(Level level, BlockPos pos) {
        if (!available()) {
            return List.of();
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("gasVirtualContentsAt",
                Level.class, BlockPos.class);
            return (List<GasContent>) method.invoke(null, level, pos);
        } catch (ReflectiveOperationException failure) {
            return List.of();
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

    public static boolean supportsPackager(
        com.simibubi.create.content.logistics.packager.PackagerBlockEntity packager) {
        if (!available()) {
            return false;
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("supportsPackager",
                com.simibubi.create.content.logistics.packager.PackagerBlockEntity.class);
            return (boolean) method.invoke(null, packager);
        } catch (ReflectiveOperationException failure) {
            return false;
        }
    }

    public static boolean isMergeableGasBalloon(ItemStack balloon) {
        if (!available()) {
            return false;
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("isMergeableGasBalloon",
                ItemStack.class);
            return (boolean) method.invoke(null, balloon);
        } catch (ReflectiveOperationException failure) {
            return false;
        }
    }

    public static long localBalloonLimit(Level level, BlockPos pos) {
        if (!available()) {
            return 0L;
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("localBalloonLimit",
                Level.class, BlockPos.class);
            return (long) method.invoke(null, level, pos);
        } catch (ReflectiveOperationException failure) {
            return 0L;
        }
    }

    public static ItemStack createGasBalloon(ItemStack virtualGas, long amount, String address) {
        if (!available()) {
            return ItemStack.EMPTY;
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("createGasBalloon",
                ItemStack.class, long.class, String.class);
            return (ItemStack) method.invoke(null, virtualGas, amount, address);
        } catch (ReflectiveOperationException failure) {
            return ItemStack.EMPTY;
        }
    }

    /** Same virtual-gas detection CCB uses for its stock ticker entries. */
    public static boolean isVirtualGas(ItemStack stack) {
        if (!available() || stack == null || stack.isEmpty()) {
            return false;
        }
        try {
            Class<?> virtualGasItems = Class.forName(
                "net.ty.createcraftedbeginning.content.airtights.gasfilter.VirtualGasItems");
            return (boolean) virtualGasItems
                .getMethod("isVirtualItem", ItemStack.class)
                .invoke(null, stack);
        } catch (ReflectiveOperationException | LinkageError failure) {
            return false;
        }
    }

    public static boolean canAccept(
        io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity station,
        ItemStack balloon) {
        return canAccept(station, balloon, 0L);
    }

    public static boolean canAccept(
        io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity station,
        ItemStack balloon, long inFlight) {
        if (!available()) {
            return false;
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("canAccept",
                io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity.class,
                ItemStack.class, long.class);
            return (boolean) method.invoke(null, station, balloon, inFlight);
        } catch (NoSuchMethodException olderBridge) {
            // Older CCB bridges only expose the two-argument check; fall back to it
            // rather than disabling gas dispatch entirely.
            try {
                Method method = Class.forName(BRIDGE).getMethod("canAccept",
                    io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity.class,
                    ItemStack.class);
                return (boolean) method.invoke(null, station, balloon);
            } catch (ReflectiveOperationException failure) {
                return false;
            }
        } catch (ReflectiveOperationException failure) {
            return false;
        }
    }

    /** Jade-only: write merged CCB gas view data into the accessor's server tag. */
    public static void jadeGasData(ServerLevel level, BlockPos pos, net.minecraft.nbt.CompoundTag tag) {
        if (!available()) {
            return;
        }
        try {
            Class<?> bridge = Class.forName(
                "io.github.Ling.create_vault_logistics.vault.compat.ccb.CCBGasJadeCompat");
            Method method = bridge.getMethod("appendData",
                ServerLevel.class, BlockPos.class, net.minecraft.nbt.CompoundTag.class);
            method.invoke(null, level, pos, tag);
        } catch (ReflectiveOperationException ignored) {
            // Jade or CCB Jade integration is absent; the text summary still works.
        }
    }

    public static net.minecraft.world.item.ItemStack gasVirtual(
        net.minecraft.world.item.ItemStack balloon) {
        if (!available()) {
            return net.minecraft.world.item.ItemStack.EMPTY;
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("gasVirtual",
                net.minecraft.world.item.ItemStack.class);
            return (net.minecraft.world.item.ItemStack) method.invoke(null, balloon);
        } catch (ReflectiveOperationException failure) {
            return net.minecraft.world.item.ItemStack.EMPTY;
        }
    }

    public static long gasAmount(net.minecraft.world.item.ItemStack balloon) {
        if (!available()) {
            return 0L;
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("gasAmount",
                net.minecraft.world.item.ItemStack.class);
            return (long) method.invoke(null, balloon);
        } catch (ReflectiveOperationException failure) {
            return 0L;
        }
    }

    public static boolean isGasFilterItem(net.minecraft.world.item.ItemStack stack) {
        if (!available()) {
            return false;
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("isGasFilter",
                net.minecraft.world.item.ItemStack.class);
            return (boolean) method.invoke(null, stack);
        } catch (ReflectiveOperationException failure) {
            return false;
        }
    }

    public static boolean gasFilterMatches(net.minecraft.world.item.ItemStack filter,
                                           net.minecraft.world.item.ItemStack virtualGas) {
        if (!available()) {
            return filter.isEmpty();
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("gasFilterMatches",
                net.minecraft.world.item.ItemStack.class, net.minecraft.world.item.ItemStack.class);
            return (boolean) method.invoke(null, filter, virtualGas);
        } catch (ReflectiveOperationException failure) {
            return filter.isEmpty();
        }
    }

    public static boolean selfTest(ServerLevel level, BlockPos pos) {
        if (!available()) {
            return true;
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("selfTest",
                ServerLevel.class, BlockPos.class);
            return (boolean) method.invoke(null, level, pos);
        } catch (ReflectiveOperationException failure) {
            return false;
        }
    }

    public static boolean selfTestMultiblock(ServerLevel level, BlockPos pos, long each) {
        if (!available()) {
            return true;
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("selfTestMultiblock",
                ServerLevel.class, BlockPos.class, long.class);
            return (boolean) method.invoke(null, level, pos, each);
        } catch (ReflectiveOperationException failure) {
            return false;
        }
    }

    public static boolean selfTestSplit(ServerLevel level, BlockPos pos, long each) {
        if (!available()) {
            return true;
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("selfTestSplit",
                ServerLevel.class, BlockPos.class, long.class);
            return (boolean) method.invoke(null, level, pos, each);
        } catch (ReflectiveOperationException failure) {
            return false;
        }
    }

    public static void applyAmbientPressure(VaultStorage storage, Level level, BlockPos pos) {
        if (!available()) {
            return;
        }
        try {
            Method method = Class.forName(BRIDGE).getMethod("applyAmbientPressure",
                VaultStorage.class, Level.class, BlockPos.class);
            method.invoke(null, storage, level, pos);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Could not apply CCB ambient gas pressure", failure);
        }
    }
}
