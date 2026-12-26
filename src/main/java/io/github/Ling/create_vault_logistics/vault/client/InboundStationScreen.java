package io.github.Ling.create_vault_logistics.vault.client;

import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;
import com.simibubi.create.foundation.gui.widget.IconButton;

import io.github.Ling.create_vault_logistics.vault.inbound.InboundStationMenu;
import io.github.Ling.create_vault_logistics.vault.network.InboundConfigNetwork;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** 仓库站点配置：Create 风格的地址快速输入 + 网络重复地址过滤。 */
public class InboundStationScreen extends AbstractSimiContainerScreen<InboundStationMenu> {

    private StationAddressEditBox addressBox;
    private IconButton confirmButton;

    public InboundStationScreen(InboundStationMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
    }

    @Override
    protected void init() {
        setWindowSize(192, 96);
        super.init();
        clearWidgets();

        String initial = menu.initialAddress();
        if (initial.isBlank() && menu.contentHolder != null) {
            initial = menu.contentHolder.address();
        }
        addressBox = new StationAddressEditBox(this, font, leftPos + 47, topPos + 28,
            124, 10, false, initial, menu.occupiedAddresses());
        addressBox.setValue(initial);
        addressBox.setTextColor(0x714A40);
        addRenderableWidget(addressBox);

        confirmButton = new IconButton(leftPos + 36 + 131, topPos + 59, AllIcons.I_CONFIRM);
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
        int y = topPos - 5;
        AllGuiTextures.STOCK_KEEPER_CATEGORY_HEADER.render(graphics, leftPos, y);
        y += AllGuiTextures.STOCK_KEEPER_CATEGORY_HEADER.getHeight();
        AllGuiTextures.STOCK_KEEPER_CATEGORY_EDIT.render(graphics, leftPos, y);
        y += AllGuiTextures.STOCK_KEEPER_CATEGORY_EDIT.getHeight();
        AllGuiTextures.STOCK_KEEPER_CATEGORY_FOOTER.render(graphics, leftPos, y);

        // The category editor's address slot is white, like Create's own address bar.
        graphics.fill(leftPos + 46, topPos + 27, leftPos + 173, topPos + 40, 0xFFF8F5F0);
        graphics.fill(leftPos + 46, topPos + 27, leftPos + 173, topPos + 28, 0xFF6E5040);

        Component title = Component.translatable("block.create_vault_logistics.warehouse_station");
        graphics.drawString(font, title, leftPos + 96 - font.width(title) / 2, topPos - 1, 0x3D3C48, false);

        ItemStack icon = menu.icon();
        graphics.renderItem(icon.isEmpty()
                ? new ItemStack(io.github.Ling.create_vault_logistics.vault.registry.AllVaults
                    .WAREHOUSE_STATION_ITEM.get())
                : icon,
            leftPos + 16, topPos + 24);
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
