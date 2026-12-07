package io.github.Ling.create_vault_logistics.vault.compat;

import java.util.UUID;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

/**
 * Sable（Create: Aeronautics 的物理结构引擎）软兼容入口（PLAN §10.17）。
 *
 * <p>Sable 把方块搬进"子层级（SubLevel）"时，会在主世界坐标空间的 plot 区域里复制方块实体 NBT
 * （{@code saveWithFullMetadata} → {@code removeBlockEntity} → 在新坐标 {@code loadWithComponents}）。
 * 复制过去的方块实体 {@code worldPosition} 是 plot 坐标、{@code level} 仍是主世界 ServerLevel；
 * 如果按普通认领逻辑走，它会**接管**记录并把 owner 改写成 plot 坐标。等方块化回主世界时，
 * plot 坐标的区块已经不可确认（isLoaded=false），认领只能给 EMPTY_DUPLICATE——内容就丢了。
 * 所以子层级里的方块必须"只读引用"，不认领。
 *
 * <p>实现放在 {@link SableSubLevelProbe} 里、只在 Sable 存在时用反射加载，
 * 这样 Sable 不在时不会解析任何 Sable 类型。
 */
public final class VaultSubLevelCompat {

    private static final boolean SABLE_LOADED = ModList.get().isLoaded("sable");

    private static SubLevelProbe probe;
    private static boolean disabled;

    private VaultSubLevelCompat() {
    }

    public static boolean isSableLoaded() {
        return SABLE_LOADED;
    }

    /** 自检用：强制某个坐标被当作"物理结构里"，验证认领分支（§10.17）。 */
    public static void setProbeForTesting(SubLevelProbe testProbe) {
        probe = testProbe;
        disabled = false;
    }

    public static void resetProbeForTesting() {
        probe = null;
        disabled = false;
    }

    public static boolean isSubLevel(Level level, BlockPos pos) {
        return probe(level, pos, false);
    }

    /** 坐标是否在 plot 网格里（不要求 SubLevel 还活着）；用于"从子层级回主世界"的 owner 判定。 */
    public static boolean isPlotPosition(Level level, BlockPos pos) {
        return probe(level, pos, true);
    }

    /** 当前坐标所属 SubLevel 的 UUID；复制出来的物理结构会拿到新 UUID。 */
    public static UUID subLevelId(Level level, BlockPos pos) {
        if (disabled || !(level instanceof ServerLevel serverLevel)) {
            return null;
        }
        if (probe == null && !SABLE_LOADED) {
            return null;
        }
        if (!ensureProbe()) {
            return null;
        }
        try {
            return probe.subLevelId(serverLevel, pos);
        } catch (Throwable failure) {
            disabled = true;
            CreateVaultLogistics.LOGGER.warn(
                "[vv] Sable sub-level probe disabled after a failure: {}", failure.toString());
            return null;
        }
    }

    /** 指定 UUID 的 SubLevel 是否还活着；用来区分物理结构搬出和复制件粘贴。 */
    public static boolean isSubLevelAlive(Level level, UUID subLevelId) {
        if (subLevelId == null || disabled || !(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        if (probe == null && !SABLE_LOADED) {
            return false;
        }
        if (!ensureProbe()) {
            return false;
        }
        try {
            return probe.isSubLevelAlive(serverLevel, subLevelId);
        } catch (Throwable failure) {
            disabled = true;
            CreateVaultLogistics.LOGGER.warn(
                "[vv] Sable sub-level probe disabled after a failure: {}", failure.toString());
            return false;
        }
    }

    private static boolean probe(Level level, BlockPos pos, boolean plotOnly) {
        if (disabled || !(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        if (probe == null && !SABLE_LOADED) {
            return false;
        }
        if (!ensureProbe()) {
            return false;
        }
        try {
            return plotOnly
                ? probe.isPlotPosition(serverLevel, pos)
                : probe.isSubLevel(serverLevel, pos);
        } catch (Throwable failure) {
            disabled = true;
            CreateVaultLogistics.LOGGER.warn(
                "[vv] Sable sub-level probe disabled after a failure: {}", failure.toString());
            return false;
        }
    }

    private static boolean ensureProbe() {
        if (probe != null) {
            return true;
        }
        try {
            probe = (SubLevelProbe) Class.forName(
                    "io.github.Ling.create_vault_logistics.vault.compat.SableSubLevelProbe")
                .getDeclaredConstructor()
                .newInstance();
            return true;
        } catch (ReflectiveOperationException | LinkageError failure) {
            disabled = true;
            CreateVaultLogistics.LOGGER.warn(
                "[vv] Sable sub-level probe disabled (cannot load Sable API): {}", failure.toString());
            return false;
        }
    }
}
