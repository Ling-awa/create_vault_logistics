package io.github.Ling.create_varied_vaults.vault.client;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;

import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseBindingStatus;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseManagerMenu;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** 仓库管理员只读列表：每个仓库独立显示状态和库存。 */
public class WarehouseManagerScreen extends AbstractSimiContainerScreen<WarehouseManagerMenu> {

    private final List<WarehouseManagerMenu.BindingView> views;

    public WarehouseManagerScreen(WarehouseManagerMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        views = new ArrayList<>(menu.views());
    }

    @Override
    protected void init() {
        setWindowSize(192, 18 + 20 * 4 + 33);
        super.init();
        clearWidgets();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int y = topPos;
        AllGuiTextures.STOCK_KEEPER_CATEGORY_HEADER.render(graphics, leftPos, y);
        y += AllGuiTextures.STOCK_KEEPER_CATEGORY_HEADER.getHeight();
        for (int i = 0; i < 4; i++) {
            AllGuiTextures.STOCK_KEEPER_CATEGORY.render(graphics, leftPos, y);
            y += AllGuiTextures.STOCK_KEEPER_CATEGORY.getHeight();
        }
        AllGuiTextures.STOCK_KEEPER_CATEGORY_FOOTER.render(graphics, leftPos, y);

        Component title = Component.translatable("block.create_varied_vaults.warehouse_manager");
        graphics.drawString(font, title, leftPos + 96 - font.width(title) / 2, topPos + 4, 0x3D3C48, false);

        for (int i = 0; i < views.size() && i < 4; i++) {
            renderRow(graphics, views.get(i), i);
        }
    }

    private void renderRow(GuiGraphics graphics, WarehouseManagerMenu.BindingView view, int index) {
        int x = leftPos + 7;
        int y = topPos + 25 + index * 20;
        graphics.enableScissor(x, y, x + 174, y + 18);
        AllGuiTextures.STOCK_KEEPER_CATEGORY_ENTRY.render(graphics, x, y);
        graphics.disableScissor();
        graphics.fill(x + 174, y, x + 175, y + 18, 0xFF8B8B8B);

        String label = view.address().isBlank()
            ? Component.translatable("create_varied_vaults.manager.no_address").getString()
            : view.address();
        graphics.drawString(font, label, x + 10, y + 5, 0x656565, false);

        Component status = Component.translatable(statusKey(view.status()));
        int color = view.status() == WarehouseBindingStatus.READY ? 0x2E7D32 : 0x9A4A2A;
        graphics.drawString(font, status, x + 120, y + 5, color, false);
    }

    @Override
    protected void renderForeground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderForeground(graphics, mouseX, mouseY, partialTick);
        int index = rowAt(mouseX, mouseY);
        if (index < 0) {
            return;
        }
        WarehouseManagerMenu.BindingView view = views.get(index);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(statusKey(view.status())).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("create_varied_vaults.manager.packagers", view.packagerCount())
            .withStyle(ChatFormatting.DARK_GRAY));
        for (ItemStack stack : view.stock()) {
            if (lines.size() >= 14) {
                break;
            }
            lines.add(Component.literal(stack.getHoverName().getString() + " x" + stack.getCount()));
        }
        graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    private int rowAt(double mouseX, double mouseY) {
        int x = (int) mouseX - (leftPos + 7);
        int y = (int) mouseY - (topPos + 25);
        if (x < 0 || x >= 175 || y < 0) {
            return -1;
        }
        int index = y / 20;
        return index >= 0 && index < views.size() && index < 4 && y % 20 < 18 ? index : -1;
    }

    private static String statusKey(WarehouseBindingStatus status) {
        return "create_varied_vaults.binding." + status.name().toLowerCase(java.util.Locale.ROOT);
    }
}
