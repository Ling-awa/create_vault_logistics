package io.github.Ling.create_varied_vaults.vault.inbound;

import java.util.List;
import java.util.UUID;

import io.github.Ling.create_varied_vaults.vault.registry.AllVaults;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import com.simibubi.create.AllBlockEntityTypes;
import com.simibubi.create.content.contraptions.actors.seat.SeatEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 仓库管理员：贴检查站，按仓库展示绑定/库存状态。 */
public class WarehouseManagerBlockEntity extends BlockEntity {

    private UUID frequency;

    public WarehouseManagerBlockEntity(BlockPos pos, BlockState state) {
        super(AllVaults.WAREHOUSE_MANAGER_BE.get(), pos, state);
    }

    public UUID frequency() {
        return frequency;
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
        if (checkpoint == null || frequency == null || level == null || level.isClientSide) {
            return List.of();
        }
        return WarehouseBindingScanner.scan(level, frequency,
            InboundNetwork.stations(level, frequency));
    }

    public List<WarehouseManagerMenu.BindingView> views() {
        List<WarehouseManagerMenu.BindingView> views = new java.util.ArrayList<>();
        for (WarehouseBinding binding : bindings()) {
            WarehouseStationBlockEntity station = binding.address().isBlank() ? null
                : InboundNetwork.station(level, frequency, binding.address());
            views.add(new WarehouseManagerMenu.BindingView(
                binding.address(),
                binding.containerPos(),
                binding.status(),
                binding.packagers().size(),
                station == null ? List.of() : station.stockContents().stream()
                    .map(stack -> WarehouseRef.mark(stack, binding.address()))
                    .toList()
            ));
        }
        return views;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (frequency != null) {
            tag.putUUID("Freq", frequency);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        frequency = tag.hasUUID("Freq") ? tag.getUUID("Freq") : null;
    }
}
