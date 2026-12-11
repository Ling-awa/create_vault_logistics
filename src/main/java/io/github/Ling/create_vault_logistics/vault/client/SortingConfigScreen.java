package io.github.Ling.create_vault_logistics.vault.client;

import com.simibubi.create.content.logistics.box.PackageStyles;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;
import com.simibubi.create.foundation.gui.widget.IconButton;

import io.github.Ling.create_vault_logistics.vault.inbound.SortingConfigMenu;
import io.github.Ling.create_vault_logistics.vault.network.InboundConfigNetwork;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 整理阈值：到货时间（秒）、包裹数、物品组数，各有下限/上限。
 *
 * <p>每行直接使用 Create 库存管理员分类界面的“物品槽 + 输入框”拼块
 * （{@link AllGuiTextures#STOCK_KEEPER_CATEGORY_EDIT}）：图标放在左边槽位里，
 * 右边灰底输入框放两个数字（≥ 至少，≤ 至大）。
 */
public class SortingConfigScreen extends AbstractSimiContainerScreen<SortingConfigMenu> {

    private static final int HEADER_HEIGHT = 18;
    private static final int ROW_HEIGHT = 38;
    private static final int ROWS = 3;
    private static final int FOOTER_HEIGHT = 33;

    private final ItemStack arrivalIcon = new ItemStack(Items.CLOCK);
    private final ItemStack packagesIcon = PackageStyles.getRandomBox();
    private final ItemStack itemsIcon = new ItemStack(Items.CHEST);

    private EditBox arrivalLowerBox;
    private EditBox arrivalUpperBox;
    private EditBox packagesLowerBox;
    private EditBox packagesUpperBox;
    private EditBox groupsLowerBox;
    private EditBox groupsUpperBox;
    private IconButton confirmButton;

    public SortingConfigScreen(SortingConfigMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
    }

    @Override
    protected void init() {
        setWindowSize(192, HEADER_HEIGHT + ROW_HEIGHT * ROWS + FOOTER_HEIGHT);
        super.init();
        clearWidgets();

        int rowY = topPos + HEADER_HEIGHT;
        arrivalLowerBox = addNumberBox(leftPos + 55, rowY + 15,
            Math.max(0, menu.arrivalLower / 20),
            "create_vault_logistics.gui.sort_arrival",
            "create_vault_logistics.gui.sort_arrival_lower");
        arrivalUpperBox = addNumberBox(leftPos + 115, rowY + 15,
            Math.max(0, menu.arrivalUpper / 20),
            "create_vault_logistics.gui.sort_arrival",
            "create_vault_logistics.gui.sort_arrival_upper");
        packagesLowerBox = addNumberBox(leftPos + 55, rowY + ROW_HEIGHT + 15,
            menu.packagesLower,
            "create_vault_logistics.gui.sort_packages",
            "create_vault_logistics.gui.sort_packages_lower");
        packagesUpperBox = addNumberBox(leftPos + 115, rowY + ROW_HEIGHT + 15,
            menu.packagesUpper,
            "create_vault_logistics.gui.sort_packages",
            "create_vault_logistics.gui.sort_packages_upper");
        groupsLowerBox = addNumberBox(leftPos + 55, rowY + ROW_HEIGHT * 2 + 15,
            menu.groupsLower,
            "create_vault_logistics.gui.sort_groups",
            "create_vault_logistics.gui.sort_groups_lower");
        groupsUpperBox = addNumberBox(leftPos + 115, rowY + ROW_HEIGHT * 2 + 15,
            menu.groupsUpper,
            "create_vault_logistics.gui.sort_groups",
            "create_vault_logistics.gui.sort_groups_upper");

        confirmButton = new IconButton(leftPos + 167,
            topPos + HEADER_HEIGHT + ROW_HEIGHT * ROWS + 8, AllIcons.I_CONFIRM);
        confirmButton.withCallback(() -> minecraft.player.closeContainer());
        addRenderableWidget(confirmButton);
    }

    private EditBox addNumberBox(int x, int y, int value, String titleKey, String boundKey) {
        Component tooltip = Component.translatable(titleKey)
            .append(Component.literal(" · "))
            .append(Component.translatable(boundKey));
        EditBox box = new EditBox(font, x, y, 48, 10, Component.empty());
        box.setBordered(false);
        box.setMaxLength(7);
        box.setFilter(text -> text.matches("\\d*"));
        box.setValue(String.valueOf(Math.max(0, value)));
        box.setTextColor(0xEEEEEE);
        box.setTooltip(Tooltip.create(tooltip));
        addRenderableWidget(box);
        return box;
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
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        AllGuiTextures.STOCK_KEEPER_CATEGORY_HEADER.render(graphics, leftPos, topPos);
        int rowY = topPos + HEADER_HEIGHT;
        renderRow(graphics, rowY, arrivalIcon);
        renderRow(graphics, rowY + ROW_HEIGHT, packagesIcon);
        renderRow(graphics, rowY + ROW_HEIGHT * 2, itemsIcon);
        AllGuiTextures.STOCK_KEEPER_CATEGORY_FOOTER.render(graphics, leftPos,
            topPos + HEADER_HEIGHT + ROW_HEIGHT * ROWS);

        Component title = Component.translatable("create_vault_logistics.gui.sorting_title");
        graphics.drawString(font, title, leftPos + 96 - font.width(title) / 2, topPos + 5, 0x3D3C48, false);
    }

    private void renderRow(GuiGraphics graphics, int y, ItemStack icon) {
        AllGuiTextures.STOCK_KEEPER_CATEGORY_EDIT.render(graphics, leftPos, y);
        graphics.renderItem(icon, leftPos + 16, y + 11);
        graphics.drawString(font, Component.literal("≥"), leftPos + 48, y + 16, 0x3D3C48, false);
        graphics.drawString(font, Component.literal("≤"), leftPos + 108, y + 16, 0x3D3C48, false);
    }

    @Override
    public void removed() {
        if (menu.contentHolder != null) {
            int arrivalLower = parse(arrivalLowerBox);
            int arrivalUpper = parse(arrivalUpperBox);
            int packagesLower = parse(packagesLowerBox);
            int packagesUpper = parse(packagesUpperBox);
            int groupsLower = parse(groupsLowerBox);
            int groupsUpper = parse(groupsUpperBox);
            PacketDistributor.sendToServer(new InboundConfigNetwork.SortingConfigPayload(
                menu.contentHolder.getBlockPos(),
                arrivalLower * 20,
                arrivalUpper <= 0 ? 0 : Math.max(arrivalLower, arrivalUpper) * 20,
                packagesLower,
                packagesUpper <= 0 ? 0 : Math.max(packagesLower, packagesUpper),
                groupsLower,
                groupsUpper <= 0 ? 0 : Math.max(groupsLower, groupsUpper)));
        }
        super.removed();
    }
}
