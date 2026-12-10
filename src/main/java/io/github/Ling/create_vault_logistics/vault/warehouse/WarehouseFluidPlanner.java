package io.github.Ling.create_vault_logistics.vault.warehouse;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.data.VaultKind;
import io.github.Ling.create_vault_logistics.vault.inbound.CheckpointAddressSettings;
import io.github.Ling.create_vault_logistics.vault.inbound.FluidPackageCompat;
import io.github.Ling.create_vault_logistics.vault.inbound.FluidTankCompat;
import io.github.Ling.create_vault_logistics.vault.inbound.InboundCheckpointBlockEntity;
import io.github.Ling.create_vault_logistics.vault.inbound.InboundNetwork;
import io.github.Ling.create_vault_logistics.vault.inbound.WarehouseStationBlockEntity;

import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/**
 * 铜流体库的整理规划。
 *
 * <p>铜是专用流体容器：每个方块一个槽，一个槽只能装一种流体，所以“剩余容量”不等于
 * “还能再装几种流体”。这里按**槽位**分配，而不是按整个站点的总容量分配：
 * 同种流体优先留在原槽，空槽一次只分配给一种流体，已经有别的流体的槽不会借给新流体。
 *
 * <p>分配是“出纳式”的：目标按该流体可用槽容量从大到小选，装不下就换下一个；
 * 一个包裹只装一种流体，且不超过流体物流的单包上限（通常 10B）。
 */
public final class WarehouseFluidPlanner {

    private WarehouseFluidPlanner() {
    }

    public static Plan plan(ServerLevel level, InboundCheckpointBlockEntity checkpoint,
                            WarehouseTask task) {
        if (!FluidPackageCompat.available()) {
            return Plan.EMPTY;
        }
        return planWithStations(readStations(level, checkpoint, task.stagingAddress()),
            task.mergeMode());
    }

    /** Pure tank-level allocation entry point; also used by unit tests. */
    static Plan planWithStations(List<Station> stations) {
        return planWithStations(stations, WarehouseMergeMode.STRONG);
    }

