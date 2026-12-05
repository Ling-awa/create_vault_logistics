package io.github.Ling.create_varied_vaults.vault.inbound;

import java.util.List;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.equipment.clipboard.ClipboardEntry;
import com.simibubi.create.foundation.block.IBE;

import io.github.Ling.create_varied_vaults.vault.registry.AllVaults;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 仓库站点：贴在容器/保险库上，发布地址 + 容量。
 *
 * <p>P1 用剪贴板设置地址：手持 Create 剪贴板右键，取第一条非空文本作为地址
 * （可带前导 {@code #}）。正式 GUI 在 P5 接入 AddressEditBox。
 */
public class WarehouseStationBlock extends Block implements IBE<WarehouseStationBlockEntity> {

    public WarehouseStationBlock(Properties properties) {
        super(properties);
    }

    @Override
    public Class<WarehouseStationBlockEntity> getBlockEntityClass() {
        return WarehouseStationBlockEntity.class;
    }

    @Override
    public net.minecraft.world.level.block.entity.BlockEntityType<? extends WarehouseStationBlockEntity>
    getBlockEntityType() {
        return AllVaults.WAREHOUSE_STATION_BE.get();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WarehouseStationBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return level.isClientSide ? null
            : (tickLevel, pos, tickState, blockEntity) -> {
                if (blockEntity instanceof WarehouseStationBlockEntity station) {
                    WarehouseStationBlockEntity.tick(tickLevel, pos, tickState, station);
                }
            };
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                               Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (!(level.getBlockEntity(pos) instanceof WarehouseStationBlockEntity station)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        if (!station.hasFrequency()) {
            player.displayClientMessage(Component.translatable(
                "create_varied_vaults.station.no_frequency"), true);
            return ItemInteractionResult.SUCCESS;
        }
        String address = readClipboardAddress(stack);
        if (!address.isBlank()) {
            boolean accepted = station.setAddress(address);
            player.displayClientMessage(accepted
                ? Component.translatable("create_varied_vaults.station.address_set", address)
                : Component.translatable("create_varied_vaults.station.address_duplicate", address), true);
            return ItemInteractionResult.SUCCESS;
        }
        showCurrentAddress(player, station);
        return ItemInteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof WarehouseStationBlockEntity station) {
            showCurrentAddress(player, station);
        }
        return InteractionResult.SUCCESS;
    }

    private static void showCurrentAddress(Player player, WarehouseStationBlockEntity station) {
        if (station.address().isBlank()) {
            player.displayClientMessage(Component.translatable("create_varied_vaults.station.no_address"), true);
        } else {
            player.displayClientMessage(Component.translatable(
                "create_varied_vaults.station.current_address", station.address()), true);
        }
    }

    private static String readClipboardAddress(ItemStack stack) {
        if (!AllBlocks.CLIPBOARD.isIn(stack)) {
            return "";
        }
        List<List<ClipboardEntry>> pages = ClipboardEntry.readAll(stack);
        for (List<ClipboardEntry> page : pages) {
            for (ClipboardEntry entry : page) {
                if (entry.checked || entry.text == null) {
                    continue;
                }
                String text = entry.text.getString().trim();
                if (text.startsWith("#")) {
                    text = text.substring(1).trim();
                }
                if (!text.isBlank()) {
                    return text;
                }
            }
        }
        return "";
    }
}
