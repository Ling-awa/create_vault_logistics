package io.github.Ling.create_vault_logistics.vault.warehouse;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import io.github.Ling.create_vault_logistics.vault.inbound.CheckpointLogManager;
import io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork;
import io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * 浠撳簱蹇収鏈嶅姟锛氫簨浠跺け鏁?+ 浣庨杞祦瀹¤銆? *
 * <p>姝ｅ父瑙勫垝璇?{@link WarehouseLedgerSavedData}锛屼笉閬嶅巻鐪熷疄妲戒綅銆傝繖閲屾瘡 10 tick 鍙璁′竴涓珯鐐癸紝
 * 鏈夎剰鏍囪鐨勭珯鐐逛紭鍏堬紱涓栫晫閲嶅惎鍚庢墍鏈夊凡鐭ョ珯鐐归兘浼氬厛琚爣璁颁负鑴忋€? */
public final class WarehouseLedger {

    /** 姣忎釜缁村害姣?10 tick 瀹¤涓€涓珯鐐癸紱100 涓粨搴撹疆娴佷竴鍦堢害 50 绉掋€?*/
    public static final int AUDIT_INTERVAL_TICKS = 10;

    private static final Map<ResourceKey<Level>, Integer> CURSORS = new HashMap<>();

    private WarehouseLedger() {
    }

    public static WarehouseLedgerSavedData data(ServerLevel level) {
        return WarehouseLedgerSavedData.get(level);
    }

    public static WarehouseSnapshot snapshot(ServerLevel level, UUID network, String address) {
        if (network == null || address == null || address.isBlank()) {
            return null;
        }
        return data(level).snapshot(network, address);
    }

    public static void markDirty(ServerLevel level, UUID network, String address) {
        if (network == null || address == null || address.isBlank()) {
            return;
        }
        data(level).markDirty(new WarehouseLedgerSavedData.LedgerKey(network, address));
    }

    /**
     * 淇濋櫓搴撳唴瀹瑰彉鍖栨椂璋冪敤锛氬彧鏍囪鐪熸浠ヨ繖涓柟鍧椾负瀹瑰櫒鐨勭珯鐐癸紝涓嶅姩鏁翠釜缃戠粶銆?     */
    public static void markDirtyForVault(ServerLevel level, BlockPos changedPos) {
        for (WarehouseStationBlockEntity station : InboundNetwork.validStations(level)) {
            if (station.isRemoved() || station.frequency() == null || station.address().isBlank()) {
                continue;
            }
            boolean matches = station.covers(changedPos);
            if (matches) {
                markDirty(level, station.frequency(), station.address());
            }
        }
    }

    public static int auditAll(ServerLevel level) {
        int audited = 0;
        for (WarehouseStationBlockEntity station : InboundNetwork.validStations(level)) {
            if (auditStation(level, station)) {
                audited++;
            }
        }
        return audited;
    }

    public static boolean auditStation(ServerLevel level, WarehouseStationBlockEntity station) {
        if (station.isRemoved() || station.frequency() == null || station.address().isBlank()) {
            return false;
        }
        WarehouseLedgerSavedData store = data(level);
        WarehouseLedgerSavedData.LedgerKey key =
            new WarehouseLedgerSavedData.LedgerKey(station.frequency(), station.address());
        WarehouseSnapshot previous = store.snapshot(key);

        boolean present = station.target() != null;
        WarehouseSnapshot.Builder builder = WarehouseSnapshot.builder();
        if (present) {
            for (ItemStack stack : station.stockContents()) {
                builder.add(stack);
            }
            for (FluidStack fluid : station.fluidContents()) {
                builder.add(fluid);
            }
            for (GasContent gas : io.github.Ling.create_vault_logistics.vault.compat.ccb
                .GasCompatLoader.gasVirtualContents(station)) {
                builder.addGas(gas.stack(), gas.amount());
            }
        }

        long now = level.getGameTime();
        WarehouseSnapshot raw = builder.build(now, 0, present);
        WarehouseSnapshot next;
        if (previous == null) {
            next = raw.withVersion(1, now, present);
        } else if (!previous.sameContents(raw)) {
            next = raw.withVersion(previous.version() + 1, now, present);
        } else {
            next = previous.refreshed(now, present);
        }

        if (previous == null) {
            CheckpointLogManager.logNetwork(level, station.frequency(), "WAREHOUSE",
                "new address=" + station.address() + " version=" + next.version()
                    + " items=" + next.totalItems() + " fluids=" + next.totalFluidAmount()
                    + " gases=" + next.totalGasAmount());
        } else if (previous.version() != next.version()) {
            CheckpointLogManager.logNetwork(level, station.frequency(), "WAREHOUSE",
                "changed address=" + station.address() + " version="
                    + previous.version() + "->" + next.version()
                    + " items=" + previous.totalItems() + "->" + next.totalItems()
                    + " fluids=" + previous.totalFluidAmount() + "->" + next.totalFluidAmount()
                    + " gases=" + previous.totalGasAmount() + "->" + next.totalGasAmount());
        }

        store.put(key, next);
        store.clearDirty(key);
        return true;
    }

    /** 姣忎釜鏈嶅姟绔?tick 妫€鏌ヤ竴娆¤妭鎷嶏紱姣忎釜缁村害鏈€澶氬璁′竴涓珯鐐广€?*/
    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % AUDIT_INTERVAL_TICKS != 0) {
            return;
        }
        for (ServerLevel level : server.getAllLevels()) {
            auditOne(level);
        }
    }

    private static void auditOne(ServerLevel level) {
        List<WarehouseStationBlockEntity> stations = new ArrayList<>(InboundNetwork.validStations(level));
        stations.removeIf(station -> station.isRemoved()
            || station.frequency() == null || station.address().isBlank());
        if (stations.isEmpty()) {
            CURSORS.remove(level.dimension());
            return;
        }
        stations.sort(Comparator
            .comparing(WarehouseStationBlockEntity::address)
            .thenComparing(station -> station.frequency().toString()));

        WarehouseLedgerSavedData store = data(level);
        int cursor = CURSORS.getOrDefault(level.dimension(), 0);
        WarehouseStationBlockEntity chosen = null;
        for (int i = 0; i < stations.size(); i++) {
            WarehouseStationBlockEntity candidate = stations.get((cursor + i) % stations.size());
            WarehouseLedgerSavedData.LedgerKey key =
                new WarehouseLedgerSavedData.LedgerKey(candidate.frequency(), candidate.address());
            if (store.isDirty(key)) {
                chosen = candidate;
                break;
            }
        }

        if (chosen == null) {
            chosen = stations.get(Math.floorMod(cursor, stations.size()));
        }
        auditStation(level, chosen);
        CURSORS.put(level.dimension(), (cursor + 1) % stations.size());
    }

    public static List<Entry> entries(ServerLevel level) {
        WarehouseLedgerSavedData store = data(level);
        List<Entry> entries = new ArrayList<>();
        for (Map.Entry<WarehouseLedgerSavedData.LedgerKey, WarehouseSnapshot> entry
            : store.all().entrySet()) {
            entries.add(new Entry(entry.getKey(), entry.getValue(),
                store.isDirty(entry.getKey())));
        }
        entries.sort(Comparator.comparing(entry -> entry.key().address()));
        return entries;
    }

    public static void clearCursors() {
        CURSORS.clear();
    }

    public record Entry(WarehouseLedgerSavedData.LedgerKey key, WarehouseSnapshot snapshot,
                        boolean dirty) {
    }
}

