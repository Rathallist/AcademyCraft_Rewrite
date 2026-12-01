package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.entity.SilbarnEntity;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Port of {@code EntitySilbarn.RenderSibarn}. The original model ({@code models/silbarn.obj}) is a single thin box,
 * 6.64 x 0.2 x 11.28 units at scale 0.05 -- a silicon wafer -- so it's drawn directly: the two big faces use the
 * patterned region of {@code models/silbarn.png} (u 0.024..0.599), the edges its narrow strip (u 0.619..0.636), with
 * the OBJ's v flipped. Tumbles about a per-entity random axis like the original, at 9 deg / tick.
 */
public final class SilbarnRenderer extends EntityRenderer<SilbarnEntity> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/entity/silbarn.png");
    private static final float HX = 3.318f * 0.05f, HY = 0.15f * 0.05f, HZ = 5.64f * 0.05f;

    public SilbarnRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(SilbarnEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(SilbarnEntity e, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(0, 0.2, 0);
        long seed = e.getUUID().getLeastSignificantBits();
        Vector3f axis = new Vector3f((seed & 0xFF) - 128, ((seed >> 8) & 0xFF) - 128, ((seed >> 16) & 0xFF) - 128);
        if (axis.lengthSquared() < 1) {
            axis.set(0, 1, 0);
        }
        axis.normalize();
        pose.mulPose(new org.joml.Quaternionf().fromAxisAngleDeg(axis, (e.tickCount + partialTick) * 9f));
        pose.mulPose(Axis.YP.rotationDegrees(-e.getYRot()));
        Matrix4f m = pose.last().pose();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        // Big faces (top / bottom): u 0.0237..0.5989, v (flipped) 0.0073..0.9852.
        float u0 = 0.0237f, u1 = 0.5989f, v0 = 0.0073f, v1 = 0.9852f;
        face(vc, m, light, new float[]{-HX, HY, -HZ, HX, HY, -HZ, HX, HY, HZ, -HX, HY, HZ}, u0, v0, u1, v1, 0, 1, 0);
        face(vc, m, light, new float[]{-HX, -HY, HZ, HX, -HY, HZ, HX, -HY, -HZ, -HX, -HY, -HZ}, u0, v0, u1, v1, 0, -1, 0);
        // Edges: the narrow strip.
        float s0 = 0.619f, s1 = 0.636f, t0 = 0.41f, t1 = 0.985f;
        face(vc, m, light, new float[]{-HX, -HY, HZ, -HX, HY, HZ, HX, HY, HZ, HX, -HY, HZ}, s0, t0, s1, t1, 0, 0, 1);
        face(vc, m, light, new float[]{HX, -HY, -HZ, HX, HY, -HZ, -HX, HY, -HZ, -HX, -HY, -HZ}, s0, t0, s1, t1, 0, 0, -1);
        face(vc, m, light, new float[]{HX, -HY, HZ, HX, HY, HZ, HX, HY, -HZ, HX, -HY, -HZ}, s0, t0, s1, t1, 1, 0, 0);
        face(vc, m, light, new float[]{-HX, -HY, -HZ, -HX, HY, -HZ, -HX, HY, HZ, -HX, -HY, HZ}, s0, t0, s1, t1, -1, 0, 0);
        pose.popPose();
        super.render(e, yaw, partialTick, pose, buffers, light);
    }

    private static void face(VertexConsumer vc, Matrix4f m, int light, float[] p, float u0, float v0, float u1, float v1,
                             float nx, float ny, float nz) {
        float[][] uv = {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}};
        for (int i = 0; i < 4; i++) {
            vc.addVertex(m, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).setColor(255, 255, 255, 255).setUv(uv[i][0], uv[i][1])
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(nx, ny, nz);
        }
    }
}
