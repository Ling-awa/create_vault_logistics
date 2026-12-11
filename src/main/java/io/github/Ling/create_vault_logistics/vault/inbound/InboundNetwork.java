package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * 服务端仓储站点注册表：dimension -> frequency -> address -> station。
 *
 * <p>只有绑定同一物流网络频率的站点和检查站才能互相看到。
 */
public final class InboundNetwork {

    private static final Map<ResourceKey<Level>, Map<UUID, Map<String, WarehouseStationBlockEntity>>> STATIONS =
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
        Map<UUID, Map<String, WarehouseStationBlockEntity>> byFrequency =
            STATIONS.computeIfAbsent(level.dimension(), ignored -> new HashMap<>());
        Map<String, WarehouseStationBlockEntity> stations =
            byFrequency.computeIfAbsent(frequency, ignored -> new HashMap<>());
        WarehouseStationBlockEntity existing = stations.get(address);
        if (existing != null && existing != station) {
            return false;
        }
        stations.put(address, station);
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
        Map<UUID, Map<String, WarehouseStationBlockEntity>> byFrequency = STATIONS.get(level.dimension());
        if (byFrequency == null) {
            return;
        }
        Map<String, WarehouseStationBlockEntity> stations = byFrequency.get(frequency);
        if (stations == null) {
            return;
        }
        stations.remove(station.address(), station);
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
        Map<UUID, Map<String, WarehouseStationBlockEntity>> byFrequency = STATIONS.get(level.dimension());
        if (byFrequency == null) {
            return List.of();
        }
        Map<String, WarehouseStationBlockEntity> stations = byFrequency.get(frequency);
        return stations == null ? List.of() : new ArrayList<>(stations.values());
    }

    /** 当前维度所有已注册站点；库存审计/命令用。 */
    public static List<WarehouseStationBlockEntity> allStations(Level level) {
        if (level.isClientSide) {
            return List.of();
        }
        Map<UUID, Map<String, WarehouseStationBlockEntity>> byFrequency = STATIONS.get(level.dimension());
        if (byFrequency == null) {
            return List.of();
        }
        List<WarehouseStationBlockEntity> result = new ArrayList<>();
        for (Map<String, WarehouseStationBlockEntity> stations : byFrequency.values()) {
            result.addAll(stations.values());
        }
        return result;
    }

    public static WarehouseStationBlockEntity station(Level level, UUID frequency, String address) {
        if (level.isClientSide || frequency == null) {
            return null;
        }
        Map<UUID, Map<String, WarehouseStationBlockEntity>> byFrequency = STATIONS.get(level.dimension());
        if (byFrequency == null) {
            return null;
        }
        Map<String, WarehouseStationBlockEntity> stations = byFrequency.get(frequency);
        return stations == null ? null : stations.get(address);
    }

    public static void clearAll() {
        STATIONS.clear();
    }
}
