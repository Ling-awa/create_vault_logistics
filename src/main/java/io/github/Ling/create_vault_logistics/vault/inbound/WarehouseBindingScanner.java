package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.List;

import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import com.simibubi.create.content.logistics.vault.ItemVaultBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour;
import com.simibubi.create.content.logistics.packagerLink.PackagerLinkBlock;
import com.simibubi.create.content.logistics.packagerLink.PackagerLinkBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;

/** 把一个仓库站点和它目标容器上的打包机合并成一个绑定。 */
public final class WarehouseBindingScanner {

    private WarehouseBindingScanner() {
    }

    public static List<WarehouseBinding> scan(Level level, java.util.UUID frequency,
                                               List<WarehouseStationBlockEntity> stations) {
        List<WarehouseBinding> result = new ArrayList<>();
        java.util.Map<BlockPos, WarehouseStationBlockEntity> stationByContainer = new java.util.LinkedHashMap<>();
        java.util.Map<BlockPos, List<PackagerBlockEntity>> packagersByContainer = new java.util.LinkedHashMap<>();

        for (WarehouseStationBlockEntity station : stations) {
            BlockEntity target = station.target();
            if (target == null) {
                continue;
            }
            stationByContainer.putIfAbsent(containerKey(target), station);
        }

        // 1) 当前网络上的打包机
        for (LogisticallyLinkedBehaviour link : LogisticallyLinkedBehaviour.getAllPresent(frequency, false)) {
            if (!(link.blockEntity instanceof PackagerLinkBlockEntity linkEntity)) {
                continue;
            }
            PackagerBlockEntity packager = linkEntity.getPackager();
            if (packager != null) {
                addPackager(level, packagersByContainer, packager);
            }
        }

        // 2) 站点目标容器周围扫描，补上未接入/错网络的打包机
        for (WarehouseStationBlockEntity station : stations) {
            BlockEntity target = station.target();
            if (target == null) {
                continue;
            }
            BlockPos key = containerKey(target);
            for (BlockPos part : station.containerBlocks()) {
                for (net.minecraft.core.Direction direction : net.minecraft.core.Direction.values()) {
                    BlockEntity neighbor = level.getBlockEntity(part.relative(direction));
                    if (!(neighbor instanceof PackagerBlockEntity packager)) {
                        continue;
                    }
                    BlockPos packagerKey = packagerContainer(level, packager);
                    if (packagerKey == null || key.equals(packagerKey)) {
                        // Large vault parts can make the Packager's target-inventory
                        // lookup point at a different part. Adjacency to any station
                        // part is still sufficient to bind it to this station.
                        List<PackagerBlockEntity> list = packagersByContainer
                            .computeIfAbsent(key, ignored -> new ArrayList<>());
                        if (list.stream().noneMatch(existing ->
                            existing.getBlockPos().equals(packager.getBlockPos()))) {
                            list.add(packager);
                        }
                    }
                }
            }
        }

        // 3) 站点先出结果（包括没有打包机的站点）
        for (java.util.Map.Entry<BlockPos, WarehouseStationBlockEntity> entry : stationByContainer.entrySet()) {
            WarehouseStationBlockEntity station = entry.getValue();
            List<PackagerBlockEntity> packagers =
                packagersByContainer.getOrDefault(entry.getKey(), List.of());
            WarehouseBindingStatus status = statusOf(level, frequency, packagers);
            result.add(new WarehouseBinding(station.address(), entry.getKey(), packagers, status));
        }

        // 4) 网络上存在、但目标容器没有站点的打包机
        for (java.util.Map.Entry<BlockPos, List<PackagerBlockEntity>> entry : packagersByContainer.entrySet()) {
            if (stationByContainer.containsKey(entry.getKey())) {
                continue;
            }
            result.add(new WarehouseBinding("", entry.getKey(), entry.getValue(), WarehouseBindingStatus.NO_STATION));
        }
        return result;
    }

    private static void addPackager(Level level, java.util.Map<BlockPos, List<PackagerBlockEntity>> map,
                                    PackagerBlockEntity packager) {
        BlockPos container = packagerContainer(level, packager);
        if (container == null) {
            return;
        }
        List<PackagerBlockEntity> list = map.computeIfAbsent(container, ignored -> new ArrayList<>());
        if (list.stream().noneMatch(existing -> existing.getBlockPos().equals(packager.getBlockPos()))) {
            list.add(packager);
        }
    }

