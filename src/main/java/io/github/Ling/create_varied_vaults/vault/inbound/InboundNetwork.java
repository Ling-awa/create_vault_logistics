package io.github.Ling.create_varied_vaults.vault.inbound;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * 服务端仓储站点注册表：address -> 站点。
 *
 * <p>P1 只做同服务端、已加载站点；检查站/远方仓库的持久化广告数据以后再加。
 */
public final class InboundNetwork {

    private static final Map<ResourceKey<Level>, Map<String, WarehouseStationBlockEntity>> STATIONS =
        new HashMap<>();

    private InboundNetwork() {
    }

    public static boolean register(WarehouseStationBlockEntity station) {
        if (!(station.getLevel() instanceof ServerLevel level)) {
            return false;
        }
        String address = station.address();
        if (address.isBlank()) {
            return false;
        }
        Map<String, WarehouseStationBlockEntity> stations =
            STATIONS.computeIfAbsent(level.dimension(), ignored -> new HashMap<>());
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
        Map<String, WarehouseStationBlockEntity> stations = STATIONS.get(level.dimension());
        if (stations == null) {
            return;
        }
        stations.remove(station.address(), station);
        if (stations.isEmpty()) {
            STATIONS.remove(level.dimension());
        }
    }

    public static List<WarehouseStationBlockEntity> stations(Level level) {
        if (level.isClientSide) {
            return List.of();
        }
        Map<String, WarehouseStationBlockEntity> stations = STATIONS.get(level.dimension());
        return stations == null ? List.of() : new ArrayList<>(stations.values());
    }

    public static WarehouseStationBlockEntity station(Level level, String address) {
        if (level.isClientSide) {
            return null;
        }
        Map<String, WarehouseStationBlockEntity> stations = STATIONS.get(level.dimension());
        return stations == null ? null : stations.get(address);
    }

    public static void clearAll() {
        STATIONS.clear();
    }
}
