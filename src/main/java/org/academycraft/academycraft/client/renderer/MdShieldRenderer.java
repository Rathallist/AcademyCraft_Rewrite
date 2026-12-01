package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.entity.MdShieldEntity;
import org.joml.Matrix4f;

/**
 * Port of {@code RenderMdShield}: the {@code effects/mdshield} disc, facing along the caster's look (yaw, then pitch),
 * spinning about its own axis (speed ramps 0.8 -> 2 rad-ish/s over 1.5 s, as in the original), growing from 20 % to
 * full {@link MdShieldEntity#SIZE} over 15 ticks and fading in over 6. Placed from the owner's interpolated position /
 * look so it doesn't lag behind the caster.
 */
public final class MdShieldRenderer extends EntityRenderer<MdShieldEntity> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/effects/mdshield.png");

    public MdShieldRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(MdShieldEntity entity, Frustum frustum, double x, double y, double z) {
        return entity.isAlive();
    }

    @Override
    public ResourceLocation getTextureLocation(MdShieldEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(MdShieldEntity shield, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float age = shield.tickCount + partialTick;
        float yRot = shield.getYRot();
        float xRot = shield.getXRot();
        pose.pushPose();
        Entity owner = shield.getOwner();
        if (owner != null) {
            Vec3 ownerPos = owner.getPosition(partialTick);
            Vec3 centre = MdShieldEntity.centre(ownerPos, owner.getViewVector(partialTick));
            Vec3 base = new Vec3(Mth.lerp(partialTick, shield.xo, shield.getX()), Mth.lerp(partialTick, shield.yo, shield.getY()),
                    Mth.lerp(partialTick, shield.zo, shield.getZ()));
            Vec3 d = centre.subtract(base);
            pose.translate(d.x, d.y, d.z);
            yRot = owner.getViewYRot(partialTick);
            xRot = owner.getViewXRot(partialTick);
        }
        // Spin speeding up over the first 30 ticks (the original's 0.8 -> 2 ramp), 4 -> 10 deg/tick, integrated.
        float ramp = Math.min(age, 30f);
        float spin = 4f * ramp + 0.1f * ramp * ramp + 10f * Math.max(0f, age - 30f);
        pose.mulPose(Axis.YP.rotationDegrees(-yRot));
        pose.mulPose(Axis.XP.rotationDegrees(xRot));
        pose.mulPose(Axis.ZP.rotationDegrees(spin));
        float size = MdShieldEntity.SIZE * Mth.lerp(Math.min(age / 15f, 1f), 0.2f, 1f);
        float alpha = Math.min(age / 6f, 1f);
        pose.scale(size, size, 1f);

        Matrix4f m = pose.last().pose();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
        int a = Math.round(alpha * 255);
        // Both windings: visible from the caster's side and from the front.
        v(vc, m, -0.5f, -0.5f, 0, 1, a);
        v(vc, m, 0.5f, -0.5f, 1, 1, a);
        v(vc, m, 0.5f, 0.5f, 1, 0, a);
        v(vc, m, -0.5f, 0.5f, 0, 0, a);
        v(vc, m, -0.5f, 0.5f, 0, 0, a);
        v(vc, m, 0.5f, 0.5f, 1, 0, a);
        v(vc, m, 0.5f, -0.5f, 1, 1, a);
        v(vc, m, -0.5f, -0.5f, 0, 1, a);
        pose.popPose();
    }

    private static void v(VertexConsumer vc, Matrix4f m, float x, float y, float u, float v, int a) {
        vc.addVertex(m, x, y, 0).setColor(255, 255, 255, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }
}
