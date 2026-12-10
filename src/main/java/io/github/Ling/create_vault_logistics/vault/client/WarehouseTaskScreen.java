package io.github.Ling.create_vault_logistics.vault.client;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;
import com.simibubi.create.foundation.gui.widget.IconButton;

import io.github.Ling.create_vault_logistics.vault.inbound.WarehouseTaskMenu;
import io.github.Ling.create_vault_logistics.vault.network.InboundConfigNetwork;
import io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseMergeMode;
import io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseTask;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 仓储管理员的统一整理任务界面。
 *
 * <p>物品整理固定按“过滤域 + 坚固板/黄铜阈值”执行；界面上的合并模式只控制铜流体和
 * 气体的归并强度。其余参数是两个物品阈值、最大在途包裹数和 staging 地址，不再有
 * “任务类型”下拉。
 */
public class WarehouseTaskScreen extends AbstractSimiContainerScreen<WarehouseTaskMenu> {

    private static final int VISIBLE_TASKS = 1;

    private final List<WarehouseTaskMenu.TaskView> tasks;
    private WarehouseMergeMode selectedMode = WarehouseMergeMode.WEAK;
    private EditBox stagingBox;
    private EditBox sturdyBox;
    private EditBox brassBox;
    private EditBox inFlightBox;
    private Button modeButton;
    private Button createButton;
    private String lastSentStaging;
    private int stagingIdleTicks;
    private int refreshTicks;

    public WarehouseTaskScreen(WarehouseTaskMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        tasks = new ArrayList<>(menu.tasks);
        selectedMode = WarehouseMergeMode.byId(menu.mergeModeId)
            .orElse(WarehouseMergeMode.WEAK);
        if (!tasks.isEmpty() && isActive(tasks.get(0).state())) {
            selectedMode = WarehouseMergeMode.byId(tasks.get(0).modeId())
                .orElse(selectedMode);
        }
        lastSentStaging = menu.stagingAddress;
    }

    @Override
    protected void init() {
        setWindowSize(232, 284);
        super.init();
        clearWidgets();

        stagingBox = new EditBox(font, leftPos + 92, topPos + 30, 128, 16,
            Component.translatable("create_vault_logistics.gui.staging_address"));
        stagingBox.setMaxLength(64);
        stagingBox.setValue(menu.stagingAddress);
        stagingBox.setTextColor(0xEEEEEE);
        stagingBox.setTooltip(Tooltip.create(
            Component.translatable("create_vault_logistics.gui.staging_hint")));
        addRenderableWidget(stagingBox);

        modeButton = Button.builder(modeLabel(), button -> {
            selectedMode = selectedMode == WarehouseMergeMode.WEAK
                ? WarehouseMergeMode.STRONG : WarehouseMergeMode.WEAK;
            button.setMessage(modeLabel());
        }).bounds(leftPos + 92, topPos + 54, 128, 20).build();
        addRenderableWidget(modeButton);

        WarehouseTaskMenu.TaskView current = tasks.isEmpty() ? null : tasks.get(0);
        boolean useTask = current != null && isActive(current.state());
        int sturdy = useTask ? current.sturdyThreshold() : menu.sturdyThreshold;
        int brass = useTask ? current.brassThreshold() : menu.brassThreshold;
        int inFlight = useTask ? current.maxInFlight() : menu.maxInFlight;

        sturdyBox = numberBox(92, 78, String.valueOf(sturdy),
            "create_vault_logistics.task.sturdy_threshold");
        addRenderableWidget(sturdyBox);

        brassBox = numberBox(92, 102, String.valueOf(brass),
            "create_vault_logistics.task.brass_threshold");
        addRenderableWidget(brassBox);

        inFlightBox = numberBox(92, 126, String.valueOf(inFlight),
            "create_vault_logistics.task.max_in_flight");
        addRenderableWidget(inFlightBox);

        createButton = Button.builder(Component.translatable("create_vault_logistics.task.create"),
                button -> createTask())
            .bounds(leftPos + 92, topPos + 150, 128, 20)
            .build();
        createButton.active = !hasActiveTask();
        addRenderableWidget(createButton);

        for (int i = 0; i < Math.min(VISIBLE_TASKS, tasks.size()); i++) {
            WarehouseTaskMenu.TaskView task = tasks.get(i);
            Button delete = Button.builder(Component.literal("×"), button -> deleteTask(task))
                .bounds(leftPos + 199, topPos + 190 + i * 20, 18, 16)
                .build();
            addRenderableWidget(delete);
        }

        IconButton close = new IconButton(leftPos + imageWidth - 25, topPos + imageHeight - 25,
            AllIcons.I_CONFIRM);
        close.withCallback(() -> minecraft.player.closeContainer());
        addRenderableWidget(close);
    }

