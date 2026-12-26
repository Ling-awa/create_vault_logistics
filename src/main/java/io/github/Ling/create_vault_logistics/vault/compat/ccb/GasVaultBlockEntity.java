package io.github.Ling.create_vault_logistics.vault.compat.ccb;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.api.packager.InventoryIdentifier;
import com.simibubi.create.content.logistics.vault.ItemVaultBlock;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;

import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import net.ty.createcraftedbeginning.api.gas.handler.GasStorageHandler;
import net.ty.createcraftedbeginning.api.gas.logistics.GasInventoryIdentifierProvider;
import net.ty.createcraftedbeginning.gas.storage.GasStorageOwner;
import net.ty.createcraftedbeginning.gas.storage.GasStoragePortProvider;
import net.ty.createcraftedbeginning.gas.storage.handler.CombinedGasStorageHandler;

/**
 * 气密保险库方块实体：和铜库一样是多方块，但每个方块提供一个气体槽。
 * 能力只在 CCB 存在时注册；没有 CCB 时这个类不会被加载。
 */
public class GasVaultBlockEntity extends VaultBlockEntity
    implements GasInventoryIdentifierProvider, GasStorageOwner, GasStoragePortProvider {

    private GasStorageHandler gasCapability;

    public GasVaultBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public GasStorageHandler getGasHandlerForSide() {
        if (getControllerBE() instanceof GasVaultBlockEntity controller && controller != this) {
            return controller.getGasHandlerForSide();
        }        if (gasCapability != null && gasCapability.getTanks() == Math.max(1, parts().size())) {
            return gasCapability;
        }
        List<GasStorageHandler> handlers = new ArrayList<>();
        List<VaultBlockEntity> allParts = parts();
        for (VaultBlockEntity part : allParts) {
            if (part.storage() instanceof GasVaultStorage gas) {
                handlers.add(gas.gasHandler());
            }
        }
        if (handlers.isEmpty()) {
            gasCapability = new CombinedGasStorageHandler();
        } else if (handlers.size() == 1) {
            gasCapability = handlers.get(0);
        } else {
            CombinedGasStorageHandler combined = new AtomicGasVaultHandler(
                handlers.toArray(GasStorageHandler[]::new));
            gasCapability = combined;
            if (level != null && !level.isClientSide) {
                io.github.Ling.create_vault_logistics.CreateVaultLogistics.LOGGER.debug(
                    "[gas] {} combined {} part(s), {} tank(s), first maxAmount={}",
                    worldPosition, handlers.size(), combined.getTanks(),
                    combined.getTankMaxAmount(0));
            }
        }
        return gasCapability;
    }

    /**
     * CCB 0.2.1+ gas pipes discover multi-tank storage through this provider and require
     * the same handler instance returned by the block capability. Return the cached
     * controller handler for every part of the gas vault.
     */
    @Override
    public GasStorageHandler findGasPortHandler() {
        return getGasHandlerForSide();
    }

    @Override
    public net.minecraft.world.level.block.entity.BlockEntity getGasStorageOwner() {
        return getControllerBE() instanceof GasVaultBlockEntity controller ? controller : this;
    }

    @Override
    public InventoryIdentifier getGasInventoryIdentifier(Direction side) {
        // Every part of a multiblock must report the controller's bounds. Otherwise the
        // CCB packager sees different inventory identifiers for each part and refuses to
        // package/unpack into the assembled vault.
        GasVaultBlockEntity controller = getControllerBE() instanceof GasVaultBlockEntity gas
            ? gas : this;
        if (controller != this) {
            return controller.getGasInventoryIdentifier(side);
        }
        int radius = Math.max(1, getWidth());
        int length = Math.max(1, getHeight());
        boolean alongZ = getBlockState().hasProperty(ItemVaultBlock.HORIZONTAL_AXIS)
            && getBlockState().getValue(ItemVaultBlock.HORIZONTAL_AXIS) == Direction.Axis.Z;
        BlockPos farCorner = alongZ
            ? worldPosition.offset(radius, radius, length)
            : worldPosition.offset(length, radius, radius);
        return new InventoryIdentifier.Bounds(BoundingBox.fromCorners(worldPosition, farCorner));
    }

    @Override
    public void notifyMultiUpdated() {
        gasCapability = null;
        super.notifyMultiUpdated();
    }

    @Override
    public void removeController(boolean keepContents) {
        gasCapability = null;
        super.removeController(keepContents);
    }

    @Override
    public void refreshCapabilities() {
        gasCapability = null;
        super.refreshCapabilities();
    }
}
