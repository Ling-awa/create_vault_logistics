package io.github.Ling.create_vault_logistics.vault.compat.display;

/**
 * Slot-based occupancy view used by the stockpile switch integration.
 *
 * <p>Unlike {@code ThresholdSwitchObservable}, this reports physical slot usage:
 * occupied item slots, occupied fluid/gas tanks, or brass type slots.
 */
public interface VaultSlotOccupancy {

    int getSlotCurrentValue();

    int getSlotMaxValue();
}
