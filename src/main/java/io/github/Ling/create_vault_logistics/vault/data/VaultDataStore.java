package io.github.Ling.create_vault_logistics.vault.data;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import net.minecraft.nbt.CompoundTag;

/**
 * 侧车记录的运行时入口：缓存 + 归属判定 + 脏标记 + 落盘。
 *
 * <p>这一层是"内容与外界交互"的唯一真相（PLAN §4.10）：方块实体、装置适配器、打包机、漏斗全部
 * 通过它拿到同一份内容；磁盘只是它的序列化。因此：
 * <ul>
 *   <li>记录对象**只在主线程读写**（调用方保证），本类自身不加锁；</li>
 *   <li>写入一律先改内存再标脏，由 {@link #flush()} 统一落盘；</li>
 *   <li>空的记录不落盘（文件不存在 = 空保险库）。</li>
 * </ul>
 */
public final class VaultDataStore {

    /** 一个 uuid 出现在新位置时的"来源"，决定是复制、接管还是给空库（PLAN §4.11.1）。 */
    public enum ClaimSource {
        /** 创造中键选取得到的、只带 uuid 的物品：复制内容成新记录。 */
        ITEM_REF,
        /** 拆下来带 payload 的物品：调用方直接用 payload 建新记录，本类只给空壳。 */
        ITEM_PAYLOAD,
        /** 方块实体 NBT 被原样搬运（蓝图/结构方块/第三方编辑/装置拆卸）：判定后接管或给空库。 */
        RAW_NBT,
        /** 明确的"搬家"（装置卸载）：直接接管。 */
        MOVE
    }

    public enum ClaimOutcome {
        /** 记录本来就属于这个坐标。 */
        SAME_OWNER,
        /** 记录不存在，新建了一个空记录。 */
        NEW_RECORD,
        /** 复制内容，落到一个新 uuid。 */
        COPIED,
        /** 接管原记录（移动/恢复），uuid 不变。 */
        TAKEN_OVER,
        /** 撞车但无法确认是移动：给一个**空**的新记录，原记录一个字节都不动。 */
        EMPTY_DUPLICATE
    }

    public record ClaimResult(VaultRecord record, ClaimOutcome outcome) {
    }

    /** 由方块实体层提供：判断"某个坐标是否已加载"以及"那里是否还立着同 uuid 的方块"。 */
    public interface OwnerProbe {
        boolean isLoaded(VaultOwner owner);

        boolean holds(UUID uuid, VaultOwner owner);
    }

    private final VaultRecordIo io;
    private final OwnerProbe probe;
    private final Map<UUID, VaultRecord> cache = new HashMap<>();
    private final Set<UUID> dirty = new HashSet<>();

    public VaultDataStore(VaultRecordIo io, OwnerProbe probe) {
        this.io = io;
        this.probe = probe;
    }

    public Optional<VaultRecord> get(UUID uuid) {
        VaultRecord cached = cache.get(uuid);
        if (cached != null) {
            return Optional.of(cached);
        }
        Optional<VaultRecord> loaded = io.read(uuid);
        loaded.ifPresent(record -> cache.put(uuid, record));
        return loaded;
    }

    /** 建一个空记录（新 uuid），用于"新放下的保险库"。 */
    public VaultRecord createEmpty(VaultKind kind, VaultTier tier, int slots, VaultOwner owner) {
        VaultRecord record = new VaultRecord(UUID.randomUUID(), kind, tier, slots, owner, 0L, new CompoundTag());
        put(record);
        return record;
    }

