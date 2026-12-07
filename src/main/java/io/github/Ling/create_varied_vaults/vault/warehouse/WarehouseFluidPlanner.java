package io.github.Ling.create_varied_vaults.vault.warehouse;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.Ling.create_varied_vaults.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_varied_vaults.vault.data.VaultKind;
import io.github.Ling.create_varied_vaults.vault.inbound.CheckpointAddressSettings;
import io.github.Ling.create_varied_vaults.vault.inbound.FluidPackageCompat;
import io.github.Ling.create_varied_vaults.vault.inbound.InboundCheckpointBlockEntity;
import io.github.Ling.create_varied_vaults.vault.inbound.InboundNetwork;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseStationBlockEntity;

import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/**
 * 铜流体库的整理规划。
 *
 * <p>铜是专用流体容器，容量按每个方块一个槽、随等级增长。这里的分配是“出纳式”的：
 * 同种流体优先留在已有容器，其次按“该流体可用容量”从大到小装；一个包只装一种流体，
 * 且不超过流体包裹的单包上限（通常 10B）。
 */
public final class WarehouseFluidPlanner {

    private WarehouseFluidPlanner() {
    }

    public static Plan plan(ServerLevel level, InboundCheckpointBlockEntity checkpoint,
                            WarehouseTask task) {
        if (!FluidPackageCompat.available()) {
            return Plan.EMPTY;
        }
        List<Station> stations = readStations(level, checkpoint, task.stagingAddress());
        if (stations.isEmpty()) {
            return Plan.EMPTY;
        }
        Map<FluidKey, Long> totals = new LinkedHashMap<>();
        for (Station station : stations) {
            for (Map.Entry<FluidKey, Long> entry : station.contents.entrySet()) {
                totals.merge(entry.getKey(), entry.getValue(), Long::sum);
            }
        }

        List<Move> moves = new ArrayList<>();
        List<FluidStack> unresolved = new ArrayList<>();
        for (Map.Entry<FluidKey, Long> entry : totals.entrySet()) {
            FluidKey key = entry.getKey();
            long total = entry.getValue();
            FluidStack prototype = key.prototype();

            List<Station> targets = new ArrayList<>();
            for (Station station : stations) {
                if (!station.copper) {
                    continue;
                }
                long capacity = station.capacityFor(prototype);
                if (capacity > 0) {
                    targets.add(station);
                }
            }
            // Largest usable capacity first. A station already holding this fluid has
            // its existing amount included in capacityFor().
            targets.sort(Comparator
                .comparingLong((Station s) -> s.capacityFor(prototype)).reversed()
                .thenComparing(s -> s.address));

            long remaining = total;
            Map<Station, Long> desired = new LinkedHashMap<>();
            for (Station target : targets) {
                if (remaining <= 0) {
                    break;
                }
                long capacity = target.capacityFor(prototype);
                long take = Math.min(capacity, remaining);
                if (take > 0) {
                    desired.put(target, take);
                    remaining -= take;
                }
            }
            if (remaining > 0) {
                unresolved.add(prototype.copyWithAmount(
                    (int) Math.min(remaining, Integer.MAX_VALUE)));
            }

            // Everything above its desired final amount is a source; everything below is demand.
            List<Surplus> surplus = new ArrayList<>();
            for (Station station : stations) {
                long current = station.amount(key);
                long keep = station.copper ? desired.getOrDefault(station, 0L) : 0L;
                long move = current - keep;
                if (move > 0) {
                    surplus.add(new Surplus(station, move));
                }
            }
            List<Demand> demand = new ArrayList<>();
            for (Station station : targets) {
                long current = station.amount(key);
                long keep = desired.getOrDefault(station, 0L);
                if (keep > current) {
                    demand.add(new Demand(station, keep - current));
                }
            }
            int surplusIndex = 0;
            int demandIndex = 0;
            while (surplusIndex < surplus.size() && demandIndex < demand.size()) {
                Surplus source = surplus.get(surplusIndex);
                Demand target = demand.get(demandIndex);
                long moved = Math.min(source.remaining, target.remaining);
                if (moved <= 0) {
                    if (source.remaining <= 0) {
                        surplusIndex++;
                    } else {
                        demandIndex++;
                    }
                    continue;
                }
                moves.add(new Move(source.station.address, target.station.address,
                    prototype.copyWithAmount((int) Math.min(moved, Integer.MAX_VALUE))));
                source.remaining -= moved;
                target.remaining -= moved;
                if (source.remaining <= 0) {
                    surplusIndex++;
                }
                if (target.remaining <= 0) {
                    demandIndex++;
                }
            }
        }
        return batches(moves, unresolved);
    }

