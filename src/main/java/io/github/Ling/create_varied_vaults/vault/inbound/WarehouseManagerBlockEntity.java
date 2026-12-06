package io.github.Ling.create_varied_vaults.vault.inbound;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import io.github.Ling.create_varied_vaults.vault.registry.AllVaults;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import com.simibubi.create.content.logistics.packager.IdentifiedInventory;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.packager.PackagingRequest;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour.RequestType;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.content.logistics.stockTicker.StockTickerBlockEntity;

import com.simibubi.create.AllBlockEntityTypes;
import com.simibubi.create.content.contraptions.actors.seat.SeatEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 仓库管理员：贴检查站，按仓库展示绑定/库存状态。 */
public class WarehouseManagerBlockEntity extends StockTickerBlockEntity {

    public WarehouseManagerBlockEntity(BlockPos pos, BlockState state) {
        super(AllVaults.WAREHOUSE_MANAGER_BE.get(), pos, state);
    }

    public UUID frequency() {
        return behaviour == null ? null : behaviour.freqId;
    }

    /** 和 Stock Ticker 相同的管理员检测：座位上的实体，或 HEATER（烈焰人燃烧室）。 */
    public boolean isKeeperPresent() {
        if (level == null) {
            return false;
        }
        for (int yOffset : new int[]{0, 1}) {
            for (net.minecraft.core.Direction side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                BlockPos seatPos = worldPosition.below(yOffset).relative(side);
                for (SeatEntity seat : level.getEntitiesOfClass(SeatEntity.class, new net.minecraft.world.phys.AABB(seatPos))) {
                    if (seat.isVehicle()) {
                        return true;
                    }
                }
                if (yOffset == 0 && AllBlockEntityTypes.HEATER.is(level.getBlockEntity(seatPos))) {
                    return true;
                }
            }
        }
        return false;
    }

    public InboundCheckpointBlockEntity checkpoint() {
        if (level == null) {
            return null;
        }
        for (net.minecraft.core.Direction direction : net.minecraft.core.Direction.values()) {
            BlockEntity be = level.getBlockEntity(worldPosition.relative(direction));
            if (be instanceof InboundCheckpointBlockEntity checkpoint) {
                return checkpoint;
            }
        }
        return null;
    }

    public List<WarehouseBinding> bindings() {
        InboundCheckpointBlockEntity checkpoint = checkpoint();
        if (checkpoint == null || frequency() == null || level == null || level.isClientSide) {
            return List.of();
        }
        return WarehouseBindingScanner.scan(level, frequency(),
            InboundNetwork.stations(level, frequency()));
    }

    @Override
    public InventorySummary getRecentSummary() {
        return buildSummary();
    }

    @Override
    public InventorySummary getAccurateSummary() {
        return buildSummary();
    }

    private InventorySummary buildSummary() {
        InventorySummary summary = new InventorySummary();
        int links = 0;
        for (WarehouseBinding binding : bindings()) {
            if (binding.address().isBlank()) {
                continue;
            }
            WarehouseStationBlockEntity station = InboundNetwork.station(level, frequency(), binding.address());
            if (station == null) {
                continue;
            }
            links++;
            for (ItemStack stack : station.stockContents()) {
                summary.add(WarehouseRef.mark(stack, binding.address()), stack.getCount());
            }
        }
        summary.contributingLinks = links;
        return summary;
    }

    @Override
    public boolean broadcastPackageRequest(RequestType type, PackageOrderWithCrafts order,
                                          IdentifiedInventory ignoredHandler, String address) {
        Map<String, List<PackagingRequest>> byWarehouse = new java.util.LinkedHashMap<>();
        for (var entry : order.stacks()) {
            String warehouse = WarehouseRef.address(entry.stack);
            if (warehouse == null || warehouse.isBlank()) {
                continue;
            }
            ItemStack real = WarehouseRef.strip(entry.stack);
            if (real.isEmpty()) {
                continue;
            }
            byWarehouse.computeIfAbsent(warehouse, ignored -> new java.util.ArrayList<>())
                .add(PackagingRequest.create(real.copyWithCount(1), entry.count, address, 0,
                    new org.apache.commons.lang3.mutable.MutableBoolean(true), 1,
                    level.random.nextInt(), order));
        }
        boolean any = false;
        for (Map.Entry<String, List<PackagingRequest>> entry : byWarehouse.entrySet()) {
            WarehouseBinding binding = bindings().stream()
                .filter(candidate -> candidate.address().equals(entry.getKey()))
                .filter(candidate -> candidate.status() == WarehouseBindingStatus.READY)
                .findFirst().orElse(null);
            if (binding == null) {
                continue;
            }
            PackagerBlockEntity packager = binding.packagers().stream()
                .filter(candidate -> level.getBlockEntity(candidate.getBlockPos().above())
                    instanceof com.simibubi.create.content.logistics.packagePort.frogport.FrogportBlockEntity)
                .findFirst().orElse(null);
            if (packager != null) {
                packager.attemptToSend(entry.getValue());
                any = true;
            }
        }
        return any;
    }

}
