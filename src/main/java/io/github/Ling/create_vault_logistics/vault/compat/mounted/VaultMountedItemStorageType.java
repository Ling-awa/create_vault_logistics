package io.github.Ling.create_vault_logistics.vault.compat.mounted;

import java.util.UUID;

import com.simibubi.create.api.contraption.storage.item.MountedItemStorageType;

import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.data.VaultKind;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

/**
 * 把物品类保险库（item / andesite / brass / sturdy）接到 Create 的装置搬运系统上。
 *
 * <p>装配时直接接管方块实体里的 {@code VaultStorage}（引用），不复制内容；拆卸时写回。
 * 铜走 {@link VaultMountedFluidStorageType}。
 */
public class VaultMountedItemStorageType extends MountedItemStorageType<VaultMountedItemStorage> {

    public VaultMountedItemStorageType() {
        super(VaultMountedItemStorage.CODEC);
    }

    @Override
    public VaultMountedItemStorage mount(Level level, BlockState state, BlockPos pos, @Nullable BlockEntity be) {
        if (level.isClientSide || !(be instanceof VaultBlockEntity vault)) {
            return null;
        }
        if (vault.variant().kind() == VaultKind.COPPER
            || vault.variant().kind() == VaultKind.GAS) {
            return null;
        }
        vault.ensureContents();
        UUID id = vault.getVaultId();
        if (id == null) {
            return null;
        }
        vault.setMounted(true);
        io.github.Ling.create_vault_logistics.CreateVaultLogistics.LOGGER.info(
            "[vv] mountItem pos={} uuid={} used={}", pos, id, vault.storage().usedUnits());
        return new VaultMountedItemStorage(
            VaultMountedStorages.ITEM_TYPE.get(),
            level.dimension(),
            id,
            vault.variant().id(),
            vault.storage(),
            level instanceof ServerLevel serverLevel ? serverLevel : null
        );
    }
}
