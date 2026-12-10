package io.github.Ling.create_vault_logistics.vault.compat.ccb;

import java.util.ArrayList;
import java.util.List;

import io.github.Ling.create_vault_logistics.vault.VaultFunction;
import io.github.Ling.create_vault_logistics.vault.VaultVariant;
import io.github.Ling.create_vault_logistics.vault.VaultVariants;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity;
import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;
import io.github.Ling.create_vault_logistics.vault.storage.VaultStorage;
import io.github.Ling.create_vault_logistics.vault.warehouse.GasContent;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.IItemHandler;

import io.github.Ling.create_vault_logistics.vault.inbound.InboundCheckpointBlockEntity;
import io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork;
import io.github.Ling.create_vault_logistics.vault.inbound.CheckpointAddressSettings;
import io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlock;
import io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseGasPlanner;

import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

import net.ty.createcraftedbeginning.api.gas.GasAction;
import net.ty.createcraftedbeginning.api.gas.GasCapabilities;
import net.ty.createcraftedbeginning.api.gas.GasStack;
import net.ty.createcraftedbeginning.api.gas.handler.GasHandler;
import net.ty.createcraftedbeginning.api.gas.handler.GasStorageHandler;
import net.ty.createcraftedbeginning.content.airtights.balloon.BalloonFactory;
import net.ty.createcraftedbeginning.content.airtights.balloon.BalloonItem;
import net.ty.createcraftedbeginning.content.airtights.balloon.BalloonPressureSemantics;
import net.ty.createcraftedbeginning.content.airtights.gasfilter.GasFilters;
import net.ty.createcraftedbeginning.content.airtights.gasfilter.VirtualGasItems;

/** CCB-only bridge. This class is never loaded when createcraftedbeginning is absent. */
public final class CCBGasCompat {

    private CCBGasCompat() {
    }

    public static VaultStorage createStorage(VaultVariant variant) {
        return new GasVaultStorage(variant.gasCapacityUnits());
    }

    public static VaultStorage createStorage(VaultVariant variant, long volumeLiters) {
        return new GasVaultStorage(volumeLiters);
    }

    public static void applyAmbientPressure(VaultStorage storage, Level level, BlockPos pos) {
        if (storage instanceof GasVaultStorage gas && level != null && pos != null) {
            gas.setAmbientPressure(BalloonPressureSemantics.ambientPressurePa(level, pos));
        }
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
        return gasHandler(station) != null;
    }

    /** True when this packager can create gas balloons for a stock request. */
    public static boolean supportsPackager(
        com.simibubi.create.content.logistics.packager.PackagerBlockEntity packager) {
        return packager instanceof net.ty.createcraftedbeginning.content.airtights
            .gaspackager.GasPackagerBlockEntity;
    }

    /** Whether a station's gas tanks can accept this entire balloon (one or more tanks). */
    public static boolean canAccept(WarehouseStationBlockEntity station, ItemStack balloon) {
        return canAccept(station, balloon, 0L);
    }

    /**
     * @param inFlight gas amount already on its way to this target; the new balloon must
     *                 still fit after that amount has arrived
     */
    public static boolean canAccept(WarehouseStationBlockEntity station, ItemStack balloon,
                                    long inFlight) {
        GasHandler handler = gasHandler(station);
        GasStack requested = gasOf(balloon);
        if (handler == null || requested.isEmpty()) {
            return false;
        }
        if (inFlight > 0) {
            long amount = requested.getAmount();
            long combined = amount > Long.MAX_VALUE - inFlight
                ? Long.MAX_VALUE : amount + inFlight;
            requested = requested.copyWithAmount(combined);
        }
        // Use the same FULL_ONLY pressure plan as CCB's gas packager. A plain
        // amount/capacity check misses tank pressure and per-tank type constraints.
        long pressure = net.ty.createcraftedbeginning.content.airtights.balloon
            .BalloonPressureSemantics.ambientPressurePa(
                station.getLevel(), station.getBlockPos());
        return net.ty.createcraftedbeginning.content.airtights.balloon
            .BalloonGasTransferPlan.plan(handler, requested.copy(), pressure,
                net.ty.createcraftedbeginning.content.airtights.balloon
                    .BalloonGasTransferPlan.TransferPolicy.FULL_ONLY)
            .acceptsEntireBalloon();
    }

