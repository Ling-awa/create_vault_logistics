package io.github.Ling.create_vault_logistics.vault.warehouse;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * 每个维度一份的仓库库存账本。
 *
 * <p>键是 {@code (物流网络 frequency, 仓库地址)}；同一地址在不同频率下是不同仓库。
 * 账本只持久化快照和版本，不持久化“当前容量/槽位”，容量仍在执行前实时校验。
 *
 * <p>加载时把所有已知快照标记为脏：重启后先按真实容器重新核对，避免把旧账当真相。
 */
public final class WarehouseLedgerSavedData extends SavedData {

    private static final String DATA_NAME = "create_vault_logistics_warehouse_ledger";

    private final Map<LedgerKey, WarehouseSnapshot> snapshots = new LinkedHashMap<>();
    private final Set<LedgerKey> dirty = new LinkedHashSet<>();

    public static WarehouseLedgerSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
            new SavedData.Factory<>(WarehouseLedgerSavedData::new, WarehouseLedgerSavedData::load),
            DATA_NAME);
    }

    public static WarehouseLedgerSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        WarehouseLedgerSavedData data = new WarehouseLedgerSavedData();
        ListTag list = tag.getList("Snapshots", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            if (!entry.hasUUID("Network")) {
                continue;
            }
            UUID network = entry.getUUID("Network");
            String address = entry.getString("Address");
            if (address.isBlank()) {
                continue;
            }
            WarehouseSnapshot snapshot = WarehouseSnapshot.load(
                entry.getCompound("Snapshot"), registries);
            LedgerKey key = new LedgerKey(network, address);
            data.snapshots.put(key, snapshot);
            // After a restart, re-check every known warehouse against the real containers.
            data.dirty.add(key);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<LedgerKey, WarehouseSnapshot> entry : snapshots.entrySet()) {
            CompoundTag item = new CompoundTag();
            item.putUUID("Network", entry.getKey().network());
            item.putString("Address", entry.getKey().address());
            item.put("Snapshot", entry.getValue().save(registries));
            list.add(item);
        }
        tag.put("Snapshots", list);
        return tag;
    }

    public WarehouseSnapshot snapshot(UUID network, String address) {
        return snapshots.get(new LedgerKey(network, address));
    }

    public WarehouseSnapshot snapshot(LedgerKey key) {
        return snapshots.get(key);
    }

    public Map<LedgerKey, WarehouseSnapshot> all() {
        return new LinkedHashMap<>(snapshots);
    }

    public void put(LedgerKey key, WarehouseSnapshot snapshot) {
        WarehouseSnapshot previous = snapshots.put(key, snapshot);
        // A pure refresh (same version) only updates the in-memory audit time; don't force a disk write.
        if (previous == null || previous.version() != snapshot.version()) {
            setDirty(true);
        }
    }

    public void remove(LedgerKey key) {
        if (snapshots.remove(key) != null) {
            dirty.remove(key);
            setDirty(true);
        }
    }

    /** 脏标记只在内存里，重启后本来就会全部重审，不需要为它单独落盘。 */
    public void markDirty(LedgerKey key) {
        dirty.add(key);
    }

    public boolean isDirty(LedgerKey key) {
        return dirty.contains(key);
    }

    public void clearDirty(LedgerKey key) {
        dirty.remove(key);
    }

    public List<LedgerKey> dirtyKeys() {
        return new ArrayList<>(dirty);
    }

    /** 已存在的快照键；整理任务只能在这些地址中选仓库。 */
    public Set<LedgerKey> keys() {
        return new LinkedHashSet<>(snapshots.keySet());
    }

    public record LedgerKey(UUID network, String address) {

        public LedgerKey {
            if (network == null) {
                throw new IllegalArgumentException("network must not be null");
            }
            address = address == null ? "" : address.trim();
        }

        public String shortNetwork() {
            return network.toString().substring(0, 8);
        }
    }
}
