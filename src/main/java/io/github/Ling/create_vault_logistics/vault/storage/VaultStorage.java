package io.github.Ling.create_vault_logistics.vault.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

import io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshot;
import io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshots;

/**
 * 一个方块的**内容物**，三种实现对应三种功能（PLAN §4.2 / §4.3）：
 *
 * <ul>
 *   <li>{@link ItemSlotStorage}：item / andesite（今天的铜也暂时走这里，P3 换成流体槽）；</li>
 *   <li>{@link SturdyStorage}：坚固板的**计件额度**（400/800/1200/2000 件，一格仍是一组）；</li>
 *   <li>{@link BrassStorage}：黄铜的**类型表**（1/2/3/5 种，每种 ≤ {@link Integer#MAX_VALUE}）。</li>
 * </ul>
 *
 * <p>为什么继承 {@link ItemStackHandler}：父类 {@code ItemVaultBlockEntity#getInventoryOfBlock()} 的返回类型
 * 就钉死成它，而且能力拼装（{@code SameSizeCombinedInvWrapper}）要的是 {@code IItemHandlerModifiable}。
 * 黄铜并不真的用父类的格子数组（它自己维护类型表），继承只是为了满足这个签名——别被 `super(size)` 骗了。
 *
 * <p>存盘格式由子类决定（物品槽/坚固板用父类的稀疏 `Items`，黄铜用 `Types`）；**区块 NBT 里没有内容物**，
 * 这些 payload 只进侧车记录（PLAN §4.8）。
 */
public abstract class VaultStorage extends ItemStackHandler {

    /** 掉落时"按组掉"的上限：超过这么多组就合并成一个超额堆叠掉，避免几百万个掉落物。 */
    private static final int DROP_CHUNK_STACKS = 64;

    private Runnable changeListener = () -> {
    };

    protected VaultStorage(int size) {
        super(size);
    }

    /** 内容变化时通知方块实体（落盘 / 比较器 / 脏标记）。加载与掉落期间由方块实体自己屏蔽。 */
    public void setChangeListener(Runnable listener) {
        this.changeListener = listener == null ? () -> {
        } : listener;
    }

    @Override
    protected void onContentsChanged(int slot) {
        changeListener.run();
    }

    protected void notifyChanged() {
        changeListener.run();
    }

    /** 比较器用的"已用单位"：物品槽 = 有东西的格数，坚固板 = 件数，黄铜 = 占用的种类数。 */
    public abstract int usedUnits();

    /** 比较器用的"总单位"：格数 / 额度 / 种类上限。 */
    public abstract int capacityUnits();

    /** 0..15：按已用单位占总单位的比例；有任何内容至少给 1（和箱子/原版保险库一致）。 */
    public int comparatorLevel() {
        int capacity = capacityUnits();
        if (capacity <= 0) {
            return 0;
        }
        int used = Math.min(usedUnits(), capacity);
        if (used <= 0) {
            return 0;
        }
        return Math.max(1, (int) (used * 15L / capacity));
    }

    public abstract CompoundTag save(HolderLookup.Provider registries);

    public abstract void load(CompoundTag payload, HolderLookup.Provider registries);

    /**
     * 给入库检查站/站点用的容量快照。普通槽位存储默认按标准槽位模拟；
     * 黄铜/坚固板会重写成自己的类型/件数语义。
     */
    public CapacitySnapshot capacitySnapshot() {
        return CapacitySnapshots.forItemHandler(this);
    }

    /** 流体存储（铜）返回自己；其余类型没有流体能力。 */
    public IFluidHandler asFluidHandler() {
        return null;
    }

    /** 拆方块时把内容物掉出来，调用后内容为空（PLAN §4.8.3）。 */
    public abstract void dropContents(ServerLevel level, BlockPos pos);

    /** 清空（不负责落盘语义，调用方自己决定）。 */
    public void clearAll() {
        for (int slot = 0; slot < getSlots(); slot++) {
            setStackInSlot(slot, ItemStack.EMPTY);
        }
    }

    /**
     * 把一叠东西尽量塞进来（装置落地 / 迁移用）。塞不下的部分**不会再吐回来**：
     * 调用方要么提前确认容量，要么接受丢弃——常规插入请直接用 {@code insertItem}。
     */
    public void insertStacked(ItemStack stack) {
        ItemStack remaining = stack;
        for (int slot = 0; slot < getSlots() && !remaining.isEmpty(); slot++) {
            remaining = insertItem(slot, remaining, false);
        }
    }

    /**
     * 掉一堆东西。少量（≤64 组）按组掉，玩家看到的是熟悉的掉落物；
     * 超过这个量（黄铜真的会存到几十万上百万）就掉一个"超额堆叠"，拾取时原版会自己拆成多组，
     * 否则一次拆方块能刷出几十万个实体把服务器拖死。数值不会丢。
     */
    protected static void dropStack(ServerLevel level, BlockPos pos, ItemStack prototype, int amount) {
        if (prototype.isEmpty() || amount <= 0) {
            return;
        }
        int max = Math.max(1, prototype.getMaxStackSize());
        if (amount <= max * DROP_CHUNK_STACKS) {
            int left = amount;
            while (left > 0) {
                int chunk = Math.min(left, max);
                Block.popResource(level, pos, prototype.copyWithCount(chunk));
                left -= chunk;
            }
        } else {
            Block.popResource(level, pos, prototype.copyWithCount(amount));
        }
    }
}
