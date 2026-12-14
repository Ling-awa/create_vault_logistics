package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.equipment.clipboard.ClipboardEntry;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Builds the address suggestions shown in the Warehouse Station screen.
 *
 * <p>Only addresses written on clipboards the player is carrying are suggestions. Addresses
 * already used by another station on the same logistics network are filtered out, so
 * accepting a suggestion cannot silently create a duplicate storage address.
 */
public final class StationAddressCandidates {

    private static final int MAX_CANDIDATES = 4;

    private StationAddressCandidates() {
    }

    public static List<String> forStation(ServerLevel level, Player player,
                                          WarehouseStationBlockEntity station) {
        if (level == null || player == null || station == null) {
            return List.of();
        }
        LinkedHashSet<String> candidates = clipboardAddresses(player);
        if (candidates.isEmpty()) {
            return List.of();
        }

        Set<String> occupied = new LinkedHashSet<>();
        String current = station.address();
        if (current != null && !current.isBlank()) {
            occupied.add(current);
        }
        if (station.frequency() != null) {
            for (WarehouseStationBlockEntity other : InboundNetwork.stations(level, station.frequency())) {
                if (other == null || other.isRemoved() || other == station) {
                    continue;
                }
                String address = other.address();
                if (address != null && !address.isBlank()) {
                    occupied.add(address);
                }
            }
        }

        candidates.removeIf(address -> address.isBlank() || occupied.contains(address));
        return List.copyOf(new ArrayList<>(candidates).subList(
            0, Math.min(MAX_CANDIDATES, candidates.size())));
    }

    private static LinkedHashSet<String> clipboardAddresses(Player player) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        collect(player.getInventory().items, result);
        collect(player.getInventory().offhand, result);
        return result;
    }

    private static void collect(List<ItemStack> stacks, Set<String> result) {
        for (ItemStack stack : stacks) {
            if (stack.isEmpty() || !AllBlocks.CLIPBOARD.isIn(stack)) {
                continue;
            }
            for (List<ClipboardEntry> page : ClipboardEntry.readAll(stack)) {
                for (ClipboardEntry entry : page) {
                    if (entry == null || entry.text == null) {
                        continue;
                    }
                    String text = entry.text.getString().trim();
                    if (text.startsWith("#")) {
                        text = text.substring(1).trim();
                    }
                    if (!text.isBlank()) {
                        result.add(text);
                    }
                }
            }
        }
    }
}
