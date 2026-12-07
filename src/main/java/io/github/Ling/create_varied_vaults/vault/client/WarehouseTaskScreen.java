package io.github.Ling.create_varied_vaults.vault.client;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;
import com.simibubi.create.foundation.gui.widget.IconButton;

import io.github.Ling.create_varied_vaults.CreateVariedVaults;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseTaskMenu;
import io.github.Ling.create_varied_vaults.vault.network.InboundConfigNetwork;
import io.github.Ling.create_varied_vaults.vault.warehouse.WarehouseTaskType;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 仓储管理员的整理任务界面。
 *
 * <p>它只负责任务相关设置（暂存地址、任务类型/阈值、任务列表），
 * 与检查站方块的排序阈值界面分离。
 */
public class WarehouseTaskScreen extends AbstractSimiContainerScreen<WarehouseTaskMenu> {

    private static final int VISIBLE_TASKS = 3;

    private final List<WarehouseTaskMenu.TaskView> tasks;
    private WarehouseTaskType selectedType = WarehouseTaskType.CONSOLIDATE;
    private EditBox stagingBox;
    private EditBox thresholdBox;
    private Button typeButton;
    private String lastSentStaging;
    private int stagingIdleTicks;

    public WarehouseTaskScreen(WarehouseTaskMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        tasks = new ArrayList<>(menu.tasks);
        lastSentStaging = menu.stagingAddress;
    }

    @Override
    protected void init() {
        setWindowSize(232, 240);
        super.init();
        clearWidgets();

        stagingBox = new EditBox(font, leftPos + 92, topPos + 30, 128, 16,
            Component.translatable("create_varied_vaults.gui.staging_address"));
        stagingBox.setMaxLength(64);
        stagingBox.setValue(menu.stagingAddress);
        // Keep the text readable against the dark EditBox background.
        stagingBox.setTextColor(0xEEEEEE);
        stagingBox.setTooltip(Tooltip.create(
            Component.translatable("create_varied_vaults.gui.staging_hint")));
        addRenderableWidget(stagingBox);
        CreateVariedVaults.LOGGER.info("[tasks] screen init staging='{}' box='{}'",
            menu.stagingAddress, stagingBox.getValue());

        typeButton = Button.builder(typeLabel(), button -> {
            WarehouseTaskType[] types = WarehouseTaskType.values();
            selectedType = types[(selectedType.ordinal() + 1) % types.length];
            button.setMessage(typeLabel());
            updateThresholdState();
        }).bounds(leftPos + 92, topPos + 54, 128, 20).build();
        addRenderableWidget(typeButton);

        thresholdBox = new EditBox(font, leftPos + 92, topPos + 78, 60, 16,
            Component.translatable("create_varied_vaults.task.threshold"));
        thresholdBox.setMaxLength(9);
        thresholdBox.setFilter(value -> value.matches("\\d*"));
        thresholdBox.setValue("64");
        thresholdBox.setTextColor(0xEEEEEE);
        addRenderableWidget(thresholdBox);
        updateThresholdState();

        Button create = Button.builder(Component.translatable("create_varied_vaults.task.create"),
                button -> createTask())
            .bounds(leftPos + 92, topPos + 102, 128, 20)
            .build();
        addRenderableWidget(create);

        for (int i = 0; i < Math.min(VISIBLE_TASKS, tasks.size()); i++) {
            WarehouseTaskMenu.TaskView task = tasks.get(i);
            Button delete = Button.builder(Component.literal("×"), button -> deleteTask(task))
                .bounds(leftPos + 199, topPos + 146 + i * 20, 18, 16)
                .build();
            addRenderableWidget(delete);
        }

        IconButton close = new IconButton(leftPos + imageWidth - 25, topPos + imageHeight - 25,
            AllIcons.I_CONFIRM);
        close.withCallback(() -> minecraft.player.closeContainer());
        addRenderableWidget(close);
    }

    private Component typeLabel() {
        return Component.translatable(selectedType.translationKey());
    }

