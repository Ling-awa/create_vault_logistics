package io.github.Ling.create_vault_logistics.vault.client;

import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;

import io.github.Ling.create_vault_logistics.vault.inbound.InboundStationMenu;
import io.github.Ling.create_vault_logistics.vault.network.InboundConfigNetwork;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/** 仓库站点配置：Create 自带地址输入条和发送按钮样式。 */
public class InboundStationScreen extends AbstractSimiContainerScreen<InboundStationMenu> {

    private static final AllGuiTextures HEADER = AllGuiTextures.STOCK_KEEPER_REQUEST_HEADER;
    private static final AllGuiTextures FOOTER = AllGuiTextures.STOCK_KEEPER_REQUEST_FOOTER;

    private StationAddressEditBox addressBox;

    public InboundStationScreen(InboundStationMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
    }

    @Override
    protected void init() {
        setWindowSize(226, HEADER.getHeight() + FOOTER.getHeight());
        super.init();
        clearWidgets();

        String initial = menu.initialAddress();
        if (initial.isBlank() && menu.contentHolder != null) {
            initial = menu.contentHolder.address();
        }
        addressBox = new StationAddressEditBox(this, font, leftPos + 27,
            topPos + imageHeight - 36, 92, 10, true, menu.occupiedAddresses());
        addressBox.setValue(initial);
        addressBox.setTextColor(0x714A40);
        addRenderableWidget(addressBox);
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
        HEADER.render(graphics, leftPos - 15, topPos);
        FOOTER.render(graphics, leftPos - 15, topPos + HEADER.getHeight());

        Component title = Component.translatable("block.create_vault_logistics.warehouse_station");
        graphics.drawString(font, title, leftPos + imageWidth / 2 - font.width(title) / 2,
            topPos + 4, 0x714A40, false);

        if (isConfirmHovered(mouseX, mouseY)) {
            AllGuiTextures.STOCK_KEEPER_REQUEST_SEND_HOVER.render(graphics,
                leftPos + imageWidth - 81, topPos + imageHeight - 41);
        }
        Component action = Component.translatable("create_vault_logistics.gui.station_save");
        graphics.drawString(font, action,
            leftPos + imageWidth - 42 - font.width(action) / 2,
            topPos + imageHeight - 35, 0x3D3C48, false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && isConfirmHovered(mouseX, mouseY)) {
            minecraft.player.closeContainer();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean isConfirmHovered(double mouseX, double mouseY) {
        int confirmX = leftPos + 143;
        int confirmY = topPos + imageHeight - 39;
        int confirmW = 78;
        int confirmH = 18;
        return mouseX >= confirmX && mouseX < confirmX + confirmW
            && mouseY >= confirmY && mouseY < confirmY + confirmH;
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
