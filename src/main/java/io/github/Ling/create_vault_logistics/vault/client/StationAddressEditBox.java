package io.github.Ling.create_vault_logistics.vault.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import org.lwjgl.glfw.GLFW;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.equipment.clipboard.ClipboardBlockEntity;
import com.simibubi.create.content.equipment.clipboard.ClipboardEntry;
import com.simibubi.create.content.trains.schedule.DestinationSuggestions;
import com.simibubi.create.foundation.gui.widget.ScrollInput;
import com.simibubi.create.foundation.utility.CreateLang;

import net.createmod.catnip.data.IntAttached;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * The station address editor, using Create's own address quick-input look and
 * behavior: a {@link DestinationSuggestions} dropdown, '#' clipboard entries,
 * nearby placed clipboard blocks, and the clipboard icon tooltip.
 *
 * <p>Unlike Create's order address, this field edits a station's persistent
 * address, so it additionally filters out addresses already used by another
 * station on the same network.
 */
public class StationAddressEditBox extends EditBox {

    private final DestinationSuggestions suggestions;
    private final Consumer<String> mainResponder;
    private final String previousValue = "=)";

    public StationAddressEditBox(Screen screen, Font font, int x, int y, int width, int height,
                                 boolean anchorToBottom, String localAddress,
                                 List<String> occupiedAddresses) {
        super(font, x, y, width, height, Component.empty());
        List<IntAttached<String>> options = collectOptions(localAddress, occupiedAddresses);
        suggestions = new DestinationSuggestions(
            Minecraft.getInstance(), screen, this, font, options, anchorToBottom,
            -72 + y + (anchorToBottom ? 0 : height));
        suggestions.setAllowSuggestions(true);
        suggestions.updateCommandInfo();
        mainResponder = value -> {
            if (!value.equals(previousValue)) {
                suggestions.updateCommandInfo();
            }
        };
        setResponder(mainResponder);
        setBordered(false);
        setFocused(false);
        mouseClicked(0, 0, 0);
        setMaxLength(64);
    }

    private static List<IntAttached<String>> collectOptions(String localAddress,
                                                            List<String> occupiedAddresses) {
        List<IntAttached<String>> options = new ArrayList<>();
        Set<String> alreadyAdded = new HashSet<>();
        if (localAddress != null && !localAddress.isBlank()) {
            options.add(IntAttached.with(-1, localAddress.trim()));
            alreadyAdded.add(localAddress.trim());
        }

        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null || minecraft.level == null) {
            return options;
        }
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            appendAddresses(options, alreadyAdded, player.getInventory().getItem(slot),
                occupiedAddresses);
        }
        appendAddresses(options, alreadyAdded, player.getOffhandItem(), occupiedAddresses);

        // Create's helper also advertises clipboard blocks in the world within 32 blocks.
        int chunkX = player.blockPosition().getX() >> 4;
        int chunkZ = player.blockPosition().getZ() >> 4;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                LevelChunk chunk = minecraft.level.getChunkSource()
                    .getChunk(chunkX + dx, chunkZ + dz, ChunkStatus.FULL, false);
                if (chunk == null) {
                    continue;
                }
                for (var blockEntity : chunk.getBlockEntities().values()) {
                    if (!(blockEntity instanceof ClipboardBlockEntity clipboard)
                        || clipboard.getBlockPos().distSqr(player.blockPosition()) > 32 * 32) {
                        continue;
                    }
                    appendAddresses(options, alreadyAdded, clipboard.components(),
                        occupiedAddresses);
                }
            }
        }
        return options;
    }

    private static void appendAddresses(List<IntAttached<String>> options, Set<String> alreadyAdded,
                                        ItemStack item, List<String> occupiedAddresses) {
        if (item == null || item.isEmpty() || !AllBlocks.CLIPBOARD.isIn(item)) {
            return;
        }
        appendAddresses(options, alreadyAdded, item.getComponents(), occupiedAddresses);
    }

    private static void appendAddresses(List<IntAttached<String>> options, Set<String> alreadyAdded,
                                        DataComponentMap components, List<String> occupiedAddresses) {
        for (List<ClipboardEntry> page : ClipboardEntry.readAll(components)) {
            for (ClipboardEntry entry : page) {
                if (entry.checked || entry.text == null) {
                    continue;
                }
                String text = entry.text.getString();
                if (!text.startsWith("#") || text.length() == 1) {
                    continue;
                }
                String address = text.substring(1).trim();
                if (address.isBlank()
                    || (occupiedAddresses != null && occupiedAddresses.contains(address))
                    || !alreadyAdded.add(address)) {
                    continue;
                }
                options.add(IntAttached.withZero(address));
            }
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (suggestions.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        if (isFocused() && keyCode == GLFW.GLFW_KEY_ENTER) {
            setFocused(false);
            moveCursorToEnd(false);
            mouseClicked(0, 0, 0);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (suggestions.mouseScrolled(Mth.clamp(scrollY, -1.0D, 1.0D))) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && isMouseOver(mouseX, mouseY)) {
            setValue("");
            return true;
        }

        boolean wasFocused = isFocused();
        if (super.mouseClicked(mouseX, mouseY, button)) {
            if (!wasFocused) {
                setHighlightPos(0);
                setCursorPosition(getValue().length());
            }
            return true;
        }
        return suggestions.mouseClicked((int) mouseX, (int) mouseY, button);
    }

    @Override
    public void setValue(String text) {
        setHighlightPos(0);
        super.setValue(text);
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderWidget(graphics, mouseX, mouseY, partialTick);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 500);
        suggestions.render(graphics, mouseX, mouseY);
        graphics.pose().popPose();

        if (!suggestions.isEmpty()) {
            return;
        }
        int itemX = getX() + width + 4;
        int itemY = getY() - 4;
        graphics.renderItem(AllBlocks.CLIPBOARD.asStack(), itemX, itemY);
        if (mouseX >= itemX && mouseX < itemX + 16 && mouseY >= itemY && mouseY < itemY + 16) {
            List<Component> tip = List.of(
                CreateLang.translate("gui.address_box.clipboard_tip")
                    .color(ScrollInput.HEADER_RGB).component(),
                CreateLang.translate("gui.address_box.clipboard_tip_1")
                    .style(ChatFormatting.GRAY).component(),
                CreateLang.translate("gui.address_box.clipboard_tip_2")
                    .style(ChatFormatting.GRAY).component(),
                CreateLang.translate("gui.address_box.clipboard_tip_3")
                    .style(ChatFormatting.GRAY).component(),
                CreateLang.translate("gui.address_box.clipboard_tip_4")
                    .style(ChatFormatting.DARK_GRAY).component());
            graphics.renderComponentTooltip(Minecraft.getInstance().font, tip, mouseX, mouseY);
        }
    }

    @Override
    public void setResponder(Consumer<String> responder) {
        super.setResponder(responder == mainResponder ? mainResponder : mainResponder.andThen(responder));
    }

    public void tick() {
        if (!isFocused()) {
            suggestions.hide();
        }
        suggestions.tick();
    }
}
