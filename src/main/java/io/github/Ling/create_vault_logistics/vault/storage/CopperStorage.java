package io.github.Ling.create_vault_logistics.vault.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * 铜：**每方块一个流体槽**（PLAN §4.4，用户 2026-12-04 口径）。
 *
 * <p>每方块 1 个槽，容量按档位 20,000 / 40,000 / 60,000 / 100,000 mB。同种（
 * {@code FluidStack.isSameFluidSameComponents}，含组件）才能续进去，异种必须换一个空槽——
 * 多方块层面的"自动分槽"由 {@link CombinedFluidVaultHandler} 负责，本类只管自己这一格。
 *
 * <p>拆方块时**流体直接消失**（用户 2026-12-04 定）：Create 没有"流体包裹"，掉出来也无处安放。
 *
 * <p>它继承 {@link VaultStorage}（因此也继承了一个 0 格的 {@code ItemStackHandler}）只是为了复用
 * "变更通知 / 比较器单位 / 落盘 / 掉落"这套骨架；物品那一侧对本类没有意义，方块实体也不会注册物品能力。
 */
public final class CopperStorage extends VaultStorage implements IFluidHandler {

    private final int capacity;
    private FluidStack fluid = FluidStack.EMPTY;

    public CopperStorage(int capacityMb) {
        super(0);
        this.capacity = Math.max(1, capacityMb);
    }

    public int capacityMb() {
        return capacity;
    }

    /** 这个方块里现在装的流体（可能是空）。 */
    public FluidStack fluid() {
        return fluid;
    }

    @Override
    public int usedUnits() {
        return fluid.getAmount();
    }

    @Override
    public int capacityUnits() {
        return capacity;
    }

    @Override
    public io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshot capacitySnapshot() {
        // 铜只存流体；物品包裹不能进铜保险库。
        return io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshots.empty();
    }

    @Override
    public IFluidHandler asFluidHandler() {
        return this;
    }

    // ------------------------------------------------------------------ 存盘

    @Override
    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        if (!fluid.isEmpty()) {
            tag.put("Fluid", fluid.save(registries));
        }
        return tag;
    }

    @Override
    public void load(CompoundTag payload, HolderLookup.Provider registries) {
        FluidStack loaded = FluidStack.EMPTY;
        if (payload.get("Fluid") instanceof CompoundTag fluidTag) {
            loaded = io.github.Ling.create_vault_logistics.vault.data.MissingFluidHelper
                .parseOrPlaceholder(registries, fluidTag);
            if (loaded.getAmount() > capacity) {
                loaded = loaded.copyWithAmount(capacity);
            }
        }
        fluid = loaded;
        notifyChanged();
    }

    @Override
    public void dropContents(ServerLevel level, BlockPos pos) {
        clearAll();
    }

    @Override
    public void clearAll() {
        if (!fluid.isEmpty()) {
            fluid = FluidStack.EMPTY;
            notifyChanged();
        }
    }

    // ------------------------------------------------------------------ IFluidHandler（单格）

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        return tank == 0 ? fluid : FluidStack.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        return tank == 0 ? capacity : 0;
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        return tank == 0
            && (stack.isEmpty() || fluid.isEmpty() || FluidStack.isSameFluidSameComponents(fluid, stack));
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (resource.isEmpty()) {
            return 0;
        }
        if (fluid.isEmpty()) {
            int toFill = Math.min(capacity, resource.getAmount());
            if (toFill > 0 && action.execute()) {
                fluid = resource.copyWithAmount(toFill);
                notifyChanged();
            }
            return toFill;
        }
        if (!FluidStack.isSameFluidSameComponents(fluid, resource)) {
            return 0;
        }
        int space = capacity - fluid.getAmount();
        int toFill = Math.min(space, resource.getAmount());
        if (toFill > 0 && action.execute()) {
            fluid = fluid.copyWithAmount(fluid.getAmount() + toFill);
            notifyChanged();
        }
        return toFill;
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        if (resource.isEmpty() || fluid.isEmpty() || !FluidStack.isSameFluidSameComponents(fluid, resource)) {
            return FluidStack.EMPTY;
        }
        return drain(resource.getAmount(), action);
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        if (maxDrain <= 0 || fluid.isEmpty()) {
            return FluidStack.EMPTY;
        }
        int drained = Math.min(fluid.getAmount(), maxDrain);
        FluidStack out = fluid.copyWithAmount(drained);
        if (action.execute()) {
            fluid = drained >= fluid.getAmount() ? FluidStack.EMPTY : fluid.copyWithAmount(fluid.getAmount() - drained);
            notifyChanged();
        }
        return out;
    }
}
