package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Random;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.entity.VecWaveEntity;

/**
 * Port of the original's WaveEffectRenderer: {@link #RINGS} glow_circle discs stacked along the wave direction, each
 * fading in and out on its own little delay while the whole wave grows and drifts forward.
 */
public final class VecWaveRenderer extends EntityRenderer<VecWaveEntity> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/effects/vecmanip/glow_circle.png");
    private static final int RINGS = 2;
    private static final float SIZE = 1.1f;

    public VecWaveRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(VecWaveEntity entity, Frustum frustum, double x, double y, double z) {
        return entity.isAlive();
    }

    @Override
    public ResourceLocation getTextureLocation(VecWaveEntity entity) {
        return TEXTURE;
    }

    /** Original alpha curve: 0 -> 1 by 20%, hold, -> 0 at 100%. */
    private static float alphaCurve(float t) {
        if (t <= 0 || t >= 1) {
            return 0;
        }
        return t < 0.2f ? t / 0.2f : t > 0.8f ? (1 - t) / 0.2f : 1f;
    }

    /** Original size curve: 0.4 -> 0.8 (first 0.2) -> 1.5 (at 2.5). */
    private static float sizeCurve(float t) {
        return t < 0.2f ? Mth.lerp(t / 0.2f, 0.4f, 0.8f) : Mth.lerp((t - 0.2f) / 2.3f, 0.8f, 1.5f);
    }

    @Override
    public void render(VecWaveEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int packedLight) {
        float age = entity.tickCount + partialTick;
        float maxAlpha = alphaCurve(age / VecWaveEntity.LIFE);
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
        Random rng = new Random(entity.getId() * 7919L);
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getYRot()));
        poseStack.mulPose(Axis.XP.rotationDegrees(entity.getXRot()));
        poseStack.translate(0, 0, age / 40f);
        float sizeScale = sizeCurve(Math.min(1.62f, age / 20f));
        for (int i = 0; i < RINGS; i++) {
            int life = 8 + rng.nextInt(5);
            double offset = i * 1.5 + (rng.nextDouble() - 0.5) * 0.6;
            float size = SIZE * (0.8f + rng.nextFloat() * 0.4f);
            int delay = i * 2 + rng.nextInt(3) - 1;
            float alpha = Math.min(maxAlpha, alphaCurve((age - delay) / life)) * 0.7f;
            if (alpha <= 0) {
                continue;
            }
            poseStack.pushPose();
            poseStack.translate(0, 0, offset);
            float s = size * sizeScale;
            poseStack.scale(s, s, 1);
            quad(vc, poseStack.last(), Math.round(alpha * 255));
            poseStack.popPose();
        }
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffers, packedLight);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose, int a) {
        vertex(vc, pose, -0.5f, -0.5f, 0, 1, a);
        vertex(vc, pose, 0.5f, -0.5f, 1, 1, a);
        vertex(vc, pose, 0.5f, 0.5f, 1, 0, a);
        vertex(vc, pose, -0.5f, 0.5f, 0, 0, a);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float u, float v, int a) {
        vc.addVertex(pose, x, y, 0).setColor(255, 255, 255, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, 1);
    }
}
