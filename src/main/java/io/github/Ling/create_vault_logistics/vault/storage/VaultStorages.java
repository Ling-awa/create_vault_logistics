package io.github.Ling.create_vault_logistics.vault.storage;

import io.github.Ling.create_vault_logistics.vault.VaultVariant;
import io.github.Ling.create_vault_logistics.vault.compat.ccb.GasCompatLoader;

/**
 * 变体 → 存储实现。放在一个地方，免得"铜该用哪种 handler"这种问题散落在方块实体里。
 *
 * <p>铜（{@code COPPER}）现在仍然是物品槽：流体槽（每方块 1 槽、20k–100k mB）按阶段划分在 P3 落地，
 * 见 PLAN §10.6。换成流体时只改这里与能力注册，方块实体那一层不用动。
 */
public final class VaultStorages {

    private VaultStorages() {
    }

    public static VaultStorage create(VaultVariant variant) {
        return switch (variant.function()) {
            case ITEM, ANDESITE -> new ItemSlotStorage(variant.slotsPerBlock());
            case COPPER -> new CopperStorage(variant.fluidCapacityMb());
            case STURDY -> new SturdyStorage(variant.slotsPerBlock());
            case BRASS -> new BrassStorage(variant.slotsPerBlock());
            case AIR -> GasCompatLoader.createStorage(variant);
        };
    }
}
