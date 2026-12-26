package io.github.Ling.create_vault_logistics.vault.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.menu.AbstractSimiContainerScreen;
import com.simibubi.create.foundation.gui.widget.IconButton;
import com.simibubi.create.foundation.gui.widget.Label;
import com.simibubi.create.foundation.gui.widget.ScrollInput;

import io.github.Ling.create_vault_logistics.vault.inbound.CheckpointAddressSettings;
import io.github.Ling.create_vault_logistics.vault.inbound.InboundCheckpointMenu;
import io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork;
import io.github.Ling.create_vault_logistics.vault.network.InboundConfigNetwork;

import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.animation.LerpedFloat;
import net.createmod.catnip.animation.LerpedFloat.Chaser;
import net.createmod.catnip.gui.element.GuiGameElement;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** 婢跺秶鏁ゆ禒鎾冲亶閸掑棛琚?UI 閻ㄥ嫭顥呴弻銉х彲闁板秶鐤嗛悾宀勬桨閿涙艾婀撮崸鈧崡锛勫 + 鏉╁洦鎶ょ紓鏍帆閸欑姴鐪伴妴?*/
public class InboundCheckpointScreen extends AbstractSimiContainerScreen<InboundCheckpointMenu> {

    private final List<Entry> entries = new ArrayList<>();
    private final ItemStack stagingIcon = AllBlocks.PACKAGE_POSTBOXES.get(DyeColor.WHITE).asStack();
    private IconButton confirmButton;
    private IconButton editorConfirm;
    private ScrollInput maxWorkersInput;
    private Label maxWorkersLabel;
    private EditBox stagingBox;
    private String stagingDraft;
    private int editing = -1;
    private final LerpedFloat scroll = LerpedFloat.linear().startWithValue(0);

    private record Entry(String address, ItemStack filter, int maxWorkers, ItemStack icon,
                         Set<InboundNetwork.ConflictReason> conflicts) {
    }

