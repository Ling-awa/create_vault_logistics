package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.simibubi.create.foundation.gui.menu.MenuBase;

import io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseMergeMode;
import io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseTask;
import io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseTaskSavedData;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

/**
 * 仓储管理员（检查站旁的烈焰人/坐骑）打开的整理任务界面。
 *
 * <p>这个界面与检查站方块的整理阈值界面分开：这里管 staging 和任务列表，
 * 检查站方块潜行右键仍然只改排序阈值。
 */
public class WarehouseTaskMenu extends MenuBase<InboundCheckpointBlockEntity> {

    /**
     * No field initializers here: MenuBase's constructor calls createOnClient() before
     * subclass field initializers run, so an initializer would wipe the packet data.
     */
    public String stagingAddress;
    public BlockPos checkpointPos;
    public List<TaskView> tasks;
    public String mergeModeId;
    public int sturdyThreshold;
    public int brassThreshold;
    public int maxInFlight;

    public record TaskView(UUID id, String modeId, int sturdyThreshold, int brassThreshold,
                           int maxInFlight, String state, String stagingAddress) {
    }

    public WarehouseTaskMenu(MenuType<?> type, int id, Inventory inv, RegistryFriendlyByteBuf data) {
        super(type, id, inv, data);
        if (stagingAddress == null) {
            stagingAddress = "";
        }
        if (tasks == null) {
            tasks = List.of();
        }
        if (mergeModeId == null) {
            mergeModeId = WarehouseMergeMode.WEAK.id();
        }
    }

    public WarehouseTaskMenu(MenuType<?> type, int id, Inventory inv,
                             InboundCheckpointBlockEntity checkpoint) {
        super(type, id, inv, checkpoint);
        if (stagingAddress == null) {
            stagingAddress = "";
        }
        if (tasks == null) {
            tasks = List.of();
        }
        if (mergeModeId == null) {
            mergeModeId = WarehouseMergeMode.WEAK.id();
        }
    }

    @Override
    protected void initAndReadInventory(InboundCheckpointBlockEntity checkpoint) {
        if (checkpoint == null) {
            return;
        }
        // The client constructor calls this after createOnClient(); keep the packet data there.
        if (checkpoint.getLevel() instanceof ServerLevel level) {
            checkpointPos = checkpoint.getBlockPos();
            stagingAddress = checkpoint.stagingAddress();
            mergeModeId = checkpoint.taskMergeMode().id();
            sturdyThreshold = checkpoint.taskSturdyThreshold();
            brassThreshold = checkpoint.taskBrassThreshold();
            maxInFlight = checkpoint.taskMaxInFlight();
            tasks = readServerTasks(checkpoint);
        }
    }

    private static List<TaskView> readServerTasks(InboundCheckpointBlockEntity checkpoint) {
        if (!(checkpoint.getLevel() instanceof ServerLevel level)) {
            return List.of();
        }
        List<TaskView> result = new ArrayList<>();
        for (WarehouseTask task : WarehouseTaskSavedData.get(level).tasksAt(checkpoint.getBlockPos())) {
            result.add(new TaskView(task.id(), task.mergeMode().id(), task.sturdyThreshold(),
                task.brassThreshold(), task.maxInFlight(), task.state().name(), task.stagingAddress()));
        }
        return List.copyOf(result);
    }

    @Override
    protected InboundCheckpointBlockEntity createOnClient(RegistryFriendlyByteBuf data) {
        BlockPos pos = data.readBlockPos();
        checkpointPos = pos;
        stagingAddress = data.readUtf();
        mergeModeId = data.readUtf();
        sturdyThreshold = data.readVarInt();
        brassThreshold = data.readVarInt();
        maxInFlight = data.readVarInt();
        int count = data.readVarInt();
        List<TaskView> views = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            views.add(new TaskView(data.readUUID(), data.readUtf(), data.readVarInt(),
                data.readVarInt(), data.readVarInt(), data.readUtf(), data.readUtf()));
        }
        tasks = List.copyOf(views);
        return Minecraft.getInstance().level.getBlockEntity(pos) instanceof InboundCheckpointBlockEntity checkpoint
            ? checkpoint : null;
    }

    @Override
    protected void addSlots() {
    }

    @Override
    protected void saveData(InboundCheckpointBlockEntity checkpoint) {
    }

    @Override
    public boolean stillValid(Player player) {
        return contentHolder != null && !contentHolder.isRemoved()
            && player.canInteractWithBlock(contentHolder.getBlockPos(), 4);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
