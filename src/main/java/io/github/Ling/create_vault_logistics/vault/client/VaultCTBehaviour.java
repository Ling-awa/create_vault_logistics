package io.github.Ling.create_vault_logistics.vault.client;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.api.connectivity.ConnectivityHandler;
import com.simibubi.create.foundation.block.connected.AllCTTypes;
import com.simibubi.create.foundation.block.connected.CTSpriteShiftEntry;
import com.simibubi.create.foundation.block.connected.CTSpriteShifter;
import com.simibubi.create.foundation.block.connected.ConnectedTextureBehaviour;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.VaultVariant;
import io.github.Ling.create_vault_logistics.vault.block.VaultBlock;

import net.createmod.catnip.data.Couple;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 连接纹理：几何逻辑照抄 Create 的 {@code ItemVaultCTBehaviour}，只把"认哪个方块"和贴图表换成我们的。
 *
 * <p>贴图路径规则：{@code create_vault_logistics:block/vault/<variant_id>/{front,side,top,bottom}_{small,medium,large}}。
 * P1 的这 12 张图是从原版保险库复制并改名的占位素材，方便后续替换。
 */
public class VaultCTBehaviour extends ConnectedTextureBehaviour.Base {

    private final Couple<CTSpriteShiftEntry> front;
    private final Couple<CTSpriteShiftEntry> side;
    private final Couple<CTSpriteShiftEntry> top;
    private final Couple<CTSpriteShiftEntry> bottom;

    public VaultCTBehaviour(VaultVariant variant) {
        String base = "block/vault/" + variant.baseId() + "/";
        this.front = shifts(base + "front");
        this.side = shifts(base + "side");
        this.top = shifts(base + "top");
        this.bottom = shifts(base + "bottom");
    }

    private static Couple<CTSpriteShiftEntry> shifts(String path) {
        return Couple.createWithContext(medium -> CTSpriteShifter.getCT(
            AllCTTypes.RECTANGLE,
            CreateVaultLogistics.asResource(path + "_small"),
            CreateVaultLogistics.asResource(medium ? path + "_medium" : path + "_large")
        ));
    }

    @Override
    public CTSpriteShiftEntry getShift(BlockState state, Direction direction, @Nullable TextureAtlasSprite sprite) {
        Axis axis = VaultBlock.axisOf(state);
        if (axis == null) {
            return null;
        }
        boolean small = !VaultBlock.isLargeVault(state);
        if (axis == Axis.Y) {
            // Mirrors Create: Connected's vertical item silo: bottom cap, top cap and
            // the "top" texture on all four long sides.
            if (direction == Direction.DOWN) {
                return bottom.get(small);
            }
            if (direction == Direction.UP) {
                return front.get(small);
            }
            return top.get(small);
        }
        if (direction.getAxis() == axis) {
            return front.get(small);
        }
        if (direction == Direction.UP) {
            return top.get(small);
        }
        if (direction == Direction.DOWN) {
            return bottom.get(small);
        }
        return side.get(small);
    }

    @Override
    protected Direction getUpDirection(BlockAndTintGetter reader, BlockPos pos, BlockState state, Direction face) {
        Axis axis = VaultBlock.axisOf(state);
        if (axis == null || axis == Axis.Y) {
            return super.getUpDirection(reader, pos, state, face);
        }
        boolean alongX = axis == Axis.X;
        if (face.getAxis().isVertical() && alongX) {
            return super.getUpDirection(reader, pos, state, face).getClockWise();
        }
        if (face.getAxis() == axis || face.getAxis().isVertical()) {
            return super.getUpDirection(reader, pos, state, face);
        }
        return Direction.fromAxisAndDirection(axis, alongX ? AxisDirection.POSITIVE : AxisDirection.NEGATIVE);
    }

    @Override
    protected Direction getRightDirection(BlockAndTintGetter reader, BlockPos pos, BlockState state, Direction face) {
        Axis axis = VaultBlock.axisOf(state);
        if (axis == null || axis == Axis.Y) {
            return super.getRightDirection(reader, pos, state, face);
        }
        if (face.getAxis().isVertical() && axis == Axis.X) {
            return super.getRightDirection(reader, pos, state, face).getClockWise();
        }
        if (face.getAxis() == axis || face.getAxis().isVertical()) {
            return super.getRightDirection(reader, pos, state, face);
        }
        return Direction.fromAxisAndDirection(Axis.Y, face.getAxisDirection());
    }

    @Override
    public boolean connectsTo(BlockState state, BlockState other, BlockAndTintGetter reader, BlockPos pos,
                              BlockPos otherPos, Direction face) {
        return state == other && ConnectivityHandler.isConnected(reader, pos, otherPos);
    }
}
