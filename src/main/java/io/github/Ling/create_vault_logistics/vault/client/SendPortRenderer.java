package io.github.Ling.create_vault_logistics.vault.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.logistics.packager.PackagerBlock;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packager.PackagerRenderer;
import com.simibubi.create.foundation.blockEntity.renderer.SmartBlockEntityRenderer;

import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import dev.engine_room.flywheel.lib.transform.TransformStack;
import io.github.Ling.create_vault_logistics.vault.inbound.SendPortBlockEntity;
import net.createmod.catnip.math.AngleHelper;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider.Context;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 发送端口专用渲染器：复制 PackagerRenderer 的 hatch/tray/包裹渲染，但
 * <ul>
 *   <li>始终走 fallback 渲染，不依赖 Flywheel 的 PackagerVisual（我们的方块类型没有注册 visual）；</li>
 *   <li>固定使用普通 Packager 托盘，而不是 repackager 的 defrag 托盘。</li>
 * </ul>
 */
public class SendPortRenderer extends SmartBlockEntityRenderer<SendPortBlockEntity> {

    public SendPortRenderer(Context context) {
        super(context);
    }

    @Override
    protected void renderSafe(SendPortBlockEntity be, float partialTicks, PoseStack ms, MultiBufferSource buffer,
                              int light, int overlay) {
        super.renderSafe(be, partialTicks, ms, buffer, light, overlay);

        ItemStack renderedBox = be.getRenderedBox();
        float trayOffset = be.getTrayOffset(partialTicks);
        BlockState blockState = be.getBlockState();
        Direction facing = blockState.getValue(PackagerBlock.FACING).getOpposite();

        PartialModel hatchModel = PackagerRenderer.getHatchModel(be);

        SuperByteBuffer sbb = CachedBuffers.partial(hatchModel, blockState);
        sbb.translate(Vec3.atLowerCornerOf(facing.getNormal()).scale(.49999f))
            .rotateYCenteredDegrees(AngleHelper.horizontalAngle(facing))
            .rotateXCenteredDegrees(AngleHelper.verticalAngle(facing))
            .light(light)
            .renderInto(ms, buffer.getBuffer(RenderType.solid()));

        sbb = CachedBuffers.partial(AllPartialModels.PACKAGER_TRAY_REGULAR, blockState);
        sbb.translate(Vec3.atLowerCornerOf(facing.getNormal()).scale(trayOffset))
            .rotateYCenteredDegrees(facing.toYRot())
            .light(light)
            .renderInto(ms, buffer.getBuffer(RenderType.cutoutMipped()));

        if (!renderedBox.isEmpty()) {
            ms.pushPose();
            var msr = TransformStack.of(ms);
            msr.translate(Vec3.atLowerCornerOf(facing.getNormal()).scale(trayOffset))
                .translate(.5f, .5f, .5f)
                .rotateYDegrees(facing.toYRot())
                .translate(0, 2 / 16f, 0)
                .scale(1.49f, 1.49f, 1.49f);
            Minecraft.getInstance()
                .getItemRenderer()
                .renderStatic(null, renderedBox, ItemDisplayContext.FIXED, false, ms, buffer, be.getLevel(), light,
                    overlay, 0);
            ms.popPose();
        }
    }
}
