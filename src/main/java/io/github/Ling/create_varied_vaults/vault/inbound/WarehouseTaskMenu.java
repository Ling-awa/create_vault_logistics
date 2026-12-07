package io.github.Ling.create_varied_vaults.vault.inbound;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.simibubi.create.foundation.gui.menu.MenuBase;

import io.github.Ling.create_varied_vaults.CreateVariedVaults;
import io.github.Ling.create_varied_vaults.vault.warehouse.WarehouseTask;
import io.github.Ling.create_varied_vaults.vault.warehouse.WarehouseTaskSavedData;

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

    public String stagingAddress = "";
    public BlockPos checkpointPos;
    public List<TaskView> tasks = List.of();

    public record TaskView(UUID id, String typeId, int threshold, String state, String stagingAddress) {
    }

    public WarehouseTaskMenu(MenuType<?> type, int id, Inventory inv, RegistryFriendlyByteBuf data) {
        super(type, id, inv, data);
    }

    public WarehouseTaskMenu(MenuType<?> type, int id, Inventory inv,
                             InboundCheckpointBlockEntity checkpoint) {
        super(type, id, inv, checkpoint);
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
            tasks = readServerTasks(checkpoint);
        }
    }

    private static List<TaskView> readServerTasks(InboundCheckpointBlockEntity checkpoint) {
        if (!(checkpoint.getLevel() instanceof ServerLevel level)) {
            return List.of();
        }
        List<TaskView> result = new ArrayList<>();
        for (WarehouseTask task : WarehouseTaskSavedData.get(level).tasksAt(checkpoint.getBlockPos())) {
            result.add(new TaskView(task.id(), task.type().id(), task.threshold(),
                task.state().name(), task.stagingAddress()));
        }
        return List.copyOf(result);
    }

    @Override
    protected InboundCheckpointBlockEntity createOnClient(RegistryFriendlyByteBuf data) {
        BlockPos pos = data.readBlockPos();
        checkpointPos = pos;
        stagingAddress = data.readUtf();
        int count = data.readVarInt();
        List<TaskView> views = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            views.add(new TaskView(data.readUUID(), data.readUtf(), data.readVarInt(),
                data.readUtf(), data.readUtf()));
        }
        tasks = List.copyOf(views);
        InboundCheckpointBlockEntity checkpoint =
            Minecraft.getInstance().level.getBlockEntity(pos) instanceof InboundCheckpointBlockEntity found
                ? found : null;
        CreateVariedVaults.LOGGER.info("[tasks] client open checkpoint={} staging='{}' tasks={}",
            pos, stagingAddress, tasks.size());
        // If the menu packet beat the block-entity update, fall back to the client BE's copy.
        if (stagingAddress.isBlank() && checkpoint != null) {
            stagingAddress = checkpoint.stagingAddress();
            CreateVariedVaults.LOGGER.info("[tasks] client fallback staging='{}'", stagingAddress);
        }
        if (stagingAddress.isBlank()) {
            for (int i = tasks.size() - 1; i >= 0; i--) {
                if (!tasks.get(i).stagingAddress().isBlank()) {
                    stagingAddress = tasks.get(i).stagingAddress();
                    CreateVariedVaults.LOGGER.info("[tasks] client task fallback staging='{}'", stagingAddress);
                    break;
                }
            }
        }
        return checkpoint;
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
