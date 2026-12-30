package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.capacity.CapacityProvider;
import io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshot;
import io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshots;
import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;
import io.github.Ling.create_vault_logistics.vault.client.WarehouseStationHighlightClient;
import io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseLedger;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * 浠撳簱绔欑偣鏂瑰潡瀹炰綋锛氭壘鍒颁竴涓浉閭诲鍣?淇濋櫓搴擄紝鎻愪緵鍦板潃銆佸唴瀹瑰拰瀹归噺蹇収銆? *
 * <p>P1 鐩爣閫夋嫨锛氫紭鍏?{@link CapacityProvider}锛堟垜浠殑淇濋櫓搴擄級锛屽惁鍒欐櫘閫?{@link IItemHandler}銆? * 姝ｅ紡 GUI 浼氬厑璁哥帺瀹舵寚瀹氱洰鏍囷紱褰撳墠鍏堣嚜鍔ㄦ壘銆? */
public class WarehouseStationBlockEntity extends BlockEntity {

    private static final int ADDRESS_MAX = 64;
    private String address = "";
    private UUID frequency;
    private long version;
    private Set<InboundNetwork.ConflictReason> conflictReasons = Set.of();
    // Server-side fingerprint used by the 20-tick registration tick to avoid
    // rebuilding the whole network conflict table for every unchanged station.
    private UUID registeredFrequency;
    private String registeredAddress;
    private BlockPos registeredContainer;
    private boolean registrationCurrent;

    public WarehouseStationBlockEntity(BlockPos pos, BlockState state) {
        super(AllVaults.WAREHOUSE_STATION_BE.get(), pos, state);
    }

    public boolean isRegistrationCurrent(UUID frequency, String address, BlockPos container) {
        return registrationCurrent
            && Objects.equals(registeredFrequency, frequency)
            && Objects.equals(registeredAddress, address)
            && Objects.equals(registeredContainer, container);
    }

    public void markRegistration(UUID frequency, String address, BlockPos container) {
        registeredFrequency = frequency;
        registeredAddress = address;
        registeredContainer = container;
        registrationCurrent = true;
    }

    public void clearRegistration() {
        registrationCurrent = false;
        registeredFrequency = null;
        registeredAddress = null;
        registeredContainer = null;
    }

    public Set<InboundNetwork.ConflictReason> conflictReasons() {
        return conflictReasons;
    }

    public boolean hasConflict() {
        return !conflictReasons.isEmpty();
    }

