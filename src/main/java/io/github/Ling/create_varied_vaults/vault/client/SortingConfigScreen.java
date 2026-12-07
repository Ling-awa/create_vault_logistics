package io.github.Ling.create_varied_vaults.vault.client;

import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;
import com.simibubi.create.foundation.gui.widget.IconButton;
import com.simibubi.create.foundation.gui.widget.Label;
import com.simibubi.create.foundation.gui.widget.ScrollInput;

import io.github.Ling.create_varied_vaults.vault.inbound.SortingConfigMenu;
import io.github.Ling.create_varied_vaults.vault.network.InboundConfigNetwork;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/** 整理阈值：到货时间（秒）、包裹数、物品组数，各有下限/上限。 */
public class SortingConfigScreen extends AbstractSimiContainerScreen<SortingConfigMenu> {

    private int arrivalLower;
    private int arrivalUpper;
    private int packagesLower;
    private int packagesUpper;
    private int groupsLower;
    private int groupsUpper;
    private IconButton confirmButton;
    private EditBox stagingBox;

    public SortingConfigScreen(SortingConfigMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        arrivalLower = Math.max(0, menu.arrivalLower / 20);
        arrivalUpper = Math.max(0, menu.arrivalUpper / 20);
        packagesLower = menu.packagesLower;
        packagesUpper = menu.packagesUpper;
        groupsLower = menu.groupsLower;
        groupsUpper = menu.groupsUpper;
    }

    @Override
    protected void init() {
        setWindowSize(232, 176);
        super.init();
        clearWidgets();

        int x = leftPos + 92;
        int y = topPos + 34;
        arrivalLower = addRow(x, y, "create_varied_vaults.gui.sort_arrival_lower",
            arrivalLower, 0, 3600, value -> arrivalLower = value);
        arrivalUpper = addRow(x + 62, y, "create_varied_vaults.gui.sort_arrival_upper",
            arrivalUpper, 0, 3600, value -> arrivalUpper = value);
        packagesLower = addRow(x, y + 34, "create_varied_vaults.gui.sort_packages_lower",
            packagesLower, 0, 4096, value -> packagesLower = value);
        packagesUpper = addRow(x + 62, y + 34, "create_varied_vaults.gui.sort_packages_upper",
            packagesUpper, 0, 4096, value -> packagesUpper = value);
        groupsLower = addRow(x, y + 68, "create_varied_vaults.gui.sort_groups_lower",
            groupsLower, 0, 4096, value -> groupsLower = value);
        groupsUpper = addRow(x + 62, y + 68, "create_varied_vaults.gui.sort_groups_upper",
            groupsUpper, 0, 4096, value -> groupsUpper = value);

        stagingBox = new EditBox(font, leftPos + 92, topPos + 122, 128, 14,
            Component.translatable("create_varied_vaults.gui.staging_address"));
        stagingBox.setMaxLength(64);
        stagingBox.setValue(menu.stagingAddress);
        stagingBox.setTooltip(Tooltip.create(
            Component.translatable("create_varied_vaults.gui.staging_hint")));
        addRenderableWidget(stagingBox);

        confirmButton = new IconButton(leftPos + imageWidth - 29, topPos + imageHeight - 27, AllIcons.I_CONFIRM);
        confirmButton.withCallback(() -> minecraft.player.closeContainer());
        addRenderableWidget(confirmButton);
    }

    private int addRow(int x, int y, String key, int initial, int min, int max,
                       java.util.function.Consumer<Integer> setter) {
        Label label = new Label(x + 44, y + 4, Component.empty()).withShadow();
        ScrollInput input = new ScrollInput(x, y, 42, 18)
            .withRange(min, max)
            .titled(Component.translatable(key).plainCopy())
            .writingTo(label)
            .calling(setter);
        input.setState(initial);
        input.onChanged();
        addRenderableWidget(input);
        addRenderableWidget(label);
        return input.getState();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xE6E0D4C8);
        graphics.fill(leftPos + 4, topPos + 4, leftPos + imageWidth - 4, topPos + 28, 0xE6C9A98F);
        Component title = Component.translatable("create_varied_vaults.gui.sorting_title");
        graphics.drawString(font, title, leftPos + imageWidth / 2 - font.width(title) / 2, topPos + 10, 0x3D3C48, false);

        drawLabel(graphics, "create_varied_vaults.gui.sort_arrival", topPos + 40);
        drawLabel(graphics, "create_varied_vaults.gui.sort_packages", topPos + 74);
        drawLabel(graphics, "create_varied_vaults.gui.sort_groups", topPos + 108);
        graphics.drawString(font, Component.translatable("create_varied_vaults.gui.staging_address"),
            leftPos + 12, topPos + 126, 0x3D3C48, false);
        graphics.drawString(font, Component.translatable("create_varied_vaults.gui.sort_hint"),
            leftPos + 12, topPos + 150, 0x6B5B4D, false);
    }

    private void drawLabel(GuiGraphics graphics, String key, int y) {
        graphics.drawString(font, Component.translatable(key), leftPos + 12, y, 0x3D3C48, false);
    }

    @Override
    public void removed() {
        if (menu.contentHolder != null) {
            PacketDistributor.sendToServer(new InboundConfigNetwork.SortingConfigPayload(
                menu.contentHolder.getBlockPos(),
                arrivalLower * 20,
                arrivalUpper <= 0 ? 0 : Math.max(arrivalLower, arrivalUpper) * 20,
                packagesLower,
                packagesUpper <= 0 ? 0 : Math.max(packagesLower, packagesUpper),
                groupsLower,
                groupsUpper <= 0 ? 0 : Math.max(groupsLower, groupsUpper),
                stagingBox == null ? menu.stagingAddress : stagingBox.getValue().trim()));
        }
        super.removed();
    }
}
