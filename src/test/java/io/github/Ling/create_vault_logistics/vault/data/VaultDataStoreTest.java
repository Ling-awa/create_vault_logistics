package io.github.Ling.create_vault_logistics.vault.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * P1 侧车存储的单元测试（PLAN §10.1 第 8–11、19–22 条的最小版本）。
 *
 * <p>这里刻意只碰"纯数据"层：{@link CompoundTag} / {@link ResourceLocation} 都是纯数据类，
 * 不需要启动游戏（bootstrap）。方块、能力、装置那些必须在 gametest 里验，不在这个类里假装。
 *
 * <p>测的三件事，正好是这套设计最容易写错的地方：
 * <ol>
 *   <li>落盘：写→读一致、空记录不落盘、坏档隔离、残留 .tmp 不算数；</li>
 *   <li>归属：同一坐标 / 复制（创造中键）/ 接管（移动、恢复）/ 给空库（原件还在或无法确认）；</li>
 *   <li>不串文件：复制出来的两条记录互不影响。</li>
 * </ol>
 */
class VaultDataStoreTest {

    private static final ResourceLocation OVERWORLD = ResourceLocation.parse("minecraft:overworld");

    @TempDir
    Path tempDir;

    private FileVaultRecordIo io;
    private VaultDataStore store;
    private FakeProbe probe;

    @BeforeEach
    void setUp() {
        io = new FileVaultRecordIo(tempDir);
        probe = new FakeProbe();
        store = new VaultDataStore(io, probe);
    }

    // ---------------------------------------------------------------- 落盘

    @Test
    @DisplayName("写进磁盘的记录，换一个新的 store 也能原样读回来")
    void recordSurvivesRoundTrip() {
        VaultRecord written = storeRecord(VaultKind.ITEM, VaultTier.GOLD, 40, owner(0), payload("hello"));
        assertEquals(1, store.flush());

        VaultRecord read = readWithFreshStore(written.uuid());

        assertEquals(written.uuid(), read.uuid());
        assertEquals(VaultKind.ITEM, read.kind());
        assertEquals(VaultTier.GOLD, read.tier());
        assertEquals(40, read.slots());
        assertEquals(owner(0), read.owner());
        assertEquals(written.savedAt(), read.savedAt());
        assertEquals(payload("hello"), read.payload());
        assertTrue(io.exists(written.uuid()), "非空记录必须落盘");
    }

    @Test
    @DisplayName("loadAll 能列出磁盘上的所有记录（不依赖缓存）")
    void loadAllListsPersistedRecords() {
        VaultRecord a = storeRecord(VaultKind.ITEM, VaultTier.IRON, 20, owner(0), payload("a"));
        VaultRecord b = storeRecord(VaultKind.BRASS, VaultTier.GOLD, 2, owner(1), payload("b"));
        assertEquals(2, store.flush());

        VaultDataStore fresh = new VaultDataStore(new FileVaultRecordIo(tempDir), probe);
        java.util.List<VaultRecord> all = fresh.loadAll();
        assertEquals(2, all.size());
        assertTrue(all.stream().anyMatch(r -> r.uuid().equals(a.uuid())));
        assertTrue(all.stream().anyMatch(r -> r.uuid().equals(b.uuid())));
    }

    @Test
    @DisplayName("空保险库不产生文件（文件不存在 = 空库）")
    void emptyRecordDoesNotCreateFile() {
        VaultRecord empty = storeRecord(VaultKind.ITEM, VaultTier.IRON, 20, owner(0), new CompoundTag());
        store.flush();

        assertFalse(io.exists(empty.uuid()));
        assertFalse(Files.exists(io.pathFor(empty.uuid())));
    }

    @Test
    @DisplayName("抽空之后文件会被删掉，而不是留一个空壳")
    void emptyingRecordDeletesFile() {
        VaultRecord record = storeRecord(VaultKind.ITEM, VaultTier.IRON, 20, owner(0), payload("a"));
        store.flush();
        assertTrue(io.exists(record.uuid()));

        store.put(record.withPayload(new CompoundTag()));
        store.flush();

        assertFalse(io.exists(record.uuid()));
    }

    @Test
    @DisplayName("残留的 .tmp 不会被当成记录读（原子替换的旧中转文件）")
    void staleTempFileIsIgnored() throws IOException {
        VaultRecord record = storeRecord(VaultKind.ITEM, VaultTier.DIAMOND, 60, owner(0), payload("real"));
        store.flush();

        Path staleTemp = io.pathFor(record.uuid()).resolveSibling(record.uuid() + ".dat.tmp");
        Files.writeString(staleTemp, "not a valid record");

        assertEquals(payload("real"), readWithFreshStore(record.uuid()).payload());
    }

