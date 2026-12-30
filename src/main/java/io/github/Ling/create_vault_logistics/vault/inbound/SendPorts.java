package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;

import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.packager.PackagerBlock;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packager.repackager.RepackagerBlockEntity;
import com.simibubi.create.content.logistics.vault.ItemVaultBlock;
import com.simibubi.create.content.logistics.vault.ItemVaultBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * 入库发送端口：不再新增方块，直接复用原版打包机。
 *
 * <p>检查站背面贴着的那个容器（多方块保险库算整个多方块）上贴着的打包机就是它的
 * 发送端口。检查站只负责把整理好的包裹放进打包机的 {@code queuedExitingPackages}；
 * 托盘动画、heldBox、以及动画结束时唤醒正上方 Frogport，全部由
 * {@link PackagerBlockEntity} 自己完成。
 *
 * <p>因此端口不需要单独的方块、频率注册表或渲染器，也没有任何需要持久化的端口状态：
 * 队列余量、当前地址、在途状态都能从打包机自己的公开字段现算。
 */
public final class SendPorts {

    /** 单个打包机最多排多少个待发送包裹；沿用旧发送端口的上限。 */
    public static final int QUEUE_LIMIT = 16;

    private SendPorts() {
    }

    /** 扫描贴在给定容器方块（含多方块全部部件）上的普通打包机。 */
    public static List<PackagerBlockEntity> find(Level level, BlockPos anchor) {
        if (level == null || level.isClientSide) {
            return List.of();
        }
        List<BlockPos> blocks = containerBlocks(level, anchor);
        Set<BlockPos> blockSet = new HashSet<>(blocks);
        Set<PackagerBlockEntity> ports = new LinkedHashSet<>();
        for (BlockPos part : blocks) {
            for (Direction side : Direction.values()) {
                BlockPos pos = part.relative(side);
                if (!(level.getBlockEntity(pos) instanceof PackagerBlockEntity packager)
                    || packager instanceof RepackagerBlockEntity) {
                    continue;
                }
                // "贴着"：打包机的背面必须真的落在这个容器的某个方块上，而不是只和它
                // 相邻、却朝着别的容器。多方块保险库的背面可以是另一个部件。
                Direction facing = packager.getBlockState().getValue(PackagerBlock.FACING);
                if (!blockSet.contains(packager.getBlockPos().relative(facing.getOpposite()))) {
                    continue;
                }
                ports.add(packager);
            }
        }
        return new ArrayList<>(ports);
    }

    /** 容器占用的所有方块：多方块保险库返回整个多方块，其余容器只返回自己。 */
    public static List<BlockPos> containerBlocks(Level level, BlockPos anchor) {
        if (level == null) {
            return List.of();
        }
        BlockEntity target = level.getBlockEntity(anchor);
        if (target instanceof VaultBlockEntity vault) {
            VaultBlockEntity controller = vault.getControllerBE() instanceof VaultBlockEntity resolved
                ? resolved : vault;
            List<BlockPos> parts = new ArrayList<>();
            for (VaultBlockEntity part : controller.parts()) {
                parts.add(part.getBlockPos());
            }
            return parts;
        }
        if (target instanceof ItemVaultBlockEntity vault) {
            return itemVaultBlocks(level, vault);
        }
        if (target instanceof ChestBlockEntity chest) {
            return chestBlocks(level, chest);
        }
        return target == null ? List.of() : List.of(anchor);
    }

    /** A vanilla double chest is one 54-slot container even though it has two blocks. */
    private static List<BlockPos> chestBlocks(Level level, ChestBlockEntity chest) {
        List<BlockPos> blocks = new ArrayList<>(2);
        blocks.add(chest.getBlockPos());
        BlockState state = chest.getBlockState();
        if (!state.hasProperty(ChestBlock.TYPE)
            || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) {
            return blocks;
        }
        BlockPos other = chest.getBlockPos().relative(ChestBlock.getConnectedDirection(state));
        // Do not trust the TYPE property alone: another mod or a half-broken chest
        // may leave a stale type while the other block is no longer a chest.
        if (level.getBlockEntity(other) instanceof ChestBlockEntity) {
            blocks.add(other);
        }
        return blocks;
    }

