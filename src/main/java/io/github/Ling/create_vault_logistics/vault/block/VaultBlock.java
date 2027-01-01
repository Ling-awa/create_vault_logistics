package io.github.Ling.create_vault_logistics.vault.block;

import java.util.ArrayList;
import java.util.List;

import com.simibubi.create.api.connectivity.ConnectivityHandler;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.logistics.vault.ItemVaultBlock;
import com.simibubi.create.content.logistics.vault.ItemVaultBlockEntity;

import io.github.Ling.create_vault_logistics.vault.VaultVariant;
import io.github.Ling.create_vault_logistics.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * 保险库方块：继承 Create 的 {@link ItemVaultBlock}，只改"它认哪些方块是自己人"。
 *
 * <p>为什么必须重写几处：Create 的实现里到处用静态的 {@code ItemVaultBlock.isVault(state)}
 * （只认 {@code create:item_vault}），我们的方块在那里一律是 false。凡是拿它做分支的地方，
 * 要么会失效（{@code large} 状态不更新），要么会在拆卸时静默丢内容（`onRemove`）。
 *
 * <p>创造中键的两条路（PLAN §4.11.2）：
 * <ul>
 *   <li><b>普通中键</b>：vanilla 调 {@code getCloneItemStack}，默认返回空方块 → 干净的空保险库；</li>
 *   <li><b>Ctrl+中键</b>：由 {@code VaultPickBlockClient} 拦下并请服务端存快照，不走这里。</li>
 * </ul>
 * 所以这个类**故意不重写** {@code getCloneItemStack}：让普通中键保持"干净"。
 */
public class VaultBlock extends ItemVaultBlock {

    private final VaultVariant variant;

    public VaultBlock(Properties properties, VaultVariant variant) {
        super(properties);
        this.variant = variant;
    }

    public VaultVariant variant() {
        return variant;
    }

    public boolean isVertical() {
        return variant.isVertical();
    }

    /** 我们自己的“是不是保险库”判定（Create 的静态方法只认原版方块）。 */
    public static boolean isVault(BlockState state) {
        return state.getBlock() instanceof VaultBlock;
    }

    public static boolean isVertical(BlockState state) {
        return state.getBlock() instanceof VaultBlock vault && vault.isVertical();
    }

    public static Direction.Axis axisOf(BlockState state) {
        if (isVertical(state)) {
            return Direction.Axis.Y;
        }
        return state.hasProperty(HORIZONTAL_AXIS) ? state.getValue(HORIZONTAL_AXIS) : null;
    }

    /**
     * 多方块截面中的位置：{@code along} 沿长轴，{@code a}/{@code b} 是截面的两条轴。
     * 挂点和能力拼装以前只写死 horizontal 的 X/Z 两种长轴，竖向需要同样一套坐标映射。
     */
    public static BlockPos partPosition(BlockPos origin, Direction.Axis axis,
                                        int along, int a, int b) {
        return switch (axis) {
            case X -> origin.offset(along, a, b);
            case Y -> origin.offset(a, along, b);
            case Z -> origin.offset(a, b, along);
        };
    }

    public static BlockPos farCorner(BlockPos origin, Direction.Axis axis, int width, int length) {
        return switch (axis) {
            case X -> origin.offset(length, width, width);
            case Y -> origin.offset(width, length, width);
            case Z -> origin.offset(width, width, length);
        };
    }

    public static boolean isLargeVault(BlockState state) {
        return state.hasProperty(LARGE) && state.getValue(LARGE);
    }

    @Override
    public BlockEntityType<? extends ItemVaultBlockEntity> getBlockEntityType() {
        return AllVaults.blockEntityType(variant);
    }

    @Override
    @SuppressWarnings("unchecked")
    public Class<ItemVaultBlockEntity> getBlockEntityClass() {
        // IBE 的返回类型被父类钉死成 ItemVaultBlockEntity（泛型不协变），只能这样转。
        return (Class<ItemVaultBlockEntity>) (Class<?>) VaultBlockEntity.class;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (context.getPlayer() == null || !context.getPlayer().isShiftKeyDown()) {
            BlockState placedOn = context.getLevel()
                .getBlockState(context.getClickedPos().relative(context.getClickedFace().getOpposite()));
            Direction.Axis preferredAxis = isVault(placedOn) ? axisOf(placedOn) : null;
            if (preferredAxis != null && preferredAxis.isHorizontal()) {
                return defaultBlockState().setValue(HORIZONTAL_AXIS, preferredAxis);
            }
        }
        return defaultBlockState().setValue(HORIZONTAL_AXIS, context.getHorizontalDirection().getAxis());
    }

