package io.github.Ling.create_varied_vaults.vault.client;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;

import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseBindingStatus;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseManagerMenu;
import io.github.Ling.create_varied_vaults.vault.network.WarehouseOrderNetwork;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** 仓库管理员：上方仓库标签，下方当前仓库库存、地址与发送。 */
public class WarehouseManagerScreen extends AbstractSimiContainerScreen<WarehouseManagerMenu> {

    private final List<WarehouseManagerMenu.BindingView> views;
    private int selectedWarehouse = -1;
    private ItemStack selectedItem = ItemStack.EMPTY;
    private EditBox addressBox;
    private Button sendButton;

    public WarehouseManagerScreen(WarehouseManagerMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        views = new ArrayList<>(menu.views());
    }

    @Override
    protected void init() {
        setWindowSize(192, 18 + 20 * 8 + 33);
        super.init();
        clearWidgets();

        addressBox = new EditBox(font, leftPos + 10, topPos + 183, 102, 14, Component.empty());
        addressBox.setMaxLength(64);
        addressBox.setValue("");
        addressBox.setBordered(true);
        addRenderableWidget(addressBox);

        sendButton = Button.builder(Component.translatable("create_varied_vaults.manager.send"), button -> sendOrder())
            .bounds(leftPos + 118, topPos + 181, 62, 20)
            .build();
        addRenderableWidget(sendButton);

        if (selectedWarehouse < 0 && !views.isEmpty()) {
            selectedWarehouse = 0;
        }
    }

    private void sendOrder() {
        if (menu.contentHolder == null || selectedWarehouse < 0 || selectedItem.isEmpty()) {
            return;
        }
        String address = addressBox.getValue().trim();
        if (address.isBlank()) {
            return;
        }
        WarehouseManagerMenu.BindingView view = views.get(selectedWarehouse);
        if (view.status() != WarehouseBindingStatus.READY) {
            return;
        }
        int count = Math.max(1, Math.min(selectedItem.getCount(), selectedItem.getMaxStackSize()));
        PacketDistributor.sendToServer(new WarehouseOrderNetwork.WarehouseOrderPayload(
            menu.contentHolder.getBlockPos(), view.address(), selectedItem, count, address));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int y = topPos;
        AllGuiTextures.STOCK_KEEPER_CATEGORY_HEADER.render(graphics, leftPos, y);
        y += AllGuiTextures.STOCK_KEEPER_CATEGORY_HEADER.getHeight();
        for (int i = 0; i < 8; i++) {
            AllGuiTextures.STOCK_KEEPER_CATEGORY.render(graphics, leftPos, y);
            y += AllGuiTextures.STOCK_KEEPER_CATEGORY.getHeight();
        }
        AllGuiTextures.STOCK_KEEPER_CATEGORY_FOOTER.render(graphics, leftPos, y);

        Component title = Component.translatable("block.create_varied_vaults.warehouse_manager");
        graphics.drawString(font, title, leftPos + 96 - font.width(title) / 2, topPos + 4, 0x3D3C48, false);

        for (int i = 0; i < views.size() && i < 4; i++) {
            renderWarehouseRow(graphics, views.get(i), i);
        }
        renderStock(graphics);
    }

    private void renderWarehouseRow(GuiGraphics graphics, WarehouseManagerMenu.BindingView view, int index) {
        int x = leftPos + 7;
        int y = topPos + 25 + index * 20;
        graphics.enableScissor(x, y, x + 174, y + 18);
        AllGuiTextures.STOCK_KEEPER_CATEGORY_ENTRY.render(graphics, x, y);
        graphics.disableScissor();
        graphics.fill(x + 174, y, x + 175, y + 18, 0xFF8B8B8B);

        String label = view.address().isBlank()
            ? Component.translatable("create_varied_vaults.manager.no_address").getString()
            : view.address();
        int color = index == selectedWarehouse ? 0x2E7D32 : 0x656565;
        graphics.drawString(font, label, x + 10, y + 5, color, false);

        Component status = Component.translatable(statusKey(view.status()));
        graphics.drawString(font, status, x + 118, y + 5,
            view.status() == WarehouseBindingStatus.READY ? 0x2E7D32 : 0x9A4A2A, false);
    }

    private void renderStock(GuiGraphics graphics) {
        if (selectedWarehouse < 0 || selectedWarehouse >= views.size()) {
            return;
        }
        List<ItemStack> stock = views.get(selectedWarehouse).stock();
        for (int i = 0; i < stock.size() && i < 27; i++) {
            int x = leftPos + 10 + (i % 9) * 18;
            int y = topPos + 112 + (i / 9) * 18;
            graphics.fill(x, y, x + 16, y + 16, 0x80000000);
            graphics.renderItem(stock.get(i), x, y);
            graphics.renderItemDecorations(font, stock.get(i), x, y);
            if (selectedItem == stock.get(i)) {
                graphics.renderOutline(x - 1, y - 1, 18, 18, 0xFFFFFF00);
            }
        }
    }

    @Override
    protected void renderForeground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderForeground(graphics, mouseX, mouseY, partialTick);
        int row = rowAt(mouseX, mouseY);
        if (row >= 0) {
            WarehouseManagerMenu.BindingView view = views.get(row);
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable(statusKey(view.status())).withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("create_varied_vaults.manager.packagers", view.packagerCount())
                .withStyle(ChatFormatting.DARK_GRAY));
            graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
            return;
        }
        ItemStack hovered = itemAt(mouseX, mouseY);
        if (!hovered.isEmpty()) {
            graphics.renderTooltip(font, hovered, mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int row = rowAt(mouseX, mouseY);
        if (row >= 0) {
            selectedWarehouse = row;
            selectedItem = ItemStack.EMPTY;
            return true;
        }
        ItemStack item = itemAt(mouseX, mouseY);
        if (!item.isEmpty()) {
            selectedItem = item;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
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

    private ItemStack itemAt(double mouseX, double mouseY) {
        if (selectedWarehouse < 0 || selectedWarehouse >= views.size()) {
            return ItemStack.EMPTY;
        }
        int localX = (int) mouseX - (leftPos + 10);
        int localY = (int) mouseY - (topPos + 112);
        if (localX < 0 || localY < 0 || localX >= 9 * 18 || localY >= 3 * 18) {
            return ItemStack.EMPTY;
        }
        int index = (localY / 18) * 9 + localX / 18;
        List<ItemStack> stock = views.get(selectedWarehouse).stock();
        return index >= 0 && index < stock.size() && index < 27 ? stock.get(index) : ItemStack.EMPTY;
    }

    private static String statusKey(WarehouseBindingStatus status) {
        return "create_varied_vaults.binding." + status.name().toLowerCase(java.util.Locale.ROOT);
    }
}
