package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import org.academycraft.academycraft.entity.MdMineEntity;
import org.joml.Matrix4f;

/**
 * An Electron Field mine: the original's {@code mdball/glow} under a flickering {@code mdball_active/0-3} core (the
 * "charged" ball frames), bobbing gently and pulsing so it reads as armed.
 */
public final class MdMineRenderer extends EntityRenderer<MdMineEntity> {

    private static final ResourceLocation GLOW =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/effects/mdball/glow.png");
    private static final ResourceLocation[] CORES = new ResourceLocation[4];

    static {
        for (int i = 0; i < CORES.length; i++) {
            CORES[i] = ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/effects/mdball_active/" + i + ".png");
        }
    }

    public MdMineRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(MdMineEntity entity, Frustum frustum, double x, double y, double z) {
        return entity.isAlive() && super.shouldRender(entity, frustum, x, y, z);
    }

    @Override
    public ResourceLocation getTextureLocation(MdMineEntity entity) {
        return GLOW;
    }

    @Override
    public void render(MdMineEntity mine, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float age = mine.tickCount + partialTick;
        float fadeIn = Math.min(1f, age / MdMineEntity.ARM_TICKS);
        float pulse = 0.75f + 0.25f * Mth.sin(age * 0.35f + mine.getId());
        int frame = Math.floorMod((int) (age / 2f) * 7 + mine.getId() * 13, CORES.length);
        pose.pushPose();
        pose.translate(0, 0.25 + 0.08 * Mth.sin(age * 0.12f + mine.getId()), 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        quad(buffers.getBuffer(RenderType.entityTranslucentEmissive(GLOW)), pose, 0.8f, 0.55f * fadeIn * pulse);
        quad(buffers.getBuffer(RenderType.entityTranslucentEmissive(CORES[frame])), pose, 0.45f, 0.9f * fadeIn);
        pose.popPose();
    }

    private static void quad(VertexConsumer vc, PoseStack pose, float width, float alpha) {
        Matrix4f m = pose.last().pose();
        float h = width / 2;
        int a = Math.round(Mth.clamp(alpha, 0f, 1f) * 255);
        v(vc, m, -h, -h, 0, 1, a);
        v(vc, m, h, -h, 1, 1, a);
        v(vc, m, h, h, 1, 0, a);
        v(vc, m, -h, h, 0, 0, a);
    }

    private static void v(VertexConsumer vc, Matrix4f m, float x, float y, float u, float v, int a) {
        vc.addVertex(m, x, y, 0).setColor(255, 255, 255, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }
}
