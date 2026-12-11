package io.github.Ling.create_vault_logistics.vault.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.logistics.box.PackageStyles;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;
import com.simibubi.create.foundation.gui.widget.IconButton;

import io.github.Ling.create_vault_logistics.vault.VaultVariants;
import io.github.Ling.create_vault_logistics.vault.inbound.WarehouseTaskMenu;
import io.github.Ling.create_vault_logistics.vault.network.InboundConfigNetwork;
import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;
import io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseTask;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 仓储管理员的统一整理任务界面。
 *
 * <p>界面用 Create 库存管理员分类界面的拼块（标题条 / 分类条 / 底栏）。每行左侧是图标：
 * 白色邮箱 = 暂存地址，坚固板保险库 = 坚固阈值，黄铜保险库 = 黄铜阈值，包裹 = 最大在途。
 * 底栏左侧显示当前任务，右侧按钮在“创建（勾）”和“取消（叉）”之间切换；两个操作都不关闭界面。
 */
public class WarehouseTaskScreen extends AbstractSimiContainerScreen<WarehouseTaskMenu> {

    private static final int HEADER_HEIGHT = 18;
    private static final int ROW_HEIGHT = 20;
    private static final int ROWS = 4;
    private static final int FOOTER_HEIGHT = 33;

    private final ItemStack stagingIcon = AllBlocks.PACKAGE_POSTBOXES.get(DyeColor.WHITE).asStack();
    private final ItemStack sturdyIcon = new ItemStack(AllVaults.item(
        VaultVariants.byId("iron_sturdy_vault").orElse(VaultVariants.IRON_ANDESITE)));
    private final ItemStack brassIcon = new ItemStack(AllVaults.item(
        VaultVariants.byId("iron_brass_vault").orElse(VaultVariants.IRON_ANDESITE)));
    private final ItemStack packageIcon = PackageStyles.getDefaultBox();

    private final List<WarehouseTaskMenu.TaskView> tasks;
    private EditBox stagingBox;
    private EditBox sturdyBox;
    private EditBox brassBox;
    private EditBox inFlightBox;
    private IconButton confirmButton;
    private IconButton cancelButton;
    private String lastSentStaging;
    private int stagingIdleTicks;
    private int refreshTicks;

    public WarehouseTaskScreen(WarehouseTaskMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        tasks = new ArrayList<>(menu.tasks);
        lastSentStaging = menu.stagingAddress;
    }

    @Override
    protected void init() {
        setWindowSize(192, HEADER_HEIGHT + ROW_HEIGHT * ROWS + FOOTER_HEIGHT);
        super.init();
        clearWidgets();

        WarehouseTaskMenu.TaskView current = activeTask();
        int sturdy = current != null ? current.sturdyThreshold() : menu.sturdyThreshold;
        int brass = current != null ? current.brassThreshold() : menu.brassThreshold;
        int inFlight = current != null ? current.maxInFlight() : menu.maxInFlight;

        int rowY = topPos + HEADER_HEIGHT;
        stagingBox = new EditBox(font, leftPos + 86, rowY + 3, 100, 14,
            Component.translatable("create_vault_logistics.gui.staging_address"));
        stagingBox.setMaxLength(64);
        stagingBox.setValue(menu.stagingAddress);
        stagingBox.setTextColor(0xFFFFFF);
        stagingBox.setTooltip(Tooltip.create(
            Component.translatable("create_vault_logistics.gui.staging_hint")));
        addRenderableWidget(stagingBox);

        sturdyBox = addNumberBox(leftPos + 142, rowY + ROW_HEIGHT + 3, sturdy,
            "create_vault_logistics.task.sturdy_threshold");
        brassBox = addNumberBox(leftPos + 142, rowY + ROW_HEIGHT * 2 + 3, brass,
            "create_vault_logistics.task.brass_threshold");
        inFlightBox = addNumberBox(leftPos + 142, rowY + ROW_HEIGHT * 3 + 3, inFlight,
            "create_vault_logistics.task.max_in_flight");

        int buttonY = topPos + HEADER_HEIGHT + ROW_HEIGHT * ROWS + 8;
        confirmButton = new IconButton(leftPos + 167, buttonY, AllIcons.I_CONFIRM);
        confirmButton.withCallback(this::createTask);
        addRenderableWidget(confirmButton);
        cancelButton = new IconButton(leftPos + 167, buttonY, AllIcons.I_MTD_CLOSE);
        cancelButton.withCallback(this::cancelTask);
        addRenderableWidget(cancelButton);
        updateButtonState();
    }

