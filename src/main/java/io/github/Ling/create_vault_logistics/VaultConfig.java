package io.github.Ling.create_vault_logistics;

import io.github.Ling.create_vault_logistics.vault.data.VaultTier;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Capacity knobs. Values are read when a vault block is placed, and the resulting
 * capacities are frozen in that block's NBT; changing the config later only affects
 * newly placed blocks.
 */
public final class VaultConfig {

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue GOLD_MULTIPLIER;
    public static final ModConfigSpec.IntValue DIAMOND_MULTIPLIER;
    public static final ModConfigSpec.IntValue NETHERITE_MULTIPLIER;
    public static final ModConfigSpec.IntValue COPPER_BUCKETS;
    public static final ModConfigSpec.IntValue BRASS_TYPES;
    public static final ModConfigSpec.IntValue STURDY_ITEMS;
    public static final ModConfigSpec.IntValue AIR_VOLUME_LITERS;

    static {
        BUILDER.comment("Tier multipliers. Iron is fixed at 1x; higher tiers must not be lower than the previous tier.")
            .push("tier_multipliers");
        GOLD_MULTIPLIER = BUILDER
            .comment("Gold vault multiplier (default 2). Must be >= 1.")
            .defineInRange("gold", 2, 1, Integer.MAX_VALUE);
        DIAMOND_MULTIPLIER = BUILDER
            .comment("Diamond vault multiplier (default 3). Must be >= gold.")
            .defineInRange("diamond", 3, 1, Integer.MAX_VALUE);
        NETHERITE_MULTIPLIER = BUILDER
            .comment("Netherite vault multiplier (default 5). Must be >= diamond.")
            .defineInRange("netherite", 5, 1, Integer.MAX_VALUE);
        BUILDER.pop();

        BUILDER.comment("Base capacities per iron block. Higher tiers multiply these values.")
            .push("capacities");
        COPPER_BUCKETS = BUILDER
            .comment("Copper fluid capacity per block, in buckets (1 B = 1000 mB). Default 20.")
            .defineInRange("copper_buckets", 20, 1, 1_000_000);
        BRASS_TYPES = BUILDER
            .comment("Brass item types per block. Default 1.")
            .defineInRange("brass_types", 1, 1, 1_000_000);
        STURDY_ITEMS = BUILDER
            .comment("Sturdy item budget per block. Default 400.")
            .defineInRange("sturdy_items", 400, 1, 1_000_000_000);
        AIR_VOLUME_LITERS = BUILDER
            .comment("Airtight vault volume per block, in liters. Default 80000. Actual GU capacity = volume x ambient pressure / 100000.")
            .defineInRange("air_volume_liters", 80_000, 1, 2_000_000_000);
        BUILDER.pop();
    }

    public static final ModConfigSpec SPEC = BUILDER.build();

    private VaultConfig() {
    }

    public static int multiplier(VaultTier tier) {
        return switch (tier) {
            case IRON -> 1;
            case GOLD -> get(GOLD_MULTIPLIER, 2);
            case DIAMOND -> get(DIAMOND_MULTIPLIER, 3);
            case NETHERITE -> get(NETHERITE_MULTIPLIER, 5);
        };
    }

    public static int copperCapacityMb() {
        return get(COPPER_BUCKETS, 20) * 1_000;
    }

    public static int brassTypes() {
        return get(BRASS_TYPES, 1);
    }

    public static int sturdyItems() {
        return get(STURDY_ITEMS, 400);
    }

    public static long airVolumeLiters() {
        return get(AIR_VOLUME_LITERS, 80_000);
    }

    private static int get(ModConfigSpec.IntValue value, int fallback) {
        try {
            return value.get();
        } catch (IllegalStateException notLoadedYet) {
            return fallback;
        }
    }

    /** Validates the cross-field rule that each upgrade must not shrink capacity. */
    public static void validate() {
        int gold = GOLD_MULTIPLIER.get();
        int diamond = DIAMOND_MULTIPLIER.get();
        int netherite = NETHERITE_MULTIPLIER.get();
        if (gold < 1 || diamond < gold || netherite < diamond) {
            throw new IllegalStateException(
                "Invalid vault tier multipliers: iron=1, gold=" + gold
                    + ", diamond=" + diamond + ", netherite=" + netherite
                    + "; multipliers must be positive and non-decreasing.");
        }
    }
}