    /**
     * 创造模式拆方块不掉方块本身（和原版行为一致：创造玩家不缺方块），但内容物照掉。
     * 破坏流程里 {@code playerWillDestroy} 一定先于 {@code onRemove} 被调用，所以在这里把意图记到方块实体上。
     */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof VaultBlockEntity vault) {
            vault.markPlayerBroke();
            vault.setDropBlockItem(!player.isCreative());
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    /**
     * 比较器：父类走 {@code ItemHelper.calcRedstoneFromBlockEntity}，那是"格数占比"的算法，
     * 对坚固板（件数）和黄铜（种类数）都不对。这里交给方块实体按存储类型自己算。
     */
    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof VaultBlockEntity vault ? vault.comparatorLevel() : 0;
    }

    /**
     * 扳手拆解：父类会把整个多方块拆成单个方块。由于我们用自己的分区器在下一 tick 自动重排，
     * 必须先把这次拆解的部件全部标记成"本次不要重组"，否则刚拆开就又被拼回去了。
     */
    @Override
    public net.minecraft.world.InteractionResult onWrenched(BlockState state, net.minecraft.world.item.context.UseOnContext context) {
        if (context.getClickedFace().getAxis().isVertical()
            && context.getLevel().getBlockEntity(context.getClickedPos()) instanceof VaultBlockEntity clicked) {
            VaultBlockEntity controller = clicked.getControllerBE() instanceof VaultBlockEntity resolved
                ? resolved
                : clicked;
            Direction.Axis axis = axisOf(state);
            if (axis != null) {
                for (int along = 0; along < controller.getHeight(); along++) {
                    for (int a = 0; a < controller.getWidth(); a++) {
                        for (int b = 0; b < controller.getWidth(); b++) {
                            BlockPos partPos = partPosition(controller.getBlockPos(), axis, along, a, b);
                            if (context.getLevel().getBlockEntity(partPos) instanceof VaultBlockEntity part) {
                                part.suppressReformOnce();
                            }
                        }
                    }
                }
            }
        }
        return super.onWrenched(state, context);
    }

    /**
     * Create's sneak-wrench path calls {@code Block.getDrops} and then
     * {@code destroyBlock(pos, false)} without a player-aware
     * {@code playerWillDestroy} pass. Mark the vault as player-broken before that
     * destruction, and hand the empty vault block to the player the same way
     * Create's wrench pickup does. Without this the drop is treated as a
     * non-player removal: the record survives, the contents are deferred and the
     * vault block item is lost.
     */
    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }

        BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(
            level, pos, level.getBlockState(pos), player);
        NeoForge.EVENT_BUS.post(event);
        if (event.isCanceled()) {
            return InteractionResult.SUCCESS;
        }

        if (level.getBlockEntity(pos) instanceof VaultBlockEntity vault) {
            vault.markPlayerBroke();
            // Survival players receive the block item below, exactly like Create's
            // wrench. Only a null player falls back to the normal onRemove pop.
            vault.setDropBlockItem(player == null);
        }

        if (player != null && !player.isCreative()) {
            List<ItemStack> drops = new ArrayList<>(Block.getDrops(
                state, serverLevel, pos, level.getBlockEntity(pos), player, context.getItemInHand()));
            if (drops.stream().noneMatch(stack -> stack.is(this.asItem()))) {
                drops.add(new ItemStack(this));
            }
            for (ItemStack stack : drops) {
                player.getInventory().placeItemBackInInventory(stack);
            }
        }

        state.spawnAfterBreak(serverLevel, pos, ItemStack.EMPTY, true);
        level.destroyBlock(pos, false);
        IWrenchable.playRemoveSound(level, pos);
        return InteractionResult.SUCCESS;
    }

    /**
     * 拆方块：内容物逐格掉出来、删掉侧车记录、拆开多方块；掉落的只是一个空的保险库方块物品。
     *
     * <p>不能用父类实现——它走的是 {@code ItemVaultBlockEntity.inventory}（我们那边是 0 格占位），
     * 而且不会删记录。
     */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (level.isClientSide) {
            return;
        }
        if (isMoving) {
            // 被活塞/物理结构整体搬走：方块不是消失了，内容必须留在侧车记录里（§10.17）。
            // Sable 的 LevelChunk.setBlockState(pos, air, true) 走的就是这个分支。
            return;
        }
        if (io.github.Ling.create_vault_logistics.vault.upgrade.VaultUpgradeGuard.isUpgrading(pos)) {
            // 套件换档：内容已经迁移到新记录，这里不能掉内容/删记录（§7.6）。
            return;
        }
        boolean sameBlock = state.getBlock() == newState.getBlock() && newState.hasBlockEntity();
        if (!state.hasBlockEntity() || sameBlock) {
            return;
        }
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof VaultBlockEntity vault)) {
            return;
        }

        boolean dropItem = vault.shouldDropBlockItem();
        io.github.Ling.create_vault_logistics.CreateVaultLogistics.LOGGER.debug(
            "[vv] onRemove pos={} uuid={} mounted={} dropItem={} new={}",
            pos, vault.getVaultId(), vault.isMounted(), dropItem, newState.getBlock());
        vault.dropOnBreak();
        level.removeBlockEntity(pos);
        ConnectivityHandler.splitMulti(vault);
        if (dropItem) {
            Block.popResource(level, pos, new ItemStack(this));
        }
    }
}
