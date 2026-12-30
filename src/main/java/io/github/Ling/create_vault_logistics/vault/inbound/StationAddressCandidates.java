package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.simibubi.create.content.equipment.clipboard.ClipboardEntry;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/**
 * Server-side address policy for the Warehouse Station editor and clipboard quick-fill.
 *
 * <p>The clipboard suggestions themselves are gathered on the client by
 * {@code StationAddressEditBox}, just like Create's own address quick-input. The
 * server tells the screen which addresses are already used by another station on the
 * same logistics network so they can be filtered out. The same occupancy rules are
 * reused when a held clipboard right-clicks a station to pick the first usable entry.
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

    /**
     * The first unchecked {@code #address} entry in the held clipboard that is not
     * occupied on this station's network and is not the station's current address.
     * Pages and entries are walked in clipboard order. The current address is skipped
     * so repeated right-clicks advance instead of re-applying the same value.
     *
     * <p>Same address rules as the address editor: staging addresses are outbound-only
     * and may repeat, so they are not treated as occupied by this lookup.
     */
    public static String nextClipboardAddress(ServerLevel level, WarehouseStationBlockEntity station,
                                              ItemStack clipboard) {
        if (level == null || station == null || clipboard == null || clipboard.isEmpty()) {
            return null;
        }
        Set<String> unavailable = new LinkedHashSet<>(occupiedAddresses(level, station));
        if (station.address() != null && !station.address().isBlank()) {
            unavailable.add(station.address());
        }
        for (List<ClipboardEntry> page : ClipboardEntry.readAll(clipboard.getComponents())) {
            for (ClipboardEntry entry : page) {
                if (entry.checked || entry.text == null) {
                    continue;
                }
                String text = entry.text.getString();
                if (!text.startsWith("#") || text.length() == 1) {
                    continue;
                }
                String address = text.substring(1).trim();
                if (address.isBlank() || unavailable.contains(address)) {
                    continue;
                }
                return address;
            }
        }
        return null;
    }
}
