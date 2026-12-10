package io.github.Ling.create_vault_logistics.vault.warehouse;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
 * 统一仓库整理规划器。
 *
 * <p>先建立每个容器的可模拟库存，再按“过滤封闭域 -> 分类策略 -> 合并策略 -> 优先级/顺序”
 * 计算一次完整移动方案。规划器只读真实库存，不抽物品；执行器按批次执行。
 */
public final class WarehouseRebalancePlanner {

    private WarehouseRebalancePlanner() {
    }

    public static Plan plan(ServerLevel level, InboundCheckpointBlockEntity checkpoint,
                            WarehouseTask task) {
        return planWithContainers(
            readContainers(level, checkpoint, task.stagingAddress()), task);
    }

    /**
     * Simplified warehouse pass: filter-mismatched items go out to the task's staging
     * warehouse; only brass and sturdy vaults are merged. Ordinary vaults are not
     * globally rearranged.
     */
    public static Plan planSimple(ServerLevel level, InboundCheckpointBlockEntity checkpoint,
                                  WarehouseTask task) {
        return planSimpleWithContainers(
            readContainers(level, checkpoint, task.stagingAddress()), task);
    }

    /**
     * Filter-domain evacuation planner.
     *
     * <p>Filters are the first layer: if any filtered container accepts an item, only
     * those containers are eligible. The global quantity thresholds then choose the
     * preferred vault kind inside that domain. A container whose filter rejects its
     * contents always releases them; source slots are treated as free before assigning
     * destinations. Anything that does not fit goes to staging with no target hint.
     */
    public static Plan planEvacuation(ServerLevel level, InboundCheckpointBlockEntity checkpoint,
                                      WarehouseTask task) {
        return planEvacuationWithContainers(
            readContainers(level, checkpoint, task.stagingAddress()), task);
    }

    static Plan planEvacuationWithContainers(List<Container> containers, WarehouseTask task) {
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
        String staging = task.stagingAddress();
        boolean canStaging = staging != null && !staging.isBlank();
        for (Container container : containers) {
            for (StockKey key : new ArrayList<>(container.storage.keys())) {
                long total = totals.getOrDefault(key, 0L);
                boolean filterAccepts = container.hasFilter && container.accepts(key);
                boolean mustMove = container.hasFilter && !filterAccepts;
                boolean shouldMove = mustMove;
                if (!container.hasFilter) {
                    List<Container> acceptors = filteredAcceptors.getOrDefault(key, List.of());
                    if (!acceptors.isEmpty()) {
                        shouldMove = true;
                    } else {
                        Kind preferred = evacuationKind(total, key.prototype(), task);
                        if (container.kind != preferred
                            && (container.kind == Kind.STURDY
                            || container.kind == Kind.BRASS
                            || preferred != Kind.GENERAL)) {
                            shouldMove = true;
                        }
                    }
                }
                if (!shouldMove) {
                    continue;
                }
                long amount = container.storage.amount(key);
                List<ItemStack> stacks = container.storage.stacks(key);
                if (amount <= 0) {
                    continue;
                }
                container.storage.extract(key, amount);
                List<Container> domain = filteredAcceptors.getOrDefault(key, List.of());
                if (domain.isEmpty()) {
                    domain = containers.stream()
                        .filter(candidate -> !candidate.hasFilter)
                        .toList();
                }
                Kind preferred = evacuationKind(total, key.prototype(), task);
                for (ItemStack stack : stacks) {
                    ItemStack remaining = stack.copy();
                    for (Container target : orderedTargets(domain, preferred)) {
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
                        if (canStaging) {
                            moves.add(new Move(container.address, "", remaining));
                        } else {
                            moves.add(new Move(container.address, "", remaining));
                        }
                    }
                }
            }
        }
        return batches(moves, new ArrayList<>());
    }

    private static Kind evacuationKind(long total, ItemStack prototype, WarehouseTask task) {
        if (prototype.getMaxStackSize() <= 1) {
            return Kind.STURDY;
        }
        if (total < task.sturdyThreshold()) {
            return Kind.STURDY;
        }
        if (total > task.brassThreshold()) {
            return Kind.BRASS;
        }
        return Kind.GENERAL;
    }

