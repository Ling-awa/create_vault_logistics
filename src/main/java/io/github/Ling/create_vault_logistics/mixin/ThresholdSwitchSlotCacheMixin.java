package io.github.Ling.create_vault_logistics.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.simibubi.create.content.redstone.thresholdSwitch.ThresholdSwitchBlock;
import com.simibubi.create.content.redstone.thresholdSwitch.ThresholdSwitchBlockEntity;

import io.github.Ling.create_vault_logistics.vault.compat.display.SlotOccupancy;
import io.github.Ling.create_vault_logistics.vault.compat.display.VaultSlotOccupancyView;

import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Caches the target's slot occupancy on the threshold switch itself.
 *
 * <p>Create's own Fill Level source reads cached fields from the switch and never
 * dereferences the monitored block while the Display Link ticks. Doing the same here
 * means a removed/unloaded target simply clears the cached value instead of producing
 * an NPE in the display source.
 */
@Mixin(ThresholdSwitchBlockEntity.class)
public abstract class ThresholdSwitchSlotCacheMixin implements VaultSlotOccupancyView {

    @Unique
    private int cvSlotCurrent;
    @Unique
    private int cvSlotMax;

    @Inject(method = "updateCurrentLevel", at = @At("TAIL"))
    private void cvCacheSlotOccupancy(CallbackInfo ci) {
        ThresholdSwitchBlockEntity self = (ThresholdSwitchBlockEntity) (Object) this;
        if (self.getLevel() == null) {
            cvSlotCurrent = 0;
            cvSlotMax = 0;
            return;
        }
        BlockEntity target = self.getLevel().getBlockEntity(
            self.getBlockPos().relative(
                ThresholdSwitchBlock.getTargetDirection(self.getBlockState())));
        int[] occupancy = SlotOccupancy.of(self.getLevel(), target);
        cvSlotCurrent = occupancy[0];
        cvSlotMax = occupancy[1];
    }

    @Override
    public int cvSlotCurrent() {
        return cvSlotCurrent;
    }

    @Override
    public int cvSlotMax() {
        return cvSlotMax;
    }
}
