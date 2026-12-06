package io.github.Ling.create_varied_vaults.vault.client;

import java.util.ArrayList;
import java.util.List;

import io.github.Ling.create_varied_vaults.vault.registry.AllVaults;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;
import com.simibubi.create.foundation.gui.widget.IconButton;
import com.simibubi.create.foundation.gui.widget.Label;
import com.simibubi.create.foundation.gui.widget.ScrollInput;

import io.github.Ling.create_varied_vaults.vault.inbound.CheckpointAddressSettings;
import io.github.Ling.create_varied_vaults.vault.inbound.InboundCheckpointMenu;
import io.github.Ling.create_varied_vaults.vault.network.InboundConfigNetwork;

import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.animation.LerpedFloat;
import net.createmod.catnip.animation.LerpedFloat.Chaser;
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

/** 婢跺秶鏁ゆ禒鎾冲亶閸掑棛琚?UI 閻ㄥ嫭顥呴弻銉х彲闁板秶鐤嗛悾宀勬桨閿涙艾婀撮崸鈧崡锛勫 + 鏉╁洦鎶ょ紓鏍帆閸欑姴鐪伴妴?*/
public class InboundCheckpointScreen extends AbstractSimiContainerScreen<InboundCheckpointMenu> {

    private final List<Entry> entries = new ArrayList<>();
    private IconButton confirmButton;
    private IconButton editorConfirm;
    private ScrollInput maxWorkersInput;
    private Label maxWorkersLabel;
    private int editing = -1;
    private final LerpedFloat listScroll = LerpedFloat.linear().startWithValue(0);

    private record Entry(String address, ItemStack filter, int maxWorkers) {
    }

