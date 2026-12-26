package io.github.Ling.create_vault_logistics.vault.client;

import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;
import com.simibubi.create.foundation.gui.widget.IconButton;

import io.github.Ling.create_vault_logistics.vault.inbound.InboundStationMenu;
import io.github.Ling.create_vault_logistics.vault.network.InboundConfigNetwork;
import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 仓库站点配置：沿用入库检查站的构成——顶部标题栏、中间地址标签行、底部编辑栏。
 */
public class InboundStationScreen extends AbstractSimiContainerScreen<InboundStationMenu> {

    private static final int ROW_HEIGHT = AllGuiTextures.STOCK_KEEPER_CATEGORY.getHeight();

    private StationAddressEditBox addressBox;
    private IconButton confirmButton;

    public InboundStationScreen(InboundStationMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
    }

    @Override
    protected void init() {
        setWindowSize(192, AllGuiTextures.STOCK_KEEPER_CATEGORY_HEADER.getHeight()
            + ROW_HEIGHT + AllGuiTextures.STOCK_KEEPER_CATEGORY_FOOTER.getHeight());
        super.init();
        clearWidgets();

        String initial = menu.initialAddress();
        if (initial.isBlank() && menu.contentHolder != null) {
            initial = menu.contentHolder.address();
        }
        int footerY = topPos + imageHeight - AllGuiTextures.STOCK_KEEPER_CATEGORY_FOOTER.getHeight();
        addressBox = new StationAddressEditBox(this, font, leftPos + 36, footerY + 11,
            110, 10, true, menu.occupiedAddresses());
        addressBox.setValue(initial);
        addressBox.setTextColor(0xEEEEEE);
        addressBox.setHint(Component.translatable("create_vault_logistics.gui.station_address"));
        addRenderableWidget(addressBox);

        confirmButton = new IconButton(leftPos + 192 - 25, topPos + imageHeight - 25,
            AllIcons.I_CONFIRM);
        confirmButton.withCallback(() -> minecraft.player.closeContainer());
        addRenderableWidget(confirmButton);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (addressBox != null) {
            addressBox.tick();
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int y = topPos;
        AllGuiTextures.STOCK_KEEPER_CATEGORY_HEADER.render(graphics, leftPos, y);
        y += AllGuiTextures.STOCK_KEEPER_CATEGORY_HEADER.getHeight();
        AllGuiTextures.STOCK_KEEPER_CATEGORY.render(graphics, leftPos, y);
        y += ROW_HEIGHT;
        AllGuiTextures.STOCK_KEEPER_CATEGORY_FOOTER.render(graphics, leftPos, y);

        Component title = Component.translatable("block.create_vault_logistics.warehouse_station");
        graphics.drawString(font, title, leftPos + 96 - font.width(title) / 2, topPos + 4,
            0x3D3C48, false);

        ItemStack icon = stationIcon();
        int entryX = leftPos + 7;
        int entryY = topPos + AllGuiTextures.STOCK_KEEPER_CATEGORY_HEADER.getHeight() + 1;
        AllGuiTextures.STOCK_KEEPER_CATEGORY_ENTRY.render(graphics, entryX, entryY);
        graphics.renderItem(icon, entryX + 14, entryY + 1);

        String address = addressBox == null ? "" : addressBox.getValue().trim();
        Component label = address.isBlank()
            ? Component.translatable("create_vault_logistics.gui.station_unset")
            : Component.literal(address);
        graphics.drawString(font, label, entryX + 35, entryY + 5,
            address.isBlank() ? 0x9A8A7A : 0x656565, false);

        // 底部编辑栏的物理物品图标
        graphics.renderItem(icon, leftPos + 16, y + 8);
    }

    private ItemStack stationIcon() {
        ItemStack icon = menu.icon();
        return icon.isEmpty() ? new ItemStack(AllVaults.WAREHOUSE_STATION_ITEM.get()) : icon;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && addressBox != null) {
            int x = (int) mouseX - (leftPos + 7);
            int y = (int) mouseY - (topPos + AllGuiTextures.STOCK_KEEPER_CATEGORY_HEADER.getHeight() + 1);
            if (x >= 0 && x < 171 && y >= 0 && y < 18) {
                if (x >= 145) {
                    addressBox.setValue("");
                } else {
                    addressBox.setFocused(true);
                    addressBox.moveCursorToEnd(false);
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (addressBox != null && addressBox.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        if (keyCode == 256 || keyCode == 257) {
            minecraft.player.closeContainer();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (addressBox != null
            && addressBox.mouseScrolled(mouseX, mouseY, scrollX, scrollY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void removed() {
        if (menu.contentHolder != null && addressBox != null) {
            PacketDistributor.sendToServer(new InboundConfigNetwork.StationAddressPayload(
                menu.contentHolder.getBlockPos(), addressBox.getValue().trim()));
        }
        super.removed();
    }
}
