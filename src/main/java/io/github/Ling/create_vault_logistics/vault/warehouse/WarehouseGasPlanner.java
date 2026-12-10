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

import net.minecraft.world.item.ItemStack;

/**
 * 气密库的气体整理规划。
 *
 * <p>每个气密库方块是一个气体槽，只能放一种气体；这里按“槽”分配，不按站点总容量分配。
 * 气体用 CCB 的 virtual gas ItemStack 表示，核心代码不依赖 CCB 类型。
 */
public final class WarehouseGasPlanner {

    private WarehouseGasPlanner() {
    }

    public static Plan plan(List<Station> stations) {
        return plan(stations, WarehouseMergeMode.STRONG);
    }

    public static Plan plan(List<Station> stations, WarehouseMergeMode mergeMode) {
        if (stations.isEmpty()) {
            return Plan.EMPTY;
        }
        boolean strong = mergeMode == WarehouseMergeMode.STRONG;
        // Gas handlers drain in tank order. Weak merge first empties the first matching
        // tank into another existing tank of the same gas; this is what actually frees a
        // type slot, instead of relying on a later aggregate allocation.
        List<Move> moves = new ArrayList<>();
        if (!strong) {
            weakMerge(stations, moves);
            weakRelocateForced(stations, moves);
        }
        Map<ItemStack, Long> totals = new LinkedHashMap<>();
        for (Station station : stations) {
            for (Tank tank : station.tanks) {
                if (tank.amount <= 0 || tank.gas.isEmpty()) {
                    continue;
                }
                ItemStack key = tank.gas.copyWithCount(1);
                ItemStack found = findKey(totals, key);
                if (found == null) {
                    totals.put(key, tank.amount);
                } else {
                    totals.put(found, totals.get(found) + tank.amount);
                }
            }
        }

        Map<Tank, ItemStack> assigned = new HashMap<>();
        Map<ItemStack, Long> unresolved = new LinkedHashMap<>();
        List<ItemStack> keys = new ArrayList<>(totals.keySet());
        keys.sort(Comparator
            .comparingLong((ItemStack key) -> totals.getOrDefault(key, 0L)).reversed()
            .thenComparing(Object::toString));

        for (ItemStack key : keys) {
            long remaining = totals.getOrDefault(key, 0L);
            // A filter mismatch is a forced eviction: even WEAK merge may use an
            // empty tank for it, otherwise the rejected gas has no way out.
            long mustMove = 0;
            for (Station station : stations) {
                long amount = station.amount(key);
                if (amount <= 0) {
                    continue;
                }
                if (!station.air) {
                    // A non-air source is not a valid long-term home for gas.
                    mustMove += amount;
                } else if (station.filtered && !station.accepts(key)) {
                    mustMove += amount;
                }
            }
            boolean forced = mustMove > 0;
            // Best-fit by slot size: choose the largest eligible tanks first, then
            // progressively smaller ones. This minimises the number of occupied slots
            // and consolidates gas out of small tanks when a larger tank can hold it.
            List<Candidate> candidates = new ArrayList<>();
            for (Station station : stations) {
                if (!station.air || !station.accepts(key)) {
                    continue;
                }
                for (Tank tank : station.tanks) {
                    if (tank.matches(key)
                        || ((strong || forced) && tank.isEmpty()
                            && !assigned.containsKey(tank))) {
                        candidates.add(new Candidate(station, tank));
                    }
                }
            }
            // An explicitly filtered station is a better home than an unfiltered
            // fallback: prefer it, then use capacity/free space as the tie-breaker.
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
                if (desired <= 0) {
                    continue;
                }
                tank.desired = desired;
                assigned.put(tank, key);
                remaining -= desired;
            }
            if (remaining > 0 && forced) {
                merge(unresolved, key, Math.min(remaining, mustMove));
            }
        }

