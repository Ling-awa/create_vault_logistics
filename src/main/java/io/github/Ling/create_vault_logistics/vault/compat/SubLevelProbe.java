package io.github.Ling.create_vault_logistics.vault.compat;

import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** 由 {@link VaultSubLevelCompat} 在确认 Sable 存在后动态加载的实现（隔离 Sable 类型）。 */
public interface SubLevelProbe {

    boolean isSubLevel(ServerLevel level, BlockPos pos);

    /** 坐标是否落在 Sable 的 plot 网格里（不要求 plot 还活着）。 */
    boolean isPlotPosition(ServerLevel level, BlockPos pos);

    /** 该坐标所属 SubLevel 的 UUID；不在物理结构里返回 null。复制出来的 SubLevel 会得到新 UUID。 */
    UUID subLevelId(ServerLevel level, BlockPos pos);

    /** 指定 UUID 的 SubLevel 是否还活着；用来区分"从物理结构搬出来"和"复制件的 NBT 被粘贴"。 */
    boolean isSubLevelAlive(ServerLevel level, UUID subLevelId);
}