    /** Create 原版物品保险库也是多方块；它没有 parts()，按 controller 的宽高还原。 */
    private static List<BlockPos> itemVaultBlocks(Level level, ItemVaultBlockEntity vault) {
        ItemVaultBlockEntity controller = vault.getControllerBE();
        if (controller == null) {
            controller = vault;
        }
        boolean alongZ = controller.getBlockState().getValue(ItemVaultBlock.HORIZONTAL_AXIS)
            == Direction.Axis.Z;
        int width = Math.max(1, controller.getWidth());
        int length = Math.max(1, controller.getHeight());
        List<BlockPos> parts = new ArrayList<>(width * width * length);
        for (int layer = 0; layer < length; layer++) {
            for (int a = 0; a < width; a++) {
                for (int b = 0; b < width; b++) {
                    BlockPos pos = alongZ
                        ? controller.getBlockPos().offset(a, b, layer)
                        : controller.getBlockPos().offset(layer, a, b);
                    if (level.getBlockEntity(pos) instanceof ItemVaultBlockEntity) {
                        parts.add(pos);
                    }
                }
            }
        }
        return parts.isEmpty() ? List.of(vault.getBlockPos()) : parts;
    }

    /**
     * 接了库存链接或被红石通电的打包机有自己的工作：前者会把中转仓内容广播成可下单
     * 库存、也可能被网络要求从仓库打包；后者一通电就从仓库打包。这两种都不该再被
     * 检查站当作发送端口。
     */
    public static boolean isUsable(PackagerBlockEntity port) {
        BlockState state = port.getBlockState();
        if (!state.hasProperty(PackagerBlock.POWERED) || !state.hasProperty(PackagerBlock.LINKED)) {
            return true;
        }
        return !state.getValue(PackagerBlock.POWERED) && !state.getValue(PackagerBlock.LINKED);
    }

    public static boolean hasRoom(PackagerBlockEntity port) {
        return port.heldBox.isEmpty() && port.queuedExitingPackages.size() < QUEUE_LIMIT;
    }

    /** 这个端口正在发往的地址；空闲时返回 null。 */
    public static String address(PackagerBlockEntity port) {
        String held = addressOf(port.heldBox);
        if (held != null) {
            return held;
        }
        for (BigItemStack entry : port.queuedExitingPackages) {
            String queued = addressOf(entry.stack);
            if (queued != null) {
                return queued;
            }
        }
        return null;
    }

    private static String addressOf(ItemStack box) {
        if (box.isEmpty() || !PackageItem.isPackage(box)) {
            return null;
        }
        String address = PackageItem.getAddress(box);
        return address == null || address.isBlank() ? null : address;
    }

    /**
     * 一个端口同一时间只发一个地址：它的 Frogport 可能只连着一个目标，混着塞会把包裹
     * 送到别的网络去。队列清空后自动解禁。
     */
    public static boolean canAccept(PackagerBlockEntity port, String address) {
        if (address == null || address.isBlank() || !hasRoom(port)) {
            return false;
        }
        String current = address(port);
        return current == null || current.equals(address);
    }

    public static boolean enqueue(PackagerBlockEntity port, String address, List<ItemStack> contents) {
        if (!canAccept(port, address)) {
            return false;
        }
        ItemStack box = createPackage(address, contents);
        if (box.isEmpty()) {
            return false;
        }
        return enqueueBox(port, box);
    }

    /** 流体/气体包裹已经是成品包裹，只补地址。 */
    public static boolean enqueuePackage(PackagerBlockEntity port, String address, ItemStack box) {
        if (!canAccept(port, address) || box.isEmpty() || !PackageItem.isPackage(box)) {
            return false;
        }
        PackageItem.addAddress(box, address);
        return enqueueBox(port, box);
    }

    private static boolean enqueueBox(PackagerBlockEntity port, ItemStack box) {
        port.queuedExitingPackages.add(new BigItemStack(box, 1));
        port.setChanged();
        return true;
    }

    /** 只撤销还排在队尾、尚未被 tick 搬进 heldBox 的包裹。 */
    public static void rollback(PackagerBlockEntity port, int count) {
        for (int i = 0; i < count && !port.queuedExitingPackages.isEmpty(); i++) {
            port.queuedExitingPackages.remove(port.queuedExitingPackages.size() - 1);
        }
        port.setChanged();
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
            ItemStack copy = stack.copy();
            packageContents.setStackInSlot(slot++, copy);
        }
        if (slot == 0) {
            return ItemStack.EMPTY;
        }
        ItemStack box = PackageItem.containing(packageContents);
        PackageItem.addAddress(box, address);
        return box;
    }
}