    @Test
    @DisplayName("坏档被改名隔离，方块退化为空库，原文件不被覆盖")
    void corruptFileIsQuarantined() throws IOException {
        UUID uuid = UUID.randomUUID();
        Path path = io.pathFor(uuid);
        Files.createDirectories(path.getParent());
        Files.writeString(path, "definitely not nbt");

        assertTrue(store.get(uuid).isEmpty(), "坏档必须当成空库，而不是抛异常炸掉区块加载");
        assertFalse(Files.exists(path), "坏档应被改名，而不是留在原地被下一次写入覆盖");

        try (Stream<Path> files = Files.list(path.getParent())) {
            assertTrue(
                files.anyMatch(file -> file.getFileName().toString().contains(".dat.broken-")),
                "必须留下 .dat.broken-<时间戳> 备份"
            );
        }
    }

    @Test
    @DisplayName("删除记录后磁盘上也没有了")
    void deleteRemovesFileAndCache() {
        VaultRecord record = storeRecord(VaultKind.ITEM, VaultTier.IRON, 20, owner(0), payload("a"));
        store.flush();

        store.delete(record.uuid());

        assertFalse(io.exists(record.uuid()));
        assertTrue(store.get(record.uuid()).isEmpty());
    }

    @Test
    @DisplayName("删除记录后空的两字符目录也会被清掉")
    void deleteRemovesEmptyHashDirectory() {
        VaultRecord record = storeRecord(VaultKind.ITEM, VaultTier.IRON, 20, owner(0), payload("a"));
        store.flush();
        Path parent = io.pathFor(record.uuid()).getParent();
        assertTrue(Files.isDirectory(parent));

        store.delete(record.uuid());

        assertFalse(io.exists(record.uuid()));
        assertFalse(Files.exists(parent), "empty hash directory should be removed");
    }

    @Test
    @DisplayName("启动时清掉历史遗留的空哈希目录")
    void constructorCleansLeftoverEmptyHashDirectories() throws IOException {
        Path empty = tempDir.resolve("ab");
        Files.createDirectories(empty);

        new FileVaultRecordIo(tempDir);

        assertFalse(Files.exists(empty), "pre-existing empty hash directory should be removed");
    }

    // ---------------------------------------------------------------- 归属

    @Test
    @DisplayName("同一坐标认领：不动 uuid、不动内容")
    void claimSameOwnerKeepsRecord() {
        VaultRecord record = storeRecord(VaultKind.ITEM, VaultTier.GOLD, 40, owner(0), payload("a"));

        VaultDataStore.ClaimResult result =
            store.claim(VaultKind.ITEM, VaultTier.GOLD, 40, record.uuid(), owner(0), VaultDataStore.ClaimSource.MOVE);

        assertEquals(VaultDataStore.ClaimOutcome.SAME_OWNER, result.outcome());
        assertEquals(record.uuid(), result.record().uuid());
        assertEquals(payload("a"), result.record().payload());
    }

    @Test
    @DisplayName("创造中键复制：新 uuid、内容相同，两条记录互不影响")
    void claimItemRefCopiesPayload() {
        VaultRecord original = storeRecord(VaultKind.ITEM, VaultTier.GOLD, 40, owner(0), payload("a"));

        VaultDataStore.ClaimResult result = store.claim(
            VaultKind.ITEM, VaultTier.GOLD, 40, original.uuid(), owner(1), VaultDataStore.ClaimSource.ITEM_REF
        );

        assertEquals(VaultDataStore.ClaimOutcome.COPIED, result.outcome());
        assertNotEquals(original.uuid(), result.record().uuid(), "复制件必须拿到新 uuid，否则两个方块共享一条记录");
        assertEquals(owner(1), result.record().owner());
        assertEquals(payload("a"), result.record().payload());

        // 原记录一个字节都不该被动过。
        VaultRecord rereadOriginal = store.get(original.uuid()).orElseThrow();
        assertEquals(owner(0), rereadOriginal.owner());
        assertEquals(payload("a"), rereadOriginal.payload());
    }

    @Test
    @DisplayName("裸 NBT 且原件还立着：给空库（蓝图粘贴不产生复制）")
    void claimRawNbtWithOriginalPresentReturnsEmptyCopy() {
        VaultRecord original = storeRecord(VaultKind.ITEM, VaultTier.GOLD, 40, owner(0), payload("a"));
        probe.loaded.add(owner(0));
        probe.holders.put(original.uuid(), Set.of(owner(0)));

        VaultDataStore.ClaimResult result = store.claim(
            VaultKind.ITEM, VaultTier.GOLD, 40, original.uuid(), owner(2), VaultDataStore.ClaimSource.RAW_NBT
        );

        assertEquals(VaultDataStore.ClaimOutcome.EMPTY_DUPLICATE, result.outcome());
        assertNotEquals(original.uuid(), result.record().uuid());
        assertTrue(result.record().payload().isEmpty());
        assertEquals(payload("a"), store.get(original.uuid()).orElseThrow().payload(), "原件内容不能被拿走");
    }

