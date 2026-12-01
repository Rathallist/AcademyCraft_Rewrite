package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.entity.RippleMarkEntity;
import org.joml.Matrix4f;

/**
 * Renders {@link RippleMarkEntity} using the real ported {@code effects/ripple.png} texture --
 * a direct port of {@code cn.academy.client.render.entity.RippleMarkRender}'s geometry/timing
 * (flat quad on the XZ plane, 3 copies staggered by {@link #TIME_OFFSETS}, each independently
 * cycling through {@link #CYCLE} seconds of grow+rise+fade), translated from the original's
 * immediate-mode GL11 quad + real-time {@code GameTimer} to the modern {@code VertexConsumer}/
 * {@code RenderType} pipeline + tick-based timing (same {@code entityTranslucentEmissive}
 * unlit-translucent equivalent {@link ArcEffectEntityRenderer} already uses, for the same reason --
 * see that class's own doc).
 */
public final class RippleMarkEntityRenderer extends EntityRenderer<RippleMarkEntity> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/effects/ripple.png");

    // Real values from the original's own RippleMarkRender: CYCLE=3.6s, 3 rings offset by
    // {0,-1.2,-2.4} (an even 1.2s stagger across the 3.6s cycle), each ring growing 1.9x->1.4x
    // while rising at 0.3 blocks/sec, fading in over the first 1.6s and out over the last 1.6s
    // (full opacity in between).
    private static final double CYCLE = 3.6;
    private static final double[] TIME_OFFSETS = {0, -1.2, -2.4};
    private static final float SIZE_START = 1.9f, SIZE_END = 1.4f;
    private static final float HEIGHT_RATE = 0.3f;
    private static final float FADE_IN = 1.6f, FADE_OUT = 1.6f;

    public RippleMarkEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(RippleMarkEntity entity) {
        return TEXTURE;
    }

    @Override
    public boolean shouldRender(RippleMarkEntity entity, Frustum frustum, double x, double y, double z) {
        return entity.isAlive();
    }

    @Override
    public void render(RippleMarkEntity entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        double dt = (entity.tickCount + partialTick) / 20.0;
        VertexConsumer buffer = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));

        for (double offset : TIME_OFFSETS) {
            double mod = Math.floorMod((long) ((dt - offset) * 1000), (long) (CYCLE * 1000)) / 1000.0;
            float alpha = computeAlpha(mod);
            if (alpha <= 0f) {
                continue;
            }
            float size = Mth.lerp((float) (mod / CYCLE), SIZE_START, SIZE_END);
            float height = (float) mod * HEIGHT_RATE;
            int a = Math.round(alpha * 255);

            poseStack.pushPose();
            poseStack.translate(0, height, 0);
            poseStack.scale(size, 1f, size);
            Matrix4f mat = poseStack.last().pose();
            int rgb = entity.getColor();

            vertex(buffer, mat, -0.5f, -0.5f, 0, 0, rgb, a, packedLight);
            vertex(buffer, mat, 0.5f, -0.5f, 1, 0, rgb, a, packedLight);
            vertex(buffer, mat, 0.5f, 0.5f, 1, 1, rgb, a, packedLight);
            vertex(buffer, mat, -0.5f, 0.5f, 0, 1, rgb, a, packedLight);

            poseStack.popPose();
        }
    }

    private static float computeAlpha(double mod) {
        if (mod < FADE_IN) {
            return (float) (mod / FADE_IN);
        }
        if (mod > CYCLE - FADE_OUT) {
            return (float) (1 - (mod - (CYCLE - FADE_OUT)) / FADE_OUT);
        }
        return 1.0f;
    }

    private static void vertex(VertexConsumer buffer, Matrix4f mat, float x, float z, float u, float v, int rgb, int alpha, int packedLight) {
        buffer.addVertex(mat, x, 0, z)
                .setColor((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(packedLight)
                .setNormal(0, 1, 0);
    }
}