    private static List<Container> orderedTargets(List<Container> domain, Kind preferred) {
        List<Container> ordered = new ArrayList<>(domain);
        ordered.sort(Comparator
            .comparing((Container container) -> container.kind == preferred ? 0 : 1)
            .thenComparing(Comparator.comparingInt(
                (Container container) -> container.settings.priority()).reversed())
            .thenComparingInt(container -> container.settings.order()));
        return ordered;
    }

    static Plan planSimpleWithContainers(List<Container> containers, WarehouseTask task) {
        List<Move> moves = new ArrayList<>();
        List<ItemStack> unresolved = new ArrayList<>();
        String staging = task.stagingAddress();
        boolean canStaging = staging != null && !staging.isBlank();
        for (Container container : containers) {
            if (!container.hasFilter) {
                continue;
            }
            for (StockKey key : new ArrayList<>(container.storage.keys())) {
                if (container.accepts(key)) {
                    continue;
                }
                long amount = container.storage.amount(key);
                List<ItemStack> stacks = container.storage.stacks(key);
                if (amount <= 0) {
                    continue;
                }
                if (!canStaging) {
                    unresolved.add(key.prototype().copyWithCount(
                        (int) Math.min(amount, Integer.MAX_VALUE)));
                    continue;
                }
                container.storage.extract(key, amount);
                for (ItemStack stack : stacks) {
                    // Leave the destination hint empty: the package goes through the
                    // normal inbound sorter, where the target address's filters decide
                    // whether it is accepted. If nothing accepts it, it stays in staging.
                    moves.add(new Move(container.address, "", stack));
                }
            }
        }

        Map<StockKey, Info> infos = analyze(containers, task);
        for (Info info : infos.values()) {
            weakMergeBrass(info, containers, moves);
            if (task.mergeMode() == WarehouseMergeMode.STRONG) {
                sturdyMerge(info, containers, moves);
            }
        }
        return batches(moves, unresolved);
    }

    private static void sturdyMerge(Info info, List<Container> containers, List<Move> moves) {
        List<Container> sturdy = new ArrayList<>();
        for (Container container : containers) {
            if (container.kind == Kind.STURDY && container.storage.amount(info.key) > 0) {
                sturdy.add(container);
            }
        }
        if (sturdy.size() < 2) {
            return;
        }
        sturdy.sort(Comparator
            .comparingLong((Container c) -> c.storage.amount(info.key)).reversed()
            .thenComparing(Comparator.comparingInt((Container c) -> c.settings.priority()).reversed())
            .thenComparingInt(c -> c.settings.order()));
        for (int i = 1; i < sturdy.size(); i++) {
            Container source = sturdy.get(i);
            long amount = source.storage.amount(info.key);
            for (int j = 0; j < i && amount > 0; j++) {
                Container target = sturdy.get(j);
                long accepted = insert(target.storage, info.key.prototype(), amount);
                if (accepted <= 0) {
                    continue;
                }
                long extracted = source.storage.extract(info.key, accepted);
                if (extracted < accepted) {
                    target.storage.extract(info.key, accepted);
                    continue;
                }
                amount -= extracted;
                moves.add(new Move(source.address, target.address,
                    info.key.prototype().copyWithCount((int) Math.min(extracted, Integer.MAX_VALUE))));
            }
        }
    }