    public void setConflictReasons(Set<InboundNetwork.ConflictReason> reasons) {
        Set<InboundNetwork.ConflictReason> next = reasons == null || reasons.isEmpty()
            ? Set.of() : Set.copyOf(reasons);
        if (next.equals(conflictReasons)) {
            return;
        }
        conflictReasons = next;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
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
            InboundNetwork.unregister(this);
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
            if (level instanceof net.minecraft.server.level.ServerLevel serverLevel
                && frequency != null && !address.isBlank()) {
                WarehouseLedger.markDirty(serverLevel, frequency, address);
            }
        }
        return true;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, WarehouseStationBlockEntity station) {
        if (level.isClientSide || level.getGameTime() % 20 != 0) {
            return;
        }
        if (!station.address.isBlank()) {
            InboundNetwork.register(station);
        }
    }

    public BlockPos targetPos() {
        // Connected direction points outward; the attached block is opposite it.
        return worldPosition.relative(WarehouseStationBlock.connectedDirection(getBlockState()).getOpposite());
    }

    /** Canonical key of the container this station is attached to (multiblock parts collapse). */
    public BlockPos containerKey() {
        if (level == null) {
            return null;
        }
        BlockEntity target = target();
        return target == null ? null : WarehouseBindingScanner.containerKey(target);
    }

    /** True when any warehouse station is already attached to this container. */
    public static boolean hasStationOn(Level level, BlockPos containerPos) {
        if (level == null || level.isClientSide) {
            return false;
        }
        BlockEntity container = level.getBlockEntity(containerPos);
        if (container == null) {
            return false;
        }
        BlockPos key = WarehouseBindingScanner.containerKey(container);
        for (BlockPos part : SendPorts.containerBlocks(level, containerPos)) {
            for (Direction side : Direction.values()) {
                if (level.getBlockEntity(part.relative(side)) instanceof WarehouseStationBlockEntity station
                    && key.equals(station.containerKey())) {
                    return true;
                }
            }
        }
        return false;
    }

    public BlockEntity target() {
        return level == null ? null : level.getBlockEntity(targetPos());
    }

    /**
     * 地址列表左侧显示的图标：用所贴容器的方块物品，而不是千篇一律的站点物品。
     * 玩家一眼就能看出这个地址对应铜流体库、黄铜库、坚固板库还是普通箱子。
     */
    public ItemStack icon() {
        BlockEntity target = target();
        if (target != null) {
            ItemStack icon = new ItemStack(target.getBlockState().getBlock().asItem());
            if (!icon.isEmpty()) {
                return icon;
            }
        }
        return new ItemStack(AllVaults.WAREHOUSE_STATION_ITEM.get());
    }

    public List<BlockPos> containerBlocks() {
        BlockEntity target = target();
        if (target == null || level == null) {
            return List.of();
        }
        return SendPorts.containerBlocks(level, target.getBlockPos());
    }

    /** 这个站点是否以给定方块为容器（含多方块的任意部件）。热路径不分配列表。 */
    public boolean covers(BlockPos pos) {
        if (targetPos().equals(pos)) {
            return true;
        }
        BlockEntity target = target();
        if (target instanceof VaultBlockEntity vault) {
            VaultBlockEntity controller = vault.getControllerBE() instanceof VaultBlockEntity resolved
                ? resolved : vault;
            for (VaultBlockEntity part : controller.parts()) {
                if (part.getBlockPos().equals(pos)) {
                    return true;
                }
            }
        }
        if (target instanceof ChestBlockEntity chest) {
            BlockState state = chest.getBlockState();
            if (state.hasProperty(ChestBlock.TYPE)
                && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                BlockPos other = chest.getBlockPos()
                    .relative(ChestBlock.getConnectedDirection(state));
                return other.equals(pos) && chest.getLevel() != null
                    && chest.getLevel().getBlockEntity(other) instanceof ChestBlockEntity;
            }
        }
        return false;
    }

    private IItemHandler targetHandler() {
        if (level == null) {
            return null;
        }
        BlockPos target = targetPos();
        Direction side = WarehouseStationBlock.connectedDirection(getBlockState());
        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, target, side);
        return handler != null ? handler
            : level.getCapability(Capabilities.ItemHandler.BLOCK, target, null);
    }

    /** 直接访问所贴容器的物品处理器；不依赖 Packager 的目标缓存。 */
    public IItemHandler itemHandler() {
        return targetHandler();
    }

    public IFluidHandler targetFluidHandler() {
        if (level == null) {
            return null;
        }
        BlockPos target = targetPos();
        Direction side = WarehouseStationBlock.connectedDirection(getBlockState());
        IFluidHandler handler = level.getCapability(Capabilities.FluidHandler.BLOCK, target, side);
        return handler != null ? handler
            : level.getCapability(Capabilities.FluidHandler.BLOCK, target, null);
    }

    public CapacitySnapshot capacitySnapshot() {
        if (level == null || level.isClientSide) {
            return CapacitySnapshots.empty();
        }
        BlockEntity target = target();
        if (target instanceof CapacityProvider provider) {
            return provider.capacitySnapshot();
        }
        IItemHandler handler = targetHandler();
        return handler == null ? CapacitySnapshots.empty() : CapacitySnapshots.forItemHandler(handler);
    }

    public List<ItemStack> contents() {
        List<ItemStack> stacks = new ArrayList<>();
        if (level == null || level.isClientSide) {
            return stacks;
        }
        BlockEntity target = target();
        if (target instanceof VaultBlockEntity vault) {
            VaultBlockEntity controller = vault.getControllerBE() instanceof VaultBlockEntity resolved
                ? resolved : vault;
            for (VaultBlockEntity part : controller.parts()) {
                appendNonEmpty(part.getInventoryOfBlock(), stacks);
            }
            return stacks;
        }
        IItemHandler handler = targetHandler();
        if (handler != null) {
            appendNonEmpty(handler, stacks);
        }
        return stacks;
    }

    /** 真实数量库存，供仓库管理员 UI 使用；contents() 只保留同类亲和用的原型。 */
    public List<ItemStack> stockContents() {
        List<ItemStack> stacks = new ArrayList<>();
        if (level == null || level.isClientSide) {
            return stacks;
        }
        BlockEntity target = target();
        if (target instanceof VaultBlockEntity vault) {
            VaultBlockEntity controller = vault.getControllerBE() instanceof VaultBlockEntity resolved
                ? resolved : vault;
            for (VaultBlockEntity part : controller.parts()) {
                appendActual(part.getInventoryOfBlock(), stacks);
            }
            return stacks;
        }
        IItemHandler handler = targetHandler();
        if (handler != null) {
            appendActual(handler, stacks);
        }
        return stacks;
    }

    private static void appendActual(IItemHandler handler, List<ItemStack> out) {
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                out.add(stack.copy());
            }
        }
    }

    private static void appendNonEmpty(IItemHandler handler, List<ItemStack> out) {
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                out.add(stack.copyWithCount(1));
            }
        }
    }

    public List<FluidStack> fluidContents() {
        IFluidHandler handler = targetFluidHandler();
        List<FluidStack> result = new ArrayList<>();
        if (handler == null) {
            return result;
        }
        for (int tank = 0; tank < handler.getTanks(); tank++) {
            FluidStack fluid = handler.getFluidInTank(tank);
            if (fluid.isEmpty()) {
                continue;
            }
            FluidStack found = null;
            for (FluidStack existing : result) {
                if (FluidStack.isSameFluidSameComponents(existing, fluid)) {
                    found = existing;
                    break;
                }
            }
            if (found == null) {
                result.add(fluid.copy());
            } else {
                found.grow(fluid.getAmount());
            }
        }
        return result;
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
        tag.putLong("Version", version);
        tag.putInt("Conflicts", InboundNetwork.ConflictReason.mask(conflictReasons));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        address = tag.getString("Address");
        frequency = tag.hasUUID("Freq") ? tag.getUUID("Freq") : null;
        version = tag.getLong("Version");
        conflictReasons = InboundNetwork.ConflictReason.fromMask(tag.getInt("Conflicts"));
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide) {
            WarehouseStationHighlightClient.track(worldPosition);
        }
        if (level != null && !level.isClientSide && !address.isBlank()) {
            if (!InboundNetwork.register(this)) {
                CreateVaultLogistics.LOGGER.debug(
                    "[inbound] station conflict at {} address='{}': {}",
                    worldPosition, address, conflictReasons);
            }
            if (level instanceof net.minecraft.server.level.ServerLevel serverLevel && frequency != null) {
                WarehouseLedger.markDirty(serverLevel, frequency, address);
            }
        }
    }

    @Override
    public void setRemoved() {
        if (level != null && level.isClientSide) {
            WarehouseStationHighlightClient.untrack(worldPosition);
        }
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

