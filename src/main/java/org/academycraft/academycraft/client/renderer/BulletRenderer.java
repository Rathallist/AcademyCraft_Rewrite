package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.weapon.BulletEntity;
import org.joml.Matrix4f;

/**
 * Gun tracer: a glowing streak behind the projectile, facing the camera (lightning render type: additive, no texture).
 * Bright head fading to a transparent tail; yellow for rounds / pellets, cyan for taser bolts.
 */
public class BulletRenderer extends EntityRenderer<BulletEntity> {

    public BulletRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(BulletEntity entity, Frustum frustum, double x, double y, double z) {
        return true; // tiny + fast: never frustum-culled away mid-flight
    }

    @Override
    public void render(BulletEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        Vec3 v = entity.getDeltaMovement();
        if (v.lengthSqr() < 1.0e-4) {
            return;
        }
        Vec3 dir = v.normalize();
        BulletEntity.Kind kind = entity.kind();
        float len = kind == BulletEntity.Kind.PELLET ? 0.6f : kind == BulletEntity.Kind.TASER ? 0.9f : 1.4f;
        float width = kind == BulletEntity.Kind.TASER ? 0.05f : 0.03f;
        int r = 255, g = kind == BulletEntity.Kind.TASER ? 230 : 225, b = kind == BulletEntity.Kind.TASER ? 255 : 120;
        if (kind == BulletEntity.Kind.TASER) {
            r = 140;
        }
        Vec3 here = entity.getPosition(partialTick);
        Vec3 toCam = entityRenderDispatcher.camera.getPosition().subtract(here);
        Vec3 side = dir.cross(toCam);
        if (side.lengthSqr() < 1.0e-6) {
            return;
        }
        side = side.normalize().scale(width);
        Vec3 tail = dir.scale(-len);
        Matrix4f m = pose.last().pose();
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        vertex(vc, m, side, r, g, b, 230);
        vertex(vc, m, side.scale(-1), r, g, b, 230);
        vertex(vc, m, tail.subtract(side), r, g, b, 0);
        vertex(vc, m, tail.add(side), r, g, b, 0);
        super.render(entity, yaw, partialTick, pose, buffers, light);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Vec3 p, int r, int g, int b, int a) {
        vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, b, a);
    }

    @Override
    public ResourceLocation getTextureLocation(BulletEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
