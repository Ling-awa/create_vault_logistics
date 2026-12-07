package io.github.Ling.create_vault_logistics.vault.warehouse;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.simibubi.create.content.kinetics.chainConveyor.ChainConveyorBlockEntity;
import com.simibubi.create.content.kinetics.chainConveyor.ChainConveyorPackage;
import com.simibubi.create.content.logistics.box.PackageItem;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 已加载锁链传送带的运行时索引。
 *
 * <p>锁链包裹只在区块加载时可读；这里不持久化任何包裹，只保存“哪些链式传送带当前活着”。
 * 真正的在途账本以后用 transfer_id 关联；此处提供当前可观测包裹给对账/调试命令。
 *
 * <p>同一包裹可能同时出现在两端传送带的 travelling 列表里，因此按 {@code netId} 去重。
 */
public final class ChainPackageIndex {

    private static final Map<ResourceKey<Level>, Set<ChainConveyorBlockEntity>> LIVE = new HashMap<>();

    private ChainPackageIndex() {
    }

    public static void register(ChainConveyorBlockEntity conveyor) {
        if (!(conveyor.getLevel() instanceof ServerLevel level) || conveyor.isRemoved()) {
            return;
        }
        LIVE.computeIfAbsent(level.dimension(), ignored -> new HashSet<>()).add(conveyor);
    }

    public static void unregister(ChainConveyorBlockEntity conveyor) {
        if (conveyor.getLevel() instanceof ServerLevel level) {
            remove(level.dimension(), conveyor);
            return;
        }
        for (Set<ChainConveyorBlockEntity> conveyors : LIVE.values()) {
            conveyors.remove(conveyor);
        }
    }

    private static void remove(ResourceKey<Level> dimension, ChainConveyorBlockEntity conveyor) {
        Set<ChainConveyorBlockEntity> conveyors = LIVE.get(dimension);
        if (conveyors == null) {
            return;
        }
        conveyors.remove(conveyor);
        if (conveyors.isEmpty()) {
            LIVE.remove(dimension);
        }
    }

    /** 当前已加载锁链上的包裹；每个 netId 只返回一次。 */
    public static List<PackageInfo> packages(ServerLevel level) {
        Map<Integer, PackageInfo> unique = new LinkedHashMap<>();
        Set<ChainConveyorBlockEntity> conveyors = LIVE.get(level.dimension());
        if (conveyors == null || conveyors.isEmpty()) {
            return List.of();
        }
        for (ChainConveyorBlockEntity conveyor : new ArrayList<>(conveyors)) {
            if (conveyor.isRemoved() || conveyor.getLevel() != level) {
                continue;
            }
            for (ChainConveyorPackage box : conveyor.getLoopingPackages()) {
                add(unique, conveyor, box);
            }
            for (List<ChainConveyorPackage> list : conveyor.getTravellingPackages().values()) {
                for (ChainConveyorPackage box : list) {
                    add(unique, conveyor, box);
                }
            }
        }
        return List.copyOf(unique.values());
    }

    private static void add(Map<Integer, PackageInfo> unique, ChainConveyorBlockEntity conveyor,
                            ChainConveyorPackage box) {
        if (box == null || box.item == null || box.item.isEmpty() || unique.containsKey(box.netId)) {
            return;
        }
        unique.put(box.netId, new PackageInfo(
            box.netId, box.item.copy(), conveyor.getBlockPos(),
            PackageItem.isPackage(box.item) ? PackageItem.getAddress(box.item) : ""));
    }

    public static void clearAll() {
        LIVE.clear();
    }

    public record PackageInfo(int netId, ItemStack box, BlockPos conveyorPos, String address) {
    }
}
