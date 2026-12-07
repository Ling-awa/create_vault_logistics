package io.github.Ling.create_vault_logistics.vault.inbound;

import java.util.List;

import net.minecraft.core.BlockPos;

import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;

/** 仓库站点 + 打包机的合并视图；只有 READY 能进入下单列表。 */
public record WarehouseBinding(String address, BlockPos containerPos,
                               List<PackagerBlockEntity> packagers,
                               WarehouseBindingStatus status) {

    public WarehouseBinding {
        packagers = List.copyOf(packagers);
    }

    public boolean canOrder() {
        return status == WarehouseBindingStatus.READY;
    }
}
