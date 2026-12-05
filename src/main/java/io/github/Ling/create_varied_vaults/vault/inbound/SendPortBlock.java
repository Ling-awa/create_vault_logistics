package io.github.Ling.create_varied_vaults.vault.inbound;

import com.simibubi.create.foundation.block.IBE;

import io.github.Ling.create_varied_vaults.vault.registry.AllVaults;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** 发送端口：无地址；下方/上方 Frogport 从它的 9 格包裹缓冲抽取。 */
public class SendPortBlock extends Block implements IBE<SendPortBlockEntity> {

    public SendPortBlock(Properties properties) {
        super(properties);
    }

    @Override
    public Class<SendPortBlockEntity> getBlockEntityClass() {
        return SendPortBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends SendPortBlockEntity> getBlockEntityType() {
        return AllVaults.SEND_PORT_BE.get();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SendPortBlockEntity(pos, state);
    }
}
