package io.github.Ling.create_varied_vaults.vault.warehouse;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.Ling.create_varied_vaults.vault.inbound.CheckpointAddressSettings;
import io.github.Ling.create_varied_vaults.vault.inbound.InboundCheckpointBlockEntity;
import io.github.Ling.create_varied_vaults.vault.inbound.InboundNetwork;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseStationBlockEntity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/**
 * 同类归并的只读规划器。
 *
 * <p>先按检查站地址过滤筛选“能接受该物品且已经拥有该物品”的仓库，再选优先级最高/顺序最靠前的目标。
 * 其余拥有同物品的仓库都是源。源仓库自己的过滤是否接受物品不改变它作为源，因此：
 * A 有 200 个木板但过滤拒绝木板、B 有 1 个木板且接受木板时，目标仍是 B，A 会被搬走。
 *
 * <p>如果没有任何“已拥有且接受”的仓库，就不做任何移动；这符合“不主动把物品搬到没有同类的地方”。
 */
public final class ConsolidationPlanner {

    private ConsolidationPlanner() {
    }

    public static Move findMove(ServerLevel level, InboundCheckpointBlockEntity checkpoint) {
        Map<String, AddressStock> byAddress = new LinkedHashMap<>();
        for (String address : checkpoint.addresses()) {
            WarehouseStationBlockEntity station = InboundNetwork.station(level, checkpoint.frequency(), address);
            if (station == null) {
                continue;
            }
            CheckpointAddressSettings settings = checkpoint.addressSettings(address);
            if (!settings.enabled()) {
                continue;
            }
            WarehouseSnapshot.Builder builder = WarehouseSnapshot.builder();
            for (ItemStack stack : station.stockContents()) {
                builder.add(stack);
            }
            WarehouseSnapshot snapshot = builder.build(level.getGameTime(), 0, true);
            if (!snapshot.items().isEmpty()) {
                byAddress.put(address, new AddressStock(address, station, settings, snapshot));
            }
        }
        if (byAddress.size() < 2) {
            return null;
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

        Move best = null;
        for (List<Holding> holdings : holdingsByItem.values()) {
            if (holdings.size() < 2) {
                continue;
            }
            List<Holding> targets = new ArrayList<>();
            for (Holding holding : holdings) {
                if (holding.accepts()) {
                    long free = holding.stock().station().capacitySnapshot().freeFor(holding.prototype());
                    if (free > 0) {
                        targets.add(holding);
                    }
                }
            }
            if (targets.isEmpty()) {
                continue;
            }
            targets.sort(targetComparator());
            Holding target = targets.get(0);

            for (Holding source : holdings) {
                if (source == target) {
                    continue;
                }
                long free = target.stock().station().capacitySnapshot().freeFor(source.prototype());
                if (free <= 0) {
                    continue;
                }
                int maxPerPackage = Math.max(1, source.prototype().getMaxStackSize()) * 9;
                int amount = (int) Math.min(Math.min(source.amount(), free), maxPerPackage);
                if (amount <= 0) {
                    continue;
                }
                Move candidate = new Move(source.stock().address(), target.stock().address(),
                    source.prototype(), amount);
                if (best == null || source.amount() > best.amount()) {
                    best = candidate;
                }
            }
        }
        return best;
    }

    private static Comparator<Holding> targetComparator() {
        return Comparator
            .comparingInt((Holding h) -> h.stock().settings().priority()).reversed()
            .thenComparingInt(h -> h.stock().settings().order())
            .thenComparing(h -> h.stock().address());
    }

    public record Move(String sourceAddress, String targetAddress, ItemStack stack, int amount) {
    }

    private record AddressStock(String address, WarehouseStationBlockEntity station,
                                CheckpointAddressSettings settings, WarehouseSnapshot snapshot) {
    }

    private record Holding(AddressStock stock, ItemStack prototype, long amount, boolean accepts) {
    }
}
