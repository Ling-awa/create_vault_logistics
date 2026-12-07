package io.github.Ling.create_vault_logistics.vault.storage;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

/**
 * 坚固板的可变长度组合处理：每个部件只暴露"类型数 + 空槽"，
 * 所以不能再用要求所有部件等长的 {@code SameSizeCombinedInvWrapper}。
 *
 * <p>槽位是动态计算的：{@code getSlots()} 每次都按当前各部件求和。Create 的
 * 打包机/仓库管理员/管道每次操作都会重新查询，因此可以工作；如果某个第三方模组
 * 缓存了旧槽号，插入/取出后槽号可能移动，这是该方案的已知代价。
 */
public final class SturdyCombinedItemHandler implements IItemHandlerModifiable {

    private final IItemHandlerModifiable[] parts;

    public SturdyCombinedItemHandler(IItemHandlerModifiable[] parts) {
        this.parts = parts;
    }

    @Override
    public int getSlots() {
        int total = 0;
        for (IItemHandlerModifiable part : parts) {
            total += part.getSlots();
        }
        return total;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        Locator locator = locate(slot);
        return locator == null ? ItemStack.EMPTY : locator.handler.getStackInSlot(locator.localSlot);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        Locator locator = locate(slot);
        return locator == null ? stack : locator.handler.insertItem(locator.localSlot, stack, simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        Locator locator = locate(slot);
        return locator == null ? ItemStack.EMPTY : locator.handler.extractItem(locator.localSlot, amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        Locator locator = locate(slot);
        return locator == null ? 0 : locator.handler.getSlotLimit(locator.localSlot);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        Locator locator = locate(slot);
        return locator != null && locator.handler.isItemValid(locator.localSlot, stack);
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        Locator locator = locate(slot);
        if (locator != null) {
            locator.handler.setStackInSlot(locator.localSlot, stack);
        }
    }

    private Locator locate(int slot) {
        if (slot < 0) {
            return null;
        }
        int offset = 0;
        for (IItemHandlerModifiable part : parts) {
            int size = part.getSlots();
            if (slot < offset + size) {
                return new Locator(part, slot - offset);
            }
            offset += size;
        }
        return null;
    }

    private record Locator(IItemHandlerModifiable handler, int localSlot) {
    }
}
