package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * 服务端仓储站点注册表：dimension -> frequency -> address -> stations。
 *
 * <p>只有绑定同一物流网络频率的站点和检查站才能互相看到。注册表保留同网络的
 * 所有站点（包括冲突站点），查询分拣目标时再过滤掉有冲突的站点；这样 GUI、
 * 护目镜和诊断命令可以看到冲突，但分拣不会向冲突容器发送包裹。
 *
 * <p>普通存储地址仍然唯一；检查站的 staging 地址是“分拣仓库”标记，允许多个站点
 * 共用同一个地址。同一容器上挂多个站点始终是冲突。
 */
public final class InboundNetwork {

    public enum ConflictReason {
        /** Two storage stations on the same network use the same address. */
        DUPLICATE_ADDRESS,
        /** Two stations of the same network are attached to the same container/vault. */
        SHARED_CONTAINER;

        public static int mask(Set<ConflictReason> reasons) {
            int mask = 0;
            for (ConflictReason reason : reasons) {
                mask |= 1 << reason.ordinal();
            }
            return mask;
        }

        public static Set<ConflictReason> fromMask(int mask) {
            Set<ConflictReason> reasons = EnumSet.noneOf(ConflictReason.class);
            for (ConflictReason reason : values()) {
                if ((mask & (1 << reason.ordinal())) != 0) {
                    reasons.add(reason);
                }
            }
            return Set.copyOf(reasons);
        }