    private static final class Surplus {
        private final Station station;
        private long remaining;

        private Surplus(Station station, long remaining) {
            this.station = station;
            this.remaining = remaining;
        }
    }

    private static final class Demand {
        private final Station station;
        private long remaining;

        private Demand(Station station, long remaining) {
            this.station = station;
            this.remaining = remaining;
        }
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
            IFluidHandler handler = station.targetFluidHandler();
            if (handler == null) {
                continue;
            }
            boolean copper = station.target() instanceof VaultBlockEntity vault
                && vault.variant().kind() == VaultKind.COPPER;
            Map<FluidKey, Long> contents = new LinkedHashMap<>();
            for (int tank = 0; tank < handler.getTanks(); tank++) {
                FluidStack fluid = handler.getFluidInTank(tank);
                if (!fluid.isEmpty()) {
                    contents.merge(FluidKey.of(fluid), (long) fluid.getAmount(), Long::sum);
                }
            }
            result.add(new Station(address, handler, copper, contents));
        }
        return result;
    }

    private static Plan batches(List<Move> moves, List<FluidStack> unresolved) {
        Map<String, List<FluidStack>> grouped = new LinkedHashMap<>();
        for (Move move : moves) {
            if (move.fluid.isEmpty()) {
                continue;
            }
            int max = Math.max(1, Math.min(10_000,
                FluidPackageCompat.maxPerPackage(FluidPackageCompat.key(move.fluid))));
            int remaining = move.fluid.getAmount();
            while (remaining > 0) {
                int amount = Math.min(remaining, max);
                grouped.computeIfAbsent(move.source + "\u0000" + move.target,
                        ignored -> new ArrayList<>())
                    .add(move.fluid.copyWithAmount(amount));
                remaining -= amount;
            }
        }
        List<FluidBatch> batches = new ArrayList<>();
        for (Map.Entry<String, List<FluidStack>> entry : grouped.entrySet()) {
            String[] parts = entry.getKey().split("\u0000", 2);
            for (FluidStack fluid : entry.getValue()) {
                batches.add(new FluidBatch(parts[0], parts[1], fluid));
            }
        }
        return new Plan(List.copyOf(batches), List.copyOf(unresolved));
    }

    private static final class Station {
        private final String address;
        private final IFluidHandler handler;
        private final boolean copper;
        private final Map<FluidKey, Long> contents;

        private Station(String address, IFluidHandler handler, boolean copper,
                        Map<FluidKey, Long> contents) {
            this.address = address;
            this.handler = handler;
            this.copper = copper;
            this.contents = contents;
        }

        private long amount(FluidKey key) {
            return contents.getOrDefault(key, 0L);
        }

        private long capacityFor(FluidStack prototype) {
            long existing = 0;
            for (int tank = 0; tank < handler.getTanks(); tank++) {
                FluidStack fluid = handler.getFluidInTank(tank);
                if (!fluid.isEmpty() && FluidStack.isSameFluidSameComponents(fluid, prototype)) {
                    existing += fluid.getAmount();
                }
            }
            int free = handler.fill(prototype.copyWithAmount(Integer.MAX_VALUE), FluidAction.SIMULATE);
            return existing + free;
        }
    }

    private record Move(String source, String target, FluidStack fluid) {
    }

    public record FluidBatch(String sourceAddress, String targetAddress, FluidStack fluid) {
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
