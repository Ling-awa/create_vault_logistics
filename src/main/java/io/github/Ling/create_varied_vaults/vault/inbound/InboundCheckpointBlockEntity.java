package io.github.Ling.create_varied_vaults.vault.inbound;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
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
        if (frequency == null) {
            player.displayClientMessage(Component.translatable(
                "create_varied_vaults.checkpoint.no_frequency"), true);
            return;
        }
        List<ItemStack> incoming = readIncoming();
        if (incoming.isEmpty()) {
            player.displayClientMessage(Component.translatable(
                "create_varied_vaults.checkpoint.no_packages"), true);
            return;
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
                station.capacitySnapshot()
            ));
        }
        if (candidates.isEmpty()) {
            player.displayClientMessage(Component.translatable(
                "create_varied_vaults.checkpoint.no_stations"), true);
            return;
        }

        ShipmentPlan plan = ShipmentPlanner.plan(level, incoming, candidates);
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