        public String translationKey() {
            return switch (this) {
                case DUPLICATE_ADDRESS -> "create_vault_logistics.gui.conflict_duplicate_address";
                case SHARED_CONTAINER -> "create_vault_logistics.gui.conflict_shared_container";
            };
        }
    }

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
            removeStation(level, station);
            station.clearRegistration();
            return false;
        }
        BlockPos container = station.containerKey();
        if (station.isRegistrationCurrent(frequency, address, container)) {
            return station.conflictReasons().isEmpty();
        }
        removeStation(level, station);
        Map<String, List<WarehouseStationBlockEntity>> stations = stationsAt(level, frequency);
        stations.computeIfAbsent(address, ignored -> new ArrayList<>()).add(station);
        refreshConflicts(level, frequency);
        station.markRegistration(frequency, address, container);
        return station.conflictReasons().isEmpty();
    }

    public static void unregister(WarehouseStationBlockEntity station) {
        if (!(station.getLevel() instanceof ServerLevel level)) {
            return;
        }
        UUID frequency = station.frequency();
        removeStation(level, station);
        station.clearRegistration();
        if (frequency != null) {
            refreshConflicts(level, frequency);
        }
    }

    private static void removeStation(ServerLevel level, WarehouseStationBlockEntity station) {
        Map<UUID, Map<String, List<WarehouseStationBlockEntity>>> byFrequency =
            STATIONS.get(level.dimension());
        if (byFrequency == null) {
            return;
        }
        for (Map<String, List<WarehouseStationBlockEntity>> byAddress : byFrequency.values()) {
            for (List<WarehouseStationBlockEntity> stations : byAddress.values()) {
                stations.removeIf(candidate -> candidate == station);
            }
            byAddress.values().removeIf(List::isEmpty);
        }
        byFrequency.values().removeIf(Map::isEmpty);
        if (byFrequency.isEmpty()) {
            STATIONS.remove(level.dimension());
        }
    }

    /**
     * Recompute conflict flags for every station on this network. Staging-address
     * duplicates are allowed; same-container duplicates are not.
     */
    private static void refreshConflicts(ServerLevel level, UUID frequency) {
        Map<String, List<WarehouseStationBlockEntity>> byAddress = stationsAt(level, frequency);
        List<WarehouseStationBlockEntity> all = new ArrayList<>();
        for (List<WarehouseStationBlockEntity> group : byAddress.values()) {
            all.addAll(group);
        }
        Map<WarehouseStationBlockEntity, Set<ConflictReason>> reasons = new HashMap<>();
        for (WarehouseStationBlockEntity station : all) {
            reasons.put(station, EnumSet.noneOf(ConflictReason.class));
        }
        for (Map.Entry<String, List<WarehouseStationBlockEntity>> entry : byAddress.entrySet()) {
            if (entry.getValue().size() > 1
                && !isStagingAddress(level, frequency, entry.getKey())) {
                for (WarehouseStationBlockEntity station : entry.getValue()) {
                    reasons.get(station).add(ConflictReason.DUPLICATE_ADDRESS);
                }
            }
        }
        Map<BlockPos, List<WarehouseStationBlockEntity>> byContainer = new HashMap<>();
        for (WarehouseStationBlockEntity station : all) {
            BlockPos container = station.containerKey();
            if (container != null) {
                byContainer.computeIfAbsent(container, ignored -> new ArrayList<>()).add(station);
            }
        }
        for (List<WarehouseStationBlockEntity> group : byContainer.values()) {
            if (group.size() > 1) {
                for (WarehouseStationBlockEntity station : group) {
                    reasons.get(station).add(ConflictReason.SHARED_CONTAINER);
                }
            }
        }
        for (WarehouseStationBlockEntity station : all) {
            station.setConflictReasons(reasons.get(station));
        }
    }

    public static List<WarehouseStationBlockEntity> stations(Level level, UUID frequency) {
        return allStations(level, frequency).stream()
            .filter(station -> station.conflictReasons().isEmpty())
            .toList();
    }

    /** All stations on the network, including conflicted ones, for diagnostics/GUI policy. */
    public static List<WarehouseStationBlockEntity> allStations(Level level, UUID frequency) {
        if (level.isClientSide || frequency == null) {
            return List.of();
        }
        Map<UUID, Map<String, List<WarehouseStationBlockEntity>>> byFrequency =
            STATIONS.get(level.dimension());
        if (byFrequency == null) {
            return List.of();
        }
        Map<String, List<WarehouseStationBlockEntity>> byAddress = byFrequency.get(frequency);
        if (byAddress == null) {
            return List.of();
        }
        List<WarehouseStationBlockEntity> result = new ArrayList<>();
        for (List<WarehouseStationBlockEntity> stations : byAddress.values()) {
            result.addAll(stations);
        }
        return result;
    }

    /** Current-dimension stations regardless of frequency; diagnostics/audit use. */
    public static List<WarehouseStationBlockEntity> allStations(Level level) {
        if (level.isClientSide) {
            return List.of();
        }
        Map<UUID, Map<String, List<WarehouseStationBlockEntity>>> byFrequency =
            STATIONS.get(level.dimension());
        if (byFrequency == null) {
            return List.of();
        }
        List<WarehouseStationBlockEntity> result = new ArrayList<>();
        for (Map<String, List<WarehouseStationBlockEntity>> byAddress : byFrequency.values()) {
            for (List<WarehouseStationBlockEntity> stations : byAddress.values()) {
                result.addAll(stations);
            }
        }
        return result;
    }

    /** Stations that may actually take part in sorting or ledger accounting. */
    public static List<WarehouseStationBlockEntity> validStations(Level level) {
        return allStations(level).stream()
            .filter(station -> station.conflictReasons().isEmpty())
            .toList();
    }

    public static WarehouseStationBlockEntity station(Level level, UUID frequency, String address) {
        List<WarehouseStationBlockEntity> atAddress = stationsAt(level, frequency, address);
        for (WarehouseStationBlockEntity station : atAddress) {
            if (station.conflictReasons().isEmpty()) {
                return station;
            }
        }
        return null;
    }

    /** 某个分拣地址下的所有有效站点（分拣仓库）。 */
    public static List<WarehouseStationBlockEntity> stagingStations(Level level, UUID frequency,
                                                                    String address) {
        return stationsAt(level, frequency, address).stream()
            .filter(station -> station.conflictReasons().isEmpty())
            .toList();
    }

    public static Set<ConflictReason> conflictsForAddress(Level level, UUID frequency,
                                                           String address) {
        if (level.isClientSide || frequency == null || address == null || address.isBlank()) {
            return Set.of();
        }
        Set<ConflictReason> reasons = EnumSet.noneOf(ConflictReason.class);
        for (WarehouseStationBlockEntity station : allStations(level, frequency)) {
            if (station.address().equals(address)) {
                reasons.addAll(station.conflictReasons());
            }
        }
        return Set.copyOf(reasons);
    }

    public static void registerStagingAddress(Level level, UUID frequency, String address) {
        if (level.isClientSide || frequency == null || address == null || address.isBlank()) {
            return;
        }
        STAGING_ADDRESSES
            .computeIfAbsent(level.dimension(), ignored -> new HashMap<>())
            .computeIfAbsent(frequency, ignored -> new HashSet<>())
            .add(address);
        if (level instanceof ServerLevel server) {
            refreshConflicts(server, frequency);
        }
    }

    public static void unregisterStagingAddress(Level level, UUID frequency, String address) {
        if (level.isClientSide || frequency == null || address == null || address.isBlank()) {
            return;
        }
        Map<UUID, Set<String>> byFrequency = STAGING_ADDRESSES.get(level.dimension());
        if (byFrequency != null) {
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
        if (level instanceof ServerLevel server) {
            refreshConflicts(server, frequency);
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

    private static List<WarehouseStationBlockEntity> stationsAt(Level level, UUID frequency,
                                                                 String address) {
        if (level.isClientSide || frequency == null || address == null || address.isBlank()) {
            return List.of();
        }
        Map<UUID, Map<String, List<WarehouseStationBlockEntity>>> byFrequency =
            STATIONS.get(level.dimension());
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
        for (Map<UUID, Map<String, List<WarehouseStationBlockEntity>>> byFrequency
            : STATIONS.values()) {
            for (Map<String, List<WarehouseStationBlockEntity>> byAddress : byFrequency.values()) {
                for (List<WarehouseStationBlockEntity> stations : byAddress.values()) {
                    for (WarehouseStationBlockEntity station : stations) {
                        station.clearRegistration();
                    }
                }
            }
        }
        STATIONS.clear();
        STAGING_ADDRESSES.clear();
    }
}
