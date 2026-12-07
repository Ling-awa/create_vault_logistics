package io.github.Ling.create_vault_logistics.vault.capacity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/** 容量快照的构造入口，以及通用 IItemHandler / 特殊仓库的实现。 */
public final class CapacitySnapshots {

    private CapacitySnapshots() {
    }

    public static CapacitySnapshot empty() {
        return new EmptySnapshot();
    }

    /**
     * 通用物品槽快照：复制所有槽位，按标准堆叠规则模拟。
     * 只适用于普通物品槽；黄铜/坚固板应由对应存储重写 capacitySnapshot()。
     */
    public static CapacitySnapshot forItemHandler(IItemHandler handler) {
        int slots = handler.getSlots();
        ItemStack[] copies = new ItemStack[slots];
        int[] limits = new int[slots];
        for (int slot = 0; slot < slots; slot++) {
            copies[slot] = handler.getStackInSlot(slot).copy();
            limits[slot] = handler.getSlotLimit(slot);
        }
        return new ItemSlotSnapshot(copies, limits);
    }

    public static CapacitySnapshot sturdy(int remainingItems) {
        return new SturdySnapshot(Math.max(0, remainingItems));
    }

    public static CapacitySnapshot brass(List<ItemStack> prototypes, List<Integer> amounts, int freeTypes) {
        return new BrassSnapshot(prototypes, amounts, Math.max(0, freeTypes));
    }

    public static CapacitySnapshot composite(List<CapacitySnapshot> parts) {
        List<CapacitySnapshot> copies = new ArrayList<>(parts.size());
        for (CapacitySnapshot part : parts) {
            copies.add(part.copy());
        }
        return new CompositeSnapshot(copies);
    }

    private static final class EmptySnapshot implements CapacitySnapshot {
        @Override
        public long insert(ItemStack stack) {
            return 0;
        }

        @Override
        public CapacitySnapshot copy() {
            return this;
        }
    }

    private static final class ItemSlotSnapshot implements CapacitySnapshot {
        private final ItemStack[] slots;
        private final int[] limits;

        private ItemSlotSnapshot(ItemStack[] slots, int[] limits) {
            this.slots = slots;
            this.limits = limits;
        }

        @Override
        public long insert(ItemStack stack) {
            if (stack.isEmpty()) {
                return 0;
            }
            int remaining = stack.getCount();
            int accepted = 0;
            for (int slot = 0; slot < slots.length && remaining > 0; slot++) {
                ItemStack existing = slots[slot];
                int limit = Math.max(1, limits[slot]);
                if (existing.isEmpty()) {
                    int add = Math.min(remaining, Math.min(stack.getMaxStackSize(), limit));
                    if (add <= 0) {
                        continue;
                    }
                    slots[slot] = stack.copyWithCount(add);
                    remaining -= add;
                    accepted += add;
                } else if (ItemStack.isSameItemSameComponents(existing, stack)) {
                    int max = Math.min(limit, Math.max(1, existing.getMaxStackSize()));
                    int add = Math.min(remaining, Math.max(0, max - existing.getCount()));
                    if (add <= 0) {
                        continue;
                    }
                    slots[slot] = existing.copyWithCount(existing.getCount() + add);
                    remaining -= add;
                    accepted += add;
                }
            }
            return accepted;
        }

        @Override
        public CapacitySnapshot copy() {
            ItemStack[] copySlots = new ItemStack[slots.length];
            for (int i = 0; i < slots.length; i++) {
                copySlots[i] = slots[i].copy();
            }
            return new ItemSlotSnapshot(copySlots, limits.clone());
        }
    }

    private static final class SturdySnapshot implements CapacitySnapshot {
        private int remaining;

        private SturdySnapshot(int remaining) {
            this.remaining = remaining;
        }

        @Override
        public long insert(ItemStack stack) {
            if (stack.isEmpty() || remaining <= 0) {
                return 0;
            }
            int accepted = Math.min(stack.getCount(), remaining);
            remaining -= accepted;
            return accepted;
        }

        @Override
        public CapacitySnapshot copy() {
            return new SturdySnapshot(remaining);
        }
    }

    private static final class BrassSnapshot implements CapacitySnapshot {
        private final List<ItemStack> prototypes;
        private final List<Integer> amounts;
        private int freeTypes;

        private BrassSnapshot(List<ItemStack> prototypes, List<Integer> amounts, int freeTypes) {
            this.prototypes = new ArrayList<>(prototypes.size());
            for (ItemStack prototype : prototypes) {
                this.prototypes.add(prototype.copyWithCount(1));
            }
            this.amounts = new ArrayList<>(amounts);
            this.freeTypes = freeTypes;
        }

        @Override
        public long insert(ItemStack stack) {
            if (stack.isEmpty() || stack.getCount() <= 0) {
                return 0;
            }
            for (int i = 0; i < prototypes.size(); i++) {
                if (!ItemStack.isSameItemSameComponents(prototypes.get(i), stack)) {
                    continue;
                }
                long space = Integer.MAX_VALUE - (long) amounts.get(i);
                int accepted = (int) Math.min(stack.getCount(), Math.max(0, space));
                if (accepted > 0) {
                    amounts.set(i, amounts.get(i) + accepted);
                }
                return accepted;
            }
            if (freeTypes <= 0) {
                return 0;
            }
            int accepted = Math.min(stack.getCount(), Integer.MAX_VALUE);
            prototypes.add(stack.copyWithCount(1));
            amounts.add(accepted);
            freeTypes--;
            return accepted;
        }

        @Override
        public CapacitySnapshot copy() {
            return new BrassSnapshot(prototypes, amounts, freeTypes);
        }
    }

    private static final class CompositeSnapshot implements CapacitySnapshot {
        private final List<CapacitySnapshot> parts;

        private CompositeSnapshot(List<CapacitySnapshot> parts) {
            this.parts = parts;
        }

        @Override
        public long insert(ItemStack stack) {
            if (stack.isEmpty()) {
                return 0;
            }
            int remaining = stack.getCount();
            long accepted = 0;
            for (CapacitySnapshot part : parts) {
                if (remaining <= 0) {
                    break;
                }
                long got = part.insert(stack.copyWithCount(remaining));
                accepted += got;
                remaining -= (int) got;
            }
            return accepted;
        }

        @Override
        public CapacitySnapshot copy() {
            List<CapacitySnapshot> copies = new ArrayList<>(parts.size());
            for (CapacitySnapshot part : parts) {
                copies.add(part.copy());
            }
            return new CompositeSnapshot(copies);
        }
    }
}
