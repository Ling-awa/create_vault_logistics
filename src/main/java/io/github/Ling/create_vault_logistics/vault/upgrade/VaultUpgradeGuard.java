package io.github.Ling.create_vault_logistics.vault.upgrade;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

import net.minecraft.core.BlockPos;

/**
 * 升级套件换方块时的"静默"守卫（PLAN §7.6）：换块会触发 {@code onRemove}，
 * 正常路径会把内容掉出来并删记录，所以升级期间要跳过它。
 */
public final class VaultUpgradeGuard {

    private static final Set<BlockPos> UPGRADING = new HashSet<>();

    private VaultUpgradeGuard() {
    }

    public static void begin(Collection<BlockPos> positions) {
        UPGRADING.addAll(positions);
    }

    public static void end() {
        UPGRADING.clear();
    }

    public static boolean isUpgrading(BlockPos pos) {
        return UPGRADING.contains(pos);
    }
}
