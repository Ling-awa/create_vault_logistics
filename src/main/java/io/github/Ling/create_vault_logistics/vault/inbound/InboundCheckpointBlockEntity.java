package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;
import java.io.IOException;
import java.nio.file.Path;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.compat.ccb.GasCompatLoader;
import io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseTask;
import io.github.Ling.create_vault_logistics.vault.warehouse.StockKey;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import net.minecraft.core.component.DataComponents;
import com.simibubi.create.content.logistics.BigItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.packager.IdentifiedInventory;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.packager.PackagingRequest;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour.RequestType;
import com.simibubi.create.content.logistics.stockTicker.PackageOrder;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.content.logistics.stockTicker.StockTickerBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;

/**
 * 鍏ュ簱妫€鏌ョ珯锛氳鍙栫浉閭讳腑杞粨搴撻噷鐨勫寘瑁癸紝鏌ヨ鍚岄鐜囩珯鐐癸紝杩愯 ShipmentPlanner銆? * P2 鍙墦鍗拌鍒掞紝涓嶇敓鎴?鍙戦€佸寘瑁广€? */
public class InboundCheckpointBlockEntity extends StockTickerBlockEntity {

    private UUID frequency;
    private Direction targetDirection;
    private final ReservationLedger reservations = new ReservationLedger();
    private final Map<String, CheckpointAddressSettings> addressConfigs = new LinkedHashMap<>();
    private final List<String> clientStations = new ArrayList<>();
    private List<BigItemStack> clientStockEntries = new ArrayList<>();

    private int sortArrivalLower;
    private int sortArrivalUpper;
    private int sortPackagesLower;
    private int sortPackagesUpper;
    private int sortGroupsLower;
    private int sortGroupsUpper;
    private long arrivalStart;
    private long sortRetryAt;

    /** Last task settings, persisted so the task screen does not reset every time. */
    private int taskSturdyThreshold = WarehouseTask.DEFAULT_STURDY_THRESHOLD;
    private int taskBrassThreshold = WarehouseTask.DEFAULT_BRASS_THRESHOLD;
    private int taskMaxInFlight = WarehouseTask.DEFAULT_MAX_IN_FLIGHT;

    /** Why the last dispatch could not move something (persisted across restarts). */
    private String lastFailure = "";
    private long lastFailureAt;

    /** Fluid packages queued to a target but not unpacked yet. */
    private final FluidReservations fluidReservations = new FluidReservations();
    /** Gas balloons forwarded to a target but not unpacked yet. */
    private final GasReservations gasReservations = new GasReservations();
    /** Packages moved by the last dispatch call; lets the task executor detect progress. */
    private int lastDispatchSent;
    /** 整理任务的中转仓库地址；空表示未配置。 */
    private String stagingAddress = "";
    /** Active diagnostic file name under logs/create_vault_logistics/inbound/. */
    private String logFileName = "";

    public InboundCheckpointBlockEntity(BlockPos pos, BlockState state) {
        super(AllVaults.INBOUND_CHECKPOINT_BE.get(), pos, state);
    }

    public UUID frequency() {
        return frequency;
    }

    /** P5 GUI/鍛戒护浼氳皟鐢紱P4 榛樿 priority=0銆乵axWorkers=1銆乫ilter 绌恒€?*/
    public void setAddressSettings(String address, CheckpointAddressSettings settings) {
        if (address == null || address.isBlank() || settings == null) {
            return;
        }
        addressConfigs.put(address, settings);
        log("CONFIG", "address=" + address + " priority=" + settings.priority()
            + " maxWorkers=" + settings.maxWorkers() + " enabled=" + settings.enabled()
            + " order=" + settings.order() + " filter="
            + (settings.filter().isEmpty() ? "<none>" : settings.filter().getHoverName().getString()));
        setChanged();
    }

    public CheckpointAddressSettings addressSettings(String address) {
        return addressConfigs.getOrDefault(address, CheckpointAddressSettings.defaults(0));
    }

    /** 瀹㈡埛绔?鏈嶅姟绔兘鑳借锛涙湇鍔＄瀹炴椂浠庣綉缁滃彇锛屽鎴风鐢ㄥ悓姝ヨ繃鏉ョ殑鍦板潃鍒楄〃銆?*/
    public List<String> addresses() {
        if (level == null || level.isClientSide) {
            return List.copyOf(clientStations);
        }
        List<String> result = new ArrayList<>();
        java.util.LinkedHashSet<String> seen = new java.util.LinkedHashSet<>();
        for (WarehouseStationBlockEntity station : InboundNetwork.stations(level, frequency)) {
            if (!station.address().isBlank() && !station.address().equals(stagingAddress)
                && seen.add(station.address())) {
                result.add(station.address());
            }
        }
        result.sort(Comparator.comparingInt(this::orderOf).thenComparing(String::compareTo));
        return result;
    }

    private int orderOf(String address) {
        CheckpointAddressSettings settings = addressConfigs.get(address);
        return settings == null ? Integer.MAX_VALUE : settings.order();
    }

    public void moveAddress(String address, int delta) {
        List<String> ordered = new ArrayList<>(addresses());
        int index = ordered.indexOf(address);
        if (index < 0) {
            return;
        }
        int next = Math.max(0, Math.min(ordered.size() - 1, index + delta));
        if (next == index) {
            return;
        }
        ordered.remove(index);
        ordered.add(next, address);
        for (int i = 0; i < ordered.size(); i++) {
            String current = ordered.get(i);
            CheckpointAddressSettings old = addressSettings(current);
            addressConfigs.put(current,
                new CheckpointAddressSettings(old.priority(), old.maxWorkers(), old.filter(), old.enabled(), i));
        }
        sync();
    }

    public void setFilter(String address, ItemStack filter) {
        CheckpointAddressSettings old = addressSettings(address);
        addressConfigs.put(address, new CheckpointAddressSettings(
            old.priority(), old.maxWorkers(), filter, old.enabled(), old.order()));
        log("CONFIG", "filter address=" + address + " -> "
            + (filter == null || filter.isEmpty() ? "<none>" : filter.getHoverName().getString()));
        sync();
    }

    public void setSortingSettings(int arrivalLower, int arrivalUpper,
                                 int packagesLower, int packagesUpper,
                                 int groupsLower, int groupsUpper) {
        sortArrivalLower = Math.max(0, arrivalLower);
        sortArrivalUpper = arrivalUpper <= 0 ? 0 : Math.max(sortArrivalLower, arrivalUpper);
        sortPackagesLower = Math.max(0, packagesLower);
        sortPackagesUpper = packagesUpper <= 0 ? 0 : Math.max(sortPackagesLower, packagesUpper);
        sortGroupsLower = Math.max(0, groupsLower);
        sortGroupsUpper = groupsUpper <= 0 ? 0 : Math.max(sortGroupsLower, groupsUpper);
        sortRetryAt = 0;
        log("CONFIG", "sorting arrival=" + sortArrivalLower + ".." + sortArrivalUpper
            + " packages=" + sortPackagesLower + ".." + sortPackagesUpper
            + " groups=" + sortGroupsLower + ".." + sortGroupsUpper);
        setChanged();
    }

    public int sortArrivalLower() { return sortArrivalLower; }
    public int sortArrivalUpper() { return sortArrivalUpper; }
    public int sortPackagesLower() { return sortPackagesLower; }
    public int sortPackagesUpper() { return sortPackagesUpper; }
    public int sortGroupsLower() { return sortGroupsLower; }
    public int sortGroupsUpper() { return sortGroupsUpper; }

    public int taskSturdyThreshold() { return taskSturdyThreshold; }
    public int taskBrassThreshold() { return taskBrassThreshold; }
    public int taskMaxInFlight() { return taskMaxInFlight; }

    /** Remember the task-screen values so reopening it shows the last used numbers. */
    public void setTaskDefaults(int sturdyThreshold, int brassThreshold, int maxInFlight) {
        taskSturdyThreshold = Math.max(-1, sturdyThreshold);
        taskBrassThreshold = Math.max(-1, brassThreshold);
        taskMaxInFlight = Math.max(1,
            Math.min(WarehouseTask.MAX_IN_FLIGHT_LIMIT, maxInFlight));
        log("CONFIG", "task defaults sturdy=" + taskSturdyThreshold
            + " brass=" + taskBrassThreshold + " inFlight=" + taskMaxInFlight);
        setChanged();
    }

    public String stagingAddress() {
        return stagingAddress;
    }

