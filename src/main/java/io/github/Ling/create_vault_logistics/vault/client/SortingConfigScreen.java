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
 * <p>界面直接用 Create 库存管理员分类界面的拼块（标题条 / 分类条 / 底栏），每行左边一个
 * 图标，右边两个数字框：≥ 是至少、≤ 是至大。
 */
public class SortingConfigScreen extends AbstractSimiContainerScreen<SortingConfigMenu> {

    private static final int HEADER_HEIGHT = 18;
    private static final int ROW_HEIGHT = 20;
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
        arrivalLowerBox = addNumberBox(leftPos + 92, rowY + 3,
            Math.max(0, menu.arrivalLower / 20), "create_vault_logistics.gui.sort_arrival_lower");
        arrivalUpperBox = addNumberBox(leftPos + 142, rowY + 3,
            Math.max(0, menu.arrivalUpper / 20), "create_vault_logistics.gui.sort_arrival_upper");
        packagesLowerBox = addNumberBox(leftPos + 92, rowY + ROW_HEIGHT + 3,
            menu.packagesLower, "create_vault_logistics.gui.sort_packages_lower");
        packagesUpperBox = addNumberBox(leftPos + 142, rowY + ROW_HEIGHT + 3,
            menu.packagesUpper, "create_vault_logistics.gui.sort_packages_upper");
        groupsLowerBox = addNumberBox(leftPos + 92, rowY + ROW_HEIGHT * 2 + 3,
            menu.groupsLower, "create_vault_logistics.gui.sort_groups_lower");
        groupsUpperBox = addNumberBox(leftPos + 142, rowY + ROW_HEIGHT * 2 + 3,
            menu.groupsUpper, "create_vault_logistics.gui.sort_groups_upper");

        confirmButton = new IconButton(leftPos + 167,
            topPos + HEADER_HEIGHT + ROW_HEIGHT * ROWS + 8, AllIcons.I_CONFIRM);
        confirmButton.withCallback(() -> minecraft.player.closeContainer());
        addRenderableWidget(confirmButton);
    }

    private EditBox addNumberBox(int x, int y, int value, String hintKey) {
        EditBox box = new EditBox(font, x, y, 44, 14, Component.translatable(hintKey));
        box.setMaxLength(7);
        box.setFilter(text -> text.matches("\\d*"));
        box.setValue(String.valueOf(Math.max(0, value)));
        box.setTextColor(0xFFFFFF);
        box.setTooltip(Tooltip.create(Component.translatable(hintKey)));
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
        renderRow(graphics, rowY, arrivalIcon, "create_vault_logistics.gui.sort_arrival");
        renderRow(graphics, rowY + ROW_HEIGHT, packagesIcon, "create_vault_logistics.gui.sort_packages");
        renderRow(graphics, rowY + ROW_HEIGHT * 2, itemsIcon, "create_vault_logistics.gui.sort_groups");
        AllGuiTextures.STOCK_KEEPER_CATEGORY_FOOTER.render(graphics, leftPos,
            topPos + HEADER_HEIGHT + ROW_HEIGHT * ROWS);

        Component title = Component.translatable("create_vault_logistics.gui.sorting_title");
        graphics.drawString(font, title, leftPos + 96 - font.width(title) / 2, topPos + 5, 0x3D3C48, false);
    }

    private void renderRow(GuiGraphics graphics, int y, ItemStack icon, String labelKey) {
        AllGuiTextures.STOCK_KEEPER_CATEGORY.render(graphics, leftPos, y);
        graphics.renderItem(icon, leftPos + 4, y + 2);
        graphics.drawString(font, Component.translatable(labelKey), leftPos + 24, y + 6, 0x3D3C48, false);
        graphics.drawString(font, Component.literal("≥"), leftPos + 84, y + 6, 0x3D3C48, false);
        graphics.drawString(font, Component.literal("≤"), leftPos + 134, y + 6, 0x3D3C48, false);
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