    /**
     * Resolve the gas handler on the station's attached block. This works for both
     * our air vaults and any CCB gas container that exposes GasCapabilities.BLOCK.
     */
    public static GasHandler gasHandler(WarehouseStationBlockEntity station) {
        if (station == null || station.getLevel() == null) {
            return null;
        }
        BlockPos target = station.targetPos();
        Direction side = WarehouseStationBlock.connectedDirection(station.getBlockState());
        GasHandler handler = station.getLevel().getCapability(GasCapabilities.BLOCK, target, side);
        return handler != null
            ? handler
            : station.getLevel().getCapability(GasCapabilities.BLOCK, target, null);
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

    /** Core-safe view: virtual gas item + amount, for ledger/UI/stock ticker. */
    /** Number of real gas tanks/slots exposed by a station's target. */
    public static int gasTankCount(WarehouseStationBlockEntity station) {
        GasHandler handler = gasHandler(station);
        return handler == null ? 0 : Math.max(0, handler.getTanks());
    }

    /** Number of physically occupied gas tanks at a block position. */
    public static int gasOccupiedTanksAt(Level level, BlockPos pos) {
        if (level == null || pos == null) {
            return 0;
        }
        GasHandler handler = level.getCapability(GasCapabilities.BLOCK, pos, null);
        if (handler == null) {
            return 0;
        }
        int occupied = 0;
        for (int tank = 0; tank < handler.getTanks(); tank++) {
            if (!handler.getGasInTank(tank).isEmpty()) {
                occupied++;
            }
        }
        return occupied;
    }

    public static List<GasContent> gasVirtualContents(WarehouseStationBlockEntity station) {        List<GasContent> result = new ArrayList<>();
        GasHandler handler = gasHandler(station);
        if (handler == null) {
            return result;
        }
        List<GasStack> gases = new ArrayList<>();
        List<Long> capacities = new ArrayList<>();
        for (int tank = 0; tank < handler.getTanks(); tank++) {
            GasStack gas = handler.getGasInTank(tank);
            if (gas.isEmpty()) {
                continue;
            }
            long capacity = handler instanceof GasStorageHandler storage
                ? storage.getTankMaxAmount(tank) : 0;
            GasStack found = null;
            int index = -1;
            for (int i = 0; i < gases.size(); i++) {
                if (GasStack.isSameGasSameComponents(gases.get(i), gas)) {
                    found = gases.get(i);
                    index = i;
                    break;
                }
            }
            if (found == null) {
                gases.add(gas.copy());
                capacities.add(capacity);
            } else {
                found.grow(gas.getAmount());
                capacities.set(index, capacities.get(index) + capacity);
            }
        }
        for (int i = 0; i < gases.size(); i++) {
            GasStack gas = gases.get(i);
            ItemStack virtual = VirtualGasItems.createVirtualItem(gas.copyWithAmount(1));
            if (!virtual.isEmpty()) {
                result.add(new GasContent(virtual, gas.getAmount(), capacities.get(i)));
            }
        }
        return result;
    }

    /** Gas contents for a network packager's target container, even without a station. */
    public static List<GasContent> gasVirtualContentsAt(Level level, BlockPos pos) {
        List<GasContent> result = new ArrayList<>();
        if (level == null || pos == null) {
            return result;
        }
        GasHandler handler = level.getCapability(GasCapabilities.BLOCK, pos, null);
        if (handler == null) {
            return result;
        }
        List<GasStack> gases = new ArrayList<>();
        List<Long> capacities = new ArrayList<>();
        for (int tank = 0; tank < handler.getTanks(); tank++) {
            GasStack gas = handler.getGasInTank(tank);
            if (gas.isEmpty()) {
                continue;
            }
            long capacity = handler instanceof GasStorageHandler storage
                ? storage.getTankMaxAmount(tank) : 0;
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
        for (int i = 0; i < gases.size(); i++) {
            GasStack gas = gases.get(i);
            ItemStack virtual = VirtualGasItems.createVirtualItem(gas.copyWithAmount(1));
            if (!virtual.isEmpty()) {
                result.add(new GasContent(virtual, gas.getAmount(), capacities.get(i)));
            }
        }
        return result;
    }

    /** Build the pure planner's per-block gas tank view for every addressed air vault. */
    public static List<WarehouseGasPlanner.Station> snapshotGasStations(
        ServerLevel level, InboundCheckpointBlockEntity checkpoint, String stagingAddress) {
        List<WarehouseGasPlanner.Station> result = new ArrayList<>();
        for (String address : checkpoint.addresses()) {
            if (address.equals(stagingAddress)) {
                continue;
            }
            WarehouseStationBlockEntity station =
                InboundNetwork.station(level, checkpoint.frequency(), address);
            if (station == null || station.isRemoved()) {
                continue;
            }
            CheckpointAddressSettings settings = checkpoint.addressSettings(address);
            GasHandler handler = gasHandler(station);
            if (!settings.enabled() || !(handler instanceof GasStorageHandler storage)) {
                continue;
            }
            List<WarehouseGasPlanner.Tank> tanks = new ArrayList<>();
            for (int tank = 0; tank < storage.getTanks(); tank++) {
                GasStack gas = storage.getGasInTank(tank);
                ItemStack virtual = gas.isEmpty() ? ItemStack.EMPTY
                    : VirtualGasItems.createVirtualItem(gas.copyWithAmount(1));
                tanks.add(new WarehouseGasPlanner.Tank(
                    storage.getTankMaxAmount(tank), virtual, gas.getAmount()));
            }
            if (!tanks.isEmpty()) {
                result.add(new WarehouseGasPlanner.Station(
                    address, true, tanks, settings::acceptsGas,
                    !settings.filter().isEmpty()));
            }
        }
        return result;
    }

    public static ItemStack createGasBalloon(WarehouseStationBlockEntity station,
                                             ItemStack virtualGas, long amount,
                                             String stagingAddress, String targetAddress) {
        GasHandler handler = gasHandler(station);
        if (handler == null || virtualGas.isEmpty() || amount <= 0) {
            return ItemStack.EMPTY;
        }
        GasStack sample = VirtualGasItems.readGasSample(virtualGas);
        if (sample.isEmpty()) {
            return ItemStack.EMPTY;
        }
        GasStack drained = handler.drain(sample.copyWithAmount(amount), GasAction.EXECUTE);
        if (drained.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack balloon = BalloonFactory.create(drained, stagingAddress);
        if (balloon.isEmpty()) {
            handler.fill(drained, GasAction.EXECUTE);
            return ItemStack.EMPTY;
        }
        if (targetAddress != null && !targetAddress.isBlank()) {
            balloon.set(AllVaults.REBALANCE_TARGET.get(), targetAddress);
        }
        return balloon;
    }

    /** Selftest: prove the block's gas capability can accept a real registered gas. */
    public static boolean selfTest(ServerLevel level, net.minecraft.core.BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof GasVaultBlockEntity gas)) {
            return false;
        }
        GasHandler handler = gas.getGasHandlerForSide();
        if (handler == null || handler.getTanks() <= 0) {
            return false;
        }
        GasStack sample = null;
        for (net.ty.createcraftedbeginning.api.gas.Gas candidate
            : net.ty.createcraftedbeginning.api.gas.GasRegistries.GAS_REGISTRY) {
            if (!candidate.isEmpty()) {
                sample = new GasStack(candidate, 1000);
                break;
            }
        }
        if (sample == null) {
            return true; // registry has no gases in this environment; capability still exists
        }
        return handler.fill(sample, GasAction.EXECUTE) > 0;
    }

    /**
     * Selftest for a 1x1x2-style assembled air vault: the same gas must be able to
     * enter twice, spilling from the first block into the next when needed.
     */
    public static boolean selfTestMultiblock(ServerLevel level, BlockPos pos, long each) {
        GasHandler handler = level.getCapability(GasCapabilities.BLOCK, pos, null);
        if (handler == null || handler.getTanks() <= 0) {
            return false;
        }
        GasStack sample = null;
        for (net.ty.createcraftedbeginning.api.gas.Gas candidate
            : net.ty.createcraftedbeginning.api.gas.GasRegistries.GAS_REGISTRY) {
            if (!candidate.isEmpty()) {
                sample = new GasStack(candidate, 1);
                break;
            }
        }
        if (sample == null) {
            return true;
        }
        long first = handler.fill(sample.copyWithAmount(each), GasAction.EXECUTE);
        long second = handler.fill(sample.copyWithAmount(each), GasAction.EXECUTE);
        io.github.Ling.create_vault_logistics.CreateVaultLogistics.LOGGER.info(
            "[gas] multiblock selftest at {}: tanks={}, first={}, second={}, each={}",
            pos, handler.getTanks(), first, second, each);
        if (first != each || second != each) {
            return false;
        }

        // Also exercise the exact FULL_ONLY atomic path used by CCB's gas packager.
        long pressureFirst = net.ty.createcraftedbeginning.content.airtights.balloon
            .BalloonGasTransferPlan.plan(handler, sample.copyWithAmount(each), 100_000L,
                net.ty.createcraftedbeginning.content.airtights.balloon
                    .BalloonGasTransferPlan.TransferPolicy.FULL_ONLY)
            .execute().transferredAmount();
        long pressureSecond = net.ty.createcraftedbeginning.content.airtights.balloon
            .BalloonGasTransferPlan.plan(handler, sample.copyWithAmount(each), 100_000L,
                net.ty.createcraftedbeginning.content.airtights.balloon
                    .BalloonGasTransferPlan.TransferPolicy.FULL_ONLY)
            .execute().transferredAmount();
        io.github.Ling.create_vault_logistics.CreateVaultLogistics.LOGGER.info(
            "[gas] multiblock pressure selftest at {}: first={}, second={}",
            pos, pressureFirst, pressureSecond);
        return pressureFirst == each && pressureSecond == each;
    }

    /** 71k of B + 10k must spill into an empty third tank; gas packager uses FULL_ONLY. */
    public static boolean selfTestSplit(ServerLevel level, BlockPos pos, long each) {
        GasHandler handler = level.getCapability(GasCapabilities.BLOCK, pos, null);
        if (handler == null || handler.getTanks() < 3) {
            return false;
        }
        GasStack firstGas = null;
        GasStack secondGas = null;
        for (net.ty.createcraftedbeginning.api.gas.Gas candidate
            : net.ty.createcraftedbeginning.api.gas.GasRegistries.GAS_REGISTRY) {
            if (candidate.isEmpty()) {
                continue;
            }
            if (firstGas == null) {
                firstGas = new GasStack(candidate, 1);
            } else if (secondGas == null) {
                secondGas = new GasStack(candidate, 1);
                break;
            }
        }
        if (firstGas == null || secondGas == null) {
            return true;
        }
        long a = handler.fill(firstGas.copyWithAmount(each), GasAction.EXECUTE);
        long b = handler.fill(secondGas.copyWithAmount(71_000), GasAction.EXECUTE);
        long split = net.ty.createcraftedbeginning.content.airtights.balloon
            .BalloonGasTransferPlan.plan(handler, secondGas.copyWithAmount(each), 100_000L,
                net.ty.createcraftedbeginning.content.airtights.balloon
                    .BalloonGasTransferPlan.TransferPolicy.FULL_ONLY)
            .execute().transferredAmount();
        io.github.Ling.create_vault_logistics.CreateVaultLogistics.LOGGER.info(
            "[gas] split selftest at {}: tanks={}, a={}, b={}, split={}, each={}",
            pos, handler.getTanks(), a, b, split, each);
        return a == each && b == 71_000 && split == each;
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

    public static long gasAmount(ItemStack balloon) {
        GasStack gas = gasOf(balloon);
        return gas.isEmpty() ? 0L : gas.getAmount();
    }

    public static ItemStack gasVirtual(ItemStack balloon) {
        GasStack gas = gasOf(balloon);
        return gas.isEmpty() ? ItemStack.EMPTY
            : VirtualGasItems.createVirtualItem(gas.copyWithAmount(1));
    }

    public static boolean isGasFilter(ItemStack stack) {
        return GasFilters.isFilter(stack);
    }

    public static boolean gasFilterMatches(ItemStack filter, ItemStack virtualGas) {
        if (filter.isEmpty()) {
            return true;
        }
        if (!GasFilters.isFilter(filter) || virtualGas.isEmpty()) {
            return false;
        }
        GasStack gas = VirtualGasItems.readGasSample(virtualGas);
        return !gas.isEmpty() && GasFilters.matches(filter, gas);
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
