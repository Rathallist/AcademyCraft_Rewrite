package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import org.academycraft.academycraft.entity.PillarSpikeEntity;

/**
 * Draws a {@link PillarSpikeEntity}: segments of the ground block stacked into a spear, each narrower than the one below
 * and twisted a little (a jagged, rocky look), ending in a thin point. The whole spear slides up out of the ground and
 * back down (the part still underground is hidden by the terrain).
 */
public final class PillarSpikeRenderer extends EntityRenderer<PillarSpikeEntity> {

    private static final float BASE_WIDTH = 0.95f, TIP_WIDTH = 0.12f, TWIST_DEG = 23f;

    public PillarSpikeRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(PillarSpikeEntity entity, Frustum frustum, double x, double y, double z) {
        return entity.isAlive();
    }

    @Override
    public ResourceLocation getTextureLocation(PillarSpikeEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }

    @Override
    public void render(PillarSpikeEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int packedLight) {
        float ext = entity.getExtension(partialTick);
        if (ext <= 0.01f) {
            return;
        }
        float height = entity.getSpikeHeight();
        BlockState state = entity.getGround();
        BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
        int segments = Math.max(2, Mth.ceil(height / 0.7f));
        float segH = height / segments;
        poseStack.pushPose();
        poseStack.mulPose(Axis.XP.rotationDegrees(entity.getTiltX()));
        poseStack.mulPose(Axis.ZP.rotationDegrees(entity.getTiltZ()));
        poseStack.translate(0, height * (ext - 1f), 0); // slide up out of the ground
        for (int i = 0; i < segments; i++) {
            float t = i / (float) (segments - 1);
            float w = Mth.lerp(t * t, BASE_WIDTH, TIP_WIDTH);
            poseStack.pushPose();
            poseStack.translate(0, i * segH, 0);
            poseStack.mulPose(Axis.YP.rotationDegrees(i * TWIST_DEG + entity.getId() * 37f));
            poseStack.scale(w, segH * 1.15f, w);
            poseStack.translate(-0.5, 0, -0.5);
            blocks.renderSingleBlock(state, poseStack, buffers, packedLight, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        }
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffers, packedLight);
    }
}
