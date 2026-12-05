package io.github.Ling.create_varied_vaults.vault.inbound;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import io.github.Ling.create_varied_vaults.vault.registry.AllVaults;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

import com.simibubi.create.content.logistics.box.PackageItem;

/**
 * 入库检查站：读取相邻中转仓库里的包裹，查询同频率站点，运行 ShipmentPlanner。
 * P2 只打印计划，不生成/发送包裹。
 */
public class InboundCheckpointBlockEntity extends BlockEntity {

    private UUID frequency;
    private Direction targetDirection;
    private final ReservationLedger reservations = new ReservationLedger();

    public InboundCheckpointBlockEntity(BlockPos pos, BlockState state) {
        super(AllVaults.INBOUND_CHECKPOINT_BE.get(), pos, state);
    }

    public UUID frequency() {
        return frequency;
    }

    private IItemHandler targetHandler() {
        if (level == null || level.isClientSide) {
            return null;
        }
        if (targetDirection != null) {
            IItemHandler handler = handlerAt(targetDirection);
            if (handler != null) {
                return handler;
            }
            targetDirection = null;
        }
        for (Direction direction : Direction.values()) {
            IItemHandler handler = handlerAt(direction);
            if (handler != null) {
                targetDirection = direction;
                setChanged();
                return handler;
            }
        }
        return null;
    }

