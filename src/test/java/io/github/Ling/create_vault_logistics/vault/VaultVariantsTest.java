package io.github.Ling.create_vault_logistics.vault;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import io.github.Ling.create_vault_logistics.vault.data.VaultKind;
import io.github.Ling.create_vault_logistics.vault.data.VaultTier;

import org.junit.jupiter.api.Test;

/**
 * 变体矩阵的纯数据测试（不启动世界，也不碰 Create 的配置）。
 *
 * <p>这些断言看着"只是数数"，但它们挡的是最贵的一类 bug：id 打错、矩阵漏一格、
 * 铁档原版那一格被误注册（那会直接和 {@code create:item_vault} 抢 id 或出现重复方块）。
 */
class VaultVariantsTest {

    @Test
    void coversTheMatrixWithOrientations() {
        List<String> expected = new ArrayList<>();
        for (VaultTier tier : VaultTier.values()) {
            for (VaultFunction function : VaultFunction.values()) {
                if (function == VaultFunction.AIR && !VaultVariants.airEnabled()) {
                    continue; // optional CCB compatibility
                }
                String base = tier.id() + "_" + function.id() + "_vault";
                if (tier == VaultTier.IRON && function == VaultFunction.ITEM) {
                    // 横向这一格就是 create:item_vault；竖向由我们注册。
                    expected.add(base + "_vertical");
                    continue;
                }
                expected.add(base);
                expected.add(base + "_vertical");
            }
        }

        List<String> actual = VaultVariants.ALL.stream().map(VaultVariant::id).toList();
        assertEquals(VaultVariants.airEnabled() ? 47 : 39, actual.size(),
            "every matrix cell gets horizontal+vertical except iron_item's vanilla horizontal, plus optional air");
        assertEquals(expected, actual,
            "every registered form, in tier-major -> function -> horizontal/vertical order");
        assertFalse(actual.contains("iron_item_vault"),
            "iron_item_vault is create:item_vault and must not be registered");
        assertTrue(actual.contains("iron_item_vault_vertical"),
            "the vertical iron item vault still has to exist");
    }

    @Test
    void everyVariantParsesBackFromItsId() {
        for (VaultVariant variant : VaultVariants.ALL) {
            assertEquals(variant, VaultVariants.byId(variant.id()).orElseThrow(),
                variant.id() + " must be reachable through byId");
        }
        assertTrue(VaultVariants.byId("iron_item_vault").isEmpty());
        assertTrue(VaultVariants.byId("iron_item_vault_vertical").isPresent());
        assertTrue(VaultVariants.byId("gold_item_vault").isPresent());
        assertTrue(VaultVariants.byId("not_a_vault").isEmpty());
    }

    @Test
    void idsFollowTheNamingRule() {
        for (VaultVariant variant : VaultVariants.ALL) {
            String base = variant.tier().id() + "_" + variant.function().id() + "_vault";
            assertEquals(base, variant.baseId(), variant.id());
            assertEquals(base + variant.orientation().suffix(), variant.id());
        }
    }

    @Test
    void orderIsTierMajorThenFunctionThenOrientation() {
        List<VaultTier> tiers = new ArrayList<>();
        for (VaultVariant variant : VaultVariants.ALL) {
            if (tiers.isEmpty() || tiers.get(tiers.size() - 1) != variant.tier()) {
                tiers.add(variant.tier());
            }
        }
        assertEquals(List.of(VaultTier.IRON, VaultTier.GOLD, VaultTier.DIAMOND, VaultTier.NETHERITE), tiers,
            "the creative tab walks ALL directly, so the order has to be right here");

        assertEquals(VaultVariants.IRON_ITEM_VERTICAL, VaultVariants.ALL.get(0));
        assertEquals(VaultVariants.airEnabled()
                ? "netherite_air_vault_vertical" : "netherite_sturdy_vault_vertical",
            VaultVariants.ALL.get(VaultVariants.ALL.size() - 1).id());
    }

    @Test
    void kindsFollowTheFunction() {
        for (VaultVariant variant : VaultVariants.ALL) {
            VaultKind expected = switch (variant.function()) {
                case ITEM, ANDESITE -> VaultKind.ITEM;
                case COPPER -> VaultKind.COPPER;
                case BRASS -> VaultKind.BRASS;
                case STURDY -> VaultKind.STURDY;
                case AIR -> VaultKind.GAS;
            };
            assertEquals(expected, variant.kind(), variant.id());
        }
    }

    @Test
    void onlyAndesiteGetsTheLongerAspectRatio() {
        for (VaultVariant variant : VaultVariants.ALL) {
            int expected = variant.function() == VaultFunction.ANDESITE ? 8 : 3;
            assertEquals(expected, variant.maxLengthFactor(), variant.id());
        }
    }

    @Test
    void tierMultipliersAreOneTwoThreeFive() {
        for (VaultTier tier : VaultTier.values()) {
            int expected = switch (tier) {
                case IRON -> 1;
                case GOLD -> 2;
                case DIAMOND -> 3;
                case NETHERITE -> 5;
            };
            assertEquals(expected, tier.multiplier(), tier.id());
        }
        assertEquals(VaultTier.GOLD, VaultTier.IRON.next().orElseThrow());
        assertEquals(VaultTier.DIAMOND, VaultTier.GOLD.next().orElseThrow());
        assertEquals(VaultTier.NETHERITE, VaultTier.DIAMOND.next().orElseThrow());
        assertTrue(VaultTier.NETHERITE.next().isEmpty(), "netherite is the top tier");
    }
}
