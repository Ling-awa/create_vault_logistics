package io.github.Ling.create_vault_logistics.vault.compat.mounted;

import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.simibubi.create.api.contraption.storage.fluid.MountedFluidStorage;
import com.simibubi.create.api.contraption.storage.fluid.MountedFluidStorageType;

import io.github.Ling.create_vault_logistics.vault.VaultVariant;
import io.github.Ling.create_vault_logistics.vault.VaultVariants;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.data.VaultDataStore;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import org.jetbrains.annotations.Nullable;

/**
 * 装置/火车上的铜保险库（引用式，见 {@link VaultMountedItemStorage} 的说明）。
 * 装置里只存 {@code dimension + uuid + variant}，真正的水/岩浆留在侧车记录里。
 */
public class VaultMountedFluidStorage extends MountedFluidStorage implements IFluidHandler {

    public static final MapCodec<VaultMountedFluidStorage> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(storage -> storage.dimension),
        UUIDUtil.CODEC.fieldOf("uuid").forGetter(storage -> storage.uuid),
        Codec.STRING.fieldOf("variant").forGetter(storage -> storage.variantId)
    ).apply(instance, (dimension, uuid, variantId) ->
        new VaultMountedFluidStorage(VaultMountedStorages.FLUID_TYPE.get(), dimension, uuid, variantId, null, null)));

    private final ResourceKey<Level> dimension;
    private final UUID uuid;
    private final String variantId;

    private VaultVariant variant;
    private VaultStorage storage;
    private ServerLevel serverLevel;

    public VaultMountedFluidStorage(MountedFluidStorageType<?> type, ResourceKey<Level> dimension, UUID uuid,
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

    private IFluidHandler handler() {
        VaultStorage resolved = storage();
        return resolved == null ? null : resolved.asFluidHandler();
    }

    // ------------------------------------------------------------------ IFluidHandler

    @Override
    public int getTanks() {
        IFluidHandler resolved = handler();
        return resolved == null ? 0 : resolved.getTanks();
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        IFluidHandler resolved = handler();
        return resolved == null ? FluidStack.EMPTY : resolved.getFluidInTank(tank);
    }

    @Override
    public int getTankCapacity(int tank) {
        IFluidHandler resolved = handler();
        return resolved == null ? 0 : resolved.getTankCapacity(tank);
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        IFluidHandler resolved = handler();
        return resolved != null && resolved.isFluidValid(tank, stack);
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        IFluidHandler resolved = handler();
        return resolved == null ? 0 : resolved.fill(resource, action);
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        IFluidHandler resolved = handler();
        return resolved == null ? FluidStack.EMPTY : resolved.drain(resource, action);
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        IFluidHandler resolved = handler();
        return resolved == null ? FluidStack.EMPTY : resolved.drain(maxDrain, action);
    }

    @Override
    public void unmount(Level level, BlockState state, BlockPos pos, @Nullable BlockEntity be) {
        VaultStorage resolved = storage();
        if (resolved != null) {
            io.github.Ling.create_vault_logistics.CreateVaultLogistics.LOGGER.debug(
                "[vv] unmountFluid pos={} uuid={} mountedAmount={} be={} beUuid={}",
                pos, uuid, resolved.usedUnits(), be,
                be instanceof VaultBlockEntity vault ? vault.getVaultId() : null);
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