    /** Pure planning entry point; also used by unit tests. */
    static Plan planWithContainers(List<Container> containers, WarehouseTask task) {
        if (containers.isEmpty()) {
            return Plan.EMPTY;
        }

        Map<StockKey, Info> infos = analyze(containers, task);
        List<Pending> pending = new ArrayList<>();
        List<Move> moves = new ArrayList<>();
        List<ItemStack> unresolved = new ArrayList<>();

        // 1. Evict everything that cannot stay where it is.
        for (Container container : containers) {
            for (StockKey key : new ArrayList<>(container.storage.keys())) {
                Info info = infos.get(key);
                if (info == null) {
                    continue;
                }
                Placement placement = placement(container, info);
                if (placement == Placement.MUST_MOVE) {
                    long amount = container.storage.extract(key, container.storage.amount(key));
                    if (amount > 0) {
                        pending.add(new Pending(info, container, amount, true, true));
                    }
                } else if (placement == Placement.PREFER_MOVE) {
                    long amount = container.storage.amount(key);
                    if (amount > 0) {
                        pending.add(new Pending(info, container, amount, false, false));
                    }
                }
            }
        }

        // 2. Non-stackables are all-or-nothing: if brass cannot take the whole type,
        //    every copy goes to sturdy instead. Re-evaluate after evictions freed space.
        for (Info info : infos.values()) {
            if (!info.nonStackable || !info.acceptors.isEmpty()
                || info.preferred != Kind.BRASS || info.effectivePreferred != Kind.BRASS) {
                continue;
            }
            long capacity = 0;
            for (Container container : containers) {
                if (container.kind != Kind.BRASS || container.hasFilter && !container.accepts(info.key)) {
                    continue;
                }
                capacity += container.storage.amount(info.key)
                    + container.storage.freeFor(info.key.prototype());
            }
            if (capacity >= info.total) {
                continue;
            }
            info.effectivePreferred = Kind.STURDY;
            // Brass copies are now in the wrong category; move them to the pending list.
            for (Container container : containers) {
                if (container.kind != Kind.BRASS || !container.storage.keys().contains(info.key)) {
                    continue;
                }
                long amount = container.storage.extract(info.key, container.storage.amount(info.key));
                if (amount > 0) {
                    pending.add(new Pending(info, container, amount, true, true));
                }
            }
        }

        // 3. Allocate pending items. Mandatory moves first, non-stackables before low-count
        //    stackables, then larger totals (harder to place).
        pending.sort(Comparator
            .comparing((Pending p) -> p.forced ? 0 : 1)
            .thenComparing(p -> p.info.nonStackable ? 0 : 1)
            .thenComparing((Pending p) -> -p.info.total)
            .thenComparing(p -> p.info.key.toString()));
        for (Pending item : pending) {
            allocatePending(item, containers, moves, unresolved);
        }

        if (task.mergeMode() == WarehouseMergeMode.STRONG) {
            strongMerge(infos, containers, moves);
        } else {
            weakMerge(infos, containers, moves);
        }

        collectBlocked(containers, infos, unresolved);
        return batches(moves, unresolved);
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
            if (target instanceof VaultBlockEntity vault) {
                VaultKind kind = vault.variant().kind();
                if (kind == VaultKind.COPPER || kind == VaultKind.GAS) {
                    continue; // fluids/gases are planned separately
                }
                List<ItemStack> contents = station.stockContents();
                WarehouseStorageModel storage;
                Kind containerKind;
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
                    containerKind = Kind.GENERAL;
                }
                result.add(new Container(address, station, settings, containerKind, storage));
            } else {
                WarehouseStorageModel storage = general(station);
                if (storage != null) {
                    result.add(new Container(address, station, settings, Kind.GENERAL, storage));
                }
            }
        }
        return result;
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

    private static Map<StockKey, Info> analyze(List<Container> containers, WarehouseTask task) {
        Map<StockKey, Long> totals = new LinkedHashMap<>();
        for (Container container : containers) {
            for (StockKey key : container.storage.keys()) {
                totals.merge(key, container.storage.amount(key), Long::sum);
            }
        }
        Map<StockKey, Info> result = new LinkedHashMap<>();
        for (Map.Entry<StockKey, Long> entry : totals.entrySet()) {
            StockKey key = entry.getKey();
            List<Container> acceptors = new ArrayList<>();
            for (Container container : containers) {
                if (container.hasFilter && container.accepts(key)) {
                    acceptors.add(container);
                }
            }
            boolean nonStackable = key.prototype().getMaxStackSize() <= 1;
            Kind preferred = preferredKind(entry.getValue(), nonStackable, task);
            result.put(key, new Info(key, entry.getValue(), acceptors, nonStackable, preferred));
        }
        return result;
    }

    private static Kind preferredKind(long total, boolean nonStackable, WarehouseTask task) {
        if (nonStackable) {
            return task.brassThreshold() > 0 && total > task.brassThreshold()
                ? Kind.BRASS : Kind.STURDY;
        }
        if (task.sturdyThreshold() > 0 && total < task.sturdyThreshold()) {
            return Kind.STURDY;
        }
        if (task.brassThreshold() > 0 && total > task.brassThreshold()) {
            return Kind.BRASS;
        }
        return Kind.GENERAL;
    }

    // ------------------------------------------------------------------ placement

    private static Placement placement(Container container, Info info) {
        if (container.hasFilter) {
            return container.accepts(info.key) ? Placement.PROTECTED : Placement.MUST_MOVE;
        }
        if (!info.acceptors.isEmpty()) {
            return Placement.PREFER_MOVE;
        }
        if (container.kind == info.effectivePreferred) {
            return Placement.LEGAL;
        }
        // A general container is a legal fallback. If sturdy/brass is full, leave the item
        // there instead of shuffling it between general containers every pass.
        if (container.kind == Kind.GENERAL) {
            return Placement.PREFER_MOVE;
        }
        return Placement.MUST_MOVE;
    }

    // ------------------------------------------------------------------ allocation

    private static void allocatePending(Pending item, List<Container> containers,
                                        List<Move> moves, List<ItemStack> unresolved) {
        List<Container> candidates = candidates(item, containers);
        long remaining = item.amount;
        for (Container target : candidates) {
            if (remaining <= 0) {
                break;
            }
            if (target == item.source) {
                continue;
            }
            long accepted = insert(target.storage, item.info.key.prototype(), remaining);
            if (accepted <= 0) {
                continue;
            }
            if (!item.removed) {
                long extracted = item.source.storage.extract(item.info.key,
                    Math.min(accepted, item.source.storage.amount(item.info.key)));
                if (extracted < accepted) {
                    // Should not happen: target insertion was bounded by the source amount
                    // only indirectly. Roll the target back and continue.
                    target.storage.extract(item.info.key, accepted);
                    continue;
                }
                accepted = extracted;
            }
            moves.add(new Move(item.source.address, target.address,
                item.info.key.prototype().copyWithCount((int) Math.min(accepted, Integer.MAX_VALUE))));
            remaining -= accepted;
        }
        // Forced items were already removed from the virtual source. If nothing could
        // take them, put them back so the model does not silently lose stock.
        if (item.forced && remaining > 0) {
            insert(item.source.storage, item.info.key.prototype(), remaining);
            unresolved.add(item.info.key.prototype().copyWithCount(
                (int) Math.min(remaining, Integer.MAX_VALUE)));
        }
    }

    private static List<Container> candidates(Pending item, List<Container> containers) {
        Info info = item.info;
        List<Container> primary = new ArrayList<>();
        List<Container> secondary = new ArrayList<>();
        List<Container> tertiary = new ArrayList<>();
        if (!info.acceptors.isEmpty()) {
            primary.addAll(info.acceptors);
            if (item.forced) {
                for (Container container : containers) {
                    if (!container.hasFilter && !primary.contains(container)) {
                        secondary.add(container);
                    }
                }
            }
            sortTargets(primary, info);
            sortTargets(secondary, info);
            primary.addAll(secondary);
            return primary;
        }
        if (!item.forced) {
            // Optional moves are only worth doing into the preferred category (or sturdy
            // for a non-stackable that could not fit brass). If it is full, leave the item
            // in the general container; do not shuffle it to another general container.
            Kind preferred = info.effectivePreferred;
            for (Container container : containers) {
                if (container.hasFilter && !container.accepts(info.key)) {
                    continue;
                }
                if (container.kind == preferred) {
                    primary.add(container);
                } else if (info.nonStackable && preferred == Kind.BRASS
                    && container.kind == Kind.STURDY) {
                    secondary.add(container);
                }
            }
            sortTargets(primary, info);
            sortTargets(secondary, info);
            primary.addAll(secondary);
            return primary;
        }
        Kind preferred = info.effectivePreferred;
        for (Container container : containers) {
            if (container.hasFilter && !container.accepts(info.key)) {
                continue;
            }
            if (container.kind == preferred) {
                primary.add(container);
            } else if (preferred == Kind.BRASS && info.nonStackable
                && container.kind == Kind.STURDY) {
                secondary.add(container);
            } else if (preferred == Kind.BRASS && container.kind == Kind.GENERAL) {
                tertiary.add(container);
            } else if (preferred == Kind.STURDY && container.kind == Kind.GENERAL) {
                secondary.add(container);
            } else if (preferred == Kind.GENERAL && container.kind == Kind.GENERAL) {
                primary.add(container);
            }
        }
        sortTargets(primary, info);
        sortTargets(secondary, info);
        sortTargets(tertiary, info);
        primary.addAll(secondary);
        primary.addAll(tertiary);
        return primary;
    }

    private static void sortTargets(List<Container> targets, Info info) {
        targets.sort(Comparator
            .comparingLong((Container c) -> c.storage.amount(info.key)).reversed()
            .thenComparingLong(c -> -c.storage.freeFor(info.key.prototype()))
            .thenComparing(Comparator.comparingInt((Container c) -> c.settings.priority()).reversed())
            .thenComparingInt(c -> c.settings.order())
            .thenComparing(c -> c.address));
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

    // ------------------------------------------------------------------ merging

    private static void strongMerge(Map<StockKey, Info> infos, List<Container> containers,
                                    List<Move> moves) {
        for (Info info : infos.values()) {
            List<Container> group = mergeGroup(info, containers);
            if (group.size() < 2) {
                continue;
            }
            group.sort(Comparator
                .comparingLong((Container c) -> c.storage.amount(info.key)).reversed()
                .thenComparing(Comparator.comparingInt(
                    (Container c) -> c.settings.priority()).reversed())
                .thenComparingInt(c -> c.settings.order())
                .thenComparing(c -> c.address));
            for (int sourceIndex = 1; sourceIndex < group.size(); sourceIndex++) {
                Container source = group.get(sourceIndex);
                long amount = source.storage.amount(info.key);
                if (amount <= 0) {
                    continue;
                }
                for (int targetIndex = 0; targetIndex < sourceIndex && amount > 0; targetIndex++) {
                    Container target = group.get(targetIndex);
                    if (target == source) {
                        continue;
                    }
                    long accepted = insert(target.storage, info.key.prototype(), amount);
                    if (accepted <= 0) {
                        continue;
                    }
                    long extracted = source.storage.extract(info.key, accepted);
                    if (extracted < accepted) {
                        target.storage.extract(info.key, accepted);
                        continue;
                    }
                    amount -= extracted;
                    moves.add(new Move(source.address, target.address,
                        info.key.prototype().copyWithCount((int) Math.min(extracted, Integer.MAX_VALUE))));
                }
            }
        }
    }

    private static List<Container> mergeGroup(Info info, List<Container> containers) {
        List<Container> group = new ArrayList<>();
        if (!info.acceptors.isEmpty()) {
            group.addAll(info.acceptors);
            return group;
        }
        Kind preferred = info.effectivePreferred;
        for (Container container : containers) {
            if (container.hasFilter && !container.accepts(info.key)) {
                continue;
            }
            if (container.kind == preferred) {
                group.add(container);
            }
        }
        return group;
    }

    private static void weakMerge(Map<StockKey, Info> infos, List<Container> containers,
                                  List<Move> moves) {
        for (Info info : infos.values()) {
            if (!info.acceptors.isEmpty()) {
                continue;
            }
            if (info.effectivePreferred == Kind.BRASS) {
                weakMergeBrass(info, containers, moves);
            }
            // Items that could not fit their preferred vault may still sit in a general
            // container as a fallback; a full-stack merge there is still useful.
            weakMergeGeneral(info, containers, moves);
            // Sturdy has no weak same-item merge by design.
        }
    }

    private static void weakMergeBrass(Info info, List<Container> containers, List<Move> moves) {
        List<Container> brass = new ArrayList<>();
        for (Container container : containers) {
            if (container.kind == Kind.BRASS && container.storage.amount(info.key) > 0) {
                brass.add(container);
            }
        }
        if (brass.size() < 2) {
            return;
        }
        brass.sort(Comparator
            .comparingLong((Container c) -> c.storage.amount(info.key)).reversed()
            .thenComparing(Comparator.comparingInt((Container c) -> c.settings.priority()).reversed())
            .thenComparingInt(c -> c.settings.order()));
        for (int i = 1; i < brass.size(); i++) {
            Container source = brass.get(i);
            long amount = source.storage.amount(info.key);
            for (int j = 0; j < i && amount > 0; j++) {
                Container target = brass.get(j);
                long accepted = insert(target.storage, info.key.prototype(), amount);
                if (accepted <= 0) {
                    continue;
                }
                long extracted = source.storage.extract(info.key, accepted);
                if (extracted < accepted) {
                    target.storage.extract(info.key, accepted);
                    continue;
                }
                amount -= extracted;
                moves.add(new Move(source.address, target.address,
                    info.key.prototype().copyWithCount((int) Math.min(extracted, Integer.MAX_VALUE))));
            }
        }
    }

    /**
     * Weak merge for ordinary slot inventories: merge same-item partial stacks whenever
     * the move empties the source slot. 10 + 20 -> 30 is worthwhile because it removes
     * one occupied slot, even though the result is not a full stack.
     *
     * <p>Only the source's first matching slot is used. The executor extracts matching
     * slots in index order, so requesting a later partial would actually take items from
     * the earlier slot and leave the source fragmented.
     */
    private static void weakMergeGeneral(Info info, List<Container> containers, List<Move> moves) {
        record Partial(Container container, int slot) {
        }
        boolean movedAny = true;
        while (movedAny) {
            movedAny = false;
            List<Partial> sources = new ArrayList<>();
            for (Container container : containers) {
                if (container.kind != Kind.GENERAL || container.storage.slots().isEmpty()) {
                    continue;
                }
                List<ItemStack> slots = container.storage.slots();
                for (int slot = 0; slot < slots.size(); slot++) {
                    ItemStack stack = slots.get(slot);
                    if (!info.key.matches(stack)) {
                        continue;
                    }
                    // Only the first matching slot can be emptied safely; extraction
                    // always consumes that slot first.
                    if (stack.getCount() < Math.max(1, stack.getMaxStackSize())) {
                        sources.add(new Partial(container, slot));
                    }
                    break;
                }
            }
            outer:
            for (Partial source : sources) {
                ItemStack sourceStack = source.container.storage.slots().get(source.slot);
                if (sourceStack.isEmpty() || !info.key.matches(sourceStack)) {
                    continue;
                }
                int sourceCount = sourceStack.getCount();
                if (sourceCount <= 0) {
                    continue;
                }
                for (Container targetContainer : containers) {
                    if (targetContainer.kind != Kind.GENERAL || targetContainer.storage.slots().isEmpty()) {
                        continue;
                    }
                    long targetPartialFree = 0;
                    int targetSlot = -1;
                    List<ItemStack> targetSlots = targetContainer.storage.slots();
                    for (int slot = 0; slot < targetSlots.size(); slot++) {
                        if (targetContainer == source.container && slot == source.slot) {
                            continue;
                        }
                        ItemStack targetStack = targetSlots.get(slot);
                        if (!info.key.matches(targetStack)) {
                            continue;
                        }
                        int max = Math.max(1, targetStack.getMaxStackSize());
                        int free = Math.max(0, max - targetStack.getCount());
                        targetPartialFree += free;
                        if (targetSlot < 0 && free > 0) {
                            targetSlot = slot;
                        }
                    }
                    if (targetSlot < 0 || targetPartialFree < sourceCount) {
                        continue;
                    }
                    // Extract first, then insert: for a same-container merge this makes
                    // the source slot empty and lets insertion fill the other partial.
                    source.container.storage.slots().set(source.slot, ItemStack.EMPTY);
                    long inserted = targetContainer.storage.insert(
                        info.key.prototype().copyWithCount(sourceCount));
                    if (inserted != sourceCount) {
                        // Should not happen after the partial-free check; roll back.
                        source.container.storage.slots().set(source.slot, sourceStack);
                        if (inserted > 0) {
                            targetContainer.storage.extract(info.key, inserted);
                        }
                        continue;
                    }
                    moves.add(new Move(source.container.address, targetContainer.address,
                        info.key.prototype().copyWithCount(sourceCount)));
                    movedAny = true;
                    break outer;
                }
            }
        }
    }

    private static void collectBlocked(List<Container> containers, Map<StockKey, Info> infos,
                                       List<ItemStack> unresolved) {
        for (Info info : infos.values()) {
            if (!info.acceptors.isEmpty()) {
                continue;
            }
            for (Container container : containers) {
                if (container.hasFilter && !container.accepts(info.key)) {
                    long amount = container.storage.amount(info.key);
                    if (amount > 0) {
                        unresolved.add(info.key.prototype().copyWithCount(
                            (int) Math.min(amount, Integer.MAX_VALUE)));
                    }
                }
            }
        }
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

    private enum Placement {
        PROTECTED, LEGAL, PREFER_MOVE, MUST_MOVE
    }

    private static final class Info {
        private final StockKey key;
        private final long total;
        private final List<Container> acceptors;
        private final boolean nonStackable;
        private final Kind preferred;
        private Kind effectivePreferred;

        private Info(StockKey key, long total, List<Container> acceptors,
                     boolean nonStackable, Kind preferred) {
            this.key = key;
            this.total = total;
            this.acceptors = List.copyOf(acceptors);
            this.nonStackable = nonStackable;
            this.preferred = preferred;
            this.effectivePreferred = preferred;
        }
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
    }

    private record Pending(Info info, Container source, long amount, boolean forced, boolean removed) {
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