    @Test
    @DisplayName("裸 NBT 且原件已消失：接管（移动/恢复）")
    void claimRawNbtWithOriginalGoneTakesOver() {
        VaultRecord original = storeRecord(VaultKind.ITEM, VaultTier.GOLD, 40, owner(0), payload("a"));
        probe.loaded.add(owner(0)); // 区块加载着，但那个位置已经没有方块了
        // holders 故意留空

        VaultDataStore.ClaimResult result = store.claim(
            VaultKind.ITEM, VaultTier.GOLD, 40, original.uuid(), owner(2), VaultDataStore.ClaimSource.RAW_NBT
        );

        assertEquals(VaultDataStore.ClaimOutcome.TAKEN_OVER, result.outcome());
        assertEquals(original.uuid(), result.record().uuid(), "接管保留 uuid");
        assertEquals(owner(2), result.record().owner());
        assertEquals(payload("a"), result.record().payload(), "接管不能丢内容");
    }

    @Test
    @DisplayName("裸 NBT 且原件所在区块没加载：给空库（宁可空，也不刷物）")
    void claimRawNbtWithOriginalChunkUnloadedReturnsEmptyCopy() {
        VaultRecord original = storeRecord(VaultKind.ITEM, VaultTier.GOLD, 40, owner(0), payload("a"));
        // loaded 故意留空

        VaultDataStore.ClaimResult result = store.claim(
            VaultKind.ITEM, VaultTier.GOLD, 40, original.uuid(), owner(2), VaultDataStore.ClaimSource.RAW_NBT
        );

        assertEquals(VaultDataStore.ClaimOutcome.EMPTY_DUPLICATE, result.outcome());
        assertTrue(result.record().payload().isEmpty());
        assertEquals(payload("a"), store.get(original.uuid()).orElseThrow().payload());
    }

    @Test
    @DisplayName("uuid 在磁盘上没有对应记录：建一个空记录")
    void claimMissingRecordCreatesEmpty() {
        VaultDataStore.ClaimResult result = store.claim(
            VaultKind.STURDY, VaultTier.IRON, 400, UUID.randomUUID(), owner(3), VaultDataStore.ClaimSource.ITEM_REF
        );

        assertEquals(VaultDataStore.ClaimOutcome.NEW_RECORD, result.outcome());
        assertTrue(result.record().payload().isEmpty());
        assertEquals(VaultKind.STURDY, result.record().kind());
    }

    // ---------------------------------------------------------------- 脏标记

    @Test
    @DisplayName("脏记录不允许在没落盘时被驱逐（防止区块卸载静默丢数据）")
    void evictingDirtyRecordIsRefused() {
        VaultRecord record = storeRecord(VaultKind.ITEM, VaultTier.IRON, 20, owner(0), payload("a"));

        assertTrue(store.isDirty(record.uuid()));
        IllegalStateException failure =
            org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> store.evict(record.uuid()));
        assertTrue(failure.getMessage().contains("flush"));
    }

    // ---------------------------------------------------------------- 辅助

    private static VaultOwner owner(int x) {
        return new VaultOwner(OVERWORLD, x, 64, 0);
    }

    private static CompoundTag payload(String value) {
        CompoundTag tag = new CompoundTag();
        tag.putString("test", value);
        return tag;
    }

    private VaultRecord storeRecord(VaultKind kind, VaultTier tier, int slots, VaultOwner owner, CompoundTag payload) {
        VaultRecord record = new VaultRecord(UUID.randomUUID(), kind, tier, slots, owner, 42L, payload);
        store.put(record);
        return record;
    }

    /** 用一个全新的 store 读，确保读的是磁盘而不是上一个实例的缓存。 */
    private VaultRecord readWithFreshStore(UUID uuid) {
        return new VaultDataStore(io, probe).get(uuid).orElseThrow();
    }

    /** 假的"世界探针"：测试里直接摆布 loaded / holders 两个集合。 */
    private static final class FakeProbe implements VaultDataStore.OwnerProbe {

        final Set<VaultOwner> loaded = new HashSet<>();
        final Map<UUID, Set<VaultOwner>> holders = new HashMap<>();

        @Override
        public boolean isLoaded(VaultOwner owner) {
            return loaded.contains(owner);
        }

        @Override
        public boolean holds(UUID uuid, VaultOwner owner) {
            return holders.getOrDefault(uuid, Set.of()).contains(owner);
        }
    }
}
