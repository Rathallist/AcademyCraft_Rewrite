package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.entity.robot.EnergyBoltEntity;
import org.joml.Matrix4f;

/** Camera-facing glowing cyan orb (dragon-fireball style billboard). */
public class EnergyBoltRenderer extends EntityRenderer<EnergyBoltEntity> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/entity/robot/energy_bolt.png");
    private static final RenderType TYPE = RenderType.entityTranslucentEmissive(TEXTURE);

    public EnergyBoltRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(EnergyBoltEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(0, 0.15, 0);
        pose.scale(0.45f, 0.45f, 0.45f);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.mulPose(Axis.ZP.rotationDegrees((entity.tickCount + partialTick) * 25f));
        Matrix4f m = pose.last().pose();
        VertexConsumer vc = buffers.getBuffer(TYPE);
        v(vc, m, -0.5f, -0.5f, 0, 1);
        v(vc, m, 0.5f, -0.5f, 1, 1);
        v(vc, m, 0.5f, 0.5f, 1, 0);
        v(vc, m, -0.5f, 0.5f, 0, 0);
        pose.popPose();
        super.render(entity, yaw, partialTick, pose, buffers, light);
    }

    private static void v(VertexConsumer vc, Matrix4f m, float x, float y, float u, float v) {
        vc.addVertex(m, x, y, 0).setColor(255, 255, 255, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }

    @Override
    public ResourceLocation getTextureLocation(EnergyBoltEntity entity) {
        return TEXTURE;
    }
}
