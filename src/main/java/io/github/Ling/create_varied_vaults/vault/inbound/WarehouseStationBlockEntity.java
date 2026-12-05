package io.github.Ling.create_varied_vaults.vault.inbound;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.github.Ling.create_varied_vaults.CreateVariedVaults;
import io.github.Ling.create_varied_vaults.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_varied_vaults.vault.capacity.CapacityProvider;
import io.github.Ling.create_varied_vaults.vault.capacity.CapacitySnapshot;
import io.github.Ling.create_varied_vaults.vault.capacity.CapacitySnapshots;
import io.github.Ling.create_varied_vaults.vault.registry.AllVaults;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * 仓库站点方块实体：找到一个相邻容器/保险库，提供地址、内容和容量快照。
 *
 * <p>P1 目标选择：优先 {@link CapacityProvider}（我们的保险库），否则普通 {@link IItemHandler}。
 * 正式 GUI 会允许玩家指定目标；当前先自动找。
 */
public class WarehouseStationBlockEntity extends BlockEntity {

    private static final int ADDRESS_MAX = 64;
    private String address = "";
    private UUID frequency;
    private Direction targetDirection;
    private long version;

    public WarehouseStationBlockEntity(BlockPos pos, BlockState state) {
        super(AllVaults.WAREHOUSE_STATION_BE.get(), pos, state);
    }

    public String address() {
        return address;
    }

    public UUID frequency() {
        return frequency;
    }

    public boolean hasFrequency() {
        return frequency != null;
    }

    /** @return false when the address is blank, duplicate, or the station has no network frequency. */
    public boolean setAddress(String next) {
        if (frequency == null) {
            return false;
        }
        String trimmed = next == null ? "" : next.trim();
        if (trimmed.startsWith("#")) {
            trimmed = trimmed.substring(1).trim();
        }
        if (trimmed.length() > ADDRESS_MAX) {
            trimmed = trimmed.substring(0, ADDRESS_MAX);
        }
        if (trimmed.equals(address)) {
            return true;
        }
        String previous = address;
        if (level != null && !level.isClientSide) {
            InboundNetwork.unregister(this);
        }
        address = trimmed;
        if (level != null && !level.isClientSide && !address.isBlank() && !InboundNetwork.register(this)) {
            address = previous;
            if (!previous.isBlank()) {
                InboundNetwork.register(this);
            }
            return false;
        }
        version++;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
        return true;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, WarehouseStationBlockEntity station) {
        if (level.isClientSide || level.getGameTime() % 20 != 0) {
            return;
        }
        station.refreshTarget();
        if (!station.address.isBlank()) {
            InboundNetwork.register(station);
        }
    }

    private void refreshTarget() {
        if (targetDirection != null) {
            if (isUsableTarget(targetDirection)) {
                return;
            }
            targetDirection = null;
        }
        Direction found = findTarget();
        if (found != null) {
            targetDirection = found;
            version++;
            setChanged();
        }
    }

    private boolean isUsableTarget(Direction direction) {
        return targetAt(direction) instanceof CapacityProvider || itemHandlerAt(direction) != null;
    }

    private Direction findTarget() {
        if (level == null) {
            return null;
        }
        // First pass: our vaults / any capacity provider.
        for (Direction direction : Direction.values()) {
            BlockEntity be = level.getBlockEntity(worldPosition.relative(direction));
            if (be instanceof CapacityProvider && be != this) {
                return direction;
            }
        }
        // Second pass: any item handler.
        for (Direction direction : Direction.values()) {
            if (itemHandlerAt(direction) != null) {
                return direction;
            }
        }
        return null;
    }

    private BlockEntity targetAt(Direction direction) {
        return level == null ? null : level.getBlockEntity(worldPosition.relative(direction));
    }

    private IItemHandler itemHandlerAt(Direction direction) {
        if (level == null) {
            return null;
        }
        BlockPos target = worldPosition.relative(direction);
        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, target, direction.getOpposite());
        if (handler == null) {
            handler = level.getCapability(Capabilities.ItemHandler.BLOCK, target, null);
        }
        return handler;
    }

    public CapacitySnapshot capacitySnapshot() {
        if (level == null || level.isClientSide) {
            return CapacitySnapshots.empty();
        }
        if (targetDirection != null) {
            BlockEntity target = targetAt(targetDirection);
            if (target instanceof CapacityProvider provider) {
                return provider.capacitySnapshot();
            }
        }
        for (Direction direction : Direction.values()) {
            BlockEntity target = targetAt(direction);
            if (target instanceof CapacityProvider provider) {
                return provider.capacitySnapshot();
            }
        }
        IItemHandler handler = targetDirection == null ? null : itemHandlerAt(targetDirection);
        return handler == null ? CapacitySnapshots.empty() : CapacitySnapshots.forItemHandler(handler);
    }

    public List<ItemStack> contents() {
        List<ItemStack> stacks = new ArrayList<>();
        if (level == null || level.isClientSide) {
            return stacks;
        }
        if (targetDirection != null) {
            BlockEntity target = targetAt(targetDirection);
            if (target instanceof VaultBlockEntity vault) {
                VaultBlockEntity controller = vault.getControllerBE() instanceof VaultBlockEntity resolved
                    ? resolved : vault;
                for (VaultBlockEntity part : controller.parts()) {
                    IItemHandler handler = part.getInventoryOfBlock();
                    appendNonEmpty(handler, stacks);
                }
                return stacks;
            }
        }
        IItemHandler handler = targetDirection == null ? null : itemHandlerAt(targetDirection);
        if (handler != null) {
            appendNonEmpty(handler, stacks);
        }
        return stacks;
    }

    private static void appendNonEmpty(IItemHandler handler, List<ItemStack> out) {
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                out.add(stack.copyWithCount(1));
            }
        }
    }

    public WarehouseAdvertisement advertisement() {
        return new WarehouseAdvertisement(
            address,
            frequency,
            level == null ? Level.OVERWORLD : level.dimension(),
            worldPosition,
            contents(),
            capacitySnapshot(),
            level != null && level.isLoaded(worldPosition),
            version
        );
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("Address", address);
        if (frequency != null) {
            tag.putUUID("Freq", frequency);
        }
        if (targetDirection != null) {
            tag.putString("Target", targetDirection.getName());
        }
        tag.putLong("Version", version);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        address = tag.getString("Address");
        frequency = tag.hasUUID("Freq") ? tag.getUUID("Freq") : null;
        targetDirection = tag.contains("Target") ? Direction.byName(tag.getString("Target")) : null;
        version = tag.getLong("Version");
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide && !address.isBlank()) {
            if (!InboundNetwork.register(this)) {
                CreateVariedVaults.LOGGER.warn("[inbound] duplicate station address '{}' at {}", address, worldPosition);
            }
        }
    }

    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide) {
            InboundNetwork.unregister(this);
        }
        super.setRemoved();
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }
}