    private IItemHandler handlerAt(Direction direction) {
        if (level == null) {
            return null;
        }
        BlockPos target = worldPosition.relative(direction);
        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, target, direction.getOpposite());
        return handler != null ? handler
            : level.getCapability(Capabilities.ItemHandler.BLOCK, target, null);
    }

    /** 读取每个包裹的内容并展平；不消耗包裹。 */
    public List<ItemStack> readIncoming() {
        List<ItemStack> incoming = new ArrayList<>();
        IItemHandler handler = targetHandler();
        if (handler == null) {
            return incoming;
        }
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack box = handler.getStackInSlot(slot);
            if (!PackageItem.isPackage(box)) {
                continue;
            }
            ItemStackHandler contents = PackageItem.getContents(box);
            for (int contentSlot = 0; contentSlot < contents.getSlots(); contentSlot++) {
                ItemStack stack = contents.getStackInSlot(contentSlot);
                if (!stack.isEmpty()) {
                    incoming.add(stack.copy());
                }
            }
        }
        return incoming;
    }

    public void printPlan(Player player) {
        if (level == null || level.isClientSide) {
            return;
        }
        ShipmentPlan plan = buildPlan(player);
        if (plan == null) {
            return;
        }
        player.displayClientMessage(Component.translatable(
            "create_varied_vaults.checkpoint.plan_header", plan.packageCount()), false);
        for (var entry : plan.packagesByAddress().entrySet()) {
            for (ShipmentPlan.PackagePlan pkg : entry.getValue()) {
                StringBuilder line = new StringBuilder(entry.getKey()).append(": ");
                for (ItemStack stack : pkg.contents()) {
                    line.append(stack.getHoverName().getString())
                        .append(" x").append(stack.getCount()).append("  ");
                }
                player.displayClientMessage(Component.literal(line.toString()), false);
            }
        }
        if (!plan.unassigned().isEmpty()) {
            player.displayClientMessage(Component.translatable(
                "create_varied_vaults.checkpoint.unassigned", plan.unassigned().size()), false);
        }
    }

    /**
     * P3 最小发货：只有在所有物品都能分配、且所有发送端口都有空位时才执行。
     * 真正的容量预留/并行调度留给 P4。
     */
    public void dispatch(Player player) {
        if (level == null || level.isClientSide) {
            return;
        }
        ShipmentPlan plan = buildPlan(player);
        if (plan == null) {
            return;
        }
        if (!plan.unassigned().isEmpty()) {
            player.displayClientMessage(Component.translatable(
                "create_varied_vaults.checkpoint.no_capacity"), true);
            return;
        }
        List<SendPortBlockEntity> ports = InboundNetwork.sendPorts(level, frequency);
        if (ports.isEmpty()) {
            player.displayClientMessage(Component.translatable(
                "create_varied_vaults.checkpoint.no_send_ports"), true);
            return;
        }
        int packages = plan.packageCount();
        int freeSlots = 0;
        for (SendPortBlockEntity port : ports) {
            freeSlots += Math.max(0, 16 - port.queuedExitingPackages.size()
                - (port.heldBox.isEmpty() ? 0 : 1));
        }
        if (freeSlots < packages) {
            player.displayClientMessage(Component.translatable(
                "create_varied_vaults.checkpoint.no_send_space"), true);
            return;
        }

        // P4: 先为所有包裹预留容量，再允许抽源包裹/入队。
        long now = level.getGameTime();
        reservations.releaseExpired(now);
        List<Long> reservationIds = new ArrayList<>();
        for (Map.Entry<String, List<ShipmentPlan.PackagePlan>> entry : plan.packagesByAddress().entrySet()) {
            for (ShipmentPlan.PackagePlan pkg : entry.getValue()) {
                reservationIds.add(reservations.reserve(
                    entry.getKey(), pkg.contents(), now, ReservationLedger.DEFAULT_TTL_TICKS));
            }
        }

        // 默认每地址最多一个发送端口；不同地址尽量用不同端口并行。
        Map<String, SendPortBlockEntity> portByAddress = new HashMap<>();
        for (String address : plan.packagesByAddress().keySet()) {
            SendPortBlockEntity chosen = null;
            for (SendPortBlockEntity port : ports) {
                if (!portByAddress.containsValue(port) && port.hasRoom()) {
                    chosen = port;
                    break;
                }
            }
            if (chosen == null) {
                releaseReservations(reservationIds);
                player.displayClientMessage(Component.translatable(
                    "create_varied_vaults.checkpoint.no_send_space"), true);
                return;
            }
            portByAddress.put(address, chosen);
        }

        IItemHandler transit = targetHandler();
        if (transit == null) {
            player.displayClientMessage(Component.translatable(
                "create_varied_vaults.checkpoint.no_packages"), true);
            return;
        }
        List<ItemStack> sourceBoxes = new ArrayList<>();
        for (int slot = 0; slot < transit.getSlots(); slot++) {
            ItemStack box = transit.getStackInSlot(slot);
            if (PackageItem.isPackage(box)) {
                ItemStack extracted = transit.extractItem(slot, 1, false);
                if (!extracted.isEmpty()) {
                    sourceBoxes.add(extracted);
                }
            }
        }

        int sent = 0;
        boolean failed = false;
        for (Map.Entry<String, List<ShipmentPlan.PackagePlan>> entry : plan.packagesByAddress().entrySet()) {
            SendPortBlockEntity port = portByAddress.get(entry.getKey());
            for (ShipmentPlan.PackagePlan pkg : entry.getValue()) {
                if (port == null || !port.enqueue(entry.getKey(), pkg.contents())) {
                    failed = true;
                    break;
                }
                sent++;
            }
            if (failed) {
                break;
            }
        }

        if (failed) {
            releaseReservations(reservationIds);
            for (ItemStack box : sourceBoxes) {
                net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(transit, box, false);
            }
            player.displayClientMessage(Component.translatable(
                "create_varied_vaults.checkpoint.send_failed"), true);
            return;
        }
        player.displayClientMessage(Component.translatable(
            "create_varied_vaults.checkpoint.sent", sent), true);
    }

    private void releaseReservations(List<Long> ids) {
        for (long id : ids) {
            reservations.release(id);
        }
    }

    private ShipmentPlan buildPlan(Player player) {
        if (frequency == null) {
            player.displayClientMessage(Component.translatable(
                "create_varied_vaults.checkpoint.no_frequency"), true);
            return null;
        }
        List<ItemStack> incoming = readIncoming();
        if (incoming.isEmpty()) {
            player.displayClientMessage(Component.translatable(
                "create_varied_vaults.checkpoint.no_packages"), true);
            return null;
        }
        List<WarehouseStationBlockEntity> stations = InboundNetwork.stations(level, frequency);
        stations.sort(Comparator.comparing(WarehouseStationBlockEntity::address));
        List<WarehouseCandidate> candidates = new ArrayList<>();
        int order = 0;
        for (WarehouseStationBlockEntity station : stations) {
            if (station.address().isBlank() || station.isRemoved()) {
                continue;
            }
            candidates.add(new WarehouseCandidate(
                station.address(),
                0,
                order++,
                ItemStack.EMPTY,
                station.contents(),
                reservations.adjust(station.address(), station.capacitySnapshot())
            ));
        }
        if (candidates.isEmpty()) {
            player.displayClientMessage(Component.translatable(
                "create_varied_vaults.checkpoint.no_stations"), true);
            return null;
        }
        return ShipmentPlanner.plan(level, incoming, candidates);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (frequency != null) {
            tag.putUUID("Freq", frequency);
        }
        if (targetDirection != null) {
            tag.putString("Target", targetDirection.getName());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        frequency = tag.hasUUID("Freq") ? tag.getUUID("Freq") : null;
        targetDirection = tag.contains("Target") ? Direction.byName(tag.getString("Target")) : null;
    }
}
