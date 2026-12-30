package io.github.Ling.create_vault_logistics.vault.blockentity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.Ling.create_vault_logistics.vault.VaultVariant;
import io.github.Ling.create_vault_logistics.vault.block.VaultBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 保险库自己的多方块分区器（替代 Create 的 {@code ConnectivityHandler} 重排）。
 *
 * <p>为什么不用 Create 的：{@code ConnectivityHandler.formMulti} 是"从每个部件出发、
 * 能长多长算多长"的贪心，且带有增量状态（部件可能已经属于某个成型体）。当一块 3×3×24 被挖掉一列后，
 * 余下的 1 宽长条会输给已经成型的邻居，最后散成一个个单方块——用户 2026-12-04 实测到的
 * "很奇怪的重新组合"就是这个。
 *
 * <p>这里的语义是明确的两段式：<b>先把整个连通块切成尽可能大的长方体（先比体积，再比截面），
 * 再对剩余格子重复</b>。3×3×24 被挖掉一列 4 格后的期望结果是
 * {@code 3×3×20 + 2×2×4 + 4×(1×1×4)}，本类就是按这个规则切的。
 *
 * <p>只处理规则：宽 ≤ 3、长 ≤ 宽 × 变体长宽比（安山合金 8，其余 3）；横向沿 X/Z，竖向沿 Y。
 */
public final class VaultMultiblockPartitioner {

    private static final int MAX_WIDTH = 3;
    private static final Direction[] NEIGHBOURS = {
        Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST
    };

    private VaultMultiblockPartitioner() {
    }

    /** 从任意一个部件出发，重排它所在的整个连通块。 */
    public static void reform(ServerLevel level, BlockPos start) {
        if (!(level.getBlockEntity(start) instanceof VaultBlockEntity startBe)) {
            return;
        }
        Block block = startBe.getBlockState().getBlock();
        VaultVariant variant = startBe.variant();
        Axis axis = io.github.Ling.create_vault_logistics.vault.block.VaultBlock.axisOf(startBe.getBlockState());
        if (axis == null) {
            return;
        }
        Set<BlockPos> component = collect(level, start, block, axis);
        if (component.isEmpty()) {
            return;
        }

        List<Prism> prisms = partition(component, variant, axis);
        io.github.Ling.create_vault_logistics.CreateVaultLogistics.LOGGER.debug(
            "[partition] start={} component={} prisms={}", start, component.size(),
            prisms.stream().map(p -> "w" + p.width() + "xl" + p.length() + "@" + p.corner()).toList()
        );
        for (Prism prism : prisms) {
            apply(level, prism);
        }
    }

    /** 6 邻接 BFS，收集同一方块的所有部件。 */
    private static Set<BlockPos> collect(ServerLevel level, BlockPos start, Block block, Axis axis) {
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start);
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            for (Direction direction : NEIGHBOURS) {
                BlockPos next = pos.relative(direction);
                if (seen.contains(next)) {
                    continue;
                }
                BlockState state = level.getBlockState(next);
                if (state.getBlock() != block
                    || io.github.Ling.create_vault_logistics.vault.block.VaultBlock.axisOf(state) != axis) {
                    continue;
                }
                if (!(level.getBlockEntity(next) instanceof VaultBlockEntity)) {
                    continue;
                }
                seen.add(next);
                queue.add(next);
            }
        }
        return seen;
    }

    private static List<Prism> partition(Set<BlockPos> component, VaultVariant variant, Axis axis) {
        Set<BlockPos> remaining = new HashSet<>(component);
        List<Prism> prisms = new ArrayList<>();
        while (!remaining.isEmpty()) {
            Prism best = null;
            for (BlockPos corner : remaining) {
                for (int width = 1; width <= MAX_WIDTH; width++) {
                    Prism candidate = grow(corner, axis, width, remaining, variant);
                    if (candidate != null && (best == null || candidate.isBetterThan(best))) {
                        best = candidate;
                    }
                }
            }
            if (best == null) {
                // 兜底：理论上不会发生（每个格子自己至少能当 1×1×1）。
                BlockPos seed = remaining.iterator().next();
                best = new Prism(seed, axis, 1, 1, List.of(seed));
            }
            remaining.removeAll(best.cells());
            prisms.add(best);
        }
        return prisms;
    }

    /** 从 corner 沿 +axis 尽量长，遇到缺口就停；第一层就不完整则返回 null。 */
    private static Prism grow(BlockPos corner, Axis axis, int width, Set<BlockPos> remaining,
                              VaultVariant variant) {
        int maxLength = width * variant.maxLengthFactor();
        List<BlockPos> cells = new ArrayList<>();
        int length = 0;
        for (int step = 0; step < maxLength; step++) {
            List<BlockPos> slice = new ArrayList<>(width * width);
            for (int a = 0; a < width; a++) {
                for (int b = 0; b < width; b++) {
                    BlockPos pos = VaultBlock.partPosition(corner, axis, step, a, b);
                    if (!remaining.contains(pos)) {
                        if (step == 0) {
                            return null;
                        }
                        return new Prism(corner, axis, width, length, List.copyOf(cells));
                    }
                    slice.add(pos);
                }
            }
            cells.addAll(slice);
            length++;
        }
        return new Prism(corner, axis, width, length, List.copyOf(cells));
    }

    private static void apply(ServerLevel level, Prism prism) {
        BlockPos controllerPos = prism.corner();
        for (BlockPos pos : prism.cells()) {
            if (!(level.getBlockEntity(pos) instanceof VaultBlockEntity part)) {
                continue;
            }
            part.preventConnectivityUpdate();
            part.setController(controllerPos);
            part.setWidth(prism.width());
            part.setHeight(prism.length());
            part.notifyMultiUpdated();
        }
    }

    /** 一个长方体分区。{@code cells} 预先算好，避免 apply 时再推坐标。 */
    public record Prism(BlockPos corner, Axis axis, int width, int length, List<BlockPos> cells) {

        public int volume() {
            return width * width * length;
        }

        /**
         * 用户 2026-12-04 定：**任何时候都以截面最大优先**——3×3 的短残段永远优先于 2×2 的长段，
         * 同截面下再比长度。这样玩家往上加方块时，截面不会被"降级"成更细的长条。
         *
         * <p>同截面同长度时再比角点坐标，否则 6×3×3 这种"两个 3×3 并排"的连通块
         * 可能选中 x=1..3 这种错位长方体，剩下 1 宽/2 宽的碎条（截图里的拼接墙）。
         * 固定取坐标最小的角点，两个 3×3 就会干净地分成 x=0..2 和 x=3..5。
         */
        boolean isBetterThan(Prism other) {
            if (width != other.width) {
                return width > other.width;
            }
            if (length != other.length) {
                return length > other.length;
            }
            return corner.compareTo(other.corner) < 0;
        }
    }
}
