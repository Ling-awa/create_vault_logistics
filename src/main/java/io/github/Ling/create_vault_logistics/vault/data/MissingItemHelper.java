package io.github.Ling.create_vault_logistics.vault.data;

import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * 缺失物品的兜底（PLAN §14）。
 *
 * <p>模组被卸载后，物品 id 解析会失败；直接把 {@code ItemStack} 跳过就是丢内容。
 * 这里把原始 ItemStack NBT 原样塞进 {@code missing_item} 的 CustomData：
 *
 * <pre>
 * CustomData:
 *   Original: { id: "mod:item", count: 1, components: {...} }
 *   PreserveCount: true/false
 * </pre>
 *
 * <p>模组重新装回来后，存储加载时会尝试把占位物解析回原物品；解析失败就继续保留占位物。
 */
public final class MissingItemHelper {

    public static final String TAG_ORIGINAL = "Original";
    public static final String TAG_PRESERVE_COUNT = "PreserveCount";

    private static net.minecraft.world.item.Item placeholderItemForTesting;

    private MissingItemHelper() {
    }

    /** 单测没有加载模组注册表；生产环境永远走 AllVaults.MISSING_ITEM。 */
    public static void setPlaceholderItemForTesting(net.minecraft.world.item.Item item) {
        placeholderItemForTesting = item;
    }

    private static net.minecraft.world.item.Item placeholderItem() {
        return placeholderItemForTesting != null ? placeholderItemForTesting : AllVaults.MISSING_ITEM.get();
    }

    /**
     * @param preserveCount true：占位物用原来的 count（物品槽/旧 Items 格式）；
     *                      false：占位物恒为 1，数量由 Sturdy 的 Count / Brass 的 Amount 表达。
     */
    public static ItemStack parseOrPlaceholder(HolderLookup.Provider registries, CompoundTag tag, boolean preserveCount) {
        CompoundTag clean = tag.copy();
        clean.remove("Slot");
        ItemStack parsed = ItemStack.EMPTY;
        try {
            parsed = ItemStack.parseOptional(registries, clean);
        } catch (RuntimeException ignored) {
            // 未知/损坏的 item id：走占位物
        }
        if (!parsed.isEmpty()) {
            return parsed.is(placeholderItem()) ? resolve(parsed, registries) : parsed;
        }
        if (!clean.contains("id", Tag.TAG_STRING)) {
            return ItemStack.EMPTY;
        }
        return placeholder(clean, preserveCount);
    }

    /** 原始 NBT 的副本只保留 id + components，count 固定 1；数量由占位物 count 或外层 Count 表达。 */
    public static ItemStack placeholder(CompoundTag original, boolean preserveCount) {
        CompoundTag stored = original.copy();
        stored.remove("Slot");
        int originalCount = Math.max(1, stored.getInt("count"));
        stored.putInt("count", 1);

        CompoundTag data = new CompoundTag();
        data.put(TAG_ORIGINAL, stored);
        data.putBoolean(TAG_PRESERVE_COUNT, preserveCount);

        ItemStack stack = new ItemStack(placeholderItem(), preserveCount ? Math.min(originalCount, 64) : 1);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        return stack;
    }

    /** 如果模组已经回来、原物品能解析，就把占位物还原；否则原样返回。 */
    public static ItemStack resolve(ItemStack stack, HolderLookup.Provider registries) {
        if (!stack.is(placeholderItem())) {
            return stack;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return stack;
        }
        CompoundTag payload = data.copyTag();
        CompoundTag original = payload.getCompound(TAG_ORIGINAL);
        if (original.isEmpty()) {
            return stack;
        }
        ItemStack parsed;
        try {
            parsed = ItemStack.parseOptional(registries, original);
        } catch (RuntimeException ignored) {
            return stack;
        }
        if (parsed.isEmpty() || parsed.is(placeholderItem())) {
            return stack;
        }
        if (payload.getBoolean(TAG_PRESERVE_COUNT)) {
            int count = Math.max(1, stack.getCount());
            int max = Math.max(1, parsed.getMaxStackSize());
            if (count > max) {
                // 合并过的占位物可能超过原物品堆叠上限；保留占位物，宁可显示不还原也不缩水。
                return stack;
            }
            return parsed.copyWithCount(count);
        }
        return parsed;
    }

    public static String originalId(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return "";
        }
        CompoundTag original = data.copyTag().getCompound(TAG_ORIGINAL);
        return original.getString("id");
    }

    /**
     * 旧 ItemStackHandler payload：未知物品在 {@code deserializeNBT} 里会被静默丢掉。
     * 先逐条把 {@code Items} 中的未知条目替换成占位物，再交给 handler。
     */
    public static CompoundTag rewriteLegacyItems(CompoundTag payload, HolderLookup.Provider registries) {
        if (!payload.contains("Items", Tag.TAG_LIST)) {
            return payload;
        }
        ListTag source = payload.getList("Items", Tag.TAG_COMPOUND);
        ListTag rewritten = new ListTag();
        for (int i = 0; i < source.size(); i++) {
            CompoundTag entry = source.getCompound(i);
            int slot = entry.getInt("Slot");
            CompoundTag clean = entry.copy();
            clean.remove("Slot");
            ItemStack stack;
            try {
                stack = ItemStack.parseOptional(registries, clean);
            } catch (RuntimeException ignored) {
                stack = ItemStack.EMPTY;
            }
            if (stack.isEmpty() && clean.contains("id", Tag.TAG_STRING)) {
                stack = placeholder(clean, true);
            } else if (stack.is(placeholderItem())) {
                stack = resolve(stack, registries);
            }
            if (stack.isEmpty()) {
                rewritten.add(entry.copy());
                continue;
            }
            CompoundTag saved = (CompoundTag) stack.save(registries, new CompoundTag());
            saved.putInt("Slot", slot);
            rewritten.add(saved);
        }
        payload.put("Items", rewritten);
        return payload;
    }
}
