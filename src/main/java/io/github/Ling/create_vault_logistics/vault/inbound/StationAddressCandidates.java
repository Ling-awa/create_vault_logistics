package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.server.level.ServerLevel;

/**
 * Server-side address policy for the Warehouse Station editor.
 *
 * <p>The clipboard suggestions themselves are gathered on the client by
 * {@code StationAddressEditBox}, just like Create's own address quick-input. The
 * server only needs to tell the screen which addresses are already used by another
 * station on the same logistics network so they can be filtered out.
 */
public final class StationAddressCandidates {

    private StationAddressCandidates() {
    }

    public static List<String> occupiedAddresses(ServerLevel level,
                                                 WarehouseStationBlockEntity station) {
        if (level == null || station == null || station.frequency() == null) {
            return List.of();
        }
        Set<String> occupied = new LinkedHashSet<>();
        for (WarehouseStationBlockEntity other : InboundNetwork.allStations(level, station.frequency())) {
            if (other == null || other.isRemoved() || other == station) {
                continue;
            }
            String address = other.address();
            // Transit (staging) stations are outbound-only and may share an address.
            // Only storage addresses are exclusive network-wide.
            if (address != null && !address.isBlank()
                && !InboundNetwork.isStagingAddress(level, station.frequency(), address)) {
                occupied.add(address);
            }
        }
        return List.copyOf(occupied);
    }
}
