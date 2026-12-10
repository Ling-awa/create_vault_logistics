package io.github.Ling.create_vault_logistics.vault.compat;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.api.packager.unpacking.UnpackingHandler;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;
import io.github.Ling.create_vault_logistics.vault.storage.BrassStorage;
import io.github.Ling.create_vault_logistics.vault.storage.SturdyStorage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/**
 * 打包机/包裹**卸货**（unpack）到保险库时的处理器（PLAN §10.9）。
 *
 * <p>为什么必须自己写：Create 默认的 {@code DefaultUnpackingHandler} 在 simulate 阶段用
 * "槽上限 / 最大堆叠"来估算空间，它假设：
 * <ol>
 *   <li>一个槽最多放 `min(该物品最大堆叠, getSlotLimit())` 个——对黄铜（一格能放 10 亿）不成立，
 *       于是"已经有 64 个以上"的槽会被算成负数空间，包裹永远进不来；</li>
 *   <li>每个空槽都能独立地收下一整叠——对坚固板（额度跨格共享）不成立，于是它会高估容量，
 *       放行之后真实插入只进得去一部分，剩下的被 `insertItemStacked` 的返回值**静默丢弃**。</li>
 * </ol>
 *
 * <p>这里按各自的真实语义做 simulate：坚固板看"额度还剩多少件"，黄铜看"同种还有没有空间 / 还有没有空类型位"；
 * 只有 simulate 通过才真的插入。真实插入万一还剩（理论上不会），**掉在方块旁**而不是丢掉。
 */
public final class VaultUnpackingHandler implements UnpackingHandler {

    public static final VaultUnpackingHandler INSTANCE = new VaultUnpackingHandler();

    private VaultUnpackingHandler() {
    }

    @Override
    public boolean unpack(Level level, BlockPos pos, BlockState state, Direction side, List<ItemStack> items,
                          @org.jetbrains.annotations.Nullable PackageOrderWithCrafts orderContext, boolean simulate) {
        if (level.isClientSide || !(level.getBlockEntity(pos) instanceof VaultBlockEntity part)) {
            return false;
        }
        VaultBlockEntity controller = part.getControllerBE() instanceof VaultBlockEntity resolved ? resolved : part;
        List<ItemStack> cleaned = clean(items);
        return switch (controller.variant().kind()) {
            case STURDY -> unpackSturdy(level, pos, controller, cleaned, simulate);
            case BRASS -> unpackBrass(level, pos, controller, cleaned, simulate);
            case GAS -> false;
            // 物品槽（item / andesite / 铜）的槽永远 ≤64，默认处理器的假设成立，交给它。
            default -> UnpackingHandler.DEFAULT.unpack(level, pos, state, side, cleaned, orderContext, simulate);
        };
    }

    /** The routing marker must never be written into a real warehouse inventory. */
    private static List<ItemStack> clean(List<ItemStack> items) {
        List<ItemStack> result = new ArrayList<>(items.size());
        for (ItemStack stack : items) {
            ItemStack copy = stack.copy();
            copy.remove(AllVaults.REBALANCE_TARGET.get());
            result.add(copy);
        }
        return result;
    }

    /** 坚固板：任意物品一件占 1 点额度，格数 == 额度 ⇒ "总件数 ≤ 剩余额度"就是全部条件。 */
    private static boolean unpackSturdy(Level level, BlockPos pos, VaultBlockEntity controller,
                                        List<ItemStack> items, boolean simulate) {
        long capacity = 0;
        long used = 0;
        for (VaultBlockEntity part : controller.parts()) {
            if (part.storage() instanceof SturdyStorage sturdy) {
                capacity += sturdy.capacityUnits();
                used += sturdy.usedUnits();
            }
        }
        long incoming = 0;
        for (ItemStack stack : items) {
            incoming += stack.getCount();
        }
        if (incoming > capacity - used) {
            return false;
        }
        return simulate || insertAll(level, pos, controller, items);
    }

    /** 黄铜：按类型表模拟——同种先加进还有空间的类型，否则占一个空类型位；两个都没有就整包拒收。 */
    private static boolean unpackBrass(Level level, BlockPos pos, VaultBlockEntity controller,
                                       List<ItemStack> items, boolean simulate) {
        List<PlannedType> plan = new ArrayList<>();
        for (VaultBlockEntity part : controller.parts()) {
            if (part.storage() instanceof BrassStorage brass) {
                for (int slot = 0; slot < brass.getSlots(); slot++) {
                    plan.add(new PlannedType(brass.prototypeInSlot(slot), brass.amountInSlot(slot)));
                }
            }
        }

        for (ItemStack stack : items) {
            int remaining = stack.getCount();
            if (remaining <= 0) {
                continue;
            }
            for (PlannedType type : plan) {
                if (remaining <= 0) {
                    break;
                }
                if (type.prototype.isEmpty() || !ItemStack.isSameItemSameComponents(type.prototype, stack)) {
                    continue;
                }
                long space = (long) BrassStorage.MAX_AMOUNT - type.amount;
                int added = (int) Math.min(space, remaining);
                type.amount += added;
                remaining -= added;
            }
            for (PlannedType type : plan) {
                if (remaining <= 0) {
                    break;
                }
                if (!type.prototype.isEmpty()) {
                    continue;
                }
                type.prototype = stack.copyWithCount(1);
                type.amount = remaining;
                remaining = 0;
            }
            if (remaining > 0) {
                return false;
            }
        }

        return simulate || insertAll(level, pos, controller, items);
    }

    /**
     * 真正插入。simulate 已经保证放得下，这里用和默认处理器相同的"逐叠塞"方式；
     * 万一还剩（并发/状态被别的路径改了），**掉出来**并打 WARN——绝不静默消失。
     */
    private static boolean insertAll(Level level, BlockPos pos, VaultBlockEntity controller, List<ItemStack> items) {
        IItemHandler target = controller.getItemHandlerForSide();
        if (target == null) {
            return false;
        }
        for (ItemStack stack : items) {
            ItemStack remainder = ItemHandlerHelper.insertItemStacked(target, stack.copy(), false);
            if (!remainder.isEmpty()) {
                Block.popResource(level, pos, remainder);
                CreateVaultLogistics.LOGGER.warn(
                    "[vault] unpacking into {} left {} x{} over; dropped next to the block instead of voiding it",
                    controller.variant().id(), remainder.getItem(), remainder.getCount());
            }
        }
        return true;
    }

    /** simulate 用的可变类型位。 */
    private static final class PlannedType {
        private ItemStack prototype;
        private int amount;

        private PlannedType(ItemStack prototype, int amount) {
            this.prototype = prototype;
            this.amount = amount;
        }
    }
}
