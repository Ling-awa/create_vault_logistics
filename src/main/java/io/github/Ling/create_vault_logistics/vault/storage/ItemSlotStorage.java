package io.github.Ling.create_vault_logistics.vault.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/**
 * 物品槽：item / andesite 的存储（PLAN §4.1），也是铜在 P3 之前的临时形态。
 *
 * <p>就是 Create 原版保险库每方块一份 {@code ItemStackHandler} 的做法：格数 = {@code vaultCapacity × 倍率}，
 * 一格一组，没有额外限制。安山合金唯一的差别在长度上限（8:1），不在存储。
 */
public final class ItemSlotStorage extends VaultStorage {

    public ItemSlotStorage(int slots) {
        super(Math.max(1, slots));
    }

    @Override
    public int usedUnits() {
        int used = 0;
        for (int slot = 0; slot < getSlots(); slot++) {
            if (!getStackInSlot(slot).isEmpty()) {
                used++;
            }
        }
        return used;
    }

    @Override
    public int capacityUnits() {
        return getSlots();
    }

    @Override
    public CompoundTag save(HolderLookup.Provider registries) {
        return serializeNBT(registries);
    }

    @Override
    public void load(CompoundTag payload, HolderLookup.Provider registries) {
        CompoundTag tag = payload.copy();
        // 和 Create 原版一致：已有方块以记录里保存的 Size 为准，配置改了也不动老方块；
        // 只有空记录（没有 Size）才用当前变体的槽数。这样调小配置不会截断旧内容。
        if (!tag.contains("Size")) {
            tag.putInt("Size", getSlots());
        }
        io.github.Ling.create_vault_logistics.vault.data.MissingItemHelper.rewriteLegacyItems(tag, registries);
        deserializeNBT(registries, tag);
    }

    @Override
    public void dropContents(ServerLevel level, BlockPos pos) {
        for (int slot = 0; slot < getSlots(); slot++) {
            ItemStack stack = getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            Block.popResource(level, pos, stack);
            setStackInSlot(slot, ItemStack.EMPTY);
        }
    }
}
