package io.github.Ling.create_vault_logistics.vault.warehouse;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.data.VaultKind;
import io.github.Ling.create_vault_logistics.vault.inbound.CheckpointAddressSettings;
import io.github.Ling.create_vault_logistics.vault.inbound.InboundCheckpointBlockEntity;
import io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork;
import io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * 仓库整理规划器：把放错位置的物品搬运到允许它的容器。
 *
 * <p>过滤器是第一优先级。只要存在接受该物品的过滤容器，目标就只能是这些容器；
 * 没有过滤接受者时才退回无过滤容器。在允许的范围内按全库总量选择坚固板 / 黄铜 /
 * 普通仓库。过滤容器拒绝的内容、被阈值判定放错位置的库存都必须离开原槽位。
 *
 * <p>规划器只读真实库存并在内存模型里预演：先把源槽位视为空，再扣除检查站已经承诺给
 * 目标的在途预留，最后分配目标，因此腾出的空间可以接住本轮其他物品，而不会被重复
 * 承诺给两个包裹。装不下的部分不指定目标地址，交给 staging 的普通入库分拣再次分配。
 */
public final class WarehouseRebalancePlanner {

    private WarehouseRebalancePlanner() {
    }

    public static Plan planEvacuation(ServerLevel level, InboundCheckpointBlockEntity checkpoint,
                                      WarehouseTask task) {
        return planEvacuationWithContainers(
            readContainers(level, checkpoint, task.stagingAddress()), task);
    }

    static Plan planEvacuationWithContainers(List<Container> containers, WarehouseTask task) {
        boolean filterOnly = task.sturdyThreshold() < 0 && task.brassThreshold() < 0;
        Map<StockKey, Long> totals = new LinkedHashMap<>();
        for (Container container : containers) {
            for (StockKey key : container.storage.keys()) {
                totals.merge(key, container.storage.amount(key), Long::sum);
            }
        }
        Map<StockKey, List<Container>> filteredAcceptors = new LinkedHashMap<>();
        for (Container container : containers) {
            if (!container.hasFilter) {
                continue;
            }
            for (StockKey key : totals.keySet()) {
                if (container.accepts(key)) {
                    filteredAcceptors.computeIfAbsent(key, ignored -> new ArrayList<>())
                        .add(container);
                }
            }
        }

        List<Move> moves = new ArrayList<>();
        for (Container container : containers) {
            for (StockKey key : new ArrayList<>(container.storage.keys())) {
                long total = totals.getOrDefault(key, 0L);
                Kind preferred = evacuationKind(total, key.prototype(), task);
                boolean filterAccepts = container.hasFilter && container.accepts(key);
                boolean mustMove = container.hasFilter && !filterAccepts;
                boolean shouldMove = mustMove;
                if (!container.hasFilter) {
                    List<Container> acceptors = filteredAcceptors.getOrDefault(key, List.of());
                    if (!acceptors.isEmpty()) {
                        shouldMove = true;
                    } else if (!filterOnly && container.kind != preferred
                        && (container.kind == Kind.STURDY
                        || container.kind == Kind.BRASS
                        || preferred != Kind.GENERAL)) {
                        shouldMove = true;
                    }
                }
                if (!shouldMove) {
                    continue;
                }
                long amount = container.storage.amount(key);
                if (amount <= 0) {
                    continue;
                }
                // Filters are explicit user intent and may cross kinds. Without a filter,
                // only the item's preferred storage class is eligible: a high-count item
                // (BRASS) must never fall back into a GENERAL or STURDY vault just because
                // that one happens to have room.
                List<Container> domain = filteredAcceptors.getOrDefault(key, List.of());
                if (domain.isEmpty() && !filterOnly) {
                    domain = containers.stream()
                        .filter(candidate -> !candidate.hasFilter && candidate.kind == preferred)
                        .toList();
                }
                // A filter-rejected item cannot stay. If there is no filtered acceptor either,
                // send it to staging so the normal inbound sorter can route it.
                if (domain.isEmpty()) {
                    if (mustMove) {
                        List<ItemStack> stacks = container.storage.stacks(key);
                        container.storage.extract(key, amount);
                        for (ItemStack stack : stacks) {
                            moves.add(new Move(container.address, "", stack));
                        }
                    }
                    continue;
                }
                // Never evacuate just to put the item straight back. If the only eligible
                // container is the source itself, this item has nowhere better to go.
                if (domain.stream().noneMatch(target -> target != container)) {
                    continue;
                }
                List<ItemStack> stacks = container.storage.stacks(key);
                container.storage.extract(key, amount);
                for (ItemStack stack : stacks) {
                    ItemStack remaining = stack.copy();
                    for (Container target : orderedTargets(domain, preferred, key)) {
                        if (target == container) {
                            continue;
                        }
                        if (remaining.isEmpty()) {
                            break;
                        }
                        long accepted = insert(target.storage, remaining, remaining.getCount());
                        if (accepted <= 0) {
                            continue;
                        }
                        int moved = (int) Math.min(accepted, remaining.getCount());
                        moves.add(new Move(container.address, target.address,
                            remaining.copyWithCount(moved)));
                        remaining.shrink(moved);
                    }
                    if (!remaining.isEmpty()) {
                        if (mustMove) {
                            // A filter-rejected item cannot stay; let the staging sorter
                            // find any destination for it.
                            moves.add(new Move(container.address, "", remaining));
                        } else {
                            // No compatible class target had room: leave the item in place.
                            container.storage.insert(remaining);
                        }
                    }
                }
            }
        }
        return batches(moves, new ArrayList<>());
    }

