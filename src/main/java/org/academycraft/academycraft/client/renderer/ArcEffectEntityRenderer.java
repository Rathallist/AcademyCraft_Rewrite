package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.client.render.arc.ArcGeometry;
import org.academycraft.academycraft.entity.ArcEffectEntity;
import org.joml.Matrix4f;

/**
 * Renders {@link ArcEffectEntity} using the real ported texture
 * ({@code textures/effects/arc/line_segment.png}, from the original's
 * {@code cn.academy.client.render.util.ArcFactory.TEXTURE}) and a translucent, fullbright
 * ({@code entityTranslucentEmissive} -- the modern-pipeline equivalent of the original's
 * {@code GL11.glDisable(GL11.GL_LIGHTING)} + {@code SRC_ALPHA}/{@code ONE_MINUS_SRC_ALPHA} blend)
 * blend, instead of the immediate-mode-GL quad strip + legacy {@code ShaderSimple} the original
 * used -- the modern {@link com.mojang.blaze3d.vertex.VertexConsumer}/{@link RenderType} pipeline
 * doesn't have per-draw-call custom GLSL shaders in the same way, so a built-in unlit-translucent
 * {@code RenderType} standing in for that legacy shader is the direct equivalent, not a
 * simplification of it.
 * <p>
 * The arc's local space (X = along its length, Y/Z = perpendicular wiggle, see
 * {@link ArcGeometry}) is mapped to world space using the entity's own look direction
 * ({@link ArcEffectEntity#getViewVector}) as the forward axis and an arbitrary-but-stable
 * perpendicular basis for Y/Z -- the original achieved the same mapping via
 * {@code GL11.glRotatef(yaw+90,...)}/{@code glRotatef(pitch,...)}; since the fractal geometry's own
 * Y/Z perturbation is already random, the exact roll orientation of that basis isn't visually
 * meaningful, only that it's perpendicular to the look direction.
 */
public final class ArcEffectEntityRenderer extends EntityRenderer<ArcEffectEntity> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/effects/arc/line_segment.png");

    public ArcEffectEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(ArcEffectEntity entity) {
        return TEXTURE;
    }

    @Override
    public boolean shouldRender(ArcEffectEntity entity, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z) {
        // Matches the original's ignoreFrustumCheck -- the arc's bounding box is tiny (0.1x0.1) but
        // its actual geometry extends the full cast range, so frustum culling against the entity's
        // own hitbox would clip it out the moment its origin (the caster's eye) left view.
        return entity.isAlive();
    }

    @Override
    public void render(ArcEffectEntity entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        if (!entity.isVisible()) {
            return;
        }

        Vec3 forward = entity.getViewVector(partialTick);
        Vec3 worldUp = Math.abs(forward.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = forward.cross(worldUp).normalize();
        Vec3 up = right.cross(forward).normalize();

        Matrix4f mat = poseStack.last().pose();
        VertexConsumer buffer = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
        float range = entity.getRange();

        for (ArcGeometry.Segment s : entity.getCurrentPattern().segments) {
            if (s.start().x > range) {
                continue;
            }
            Vec3 segDir = s.end().subtract(s.start());
            Vec3 crossLocal = segDir.cross(new Vec3(0, 0, 1));
            if (crossLocal.lengthSqr() < 1.0e-6) {
                crossLocal = new Vec3(0, 1, 0);
            } else {
                crossLocal = crossLocal.normalize();
            }

            Vec3 p1 = toWorld(s.start().add(crossLocal.scale(s.startWidth())), forward, right, up);
            Vec3 p2 = toWorld(s.start().subtract(crossLocal.scale(s.startWidth())), forward, right, up);
            Vec3 p3 = toWorld(s.end().add(crossLocal.scale(s.endWidth())), forward, right, up);
            Vec3 p4 = toWorld(s.end().subtract(crossLocal.scale(s.endWidth())), forward, right, up);

            int a = Math.round(clamp01((float) s.alpha()) * 255);
            vertex(buffer, mat, p1, 0, 0, a, packedLight);
            vertex(buffer, mat, p2, 0, 1, a, packedLight);
            vertex(buffer, mat, p4, 1, 1, a, packedLight);
            vertex(buffer, mat, p3, 1, 0, a, packedLight);
        }
    }

    private static float clamp01(float v) {
        return v < 0 ? 0 : Math.min(v, 1);
    }

    private static Vec3 toWorld(Vec3 local, Vec3 forward, Vec3 right, Vec3 up) {
        return forward.scale(local.x).add(right.scale(local.y)).add(up.scale(local.z));
    }

    private static void vertex(VertexConsumer buffer, Matrix4f mat, Vec3 pos, float u, float v, int alpha, int packedLight) {
        buffer.addVertex(mat, (float) pos.x, (float) pos.y, (float) pos.z)
                .setColor(255, 255, 255, alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(packedLight)
                .setNormal(0, 1, 0);
    }
}
