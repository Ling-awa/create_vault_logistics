package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import io.github.Ling.create_vault_logistics.vault.capacity.CapacitySnapshot;
import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 入库计划的纯计算部分：不读方块、不生成包裹，只把"物品列表 + 仓库候选"变成
 * "地址 -> 包裹内容"。
 *
 * <p>排序规则（用户口径）：
 * <pre>
 * filter 接受
 * -> 有容量
 * -> 已有同 item+components（同类亲和）
 * -> priority 大
 * -> order 小（地址列表顺序）
 * -> 剩余容量大
 * </pre>
 */
public final class ShipmentPlanner {

    /** 一个 Create 包裹最多 9 格。 */
    public static final int PACKAGE_SLOTS = 9;

    private ShipmentPlanner() {
    }

    public static ShipmentPlan plan(Level level, List<ItemStack> incoming,
                                    List<WarehouseCandidate> candidates) {
        return plan(level, incoming, candidates, stack -> null);
    }

    /**
     * @param preferredTarget preallocated destination for an item, if any. The target is
     *                        tried first but still has to pass the normal filter/capacity
     *                        checks, so a stale preallocation cannot force an illegal move.
     */
    public static ShipmentPlan plan(Level level, List<ItemStack> incoming,
                                    List<WarehouseCandidate> candidates,
                                    Function<ItemStack, String> preferredTarget) {
        Map<String, List<Accepted>> accepted = new LinkedHashMap<>();
        List<ItemStack> unassigned = new ArrayList<>();

        for (ItemStack original : incoming) {
            if (original.isEmpty()) {
                continue;
            }
            String forcedTarget = original.get(AllVaults.REBALANCE_TARGET.get());
            boolean preReserved = forcedTarget != null && !forcedTarget.isBlank();
            ItemStack clean = original.copy();
            clean.remove(AllVaults.REBALANCE_TARGET.get());
            ItemStack remaining = clean.copy();
            List<WarehouseCandidate> candidatesForStack = sortCandidates(level, remaining, candidates);
            if (forcedTarget != null && !forcedTarget.isBlank()) {
                String target = forcedTarget;
                candidatesForStack = candidatesForStack.stream()
                    .filter(candidate -> candidate.address().equals(target))
                    .toList();
            } else if (preferredTarget != null) {
                String preferred = preferredTarget.apply(remaining);
                if (preferred != null && !preferred.isBlank()) {
                    List<WarehouseCandidate> preferredCandidates = candidatesForStack.stream()
                        .filter(candidate -> candidate.address().equals(preferred))
                        .toList();
                    if (!preferredCandidates.isEmpty()) {
                        candidatesForStack = preferredCandidates;
                    }
                }
            }
            for (WarehouseCandidate candidate : candidatesForStack) {
                if (remaining.isEmpty()) {
                    break;
                }
                long free = candidate.capacity().freeFor(remaining);
                if (free <= 0) {
                    continue;
                }
                int toInsert = (int) Math.min(remaining.getCount(), free);
                long acceptedCount = candidate.capacity().insert(remaining.copyWithCount(toInsert));
                if (acceptedCount <= 0) {
                    continue;
                }
                accepted.computeIfAbsent(candidate.address(), ignored -> new ArrayList<>())
                    .add(new Accepted(remaining.copyWithCount((int) acceptedCount), preReserved));
                remaining.shrink((int) acceptedCount);
            }
            if (!remaining.isEmpty()) {
                unassigned.add(remaining);
            }
        }

        Map<String, List<ShipmentPlan.PackagePlan>> packages = new LinkedHashMap<>();
        for (Map.Entry<String, List<Accepted>> entry : accepted.entrySet()) {
            packages.put(entry.getKey(), pack(entry.getKey(), entry.getValue()));
        }
        return new ShipmentPlan(packages, List.copyOf(unassigned));
    }

    /** One accepted slice plus whether the source package already reserved its target. */
    private record Accepted(ItemStack stack, boolean preReserved) {
    }

    /** 按 64 分堆，再按每包 9 格切包。 */
    private static List<ShipmentPlan.PackagePlan> pack(String address, List<Accepted> accepted) {
        record Chunk(ItemStack stack, boolean preReserved) {
        }
        List<Chunk> flat = new ArrayList<>();
        for (Accepted entry : accepted) {
            ItemStack stack = entry.stack();
            int remaining = stack.getCount();
            int max = Math.max(1, stack.getMaxStackSize());
            while (remaining > 0) {
                int count = Math.min(remaining, max);
                flat.add(new Chunk(stack.copyWithCount(count), entry.preReserved()));
                remaining -= count;
            }
        }

        List<ShipmentPlan.PackagePlan> packages = new ArrayList<>();
        for (int start = 0; start < flat.size(); start += PACKAGE_SLOTS) {
            int end = Math.min(start + PACKAGE_SLOTS, flat.size());
            List<ItemStack> contents = new ArrayList<>(end - start);
            List<ItemStack> unreserved = new ArrayList<>();
            for (int i = start; i < end; i++) {
                Chunk chunk = flat.get(i);
                contents.add(chunk.stack());
                if (!chunk.preReserved()) {
                    unreserved.add(chunk.stack());
                }
            }
            packages.add(new ShipmentPlan.PackagePlan(
                address, List.copyOf(contents), List.copyOf(unreserved)));
        }
        return packages;
    }

    /** 按用户规则排序候选（仅供 UI/调试显示，真正的分配仍按同一比较器）。 */
    public static List<WarehouseCandidate> sortCandidates(Level level, ItemStack stack,
                                                          List<WarehouseCandidate> candidates) {
        List<WarehouseCandidate> filtered = new ArrayList<>();
        List<WarehouseCandidate> unfiltered = new ArrayList<>();
        for (WarehouseCandidate candidate : candidates) {
            if (candidate.capacity().freeFor(stack) <= 0) {
                continue;
            }
            if (candidate.hasFilter()) {
                if (candidate.accepts(level, stack)) {
                    filtered.add(candidate);
                }
            } else {
                unfiltered.add(candidate);
            }
        }
        Comparator<WarehouseCandidate> comparator = affinityThenPriority(stack);
        filtered.sort(comparator);
        unfiltered.sort(comparator);
        filtered.addAll(unfiltered);
        return filtered;
    }

    /** 有过滤的组优先；组内先看已有同类物品，再看优先级/顺序。 */
    private static Comparator<WarehouseCandidate> affinityThenPriority(ItemStack stack) {
        return Comparator
            .comparingInt((WarehouseCandidate candidate) -> candidate.hasItem(stack) ? 0 : 1)
            .thenComparing(Comparator.comparingInt(WarehouseCandidate::priority).reversed())
            .thenComparingInt(WarehouseCandidate::order)
            .thenComparing((candidate) -> -candidate.capacity().freeFor(stack));
    }

}
