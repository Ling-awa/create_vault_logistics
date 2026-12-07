package io.github.Ling.create_varied_vaults.vault.warehouse;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.Ling.create_varied_vaults.vault.capacity.CapacitySnapshot;
import io.github.Ling.create_varied_vaults.vault.inbound.CheckpointAddressSettings;
import io.github.Ling.create_varied_vaults.vault.inbound.InboundCheckpointBlockEntity;
import io.github.Ling.create_varied_vaults.vault.inbound.InboundNetwork;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseStationBlockEntity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/**
 * 同类归并的批量规划器。
 *
 * <p>先一次性算出“哪些源仓库的哪些物品要进哪个目标仓库”，再按目标容量分配，最后按
 * 源+目标打包成最多 9 格的包裹。执行器只负责把这些预计算好的包裹发出去。
 *
 * <p>目标必须已经拥有该物品且过滤接受；目标优先选择**已拥有该物品最多**的仓库，
 * 数量相同才看优先级/顺序。源仓库自己的过滤是否接受不影响它作为源。
 * 因此 A 有 200 个木板但过滤拒绝木板、B 有 1 个木板且接受木板时，目标仍是 B，A 会被搬走。
 */
public final class ConsolidationPlanner {

    private ConsolidationPlanner() {
    }

    public static Plan plan(ServerLevel level, InboundCheckpointBlockEntity checkpoint) {
        Map<String, AddressStock> byAddress = new LinkedHashMap<>();
        for (String address : checkpoint.addresses()) {
            WarehouseStationBlockEntity station =
                InboundNetwork.station(level, checkpoint.frequency(), address);
            if (station == null) {
                continue;
            }
            CheckpointAddressSettings settings = checkpoint.addressSettings(address);
            if (!settings.enabled()) {
                continue;
            }
            WarehouseSnapshot.Builder builder = WarehouseSnapshot.builder();
            net.neoforged.neoforge.items.IItemHandler handler = station.itemHandler();
            if (handler != null) {
                for (int slot = 0; slot < handler.getSlots(); slot++) {
                    ItemStack stack = handler.getStackInSlot(slot);
                    if (!stack.isEmpty()) {
                        builder.add(stack);
                    }
                }
            } else {
                for (ItemStack stack : station.stockContents()) {
                    builder.add(stack);
                }
            }
            WarehouseSnapshot snapshot = builder.build(level.getGameTime(), 0, true);
            if (!snapshot.items().isEmpty()) {
                byAddress.put(address, new AddressStock(address, station, settings, snapshot));
            }
        }
        if (byAddress.size() < 2) {
            return Plan.EMPTY;
        }

        Map<StockKey, List<Holding>> holdingsByItem = new LinkedHashMap<>();
        for (AddressStock stock : byAddress.values()) {
            for (Map.Entry<StockKey, Long> entry : stock.snapshot().items().entrySet()) {
                if (entry.getValue() <= 0) {
                    continue;
                }
                ItemStack prototype = entry.getKey().prototype();
                holdingsByItem.computeIfAbsent(entry.getKey(), ignored -> new ArrayList<>())
                    .add(new Holding(stock, prototype, entry.getValue(),
                        stock.settings().accepts(level, prototype)));
            }
        }

        // Target capacity is shared by every item that consolidates into the same warehouse.
        Map<String, CapacitySnapshot> targetCapacities = new LinkedHashMap<>();
        Map<String, List<ItemStack>> batchesBySourceAndTarget = new LinkedHashMap<>();
        for (List<Holding> holdings : holdingsByItem.values()) {
            if (holdings.size() < 2) {
                continue;
            }
            List<Holding> targets = new ArrayList<>();
            for (Holding holding : holdings) {
                if (!holding.accepts()) {
                    continue;
                }
                CapacitySnapshot capacity = targetCapacities.computeIfAbsent(
                    holding.stock().address(),
                    ignored -> holding.stock().station().capacitySnapshot());
                if (capacity.freeFor(holding.prototype()) > 0) {
                    targets.add(holding);
                }
            }
            if (targets.isEmpty()) {
                continue;
            }
            targets.sort(targetComparator());
            Holding target = targets.get(0);
            CapacitySnapshot targetCapacity = targetCapacities.get(target.stock().address());

            List<Holding> sources = new ArrayList<>(holdings);
            sources.remove(target);
            sources.sort(sourceComparator());

            for (Holding source : sources) {
                if (source.amount() <= 0) {
                    continue;
                }
                // CapacitySnapshot.freeFor returns how many items of the passed stack fit.
                // Passing a count-1 prototype here would incorrectly report "1 free".
                int probe = (int) Math.min(source.amount(), Integer.MAX_VALUE);
                long free = targetCapacity.freeFor(source.prototype().copyWithCount(probe));
                if (free <= 0) {
                    break;
                }
                int amount = (int) Math.min(source.amount(), free);
                if (amount <= 0) {
                    continue;
                }
                long accepted = targetCapacity.insert(source.prototype().copyWithCount(amount));
                if (accepted <= 0) {
                    continue;
                }
                appendStacks(batchesBySourceAndTarget,
                    key(source.stock().address(), target.stock().address()),
                    source.prototype(), (int) accepted);
            }
        }

        List<Batch> batches = new ArrayList<>();
        for (Map.Entry<String, List<ItemStack>> entry : batchesBySourceAndTarget.entrySet()) {
            String[] parts = entry.getKey().split("\u0000", 2);
            List<ItemStack> flat = flatStacks(entry.getValue());
            for (int start = 0; start < flat.size(); start += 9) {
                int end = Math.min(start + 9, flat.size());
                batches.add(new Batch(parts[0], parts[1],
                    List.copyOf(flat.subList(start, end))));
            }
        }
        return batches.isEmpty() ? Plan.EMPTY : new Plan(List.copyOf(batches));
    }

