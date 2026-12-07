package io.github.Ling.create_vault_logistics.vault.data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * 一个多方块保险库（controller）的共享物品模板表（PLAN §12）。
 *
 * <p>作用：同一个库的 81 个方块记录如果都放同一本复杂 NBT 书，不必每个记录各存一份；
 * 这条记录只写 {@code Template:id + Count}，模板表里 {@code id -> Item} 只存一份。
 *
 * <p>模板按 {@code item + components} 去重；{@code count} 不参与身份。查找用哈希桶，
 * 命中后再用 {@link ItemStack#isSameItemSameComponents} 精确比较，哈希碰撞不会合并错。
 */
public final class ItemTemplateTable {

    public static final String TAG_TABLE = "TemplateTable";
    public static final String TAG_TEMPLATES = "Templates";
    public static final String TAG_NEXT_ID = "NextId";
    public static final String TAG_ID = "Id";
    public static final String TAG_ITEM = "Item";
    public static final String TAG_TEMPLATE = "Template";
    public static final String TAG_COUNT = "Count";

    private final UUID id;
    private final Map<Integer, ItemStack> templates = new HashMap<>();
    private final Map<Integer, List<Integer>> byHash = new HashMap<>();
    private int nextId;
    private boolean dirty;

    public ItemTemplateTable(UUID id) {
        this.id = id;
    }

    public UUID id() {
        return id;
    }

    public int size() {
        return templates.size();
    }

    public boolean isDirty() {
        return dirty;
    }

    public void clearDirty() {
        dirty = false;
    }

    public void markDirty() {
        dirty = true;
    }

    /** 返回已有模板 id，或分配一个新 id。相同 item+components 永远拿到同一个 id。 */
    public int intern(ItemStack stack) {
        if (stack.isEmpty()) {
            throw new IllegalArgumentException("Cannot intern an empty stack");
        }
        ItemStack prototype = stack.copyWithCount(1);
        int hash = ItemStack.hashItemAndComponents(prototype);
        for (int candidate : byHash.getOrDefault(hash, List.of())) {
            ItemStack existing = templates.get(candidate);
            if (existing != null && ItemStack.isSameItemSameComponents(existing, prototype)) {
                return candidate;
            }
        }
        int fresh = nextId++;
        templates.put(fresh, prototype);
        byHash.computeIfAbsent(hash, ignored -> new ArrayList<>()).add(fresh);
        dirty = true;
        return fresh;
    }

    public ItemStack template(int templateId) {
        ItemStack stack = templates.get(templateId);
        return stack == null ? ItemStack.EMPTY : stack.copy();
    }

    /**
     * 把 sturdy 的 {@code Entries:[{Item,Count}]} 改成 {@code Entries:[{Template,Count}]}。
     * 没有条目时原样返回，不写空的 Table 标记。
     */
    public CompoundTag encode(CompoundTag payload, HolderLookup.Provider registries) {
        if (!payload.contains("Entries", Tag.TAG_LIST)) {
            return payload;
        }
        ListTag source = payload.getList("Entries", Tag.TAG_COMPOUND);
        if (source.isEmpty()) {
            return payload;
        }
        ListTag encoded = new ListTag();
        for (int i = 0; i < source.size(); i++) {
            CompoundTag entry = source.getCompound(i);
            int count = entry.getInt(TAG_COUNT);
            if (count <= 0 || !entry.contains(TAG_ITEM, Tag.TAG_COMPOUND)) {
                continue;
            }
            ItemStack stack = MissingItemHelper.parseOrPlaceholder(
                registries, entry.getCompound(TAG_ITEM), false);
            if (stack.isEmpty()) {
                continue;
            }
            CompoundTag replacement = new CompoundTag();
            replacement.putInt(TAG_TEMPLATE, intern(stack));
            replacement.putInt(TAG_COUNT, count);
            encoded.add(replacement);
        }
        CompoundTag result = payload.copy();
        result.put(TAG_TEMPLATES, encoded);
        result.putUUID(TAG_TABLE, id);
        // 旧字段改名，避免 load 时把 Template 条目误当 Item 条目。
        result.remove("Entries");
        return result;
    }

    /**
     * 把 {@code {Template,Count}} 展开回 {@code {Item,Count}}。
     * 找不到模板时保留原条目（而不是静默删内容），让上层可以记录/等待恢复。
     */
    public CompoundTag decode(CompoundTag payload, HolderLookup.Provider registries) {
        if (!payload.contains(TAG_TEMPLATES, Tag.TAG_LIST)) {
            return payload;
        }
        ListTag source = payload.getList(TAG_TEMPLATES, Tag.TAG_COMPOUND);
        ListTag decoded = new ListTag();
        for (int i = 0; i < source.size(); i++) {
            CompoundTag entry = source.getCompound(i);
            int count = entry.getInt(TAG_COUNT);
            CompoundTag replacement = new CompoundTag();
            if (entry.contains(TAG_TEMPLATE, Tag.TAG_INT)) {
                int templateId = entry.getInt(TAG_TEMPLATE);
                ItemStack stack = template(templateId);
                if (!stack.isEmpty()) {
                    replacement.put(TAG_ITEM, stack.save(registries));
                } else {
                    // 保留引用；SturdyStorage 会跳过它，但记录本身不会被改写/删掉。
                    replacement.putInt(TAG_TEMPLATE, templateId);
                }
            }
            replacement.putInt(TAG_COUNT, count);
            decoded.add(replacement);
        }
        CompoundTag result = payload.copy();
        result.put("Entries", decoded);
        result.remove(TAG_TEMPLATES);
        result.remove(TAG_TABLE);
        return result;
    }

    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (Map.Entry<Integer, ItemStack> entry : templates.entrySet()) {
            CompoundTag encoded = new CompoundTag();
            encoded.putInt(TAG_ID, entry.getKey());
            encoded.put(TAG_ITEM, entry.getValue().save(registries));
            list.add(encoded);
        }
        tag.put(TAG_TEMPLATES, list);
        tag.putInt(TAG_NEXT_ID, nextId);
        return tag;
    }

    public static ItemTemplateTable load(UUID id, CompoundTag tag, HolderLookup.Provider registries) {
        ItemTemplateTable table = new ItemTemplateTable(id);
        ListTag list = tag.getList(TAG_TEMPLATES, Tag.TAG_COMPOUND);
        int maxId = -1;
        for (int i = 0; i < list.size(); i++) {
            CompoundTag encoded = list.getCompound(i);
            int templateId = encoded.getInt(TAG_ID);
            ItemStack stack = MissingItemHelper.parseOrPlaceholder(
                registries, encoded.getCompound(TAG_ITEM), false);
            if (stack.isEmpty() || templateId < 0 || table.templates.containsKey(templateId)) {
                continue;
            }
            ItemStack prototype = stack.copyWithCount(1);
            table.templates.put(templateId, prototype);
            table.byHash.computeIfAbsent(ItemStack.hashItemAndComponents(prototype), ignored -> new ArrayList<>())
                .add(templateId);
            maxId = Math.max(maxId, templateId);
        }
        table.nextId = Math.max(tag.getInt(TAG_NEXT_ID), maxId + 1);
        table.dirty = false;
        return table;
    }
}