    private EditBox numberBox(int x, int y, String value, String hintKey) {
        EditBox box = new EditBox(font, leftPos + x, topPos + y, 60, 16, Component.translatable(hintKey));
        box.setMaxLength(9);
        box.setFilter(text -> text.matches("\\d*"));
        box.setValue(value);
        box.setTextColor(0xEEEEEE);
        box.setTooltip(Tooltip.create(Component.translatable(hintKey)));
        return box;
    }

    private Component modeLabel() {
        return Component.translatable(selectedMode.translationKey());
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (menu.checkpointPos != null && ++refreshTicks >= 20) {
            refreshTicks = 0;
            // The screen is a snapshot from menu open; ask for the current state so a
            // task that moved from PLANNED to RUNNING/COMPLETED is visible immediately.
            PacketDistributor.sendToServer(
                new InboundConfigNetwork.WarehouseTaskListRequestPayload(menu.checkpointPos));
        }
        if (stagingBox == null || menu.checkpointPos == null) {
            return;
        }
        String current = stagingBox.getValue().trim();
        if (current.equals(lastSentStaging)) {
            stagingIdleTicks = 0;
            return;
        }
        // Save after a short idle period so the field survives reopening even if the
        // player does not use the confirm button.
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
                entry.getString("Mode"),
                entry.getInt("Sturdy"),
                entry.getInt("Brass"),
                entry.getInt("Max"),
                entry.getString("State"),
                entry.getString("Staging")));
        }
        if (updated.equals(tasks)) {
            return;
        }
        tasks.clear();
        tasks.addAll(updated);
        menu.tasks = List.copyOf(updated);
        if (createButton != null) {
            createButton.active = !hasActiveTask();
        }
    }

    private boolean hasActiveTask() {
        for (WarehouseTaskMenu.TaskView task : tasks) {
            if (isActive(task.state())) {
                return true;
            }
        }
        return false;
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

    @Override
    public void onClose() {
        sendTaskSettings();
        super.onClose();
    }

    private void sendTaskSettings() {
        if (menu.checkpointPos == null) {
            return;
        }
        int sturdy = parse(sturdyBox, WarehouseTask.DEFAULT_STURDY_THRESHOLD);
        int brass = parse(brassBox, WarehouseTask.DEFAULT_BRASS_THRESHOLD);
        int inFlight = Math.max(1, Math.min(WarehouseTask.MAX_IN_FLIGHT_LIMIT,
            parse(inFlightBox, WarehouseTask.DEFAULT_MAX_IN_FLIGHT)));
        PacketDistributor.sendToServer(new InboundConfigNetwork.WarehouseTaskSettingsPayload(
            menu.checkpointPos, selectedMode.id(), sturdy, brass, inFlight));
    }

    private void createTask() {
        if (menu.checkpointPos == null) {
            return;
        }
        int sturdy = parse(sturdyBox, WarehouseTask.DEFAULT_STURDY_THRESHOLD);
        int brass = parse(brassBox, WarehouseTask.DEFAULT_BRASS_THRESHOLD);
        int maxInFlight = Math.max(1, Math.min(WarehouseTask.MAX_IN_FLIGHT_LIMIT,
            parse(inFlightBox, WarehouseTask.DEFAULT_MAX_IN_FLIGHT)));
        PacketDistributor.sendToServer(new InboundConfigNetwork.CreateWarehouseTaskPayload(
            menu.checkpointPos, selectedMode.id(), sturdy, brass, maxInFlight,
            stagingBox.getValue().trim()));
        lastSentStaging = stagingBox.getValue().trim();
        menu.stagingAddress = lastSentStaging;
        minecraft.player.closeContainer();
    }

    private static int parse(EditBox box, int fallback) {
        if (box == null || box.getValue().isBlank()) {
            return fallback;
        }
        try {
            return Math.max(0, Integer.parseInt(box.getValue().trim()));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private void deleteTask(WarehouseTaskMenu.TaskView task) {
        if (menu.checkpointPos == null) {
            return;
        }
        PacketDistributor.sendToServer(new InboundConfigNetwork.DeleteWarehouseTaskPayload(
            menu.checkpointPos, task.id()));
        minecraft.player.closeContainer();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xE6E0D4C8);
        graphics.fill(leftPos + 4, topPos + 4, leftPos + imageWidth - 4, topPos + 28, 0xE6C9A98F);

        Component title = Component.translatable("create_vault_logistics.gui.tasks_title");
        graphics.drawString(font, title, leftPos + 96 - font.width(title) / 2,
            topPos + 10, 0x3D3C48, false);

        drawLabel(graphics, "create_vault_logistics.gui.staging_address", 34);
        String saved = menu.stagingAddress.isBlank()
            ? Component.translatable("create_vault_logistics.gui.staging_unset").getString()
            : menu.stagingAddress;
        graphics.drawString(font, Component.translatable("create_vault_logistics.gui.staging_saved", saved),
            leftPos + 92, topPos + 48, 0x6B5B4D, false);

        drawLabel(graphics, "create_vault_logistics.task.mode", 58);
        drawLabel(graphics, "create_vault_logistics.task.sturdy_threshold", 82);
        drawLabel(graphics, "create_vault_logistics.task.brass_threshold", 106);
        drawLabel(graphics, "create_vault_logistics.task.max_in_flight", 130);

        Component listTitle = Component.translatable("create_vault_logistics.task.list");
        graphics.drawString(font, listTitle, leftPos + 12, topPos + 176, 0x3D3C48, false);
        graphics.drawString(font, Component.literal(tasks.size() + "/"
                + io.github.Ling.create_vault_logistics.vault.warehouse.WarehouseTaskSavedData
                    .MAX_TASKS_PER_CHECKPOINT),
            leftPos + 92, topPos + 176, 0x6B5B4D, false);

        if (tasks.isEmpty()) {
            graphics.drawString(font, Component.translatable("create_vault_logistics.task.none"),
                leftPos + 12, topPos + 198, 0x6B5B4D, false);
            return;
        }
        for (int i = 0; i < Math.min(VISIBLE_TASKS, tasks.size()); i++) {
            renderTask(graphics, tasks.get(i), i);
        }
        if (tasks.size() > VISIBLE_TASKS) {
            graphics.drawString(font, Component.translatable("create_vault_logistics.task.more",
                    tasks.size() - VISIBLE_TASKS),
                leftPos + 12, topPos + 232, 0x6B5B4D, false);
        }
    }

    private void renderTask(GuiGraphics graphics, WarehouseTaskMenu.TaskView task, int index) {
        int y = topPos + 190 + index * 36;
        graphics.fill(leftPos + 10, y, leftPos + 199, y + 30, 0x20FFFFFF);
        WarehouseMergeMode mode = WarehouseMergeMode.byId(task.modeId())
            .orElse(WarehouseMergeMode.WEAK);
        graphics.drawString(font, Component.translatable(mode.translationKey()),
            leftPos + 12, y + 4, 0x3D3C48, false);
        graphics.drawString(font, Component.literal("坚固<" + task.sturdyThreshold()
                + "  黄铜>" + task.brassThreshold() + "  在途" + task.maxInFlight()),
            leftPos + 12, y + 16, 0x6B5B4D, false);
        graphics.drawString(font, Component.translatable(
                "create_vault_logistics.task.state." + task.state().toLowerCase(java.util.Locale.ROOT)),
            leftPos + 155, y + 4, 0x2E7D32, false);
    }

    private void drawLabel(GuiGraphics graphics, String key, int y) {
        graphics.drawString(font, Component.translatable(key), leftPos + 12, topPos + y,
            0x3D3C48, false);
    }

    @Override
    public void removed() {
        if (stagingBox != null) {
            sendStaging(stagingBox.getValue().trim());
        }
        super.removed();
    }
}