        for (ItemStack key : keys) {
            List<Surplus> surplus = new ArrayList<>();
            List<Demand> demand = new ArrayList<>();
            for (Station station : stations) {
                for (Tank tank : station.tanks) {
                    if (!tank.matches(key)) {
                        continue;
                    }
                    long desired = assigned.get(tank) != null
                        && sameGas(assigned.get(tank), key) ? tank.desired : 0;
                    long delta = tank.amount - desired;
                    if (delta > 0) {
                        surplus.add(new Surplus(station, tank, delta));
                    } else if (delta < 0) {
                        demand.add(new Demand(station, tank, -delta));
                    }
                }
                // Empty tanks assigned to this gas create demand even though they
                // currently contain nothing.
                for (Tank tank : station.tanks) {
                    if (!tank.isEmpty() || assigned.get(tank) == null
                        || !sameGas(assigned.get(tank), key)) {
                        continue;
                    }
                    if (tank.desired > 0) {
                        demand.add(new Demand(station, tank, tank.desired));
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
                        key.copyWithCount(1), moved,
                        source.tank.slot, target.tank.slot));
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
        // Forced filter evictions must leave even when no target has a free type slot.
        // Send the unassigned remainder to staging; it becomes an ordinary staging
        // balloon and never blocks the item/fluid paths.
        Map<String, Long> movedFromTank = new HashMap<>();
        for (Move move : moves) {
            movedFromTank.merge(move.source + "\u0000" + move.sourceTank, move.amount, Long::sum);
        }
        for (Station station : stations) {
            for (Tank tank : station.tanks) {
                if (tank.amount <= 0) {
                    continue;
                }
                ItemStack key = tank.gas.copyWithCount(1);
                if (station.air && (!station.filtered || station.accepts(key))) {
                    continue;
                }
                long moved = movedFromTank.getOrDefault(
                    station.address + "\u0000" + tank.slot, 0L);
                long leftover = tank.amount - moved;
                if (leftover > 0) {
                    moves.add(new Move(station.address, "", key, leftover, tank.slot, -1));
                }
            }
        }
        unresolved.clear();
        return batches(moves, unresolved);
    }

    /**
     * Weak gas merge: handlers drain gas in tank order, so only the first matching tank
     * can be emptied safely. Move its whole amount into an existing same-gas tank (or an
     * empty tank when the source is a forced filter eviction).
     */
    private static void weakMerge(List<Station> stations, List<Move> moves) {
        boolean changed = true;
        while (changed) {
            changed = false;
            outer:
            for (Station sourceStation : stations) {
                List<Tank> firstPerGas = new ArrayList<>();
                for (Tank tank : sourceStation.tanks) {
                    if (tank.isEmpty()) {
                        continue;
                    }
                    boolean seen = false;
                    for (Tank first : firstPerGas) {
                        if (sameGas(first.gas, tank.gas)) {
                            seen = true;
                            break;
                        }
                    }
                    if (!seen) {
                        firstPerGas.add(tank);
                    }
                }
                for (Tank sourceTank : firstPerGas) {
                    ItemStack key = sourceTank.gas.copyWithCount(1);
                    long amount = sourceTank.amount;
                    if (amount <= 0) {
                        continue;
                    }
                    boolean forced = !sourceStation.air
                        || (sourceStation.filtered && !sourceStation.accepts(key));
                    for (boolean filteredTarget : new boolean[] {true, false}) {
                        for (Station targetStation : stations) {
                            if (!targetStation.air
                                || targetStation.filtered != filteredTarget
                                || !targetStation.accepts(key)) {
                                continue;
                            }
                            for (Tank targetTank : targetStation.tanks) {
                                if (targetTank == sourceTank) {
                                    continue;
                                }
                                long free;
                                if (targetTank.matches(key)) {
                                    free = targetTank.capacity - targetTank.amount;
                                } else if (forced && targetTank.isEmpty()) {
                                    free = targetTank.capacity;
                                } else {
                                    continue;
                                }
                                if (free < amount) {
                                    continue;
                                }
                                sourceTank.set(ItemStack.EMPTY, 0);
                                targetTank.set(key, targetTank.amount + amount);
                                moves.add(new Move(sourceStation.address,
                                    targetStation.address, key, amount,
                                    sourceTank.slot, targetTank.slot));
                                changed = true;
                                break outer;
                            }
                        }
                    }
                }
            }
        }
    }

    private static void weakRelocateForced(List<Station> stations, List<Move> moves) {
        Map<Tank, Tank> placed = new HashMap<>();
        Set<Tank> visiting = new HashSet<>();
        for (Station station : stations) {
            for (Tank tank : station.tanks) {
                if (tank.isEmpty() || placed.containsKey(tank)) {
                    continue;
                }
                ItemStack key = tank.gas.copyWithCount(1);
                if (station.air && (!station.filtered || station.accepts(key))) {
                    continue;
                }
                placeForced(station, tank, stations, placed, visiting);
            }
        }
        if (placed.isEmpty()) {
            return;
        }
        record Relocation(Tank source, Station sourceStation, Tank target,
                          Station targetStation, ItemStack key, long amount) {
        }
        List<Relocation> relocations = new ArrayList<>();
        for (Map.Entry<Tank, Tank> entry : placed.entrySet()) {
            Tank source = entry.getKey();
            Station sourceStation = stationOf(stations, source);
            Station targetStation = stationOf(stations, entry.getValue());
            if (source.isEmpty() || sourceStation == null || targetStation == null) {
                continue;
            }
            relocations.add(new Relocation(source, sourceStation, entry.getValue(),
                targetStation, source.gas.copyWithCount(1), source.amount));
        }
        for (Relocation relocation : relocations) {
            relocation.source.set(ItemStack.EMPTY, 0);
        }
        for (Relocation relocation : relocations) {
            relocation.target.set(relocation.key,
                relocation.target.amount + relocation.amount);
            moves.add(new Move(relocation.sourceStation.address,
                relocation.targetStation.address, relocation.key, relocation.amount,
                relocation.source.slot, relocation.target.slot));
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
        ItemStack key = source.gas.copyWithCount(1);
        long amount = source.amount;
        try {
            for (boolean filteredTarget : new boolean[] {true, false}) {
                for (Station targetStation : stations) {
                    if (!targetStation.air
                        || targetStation.filtered != filteredTarget
                        || !targetStation.accepts(key)) {
                        continue;
                    }
                    for (Tank target : targetStation.tanks) {
                        if (target == source || placed.containsValue(target)) {
                            continue;
                        }
                        if (target.matches(key)) {
                            if (target.capacity - target.amount >= amount) {
                                placed.put(source, target);
                                return true;
                            }
                            continue;
                        }
                        if (target.isEmpty()) {
                            if (target.capacity >= amount) {
                                placed.put(source, target);
                                return true;
                            }
                            continue;
                        }
                        // The target is occupied but there is no empty tank. Try to
                        // relocate its gas to another accepting tank; this also permits
                        // swaps with an unfiltered target, which is what frees the last
                        // type slot for a forced filter eviction.
                        if (target.capacity < amount || source.capacity < target.amount) {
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

    private static Plan batches(List<Move> moves, Map<ItemStack, Long> unresolved) {
        List<Batch> batches = new ArrayList<>();
        for (Move move : moves) {
            batches.add(new Batch(move.source, move.sourceTank,
                move.target, move.targetTank, move.gas, move.amount));
        }
        List<GasContent> unresolvedContent = new ArrayList<>();
        for (Map.Entry<ItemStack, Long> entry : unresolved.entrySet()) {
            unresolvedContent.add(new GasContent(entry.getKey(), entry.getValue()));
        }
        return new Plan(List.copyOf(batches), List.copyOf(unresolvedContent));
    }

    private static ItemStack findKey(Map<ItemStack, Long> map, ItemStack key) {
        for (ItemStack existing : map.keySet()) {
            if (sameGas(existing, key)) {
                return existing;
            }
        }
        return null;
    }

    private static boolean sameGas(ItemStack a, ItemStack b) {
        return !a.isEmpty() && !b.isEmpty() && ItemStack.isSameItemSameComponents(a, b);
    }

    private static void merge(Map<ItemStack, Long> map, ItemStack key, long amount) {
        ItemStack found = findKey(map, key);
        if (found == null) {
            map.put(key.copyWithCount(1), amount);
        } else {
            map.put(found, map.get(found) + amount);
        }
    }

    public static final class Tank {
        private final long capacity;
        private ItemStack gas;
        private long amount;
        private long desired;
        private int slot = -1;

        public Tank(long capacity, ItemStack gas, long amount) {
            this.capacity = Math.max(0, capacity);
            this.gas = gas == null ? ItemStack.EMPTY : gas.copyWithCount(1);
            this.amount = Math.max(0, Math.min(amount, capacity));
            this.desired = this.amount;
        }

        private void set(ItemStack gas, long amount) {
            this.gas = gas == null ? ItemStack.EMPTY : gas.copyWithCount(1);
            this.amount = Math.max(0, Math.min(amount, capacity));
            this.desired = this.amount;
        }

        public long free() {
            return Math.max(0, capacity - amount);
        }

        public boolean isEmpty() {
            return gas.isEmpty() || amount <= 0;
        }

        public boolean matches(ItemStack key) {
            return sameGas(gas, key);
        }
    }

    public record Station(String address, boolean air, List<Tank> tanks,
                          Predicate<ItemStack> accepts, boolean filtered) {
        public Station {
            tanks = List.copyOf(tanks);
            for (int i = 0; i < tanks.size(); i++) {
                if (tanks.get(i).slot < 0) {
                    tanks.get(i).slot = i;
                }
            }
            accepts = accepts == null ? key -> true : accepts;
        }

        public Station(String address, boolean air, List<Tank> tanks,
                       Predicate<ItemStack> accepts) {
            this(address, air, tanks, accepts, false);
        }

        public Station(String address, boolean air, List<Tank> tanks) {
            this(address, air, tanks, key -> true, false);
        }

        public boolean accepts(ItemStack key) {
            return accepts.test(key);
        }

        private long amount(ItemStack key) {
            long total = 0;
            for (Tank tank : tanks) {
                if (tank.matches(key)) {
                    total += tank.amount;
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

    private record Move(String source, String target, ItemStack gas, long amount,
                        int sourceTank, int targetTank) {
    }

    public record Batch(String sourceAddress, int sourceTank,
                        String targetAddress, int targetTank,
                        ItemStack gas, long amount) {
        public Batch {
            gas = gas.copyWithCount(1);
            amount = Math.max(1, amount);
        }
    }

    public record Plan(List<Batch> batches, List<GasContent> unresolved) {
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