    /**
     * 手动设置整理任务的中转地址。
     *
     * <p>staging 是**包裹路由地址**，不要求它是仓库站点：可以直接填 Frogport、锁链端口或其他
     * 包裹接收端的地址。真正能否送达由发送时的 Create 物流网络决定。
     *
     * <p>空字符串表示清除。这里只做格式清理（去空白、去 # 前缀、限长），不检查地址是否存在。
     *
     * @return 原值未变化时也返回 true
     */
    public boolean setStagingAddress(String next) {
        String trimmed = next == null ? "" : next.trim();
        if (trimmed.startsWith("#")) {
            trimmed = trimmed.substring(1).trim();
        }
        if (trimmed.length() > 64) {
            trimmed = trimmed.substring(0, 64);
        }
        if (trimmed.equals(stagingAddress)) {
            return true;
        }
        String previous = stagingAddress;
        stagingAddress = trimmed;
        if (level instanceof ServerLevel serverLevel && frequency != null) {
            if (!previous.isBlank()) {
                InboundNetwork.unregisterStagingAddress(serverLevel, frequency, previous);
            }
            if (!stagingAddress.isBlank()) {
                InboundNetwork.registerStagingAddress(serverLevel, frequency, stagingAddress);
            }
        }
        log("CONFIG", "staging '" + previous + "' -> '" + stagingAddress + "'");
        sync();
        return true;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel && frequency != null && !stagingAddress.isBlank()) {
            InboundNetwork.registerStagingAddress(serverLevel, frequency, stagingAddress);
        }
    }

    public void sync() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    /**
     * Like Create's Stock Ticker categories, address filters are stored as real
     * ItemStacks in the block entity (one per address), not in a container. Drop them
     * when the checkpoint is broken so they behave like physical filter slots.
     */
    @Override
    public void destroy() {
        if (level != null && !level.isClientSide) {
            if (level instanceof ServerLevel serverLevel && frequency != null
                && !stagingAddress.isBlank()) {
                InboundNetwork.unregisterStagingAddress(serverLevel, frequency, stagingAddress);
            }
            for (CheckpointAddressSettings settings : addressConfigs.values()) {
                ItemStack filter = settings.filter();
                if (filter.isEmpty()) {
                    continue;
                }
                net.minecraft.world.Containers.dropItemStack(level,
                    worldPosition.getX() + 0.5, worldPosition.getY() + 0.5,
                    worldPosition.getZ() + 0.5, filter.copy());
            }
        }
        super.destroy();
    }

    private Direction inputDirection() {
        // The open/button side is FACING; the flat back is opposite.
        return getBlockState().getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING)
            .getOpposite();
    }

    private IItemHandler targetHandler() {
        if (level == null || level.isClientSide) {
            return null;
        }
        return handlerAt(inputDirection());
    }

    private IItemHandler inputHandler() {
        return targetHandler();
    }

    /**
     * 发送端口：贴在检查站背面那个容器（多方块保险库算整个多方块）上的普通打包机。
     * 不再需要单独的方块或频率注册表，扫描范围就是这一个容器的表面。
     */
    public List<PackagerBlockEntity> sendPorts() {
        if (level == null || level.isClientSide) {
            return List.of();
        }
        List<PackagerBlockEntity> attached = SendPorts.find(level, stagingAnchor());
        attached.removeIf(port -> !SendPorts.isUsable(port));
        return attached;
    }

    /** 贴在容器上、但接了库存链接或被红石通电的打包机数量，诊断里提示玩家去掉。 */
    public int skippedSendPorts() {
        if (level == null || level.isClientSide) {
            return 0;
        }
        int skipped = 0;
        for (PackagerBlockEntity port : SendPorts.find(level, stagingAnchor())) {
            if (!SendPorts.isUsable(port)) {
                skipped++;
            }
        }
        return skipped;
    }

    private BlockPos stagingAnchor() {
        return worldPosition.relative(inputDirection());
    }

    /** 分拣仓库：地址等于检查站 staging 地址的站点。它们不是存储仓库。 */
    public List<WarehouseStationBlockEntity> stagingWarehouses() {
        if (level == null || level.isClientSide || frequency == null || stagingAddress.isBlank()) {
            return List.of();
        }
        List<WarehouseStationBlockEntity> result = new ArrayList<>();
        for (WarehouseStationBlockEntity station
            : InboundNetwork.stagingStations(level, frequency, stagingAddress)) {
            if (station != null && !station.isRemoved()) {
                result.add(station);
            }
        }
        return result;
    }

    /** 除检查站背后容器之外的分拣仓库来源；每个仓库自带自己的打包机。 */
    private List<StagingSource> stagingWarehouseSources() {
        if (level == null || level.isClientSide) {
            return List.of();
        }
        List<StagingSource> sources = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        for (WarehouseStationBlockEntity station : stagingWarehouses()) {
            BlockPos pos = station.targetPos();
            if (!seen.add(pos)) {
                continue;
            }
            IItemHandler handler = station.itemHandler();
            if (handler == null) {
                continue;
            }
            List<PackagerBlockEntity> ports = SendPorts.find(level, pos);
            ports.removeIf(port -> !SendPorts.isUsable(port));
            sources.add(new StagingSource(pos, handler, ports));
        }
        return sources;
    }

    /** 所有输入来源：检查站背后的容器 + 每个分拣仓库。 */
    private List<IItemHandler> inputHandlers() {
        List<IItemHandler> handlers = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        IItemHandler back = inputHandler();
        if (back != null && seen.add(stagingAnchor())) {
            handlers.add(back);
        }
        for (StagingSource source : stagingWarehouseSources()) {
            if (seen.add(source.container())) {
                handlers.add(source.handler());
            }
        }
        return handlers;
    }

    private record StagingSource(BlockPos container, IItemHandler handler,
                                 List<PackagerBlockEntity> ports) {
    }

    private IItemHandler handlerAt(Direction direction) {
        if (level == null) {
            return null;
        }
        BlockPos target = worldPosition.relative(direction);
        // Our vault exposes a combined controller handler directly. Prefer it over
        // the capability cache, which can be stale right after a multiblock reforms.
        if (level.getBlockEntity(target) instanceof VaultBlockEntity vault) {
            IItemHandler direct = vault.getItemHandlerForSide();
            if (direct != null) {
                return direct;
            }
        }
        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, target, direction.getOpposite());
        if (handler == null) {
            handler = level.getCapability(Capabilities.ItemHandler.BLOCK, target, null);
        }
        if (handler == null && level.getBlockEntity(target) instanceof Container container) {
            handler = new InvWrapper(container);
        }
        return handler;
    }

    /** 读取输入：包裹内容 + 直接放在中间仓库里的散装物品。 */
    public List<ItemStack> readIncoming() {
        InputSnapshot snapshot = readInput();
        return snapshot.incoming();
    }

    /** 整理任务执行器用：中转仓（含分拣仓库）里是否还有待分拣的东西。 */
    public boolean hasStagingWork() {
        for (IItemHandler handler : inputHandlers()) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                if (!handler.getStackInSlot(slot).isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** True when staging still has item contents (not only a gas/fluid package). */
    public boolean hasItemStagingWork() {
        return !readInput().incoming().isEmpty();
    }

    /** Packages moved by the last {@link #dispatch(Player)}; 0 means no progress. */
    public int lastDispatchSent() {
        return lastDispatchSent;
    }

    public String lastFailure() {
        return lastFailure;
    }

    public String logFileName() {
        return logFileName;
    }

    public boolean isLogging() {
        return level instanceof ServerLevel server
            && CheckpointLogManager.isActive(server, worldPosition);
    }

    /** Start a fresh diagnostic file and persist its name for restart resume. */
    public String startLogging() throws IOException {
        if (!(level instanceof ServerLevel server)) {
            throw new IOException("checkpoint level is not loaded");
        }
        logFileName = CheckpointLogManager.start(server, this);
        setChanged();
        return logFileName;
    }

    public void stopLogging() {
        if (level instanceof ServerLevel server) {
            CheckpointLogManager.stop(server, worldPosition);
        }
        if (!logFileName.isBlank()) {
            logFileName = "";
            setChanged();
        }
    }

    public String loggingStatus() {
        if (!(level instanceof ServerLevel server)) {
            return "logging=unavailable";
        }
        if (!isLogging() && !logFileName.isBlank()) {
            CheckpointLogManager.resume(server, this, logFileName);
        }
        if (!isLogging()) {
            return "logging=off file=" + (logFileName.isBlank() ? "<none>" : logFileName);
        }
        Path file = CheckpointLogManager.currentFile(server, worldPosition);
        return "logging=on file=" + file
            + " lines=" + CheckpointLogManager.lineCount(server, worldPosition);
    }

    /** Central hook for all checkpoint/rebalance events; no-op unless logging is active. */
    public void log(String category, String message) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        if (!logFileName.isBlank() && !CheckpointLogManager.isActive(server, worldPosition)) {
            CheckpointLogManager.resume(server, this, logFileName);
        }
        CheckpointLogManager.log(server, worldPosition, category, message);
    }

    /**
     * Forward gas balloons in normal-first order. Rebalance balloons are only allowed
     * when no normal inbound work is waiting, matching the item/fluid gate.
     */
    private TypeDispatch dispatchGasPackages(boolean includeRebalance) {
        if (level == null || level.isClientSide || !GasCompatLoader.available()) {
            return TypeDispatch.NONE;
        }
        IItemHandler transit = inputHandler();
        if (transit == null) {
            return TypeDispatch.NONE;
        }
        long now = level.getGameTime();
        List<ItemStack> candidates = new ArrayList<>();
        for (int slot = 0; slot < transit.getSlots(); slot++) {
            ItemStack box = transit.getStackInSlot(slot);
            if (!GasCompatLoader.isGasBalloon(box)) {
                continue;
            }
            if (!includeRebalance && packageHasRebalanceTarget(box)) {
                continue;
            }
            candidates.add(box.copy());
        }
        if (candidates.isEmpty()) {
            return TypeDispatch.NONE;
        }
        log("GAS", "staging balloons=" + candidates.size());
        List<PackagerBlockEntity> ports = sendPorts();
        if (ports.isEmpty()) {
            fail("no send ports: no plain packager on the staging container");
            return TypeDispatch.NONE;
        }
        // Stable sort: normal inbound is always attempted before rebalance work.
        candidates.sort(Comparator.comparingInt(
            candidate -> packageHasRebalanceTarget(candidate) ? 1 : 0));

        int sent = 0;
        for (ItemStack candidate : candidates) {
            int slot = findGasSlot(transit, candidate);
            if (slot < 0) {
                continue;
            }
            ItemStack balloon = transit.getStackInSlot(slot).copy();
            WarehouseStationBlockEntity target = gasTargetFor(balloon);
            if (target == null) {
                ItemStack virtualGas = GasCompatLoader.gasVirtual(balloon);
                String gasName = virtualGas.isEmpty() ? "?"
                    : virtualGas.getHoverName().getString();
                fail("no gas target accepted " + gasName);
                continue;
            }
            PackagerBlockEntity port = ports.stream()
                .filter(candidatePort -> SendPorts.canAccept(candidatePort, target.address()))
                .findFirst().orElse(null);
            if (port == null) {
                fail("no gas send port for " + target.address());
                continue;
            }
            if (!SendPorts.enqueuePackage(port, target.address(), balloon)) {
                fail("gas send port enqueue failed for " + target.address());
                continue;
            }
            // Enqueue first, then consume the staging balloon; if extraction fails,
            // rollback the queued copy so a retry cannot duplicate the gas.
            if (transit.extractItem(slot, 1, false).isEmpty()) {
                fail("could not extract gas balloon at slot " + slot);
                SendPorts.rollback(port, 1);
                continue;
            }
            sent++;
            // Reserve from the copied balloon: extracting the live slot may shrink it.
            reserveGas(target, balloon, now);
            log("GAS", "sent target=" + target.address()
                + " balloon=" + describeStacks(List.of(balloon)));
            CreateVaultLogistics.LOGGER.info(
                "[gas] checkpoint {} forwarded a balloon to {}", worldPosition,
                target.address());
        }
        log("GAS", "done sent=" + sent);
        return new TypeDispatch(sent);
    }

    /** Slots shift after an extraction, so match by value instead of a stale index. */
    private int findGasSlot(IItemHandler transit, ItemStack wanted) {
        for (int slot = 0; slot < transit.getSlots(); slot++) {
            ItemStack live = transit.getStackInSlot(slot);
            if (GasCompatLoader.isGasBalloon(live)
                && ItemStack.isSameItemSameComponents(live, wanted)) {
                return slot;
            }
        }
        return -1;
    }

    private void reserveGas(WarehouseStationBlockEntity target, ItemStack balloon, long now) {
        ItemStack gas = GasCompatLoader.gasVirtual(balloon);
        long amount = GasCompatLoader.gasAmount(balloon);
        if (gas.isEmpty() || amount <= 0) {
            return;
        }
        gasReservations.reserve(target.address(), gas, amount, gasCurrent(target, gas), now);
        log("RESERVE", "gas target=" + target.address() + " "
            + gas.getHoverName().getString() + " " + amount + " GU");
        setChanged();
    }

    private WarehouseStationBlockEntity gasTargetFor(ItemStack balloon) {
        ItemStack virtualGas = GasCompatLoader.gasVirtual(balloon);
        String hint = balloon.get(AllVaults.REBALANCE_TARGET.get());
        if (hint != null && !hint.isBlank()) {
            if (hint.equals(stagingAddress)) {
                return null;
            }
            WarehouseStationBlockEntity hinted =
                InboundNetwork.station(level, frequency, hint);
            if (hinted != null && GasCompatLoader.isGasStation(hinted)
                && addressSettings(hint).acceptsGas(virtualGas)
                && gasTargetAccepts(hinted, balloon)) {
                return hinted;
            }
            // A task's target hint is authoritative; never silently reroute it.
            return null;
        }
        String address = PackageItem.getAddress(balloon);
        if (!address.isBlank() && !address.equals(stagingAddress)) {
            WarehouseStationBlockEntity addressed =
                InboundNetwork.station(level, frequency, address);
            if (addressed != null && GasCompatLoader.isGasStation(addressed)
                && addressSettings(address).acceptsGas(virtualGas)
                && gasTargetAccepts(addressed, balloon)) {
                return addressed;
            }
        }
        WarehouseStationBlockEntity fallback = null;
        for (String candidate : addresses()) {
            if (candidate.equals(stagingAddress)) {
                continue;
            }
            WarehouseStationBlockEntity station =
                InboundNetwork.station(level, frequency, candidate);
            if (station != null && GasCompatLoader.isGasStation(station)
                && addressSettings(candidate).acceptsGas(virtualGas)
                && gasTargetAccepts(station, balloon)) {
                if (gasCurrent(station, virtualGas) > 0) {
                    return station;
                }
                if (fallback == null) {
                    fallback = station;
                }
            }
        }
        return fallback;
    }

    /**
     * A gas vault with N blocks has N type slots. Per-balloon capacity checks alone let
     * several different gases claim the same empty tanks before any package arrives;
     * reserve both the type and the in-flight amount until the target actually changes.
     * Occupied slots are counted physically, so two blocks holding the same gas are two
     * occupied slots rather than one.
     */
    private boolean gasTargetAccepts(WarehouseStationBlockEntity station, ItemStack balloon) {
        ItemStack gas = GasCompatLoader.gasVirtual(balloon);
        if (gas.isEmpty()) {
            return false;
        }
        long now = level.getGameTime();
        long current = gasCurrent(station, gas);
        long inFlight = gasReservations.outstanding(station.address(), gas, current, now);
        if (gasReservations.consumeChanged()) {
            setChanged();
        }
        if (!GasCompatLoader.canAccept(station, balloon, inFlight)) {
            return false;
        }
        int tankCount = GasCompatLoader.gasTankCount(station);
        if (tankCount <= 0) {
            return true;
        }
        // Count occupied physical slots, not distinct gas types: two blocks holding the
        // same gas occupy two slots and must not leave a third new gas thinking it has
        // a free block.
        int occupiedTanks = GasCompatLoader.gasOccupiedTanksAt(level, station.targetPos());
        List<ItemStack> installed = new ArrayList<>();
        for (var content : GasCompatLoader.gasVirtualContents(station)) {
            installed.add(content.stack());
        }
        List<ItemStack> reserved = gasReservations.types(
            station.address(), key -> gasCurrent(station, key), now);
        if (gasReservations.consumeChanged()) {
            setChanged();
        }
        return GasReservations.acceptsType(tankCount, occupiedTanks, installed, reserved, gas);
    }

    private long gasCurrent(WarehouseStationBlockEntity station, ItemStack gas) {
        long total = 0;
        for (var content : GasCompatLoader.gasVirtualContents(station)) {
            if (ItemStack.isSameItemSameComponents(content.stack(), gas)) {
                total += content.amount();
            }
        }
        return total;
    }

    private record TypeDispatch(int sentCount) {
        private static final TypeDispatch NONE = new TypeDispatch(0);
    }

    public boolean hasNormalStagingWork() {
        for (IItemHandler handler : inputHandlers()) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                ItemStack stack = handler.getStackInSlot(slot);
                if (stack.isEmpty()) {
                    continue;
                }
                if (PackageItem.isPackage(stack)) {
                    if (!packageHasRebalanceTarget(stack)) {
                        return true;
                    }
                } else if (!stack.has(AllVaults.REBALANCE_TARGET.get())) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean hasRebalanceStagingWork() {
        for (IItemHandler handler : inputHandlers()) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                ItemStack stack = handler.getStackInSlot(slot);
                if (stack.isEmpty()) {
                    continue;
                }
                if (PackageItem.isPackage(stack)) {
                    if (packageHasRebalanceTarget(stack)) {
                        return true;
                    }
                } else if (stack.has(AllVaults.REBALANCE_TARGET.get())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean packageHasRebalanceTarget(ItemStack box) {
        if (box.isEmpty() || !PackageItem.isPackage(box)) {
            return false;
        }
        if (box.has(AllVaults.REBALANCE_TARGET.get())) {
            return true;
        }
        ItemStackHandler contents = PackageItem.getContents(box);
        for (int slot = 0; slot < contents.getSlots(); slot++) {
            if (contents.getStackInSlot(slot).has(AllVaults.REBALANCE_TARGET.get())) {
                return true;
            }
        }
        return false;
    }

    private InputSnapshot readInput() {
        return readInput(true);
    }

    /** 所有来源的合并快照：阈值判断、诊断、任务执行器共用。 */
    private InputSnapshot readInput(boolean includeRebalance) {
        List<ItemStack> packages = new ArrayList<>();
        List<ItemStack> loose = new ArrayList<>();
        List<ItemStack> fluidPackages = new ArrayList<>();
        List<ItemStack> incoming = new ArrayList<>();
        for (IItemHandler handler : inputHandlers()) {
            InputSnapshot part = readInput(handler, includeRebalance);
            packages.addAll(part.packages());
            loose.addAll(part.loose());
            fluidPackages.addAll(part.fluidPackages());
            incoming.addAll(part.incoming());
        }
        return new InputSnapshot(List.copyOf(packages), List.copyOf(loose),
            List.copyOf(fluidPackages), List.copyOf(incoming));
    }

    /** 单个来源的快照；分拣按来源分别规划，不混装。 */
    private InputSnapshot readInput(IItemHandler handler, boolean includeRebalance) {
        List<ItemStack> packages = new ArrayList<>();
        List<ItemStack> loose = new ArrayList<>();
        List<ItemStack> fluidPackages = new ArrayList<>();
        List<ItemStack> incoming = new ArrayList<>();
        if (handler == null) {
            return new InputSnapshot(List.copyOf(packages), List.copyOf(loose),
                List.copyOf(fluidPackages), List.copyOf(incoming));
        }
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (PackageItem.isPackage(stack)) {
                if (!includeRebalance && packageHasRebalanceTarget(stack)) {
                    continue;
                }
                packages.add(stack);
                if (GasCompatLoader.isGasBalloon(stack)) {
                    // The gas path forwards the whole balloon; its item contents (if any)
                    // must not also be planned as ordinary items or they would duplicate.
                    continue;
                }
                if (FluidPackageCompat.hasResources(stack)) {
                    // Pure fluid packages have no ordinary contents. A mixed package is
                    // normalized before dispatch; if one still gets here, never feed its
                    // ordinary contents to the item planner or the fluid resource would
                    // be dropped when the item path repacks it.
                    fluidPackages.add(stack);
                    continue;
                }
                ItemStackHandler contents = PackageItem.getContents(stack);
                for (int contentSlot = 0; contentSlot < contents.getSlots(); contentSlot++) {
                    ItemStack item = contents.getStackInSlot(contentSlot);
                    if (!item.isEmpty()) {
                        incoming.add(item.copy());
                    }
                }
            } else {
                if (!includeRebalance && stack.has(AllVaults.REBALANCE_TARGET.get())) {
                    continue;
                }
                loose.add(stack.copy());
                incoming.add(stack.copy());
            }
        }
        return new InputSnapshot(List.copyOf(packages), List.copyOf(loose),
            List.copyOf(fluidPackages), List.copyOf(incoming));
    }

    private record InputSnapshot(List<ItemStack> packages, List<ItemStack> loose,
                                 List<ItemStack> fluidPackages, List<ItemStack> incoming) {
    }

    private List<ItemStack> readPackages(IItemHandler handler) {
        List<ItemStack> packages = new ArrayList<>();
        if (handler == null) {
            return packages;
        }
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack box = handler.getStackInSlot(slot);
            if (PackageItem.isPackage(box)) {
                packages.add(box);
            }
        }
        return packages;
    }

    private int countGroups(InputSnapshot input) {
        // A loose stack occupies one "package" and counts as one group by itself.
        int groups = input.loose().size() + input.fluidPackages().size();
        List<ItemStack> totals = new ArrayList<>();
        for (ItemStack box : input.packages()) {
            // Fluid packages already count as one group; gas balloons are forwarded
            // whole. Neither contributes item groups to the checkpoint threshold.
            if (FluidPackageCompat.hasResources(box) || GasCompatLoader.isGasBalloon(box)) {
                continue;
            }
            ItemStackHandler contents = PackageItem.getContents(box);
            for (int slot = 0; slot < contents.getSlots(); slot++) {
                ItemStack stack = contents.getStackInSlot(slot);
                if (stack.isEmpty()) {
                    continue;
                }
                ItemStack found = null;
                for (ItemStack total : totals) {
                    if (ItemStack.isSameItemSameComponents(total, stack)) {
                        found = total;
                        break;
                    }
                }
                if (found == null) {
                    totals.add(stack.copyWithCount(stack.getCount()));
                } else {
                    found.grow(stack.getCount());
                }
            }
        }
        for (ItemStack total : totals) {
            int max = Math.max(1, total.getMaxStackSize());
            groups += (total.getCount() + max - 1) / max;
        }
        return groups;
    }

    private boolean shouldSort(long age, int packages, int groups) {
        boolean anyLower = sortArrivalLower > 0 || sortPackagesLower > 0 || sortGroupsLower > 0;
        boolean anyUpper = sortArrivalUpper > 0 || sortPackagesUpper > 0 || sortGroupsUpper > 0;
        if (!anyLower && !anyUpper) {
            return false;
        }
        if ((sortArrivalUpper > 0 && age >= sortArrivalUpper)
            || (sortPackagesUpper > 0 && packages >= sortPackagesUpper)
            || (sortGroupsUpper > 0 && groups >= sortGroupsUpper)) {
            return true;
        }
        if (!anyLower) {
            return false;
        }
        return (sortArrivalLower == 0 || age >= sortArrivalLower)
            && (sortPackagesLower == 0 || packages >= sortPackagesLower)
            && (sortGroupsLower == 0 || groups >= sortGroupsLower);
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide || level.getGameTime() % 20 != 0) {
            return;
        }
        IItemHandler transit = inputHandler();
        if (transit == null) {
            return;
        }
        InputSnapshot input = readInput();
        long now = level.getGameTime();
        if (input.incoming().isEmpty() && input.fluidPackages().isEmpty()) {
            // A gas-only staging still has real work even though the balloon has no
            // item contents and is not a fluid package. Forward it directly instead of
            // falling through the item/fluid sort thresholds.
            boolean gasOnly = input.packages().stream()
                .anyMatch(GasCompatLoader::isGasBalloon);
            if (gasOnly) {
                try {
                    dispatch(null);
                } catch (RuntimeException failure) {
                    CreateVaultLogistics.LOGGER.error(
                        "[inbound] gas-only dispatch failed at {}; keeping staging contents",
                        worldPosition, failure);
                    log("ERROR", "gas-only dispatch exception: " + failure);
                }
            }
            arrivalStart = 0;
            return;
        }
        if (arrivalStart <= 0) {
            arrivalStart = now;
        }
        int packageUnits = input.packages().size() + input.loose().size();
        int groups = countGroups(input);
        long age = Math.max(0, now - arrivalStart);
        if (!shouldSort(age, packageUnits, groups) || now < sortRetryAt) {
            return;
        }
        try {
            if (dispatch(null)) {
                arrivalStart = 0;
                sortRetryAt = 0;
            } else {
                sortRetryAt = now + 100;
            }
        } catch (RuntimeException failure) {
            // A malformed staging package must not take the whole server down.
            CreateVaultLogistics.LOGGER.error(
                "[inbound] dispatch failed at {}; keeping staging contents for retry",
                worldPosition, failure);
            log("ERROR", "dispatch exception: " + failure);
            sortRetryAt = now + 200;
        }
    }

    public void printPlan(Player player) {
        if (level == null || level.isClientSide) {
            return;
        }
        ShipmentPlan plan = buildPlan(player);
        if (plan == null) {
            return;
        }
        message(player, Component.translatable(
            "create_vault_logistics.checkpoint.plan_header", plan.packageCount()), false);
        for (var entry : plan.packagesByAddress().entrySet()) {
            for (ShipmentPlan.PackagePlan pkg : entry.getValue()) {
                StringBuilder line = new StringBuilder(entry.getKey()).append(": ");
                for (ItemStack stack : pkg.contents()) {
                    line.append(stack.getHoverName().getString())
                        .append(" x").append(stack.getCount()).append("  ");
                }
                message(player, Component.literal(line.toString()), false);
            }
        }
        if (!plan.unassigned().isEmpty()) {
            message(player, Component.translatable(
                "create_vault_logistics.checkpoint.unassigned", plan.unassigned().size()), false);
        }
    }

    private TypeDispatch dispatchFluidPackages(boolean includeRebalance) {
        if (level == null || level.isClientSide || frequency == null) {
            return TypeDispatch.NONE;
        }
        IItemHandler transit = inputHandler();
        if (transit == null) {
            return TypeDispatch.NONE;
        }
        long now = level.getGameTime();

        // Snapshot eligible source packages as copies; slots shift as packages are
        // consumed, so each copy is matched back to a live slot by value.
        List<ItemStack> sources = new ArrayList<>();
        for (int slot = 0; slot < transit.getSlots(); slot++) {
            ItemStack box = transit.getStackInSlot(slot);
            if (!PackageItem.isPackage(box) || !FluidPackageCompat.hasResources(box)) {
                continue;
            }
            if (!includeRebalance && packageHasRebalanceTarget(box)) {
                continue;
            }
            // A mixed package is split before dispatch. If splitting failed, leave it
            // alone: consuming it here would drop its ordinary item contents.
            if (FluidPackageCompat.isMixed(box)) {
                fail("mixed fluid+item package could not be split");
                continue;
            }
            if (FluidPackageCompat.contents(box).isEmpty()) {
                fail("fluid package has no readable resource contents");
                continue;
            }
            sources.add(box.copy());
        }
        if (sources.isEmpty()) {
            return TypeDispatch.NONE;
        }
        log("FLUID", "staging packages=" + sources.size());
        List<PackagerBlockEntity> ports = sendPorts();
        if (ports.isEmpty()) {
            fail("no send ports: no plain packager on the staging container");
            return TypeDispatch.NONE;
        }

        Map<String, FluidTargetCapacity> targets = new LinkedHashMap<>();
        int sentPackages = 0;

        // Per source package: either the whole package fits and is sent, or it stays in
        // staging. One fluid without space must not hold back another fluid that fits.
        for (ItemStack source : sources) {
            int slot = findFluidPackageSlot(transit, source);
            if (slot < 0) {
                continue;
            }
            ItemStack box = transit.getStackInSlot(slot).copy();
            List<FluidStack> fluids = FluidPackageCompat.contents(box);
            if (fluids.isEmpty()) {
                continue;
            }

            // Try the package against a copy of the capacity state. A package that
            // cannot be fully placed must not leave its partial claim behind.
            Map<String, FluidTargetCapacity> trial = copyFluidTargets(targets);
            List<FluidChunk> chunks = new ArrayList<>();
            if (!allocateFluidPackage(box, fluids, trial, chunks, now) || chunks.isEmpty()) {
                FluidStack first = fluids.get(0);
                fail("fluid " + first.getHoverName().getString() + " x"
                    + first.getAmount() + "mB has no target capacity/filter");
                continue;
            }

            Map<PackagerBlockEntity, Integer> enqueued = new HashMap<>();
            boolean queued = true;
            for (FluidChunk chunk : chunks) {
                PackagerBlockEntity port = ports.stream()
                    .filter(candidate -> SendPorts.canAccept(candidate, chunk.address()))
                    .findFirst().orElse(null);
                if (port == null) {
                    fail("no send port room for fluid -> " + chunk.address());
                    queued = false;
                    break;
                }
                ItemStack output = FluidPackageCompat.createPackage(chunk.fluid());
                if (output.isEmpty() || !SendPorts.enqueuePackage(port, chunk.address(), output)) {
                    fail("fluid package creation/enqueue failed for " + chunk.address());
                    queued = false;
                    break;
                }
                enqueued.merge(port, 1, Integer::sum);
            }
            if (!queued) {
                enqueued.forEach(SendPorts::rollback);
                continue;
            }

            ItemStack extracted = transit.extractItem(slot, 1, false);
            if (extracted.isEmpty()) {
                fail("could not extract fluid source package at slot " + slot);
                enqueued.forEach(SendPorts::rollback);
                continue;
            }

            // Only a package that actually left staging commits its capacity claim.
            targets.clear();
            targets.putAll(trial);
            sentPackages++;
            for (FluidChunk chunk : chunks) {
                WarehouseStationBlockEntity station =
                    InboundNetwork.station(level, frequency, chunk.address());
                if (station == null) {
                    continue;
                }
                fluidReservations.reserve(chunk.address(), chunk.fluid(), chunk.amount(),
                    fluidAmount(station, chunk.fluid()), now);
                setChanged();
                log("FLUID", "sent target=" + chunk.address() + " "
                    + chunk.fluid().getHoverName().getString() + " " + chunk.amount() + "mB");
            }
        }
        log("FLUID", "done sent=" + sentPackages);
        return new TypeDispatch(sentPackages);
    }

    /**
     * Allocate every fluid in one source package. Returns false when any part does not
     * fit, so the caller can leave the whole package in staging and try another one.
     */
    private boolean allocateFluidPackage(ItemStack box, List<FluidStack> fluids,
                                         Map<String, FluidTargetCapacity> targets,
                                         List<FluidChunk> chunks, long now) {
        String targetHint = box.get(AllVaults.REBALANCE_TARGET.get());
        if (targetHint != null && !targetHint.isBlank()) {
            if (targetHint.equals(stagingAddress)) {
                return false;
            }
            WarehouseStationBlockEntity station =
                InboundNetwork.station(level, frequency, targetHint);
            if (station == null || station.targetFluidHandler() == null) {
                return false;
            }
            CheckpointAddressSettings settings = addressSettings(targetHint);
            if (!settings.enabled()) {
                return false;
            }
            for (FluidStack fluid : fluids) {
                ItemStack key = FluidPackageCompat.key(fluid);
                if (!key.isEmpty() && !settings.accepts(level, key)) {
                    return false;
                }
                int remaining = fluid.getAmount();
                int max = maxFluidPerPackage(fluid);
                FluidTargetCapacity capacity = fluidCapacity(targets, targetHint, station, now);
                while (remaining > 0) {
                    int amount = Math.min(remaining, max);
                    if (capacity.reserve(fluid, amount) < amount) {
                        return false;
                    }
                    chunks.add(new FluidChunk(targetHint, fluid.copyWithAmount(amount), amount));
                    remaining -= amount;
                }
            }
            return true;
        }

        for (FluidStack fluid : fluids) {
            int remaining = fluid.getAmount();
            int max = maxFluidPerPackage(fluid);
            List<String> candidates = new ArrayList<>(addresses());
            candidates.sort(Comparator.comparingInt(address -> {
                WarehouseStationBlockEntity station =
                    InboundNetwork.station(level, frequency, address);
                return station != null && fluidAmount(station, fluid) > 0 ? 0 : 1;
            }));
            for (String address : candidates) {
                if (remaining <= 0) {
                    break;
                }
                if (address.equals(stagingAddress)) {
                    continue;
                }
                CheckpointAddressSettings settings = addressSettings(address);
                if (!settings.enabled()) {
                    continue;
                }
                ItemStack key = FluidPackageCompat.key(fluid);
                if (!key.isEmpty() && !settings.accepts(level, key)) {
                    continue;
                }
                WarehouseStationBlockEntity station =
                    InboundNetwork.station(level, frequency, address);
                if (station == null || station.targetFluidHandler() == null) {
                    continue;
                }
                FluidTargetCapacity capacity = fluidCapacity(targets, address, station, now);
                int accepted = capacity.reserve(fluid, remaining);
                int left = accepted;
                while (left > 0) {
                    int amount = Math.min(left, max);
                    chunks.add(new FluidChunk(address, fluid.copyWithAmount(amount), amount));
                    left -= amount;
                }
                remaining -= accepted;
            }
            if (remaining > 0) {
                return false;
            }
        }
        return true;
    }

    private int findFluidPackageSlot(IItemHandler transit, ItemStack wanted) {
        for (int slot = 0; slot < transit.getSlots(); slot++) {
            ItemStack live = transit.getStackInSlot(slot);
            if (!PackageItem.isPackage(live) || !FluidPackageCompat.hasResources(live)
                || FluidPackageCompat.isMixed(live)) {
                continue;
            }
            if (ItemStack.isSameItemSameComponents(live, wanted)) {
                return slot;
            }
        }
        return -1;
    }

    private static Map<String, FluidTargetCapacity> copyFluidTargets(
        Map<String, FluidTargetCapacity> targets) {
        Map<String, FluidTargetCapacity> copies = new LinkedHashMap<>();
        for (Map.Entry<String, FluidTargetCapacity> entry : targets.entrySet()) {
            copies.put(entry.getKey(), entry.getValue().copy());
        }
        return copies;
    }

    private FluidTargetCapacity fluidCapacity(Map<String, FluidTargetCapacity> targets,
                                              String address,
                                              WarehouseStationBlockEntity station, long now) {
        return targets.computeIfAbsent(address, ignored -> {
            FluidTargetCapacity capacity = FluidTargetCapacity.of(station);
            fluidReservations.applyTo(address, capacity,
                fluid -> fluidAmount(station, fluid), now);
            if (fluidReservations.consumeChanged()) {
                setChanged();
            }
            return capacity;
        });
    }

    private static int fluidAmount(WarehouseStationBlockEntity station, FluidStack fluid) {
        long total = 0;
        for (FluidStack content : station.fluidContents()) {
            if (FluidStack.isSameFluidSameComponents(content, fluid)) {
                total += content.getAmount();
            }
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    private static int maxFluidPerPackage(FluidStack fluid) {
        return Math.max(1, Math.min(10_000,
            FluidPackageCompat.maxPerPackage(FluidPackageCompat.key(fluid))));
    }

    private record FluidChunk(String address, FluidStack fluid, int amount) {
    }

    /**
     * P3 鏈€灏忓彂璐э細鍙湁鍦ㄦ墍鏈夌墿鍝侀兘鑳藉垎閰嶃€佷笖鎵€鏈夊彂閫佺鍙ｉ兘鏈夌┖浣嶆椂鎵嶆墽琛屻€?     * 鐪熸鐨勫閲忛鐣?骞惰璋冨害鐣欑粰 P4銆?     */
    public boolean dispatch(Player player) {
        if (level == null || level.isClientSide) {
            return false;
        }
        lastDispatchSent = 0;
        if (!lastFailure.isBlank() || lastFailureAt != 0) {
            lastFailure = "";
            lastFailureAt = 0;
            setChanged();
        }
        normalizeMixedPackages();

        boolean normalWork = hasNormalStagingWork();
        boolean rebalanceWork = hasRebalanceStagingWork();
        // Rebalance may only use the remaining bandwidth when normal inbound exists.
        boolean includeRebalance = !(normalWork && rebalanceWork);
        log("DISPATCH", "start normalWork=" + normalWork + " rebalanceWork=" + rebalanceWork
            + " includeRebalance=" + includeRebalance);

        TypeDispatch gas = dispatchGasPackages(includeRebalance);
        TypeDispatch fluid = dispatchFluidPackages(includeRebalance);
        int sent = gas.sentCount() + fluid.sentCount();

        // One unroutable fluid/gas package must not stop item sorting. Each type is
        // extracted only by its own path, so the others can still make progress.
        //
        // Items are planned per source: a packager may only pack the inventory it is
        // attached to, so the back container and each staging warehouse dispatch
        // separately. They share the worker budget and the reservation ledger.
        Map<String, Integer> workerBudget = new HashMap<>();
        InputSnapshot backInput = readInput(inputHandler(), includeRebalance);
        if (!backInput.incoming().isEmpty()) {
            log("ITEM", "staging incoming stacks=" + backInput.incoming().size()
                + " contents=" + describeStacks(backInput.incoming()));
            sent += dispatchItemPackages(player, includeRebalance, inputHandler(),
                sendPorts(), worldPosition, workerBudget, true);
        }
        for (StagingSource source : stagingWarehouseSources()) {
            // A station may point at the same container as the checkpoint's back face;
            // never dispatch that inventory twice in one cycle.
            if (source.container().equals(stagingAnchor())) {
                continue;
            }
            InputSnapshot stationInput = readInput(source.handler(), includeRebalance);
            if (stationInput.incoming().isEmpty()) {
                continue;
            }
            log("ITEM", "staging warehouse " + source.container() + " incoming stacks="
                + stationInput.incoming().size() + " contents="
                + describeStacks(stationInput.incoming()));
            sent += dispatchItemPackages(player, includeRebalance, source.handler(),
                source.ports(), source.container(), workerBudget, false);
        }

        lastDispatchSent = sent;
        boolean workLeft = includeRebalance ? hasStagingWork() : hasNormalStagingWork();
        if (workLeft && sent == 0 && lastFailure.isBlank()) {
            fail("nothing moved; inspect work/itemPlan/port lines");
        }
        log("DISPATCH", "done sent=" + sent + " workLeft=" + workLeft
            + " failure=" + (lastFailure.isBlank() ? "<none>" : lastFailure));
        return !workLeft;
    }

    /**
     * Promise capacity at {@code address} for a rebalance package that is about to leave
     * its source warehouse. The package will pass through staging; its reservation is
     * already counted when staging builds the next plan, so staging must not reserve the
     * same contents twice.
     */
    public long reserveRebalanceTarget(String address, List<ItemStack> contents) {
        if (address == null || address.isBlank() || contents.isEmpty()) {
            return -1L;
        }
        long now = level == null ? 0L : level.getGameTime();
        long id = reservations.reserve(address, contents, now,
            ReservationLedger.DEFAULT_TTL_TICKS, stack -> itemCount(address, stack), false);
        log("RESERVE", "item target=" + address + " id=" + id
            + " contents=" + describeStacks(contents));
        setChanged();
        return id;
    }

    /** Mark a plan-time target reservation as actually sent, so it survives a restart. */
    public void markItemReservationSent(long id) {
        if (reservations.markSent(id)) {
            log("RESERVE", "item sent id=" + id);
            setChanged();
        }
    }

    /** Release a reservation created by {@link #reserveRebalanceTarget}. */
    public void releaseItemReservation(long id) {
        if (id >= 0) {
            reservations.release(id);
            log("RESERVE", "item release id=" + id);
            setChanged();
        }
    }

    /**
     * Item amounts already promised to this address by a previous dispatch but not visible
     * in its current stock yet. The warehouse planner reserves this capacity before it
     * assigns new destinations, so an arriving package cannot overfill a target that was
     * planned for something else.
     */
    public List<ItemStack> outstandingItemReservations(String address,
                                                       List<ItemStack> actualContents) {
        long now = level == null ? 0L : level.getGameTime();
        int expired = reservations.releaseExpired(now);
        if (expired > 0) {
            log("RESERVE", "item expired count=" + expired);
            setChanged();
        }
        return reservations.outstanding(address, actualContents, now);
    }

    /**
     * Target's current amount of one item, used as the baseline for an item reservation.
     * Without it a delivered package and its reservation are both counted, making the
     * warehouse look full for the whole reservation TTL.
     */
    private int itemCount(String address, ItemStack stack) {
        WarehouseStationBlockEntity station = InboundNetwork.station(level, frequency, address);
        if (station == null) {
            return 0;
        }
        long total = 0;
        for (ItemStack content : station.stockContents()) {
            if (ItemStack.isSameItemSameComponents(content, stack)) {
                total += content.getCount();
            }
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    private int dispatchItemPackages(Player player, boolean includeRebalance,
                                     IItemHandler source, List<PackagerBlockEntity> ports,
                                     BlockPos dropPos, Map<String, Integer> workerBudget,
                                     boolean report) {
        if (source == null) {
            return 0;
        }
        ShipmentPlan plan = buildPlan(player, includeRebalance, source);
        if (plan == null) {
            fail("item plan unavailable (frequency/stations)");
            return 0;
        }
        if (!plan.unassigned().isEmpty()) {
            if (report) {
                // The back staging container is atomic: never leave part of it behind
                // without the player knowing why.
                fail("item destination rejected " + plan.unassigned().size() + " stack(s)");
                message(player, Component.translatable(
                    "create_vault_logistics.checkpoint.no_capacity"), true);
                return 0;
            }
            // A staging warehouse is a real inventory: sort what fits and leave the rest
            // where it is instead of refusing to drain the whole warehouse.
            log("ITEM", "staging warehouse partial: "
                + plan.unassigned().size() + " stack(s) stay");
        }
        log("ITEM", "plan packages=" + plan.packageCount()
            + " addresses=" + plan.packagesByAddress().keySet());
        if (ports.isEmpty()) {
            fail("no send ports: no plain packager on the staging container");
            if (report) {
                message(player, Component.translatable(
                    "create_vault_logistics.checkpoint.no_send_ports"), true);
            }
            return 0;
        }
        // Ports are allocated per address below. Do not require every planned
        // address to get a port: with more addresses than packagers one address
        // must wait, and aborting the whole dispatch would stall the backlog.


        // P4: 鍏堜负鎵€鏈夊寘瑁归鐣欏閲忥紝鍐嶅厑璁告娊婧愬寘瑁?鍏ラ槦銆
        long now = level.getGameTime();
        int expired = reservations.releaseExpired(now);
        if (expired > 0) {
            log("RESERVE", "item expired count=" + expired);
            setChanged();
        }
        Map<String, List<Long>> reservationsByAddress = new HashMap<>();
        for (Map.Entry<String, List<ShipmentPlan.PackagePlan>> entry : plan.packagesByAddress().entrySet()) {
            List<Long> ids = new ArrayList<>();
            for (ShipmentPlan.PackagePlan pkg : entry.getValue()) {
                // Task packages already reserved their target when they left the source
                // warehouse; only the normal part of a mixed package still needs a
                // reservation here.
                List<ItemStack> unreserved = pkg.unreservedContents();
                ids.add(unreserved.isEmpty() ? -1L
                    : reservations.reserve(entry.getKey(), unreserved, now,
                        ReservationLedger.DEFAULT_TTL_TICKS,
                        stack -> itemCount(entry.getKey(), stack)));
            }
            reservationsByAddress.put(entry.getKey(), ids);
        }

        // 姣忎釜鍦板潃鏈€澶氬垎閰?settings.maxWorkers 涓彂閫佺鍙ｏ紱宸叉湁鍚屽湴鍧€宸ヤ綔鐨勭鍙ｄ紭鍏堛€?        // 鍏抽敭锛氱鍙ｅ湪鏁翠釜璋冨害鎵规鍐呬笉鑳藉悓鏃跺垎閰嶇粰涓や釜鍦板潃锛屽惁鍒欑浜屼釜鍦板潃浼?enqueue 澶辫触銆
        Map<String, List<PackagerBlockEntity>> portsByAddress = new HashMap<>();
        Set<PackagerBlockEntity> usedPorts = new HashSet<>();
        List<String> addressOrder = new ArrayList<>(plan.packagesByAddress().keySet());
        if (addressOrder.size() > 1) {
            // Rotate so the address that loses the port race changes every cycle;
            // otherwise the same last address would starve forever.
            java.util.Collections.rotate(addressOrder,
                (int) (level.getGameTime() / 100 % addressOrder.size()));
        }
        Map<String, List<ShipmentPlan.PackagePlan>> sendPlans = new LinkedHashMap<>();
        for (String address : addressOrder) {
            // The worker budget is shared across all staging warehouses: maxWorkers
            // counts every packager on every source, not per warehouse.
            int maxWorkers = addressSettings(address).maxWorkers();
            int allowed = Math.max(0, maxWorkers - workerBudget.getOrDefault(address, 0));
            List<PackagerBlockEntity> chosen = new ArrayList<>();
            for (PackagerBlockEntity port : ports) {
                if (chosen.size() >= allowed) {
                    break;
                }
                if (usedPorts.contains(port)) {
                    continue;
                }
                // Prefer ports already working on this address, then any free port.
                if (address.equals(SendPorts.address(port)) && SendPorts.hasRoom(port)) {
                    chosen.add(port);
                    usedPorts.add(port);
                }
            }
            for (PackagerBlockEntity port : ports) {
                if (chosen.size() >= allowed) {
                    break;
                }
                if (usedPorts.contains(port)) {
                    continue;
                }
                if (SendPorts.canAccept(port, address)) {
                    chosen.add(port);
                    usedPorts.add(port);
                }
            }
            List<Long> ids = reservationsByAddress.getOrDefault(address, List.of());
            if (chosen.isEmpty()) {
                // One address without a free packager must not block the others. Its
                // packages stay in staging for a later cycle.
                log("ITEM", "skip address " + address + " (no free send port; worker budget "
                    + workerBudget.getOrDefault(address, 0) + "/" + maxWorkers + ")");
                releaseReservations(ids);
                continue;
            }
            int capacity = 0;
            for (PackagerBlockEntity port : chosen) {
                capacity += Math.max(0, SendPorts.QUEUE_LIMIT
                    - port.queuedExitingPackages.size()
                    - (port.heldBox.isEmpty() ? 0 : 1));
            }
            List<ShipmentPlan.PackagePlan> planned = plan.packagesByAddress().get(address);
            int sendable = Math.min(capacity, planned.size());
            if (sendable <= 0) {
                releaseReservations(ids);
                continue;
            }
            if (sendable < ids.size()) {
                releaseReservations(ids.subList(sendable, ids.size()));
            }
            workerBudget.merge(address, chosen.size(), Integer::sum);
            portsByAddress.put(address, chosen);
            sendPlans.put(address, planned.subList(0, sendable));
        }
        if (portsByAddress.isEmpty()) {
            // Every address was either starved of ports or had no free queue room;
            // per-address reservations above were already released.
            fail("no send port for any planned address");
            if (report) {
                message(player, Component.translatable(
                    "create_vault_logistics.checkpoint.no_send_space"), true);
            }
            return 0;
        }

        IItemHandler transit = source;
        if (transit == null) {
            fail("staging item handler missing");
            message(player, Component.translatable(
                "create_vault_logistics.checkpoint.no_packages"), true);
            return 0;
        }
        // Unpack every item-path package/loose stack into plain contents. The plan and
        // the rollback both work in contents, so a package wrapper can never be
        // restored while its payload was already re-packed for a destination.
        List<StagedStack> sourceStacks = extractStagingContents(transit, includeRebalance);

        int sent = 0;
        boolean failed = false;
        List<List<ItemStack>> sentContents = new ArrayList<>();
        List<Long> failedReservations = new ArrayList<>();
        for (Map.Entry<String, List<ShipmentPlan.PackagePlan>> entry : sendPlans.entrySet()) {
            List<PackagerBlockEntity> chosen = portsByAddress.get(entry.getKey());
            List<Long> ids = reservationsByAddress.getOrDefault(entry.getKey(), List.of());
            int index = 0;
            for (ShipmentPlan.PackagePlan pkg : entry.getValue()) {
                long reservationId = index < ids.size() ? ids.get(index) : -1L;
                PackagerBlockEntity port = chosen.get(index % chosen.size());
                index++;
                if (port == null || !SendPorts.enqueue(port, entry.getKey(), pkg.contents())) {
                    // A package that cannot be queued stays in staging; keep trying the
                    // remaining packages instead of aborting the whole dispatch.
                    failed = true;
                    if (reservationId >= 0) {
                        failedReservations.add(reservationId);
                    }
                    fail("send port enqueue failed for " + entry.getKey());
                    continue;
                }
                sentContents.add(pkg.contents());
                log("ITEM", "queue target=" + entry.getKey()
                    + " contents=" + describeStacks(pkg.contents()));
                sent++;
            }
        }

        if (failed) {
            releaseReservations(failedReservations);
        }
        // Successful packages are already queued and their source contents are
        // consumed. Remove exactly those contents, then put everything else (failed
        // packages, or unassigned stacks in a staging warehouse) back where it came
        // from.
        for (List<ItemStack> contents : sentContents) {
            removeContents(sourceStacks, contents);
        }
        restoreStagingContents(transit, dropPos, sourceStacks);
        if (failed) {
            if (report) {
                message(player, Component.translatable(
                    "create_vault_logistics.checkpoint.send_failed"), true);
            }
            return sent;
        }
        if (report) {
            message(player, Component.translatable(
                "create_vault_logistics.checkpoint.sent", sent), true);
        }
        return sent;
    }

    private static String describeStacks(List<ItemStack> stacks) {
        StringBuilder text = new StringBuilder();
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) {
                continue;
            }
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append(stack.getHoverName().getString()).append(" x")
                .append(stack.getCount()).append('/')
                .append(Math.max(1, stack.getMaxStackSize()));
        }
        return text.length() == 0 ? "<empty>" : text.toString();
    }

    private static void removeContents(List<StagedStack> source, List<ItemStack> consumed) {
        for (ItemStack wanted : consumed) {
            int remaining = wanted.getCount();
            for (int i = 0; i < source.size() && remaining > 0; i++) {
                StagedStack staged = source.get(i);
                ItemStack stack = staged.stack();
                if (stack.isEmpty()
                    || !sameForTransfer(stack, wanted)) {
                    continue;
                }
                int take = Math.min(remaining, stack.getCount());
                stack.shrink(take);
                remaining -= take;
                if (stack.isEmpty()) {
                    source.remove(i--);
                }
            }
        }
    }

    /**
     * The planner strips the rebalance routing marker from package contents before
     * queueing them, while staging package items still carry it. Compare without that
     * internal marker, otherwise a successfully sent task package is never removed from
     * staging and is re-sent forever.
     */
    private static boolean sameForTransfer(ItemStack first, ItemStack second) {
        ItemStack a = first.copy();
        ItemStack b = second.copy();
        a.remove(AllVaults.REBALANCE_TARGET.get());
        b.remove(AllVaults.REBALANCE_TARGET.get());
        return ItemStack.isSameItemSameComponents(a, b);
    }

    /**
     * A mixed package carries both fluid resources and ordinary items. The two paths
     * cannot consume it independently without losing one half, so split it into pure
     * packages in staging before planning. The split preserves address/order metadata.
     */
    private void normalizeMixedPackages() {
        if (level == null || level.isClientSide || !FluidPackageCompat.available()) {
            return;
        }
        IItemHandler transit = inputHandler();
        if (transit == null) {
            return;
        }
        int slot = 0;
        int guard = 0;
        while (slot < transit.getSlots() && guard++ < 256) {
            ItemStack box = transit.getStackInSlot(slot);
            if (box.isEmpty() || box.getCount() != 1 || !FluidPackageCompat.isMixed(box)) {
                slot++;
                continue;
            }
            List<ItemStack> parts = FluidPackageCompat.splitMixed(box);
            if (parts.isEmpty() || (parts.size() == 1
                && ItemStack.isSameItemSameComponents(parts.get(0), box))) {
                slot++;
                continue;
            }
            ItemStack extracted = transit.extractItem(slot, 1, false);
            if (extracted.isEmpty()) {
                slot++;
                continue;
            }
            boolean fits = true;
            for (ItemStack part : parts) {
                if (!net.neoforged.neoforge.items.ItemHandlerHelper
                    .insertItemStacked(transit, part.copy(), true).isEmpty()) {
                    fits = false;
                    break;
                }
            }
            if (!fits) {
                // Put the untouched package back; a later pass may have room.
                net.neoforged.neoforge.items.ItemHandlerHelper
                    .insertItemStacked(transit, extracted, false);
                slot++;
                continue;
            }
            for (ItemStack part : parts) {
                ItemStack leftover = net.neoforged.neoforge.items.ItemHandlerHelper
                    .insertItemStacked(transit, part.copy(), false);
                if (!leftover.isEmpty()) {
                    CreateVaultLogistics.LOGGER.warn(
                        "[inbound] mixed package split at {} could not insert {}; dropping to avoid loss",
                        worldPosition, leftover);
                    net.minecraft.world.Containers.dropItemStack(level,
                        worldPosition.getX() + 0.5, worldPosition.getY() + 0.5,
                        worldPosition.getZ() + 0.5, leftover);
                }
            }
            // Do not advance: the slot now contains one of the pure parts.
        }
    }

    /**
     * Extract the packages/loose stacks this dispatch may consume and return their plain
     * contents. Package wrappers are discarded here; the plan and the rollback work in
     * contents so a sent wrapper can never be restored with its payload duplicated.
     * Gas balloons, fluid packages and (when excluded) rebalance packages stay in staging.
     */
    private List<StagedStack> extractStagingContents(IItemHandler transit, boolean includeRebalance) {
        List<StagedStack> contents = new ArrayList<>();
        int slot = 0;
        while (slot < transit.getSlots()) {
            ItemStack stack = transit.getStackInSlot(slot);
            if (stack.isEmpty()) {
                slot++;
                continue;
            }
            if (GasCompatLoader.isGasBalloon(stack)) {
                // Gas balloons are forwarded by dispatchGasPackages, never unpacked by
                // the item path or discarded by this extraction.
                slot++;
                continue;
            }
            if (FluidPackageCompat.hasResources(stack)) {
                // Fluid packages are consumed by dispatchFluidPackages only after their
                // destination packages were queued. Never let the item path drop one.
                slot++;
                continue;
            }
            if (!includeRebalance) {
                if (PackageItem.isPackage(stack) && packageHasRebalanceTarget(stack)) {
                    slot++;
                    continue;
                }
                if (!PackageItem.isPackage(stack)
                    && stack.has(AllVaults.REBALANCE_TARGET.get())) {
                    slot++;
                    continue;
                }
            }
            ItemStack extracted = transit.extractItem(slot, stack.getCount(), false);
            if (extracted.isEmpty()) {
                slot++;
                continue;
            }
            if (PackageItem.isPackage(extracted)) {
                String address = PackageItem.getAddress(extracted);
                String hint = address == null ? "" : address;
                ItemStackHandler inner = PackageItem.getContents(extracted);
                for (int i = 0; i < inner.getSlots(); i++) {
                    ItemStack item = inner.getStackInSlot(i);
                    if (!item.isEmpty()) {
                        contents.add(new StagedStack(hint, item.copy()));
                    }
                }
            } else {
                contents.add(new StagedStack("", extracted));
            }
            // Slots shift after a removal; do not increment yet.
        }
        return contents;
    }

    /**
     * Put leftover contents back into staging. Stacks that came out of a package keep
     * that package's address, so a partial dispatch never leaves address-less packages
     * behind. Loose stacks are put back loose and only packed if the vault has no room.
     */
    private void restoreStagingContents(IItemHandler transit, BlockPos dropPos,
                                        List<StagedStack> source) {
        Map<String, List<ItemStack>> byAddress = new LinkedHashMap<>();
        for (StagedStack staged : source) {
            if (staged.stack().isEmpty()) {
                continue;
            }
            byAddress.computeIfAbsent(staged.address(), ignored -> new ArrayList<>())
                .add(staged.stack().copy());
        }
        for (Map.Entry<String, List<ItemStack>> entry : byAddress.entrySet()) {
            String address = entry.getKey();
            if (address.isBlank()) {
                List<ItemStack> overflow = new ArrayList<>();
                for (ItemStack stack : entry.getValue()) {
                    ItemStack leftover = net.neoforged.neoforge.items.ItemHandlerHelper
                        .insertItemStacked(transit, stack, false);
                    if (!leftover.isEmpty()) {
                        overflow.add(leftover);
                    }
                }
                packAndInsert(transit, dropPos, overflow, "");
                continue;
            }
            packAndInsert(transit, dropPos, entry.getValue(), address);
        }
    }

    /** Pack contents into packages (9 stacks each) and insert them into the staging. */
    private void packAndInsert(IItemHandler transit, BlockPos dropPos,
                               List<ItemStack> contents, String address) {
        int index = 0;
        while (index < contents.size()) {
            ItemStackHandler handler = new ItemStackHandler(PackageItem.SLOTS);
            int packageSlot = 0;
            while (index < contents.size() && packageSlot < PackageItem.SLOTS) {
                ItemStack stack = contents.get(index);
                int move = Math.min(stack.getCount(), stack.getMaxStackSize());
                handler.setStackInSlot(packageSlot++, stack.copyWithCount(move));
                stack.shrink(move);
                if (stack.isEmpty()) {
                    index++;
                }
            }
            if (packageSlot == 0) {
                break;
            }
            ItemStack box = PackageItem.containing(handler);
            if (!address.isBlank()) {
                PackageItem.addAddress(box, address);
            }
            ItemStack leftover = net.neoforged.neoforge.items.ItemHandlerHelper
                .insertItemStacked(transit, box, false);
            if (!leftover.isEmpty()) {
                net.minecraft.world.Containers.dropItemStack(level,
                    dropPos.getX() + 0.5, dropPos.getY() + 0.5,
                    dropPos.getZ() + 0.5, leftover);
            }
        }
    }

    /** Contents taken out of staging plus the package address they came from. */
    private record StagedStack(String address, ItemStack stack) {
    }

    public List<String> debugLines() {
        List<String> lines = new ArrayList<>();
        Direction target = inputDirection();
        BlockPos targetPos = worldPosition.relative(target);
        lines.add("checkpoint=" + worldPosition + " facing=" + getBlockState().getValue(
            net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING) + " target=" + target
            + " targetBlock=" + level.getBlockState(targetPos).getBlock());
        IItemHandler handler = inputHandler();
        lines.add("handler=" + (handler == null ? "null" : handler.getClass().getSimpleName())
            + " slots=" + (handler == null ? 0 : handler.getSlots()));
        InputSnapshot input = readInput();
        int packageUnits = input.packages().size() + input.loose().size();
        int groups = countGroups(input);
        int itemPackages = 0;
        int gasBalloons = 0;
        int mixedPackages = 0;
        for (ItemStack stack : input.packages()) {
            if (GasCompatLoader.isGasBalloon(stack)) {
                gasBalloons++;
            } else if (FluidPackageCompat.isMixed(stack)) {
                mixedPackages++;
            } else if (!FluidPackageCompat.hasResources(stack)) {
                itemPackages++;
            }
        }
        lines.add("packages=" + input.packages().size() + " loose=" + input.loose().size()
            + " incoming=" + input.incoming().size() + " packageUnits=" + packageUnits
            + " groups=" + groups + " items=" + itemPackages
            + " fluidPackages=" + input.fluidPackages().size()
            + " gasBalloons=" + gasBalloons + " mixed=" + mixedPackages);
        boolean normalWork = hasNormalStagingWork();
        boolean rebalanceWork = hasRebalanceStagingWork();
        boolean includeRebalance = !(normalWork && rebalanceWork);
        lines.add("work normal=" + normalWork + " rebalance=" + rebalanceWork
            + " includeRebalance=" + includeRebalance
            + " lastDispatchSent=" + lastDispatchSent);
        lines.add("lastFailure=" + (lastFailure.isBlank() ? "<none>" : lastFailure)
            + " at=" + lastFailureAt);
        long age = arrivalStart <= 0 || level == null ? 0 : Math.max(0, level.getGameTime() - arrivalStart);
        long now = level == null ? 0 : level.getGameTime();
        boolean thresholdsMet = shouldSort(age, packageUnits, groups);
        long retryIn = Math.max(0, sortRetryAt - now);
        int stationCount = addresses().size();
        int portCount = sendPorts().size();
        lines.add("age=" + age + " lower=[" + sortArrivalLower + "," + sortPackagesLower + ","
            + sortGroupsLower + "] upper=[" + sortArrivalUpper + "," + sortPackagesUpper + ","
            + sortGroupsUpper + "] shouldSort=" + thresholdsMet + " retryIn=" + retryIn);
        String why;
        if (packageUnits == 0) {
            why = "staging empty";
        } else if (!thresholdsMet) {
            why = "sort thresholds not met";
        } else if (retryIn > 0) {
            why = "retry cooldown";
        } else {
            why = "dispatchable";
        }
        if (frequency == null) {
            why += "; no frequency";
        }
        if (stationCount == 0) {
            why += "; no stations";
        }
        if (portCount == 0 && packageUnits > 0) {
            why += "; no send ports";
        }
        if (normalWork && rebalanceWork) {
            why += "; rebalance deferred (normal priority)";
        }
        if (retryIn > 0) {
            why += lastFailure.isBlank()
                ? " (no failure recorded; check work/ports)"
                : " (lastFailure: " + lastFailure + ")";
        }
        lines.add("dispatchWhy=" + why);
        lines.add("frequency=" + frequency);
        lines.add("staging=" + (stagingAddress.isBlank() ? "<unset>" : stagingAddress));
        lines.add("stations=" + stationCount
            + " sendPorts=" + portCount
            + " itemReservations=" + reservations.inFlight()
            + " fluidReservations=" + fluidReservations.inFlight()
            + " gasReservations=" + gasReservations.inFlight());
        for (WarehouseBinding binding : bindings()) {
            lines.add("binding=" + binding.address() + " status=" + binding.status()
                + " packagers=" + binding.packagers().size());
        }
        ShipmentPlan plan = buildPlan(null, includeRebalance);
        if (plan == null) {
            lines.add("itemPlan=null (no item input, or no stations)");
        } else {
            lines.add("itemPlan packages=" + plan.packageCount()
                + " unassigned=" + plan.unassigned().size());
            for (var entry : plan.packagesByAddress().entrySet()) {
                lines.add("  -> " + entry.getKey() + " packages=" + entry.getValue().size());
            }
            for (ItemStack stack : plan.unassigned()) {
                lines.add("  unassigned " + stack.getHoverName().getString()
                    + " x" + stack.getCount());
            }
        }
        List<PackagerBlockEntity> ports = sendPorts();
        int skippedPorts = skippedSendPorts();
        lines.add("sendPorts=" + ports.size()
            + (skippedPorts == 0 ? ""
                : " skipped=" + skippedPorts + " (linked/powered packagers are not ports)"));
        for (PackagerBlockEntity port : ports) {
            lines.add("  port=" + port.getBlockPos() + " address=" + SendPorts.address(port)
                + " room=" + SendPorts.hasRoom(port)
                + " queued=" + port.queuedExitingPackages.size()
                + " held=" + !port.heldBox.isEmpty());
        }
        if (frequency != null) {
            for (String address : addresses()) {
                int free = 0;
                for (PackagerBlockEntity port : ports) {
                    if (SendPorts.canAccept(port, address)) {
                        free++;
                    }
                }
                lines.add("  portFor=" + address + " free=" + free);
            }
        }
        int held = 0;
        int blocked = 0;
        for (PackagerBlockEntity port : ports) {
            if (!port.heldBox.isEmpty()) {
                held++;
            }
            if (!SendPorts.hasRoom(port)) {
                blocked++;
            }
        }
        if (blocked > 0) {
            lines.add("portProblem=" + blocked + "/" + ports.size()
                + " ports cannot accept (held=" + held
                + "); put a Frogport above each packager or clear the held packages");
        }
        return lines;
    }

    private static void message(Player player, Component component, boolean actionBar) {
        if (player != null) {
            player.displayClientMessage(component, actionBar);
        }
    }

    /** Record why a dispatch attempt could not move something; shown by /vaultlogistics inbound. */
    private void fail(String reason) {
        if (reason == null || reason.isBlank()) {
            return;
        }
        log("ERROR", reason);
        if (lastFailure.isBlank()) {
            lastFailure = reason;
        } else if (!lastFailure.contains(reason)) {
            lastFailure = lastFailure + " | " + reason;
        }
        if (lastFailure.length() > 240) {
            lastFailure = lastFailure.substring(0, 240);
        }
        lastFailureAt = level == null ? 0 : level.getGameTime();
        setChanged();
    }

    private void releaseReservations(List<Long> ids) {
        for (long id : ids) {
            reservations.release(id);
        }
    }

    private ShipmentPlan buildPlan(Player player) {
        return buildPlan(player, true);
    }

    private ShipmentPlan buildPlan(Player player, boolean includeRebalance) {
        return buildPlan(player, includeRebalance, inputHandler());
    }

    private ShipmentPlan buildPlan(Player player, boolean includeRebalance, IItemHandler source) {
        if (frequency == null) {
            message(player, Component.translatable(
                "create_vault_logistics.checkpoint.no_frequency"), true);
            return null;
        }
        List<ItemStack> incoming = InboundOrdering.normalFirst(
            readInput(source, includeRebalance).incoming(),
            stack -> stack.has(AllVaults.REBALANCE_TARGET.get()));
        if (incoming.isEmpty()) {
            message(player, Component.translatable(
                "create_vault_logistics.checkpoint.no_packages"), true);
            return null;
        }
        // Items physically in staging that already have a target reservation must not
        // see that same reservation as occupied capacity. Preallocations are keyed by
        // item identity, not by package, so any identical arriving stack can use them.
        StagedPreallocations staged = stagedPreallocations(incoming);
        List<WarehouseStationBlockEntity> stations = InboundNetwork.stations(level, frequency);
        stations.sort(Comparator.comparing(WarehouseStationBlockEntity::address));
        List<WarehouseCandidate> candidates = new ArrayList<>();
        Set<String> seenAddresses = new HashSet<>();
        int order = 0;
        for (WarehouseStationBlockEntity station : stations) {
            String address = station.address();
            if (address.isBlank() || station.isRemoved() || address.equals(stagingAddress)
                || !seenAddresses.add(address)) {
                continue;
            }
            CheckpointAddressSettings settings = addressConfigs.get(address);
            if (settings != null && !settings.enabled()) {
                continue;
            }
            int priority = settings == null ? 0 : settings.priority();
            int slot = order++;
            int effectiveOrder = settings == null ? slot : settings.order();
            ItemStack filter = settings == null ? ItemStack.EMPTY : settings.filter();
            candidates.add(new WarehouseCandidate(
                address,
                priority,
                effectiveOrder,
                filter,
                station.contents(),
                reservations.adjust(address, station.stockContents(),
                    station.capacitySnapshot(),
                    staged.covered().getOrDefault(address, Map.of()))
            ));
        }
        if (candidates.isEmpty()) {
            message(player, Component.translatable(
                "create_vault_logistics.checkpoint.no_stations"), true);
            return null;
        }
        return ShipmentPlanner.plan(level, incoming, candidates,
            stack -> staged.targets().get(StockKey.of(stack)));
    }

    private record StagedPreallocations(Map<String, Map<StockKey, Long>> covered,
                                        Map<StockKey, String> targets) {
    }

    private StagedPreallocations stagedPreallocations(List<ItemStack> incoming) {
        Map<String, Map<StockKey, Long>> covered = new HashMap<>();
        Map<StockKey, String> targets = new HashMap<>();
        long now = level == null ? 0L : level.getGameTime();
        for (ItemStack stack : incoming) {
            if (stack.isEmpty()) {
                continue;
            }
            ItemStack clean = stack.copy();
            clean.remove(AllVaults.REBALANCE_TARGET.get());
            if (clean.isEmpty()) {
                continue;
            }
            String target = stack.get(AllVaults.REBALANCE_TARGET.get());
            if (target == null || target.isBlank()) {
                target = preallocatedTarget(clean, now);
            }
            if (target == null || target.isBlank() || target.equals(stagingAddress)) {
                continue;
            }
            StockKey key = StockKey.of(clean);
            covered.computeIfAbsent(target, ignored -> new HashMap<>())
                .merge(key, (long) stack.getCount(), Long::sum);
            targets.putIfAbsent(key, target);
        }
        return new StagedPreallocations(covered, targets);
    }

    /** Find an outstanding item reservation whose target capacity can take this stack. */
    private String preallocatedTarget(ItemStack stack, long now) {
        if (reservations.inFlight() == 0) {
            return "";
        }
        for (ReservationLedger.Reservation reservation : reservations.all()) {
            if (!reservation.sent()) {
                continue;
            }
            boolean reserved = reservation.contents().stream()
                .anyMatch(entry -> ItemStack.isSameItemSameComponents(entry.stack(), stack));
            if (!reserved) {
                continue;
            }
            WarehouseStationBlockEntity station =
                InboundNetwork.station(level, frequency, reservation.address());
            if (station == null) {
                continue;
            }
            boolean outstanding = reservations.outstanding(
                    reservation.address(), station.stockContents(), now).stream()
                .anyMatch(entry -> ItemStack.isSameItemSameComponents(entry, stack));
            if (outstanding) {
                return reservation.address();
            }
        }
        return "";
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        write(tag, registries, true);
        if (level != null && !level.isClientSide) {
            ListTag stationTag = new ListTag();
            for (String address : addresses()) {
                CompoundTag entry = new CompoundTag();
                entry.putString("Address", address);
                stationTag.add(entry);
            }
            tag.put("ClientStations", stationTag);
        }
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    public List<WarehouseBinding> bindings() {
        if (level == null || level.isClientSide || frequency == null) {
            return List.of();
        }
        return WarehouseBindingScanner.scan(level, frequency,
            InboundNetwork.stations(level, frequency));
    }

    @Override
    public InventorySummary getRecentSummary() {
        return refreshActiveLinks(buildSummary());
    }

    @Override
    public InventorySummary getAccurateSummary() {
        return refreshActiveLinks(buildSummary());
    }

    /**
     * Create's Stock Keeper screen checks {@code activeLinks} directly (not just
     * {@code InventorySummary.contributingLinks}) to choose between
     * "no packagers linked" and "no matching items". Our overridden summaries must
     * update it, otherwise a checkpoint with monitored stock still says it has no
     * linked packagers.
     */
    private InventorySummary refreshActiveLinks(InventorySummary summary) {
        if (level == null || level.isClientSide) {
            return summary;
        }
        int links = summary.contributingLinks;
        if (activeLinks != links) {
            activeLinks = links;
            if (!isRemoved()) {
                sendData();
            }
        }
        return summary;
    }

    private InventorySummary buildSummary() {
        InventorySummary summary = new InventorySummary();
        int links = 0;
        for (WarehouseBinding binding : bindings()) {
            if (binding.address().isBlank()) {
                // A packager can monitor a gas container without a warehouse station.
                // Keep that gas visible under the stock ticker's unsorted category.
                if (binding.packagers().isEmpty()) {
                    continue;
                }
                links++;
                boolean hasGas = false;
                for (io.github.Ling.create_vault_logistics.vault.warehouse.GasContent gas
                    : GasCompatLoader.gasVirtualContentsAt(level, binding.containerPos())) {
                    hasGas = true;
                    ItemStack display = WarehouseRef.markUnsellable(gas.stack());
                    summary.add(display, (int) Math.min(Integer.MAX_VALUE, gas.amount()));
                }
                if (!hasGas) {
                    // Keep the "monitored but empty" branch distinct from "no links":
                    // Create's screen shows "no matching items" instead of "empty".
                    summary.add(WarehouseRef.markUnsellable(
                        new ItemStack(AllVaults.EMPTY_STATION_ITEM.get())), 1);
                }
                continue;
            }
            WarehouseStationBlockEntity station = InboundNetwork.station(level, frequency, binding.address());
            if (station == null) {
                continue;
            }
            links++;
            boolean sellable = binding.status() == WarehouseBindingStatus.READY;
            boolean hasContent = false;
            for (ItemStack stack : station.stockContents()) {
                hasContent = true;
                ItemStack display = WarehouseRef.mark(stack, binding.address());
                if (!sellable) {
                    display = WarehouseRef.markUnsellable(display);
                }
                summary.add(display, stack.getCount());
            }
            for (net.neoforged.neoforge.fluids.FluidStack fluid : station.fluidContents()) {
                ItemStack key = FluidPackageCompat.key(fluid);
                if (key.isEmpty()) {
                    continue;
                }
                hasContent = true;
                ItemStack display = WarehouseRef.mark(key, binding.address());
                boolean fluidSellable = sellable && binding.packagers().stream()
                    .anyMatch(packager -> FluidPackageCompat.supports(packager, key));
                if (!fluidSellable) {
                    display = WarehouseRef.markUnsellable(display);
                }
                summary.add(display, fluid.getAmount());
            }
            for (io.github.Ling.create_vault_logistics.vault.warehouse.GasContent gas
                : GasCompatLoader.gasVirtualContents(station)) {
                hasContent = true;
                ItemStack display = WarehouseRef.mark(gas.stack(), binding.address());
                boolean gasSellable = sellable && binding.packagers().stream()
                    .anyMatch(GasCompatLoader::supportsPackager);
                if (!gasSellable) {
                    display = WarehouseRef.markUnsellable(display);
                }
                summary.add(display, (int) Math.min(Integer.MAX_VALUE, gas.amount()));
            }
            if (!hasContent) {
                // Keep an otherwise-empty station visible in the stock ticker. It is a
                // placeholder only and can never be ordered.
                ItemStack placeholder = new ItemStack(AllVaults.EMPTY_STATION_ITEM.get());
                placeholder = WarehouseRef.mark(placeholder, binding.address());
                placeholder = WarehouseRef.markUnsellable(placeholder);
                summary.add(placeholder, 1);
            }
        }
        summary.contributingLinks = links;
        return summary;
    }

    @Override
    public boolean broadcastPackageRequest(RequestType type, PackageOrderWithCrafts order,
                                          IdentifiedInventory ignoredHandler, String address) {
        // StockTickerBlockEntity normally does this in its override; keep it for UI address persistence.
        previouslyUsedAddress = address;
        notifyUpdate();
        Map<String, List<WarehouseLine>> byWarehouse = new java.util.LinkedHashMap<>();
        Map<String, List<WarehouseLine>> fluidByWarehouse = new java.util.LinkedHashMap<>();
        for (var entry : order.stacks()) {
            String warehouse = WarehouseRef.address(entry.stack);
            if (warehouse == null || warehouse.isBlank()) {
                continue;
            }
            ItemStack real = WarehouseRef.strip(entry.stack);
            if (real.isEmpty()) {
                continue;
            }
            if (FluidPackageCompat.isFluidKey(real)) {
                fluidByWarehouse.computeIfAbsent(warehouse, ignored -> new ArrayList<>())
                    .add(new WarehouseLine(real, entry.count));
            } else {
                byWarehouse.computeIfAbsent(warehouse, ignored -> new ArrayList<>())
                    .add(new WarehouseLine(real, entry.count));
            }
        }
        if (byWarehouse.isEmpty() && fluidByWarehouse.isEmpty()) {
            return false;
        }

        // 整个订单共用一个 orderId；每个仓库一个 linkIndex，最后一个仓库 finalLink。
        List<BigItemStack> cleanStacks = order.stacks().stream()
            .map(entry -> new BigItemStack(WarehouseRef.strip(entry.stack), entry.count))
            .toList();
        List<PackageOrderWithCrafts.CraftingEntry> cleanCrafts = new ArrayList<>();
        for (PackageOrderWithCrafts.CraftingEntry craft : order.orderedCrafts()) {
            List<BigItemStack> pattern = craft.pattern().stacks().stream()
                .map(entry -> new BigItemStack(WarehouseRef.strip(entry.stack), entry.count))
                .toList();
            cleanCrafts.add(new PackageOrderWithCrafts.CraftingEntry(new PackageOrder(pattern), craft.count()));
        }
        PackageOrderWithCrafts cleanContext = new PackageOrderWithCrafts(
            new PackageOrder(cleanStacks), cleanCrafts);

        int orderId = level.random.nextInt();
        int linkIndex = 0;
        int links = byWarehouse.size() + fluidByWarehouse.size();
        boolean any = false;
        for (Map.Entry<String, List<WarehouseLine>> entry : byWarehouse.entrySet()) {
            boolean finalLink = linkIndex == links - 1;
            WarehouseBinding binding = bindings().stream()
                .filter(candidate -> candidate.address().equals(entry.getKey()))
                .filter(candidate -> candidate.status() == WarehouseBindingStatus.READY)
                .findFirst().orElse(null);
            PackagerBlockEntity packager = binding == null ? null
                : binding.packagers().stream().findFirst().orElse(null);
            if (packager == null) {
                linkIndex++;
                continue;
            }

            List<PackagingRequest> requests = new ArrayList<>();
            for (WarehouseLine line : entry.getValue()) {
                requests.add(PackagingRequest.create(
                    line.stack().copyWithCount(1), line.count(), address, linkIndex,
                    new org.apache.commons.lang3.mutable.MutableBoolean(finalLink), 0,
                    orderId, cleanContext));
            }

            int guard = 0;
            while (guard++ < 128) {
                int before = requests.stream().mapToInt(PackagingRequest::getCount).sum();
                if (before <= 0) {
                    break;
                }
                packager.attemptToSend(requests);
                int after = requests.stream().mapToInt(PackagingRequest::getCount).sum();
                if (after >= before) {
                    break;
                }
            }
            any = true;
            linkIndex++;
        }

        for (Map.Entry<String, List<WarehouseLine>> entry : fluidByWarehouse.entrySet()) {
            boolean finalLink = linkIndex == links - 1;
            WarehouseBinding binding = bindings().stream()
                .filter(candidate -> candidate.address().equals(entry.getKey()))
                .filter(candidate -> candidate.status() == WarehouseBindingStatus.READY)
                .findFirst().orElse(null);
            if (binding == null) {
                linkIndex++;
                continue;
            }
            PackagerBlockEntity packager = binding.packagers().stream()
                .filter(candidate -> entry.getValue().stream()
                    .allMatch(line -> FluidPackageCompat.supports(candidate, line.stack())))
                .findFirst().orElse(null);
            if (packager == null) {
                linkIndex++;
                continue;
            }
            List<PackagingRequest> requests = new ArrayList<>();
            for (WarehouseLine line : entry.getValue()) {
                requests.add(PackagingRequest.create(
                    line.stack().copyWithCount(1), line.count(), address, linkIndex,
                    new org.apache.commons.lang3.mutable.MutableBoolean(finalLink), 0,
                    orderId, cleanContext));
            }
            int guard = 0;
            while (guard++ < 128) {
                int before = requests.stream().mapToInt(PackagingRequest::getCount).sum();
                if (before <= 0) {
                    break;
                }
                if (!FluidPackageCompat.send(packager, requests)) {
                    break;
                }
                int after = requests.stream().mapToInt(PackagingRequest::getCount).sum();
                if (after >= before) {
                    break;
                }
            }
            any = true;
            linkIndex++;
        }
        return any;
    }

    private record WarehouseLine(ItemStack stack, int count) {
    }


    @Override
    public List<List<BigItemStack>> getClientStockSnapshot() {
        if (lastClientsideStockSnapshot != null
            && lastClientsideStockSnapshot.size() != categories.size() + 1) {
            rebuildClientSnapshot();
        }
        return super.getClientStockSnapshot();
    }

    private void rebuildClientSnapshot() {
        if (lastClientsideStockSnapshotAsSummary == null) {
            return;
        }
        List<BigItemStack> remaining = clientStockEntries.isEmpty()
            ? new ArrayList<>(lastClientsideStockSnapshotAsSummary.getStacksByCount())
            : new ArrayList<>(clientStockEntries);
        List<List<BigItemStack>> rebuilt = new ArrayList<>();
        for (ItemStack category : categories) {
            String address = WarehouseRef.address(category);
            List<BigItemStack> inCategory = new ArrayList<>();
            for (java.util.Iterator<BigItemStack> iterator = remaining.iterator(); iterator.hasNext();) {
                BigItemStack entry = iterator.next();
                if (address != null && address.equals(WarehouseRef.address(entry.stack))) {
                    inCategory.add(entry);
                    iterator.remove();
                }
            }
            rebuilt.add(inCategory);
        }
        rebuilt.add(new ArrayList<>(remaining));
        lastClientsideStockSnapshot = rebuilt;
    }

    @Override
    public void receiveStockPacket(List<BigItemStack> stacks, boolean endOfTransmission) {
        if (newlyReceivedStockSnapshot == null) {
            newlyReceivedStockSnapshot = new ArrayList<>();
        }
        newlyReceivedStockSnapshot.addAll(stacks);
        if (!endOfTransmission) {
            return;
        }

        clientStockEntries = new ArrayList<>(newlyReceivedStockSnapshot);
        lastClientsideStockSnapshotAsSummary = new InventorySummary();
        lastClientsideStockSnapshot = new ArrayList<>();
        for (BigItemStack entry : newlyReceivedStockSnapshot) {
            if (!WarehouseRef.isUnsellable(entry.stack)) {
                lastClientsideStockSnapshotAsSummary.add(entry);
            }
        }

        categories = new ArrayList<>();
        java.util.LinkedHashSet<String> addresses = new java.util.LinkedHashSet<>(clientStations);
        java.util.Set<String> snapshotAddresses = new java.util.TreeSet<>();
        for (BigItemStack entry : newlyReceivedStockSnapshot) {
            String address = WarehouseRef.address(entry.stack);
            if (address != null && !address.isBlank()) {
                snapshotAddresses.add(address);
            }
        }
        addresses.addAll(snapshotAddresses);
        for (String address : addresses) {
            if (address.isBlank()) {
                continue;
            }
            ItemStack station = new ItemStack(AllVaults.WAREHOUSE_STATION_ITEM.get());
            station.set(DataComponents.CUSTOM_NAME, Component.literal(address));
            categories.add(WarehouseRef.mark(station, address));
        }

        List<BigItemStack> remaining = new ArrayList<>(newlyReceivedStockSnapshot);
        for (ItemStack category : categories) {
            String address = WarehouseRef.address(category);
            List<BigItemStack> inCategory = new ArrayList<>();
            for (java.util.Iterator<BigItemStack> iterator = remaining.iterator(); iterator.hasNext();) {
                BigItemStack entry = iterator.next();
                if (address != null && address.equals(WarehouseRef.address(entry.stack))) {
                    inCategory.add(entry);
                    iterator.remove();
                }
            }
            lastClientsideStockSnapshot.add(inCategory);
        }
        lastClientsideStockSnapshot.add(new ArrayList<>(remaining));
        newlyReceivedStockSnapshot = null;
    }

    private void rebuildClientCategories() {
        if (level == null || !level.isClientSide || clientStations.isEmpty()) {
            return;
        }
        categories.clear();
        for (String address : clientStations) {
            if (address.isBlank()) {
                continue;
            }
            ItemStack station = new ItemStack(AllVaults.WAREHOUSE_STATION_ITEM.get());
            station.set(DataComponents.CUSTOM_NAME, Component.literal(address));
            categories.add(WarehouseRef.mark(station, address));
        }
    }

    public void refreshCategories() {
        if (level == null || level.isClientSide) {
            return;
        }
        categories = new ArrayList<>();
        for (String address : addresses()) {
            ItemStack station = new ItemStack(AllVaults.WAREHOUSE_STATION_ITEM.get());
            station.set(DataComponents.CUSTOM_NAME, Component.literal(address));
            categories.add(WarehouseRef.mark(station, address));
        }
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (frequency != null) {
            tag.putUUID("Freq", frequency);
        }
        if (targetDirection != null) {
            tag.putString("Target", targetDirection.getName());
        }
        tag.putString("StagingAddress", stagingAddress);
        tag.putString("LogFile", logFileName);
        tag.putInt("SortArrivalLower", sortArrivalLower);
        tag.putInt("SortArrivalUpper", sortArrivalUpper);
        tag.putInt("SortPackagesLower", sortPackagesLower);
        tag.putInt("SortPackagesUpper", sortPackagesUpper);
        tag.putInt("SortGroupsLower", sortGroupsLower);
        tag.putInt("SortGroupsUpper", sortGroupsUpper);
        tag.putLong("SortArrivalStart", arrivalStart);
        tag.putLong("SortRetryAt", sortRetryAt);
        tag.putInt("TaskSturdy", taskSturdyThreshold);
        tag.putInt("TaskBrass", taskBrassThreshold);
        tag.putInt("TaskMaxInFlight", taskMaxInFlight);
        tag.putString("LastFailure", lastFailure);
        tag.putLong("LastFailureAt", lastFailureAt);
        ListTag settingsTag = new ListTag();
        for (Map.Entry<String, CheckpointAddressSettings> entry : addressConfigs.entrySet()) {
            CompoundTag settings = new CompoundTag();
            settings.putString("Address", entry.getKey());
            settings.putInt("Priority", entry.getValue().priority());
            settings.putInt("MaxWorkers", entry.getValue().maxWorkers());
            settings.putBoolean("Enabled", entry.getValue().enabled());
            settings.putInt("Order", entry.getValue().order());
            settings.put("Filter", entry.getValue().filter().saveOptional(registries));
            settingsTag.add(settings);
        }
        tag.put("AddressSettings", settingsTag);
        if (!clientPacket) {
            CompoundTag itemReservations = new CompoundTag();
            reservations.write(itemReservations, registries);
            tag.put("ItemReservations", itemReservations);
            fluidReservations.save(tag, registries);
            gasReservations.save(tag, registries);
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        frequency = tag.hasUUID("Freq") ? tag.getUUID("Freq") : null;
        targetDirection = tag.contains("Target") ? Direction.byName(tag.getString("Target")) : null;
        stagingAddress = tag.getString("StagingAddress");
        logFileName = tag.getString("LogFile");
        sortArrivalLower = tag.getInt("SortArrivalLower");
        sortArrivalUpper = tag.getInt("SortArrivalUpper");
        sortPackagesLower = tag.getInt("SortPackagesLower");
        sortPackagesUpper = tag.getInt("SortPackagesUpper");
        sortGroupsLower = tag.getInt("SortGroupsLower");
        sortGroupsUpper = tag.getInt("SortGroupsUpper");
        arrivalStart = tag.getLong("SortArrivalStart");
        sortRetryAt = tag.getLong("SortRetryAt");
        taskSturdyThreshold = tag.contains("TaskSturdy")
            ? Math.max(-1, tag.getInt("TaskSturdy")) : WarehouseTask.DEFAULT_STURDY_THRESHOLD;
        taskBrassThreshold = tag.contains("TaskBrass")
            ? Math.max(-1, tag.getInt("TaskBrass")) : WarehouseTask.DEFAULT_BRASS_THRESHOLD;
        taskMaxInFlight = tag.contains("TaskMaxInFlight")
            ? Math.max(1, Math.min(WarehouseTask.MAX_IN_FLIGHT_LIMIT,
                tag.getInt("TaskMaxInFlight")))
            : WarehouseTask.DEFAULT_MAX_IN_FLIGHT;
        lastFailure = tag.getString("LastFailure");
        lastFailureAt = tag.getLong("LastFailureAt");
        addressConfigs.clear();
        clientStations.clear();
        ListTag settingsTag = tag.getList("AddressSettings", Tag.TAG_COMPOUND);
        for (int i = 0; i < settingsTag.size(); i++) {
            CompoundTag settings = settingsTag.getCompound(i);
            String address = settings.getString("Address");
            if (address.isBlank()) {
                continue;
            }
            addressConfigs.put(address, new CheckpointAddressSettings(
                settings.getInt("Priority"),
                Math.max(1, settings.getInt("MaxWorkers")),
                ItemStack.parseOptional(registries, settings.getCompound("Filter")),
                !settings.contains("Enabled") || settings.getBoolean("Enabled"),
                settings.getInt("Order")
            ));
        }
        ListTag stationTag = tag.getList("ClientStations", Tag.TAG_COMPOUND);
        for (int i = 0; i < stationTag.size(); i++) {
            String address = stationTag.getCompound(i).getString("Address");
            if (!address.isBlank()) {
                clientStations.add(address);
            }
        }
        if (!clientPacket) {
            reservations.read(tag.getCompound("ItemReservations"), registries);
            if (level != null) {
                reservations.releaseExpired(level.getGameTime());
            }
            fluidReservations.read(tag, registries);
            gasReservations.read(tag, registries);
            if (level != null) {
                long now = level.getGameTime();
                fluidReservations.releaseExpired(now);
                gasReservations.releaseExpired(now);
            }
            if (!logFileName.isBlank() && level instanceof ServerLevel server) {
                CheckpointLogManager.resume(server, this, logFileName);
            }
        }
        rebuildClientCategories();
        rebuildClientSnapshot();
    }
}
