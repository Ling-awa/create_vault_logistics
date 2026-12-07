package io.github.Ling.create_vault_logistics.vault.compat.mounted;

import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.simibubi.create.api.contraption.storage.item.MountedItemStorage;
import com.simibubi.create.api.contraption.storage.item.MountedItemStorageType;
import com.simibubi.create.content.contraptions.Contraption;

import io.github.Ling.create_vault_logistics.vault.VaultVariant;
import io.github.Ling.create_vault_logistics.vault.VaultVariants;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.data.VaultDataStore;
import io.github.Ling.create_vault_logistics.vault.data.VaultDataStores;
import io.github.Ling.create_vault_logistics.vault.data.VaultDataStores;
import io.github.Ling.create_vault_logistics.vault.data.VaultOwner;
import io.github.Ling.create_vault_logistics.vault.data.VaultRecord;
import io.github.Ling.create_vault_logistics.vault.storage.VaultStorage;
import io.github.Ling.create_vault_logistics.vault.storage.VaultStorages;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import org.jetbrains.annotations.Nullable;

/**
 * 装置/火车上的物品类保险库（PLAN §8.2.2 的**引用式**搬运）。
 *
 * <p>装置里**只存引用**：{@code dimension + uuid + variant}。装配时直接接管方块实体的
 * {@link VaultStorage}（同一对象），内容一个字节都不搬；拆下来时把它写回新放下的方块实体。
 * 所以满配下界合金保险库上火车时，装置 NBT 里每个方块只有几十字节，而不是几 MB。
 *
 * <p>区块/世界重载后，装置 NBT 里只剩 uuid：第一次访问时按 {@code dimension} 找到 {@link ServerLevel}，
 * 从侧车记录里懒加载。这条路上任何一步失败都只会返回"空库存"，不会删除或覆盖记录。
 *
 * <p>它**不**实现 {@code SyncedMountedStorage}：Create 在发往客户端的装置 NBT 里只会序列化同步存储
 * （{@code MountedStorageManager#write(..., clientPacket=true)}），所以客户端根本看不到它，
 * 也就不存在"客户端误写"的问题——和 Create 自己的物品保险库一致。
 */
public class VaultMountedItemStorage extends MountedItemStorage implements IItemHandlerModifiable {

    public static final MapCodec<VaultMountedItemStorage> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(storage -> storage.dimension),
        UUIDUtil.CODEC.fieldOf("uuid").forGetter(storage -> storage.uuid),
        Codec.STRING.fieldOf("variant").forGetter(storage -> storage.variantId)
    ).apply(instance, (dimension, uuid, variantId) ->
        new VaultMountedItemStorage(VaultMountedStorages.ITEM_TYPE.get(), dimension, uuid, variantId, null, null)));

    private final ResourceKey<Level> dimension;
    private final UUID uuid;
    private final String variantId;

    private VaultVariant variant;
    private VaultStorage storage;
    private ServerLevel serverLevel;

    public VaultMountedItemStorage(MountedItemStorageType<?> type, ResourceKey<Level> dimension, UUID uuid,
                                   String variantId, @Nullable VaultStorage storage, @Nullable ServerLevel serverLevel) {
        super(type);
        this.dimension = dimension;
        this.uuid = uuid;
        this.variantId = variantId;
        this.storage = storage;
        this.serverLevel = serverLevel;
    }

    public UUID vaultId() {
        return uuid;
    }

    // ------------------------------------------------------------------ 引用解析

    private VaultVariant variant() {
        if (variant == null) {
            variant = VaultVariants.byId(variantId).orElse(null);
        }
        return variant;
    }

    private ServerLevel level() {
        if (serverLevel != null) {
            return serverLevel;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        serverLevel = server == null ? null : server.getLevel(dimension);
        return serverLevel;
    }

    private VaultStorage storage() {
        if (storage != null) {
            return storage;
        }
        VaultVariant resolvedVariant = variant();
        ServerLevel level = level();
        if (resolvedVariant == null || level == null) {
            return null;
        }
        VaultDataStore store = VaultDataStores.of(level);
        VaultRecord record = store.get(uuid).orElse(null);
        if (record == null) {
            record = new VaultRecord(uuid, resolvedVariant.kind(), resolvedVariant.tier(),
                resolvedVariant.slotsPerBlock(), new VaultOwner(level.dimension().location(), 0, 0, 0),
                0L, new CompoundTag());
            store.put(record);
        }
        VaultStorage loaded = VaultStorages.create(resolvedVariant);
        loaded.load(io.github.Ling.create_vault_logistics.vault.data.VaultTemplateStores.of(level)
            .decode(record.payload()), level.registryAccess());
        loaded.setChangeListener(() -> persist(loaded));
        storage = loaded;
        return storage;
    }

    private void persist(VaultStorage changed) {
        ServerLevel level = level();
        VaultVariant resolvedVariant = variant();
        if (level == null || resolvedVariant == null) {
            return;
        }
        VaultDataStore store = VaultDataStores.of(level);
        VaultRecord record = store.get(uuid).orElse(null);
        if (record == null) {
            record = new VaultRecord(uuid, resolvedVariant.kind(), resolvedVariant.tier(),
                resolvedVariant.slotsPerBlock(), new VaultOwner(level.dimension().location(), 0, 0, 0),
                0L, new CompoundTag());
        }
        store.put(record.withPayload(changed.save(level.registryAccess())));
    }

    // ------------------------------------------------------------------ IItemHandlerModifiable

    @Override
    public int getSlots() {
        VaultStorage resolved = storage();
        if (resolved != null) {
            return resolved.getSlots();
        }
        VaultVariant resolvedVariant = variant();
        return resolvedVariant == null ? 0 : resolvedVariant.slotsPerBlock();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        VaultStorage resolved = storage();
        return resolved == null ? ItemStack.EMPTY : resolved.getStackInSlot(slot);
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        VaultStorage resolved = storage();
        if (resolved != null) {
            resolved.setStackInSlot(slot, stack);
        }
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        VaultStorage resolved = storage();
        return resolved == null ? stack : resolved.insertItem(slot, stack, simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        VaultStorage resolved = storage();
        return resolved == null ? ItemStack.EMPTY : resolved.extractItem(slot, amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        VaultStorage resolved = storage();
        return resolved == null ? 64 : resolved.getSlotLimit(slot);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        VaultStorage resolved = storage();
        return resolved != null && resolved.isItemValid(slot, stack);
    }

    /** 装置上不开 GUI（多格/超大容量的通用菜单放不下），右键不处理。 */
    @Override
    public boolean handleInteraction(ServerPlayer player, Contraption contraption, StructureBlockInfo info) {
        return false;
    }

    // ------------------------------------------------------------------ 装配 / 拆卸

    @Override
    public void unmount(Level level, BlockState state, BlockPos pos, @Nullable BlockEntity be) {
        VaultStorage resolved = storage();
        if (resolved != null) {
            resolved.setChangeListener(() -> {
            });
            if (be instanceof VaultBlockEntity vault) {
                vault.replaceContents(resolved);
                vault.setMounted(false);
                if (level instanceof ServerLevel serverLevel && !uuid.equals(vault.getVaultId())) {
                    VaultDataStores.of(serverLevel).delete(uuid);
                }
            }
        }
        storage = null;
    }
}