    public InboundCheckpointScreen(InboundCheckpointMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        menu.slotsActive = false;
        if (!menu.clientAddresses().isEmpty()) {
            for (InboundCheckpointMenu.AddressView view : menu.clientAddresses()) {
                entries.add(new Entry(view.address(), view.filter().copy(), view.maxWorkers()));
            }
        } else if (menu.contentHolder != null) {
            for (String address : menu.contentHolder.addresses()) {
                CheckpointAddressSettings settings = menu.contentHolder.addressSettings(address);
                entries.add(new Entry(address, settings.filter().copy(), settings.maxWorkers()));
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

        maxWorkersLabel = new Label(leftPos + 110, topPos + 57, Component.empty()).withShadow();
        maxWorkersInput = new ScrollInput(leftPos + 50, topPos + 53, 82, 18)
            .withRange(1, 11)
            .titled(Component.translatable("create_varied_vaults.gui.max_workers").plainCopy())
            .writingTo(maxWorkersLabel)
            .calling(value -> entries.set(editing,
                new Entry(entries.get(editing).address(), entries.get(editing).filter(), value)));
        maxWorkersInput.setState(entries.get(editing).maxWorkers());
        maxWorkersInput.onChanged();
        addRenderableWidget(maxWorkersInput);
        addRenderableWidget(maxWorkersLabel);
    }

    private void stopEditing() {
        if (editing < 0) {
            return;
        }
        Entry old = entries.get(editing);
        int workers = maxWorkersInput == null ? old.maxWorkers() : maxWorkersInput.getState();
        entries.set(editing, new Entry(old.address(), menu.proxyInventory.getStackInSlot(0).copy(), workers));
        editing = -1;
        menu.slotsActive = false;
        maxWorkersInput = null;
        maxWorkersLabel = null;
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

        Component editorTitle = Component.translatable("create_varied_vaults.gui.checkpoint_editor");
        graphics.drawString(font, editorTitle,
            leftPos + 96 - font.width(editorTitle) / 2, topPos - 1, 0x3D3C48, false);
        graphics.drawString(font, Component.translatable("create_varied_vaults.gui.max_workers"),
            leftPos + 50, topPos + 57, 0x555555, false);
        graphics.drawString(font, entries.get(editing).address(), leftPos + 47, topPos + 28, 0xEEEEEE, false);
    }

    private void renderCards(GuiGraphics graphics, int mouseX, int mouseY) {
        int visible = 4;
        int listX = leftPos + 7;
        int listY = topPos + 25;
        int listHeight = visible * 20;
        float scroll = listScroll.getValue();

        graphics.enableScissor(listX, listY, listX + 167, listY + listHeight);
        for (int index = 0; index < entries.size(); index++) {
            int y = listY + Math.round((index - scroll) * 20f);
            if (y + 18 < listY || y > listY + listHeight) {
                continue;
            }
            int x = listX;
            AllGuiTextures.STOCK_KEEPER_CATEGORY_ENTRY.render(graphics, x, y);
            graphics.fill(x + 154, y, x + 155, y + 18, 0xFF8B8B8B);

            graphics.renderItem(new ItemStack(AllVaults.WAREHOUSE_STATION_ITEM.get()), x + 14, y + 1);
            graphics.drawString(font, entries.get(index).address(), x + 35, y + 5, 0x656565, false);

            if (index > 0) {
                AllGuiTextures.STOCK_KEEPER_CATEGORY_UP.render(graphics, x + 160, y + 1);
            }
            if (index < entries.size() - 1) {
                AllGuiTextures.STOCK_KEEPER_CATEGORY_DOWN.render(graphics, x + 160, y + 10);
            }
        }
        graphics.disableScissor();

        if (entries.size() > visible) {
            int first = Math.min(entries.size(), Math.round(listScroll.getValue()) + 1);
            int last = Math.min(entries.size(), Math.round(listScroll.getValue()) + visible);
            Component page = Component.literal(first + "-" + last + " / " + entries.size());
            graphics.drawString(font, page, leftPos + 8, topPos + 108, 0x6B5B4D, false);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (editing >= 0 || entries.size() <= 4) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        int maxScroll = Math.max(0, entries.size() - 4);
        int direction = (int) (Math.ceil(Math.abs(scrollY)) * -Math.signum(scrollY));
        float target = Math.max(0, Math.min(maxScroll,
            Math.round(listScroll.getChaseTarget() + direction)));
        listScroll.chase(target, 0.5, Chaser.EXP);
        return true;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        int maxScroll = Math.max(0, entries.size() - 4);
        if (listScroll.getChaseTarget() > maxScroll) {
            listScroll.chase(maxScroll, 0.5, Chaser.EXP);
        }
        listScroll.tickChaser();
        if (Math.abs(listScroll.getValue() - listScroll.getChaseTarget()) < 1 / 16f) {
            listScroll.setValue(listScroll.getChaseTarget());
        }
    }

    @Override
    protected void renderForeground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderForeground(graphics, mouseX, mouseY, partialTick);
        if (editing < 0) {
            int hovered = cardAt(mouseX, mouseY);
            if (hovered >= 0) {
                renderCardTooltip(graphics, entries.get(hovered), mouseX, mouseY);
            }
        }
    }

    private int cardAt(double mouseX, double mouseY) {
        int x = (int) mouseX - (leftPos + 7);
        int y = (int) mouseY - (topPos + 25);
        if (x < 0 || x >= 154 || y < 0 || y >= 80 || !listScroll.settled()) {
            return -1;
        }
        int index = (int) Math.floor(y / 20.0 + listScroll.getValue());
        if (index < 0 || index >= entries.size() || index >= listScroll.getValue() + 4) {
            return -1;
        }
        return index;
    }

    private void renderCardTooltip(GuiGraphics graphics, Entry entry, int mouseX, int mouseY) {
        List<Component> tooltip = new ArrayList<>();
        tooltip.add(Component.translatable("create_varied_vaults.gui.filter")
            .withStyle(ChatFormatting.GRAY));
        if (entry.filter().isEmpty()) {
            tooltip.add(Component.translatable("create_varied_vaults.gui.filter_none")
                .withStyle(ChatFormatting.DARK_GRAY));
        } else {
            tooltip.addAll(Screen.getTooltipFromItem(minecraft, entry.filter()));
        }
        tooltip.add(Component.translatable("create_varied_vaults.gui.parallel_count", entry.maxWorkers())
            .withStyle(ChatFormatting.GRAY));
        graphics.renderComponentTooltip(font, tooltip, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (editing >= 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        int x = (int) mouseX - (leftPos + 7);
        int y = (int) mouseY - (topPos + 25);
        if (x >= 0 && x < 154 && listScroll.settled()) {
            int row = y / 20;
            int index = (int) Math.floor(y / 20.0 + listScroll.getValue());
            if (row >= 0 && row < 4 && index >= 0 && index < entries.size() && y % 20 < 18) {
                startEditing(index);
                playUiSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1, 1);
                return true;
            }
        }
        if (x >= 158 && x < 170 && listScroll.settled()) {
            int row = y / 20;
            int index = (int) Math.floor(y / 20.0 + listScroll.getValue());
            if (row >= 0 && row < 4 && index >= 0 && index < entries.size()) {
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
        if (editing >= 0) {
            boolean escape = keyCode == 256;
            boolean enter = keyCode == 257;
            boolean inventoryKey = minecraft.options.keyInventory.isActiveAndMatches(
                com.mojang.blaze3d.platform.InputConstants.getKey(keyCode, scanCode));
            if (escape || enter || inventoryKey) {
                stopEditing();
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void removed() {
        if (editing >= 0) {
            Entry old = entries.get(editing);
            int workers = maxWorkersInput == null ? old.maxWorkers() : maxWorkersInput.getState();
            entries.set(editing, new Entry(old.address(), menu.proxyInventory.getStackInSlot(0).copy(), workers));
        }
        if (menu.contentHolder != null && minecraft != null && minecraft.level != null) {
            CompoundTag config = new CompoundTag();
            ListTag list = new ListTag();
            for (int i = 0; i < entries.size(); i++) {
                Entry entry = entries.get(i);
                CompoundTag tag = new CompoundTag();
                tag.putString("Address", entry.address());
                tag.putInt("Order", i);
                tag.putInt("MaxWorkers", entry.maxWorkers());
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


