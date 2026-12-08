package io.github.Ling.create_vault_logistics.vault.warehouse;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * 某个仓库在某一 tick 的库存快照。
 *
 * <p>这是“同一时刻的类型-数量表”，不是槽位镜像。整理规划只关心类型和总数，不需要知道物品在哪个槽。
 * 物品按 {@link StockKey} 聚合，流体按 {@link FluidKey} 聚合；数量用 {@code long}，黄铜库也不会溢出。
 *
 * <p>{@link #version()} 只在内容或 present 变化时递增；单纯重新审计不会递增，方便判断“有没有变化”。
 */
public final class WarehouseSnapshot {

    public static final WarehouseSnapshot EMPTY = new WarehouseSnapshot(
        Map.of(), Map.of(), Map.of(), 0, 0, false);

    private final Map<StockKey, Long> items;
    private final Map<FluidKey, Long> fluids;
    /** Gas entries use CCB's virtual gas ItemStack as the key so core code needs no CCB types. */
    private final Map<ItemStack, Long> gases;
    private final long version;
    private final long auditedAt;
    private final boolean present;

    private WarehouseSnapshot(Map<StockKey, Long> items, Map<FluidKey, Long> fluids,
                              Map<ItemStack, Long> gases,
                              long version, long auditedAt, boolean present) {
        this.items = Collections.unmodifiableMap(new LinkedHashMap<>(items));
        this.fluids = Collections.unmodifiableMap(new LinkedHashMap<>(fluids));
        this.gases = Collections.unmodifiableMap(new LinkedHashMap<>(gases));
        this.version = version;
        this.auditedAt = auditedAt;
        this.present = present;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Map<StockKey, Long> items() {
        return items;
    }

    public Map<FluidKey, Long> fluids() {
        return fluids;
    }

    public Map<ItemStack, Long> gases() {
        return gases;
    }

    public long version() {
        return version;
    }

    public long auditedAt() {
        return auditedAt;
    }

    public boolean present() {
        return present;
    }

    public int itemTypes() {
        return items.size();
    }

    public int fluidTypes() {
        return fluids.size();
    }

    public int gasTypes() {
        return gases.size();
    }

    public long totalItems() {
        long total = 0;
        for (long amount : items.values()) {
            total += amount;
        }
        return total;
    }

    public long totalFluidAmount() {
        long total = 0;
        for (long amount : fluids.values()) {
            total += amount;
        }
        return total;
    }

    public long totalGasAmount() {
        long total = 0;
        for (long amount : gases.values()) {
            total += amount;
        }
        return total;
    }

    public long count(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        for (Map.Entry<StockKey, Long> entry : items.entrySet()) {
            if (entry.getKey().matches(stack)) {
                return entry.getValue();
            }
        }
        return 0;
    }

    public long amount(FluidStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        for (Map.Entry<FluidKey, Long> entry : fluids.entrySet()) {
            if (entry.getKey().matches(stack)) {
                return entry.getValue();
            }
        }
        return 0;
    }

    public long gasAmount(ItemStack virtualGas) {
        if (virtualGas.isEmpty()) {
            return 0;
        }
        for (Map.Entry<ItemStack, Long> entry : gases.entrySet()) {
            if (ItemStack.isSameItemSameComponents(entry.getKey(), virtualGas)) {
                return entry.getValue();
            }
        }
        return 0;
    }

    /** 内容或存在状态是否相同；不比较审计时间。 */
    public boolean sameContents(WarehouseSnapshot other) {
        return other != null && present == other.present
            && items.equals(other.items) && fluids.equals(other.fluids)
            && sameGasContents(other.gases);
    }

    private boolean sameGasContents(Map<ItemStack, Long> other) {
        if (gases.size() != other.size()) {
            return false;
        }
        for (Map.Entry<ItemStack, Long> entry : gases.entrySet()) {
            long amount = other.entrySet().stream()
                .filter(candidate -> ItemStack.isSameItemSameComponents(
                    candidate.getKey(), entry.getKey()))
                .mapToLong(Map.Entry::getValue).findFirst().orElse(Long.MIN_VALUE);
            if (amount != entry.getValue()) {
                return false;
            }
        }
        return true;
    }

    /** 内容没变，只刷新审计时间。 */
    public WarehouseSnapshot refreshed(long tick, boolean stillPresent) {
        return new WarehouseSnapshot(items, fluids, gases, version, tick, stillPresent);
    }

    /** 用新的版本号/审计时间包装当前内容（内容通常来自一次新的真实扫描）。 */
    public WarehouseSnapshot withVersion(long newVersion, long tick, boolean stillPresent) {
        return new WarehouseSnapshot(items, fluids, gases, newVersion, tick, stillPresent);
    }

    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("Version", version);
        tag.putLong("AuditedAt", auditedAt);
        tag.putBoolean("Present", present);

        ListTag itemList = new ListTag();
        for (Map.Entry<StockKey, Long> entry : items.entrySet()) {
            if (entry.getValue() <= 0) {
                continue;
            }
            CompoundTag itemTag = new CompoundTag();
            itemTag.put("Stack", entry.getKey().prototype().saveOptional(registries));
            itemTag.putLong("Count", entry.getValue());
            itemList.add(itemTag);
        }
        tag.put("Items", itemList);

        ListTag fluidList = new ListTag();
        for (Map.Entry<FluidKey, Long> entry : fluids.entrySet()) {
            if (entry.getValue() <= 0) {
                continue;
            }
            CompoundTag fluidTag = new CompoundTag();
            fluidTag.put("Fluid", entry.getKey().prototype().saveOptional(registries));
            fluidTag.putLong("Count", entry.getValue());
            fluidList.add(fluidTag);
        }
        tag.put("Fluids", fluidList);

        ListTag gasList = new ListTag();
        for (Map.Entry<ItemStack, Long> entry : gases.entrySet()) {
            if (entry.getValue() <= 0) {
                continue;
            }
            CompoundTag gasTag = new CompoundTag();
            gasTag.put("Stack", entry.getKey().saveOptional(registries));
            gasTag.putLong("Count", entry.getValue());
            gasList.add(gasTag);
        }
        tag.put("Gases", gasList);
        return tag;
    }

    public static WarehouseSnapshot load(CompoundTag tag, HolderLookup.Provider registries) {
        Builder builder = builder();
        ListTag items = tag.getList("Items", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) {
            CompoundTag entry = items.getCompound(i);
            ItemStack stack = ItemStack.parseOptional(registries, entry.getCompound("Stack"));
            long count = entry.getLong("Count");
            if (!stack.isEmpty() && count > 0) {
                builder.add(stack, count);
            }
        }
        ListTag fluids = tag.getList("Fluids", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < fluids.size(); i++) {
            CompoundTag entry = fluids.getCompound(i);
            FluidStack stack = FluidStack.parseOptional(registries, entry.getCompound("Fluid"));
            long count = entry.getLong("Count");
            if (!stack.isEmpty() && count > 0) {
                builder.add(stack, count);
            }
        }
        ListTag gases = tag.getList("Gases", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < gases.size(); i++) {
            CompoundTag entry = gases.getCompound(i);
            ItemStack stack = ItemStack.parseOptional(registries, entry.getCompound("Stack"));
            long count = entry.getLong("Count");
            if (!stack.isEmpty() && count > 0) {
                builder.addGas(stack, count);
            }
        }
        return builder.build(
            tag.getLong("AuditedAt"),
            tag.getLong("Version"),
            tag.getBoolean("Present"));
    }

    public static final class Builder {

        private final Map<StockKey, Long> items = new LinkedHashMap<>();
        private final Map<FluidKey, Long> fluids = new LinkedHashMap<>();
        private final Map<ItemStack, Long> gases = new LinkedHashMap<>();

        private Builder() {
        }

        public Builder add(ItemStack stack) {
            if (!stack.isEmpty() && stack.getCount() > 0) {
                add(stack, stack.getCount());
            }
            return this;
        }

        public Builder add(ItemStack stack, long amount) {
            if (stack.isEmpty() || amount <= 0) {
                return this;
            }
            StockKey key = StockKey.of(stack);
            items.merge(key, amount, Long::sum);
            return this;
        }

        public Builder add(FluidStack stack) {
            if (!stack.isEmpty() && stack.getAmount() > 0) {
                add(stack, stack.getAmount());
            }
            return this;
        }

        public Builder add(FluidStack stack, long amount) {
            if (stack.isEmpty() || amount <= 0) {
                return this;
            }
            FluidKey key = FluidKey.of(stack);
            fluids.merge(key, amount, Long::sum);
            return this;
        }

        public Builder addGas(ItemStack virtualGas, long amount) {
            if (virtualGas.isEmpty() || amount <= 0) {
                return this;
            }
            ItemStack key = virtualGas.copyWithCount(1);
            for (Map.Entry<ItemStack, Long> entry : gases.entrySet()) {
                if (ItemStack.isSameItemSameComponents(entry.getKey(), key)) {
                    entry.setValue(entry.getValue() + amount);
                    return this;
                }
            }
            gases.put(key, amount);
            return this;
        }

        public boolean isEmpty() {
            return items.isEmpty() && fluids.isEmpty() && gases.isEmpty();
        }

        public WarehouseSnapshot build(long auditedAt, long version, boolean present) {
            return new WarehouseSnapshot(items, fluids, gases, version, auditedAt, present);
        }
    }
}