    /**
     * 归属判定（判定表见 PLAN §4.11.1）。调用方传入的是"这个方块现在应该有的形态"，
     * 所以复制/接管时槽位一律以调用方为准（升级后的槽位由调用方算好）。
     */
    public ClaimResult claim(VaultKind kind, VaultTier tier, int slots, UUID uuid, VaultOwner owner, ClaimSource source) {
        VaultRecord existing = get(uuid).orElse(null);
        if (existing == null) {
            return new ClaimResult(createEmpty(kind, tier, slots, owner), ClaimOutcome.NEW_RECORD);
        }
        if (existing.owner().equals(owner)) {
            return new ClaimResult(existing, ClaimOutcome.SAME_OWNER);
        }

        return switch (source) {
            case ITEM_REF -> new ClaimResult(copyOf(existing, kind, tier, slots, owner), ClaimOutcome.COPIED);
            // 调用方会用物品里的 payload 覆盖，这里先给一个空壳，避免误用原记录。
            case ITEM_PAYLOAD -> new ClaimResult(createEmpty(kind, tier, slots, owner), ClaimOutcome.NEW_RECORD);
            case MOVE -> new ClaimResult(takeOver(existing, owner), ClaimOutcome.TAKEN_OVER);
            case RAW_NBT -> claimRawNbt(existing, kind, tier, slots, uuid, owner);
        };
    }

    private ClaimResult claimRawNbt(VaultRecord existing, VaultKind kind, VaultTier tier, int slots, UUID uuid,
                                    VaultOwner owner) {
        // 原件所在区块没加载 → 无法确认它还在不在 → 宁可给空库，也不刷物（PLAN §4.11.1）。
        if (!probe.isLoaded(existing.owner())) {
            return new ClaimResult(createEmpty(kind, tier, slots, owner), ClaimOutcome.EMPTY_DUPLICATE);
        }
        // 原件还立在那里 → 这是蓝图/复制 → 新方块拿到空库，原记录不动。
        if (probe.holds(uuid, existing.owner())) {
            return new ClaimResult(createEmpty(kind, tier, slots, owner), ClaimOutcome.EMPTY_DUPLICATE);
        }
        // 原件确实没了 → 移动/恢复，接管。
        return new ClaimResult(takeOver(existing, owner), ClaimOutcome.TAKEN_OVER);
    }

    private VaultRecord copyOf(VaultRecord existing, VaultKind kind, VaultTier tier, int slots, VaultOwner owner) {
        VaultRecord copy = new VaultRecord(
            UUID.randomUUID(), kind, tier, slots, owner, existing.savedAt(), existing.payload().copy()
        );
        put(copy);
        return copy;
    }

    private VaultRecord takeOver(VaultRecord existing, VaultOwner owner) {
        VaultRecord moved = existing.withOwner(owner);
        put(moved);
        return moved;
    }

    /** 写回缓存并标脏。内容为空也标脏，这样 flush 会把旧文件删掉。 */
    public void put(VaultRecord record) {
        cache.put(record.uuid(), record);
        dirty.add(record.uuid());
    }

    public void delete(UUID uuid) {
        cache.remove(uuid);
        dirty.remove(uuid);
        io.delete(uuid);
    }

    /**
     * 落盘所有脏记录。空内容 = 删文件。
     *
     * @return 实际写入（非空）的记录数
     */
    public int flush() {
        int written = 0;
        for (UUID uuid : List.copyOf(dirty)) {
            VaultRecord record = cache.get(uuid);
            if (record == null) {
                dirty.remove(uuid);
                continue;
            }
            if (record.isEmpty()) {
                io.delete(uuid);
            } else {
                io.write(record);
                written++;
            }
            dirty.remove(uuid);
        }
        return written;
    }

    public boolean isDirty(UUID uuid) {
        return dirty.contains(uuid);
    }

    public int cachedCount() {
        return cache.size();
    }

    /** 列出磁盘上所有记录（顺带读进缓存），给 {@code /vaultlogistics records} 用。 */
    public java.util.List<VaultRecord> loadAll() {
        java.util.List<VaultRecord> records = new java.util.ArrayList<>();
        for (UUID uuid : io.list()) {
            get(uuid).ifPresent(records::add);
        }
        return records;
    }

    /** 从内存里丢掉（区块卸载时调用；脏记录应先 flush）。 */
    public void evict(UUID uuid) {
        if (dirty.contains(uuid)) {
            throw new IllegalStateException("Evicting dirty vault record " + uuid + " would lose data; flush first");
        }
        cache.remove(uuid);
    }
}
