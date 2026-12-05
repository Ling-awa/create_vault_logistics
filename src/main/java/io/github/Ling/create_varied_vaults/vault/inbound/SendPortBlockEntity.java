package io.github.Ling.create_varied_vaults.vault.inbound;

import java.util.List;
import java.util.UUID;

import io.github.Ling.create_varied_vaults.vault.registry.AllVaults;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

import com.simibubi.create.content.logistics.box.PackageItem;

/**
 * 入库发送端口：无地址，接收检查站给的 (address, contents)，生成带地址包裹放进自己的
 * 9 格缓冲。把它放在 Frogport 下方，Frogport 会从这里的 ItemHandler 抽取包裹。
 */
public class SendPortBlockEntity extends BlockEntity {

    public static final int BUFFER_SLOTS = 9;

    private UUID frequency;
    private final ItemStackHandler buffer = new ItemStackHandler(BUFFER_SLOTS) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return PackageItem.isPackage(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    public SendPortBlockEntity(BlockPos pos, BlockState state) {
        super(AllVaults.SEND_PORT_BE.get(), pos, state);
    }

    public UUID frequency() {
        return frequency;
    }

    public ItemStackHandler buffer() {
        return buffer;
    }

    public boolean hasRoom() {
        for (int slot = 0; slot < buffer.getSlots(); slot++) {
            if (buffer.getStackInSlot(slot).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** 生成一个带地址包裹；contents 最多 9 格。供 P4 调度器调用。 */
    public boolean enqueue(String address, List<ItemStack> contents) {
        if (address == null || address.isBlank() || contents.isEmpty() || !hasRoom()) {
            return false;
        }
        ItemStack box = createPackage(address, contents);
        if (box.isEmpty()) {
            return false;
        }
        ItemStack remainder = ItemHandlerHelper.insertItemStacked(buffer, box, true);
        if (!remainder.isEmpty()) {
            return false;
        }
        ItemHandlerHelper.insertItemStacked(buffer, box, false);
        return true;
    }

    public static ItemStack createPackage(String address, List<ItemStack> contents) {
        ItemStackHandler packageContents = new ItemStackHandler(PackageItem.SLOTS);
        int slot = 0;
        for (ItemStack stack : contents) {
            if (stack.isEmpty()) {
                continue;
            }
            if (slot >= PackageItem.SLOTS) {
                return ItemStack.EMPTY;
            }
            packageContents.setStackInSlot(slot++, stack.copy());
        }
        if (slot == 0) {
            return ItemStack.EMPTY;
        }
        ItemStack box = PackageItem.containing(packageContents);
        PackageItem.addAddress(box, address);
        return box;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (frequency != null) {
            tag.putUUID("Freq", frequency);
        }
        tag.put("Buffer", buffer.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        frequency = tag.hasUUID("Freq") ? tag.getUUID("Freq") : null;
        if (tag.contains("Buffer")) {
            buffer.deserializeNBT(registries, tag.getCompound("Buffer"));
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide && frequency != null) {
            InboundNetwork.registerSendPort(this);
        }
    }

    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide) {
            InboundNetwork.unregisterSendPort(this);
        }
        super.setRemoved();
    }
}
