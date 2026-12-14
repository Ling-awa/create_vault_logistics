package io.github.Ling.create_vault_logistics.vault.client;

import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;
import com.simibubi.create.foundation.gui.widget.IconButton;

import io.github.Ling.create_vault_logistics.vault.inbound.InboundStationMenu;
import io.github.Ling.create_vault_logistics.vault.network.InboundConfigNetwork;

import java.util.List;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** 仓库站点配置：地址输入 + 玩家剪贴板中的可用地址候选。 */
public class InboundStationScreen extends AbstractSimiContainerScreen<InboundStationMenu> {

    private EditBox addressBox;
    private IconButton confirmButton;

    public InboundStationScreen(InboundStationMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
    }

    @Override
    protected void init() {
        setWindowSize(192, 150);
        super.init();
        clearWidgets();

        addressBox = new EditBox(font, leftPos + 47, topPos + 28, 124, 10, Component.empty());
        addressBox.setBordered(false);
        addressBox.setTextColor(0xEEEEEE);
        addressBox.setMaxLength(64);
        String initial = menu.initialAddress();
        addressBox.setValue(initial.isBlank() && menu.contentHolder != null
            ? menu.contentHolder.address() : initial);
        addressBox.setFocused(false);
        addRenderableWidget(addressBox);

        confirmButton = new IconButton(leftPos + 36 + 131, topPos + 59, AllIcons.I_CONFIRM);
        confirmButton.withCallback(() -> minecraft.player.closeContainer());
        addRenderableWidget(confirmButton);

        List<String> candidates = menu.candidateAddresses();
        for (int i = 0; i < candidates.size(); i++) {
            String address = candidates.get(i);
            Button button = Button.builder(Component.literal(address), clicked -> {
                addressBox.setValue(address);
                addressBox.setFocused(true);
            }).bounds(leftPos + 36, topPos + 76 + i * 14, 140, 12).build();
            addRenderableWidget(button);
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

        // Candidate list gets its own darker extension below the normal station panel.
        graphics.fill(leftPos, topPos + 54, leftPos + 192, topPos + 142, 0xD0101014);
        List<String> candidates = menu.candidateAddresses();
        graphics.drawString(font,
            Component.translatable("create_vault_logistics.gui.station_clipboard_candidates"),
            leftPos + 36, topPos + 58, 0xEEEEEE, false);
        if (candidates.isEmpty()) {
            graphics.drawString(font,
                Component.translatable("create_vault_logistics.gui.station_no_clipboard_candidates"),
                leftPos + 36, topPos + 77, 0x888888, false);
        }

        Component title = Component.translatable("block.create_vault_logistics.warehouse_station");
        graphics.drawString(font, title, leftPos + 96 - font.width(title) / 2, topPos - 1, 0x3D3C48, false);

        ItemStack icon = menu.icon();
        // The stock keeper category editor puts its icon slot at menu coords (16, 24);
        // drawing one pixel further right/down made the block item look off-centre.
        graphics.renderItem(icon.isEmpty()
                ? new ItemStack(io.github.Ling.create_vault_logistics.vault.registry.AllVaults
                    .WAREHOUSE_STATION_ITEM.get())
                : icon,
            leftPos + 16, topPos + 24);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 || keyCode == 257) {
            minecraft.player.closeContainer();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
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