    private void updateThresholdState() {
        if (thresholdBox != null) {
            thresholdBox.setEditable(selectedType.usesThreshold());
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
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

    private void sendStaging(String staging) {
        if (menu.checkpointPos == null || staging.equals(lastSentStaging)) {
            return;
        }
        lastSentStaging = staging;
        menu.stagingAddress = staging;
        PacketDistributor.sendToServer(new InboundConfigNetwork.WarehouseTaskConfigPayload(
            menu.checkpointPos, staging));
    }

    private void createTask() {
        if (menu.checkpointPos == null) {
            return;
        }
        int threshold = 0;
        try {
            threshold = Integer.parseInt(thresholdBox.getValue().trim());
        } catch (NumberFormatException ignored) {
        }
        if (selectedType.usesThreshold()) {
            threshold = Math.max(1, threshold);
        } else {
            threshold = 0;
        }
        PacketDistributor.sendToServer(new InboundConfigNetwork.CreateWarehouseTaskPayload(
            menu.checkpointPos, selectedType.id(), threshold,
            stagingBox.getValue().trim()));
        lastSentStaging = stagingBox.getValue().trim();
        menu.stagingAddress = lastSentStaging;
        minecraft.player.closeContainer();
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

        Component title = Component.translatable("create_varied_vaults.gui.tasks_title");
        graphics.drawString(font, title, leftPos + 96 - font.width(title) / 2,
            topPos + 10, 0x3D3C48, false);

        drawLabel(graphics, "create_varied_vaults.gui.staging_address", 34);
        String saved = menu.stagingAddress.isBlank()
            ? Component.translatable("create_varied_vaults.gui.staging_unset").getString()
            : menu.stagingAddress;
        graphics.drawString(font, Component.translatable("create_varied_vaults.gui.staging_saved", saved),
            leftPos + 92, topPos + 48, 0x6B5B4D, false);
        drawLabel(graphics, "create_varied_vaults.task.type", 58);
        drawLabel(graphics, "create_varied_vaults.task.threshold", 82);

        Component listTitle = Component.translatable("create_varied_vaults.task.list");
        graphics.drawString(font, listTitle, leftPos + 12, topPos + 128, 0x3D3C48, false);
        graphics.drawString(font, Component.literal(tasks.size() + "/"
                + io.github.Ling.create_varied_vaults.vault.warehouse.WarehouseTaskSavedData
                    .MAX_TASKS_PER_CHECKPOINT),
            leftPos + 92, topPos + 128, 0x6B5B4D, false);

        if (tasks.isEmpty()) {
            graphics.drawString(font, Component.translatable("create_varied_vaults.task.none"),
                leftPos + 12, topPos + 150, 0x6B5B4D, false);
            return;
        }
        for (int i = 0; i < Math.min(VISIBLE_TASKS, tasks.size()); i++) {
            renderTask(graphics, tasks.get(i), i);
        }
        if (tasks.size() > VISIBLE_TASKS) {
            graphics.drawString(font, Component.translatable("create_varied_vaults.task.more",
                    tasks.size() - VISIBLE_TASKS),
                leftPos + 12, topPos + 208, 0x6B5B4D, false);
        }
    }

    private void renderTask(GuiGraphics graphics, WarehouseTaskMenu.TaskView task, int index) {
        int y = topPos + 144 + index * 20;
        graphics.fill(leftPos + 10, y, leftPos + 199, y + 18, 0x20FFFFFF);
        WarehouseTaskType type = WarehouseTaskType.byId(task.typeId())
            .orElse(WarehouseTaskType.CONSOLIDATE);
        graphics.drawString(font, Component.translatable(type.translationKey()),
            leftPos + 12, y + 4, 0x3D3C48, false);
        if (type.usesThreshold()) {
            graphics.drawString(font, Component.literal("≥" + task.threshold()),
                leftPos + 106, y + 4, 0x6B5B4D, false);
        }
        graphics.drawString(font, Component.translatable(
                "create_varied_vaults.task.state." + task.state().toLowerCase(java.util.Locale.ROOT)),
            leftPos + 150, y + 4, 0x2E7D32, false);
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
