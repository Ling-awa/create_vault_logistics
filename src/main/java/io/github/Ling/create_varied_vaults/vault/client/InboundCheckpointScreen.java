package io.github.Ling.create_varied_vaults.vault.client;

import java.util.ArrayList;
import java.util.List;

import io.github.Ling.create_varied_vaults.vault.registry.AllVaults;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;
import com.simibubi.create.foundation.gui.widget.IconButton;

import io.github.Ling.create_varied_vaults.vault.inbound.CheckpointAddressSettings;
import io.github.Ling.create_varied_vaults.vault.inbound.InboundCheckpointMenu;
import io.github.Ling.create_varied_vaults.vault.network.InboundConfigNetwork;

import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.gui.element.GuiGameElement;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** 澶嶇敤浠撳偍鍒嗙被 UI 鐨勬鏌ョ珯閰嶇疆鐣岄潰锛氬湴鍧€鍗＄墖 + 杩囨护缂栬緫鍙犲眰銆?*/
public class InboundCheckpointScreen extends AbstractSimiContainerScreen<InboundCheckpointMenu> {

    private final List<Entry> entries = new ArrayList<>();
    private IconButton confirmButton;
    private IconButton editorConfirm;
    private int editing = -1;

    private record Entry(String address, ItemStack filter) {
    }

    public InboundCheckpointScreen(InboundCheckpointMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        menu.slotsActive = false;
        if (!menu.clientAddresses().isEmpty()) {
            for (InboundCheckpointMenu.AddressView view : menu.clientAddresses()) {
                entries.add(new Entry(view.address(), view.filter().copy()));
            }
        } else if (menu.contentHolder != null) {
            for (String address : menu.contentHolder.addresses()) {
                CheckpointAddressSettings settings = menu.contentHolder.addressSettings(address);
                entries.add(new Entry(address, settings.filter().copy()));
            }
        }
    }

    @Override
    protected void init() {
        setWindowSize(192, 18 + 20 * 4 + 33);
        super.init();
        clearWidgets();
        confirmButton = new IconButton(leftPos + 192 - 25, topPos + imageHeight - 25, AllIcons.I_CONFIRM);
        confirmButton.withCallback(() -> minecraft.player.closeContainer());
        addRenderableWidget(confirmButton);
        editing = -1;
        menu.slotsActive = false;
    }

    private void startEditing(int index) {
        if (index < 0 || index >= entries.size()) {
            return;
        }
        editing = index;
        menu.slotsActive = true;
        menu.proxyInventory.setStackInSlot(0, entries.get(index).filter().copy());
        confirmButton.visible = false;
        editorConfirm = new IconButton(leftPos + 36 + 131, topPos + 59, AllIcons.I_CONFIRM);
        editorConfirm.withCallback(this::stopEditing);
        addRenderableWidget(editorConfirm);
    }

    private void stopEditing() {
        if (editing < 0) {
            return;
        }
        Entry old = entries.get(editing);
        entries.set(editing, new Entry(old.address(), menu.proxyInventory.getStackInSlot(0).copy()));
        editing = -1;
        menu.slotsActive = false;
        init();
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

        Component title = Component.translatable("block.create_varied_vaults.inbound_checkpoint");
        graphics.drawString(font, title, leftPos + 96 - font.width(title) / 2, topPos + 4, 0x3D3C48, false);

        if (editing < 0) {
            renderCards(graphics, mouseX, mouseY);
            return;
        }

        graphics.fillGradient(0, 0, width, height, -1072689136, -804253680);
        int editY = topPos - 5;
        AllGuiTextures.STOCK_KEEPER_CATEGORY_HEADER.render(graphics, leftPos, editY);
        editY += AllGuiTextures.STOCK_KEEPER_CATEGORY_HEADER.getHeight();
        AllGuiTextures.STOCK_KEEPER_CATEGORY_EDIT.render(graphics, leftPos, editY);
        editY += AllGuiTextures.STOCK_KEEPER_CATEGORY_EDIT.getHeight();
        AllGuiTextures.STOCK_KEEPER_CATEGORY_FOOTER.render(graphics, leftPos, editY);
        renderPlayerInventory(graphics, leftPos + 10, topPos + 88);

        Component editorTitle = Component.translatable("gui.stock_ticker.category_editor");
        graphics.drawString(font, editorTitle,
            leftPos + 96 - font.width(editorTitle) / 2, topPos - 1, 0x3D3C48, false);
        graphics.drawString(font, entries.get(editing).address(), leftPos + 47, topPos + 28, 0xEEEEEE, false);
    }

    private void renderCards(GuiGraphics graphics, int mouseX, int mouseY) {
        for (int i = 0; i < entries.size() && i < 4; i++) {
            int x = leftPos + 7;
            int y = topPos + 25 + i * 20;
            graphics.enableScissor(x, y, x + 154, y + 18);
            AllGuiTextures.STOCK_KEEPER_CATEGORY_ENTRY.render(graphics, x, y);
            graphics.disableScissor();
            graphics.fill(x + 154, y, x + 155, y + 18, 0xFF8B8B8B);

            graphics.renderItem(new ItemStack(AllVaults.WAREHOUSE_STATION_ITEM.get()), x + 14, y + 1);
            graphics.drawString(font, entries.get(i).address(), x + 35, y + 5, 0x656565, false);

            if (i > 0) {
                AllGuiTextures.STOCK_KEEPER_CATEGORY_UP.render(graphics, x + 160, y + 1);
            }
            if (i < entries.size() - 1) {
                AllGuiTextures.STOCK_KEEPER_CATEGORY_DOWN.render(graphics, x + 160, y + 10);
            }
        }
    }

    @Override
    protected void renderForeground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderForeground(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (editing >= 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        int x = (int) mouseX - (leftPos + 7);
        int y = (int) mouseY - (topPos + 25);
        if (x >= 0 && x < 154) {
            int index = y / 20;
            if (index >= 0 && index < entries.size() && y % 20 < 18) {
                startEditing(index);
                playUiSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1, 1);
                return true;
            }
        }
        if (x >= 158 && x < 170) {
            int index = y / 20;
            if (index >= 0 && index < entries.size()) {
                int localY = y % 20;
                if (localY < 10 && index > 0) {
                    Entry entry = entries.remove(index);
                    entries.add(index - 1, entry);
                    playUiSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1, 1);
                    return true;
                }
                if (localY >= 10 && index < entries.size() - 1) {
                    Entry entry = entries.remove(index);
                    entries.add(index + 1, entry);
                    playUiSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1, 1);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (editing >= 0 && (keyCode == 256 || keyCode == 257)) {
            stopEditing();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void removed() {
        if (editing >= 0) {
            Entry old = entries.get(editing);
            entries.set(editing, new Entry(old.address(), menu.proxyInventory.getStackInSlot(0).copy()));
        }
        if (menu.contentHolder != null && minecraft != null && minecraft.level != null) {
            CompoundTag config = new CompoundTag();
            ListTag list = new ListTag();
            for (int i = 0; i < entries.size(); i++) {
                Entry entry = entries.get(i);
                CompoundTag tag = new CompoundTag();
                tag.putString("Address", entry.address());
                tag.putInt("Order", i);
                tag.put("Filter", entry.filter().saveOptional(minecraft.level.registryAccess()));
                list.add(tag);
            }
            config.put("Addresses", list);
            PacketDistributor.sendToServer(new InboundConfigNetwork.CheckpointConfigPayload(
                menu.contentHolder.getBlockPos(), config));
        }
        super.removed();
    }
}

