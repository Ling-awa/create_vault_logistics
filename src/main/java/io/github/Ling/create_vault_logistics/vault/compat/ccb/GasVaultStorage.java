package io.github.Ling.create_vault_logistics.vault.compat.ccb;

import io.github.Ling.create_vault_logistics.vault.storage.VaultStorage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

import net.ty.createcraftedbeginning.api.gas.GasAction;
import net.ty.createcraftedbeginning.api.gas.handler.GasStorageHandler;
import net.ty.createcraftedbeginning.gas.storage.GasTank;
import net.ty.createcraftedbeginning.gas.storage.GasTankLimits;
import net.ty.createcraftedbeginning.gas.storage.SmartGasTank;

/**
 * 气密保险库每个方块的内容物：一个气体槽，只能装一种气体。
 * 容量由该方块等级决定，单位与 CCB 的 GasStack 一致。
 */
public final class GasVaultStorage extends VaultStorage {

    private final long capacity;
    private final GasTank tank;

    public GasVaultStorage(long capacity) {
        super(0);
        this.capacity = Math.max(1, capacity);
        GasTankLimits limits = GasTankLimits.atReferencePressure(this.capacity);
        this.tank = new SmartGasTank(limits.volumeLiters(), limits.maxPressurePa(), this::notifyChanged);
    }

    public GasStorageHandler gasHandler() {
        return tank;
    }

    public long gasAmount() {
        return tank.getStoredAmount();
    }

    @Override
    public int usedUnits() {
        return (int) Math.min(Integer.MAX_VALUE, tank.getStoredAmount());
    }

    @Override
    public int capacityUnits() {
        return (int) Math.min(Integer.MAX_VALUE, capacity);
    }

    @Override
    public CompoundTag save(HolderLookup.Provider registries) {
        return tank.write(registries, new CompoundTag());
    }

    @Override
    public void load(CompoundTag payload, HolderLookup.Provider registries) {
        tank.read(registries, payload);
        notifyChanged();
    }

    @Override
    public void clearAll() {
        tank.drain(Long.MAX_VALUE, GasAction.EXECUTE);
    }

    @Override
    public void dropContents(ServerLevel level, BlockPos pos) {
        // 与铜库一致：气体直接散失，不生成掉落物。
        clearAll();
    }
}
