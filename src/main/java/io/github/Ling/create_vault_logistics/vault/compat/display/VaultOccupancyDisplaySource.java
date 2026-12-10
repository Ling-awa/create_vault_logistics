package io.github.Ling.create_vault_logistics.vault.compat.display;

import java.util.List;

import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.source.PercentOrProgressBarDisplaySource;
import com.simibubi.create.content.redstone.thresholdSwitch.ThresholdSwitchBlockEntity;
import com.simibubi.create.foundation.gui.ModularGuiLineBuilder;

import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * "Slot occupancy" companion to Create's original "Container Fill Level".
 *
 * <p>The value is cached on the threshold switch by
 * {@code ThresholdSwitchSlotCacheMixin}, exactly like Create's own fill-level source
 * uses cached values from the switch. The display source never dereferences the
 * monitored block, so removing the target cannot crash it.
 */
public class VaultOccupancyDisplaySource extends PercentOrProgressBarDisplaySource {

    @Override
    protected Float getProgress(DisplayLinkContext context) {
        if (!(context.getSourceBlockEntity() instanceof ThresholdSwitchBlockEntity threshold)) {
            return null;
        }
        if (!(threshold instanceof VaultSlotOccupancyView view)) {
            return null;
        }
        int current = view.cvSlotCurrent();
        int max = view.cvSlotMax();
        if (max <= 0) {
            // No container / no slots: report 0% instead of clearing the display.
            return 0.0F;
        }
        return Math.max(0, Math.min(1, (float) current / max));
    }

    @Override
    protected boolean progressBarActive(DisplayLinkContext context) {
        return context.sourceConfig().getInt("Mode") != 0;
    }

    @Override
    protected String getTranslationKey() {
        return "slot_occupancy";
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void initConfigurationWidgets(DisplayLinkContext context,
                                         ModularGuiLineBuilder builder,
                                         boolean isFirstLine) {
        super.initConfigurationWidgets(context, builder, isFirstLine);
        if (isFirstLine) {
            return;
        }
        builder.addSelectionScrollInput(0, 120, (input, label) ->
            input.forOptions(List.of(
                    Component.translatable(
                        "create_vault_logistics.display_source.slot_occupancy.percent"),
                    Component.translatable(
                        "create_vault_logistics.display_source.slot_occupancy.progress_bar")))
                .titled(Component.translatable(
                    "create_vault_logistics.display_source.slot_occupancy.display")),
            "Mode");
    }

    @Override
    protected boolean allowsLabeling(DisplayLinkContext context) {
        return true;
    }

    @Override
    public int getPassiveRefreshTicks() {
        return 20;
    }

    @Override
    public boolean shouldPassiveReset() {
        return false;
    }
}
