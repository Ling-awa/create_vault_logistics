package io.github.Ling.create_vault_logistics.vault.data;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.fluids.FluidStack;

/**
 * 缺失模组流体的兜底（PLAN §14.1）。
 *
 * <p>铜保险库只暴露 {@code IFluidHandler}，没有"流体物品"可放；这里用一个
 * **带 CustomData 的水 FluidStack** 作为占位载体：
 *
 * <pre>
 * CustomData.Original: { id: "removed_mod:fluid", amount: 1, components: {...} }
 * </pre>
 *
 * <p>占位流体保留原数量；模组回来后，{@link #resolve(FluidStack, HolderLookup.Provider)}
 * 会尝试还原成原流体。水只是载体，真实身份在 CustomData 里。
 * 用水的另一个好处是不用注册新流体/新贴图，空槽和管道仍能正常处理。
 */
public final class MissingFluidHelper {

    public static final String TAG_ORIGINAL = "Original";

    private MissingFluidHelper() {
    }

    public static FluidStack parseOrPlaceholder(HolderLookup.Provider registries, CompoundTag tag) {
        FluidStack parsed = FluidStack.EMPTY;
        try {
            parsed = FluidStack.parseOptional(registries, tag);
        } catch (RuntimeException ignored) {
            // 未知 fluid id / 坏 components：走占位
        }
        if (!parsed.isEmpty()) {
            return isPlaceholder(parsed) ? resolve(parsed, registries) : parsed;
        }
        if (!tag.contains("id", Tag.TAG_STRING)) {
            return FluidStack.EMPTY;
        }
        return placeholder(tag);
    }

    public static FluidStack placeholder(CompoundTag original) {
        int amount = Math.max(1, original.getInt("amount"));
        CompoundTag stored = original.copy();
        stored.putInt("amount", 1);

        CompoundTag data = new CompoundTag();
        data.put(TAG_ORIGINAL, stored);

        FluidStack stack = new FluidStack(Fluids.WATER, amount);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        return stack;
    }

    public static FluidStack resolve(FluidStack stack, HolderLookup.Provider registries) {
        if (!isPlaceholder(stack)) {
            return stack;
        }
        CustomData data = stack.getComponents().get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return stack;
        }
        CompoundTag original = data.copyTag().getCompound(TAG_ORIGINAL);
        if (original.isEmpty()) {
            return stack;
        }
        FluidStack parsed;
        try {
            parsed = FluidStack.parseOptional(registries, original);
        } catch (RuntimeException ignored) {
            return stack;
        }
        if (parsed.isEmpty()) {
            return stack;
        }
        return parsed.copyWithAmount(stack.getAmount());
    }

    public static boolean isPlaceholder(FluidStack stack) {
        if (stack.isEmpty() || stack.getFluid() != Fluids.WATER) {
            return false;
        }
        CustomData data = stack.getComponents().get(DataComponents.CUSTOM_DATA);
        return data != null && data.contains(TAG_ORIGINAL);
    }

    public static String originalId(FluidStack stack) {
        CustomData data = stack.getComponents().get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return "";
        }
        return data.copyTag().getCompound(TAG_ORIGINAL).getString("id");
    }
}
