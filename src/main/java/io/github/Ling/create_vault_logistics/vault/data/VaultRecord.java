package io.github.Ling.create_vault_logistics.vault.data;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.nbt.CompoundTag;

/**
 * 一条侧车记录：一个保险库方块内容的全部信息。
 *
 * <p>设计要点（PLAN §4.8.2 / §4.9）：
 * <ul>
 *   <li>每条记录属于**一个方块**，不是"一个多方块"——拆/并多方块因此不需要切分数据；</li>
 *   <li>{@code slots} 是槽位数的权威值：升级/降级/管理员改配置后都靠它做补空槽或裁剪；</li>
 *   <li>{@code payload} 保持为纯 NBT，不在这里碰 {@code ItemStack}——存储层与游戏对象解耦，
 *       也因此可以脱离游戏引导（bootstrap）做单元测试。</li>
 * </ul>
 */
public record VaultRecord(
    UUID uuid,
    VaultKind kind,
    VaultTier tier,
    int slots,
    VaultOwner owner,
    long savedAt,
    CompoundTag payload
) {

    /** 磁盘 schema 版本。升级格式时必须写迁移，不能靠"读不出来就当空库"。 */
    public static final int SCHEMA_VERSION = 1;

    private static final String KEY_VERSION = "v";
    private static final String KEY_UUID = "uuid";
    private static final String KEY_KIND = "kind";
    private static final String KEY_TIER = "tier";
    private static final String KEY_SLOTS = "slots";
    private static final String KEY_OWNER = "owner";
    private static final String KEY_OWNER_DIM = "dim";
    private static final String KEY_OWNER_X = "x";
    private static final String KEY_OWNER_Y = "y";
    private static final String KEY_OWNER_Z = "z";
    private static final String KEY_SAVED_AT = "savedAt";
    private static final String KEY_PAYLOAD = "payload";

    public VaultRecord {
        Objects.requireNonNull(uuid, "uuid");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(tier, "tier");
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(payload, "payload");
        if (slots < 1) {
            throw new IllegalArgumentException("slots must be >= 1, got " + slots);
        }
    }

    /** 内容为空时不落盘（文件不存在 = 空保险库，PLAN §4.9.3）。 */
    public boolean isEmpty() {
        return payload.isEmpty();
    }

    public VaultRecord withUuid(UUID newUuid) {
        return new VaultRecord(newUuid, kind, tier, slots, owner, savedAt, payload);
    }

    public VaultRecord withOwner(VaultOwner newOwner) {
        return new VaultRecord(uuid, kind, tier, slots, newOwner, savedAt, payload);
    }

    public VaultRecord withSlots(int newSlots) {
        return new VaultRecord(uuid, kind, tier, newSlots, owner, savedAt, payload);
    }

    public VaultRecord withPayload(CompoundTag newPayload) {
        return new VaultRecord(uuid, kind, tier, slots, owner, savedAt, newPayload);
    }

    public VaultRecord withSavedAt(long timestamp) {
        return new VaultRecord(uuid, kind, tier, slots, owner, timestamp, payload);
    }

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt(KEY_VERSION, SCHEMA_VERSION);
        tag.putUUID(KEY_UUID, uuid);
        tag.putString(KEY_KIND, kind.id());
        tag.putString(KEY_TIER, tier.id());
        tag.putInt(KEY_SLOTS, slots);

        CompoundTag ownerTag = new CompoundTag();
        ownerTag.putString(KEY_OWNER_DIM, owner.dimension().toString());
        ownerTag.putInt(KEY_OWNER_X, owner.x());
        ownerTag.putInt(KEY_OWNER_Y, owner.y());
        ownerTag.putInt(KEY_OWNER_Z, owner.z());
        tag.put(KEY_OWNER, ownerTag);

        tag.putLong(KEY_SAVED_AT, savedAt);
        tag.put(KEY_PAYLOAD, payload.copy());
        return tag;
    }

    /**
     * 读盘。任何"看不懂"的情况都返回 {@link Optional#empty()}，由调用方决定隔离坏档——
     * 绝不在这里猜内容，也绝不静默返回一个"看起来正常"的空库。
     */
    public static Optional<VaultRecord> fromTag(CompoundTag tag) {
        if (tag.getInt(KEY_VERSION) != SCHEMA_VERSION) {
            return Optional.empty();
        }
        if (!tag.contains(KEY_UUID)) {
            return Optional.empty();
        }
        Optional<VaultKind> kind = VaultKind.byId(tag.getString(KEY_KIND));
        Optional<VaultTier> tier = VaultTier.byId(tag.getString(KEY_TIER));
        if (kind.isEmpty() || tier.isEmpty()) {
            return Optional.empty();
        }

        CompoundTag ownerTag = tag.getCompound(KEY_OWNER);
        if (!ownerTag.contains(KEY_OWNER_DIM)) {
            return Optional.empty();
        }
        int slots = tag.getInt(KEY_SLOTS);
        if (slots < 1) {
            return Optional.empty();
        }

        try {
            VaultOwner owner = new VaultOwner(
                net.minecraft.resources.ResourceLocation.parse(ownerTag.getString(KEY_OWNER_DIM)),
                ownerTag.getInt(KEY_OWNER_X),
                ownerTag.getInt(KEY_OWNER_Y),
                ownerTag.getInt(KEY_OWNER_Z)
            );
            return Optional.of(new VaultRecord(
                tag.getUUID(KEY_UUID),
                kind.get(),
                tier.get(),
                slots,
                owner,
                tag.getLong(KEY_SAVED_AT),
                tag.getCompound(KEY_PAYLOAD)
            ));
        } catch (RuntimeException malformed) {
            return Optional.empty();
        }
    }
}