    private EditBox addNumberBox(int x, int y, int value, String hintKey) {
        EditBox box = new EditBox(font, x, y, 44, 14, Component.translatable(hintKey));
        box.setMaxLength(9);
        box.setFilter(text -> text.matches("\\d*"));
        box.setValue(String.valueOf(Math.max(0, value)));
        box.setTextColor(0xFFFFFF);
        box.setTooltip(Tooltip.create(Component.translatable(hintKey)));
        addRenderableWidget(box);
        return box;
    }

    private WarehouseTaskMenu.TaskView activeTask() {
        for (WarehouseTaskMenu.TaskView task : tasks) {
            if (isActive(task.state())) {
                return task;
            }
        }
        return null;
    }

    private void updateButtonState() {
        boolean active = activeTask() != null;
        if (confirmButton != null) {
            confirmButton.visible = !active;
            confirmButton.active = !active;
        }
        if (cancelButton != null) {
            cancelButton.visible = active;
            cancelButton.active = active;
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        AllGuiTextures.STOCK_KEEPER_CATEGORY_HEADER.render(graphics, leftPos, topPos);
        Component title = Component.translatable("create_vault_logistics.gui.tasks_title");
        graphics.drawString(font, title, leftPos + 96 - font.width(title) / 2, topPos + 5, 0x3D3C48, false);

        int rowY = topPos + HEADER_HEIGHT;
        renderRow(graphics, rowY, stagingIcon, "create_vault_logistics.gui.staging_address");
        renderRow(graphics, rowY + ROW_HEIGHT, sturdyIcon,
            "create_vault_logistics.task.sturdy_threshold");
        renderRow(graphics, rowY + ROW_HEIGHT * 2, brassIcon,
            "create_vault_logistics.task.brass_threshold");
        renderRow(graphics, rowY + ROW_HEIGHT * 3, packageIcon,
            "create_vault_logistics.task.max_in_flight");

        int footerY = topPos + HEADER_HEIGHT + ROW_HEIGHT * ROWS;
        AllGuiTextures.STOCK_KEEPER_CATEGORY_FOOTER.render(graphics, leftPos, footerY);
        graphics.drawString(font, taskSummary(), leftPos + 8, footerY + 12, 0x3D3C48, false);
    }

    private void renderRow(GuiGraphics graphics, int y, ItemStack icon, String labelKey) {
        AllGuiTextures.STOCK_KEEPER_CATEGORY.render(graphics, leftPos, y);
        graphics.renderItem(icon, leftPos + 4, y + 2);
        graphics.drawString(font, Component.translatable(labelKey), leftPos + 24, y + 6, 0x3D3C48, false);
    }

    private Component taskSummary() {
        WarehouseTaskMenu.TaskView task = activeTask();
        if (task == null) {
            return Component.translatable("create_vault_logistics.task.none");
        }
        Component state = Component.translatable(
            "create_vault_logistics.task.state." + task.state().toLowerCase(Locale.ROOT));
        return state.copy().append(Component.literal("  坚固<" + task.sturdyThreshold()
            + "  黄铜>" + task.brassThreshold() + "  在途" + task.maxInFlight()));
    }

    private void createTask() {
        if (menu.checkpointPos == null) {
            return;
        }
        int sturdy = parse(sturdyBox);
        int brass = parse(brassBox);
        int inFlight = Math.max(1, Math.min(WarehouseTask.MAX_IN_FLIGHT_LIMIT, parse(inFlightBox)));
        String staging = stagingBox.getValue().trim();
        sendTaskSettings(sturdy, brass, inFlight);
        PacketDistributor.sendToServer(new InboundConfigNetwork.CreateWarehouseTaskPayload(
            menu.checkpointPos, sturdy, brass, inFlight, staging));
        lastSentStaging = staging;
        menu.stagingAddress = staging;
        requestTaskList();
    }

    private void cancelTask() {
        WarehouseTaskMenu.TaskView task = activeTask();
        if (menu.checkpointPos == null || task == null) {
            return;
        }
        PacketDistributor.sendToServer(new InboundConfigNetwork.DeleteWarehouseTaskPayload(
            menu.checkpointPos, task.id()));
        requestTaskList();
    }

    private void requestTaskList() {
        if (menu.checkpointPos != null) {
            PacketDistributor.sendToServer(
                new InboundConfigNetwork.WarehouseTaskListRequestPayload(menu.checkpointPos));
        }
    }

    private static int parse(EditBox box) {
        if (box == null) {
            return 0;
        }
        String text = box.getValue().trim();
        if (text.isEmpty()) {
            return 0;
        }
        try {
            return Math.max(0, Integer.parseInt(text));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (menu.checkpointPos != null && ++refreshTicks >= 20) {
            refreshTicks = 0;
            requestTaskList();
        }
        if (stagingBox == null || menu.checkpointPos == null) {
            return;
        }
        String current = stagingBox.getValue().trim();
        if (current.equals(lastSentStaging)) {
            stagingIdleTicks = 0;
            return;
        }
        if (++stagingIdleTicks < 10) {
            return;
        }
        sendStaging(current);
        stagingIdleTicks = 0;
    }

    /** Replace the task snapshot with the server's current state (called every second). */
    public void acceptTaskSnapshot(BlockPos pos, CompoundTag tag) {
        if (menu.checkpointPos == null || !menu.checkpointPos.equals(pos)) {
            return;
        }
        List<WarehouseTaskMenu.TaskView> updated = new ArrayList<>();
        ListTag list = tag.getList("Tasks", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            updated.add(new WarehouseTaskMenu.TaskView(
                entry.getUUID("Id"),
                entry.getInt("Sturdy"),
                entry.getInt("Brass"),
                entry.getInt("Max"),
                entry.getString("State"),
                entry.getString("Staging")));
        }
        tasks.clear();
        tasks.addAll(updated);
        menu.tasks = List.copyOf(updated);
        updateButtonState();
    }

    private static boolean isActive(String state) {
        return !"COMPLETED".equals(state) && !"CANCELLED".equals(state)
            && !"FAILED".equals(state);
    }

    private void sendStaging(String staging) {
        if (menu.checkpointPos == null || staging.equals(lastSentStaging)) {
            return;
        }
        lastSentStaging = staging;
        menu.stagingAddress = staging;
        PacketDistributor.sendToServer(new InboundConfigNetwork.WarehouseTaskConfigPayload(
            menu.checkpointPos, staging));
    }

    private void sendTaskSettings(int sturdy, int brass, int inFlight) {
        if (menu.checkpointPos == null) {
            return;
        }
        PacketDistributor.sendToServer(new InboundConfigNetwork.WarehouseTaskSettingsPayload(
            menu.checkpointPos, sturdy, brass, inFlight));
    }

    @Override
    public void onClose() {
        if (menu.checkpointPos != null) {
            sendTaskSettings(parse(sturdyBox), parse(brassBox),
                Math.max(1, Math.min(WarehouseTask.MAX_IN_FLIGHT_LIMIT, parse(inFlightBox))));
        }
        super.onClose();
    }

    @Override
    public void removed() {
        if (stagingBox != null) {
            sendStaging(stagingBox.getValue().trim());
        }
        super.removed();
    }
}