    public InboundCheckpointScreen(InboundCheckpointMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        menu.slotsActive = false;
        if (!menu.clientAddresses().isEmpty()) {
            for (InboundCheckpointMenu.AddressView view : menu.clientAddresses()) {
                entries.add(new Entry(view.address(), view.filter().copy(), view.maxWorkers(),
                    view.icon().copy(), view.conflicts()));
            }
        } else if (menu.contentHolder != null) {
            for (String address : menu.contentHolder.addresses()) {
                CheckpointAddressSettings settings = menu.contentHolder.addressSettings(address);
                entries.add(new Entry(address, settings.filter().copy(), settings.maxWorkers(),
                    ItemStack.EMPTY, Set.of()));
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
        int footerY = topPos + imageHeight - 33;
        stagingBox = new EditBox(font, leftPos + 36, footerY + 11, 120, 10,
            Component.translatable("create_vault_logistics.gui.staging_address"));
        stagingBox.setBordered(false);
        stagingBox.setMaxLength(64);
        stagingBox.setValue(stagingDraft != null ? stagingDraft
            : (menu.stagingAddress == null ? "" : menu.stagingAddress));
        stagingBox.setHint(Component.translatable("create_vault_logistics.gui.staging_address"));
        stagingBox.setTextColor(0xEEEEEE);
        stagingBox.setTooltip(Tooltip.create(
            Component.translatable("create_vault_logistics.gui.staging_hint")));
        addRenderableWidget(stagingBox);
        editing = -1;
        stagingBox.visible = true;
        menu.slotsActive = false;
    }

    private void startEditing(int index) {
        if (index < 0 || index >= entries.size()) {
            return;
        }
        stagingDraft = stagingBox == null ? null : stagingBox.getValue();
        if (stagingBox != null) {
            stagingBox.visible = false;
            stagingBox.setFocused(false);
        }
        editing = index;
        menu.slotsActive = true;
        menu.proxyInventory.setStackInSlot(0, entries.get(index).filter().copy());
        requestFilterSync(entries.get(index).address());
        confirmButton.visible = false;
        editorConfirm = new IconButton(leftPos + 36 + 131, topPos + 59, AllIcons.I_CONFIRM);
        editorConfirm.withCallback(this::stopEditing);
        addRenderableWidget(editorConfirm);

        maxWorkersLabel = new Label(leftPos + 110, topPos + 57, Component.empty()).withShadow();
        maxWorkersInput = new ScrollInput(leftPos + 50, topPos + 53, 82, 18)
            .withRange(1, 11)
            .titled(Component.translatable("create_vault_logistics.gui.max_workers").plainCopy())
            .writingTo(maxWorkersLabel)
            .calling(value -> entries.set(editing,
                new Entry(entries.get(editing).address(), entries.get(editing).filter(), value,
                    entries.get(editing).icon(), entries.get(editing).conflicts())));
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
        entries.set(editing, new Entry(old.address(), menu.proxyInventory.getStackInSlot(0).copy(),
            workers, old.icon(), old.conflicts()));
        editing = -1;
        menu.slotsActive = false;
        maxWorkersInput = null;
        maxWorkersLabel = null;
        // Drop the server-side ghost copy; the saved config is authoritative again.
        requestFilterSync("");
        if (stagingDraft != null) {
            menu.stagingAddress = stagingDraft;
            stagingDraft = null;
        }
        init();
    }

    /** Keep the server-side ghost slot aligned with the address being edited. */
    private void requestFilterSync(String address) {
        if (menu.contentHolder == null || minecraft == null || minecraft.level == null) {
            return;
        }
        PacketDistributor.sendToServer(new InboundConfigNetwork.FilterEditPayload(
            menu.contentHolder.getBlockPos(), address));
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

        Component title = Component.translatable("block.create_vault_logistics.inbound_checkpoint");
        graphics.drawString(font, title, leftPos + 96 - font.width(title) / 2, topPos + 4, 0x3D3C48, false);

        if (editing < 0) {
            graphics.renderItem(stagingIcon, leftPos + 16, topPos + imageHeight - 33 + 8);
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

        Component editorTitle = Component.translatable("create_vault_logistics.gui.checkpoint_editor");
        graphics.drawString(font, editorTitle,
            leftPos + 96 - font.width(editorTitle) / 2, topPos - 1, 0x3D3C48, false);
        graphics.drawString(font, Component.translatable("create_vault_logistics.gui.max_workers"),
            leftPos + 50, topPos + 57, 0x555555, false);
        graphics.drawString(font, entries.get(editing).address(), leftPos + 47, topPos + 28, 0xEEEEEE, false);
    }

    private void renderCards(GuiGraphics graphics, int mouseX, int mouseY) {
        float partial = AnimationTickHolder.getPartialTicksUI();
        float scrollOffset = -scroll.getValue(partial);
        int slices = 4;
        int viewportTop = topPos + 16;
        int viewportBottom = topPos + 19 + AllGuiTextures.STOCK_KEEPER_CATEGORY.getHeight() * slices;

        var pose = graphics.pose();
        graphics.enableScissor(leftPos + 3, viewportTop, leftPos + 187, viewportBottom);
        for (int index = 0; index < entries.size(); index++) {
            pose.pushPose();
            pose.translate(0, scrollOffset, 0);
            int x = leftPos + 7;
            int y = topPos + 25 + index * 20;
            AllGuiTextures.STOCK_KEEPER_CATEGORY_ENTRY.render(graphics, x, y);
            if (index > 0) {
                AllGuiTextures.STOCK_KEEPER_CATEGORY_UP.render(graphics, x + 172, y + 1);
            }
            if (index < entries.size() - 1) {
                AllGuiTextures.STOCK_KEEPER_CATEGORY_DOWN.render(graphics, x + 172, y + 10);
            }
            ItemStack icon = entries.get(index).icon();
            graphics.renderItem(icon.isEmpty()
                    ? new ItemStack(AllVaults.WAREHOUSE_STATION_ITEM.get()) : icon,
                x + 14, y + 1);
            Entry entry = entries.get(index);
            graphics.drawString(font, entry.address(), x + 35, y + 5,
                entry.conflicts().isEmpty() ? 0x656565 : 0xC03030, false);
            pose.popPose();
        }
        graphics.disableScissor();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (editing >= 0) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        int max = Math.max(0, 40 - (3 + AllGuiTextures.STOCK_KEEPER_CATEGORY.getHeight() * 4)
            + entries.size() * 20 + 24);
        float target = scroll.getChaseTarget() - (float) (scrollY * 12);
        scroll.chase(Math.max(0, Math.min(max, target)), 0.7f, Chaser.EXP);
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        scroll.tickChaser();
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
        if (x < 0 || x >= 160 || y < 0 || y >= 80) {
            return -1;
        }
        int localY = (int) (y + scroll.getValue(0));
        int index = localY / 20;
        if (index < 0 || index >= entries.size() || localY % 20 >= 18) {
            return -1;
        }
        return index;
    }

    private void renderCardTooltip(GuiGraphics graphics, Entry entry, int mouseX, int mouseY) {
        List<Component> tooltip = new ArrayList<>();
        if (!entry.conflicts().isEmpty()) {
            tooltip.add(Component.translatable("create_vault_logistics.gui.conflict")
                .withStyle(ChatFormatting.RED));
            for (InboundNetwork.ConflictReason reason : entry.conflicts()) {
                tooltip.add(Component.translatable(reason.translationKey())
                    .withStyle(ChatFormatting.RED));
            }
        }
        tooltip.add(Component.translatable("create_vault_logistics.gui.filter")
            .withStyle(ChatFormatting.GRAY));
        if (entry.filter().isEmpty()) {
            tooltip.add(Component.translatable("create_vault_logistics.gui.filter_none")
                .withStyle(ChatFormatting.DARK_GRAY));
        } else {
            tooltip.addAll(Screen.getTooltipFromItem(minecraft, entry.filter()));
        }
        tooltip.add(Component.translatable("create_vault_logistics.gui.parallel_count", entry.maxWorkers())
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
        if (x >= 0 && x < 160 && y >= 0 && y < 80) {
            int localY = (int) (y + scroll.getValue(0));
            int index = localY / 20;
            int inCard = localY % 20;
            if (index >= 0 && index < entries.size() && inCard < 18) {
                startEditing(index);
                playUiSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1, 1);
                return true;
            }
        }
        if (x >= 172 && x < 184 && y >= 0 && y < 80) {
            int localY = (int) (y + scroll.getValue(0));
            int index = localY / 20;
            int inCard = localY % 20;
            if (index >= 0 && index < entries.size()) {
                if (inCard < 10 && index > 0) {
                    Entry entry = entries.remove(index);
                    entries.add(hasShiftDown() ? 0 : index - 1, entry);
                    playUiSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1, 1);
                    return true;
                }
                if (inCard >= 10 && index < entries.size() - 1) {
                    Entry entry = entries.remove(index);
                    entries.add(hasShiftDown() ? entries.size() : index + 1, entry);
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
            entries.set(editing, new Entry(old.address(), menu.proxyInventory.getStackInSlot(0).copy(),
                workers, old.icon(), old.conflicts()));
            requestFilterSync("");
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
            String staging = stagingBox != null ? stagingBox.getValue().trim()
                : (menu.stagingAddress == null ? "" : menu.stagingAddress);
            config.putString("Staging", staging);
            PacketDistributor.sendToServer(new InboundConfigNetwork.CheckpointConfigPayload(
                menu.contentHolder.getBlockPos(), config));
        }
        super.removed();
    }
}