    static Plan planWithStations(List<Station> stations, WarehouseMergeMode mergeMode) {
        if (stations.isEmpty()) {
            return Plan.EMPTY;
        }
        boolean strong = mergeMode == WarehouseMergeMode.STRONG;
        Map<FluidKey, Long> totals = new LinkedHashMap<>();
        for (Station station : stations) {
            for (Tank tank : station.tanks) {
                if (!tank.fluid.isEmpty()) {
                    totals.merge(FluidKey.of(tank.fluid), (long) tank.fluid.getAmount(), Long::sum);
                }
            }
        }

        // Weak merge first: it only moves a whole first-matching tank into an existing
        // same-fluid partial, so the source tank becomes empty and a slot is released.
        List<Move> moves = new ArrayList<>();
        if (!strong) {
            weakMerge(stations, moves);
            weakRelocateForced(stations, moves);
        }

        // Weak merge only top-ups existing same-fluid tanks. Strong merge also claims
        // empty tanks and sorts all eligible slots by capacity so it can free small
        // slots for future fluid types.
        Map<Tank, FluidKey> assigned = new HashMap<>();
        Map<FluidKey, Long> unresolved = new LinkedHashMap<>();
        List<FluidKey> fluids = new ArrayList<>(totals.keySet());
        fluids.sort(Comparator
            .comparingLong((FluidKey key) -> totals.getOrDefault(key, 0L)).reversed()
            .thenComparing(Object::toString));

        for (FluidKey key : fluids) {
            long remaining = totals.getOrDefault(key, 0L);
            // Filter mismatches are forced evictions. Even in WEAK mode they may
            // claim an empty tank; otherwise the resource could never leave a
            // filtered container when the only alternatives are empty.
            long mustMove = 0;
            for (Station station : stations) {
                if (!station.filtered || station.accepts(key)) {
                    continue;
                }
                mustMove += station.amount(key);
            }
            boolean forced = mustMove > 0;
            List<Candidate> candidates = new ArrayList<>();
            for (Station station : stations) {
                if (!station.targetable || !station.accepts(key)) {
                    continue;
                }
                for (Tank tank : station.tanks) {
                    if (tank.matches(key)
                        || ((strong || forced) && tank.fluid.isEmpty()
                            && !assigned.containsKey(tank))) {
                        candidates.add(new Candidate(station, tank));
                    }
                }
            }
            // A filter that explicitly accepts this fluid is a better home than an
            // unfiltered tank; only then fall back to capacity/free-space ordering.
            candidates.sort(Comparator
                .comparing((Candidate candidate) -> !candidate.station.filtered)
                .thenComparing(Comparator.comparingLong(
                    (Candidate candidate) -> candidate.tank.capacity).reversed())
                .thenComparingLong(candidate -> candidate.tank.free()));
            for (Candidate candidate : candidates) {
                Tank tank = candidate.tank;
                if (remaining <= 0) {
                    break;
                }
                long desired = Math.min(remaining, tank.capacity);
                if (desired > 0) {
                    tank.desiredAmount = desired;
                    assigned.put(tank, key);
                    remaining -= desired;
                }
            }
            if (remaining > 0) {
                unresolved.put(key, remaining);
            }
        }

        // For every tank and fluid, compare current amount with desired final amount.
        // Everything above desired is a source; everything below is demand.
        for (FluidKey key : fluids) {
            List<Surplus> surplus = new ArrayList<>();
            List<Demand> demand = new ArrayList<>();
            for (Station station : stations) {
                for (Tank tank : station.tanks) {
                    if (!tank.matches(key)) {
                        continue;
                    }
                    long desired = assigned.get(tank) == key ? tank.desiredAmount : 0;
                    long delta = tank.fluid.getAmount() - desired;
                    if (delta > 0) {
                        surplus.add(new Surplus(station, tank, delta));
                    } else if (delta < 0) {
                        demand.add(new Demand(station, tank, -delta));
                    }
                }
                for (Tank tank : station.tanks) {
                    if (!tank.fluid.isEmpty() || assigned.get(tank) != key) {
                        continue;
                    }
                    if (tank.desiredAmount > 0) {
                        demand.add(new Demand(station, tank, tank.desiredAmount));
                    }
                }
            }
            int si = 0;
            int di = 0;
            while (si < surplus.size() && di < demand.size()) {
                Surplus source = surplus.get(si);
                Demand target = demand.get(di);
                long moved = Math.min(source.remaining, target.remaining);
                if (moved > 0) {
                    moves.add(new Move(source.station.address, target.station.address,
                        key.prototype().copyWithAmount((int) Math.min(moved, Integer.MAX_VALUE)),
                        source.tank.slot(), target.tank.slot()));
                    source.remaining -= moved;
                    target.remaining -= moved;
                }
                if (source.remaining <= 0) {
                    si++;
                }
                if (target.remaining <= 0) {
                    di++;
                }
            }
        }
        moves = WarehouseDependencyOrder.order(moves,
            move -> new WarehouseDependencyOrder.Slot(move.source, move.sourceTank),
            move -> new WarehouseDependencyOrder.Slot(move.target, move.targetTank));
        // Filter-rejected fluid must leave even when every target is full. The leftover
        // goes to staging with no target hint, so it cannot block normal item/fluid work.
        Map<String, Long> movedFromTank = new HashMap<>();
        for (Move move : moves) {
            movedFromTank.merge(move.source + "\u0000" + move.sourceTank,
                (long) move.fluid.getAmount(), Long::sum);
        }
        Map<FluidKey, Long> stagedForced = new LinkedHashMap<>();
        for (Station station : stations) {
            if (!station.filtered) {
                continue;
            }
            for (Tank tank : station.tanks) {
                if (tank.fluid.isEmpty()) {
                    continue;
                }
                FluidKey key = FluidKey.of(tank.fluid);
                if (station.accepts(key)) {
                    continue;
                }
                long moved = movedFromTank.getOrDefault(
                    station.address + "\u0000" + tank.slot(), 0L);
                long leftover = tank.fluid.getAmount() - moved;
                if (leftover > 0) {
                    moves.add(new Move(station.address, "",
                        key.prototype().copyWithAmount((int) Math.min(leftover, Integer.MAX_VALUE)),
                        tank.slot(), -1));
                    stagedForced.merge(key, leftover, Long::sum);
                }
            }
        }
        for (Map.Entry<FluidKey, Long> entry : stagedForced.entrySet()) {
            long remaining = unresolved.getOrDefault(entry.getKey(), 0L) - entry.getValue();
            if (remaining > 0) {
                unresolved.put(entry.getKey(), remaining);
            } else {
                unresolved.remove(entry.getKey());
            }
        }
        List<FluidStack> unresolvedStacks = new ArrayList<>();
        for (Map.Entry<FluidKey, Long> entry : unresolved.entrySet()) {
            unresolvedStacks.add(entry.getKey().prototype().copyWithAmount(
                (int) Math.min(entry.getValue(), Integer.MAX_VALUE)));
        }
        return batches(moves, unresolvedStacks);
    }

