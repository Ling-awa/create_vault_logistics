package io.github.Ling.create_vault_logistics.vault.compat;

import java.util.UUID;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/**
 * Sable 直连实现。**只有在 {@code ModList.isLoaded("sable")} 为真时才会被加载**，
 * 所以 Sable 不在时不会触发任何类解析（PLAN §10.17）。
 */
public final class SableSubLevelProbe implements SubLevelProbe {

    @Override
    public boolean isPlotPosition(ServerLevel level, BlockPos pos) {
        SubLevelContainer container = SubLevelContainer.getContainer(level);
        return container != null && container.inBounds(pos);
    }

    @Override
    public UUID subLevelId(ServerLevel level, BlockPos pos) {
        SubLevelContainer container = SubLevelContainer.getContainer(level);
        if (container == null || !container.inBounds(pos)) {
            return null;
        }
        LevelPlot plot = container.getPlot(new ChunkPos(pos));
        if (plot == null) {
            return null;
        }
        SubLevel subLevel = plot.getSubLevel();
        return subLevel == null || subLevel.isRemoved() ? null : subLevel.getUniqueId();
    }

    @Override
    public boolean isSubLevelAlive(ServerLevel level, UUID subLevelId) {
        SubLevelContainer container = SubLevelContainer.getContainer(level);
        if (container == null) {
            return false;
        }
        for (SubLevel subLevel : container.getAllSubLevels()) {
            if (subLevelId.equals(subLevel.getUniqueId())) {
                return !subLevel.isRemoved();
            }
        }
        return false;
    }

    @Override
    public boolean isSubLevel(ServerLevel level, BlockPos pos) {
        return subLevelId(level, pos) != null;
    }
}