    private static Kind evacuationKind(long total, ItemStack prototype, WarehouseTask task) {
        boolean sturdyOff = task.sturdyThreshold() < 0;
        boolean brassOff = task.brassThreshold() < 0;
        if (prototype.getMaxStackSize() <= 1) {
            return sturdyOff ? Kind.GENERAL : Kind.STURDY;
        }
        if (!sturdyOff && task.sturdyThreshold() > 0 && total < task.sturdyThreshold()) {
            return Kind.STURDY;
        }
        if (!brassOff && task.brassThreshold() > 0 && total > task.brassThreshold()) {
            return Kind.BRASS;
        }
        return Kind.GENERAL;
    }

    private static List<Container> orderedTargets(List<Container> domain, Kind preferred,
                                                  StockKey key) {
        List<Container> ordered = new ArrayList<>(domain);
        ordered.sort(Comparator
            .comparing((Container container) -> container.kind == preferred ? 0 : 1)
            // Within the same storage class, top up a container that already holds this
            // item before starting a new stack somewhere else. This is what stops signs
            // and planks from both being sent to the first barrel in address order.
            .thenComparing(container -> container.storage.amount(key) > 0 ? 0 : 1)
            .thenComparing(Comparator.comparingInt(
                (Container container) -> container.settings.priority()).reversed())
            .thenComparingInt(container -> container.settings.order()));
        return ordered;
    }

    // ------------------------------------------------------------------ read

    private static List<Container> readContainers(ServerLevel level,
                                                  InboundCheckpointBlockEntity checkpoint,
                                                  String stagingAddress) {
        List<Container> result = new ArrayList<>();
        for (String address : checkpoint.addresses()) {
            if (address.equals(stagingAddress)) {
                continue;
            }
            WarehouseStationBlockEntity station =
                InboundNetwork.station(level, checkpoint.frequency(), address);
            if (station == null || station.isRemoved()) {
                continue;
            }
            CheckpointAddressSettings settings = checkpoint.addressSettings(address);
            if (!settings.enabled()) {
                continue;
            }
            if (!(station.target() instanceof net.minecraft.world.level.block.entity.BlockEntity target)) {
                continue;
            }
            WarehouseStorageModel storage;
            Kind containerKind = Kind.GENERAL;
            if (target instanceof VaultBlockEntity vault) {
                VaultKind kind = vault.variant().kind();
                if (kind == VaultKind.COPPER || kind == VaultKind.GAS) {
                    continue; // fluids/gases are planned separately
                }
                List<ItemStack> contents = station.stockContents();
                if (kind == VaultKind.STURDY) {
                    int budget = vaultParts(vault).stream()
                        .mapToInt(part -> part.variant().sturdyBudget()).sum();
                    storage = WarehouseStorageModel.sturdy(budget, contents);
                    containerKind = Kind.STURDY;
                } else if (kind == VaultKind.BRASS) {
                    int types = vaultParts(vault).stream()
                        .mapToInt(part -> part.variant().brassTypes()).sum();
                    storage = WarehouseStorageModel.brass(types, contents);
                    containerKind = Kind.BRASS;
                } else {
                    storage = general(station);
                    if (storage == null) {
                        continue;
                    }
                }
            } else {
                storage = general(station);
                if (storage == null) {
                    continue;
                }
            }
            reserveIncoming(checkpoint, address, station, storage);
            result.add(new Container(address, station, settings, containerKind, storage));
        }
        return result;
    }

