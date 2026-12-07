package io.github.Ling.create_varied_vaults.vault.client;

import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;
import com.simibubi.create.foundation.gui.widget.IconButton;

import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseTaskMenu;
import io.github.Ling.create_varied_vaults.vault.network.InboundConfigNetwork;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 仓储管理员的整理任务界面。
 *
 * <p>它只负责任务相关设置（当前是暂存仓库地址），与检查站方块的排序阈值界面分离。
 * 任务类型/执行队列在后续阶段接入。
 */
public class WarehouseTaskScreen extends AbstractSimiContainerScreen<WarehouseTaskMenu> {

    private EditBox stagingBox;
    private IconButton confirmButton;

    public WarehouseTaskScreen(WarehouseTaskMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
    }

    @Override
    protected void init() {
        setWindowSize(192, 18 + 20 * 4 + 33);
        super.init();
        clearWidgets();

        stagingBox = new EditBox(font, leftPos + 16, topPos + 58, 160, 16,
            Component.translatable("create_varied_vaults.gui.staging_address"));
        stagingBox.setMaxLength(64);
        stagingBox.setValue(menu.stagingAddress);
        stagingBox.setTooltip(Tooltip.create(
            Component.translatable("create_varied_vaults.gui.staging_hint")));
        addRenderableWidget(stagingBox);

        confirmButton = new IconButton(leftPos + imageWidth - 25, topPos + imageHeight - 25,
            AllIcons.I_CONFIRM);
        confirmButton.withCallback(() -> minecraft.player.closeContainer());
        addRenderableWidget(confirmButton);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xE6E0D4C8);
        graphics.fill(leftPos + 4, topPos + 4, leftPos + imageWidth - 4, topPos + 28, 0xE6C9A98F);

        Component title = Component.translatable("create_varied_vaults.gui.tasks_title");
        graphics.drawString(font, title, leftPos + 96 - font.width(title) / 2,
            topPos + 10, 0x3D3C48, false);
        graphics.drawString(font, Component.translatable("create_varied_vaults.gui.staging_address"),
            leftPos + 16, topPos + 40, 0x3D3C48, false);
        graphics.drawString(font, Component.translatable("create_varied_vaults.gui.tasks_hint"),
            leftPos + 16, topPos + 80, 0x6B5B4D, false);
        graphics.drawString(font, Component.translatable("create_varied_vaults.gui.tasks_hint_next"),
            leftPos + 16, topPos + 92, 0x6B5B4D, false);
    }

    @Override
    public void removed() {
        if (menu.contentHolder != null) {
            String staging = stagingBox == null ? menu.stagingAddress : stagingBox.getValue().trim();
            PacketDistributor.sendToServer(new InboundConfigNetwork.WarehouseTaskConfigPayload(
                menu.contentHolder.getBlockPos(), staging));
        }
        super.removed();
    }
}
