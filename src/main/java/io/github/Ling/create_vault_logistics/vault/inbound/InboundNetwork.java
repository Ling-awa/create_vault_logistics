package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * 服务端仓储站点注册表：dimension -> frequency -> address -> stations。
 *
 * <p>只有绑定同一物流网络频率的站点和检查站才能互相看到。
 *
 * <p>普通存储地址仍然唯一；但检查站的 staging 地址是“分拣仓库”标记，允许多个站点
 * 共用同一个地址。检查站启动/修改地址时会把自己的 staging 地址登记到
 * {@link #STAGING_ADDRESSES}，站点注册时据此决定是否允许重复。
 */
public final class InboundNetwork {

    private static final Map<ResourceKey<Level>, Map<UUID, Map<String, List<WarehouseStationBlockEntity>>>> STATIONS =
        new HashMap<>();

    /** 检查站声明的分拣地址：这些地址下的站点是分拣仓库，不是存储仓库。 */
    private static final Map<ResourceKey<Level>, Map<UUID, Set<String>>> STAGING_ADDRESSES =
        new HashMap<>();

    private InboundNetwork() {
    }

    public static boolean register(WarehouseStationBlockEntity station) {
        if (!(station.getLevel() instanceof ServerLevel level)) {
            return false;
        }
        String address = station.address();
        UUID frequency = station.frequency();
        if (address.isBlank() || frequency == null) {
            return false;
        }
        Map<String, List<WarehouseStationBlockEntity>> stations = stationsAt(level, frequency);
        List<WarehouseStationBlockEntity> atAddress =
            stations.computeIfAbsent(address, ignored -> new ArrayList<>());
        if (!atAddress.isEmpty() && atAddress.contains(station)) {
            return true;
        }
        // One station per container: two stations on the same vault would double-count
        // its contents and free capacity in every planner.
        net.minecraft.core.BlockPos container = station.containerKey();
        if (container != null) {
            for (List<WarehouseStationBlockEntity> registered : stations.values()) {
                for (WarehouseStationBlockEntity other : registered) {
                    if (other != station && container.equals(other.containerKey())) {
                        return false;
                    }
                }
            }
        }
        // Storage addresses must stay unique. The checkpoint's staging address is a
        // marker for sorting warehouses, so any number of stations may share it.
        if (!atAddress.isEmpty() && !isStagingAddress(level, frequency, address)) {
            return false;
        }
        atAddress.add(station);
        return true;
    }

    public static void unregister(WarehouseStationBlockEntity station) {
        if (!(station.getLevel() instanceof ServerLevel level)) {
            return;
        }
        UUID frequency = station.frequency();
        if (frequency == null) {
            return;
        }
        Map<UUID, Map<String, List<WarehouseStationBlockEntity>>> byFrequency = STATIONS.get(level.dimension());
        if (byFrequency == null) {
            return;
        }
        Map<String, List<WarehouseStationBlockEntity>> stations = byFrequency.get(frequency);
        if (stations == null) {
            return;
        }
        List<WarehouseStationBlockEntity> atAddress = stations.get(station.address());
        if (atAddress != null) {
            atAddress.remove(station);
            if (atAddress.isEmpty()) {
                stations.remove(station.address());
            }
        }
        if (stations.isEmpty()) {
            byFrequency.remove(frequency);
        }
        if (byFrequency.isEmpty()) {
            STATIONS.remove(level.dimension());
        }
    }

    public static List<WarehouseStationBlockEntity> stations(Level level, UUID frequency) {
        if (level.isClientSide || frequency == null) {
            return List.of();
        }
        Map<UUID, Map<String, List<WarehouseStationBlockEntity>>> byFrequency = STATIONS.get(level.dimension());
        if (byFrequency == null) {
            return List.of();
        }
        Map<String, List<WarehouseStationBlockEntity>> stations = byFrequency.get(frequency);
        if (stations == null) {
            return List.of();
        }
        List<WarehouseStationBlockEntity> result = new ArrayList<>();
        for (List<WarehouseStationBlockEntity> atAddress : stations.values()) {
            result.addAll(atAddress);
        }
        return result;
    }

    /** 当前维度所有已注册站点；库存审计/命令用。 */
    public static List<WarehouseStationBlockEntity> allStations(Level level) {
        if (level.isClientSide) {
            return List.of();
        }
        Map<UUID, Map<String, List<WarehouseStationBlockEntity>>> byFrequency = STATIONS.get(level.dimension());
        if (byFrequency == null) {
            return List.of();
        }
        List<WarehouseStationBlockEntity> result = new ArrayList<>();
        for (Map<String, List<WarehouseStationBlockEntity>> stations : byFrequency.values()) {
            for (List<WarehouseStationBlockEntity> atAddress : stations.values()) {
                result.addAll(atAddress);
            }
        }
        return result;
    }

    public static WarehouseStationBlockEntity station(Level level, UUID frequency, String address) {
        List<WarehouseStationBlockEntity> atAddress = stationsAt(level, frequency, address);
        return atAddress.isEmpty() ? null : atAddress.get(0);
    }

    /** 某个分拣地址下的所有站点（分拣仓库）。 */
    public static List<WarehouseStationBlockEntity> stagingStations(Level level, UUID frequency, String address) {
        return stationsAt(level, frequency, address);
    }

    public static void registerStagingAddress(Level level, UUID frequency, String address) {
        if (level.isClientSide || frequency == null || address == null || address.isBlank()) {
            return;
        }
        STAGING_ADDRESSES
            .computeIfAbsent(level.dimension(), ignored -> new HashMap<>())
            .computeIfAbsent(frequency, ignored -> new HashSet<>())
            .add(address);
    }

    public static void unregisterStagingAddress(Level level, UUID frequency, String address) {
        if (level.isClientSide || frequency == null || address == null || address.isBlank()) {
            return;
        }
        Map<UUID, Set<String>> byFrequency = STAGING_ADDRESSES.get(level.dimension());
        if (byFrequency == null) {
            return;
        }
        Set<String> addresses = byFrequency.get(frequency);
        if (addresses != null) {
            addresses.remove(address);
            if (addresses.isEmpty()) {
                byFrequency.remove(frequency);
            }
        }
        if (byFrequency.isEmpty()) {
            STAGING_ADDRESSES.remove(level.dimension());
        }
    }

    public static boolean isStagingAddress(Level level, UUID frequency, String address) {
        if (level.isClientSide || frequency == null || address == null || address.isBlank()) {
            return false;
        }
        Map<UUID, Set<String>> byFrequency = STAGING_ADDRESSES.get(level.dimension());
        if (byFrequency == null) {
            return false;
        }
        Set<String> addresses = byFrequency.get(frequency);
        return addresses != null && addresses.contains(address);
    }

    private static Map<String, List<WarehouseStationBlockEntity>> stationsAt(Level level, UUID frequency) {
        return STATIONS
            .computeIfAbsent(level.dimension(), ignored -> new HashMap<>())
            .computeIfAbsent(frequency, ignored -> new HashMap<>());
    }

    private static List<WarehouseStationBlockEntity> stationsAt(Level level, UUID frequency, String address) {
        if (level.isClientSide || frequency == null || address == null || address.isBlank()) {
            return List.of();
        }
        Map<UUID, Map<String, List<WarehouseStationBlockEntity>>> byFrequency = STATIONS.get(level.dimension());
        if (byFrequency == null) {
            return List.of();
        }
        Map<String, List<WarehouseStationBlockEntity>> stations = byFrequency.get(frequency);
        if (stations == null) {
            return List.of();
        }
        List<WarehouseStationBlockEntity> atAddress = stations.get(address);
        return atAddress == null ? List.of() : List.copyOf(atAddress);
    }

    public static void clearAll() {
        STATIONS.clear();
        STAGING_ADDRESSES.clear();
    }
}