    /**
     * Weak fluid merge: only the first matching tank of a station can be emptied safely,
     * because the executor drains a combined handler in slot order. Move its whole volume
     * into an existing same-fluid tank; the source slot then becomes empty.
     */
    private static void weakMerge(List<Station> stations, List<Move> moves) {
        boolean changed = true;
        while (changed) {
            changed = false;
            outer:
            for (Station sourceStation : stations) {
                // Combined copper handlers drain the smallest matching tank first, so
                // that is the only tank this planner can reliably empty.
                Map<FluidKey, Tank> smallest = new LinkedHashMap<>();
                for (Tank tank : sourceStation.tanks) {
                    if (tank.fluid.isEmpty()) {
                        continue;
                    }
                    FluidKey key = FluidKey.of(tank.fluid);
                    Tank current = smallest.get(key);
                    if (current == null || tank.fluid.getAmount() < current.fluid.getAmount()) {
                        smallest.put(key, tank);
                    }
                }
                for (Map.Entry<FluidKey, Tank> entry : smallest.entrySet()) {
                    Tank sourceTank = entry.getValue();
                    FluidKey key = entry.getKey();
                    int sourceAmount = sourceTank.fluid.getAmount();
                    if (sourceAmount <= 0) {
                        continue;
                    }
                    boolean forced = sourceStation.filtered && !sourceStation.accepts(key);
                    // Filtered acceptors first; then unfiltered fallback.
                    for (boolean filteredTarget : new boolean[] {true, false}) {
                        for (Station targetStation : stations) {
                            if (!targetStation.targetable
                                || targetStation.filtered != filteredTarget
                                || !targetStation.accepts(key)) {
                                continue;
                            }
                            for (Tank targetTank : targetStation.tanks) {
                                if (targetTank == sourceTank) {
                                    continue;
                                }
                                int free;
                                if (targetTank.matches(key)) {
                                    free = targetTank.capacity - targetTank.fluid.getAmount();
                                } else if (forced && targetTank.fluid.isEmpty()) {
                                    free = targetTank.capacity;
                                } else {
                                    continue;
                                }
                                if (free < sourceAmount) {
                                    continue;
                                }
                                FluidStack moved = key.prototype().copyWithAmount(sourceAmount);
                                sourceTank.setFluid(FluidStack.EMPTY);
                                if (targetTank.matches(key)) {
                                    targetTank.setFluid(targetTank.fluid.copyWithAmount(
                                        targetTank.fluid.getAmount() + sourceAmount));
                                } else {
                                    targetTank.setFluid(moved.copy());
                                }
                                moves.add(new Move(sourceStation.address,
                                    targetStation.address, moved,
                                    sourceTank.slot(), targetTank.slot()));
                                changed = true;
                                break outer;
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Relocate forced filter mismatches into a slot that is currently occupied by another
     * forced mismatch. This permits swaps/chains: the package network's staging acts as
     * the temporary buffer while the two source slots are drained.
     */
    private static void weakRelocateForced(List<Station> stations, List<Move> moves) {
        Map<Tank, Tank> placed = new HashMap<>();
        Set<Tank> visiting = new HashSet<>();
        for (Station station : stations) {
            for (Tank tank : station.tanks) {
                if (tank.fluid.isEmpty() || placed.containsKey(tank)) {
                    continue;
                }
                FluidKey key = FluidKey.of(tank.fluid);
                if (!station.filtered || station.accepts(key)) {
                    continue;
                }
                placeForced(station, tank, stations, placed, visiting);
            }
        }
        if (placed.isEmpty()) {
            return;
        }
        record Relocation(Tank source, Station sourceStation, Tank target,
                          Station targetStation, FluidKey key, int amount) {
        }
        List<Relocation> relocations = new ArrayList<>();
        for (Map.Entry<Tank, Tank> entry : placed.entrySet()) {
            Tank source = entry.getKey();
            Tank target = entry.getValue();
            if (source.fluid.isEmpty()) {
                continue;
            }
            Station sourceStation = stationOf(stations, source);
            Station targetStation = stationOf(stations, target);
            if (sourceStation == null || targetStation == null) {
                continue;
            }
            relocations.add(new Relocation(source, sourceStation, target, targetStation,
                FluidKey.of(source.fluid), source.fluid.getAmount()));
        }
        // Clear all sources first, then fill targets. This makes cycles work: a target
        // can be a source in the same relocation set.
        for (Relocation relocation : relocations) {
            relocation.source.setFluid(FluidStack.EMPTY);
        }
        for (Relocation relocation : relocations) {
            if (relocation.target.matches(relocation.key)) {
                relocation.target.setFluid(relocation.target.fluid.copyWithAmount(
                    relocation.target.fluid.getAmount() + relocation.amount));
            } else {
                relocation.target.setFluid(
                    relocation.key.prototype().copyWithAmount(relocation.amount));
            }
            moves.add(new Move(relocation.sourceStation.address,
                relocation.targetStation.address,
                relocation.key.prototype().copyWithAmount(relocation.amount),
                relocation.source.slot(), relocation.target.slot()));
        }
    }

    private static boolean placeForced(Station sourceStation, Tank source,
                                       List<Station> stations, Map<Tank, Tank> placed,
                                       Set<Tank> visiting) {
        if (placed.containsKey(source)) {
            return true;
        }
        if (!visiting.add(source)) {
            return false;
        }
        FluidKey key = FluidKey.of(source.fluid);
        int amount = source.fluid.getAmount();
        try {
            for (boolean filteredTarget : new boolean[] {true, false}) {
                for (Station targetStation : stations) {
                    if (!targetStation.targetable
                        || targetStation.filtered != filteredTarget
                        || !targetStation.accepts(key)) {
                        continue;
                    }
                    for (Tank target : targetStation.tanks) {
                        if (target == source || placed.containsValue(target)) {
                            continue;
                        }
                        if (target.matches(key)) {
                            if (target.capacity - target.fluid.getAmount() >= amount) {
                                placed.put(source, target);
                                return true;
                            }
                            continue;
                        }
                        if (target.fluid.isEmpty()) {
                            if (target.capacity >= amount) {
                                placed.put(source, target);
                                return true;
                            }
                            continue;
                        }
                        // Occupied target: relocate its fluid to another accepting tank.
                        // This also permits a swap with an unfiltered target, which can
                        // free the last tank for a forced filter eviction.
                        if (target.capacity < amount
                            || source.capacity < target.fluid.getAmount()) {
                            continue;
                        }
                        if (visiting.contains(target)) {
                            placed.put(source, target);
                            return true;
                        }
                        if (placeForced(targetStation, target, stations, placed, visiting)) {
                            placed.put(source, target);
                            return true;
                        }
                    }
                }
            }
            return false;
        } finally {
            visiting.remove(source);
        }
    }

    private static Station stationOf(List<Station> stations, Tank tank) {
        for (Station station : stations) {
            for (Tank candidate : station.tanks) {
                if (candidate == tank) {
                    return station;
                }
            }
        }
        return null;
    }

    private static List<Station> readStations(ServerLevel level,
                                              InboundCheckpointBlockEntity checkpoint,
                                              String stagingAddress) {
        List<Station> result = new ArrayList<>();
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
            boolean filtered = !settings.filter().isEmpty();
            Predicate<FluidStack> accepts = fluid -> !filtered
                || settings.accepts(level, FluidPackageCompat.key(fluid));
            boolean copper = station.target() instanceof VaultBlockEntity vault
                && vault.variant().kind() == VaultKind.COPPER;
            boolean gas = station.target() instanceof VaultBlockEntity vault
                && vault.variant().kind() == VaultKind.GAS;
            if (gas) {
                continue;
            }
            List<Tank> tanks = new ArrayList<>();
            boolean shared = false;
            if (copper) {
                VaultBlockEntity vault = (VaultBlockEntity) station.target();
                VaultBlockEntity controller = vault.getControllerBE() instanceof VaultBlockEntity resolved
                    ? resolved : vault;
                for (VaultBlockEntity part : controller.parts()) {
                    IFluidHandler handler = part.storage().asFluidHandler();
                    if (handler == null) {
                        continue;
                    }
                    for (int i = 0; i < handler.getTanks(); i++) {
                        tanks.add(new Tank(handler.getTankCapacity(i),
                            handler.getFluidInTank(i).copy()));
                    }
                }
            } else {
                IFluidHandler handler = station.targetFluidHandler();
                if (handler == null) {
                    continue;
                }
                // A shared-capacity multi-fluid tank exposes N "tanks" that all report
                // the total capacity. It is a valid source, but deliberately not a
                // rebalance target: assigning its type slots automatically makes the
                // planner churn mixed contents (user decision 2026-12-09). Inbound
                // sorting can still fill it through the shared-pool capacity model.
                shared = FluidTankCompat.isSharedCapacity(handler);
                for (int i = 0; i < handler.getTanks(); i++) {
                    tanks.add(new Tank(handler.getTankCapacity(i),
                        handler.getFluidInTank(i).copy()));
                }
            }
            if (!tanks.isEmpty()) {
                result.add(new Station(address, copper, tanks, !shared, shared,
                    filtered, accepts));
            }
        }
        return result;
    }

    private static Plan batches(List<Move> moves, List<FluidStack> unresolved) {
        List<FluidBatch> batches = new ArrayList<>();
        for (Move move : moves) {
            if (move.fluid.isEmpty()) {
                continue;
            }
            int max = Math.max(1, Math.min(10_000,
                FluidPackageCompat.maxPerPackage(FluidPackageCompat.key(move.fluid))));
            int remaining = move.fluid.getAmount();
            while (remaining > 0) {
                int amount = Math.min(remaining, max);
                batches.add(new FluidBatch(move.source, move.sourceTank,
                    move.target, move.targetTank,
                    move.fluid.copyWithAmount(amount)));
                remaining -= amount;
            }
        }
        return new Plan(List.copyOf(batches), List.copyOf(unresolved));
    }

    static final class Tank {
        private final int capacity;
        private FluidStack fluid;
        private long desiredAmount;
        private int slot = -1;

        Tank(int capacity, FluidStack fluid) {
            this.capacity = Math.max(0, capacity);
            this.fluid = fluid == null ? FluidStack.EMPTY : fluid;
            this.desiredAmount = this.fluid.getAmount();
        }

        private int slot() {
            return slot;
        }

        private void setFluid(FluidStack fluid) {
            this.fluid = fluid == null ? FluidStack.EMPTY : fluid;
        }

        private long free() {
            return Math.max(0, capacity - fluid.getAmount());
        }

        private boolean matches(FluidKey key) {
            return !fluid.isEmpty() && key.matches(fluid);
        }
    }

    static final class Station {
        private final String address;
        private final boolean copper;
        private final List<Tank> tanks;
        private final boolean targetable;
        private final boolean shared;
        private final boolean filtered;
        private final Predicate<FluidStack> accepts;

        Station(String address, boolean copper, List<Tank> tanks) {
            this(address, copper, tanks, copper, false, false, fluid -> true);
        }

        Station(String address, boolean copper, List<Tank> tanks,
                boolean targetable, boolean shared) {
            this(address, copper, tanks, targetable, shared, false, fluid -> true);
        }

        Station(String address, boolean copper, List<Tank> tanks,
                boolean targetable, boolean shared, boolean filtered,
                Predicate<FluidStack> accepts) {
            this.address = address;
            this.copper = copper;
            this.tanks = tanks;
            for (int i = 0; i < tanks.size(); i++) {
                if (tanks.get(i).slot < 0) {
                    tanks.get(i).slot = i;
                }
            }
            // Shared-capacity tanks are source-only by design; never let a caller
            // accidentally put them in the target candidate list.
            this.targetable = targetable && !shared;
            this.shared = shared;
            this.filtered = filtered;
            this.accepts = accepts == null ? fluid -> true : accepts;
        }

        private boolean accepts(FluidKey key) {
            return accepts.test(key.prototype());
        }

        private long amount(FluidKey key) {
            long total = 0;
            for (Tank tank : tanks) {
                if (tank.matches(key)) {
                    total += tank.fluid.getAmount();
                }
            }
            return total;
        }
    }

    private record Candidate(Station station, Tank tank) {
    }

    private static final class Surplus {
        private final Station station;
        private final Tank tank;
        private long remaining;

        private Surplus(Station station, Tank tank, long remaining) {
            this.station = station;
            this.tank = tank;
            this.remaining = remaining;
        }
    }

    private static final class Demand {
        private final Station station;
        private final Tank tank;
        private long remaining;

        private Demand(Station station, Tank tank, long remaining) {
            this.station = station;
            this.tank = tank;
            this.remaining = remaining;
        }
    }

    private record Move(String source, String target, FluidStack fluid,
                        int sourceTank, int targetTank) {
    }

    public record FluidBatch(String sourceAddress, int sourceTank,
                             String targetAddress, int targetTank,
                             FluidStack fluid) {
        public FluidBatch {
            fluid = fluid.copy();
        }
    }

    public record Plan(List<FluidBatch> batches, List<FluidStack> unresolved) {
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
