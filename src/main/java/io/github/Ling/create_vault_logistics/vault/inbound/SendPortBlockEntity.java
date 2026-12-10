package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.List;
import java.util.UUID;

import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;

/**
 * 入库发送端口：继承 Create 的 PackagerBlockEntity，拥有同样的托盘/手臂动画、
 * 打包音效和 heldBox 输出。检查站把 job 放进 queuedExitingPackages，动画结束后
 * 包裹才会出现在 heldBox，随后可由任意包裹接收端或玩家取走。
 */
public class SendPortBlockEntity extends PackagerBlockEntity {

    private UUID frequency;
    private String assignedAddress;
    private long lastEnqueueTick;

    public SendPortBlockEntity(BlockPos pos, BlockState state) {
        super(AllVaults.SEND_PORT_BE.get(), pos, state);
    }

    public UUID frequency() {
        return frequency;
    }

    public String assignedAddress() {
        return assignedAddress;
    }

    public boolean hasActiveWork() {
        return !heldBox.isEmpty() || !queuedExitingPackages.isEmpty();
    }

    /** 队列里最多排多少个待打包包裹；真正的 9 格物品内容仍由 PackageItem 限制。 */
    public boolean hasRoom() {
        return heldBox.isEmpty() && queuedExitingPackages.size() < 16;
    }

    /** 检查站调度用：冷却、地址占用、队列空间。 */
    public boolean canAccept(String address, long now) {
        if (address == null || address.isBlank() || !hasRoom()) {
            return false;
        }
        if (assignedAddress != null && !assignedAddress.equals(address)) {
            return false;
        }
        if (assignedAddress != null && hasActiveWork()) {
            return true;
        }
        return now - lastEnqueueTick >= 4;
    }

    /**
     * 检查站 job 入口：只负责把“待打包包裹”放进队列；动画由父类 tick 驱动，
     * 动画结束后 heldBox 才会出现，随后可由任意包裹接收端/玩家取走。
     */
    public boolean enqueue(String address, List<ItemStack> contents) {
        if (address == null || address.isBlank() || contents.isEmpty() || !hasRoom()) {
            return false;
        }
        if (assignedAddress != null && !assignedAddress.equals(address) && hasActiveWork()) {
            return false;
        }
        ItemStack box = createPackage(address, contents);
        if (box.isEmpty()) {
            return false;
        }
        assignedAddress = address;
        lastEnqueueTick = level == null ? 0 : level.getGameTime();
        queuedExitingPackages.add(new BigItemStack(box, 1));
        notifyUpdate();
        return true;
    }

    /** 撤销本次 dispatch 已经排进队列、但尚未开始动画的包裹，避免失败重试时复制。 */
    public void rollbackEnqueued(int count) {
        for (int i = 0; i < count && !queuedExitingPackages.isEmpty(); i++) {
            queuedExitingPackages.remove(queuedExitingPackages.size() - 1);
        }
        notifyUpdate();
    }

    /** Queue a pre-built Fluid Logistics package without wrapping it in an item package. */
    public boolean enqueueFluidPackage(String address, ItemStack box) {
        if (box.isEmpty() || !PackageItem.isPackage(box) || address == null || address.isBlank()
            || !hasRoom()) {
            return false;
        }
        if (assignedAddress != null && !assignedAddress.equals(address) && hasActiveWork()) {
            return false;
        }
        PackageItem.addAddress(box, address);
        assignedAddress = address;
        lastEnqueueTick = level == null ? 0 : level.getGameTime();
        queuedExitingPackages.add(new BigItemStack(box, 1));
        notifyUpdate();
        return true;
    }

    /**
     * Queue a pre-built gas balloon. The balloon is a Create PackageItem with a GasStack
     * component; only its address is changed so it travels to the target gas unpackager.
     */
    public boolean enqueueGasPackage(String address, ItemStack balloon) {
        return enqueueFluidPackage(address, balloon);
    }

    @Override
    public void tick() {
        super.tick();
        if (level != null && !level.isClientSide && !hasActiveWork()) {
            assignedAddress = null;
        }
    }

    public static ItemStack createPackage(String address, List<ItemStack> contents) {
        return createPackage(address, contents, null);
    }

    /**
     * 整理任务用：给包裹内每件物品写入最终目标地址。检查站读到后会只按这个地址分拣，
     * 并在生成下一段包裹前剥掉该组件，避免组件污染真实仓库库存。
     */
    public static ItemStack createPackage(String address, List<ItemStack> contents,
                                          String targetHint) {
        ItemStackHandler packageContents = new ItemStackHandler(PackageItem.SLOTS);
        int slot = 0;
        for (ItemStack stack : contents) {
            if (stack.isEmpty()) {
                continue;
            }
            if (slot >= PackageItem.SLOTS) {
                return ItemStack.EMPTY;
            }
            ItemStack copy = stack.copy();
            // The routing marker belongs to the package, never to the stored item.
            // Strip any stale marker before applying the new destination hint.
            copy.remove(AllVaults.REBALANCE_TARGET.get());
            if (targetHint != null && !targetHint.isBlank()) {
                copy.set(AllVaults.REBALANCE_TARGET.get(), targetHint);
            }
            packageContents.setStackInSlot(slot++, copy);
        }
        if (slot == 0) {
            return ItemStack.EMPTY;
        }
        ItemStack box = PackageItem.containing(packageContents);
        PackageItem.addAddress(box, address);
        return box;
    }

    /** 不按红石/目标容器自动打包；只接受检查站 enqueue。 */
    @Override
    public void attemptToSend(List<com.simibubi.create.content.logistics.packager.PackagingRequest> queuedRequests) {
    }

    @Override
    protected void read(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(compound, registries, clientPacket);
        frequency = compound.hasUUID("Freq") ? compound.getUUID("Freq") : null;
        assignedAddress = compound.contains("AssignedAddress") ? compound.getString("AssignedAddress") : null;
        lastEnqueueTick = compound.getLong("LastEnqueueTick");
    }

    @Override
    protected void write(CompoundTag compound, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(compound, registries, clientPacket);
        if (frequency != null) {
            compound.putUUID("Freq", frequency);
        }
        if (assignedAddress != null) {
            compound.putString("AssignedAddress", assignedAddress);
        }
        compound.putLong("LastEnqueueTick", lastEnqueueTick);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide && frequency != null) {
            InboundNetwork.registerSendPort(this);
        }
    }

    @Override
    public void invalidate() {
        if (level != null && !level.isClientSide) {
            InboundNetwork.unregisterSendPort(this);
        }
        super.invalidate();
    }
}
