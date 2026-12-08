package io.github.Ling.create_vault_logistics.vault.compat.ccb;

import io.github.Ling.create_vault_logistics.vault.storage.VaultStorage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

import net.ty.createcraftedbeginning.api.gas.GasAction;
import net.ty.createcraftedbeginning.api.gas.GasPressureLimits;
import net.ty.createcraftedbeginning.api.gas.handler.GasStorageHandler;
import net.ty.createcraftedbeginning.gas.storage.GasTank;
import net.ty.createcraftedbeginning.gas.storage.GasTankLimits;
import net.ty.createcraftedbeginning.gas.storage.GasTankMutationResult;
import net.ty.createcraftedbeginning.gas.storage.SmartGasTank;

/**
 * 气密保险库每个方块的内容物：一个气体槽，只能装一种气体。
 *
 * <p>每方块有一个固定的气体体积（L）；可装 GU 由 CCB 的公式
 * {@code GU = L × ambientPressurePa / 100000} 决定，所以主世界/下界/末地的
 * 同一方块容量不同，和 CCB 气密储罐、气体解包机使用同一套环境压力语义。
 */
public final class GasVaultStorage extends VaultStorage {

    private final long volumeLiters;
    private final GasTank tank;
    private long maxPressurePa;

    public GasVaultStorage(long volumeLiters) {
        super(0);
        this.volumeLiters = Math.max(1, volumeLiters);
        this.maxPressurePa = GasPressureLimits.SAFE_PRESSURE_PA;
        GasTankLimits limits = GasTankLimits.atReferencePressure(this.volumeLiters);
        this.tank = new SmartGasTank(limits.volumeLiters(), limits.maxPressurePa(), this::notifyChanged);
    }

    /**
     * Reconfigure this block's pressure ceiling to the local atmosphere. The tank is
     * not overfilled: if a lower-pressure dimension cannot hold the current gas, the
     * excess is vented just like a pressure vessel opening to a thinner atmosphere.
     */
    public void setAmbientPressure(long pressurePa) {
        long nextPressure = pressurePa > 0
            ? Math.min(GasPressureLimits.HARD_PRESSURE_PA, pressurePa)
            : GasPressureLimits.SAFE_PRESSURE_PA;
        if (nextPressure == maxPressurePa) {
            return;
        }
        GasTankLimits next = new GasTankLimits(volumeLiters, nextPressure);
        GasTankMutationResult result = tank.tryReconfigure(next);
        if (!result.accepted() && result.excessAmount() > 0) {
            tank.drain(result.excessAmount(), GasAction.EXECUTE);
            result = tank.tryReconfigure(next);
        }
        if (result.accepted()) {
            maxPressurePa = nextPressure;
            notifyChanged();
        }
    }

    public long volumeLiters() {
        return volumeLiters;
    }

    public long maxPressurePa() {
        return maxPressurePa;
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
        return (int) Math.min(Integer.MAX_VALUE, tank.getMaxAmount());
    }

    @Override
    public CompoundTag save(HolderLookup.Provider registries) {
        return tank.write(registries, new CompoundTag());
    }

    @Override
    public void load(CompoundTag payload, HolderLookup.Provider registries) {
        tank.read(registries, payload);
        long excess = tank.getStoredAmount() - tank.getMaxAmount();
        if (excess > 0) {
            tank.drain(excess, GasAction.EXECUTE);
        }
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
