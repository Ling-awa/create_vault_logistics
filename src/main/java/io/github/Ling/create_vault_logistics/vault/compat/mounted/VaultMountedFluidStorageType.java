package io.github.Ling.create_vault_logistics.vault.compat.mounted;

import java.util.UUID;

import com.simibubi.create.api.contraption.storage.fluid.MountedFluidStorageType;

import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.data.VaultKind;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

/** 把铜保险库（每方块一个流体槽）接到 Create 的装置搬运系统上（引用式）。 */
public class VaultMountedFluidStorageType extends MountedFluidStorageType<VaultMountedFluidStorage> {

    public VaultMountedFluidStorageType() {
        super(VaultMountedFluidStorage.CODEC);
    }

    @Override
    public VaultMountedFluidStorage mount(Level level, BlockState state, BlockPos pos, @Nullable BlockEntity be) {
        if (level.isClientSide || !(be instanceof VaultBlockEntity vault)) {
            return null;
        }
        if (vault.variant().kind() != VaultKind.COPPER) {
            return null;
        }
        vault.ensureContents();
        UUID id = vault.getVaultId();
        if (id == null) {
            return null;
        }
        vault.setMounted(true);
        io.github.Ling.create_vault_logistics.CreateVaultLogistics.LOGGER.info(
            "[vv] mountFluid pos={} uuid={} amount={}", pos, id, vault.storage().usedUnits());
        return new VaultMountedFluidStorage(
            VaultMountedStorages.FLUID_TYPE.get(),
            level.dimension(),
            id,
            vault.variant().id(),
            vault.storage(),
            level instanceof ServerLevel serverLevel ? serverLevel : null
        );
    }
}
