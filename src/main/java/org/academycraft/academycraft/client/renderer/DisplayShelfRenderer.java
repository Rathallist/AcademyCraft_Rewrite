package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.academycraft.academycraft.block.DisplayShelfBlock;
import org.academycraft.academycraft.block.entity.DisplayShelfBlockEntity;

/** Draws a display shelf's items standing side by side on the shelf, facing the front. */
public class DisplayShelfRenderer implements BlockEntityRenderer<DisplayShelfBlockEntity> {

    public DisplayShelfRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(DisplayShelfBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var facing = be.getBlockState().getValue(DisplayShelfBlock.FACING);
        var itemRenderer = Minecraft.getInstance().getItemRenderer();
        int n = DisplayShelfBlockEntity.SLOTS;
        for (int k = 0; k < n; k++) {
            ItemStack s = be.items().get(k);
            if (s.isEmpty()) {
                continue;
            }
            pose.pushPose();
            pose.translate(0.5, 0, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot())); // local +Z = front (items face the aisle)
            float x = (k - (n - 1) / 2f) * 0.3f;
            pose.translate(x, 0.42, 0);
            pose.scale(0.42f, 0.42f, 0.42f);
            itemRenderer.renderStatic(s, ItemDisplayContext.FIXED, light, overlay, pose, buffers, be.getLevel(), (int) be.getBlockPos().asLong() + k);
            pose.popPose();
        }
    }
}