    private static BlockPos packagerContainer(Level level, PackagerBlockEntity packager) {
        try {
            BlockPos target = packager.targetInventory.getTarget().getOpposite().getPos();
            BlockEntity targetBe = level.getBlockEntity(target);
            return targetBe == null ? null : containerKey(targetBe);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    public static BlockPos containerKey(BlockEntity target) {
        if (target instanceof VaultBlockEntity vault) {
            VaultBlockEntity controller = vault.getControllerBE() instanceof VaultBlockEntity resolved
                ? resolved : vault;
            return controller.getBlockPos();
        }
        // Create's own large item vault also needs canonicalizing; otherwise a
        // station on one part and a Packager on another part never match.
        if (target instanceof ItemVaultBlockEntity vault) {
            ItemVaultBlockEntity controller = vault.getControllerBE();
            return controller == null ? target.getBlockPos() : controller.getBlockPos();
        }
        if (target instanceof ChestBlockEntity chest) {
            return chestKey(chest);
        }
        return target.getBlockPos();
    }

    /** Both halves of a vanilla double chest share one canonical container position. */
    private static BlockPos chestKey(ChestBlockEntity chest) {
        BlockState state = chest.getBlockState();
        if (!state.hasProperty(ChestBlock.TYPE)
            || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) {
            return chest.getBlockPos();
        }
        BlockPos other = chest.getBlockPos().relative(ChestBlock.getConnectedDirection(state));
        if (chest.getLevel() == null
            || !(chest.getLevel().getBlockEntity(other) instanceof ChestBlockEntity)) {
            return chest.getBlockPos();
        }
        // Use the LEFT half as the owner so both halves resolve to the same key.
        return state.getValue(ChestBlock.TYPE) == ChestType.LEFT
            ? chest.getBlockPos() : other;
    }

    private static WarehouseBindingStatus statusOf(Level level, java.util.UUID frequency,
                                                   List<PackagerBlockEntity> packagers) {
        if (packagers.isEmpty()) {
            return WarehouseBindingStatus.NO_PACKAGER;
        }
        boolean wrongNetwork = false;
        boolean offline = false;
        for (PackagerBlockEntity packager : packagers) {
            java.util.Set<java.util.UUID> frequencies = linkFrequencies(level, packager);
            if (frequencies.isEmpty()) {
                offline = true;
                continue;
            }
            if (!frequencies.contains(frequency)) {
                wrongNetwork = true;
                continue;
            }
            // Any same-network packager is enough; no specific package transport
            // (frogport, chain conveyor, etc.) is required here.
            return WarehouseBindingStatus.READY;
        }
        if (wrongNetwork) {
            return WarehouseBindingStatus.WRONG_NETWORK;
        }
        if (offline) {
            return WarehouseBindingStatus.PACKAGER_OFFLINE;
        }
        return WarehouseBindingStatus.NO_PACKAGER;
    }

    /** Packagers whose attached Stock Link belongs to this network. */
    public static List<PackagerBlockEntity> onNetwork(Level level, java.util.UUID frequency,
                                                      List<PackagerBlockEntity> packagers) {
        if (level == null || frequency == null || packagers == null || packagers.isEmpty()) {
            return List.of();
        }
        List<PackagerBlockEntity> result = new ArrayList<>();
        for (PackagerBlockEntity packager : packagers) {
            if (packager != null && packager.getLevel() == level
                && linkFrequencies(level, packager).contains(frequency)) {
                result.add(packager);
            }
        }
        return List.copyOf(result);
    }

    private static java.util.Set<java.util.UUID> linkFrequencies(Level level, PackagerBlockEntity packager) {
        java.util.Set<java.util.UUID> frequencies = new java.util.HashSet<>();
        for (net.minecraft.core.Direction direction : net.minecraft.core.Direction.values()) {
            BlockPos linkPos = packager.getBlockPos().relative(direction);
            BlockEntity neighbor = level.getBlockEntity(linkPos);
            if (!(neighbor instanceof PackagerLinkBlockEntity link)) {
                continue;
            }
            // A Stock Link only services a packager when its inscribed face points
            // at this packager. An adjacent link facing the other way belongs to a
            // different packager and must not make this one network-connected.
            if (PackagerLinkBlock.getConnectedDirection(level.getBlockState(linkPos)) != direction) {
                continue;
            }
            frequencies.add(link.behaviour.freqId);
        }
        return frequencies;
    }
}
