package io.github.Ling.create_vault_logistics.vault.inbound;

import com.simibubi.create.content.logistics.packager.PackagerBlock;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;

import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** 发送端口：外观/姿态/动画沿用 Create 打包机，但只接受检查站 job，不自己从容器打包。 */
public class SendPortBlock extends PackagerBlock {

    public SendPortBlock(Properties properties) {
        super(properties);
    }

    @Override
    public Class<PackagerBlockEntity> getBlockEntityClass() {
        return PackagerBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends PackagerBlockEntity> getBlockEntityType() {
        return AllVaults.SEND_PORT_BE.get();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SendPortBlockEntity(pos, state);
    }
}
