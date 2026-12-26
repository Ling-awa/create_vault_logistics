package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.EnumSet;
import java.util.Set;

/**
 * Human-readable classifications for the checkpoint's last dispatch failure.
 *
 * <p>The raw lastFailure string is intentionally kept for command/log diagnostics; this
 * enum turns the known causes into localized goggle-tooltip lines and reserves entries
 * for the other failure classes that the dispatch/planner can report.
 */
public enum CheckpointFailureReason {
    ITEM_CAPACITY,
    FLUID_CAPACITY,
    GAS_CAPACITY,
    NO_VALID_TARGET,
    NO_SEND_PORT,
    SEND_QUEUE,
    SOURCE_PACKAGE,
    MIXED_PACKAGE,
    UNKNOWN;

    public String translationKey() {
        return switch (this) {
            case ITEM_CAPACITY -> "create_vault_logistics.goggles.failure.item_capacity";
            case FLUID_CAPACITY -> "create_vault_logistics.goggles.failure.fluid_capacity";
            case GAS_CAPACITY -> "create_vault_logistics.goggles.failure.gas_capacity";
            case NO_VALID_TARGET -> "create_vault_logistics.goggles.failure.no_valid_target";
            case NO_SEND_PORT -> "create_vault_logistics.goggles.failure.no_send_port";
            case SEND_QUEUE -> "create_vault_logistics.goggles.failure.send_queue";
            case SOURCE_PACKAGE -> "create_vault_logistics.goggles.failure.source_package";
            case MIXED_PACKAGE -> "create_vault_logistics.goggles.failure.mixed_package";
            case UNKNOWN -> "create_vault_logistics.goggles.failure.unknown";
        };
    }

    public static Set<CheckpointFailureReason> classify(String lastFailure) {
        if (lastFailure == null || lastFailure.isBlank()) {
            return Set.of();
        }
        Set<CheckpointFailureReason> reasons = EnumSet.noneOf(CheckpointFailureReason.class);
        String text = lastFailure.toLowerCase();
        if (text.contains("item destination rejected")) {
            reasons.add(ITEM_CAPACITY);
        }
        if (text.contains("no target capacity/filter") || text.contains("fluid package has no target")) {
            reasons.add(FLUID_CAPACITY);
        }
        if (text.contains("no gas target accepted")) {
            reasons.add(GAS_CAPACITY);
        }
        if (text.contains("item plan unavailable")) {
            reasons.add(NO_VALID_TARGET);
        }
        if (text.contains("no send ports")
            || text.contains("no gas send port")
            || text.contains("no send port for any planned address")
            || text.contains("no send port room")) {
            reasons.add(NO_SEND_PORT);
        }
        if (text.contains("enqueue failed")
            || text.contains("send port enqueue failed")) {
            reasons.add(SEND_QUEUE);
        }
        if (text.contains("could not extract")
            || text.contains("staging item handler missing")
            || text.contains("no readable resource contents")) {
            reasons.add(SOURCE_PACKAGE);
        }
        if (text.contains("mixed fluid+item package")) {
            reasons.add(MIXED_PACKAGE);
        }
        if (reasons.isEmpty()) {
            reasons.add(UNKNOWN);
        }
        return Set.copyOf(reasons);
    }
}
