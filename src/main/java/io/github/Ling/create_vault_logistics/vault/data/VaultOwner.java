package io.github.Ling.create_vault_logistics.vault.data;

import java.util.Objects;

import net.minecraft.resources.ResourceLocation;

/**
 * 一条记录"属于谁"：维度 + 方块坐标。
 *
 * <p>用途有两个：判断"这是不是同一个人"（同一个坐标 = 同一个方块），以及判断"原件还在不在"
 * （见 {@code VaultDataStore} 的归属判定，PLAN §4.11.1）。
 */
public record VaultOwner(ResourceLocation dimension, int x, int y, int z) {

    public VaultOwner {
        Objects.requireNonNull(dimension, "dimension");
    }

    @Override
    public String toString() {
        return dimension + "@" + x + "," + y + "," + z;
    }
}