    /**
     * A previous dispatch may already have promised part of this container's capacity to
     * packages that are still in flight. Remove that capacity before the evacuation planner
     * assigns new destinations; otherwise two arriving packages can both be planned into
     * the same free slot and the later one is rejected on arrival.
     */
    private static void reserveIncoming(InboundCheckpointBlockEntity checkpoint,
                                        String address,
                                        WarehouseStationBlockEntity station,
                                        WarehouseStorageModel storage) {
        for (ItemStack reserved : checkpoint.outstandingItemReservations(
            address, station.stockContents())) {
            storage.reserve(reserved);
        }
    }

    private static List<VaultBlockEntity> vaultParts(VaultBlockEntity vault) {
        VaultBlockEntity controller = vault.getControllerBE() instanceof VaultBlockEntity resolved
            ? resolved : vault;
        return controller.parts();
    }

    private static WarehouseStorageModel general(WarehouseStationBlockEntity station) {
        IItemHandler handler = station.itemHandler();
        if (handler != null) {
            List<ItemStack> contents = new ArrayList<>(handler.getSlots());
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                contents.add(handler.getStackInSlot(slot).copy());
            }
            return WarehouseStorageModel.general(contents, handler.getSlots());
        }
        List<ItemStack> contents = station.stockContents();
        if (contents.isEmpty()) {
            return null;
        }
        return WarehouseStorageModel.general(contents, contents.size());
    }

    private static long insert(WarehouseStorageModel storage, ItemStack prototype, long amount) {
        long remaining = amount;
        long accepted = 0;
        while (remaining > 0) {
            int chunk = (int) Math.min(remaining, Integer.MAX_VALUE);
            long moved = storage.insert(prototype.copyWithCount(chunk));
            if (moved <= 0) {
                break;
            }
            accepted += moved;
            remaining -= moved;
            if (moved < chunk) {
                break;
            }
        }
        return accepted;
    }

    // ------------------------------------------------------------------ output

    private static Plan batches(List<Move> moves, List<ItemStack> unresolved) {
        Map<String, List<ItemStack>> grouped = new LinkedHashMap<>();
        for (Move move : moves) {
            if (move.stack.isEmpty()) {
                continue;
            }
            List<ItemStack> contents = grouped.computeIfAbsent(
                move.source + "\u0000" + move.target, ignored -> new ArrayList<>());
            int remaining = move.stack.getCount();
            int max = Math.max(1, move.stack.getMaxStackSize());
            while (remaining > 0) {
                int count = Math.min(remaining, max);
                contents.add(move.stack.copyWithCount(count));
                remaining -= count;
            }
        }
        List<Batch> batches = new ArrayList<>();
        for (Map.Entry<String, List<ItemStack>> entry : grouped.entrySet()) {
            String[] parts = entry.getKey().split("\u0000", 2);
            List<ItemStack> flat = entry.getValue();
            for (int start = 0; start < flat.size(); start += 9) {
                int end = Math.min(start + 9, flat.size());
                batches.add(new Batch(parts[0], parts[1], List.copyOf(flat.subList(start, end))));
            }
        }
        return new Plan(List.copyOf(batches), List.copyOf(unresolved));
    }

    // ------------------------------------------------------------------ types

    enum Kind {
        GENERAL, STURDY, BRASS
    }

    static final class Container {
        private final String address;
        private final WarehouseStationBlockEntity station;
        private final CheckpointAddressSettings settings;
        private final Kind kind;
        private final WarehouseStorageModel storage;
        private final boolean hasFilter;

        Container(String address, WarehouseStationBlockEntity station,
                  CheckpointAddressSettings settings, Kind kind,
                  WarehouseStorageModel storage) {
            this.address = address;
            this.station = station;
            this.settings = settings;
            this.kind = kind;
            this.storage = storage;
            this.hasFilter = !settings.filter().isEmpty();
        }

        private boolean accepts(StockKey key) {
            return hasFilter && settings.accepts(station.getLevel(), key.prototype());
        }

        /** Test/support hook: treat part of this container's capacity as already promised. */
        void reserve(ItemStack stack) {
            storage.reserve(stack);
        }
    }

    private record Move(String source, String target, ItemStack stack) {
    }

    public record Batch(String sourceAddress, String targetAddress, List<ItemStack> contents) {
        public Batch {
            contents = List.copyOf(contents);
        }
    }

    public record Plan(List<Batch> batches, List<ItemStack> unresolved) {
        public static final Plan EMPTY = new Plan(List.of(), List.of());

        public Plan {
            batches = List.copyOf(batches);
            unresolved = List.copyOf(unresolved);
        }

        public boolean isEmpty() {
            return batches.isEmpty();
        }
    }
}