    private static void appendStacks(Map<String, List<ItemStack>> map, String key,
                                     ItemStack prototype, int amount) {
        List<ItemStack> stacks = map.computeIfAbsent(key, ignored -> new ArrayList<>());
        int max = Math.max(1, prototype.getMaxStackSize());
        int remaining = amount;
        while (remaining > 0) {
            int count = Math.min(remaining, max);
            stacks.add(prototype.copyWithCount(count));
            remaining -= count;
        }
    }

    private static List<ItemStack> flatStacks(List<ItemStack> stacks) {
        return new ArrayList<>(stacks);
    }

    private static String key(String source, String target) {
        return source + "\u0000" + target;
    }

    private static Comparator<Holding> targetComparator() {
        // Consolidate toward the warehouse that already holds the most of this item.
        // Filters are applied before this comparator; priority/order only break ties.
        return Comparator
            .comparingLong(Holding::amount).reversed()
            .thenComparing(Comparator.comparingInt(
                (Holding h) -> h.stock().settings().priority()).reversed())
            .thenComparingInt(h -> h.stock().settings().order())
            .thenComparing(h -> h.stock().address());
    }

    private static Comparator<Holding> sourceComparator() {
        return Comparator
            .comparing((Holding h) -> h.accepts() ? 1 : 0)
            .thenComparing(Comparator.comparingLong(Holding::amount).reversed());
    }

    public record Batch(String sourceAddress, String targetAddress, List<ItemStack> contents) {
        public Batch {
            contents = List.copyOf(contents);
        }
    }

    public record Plan(List<Batch> batches) {
        public static final Plan EMPTY = new Plan(List.of());

        public Plan {
            batches = List.copyOf(batches);
        }

        public boolean isEmpty() {
            return batches.isEmpty();
        }
    }

    private record AddressStock(String address, WarehouseStationBlockEntity station,
                                CheckpointAddressSettings settings, WarehouseSnapshot snapshot) {
    }

    private record Holding(AddressStock stock, ItemStack prototype, long amount, boolean accepts) {
    }
}
