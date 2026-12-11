package io.github.Ling.create_vault_logistics.vault.inbound;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllShapes;
import com.simibubi.create.content.equipment.clipboard.ClipboardEntry;
import com.simibubi.create.foundation.block.IBE;
import com.mojang.serialization.MapCodec;

import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 仓库站点：像 Stock Link 一样贴在方块面上，有 floor / ceiling / wall 姿态。
 * 它读取所贴方块的容量，而不是在周围随便找一个容器。
 */
public class WarehouseStationBlock extends FaceAttachedHorizontalDirectionalBlock
    implements IBE<WarehouseStationBlockEntity> {

    public static final MapCodec<WarehouseStationBlock> CODEC = simpleCodec(WarehouseStationBlock::new);

    public WarehouseStationBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends FaceAttachedHorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    public static Direction connectedDirection(BlockState state) {
        return getConnectedDirection(state);
    }

    @Override
    public Class<WarehouseStationBlockEntity> getBlockEntityClass() {
        return WarehouseStationBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends WarehouseStationBlockEntity> getBlockEntityType() {
        return AllVaults.WAREHOUSE_STATION_BE.get();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACE, FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState placed = super.getStateForPlacement(context);
        if (placed == null) {
            return null;
        }
        // One station per container: a second station would double-count the same
        // inventory in the planner/ledger.
        if (WarehouseStationBlockEntity.hasStationOn(context.getLevel(), context.getClickedPos())) {
            return null;
        }
        // Match Stock Link: ceiling placement faces the player, not away.
        if (placed.getValue(FACE) == AttachFace.CEILING) {
            placed = placed.setValue(FACING, placed.getValue(FACING).getOpposite());
        }
        return placed;
    }

    /** 站点必须贴在实心方块上；所贴方块就是它的目标容器。 */
    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        // getConnectedDirection() points *outward*; its opposite is the support.
        return canAttach(level, pos, getConnectedDirection(state).getOpposite());
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
                                  net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (direction == getConnectedDirection(state).getOpposite()
            && !canSurvive(state, level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return AllShapes.STOCK_LINK.get(getConnectedDirection(state));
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
        if (stack.isEmpty()) {
            InboundMenus.openStation(player, station);
            return ItemInteractionResult.SUCCESS;
        }
        if (!station.hasFrequency()) {
            player.displayClientMessage(Component.translatable(
                "create_vault_logistics.station.no_frequency"), true);
            return ItemInteractionResult.SUCCESS;
        }
        String address = readClipboardAddress(stack);
        if (!address.isBlank()) {
            boolean accepted = station.setAddress(address);
            player.displayClientMessage(accepted
                ? Component.translatable("create_vault_logistics.station.address_set", address)
                : Component.translatable("create_vault_logistics.station.address_duplicate", address), true);
            return ItemInteractionResult.SUCCESS;
        }
        showCurrentAddress(player, station);
        return ItemInteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof WarehouseStationBlockEntity station) {
            InboundMenus.openStation(player, station);
        }
        return InteractionResult.SUCCESS;
    }

    private static void showCurrentAddress(Player player, WarehouseStationBlockEntity station) {
        if (station.address().isBlank()) {
            player.displayClientMessage(Component.translatable("create_vault_logistics.station.no_address"), true);
        } else {
            player.displayClientMessage(Component.translatable(
                "create_vault_logistics.station.current_address", station.address()), true);
        }
    }

    private static String readClipboardAddress(ItemStack stack) {
        if (!AllBlocks.CLIPBOARD.isIn(stack)) {
            return "";
        }
        for (java.util.List<ClipboardEntry> page : ClipboardEntry.readAll(stack)) {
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
