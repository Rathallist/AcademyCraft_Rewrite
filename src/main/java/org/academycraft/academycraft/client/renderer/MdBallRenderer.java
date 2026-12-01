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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.entity.MdBallEntity;
import org.joml.Matrix4f;

/**
 * Port of {@code EntityMdBall.R}: two camera-facing quads -- the soft {@code mdball/glow} (0.7 wide) under one of five
 * flickering core frames {@code mdball/0-4} (0.5 wide). Alpha fades in to 0.6 over the first 6 ticks and "wiggles";
 * when fired the ball swells to x1.5 at full alpha, then shrinks to nothing (the original's burst timing). Drawn at
 * the owner's interpolated eye + the ball's offset so it sticks to the caster without jitter (the original's own
 * render-position hack for the same reason).
 */
public final class MdBallRenderer extends EntityRenderer<MdBallEntity> {

    private static final ResourceLocation GLOW = tex("glow");
    private static final ResourceLocation[] CORES = {tex("0"), tex("1"), tex("2"), tex("3"), tex("4")};

    public MdBallRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/effects/mdball/" + name + ".png");
    }

    @Override
    public boolean shouldRender(MdBallEntity entity, Frustum frustum, double x, double y, double z) {
        return entity.isAlive();
    }

    @Override
    public ResourceLocation getTextureLocation(MdBallEntity entity) {
        return GLOW;
    }

    @Override
    public void render(MdBallEntity ball, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float age = ball.tickCount + partialTick;
        float fired = ball.firedAge(partialTick);
        float alpha;
        float size;
        if (fired < 0) {
            alpha = Math.min(0.6f, age / 6f * 0.6f);
            size = 1f;
        } else {
            float burst = MdBallEntity.BURST_TICKS;
            float t = fired / burst;
            if (t < 0.66f) {
                alpha = Mth.lerp(t / 0.66f, 0.6f, 1f);
                size = Mth.lerp(t / 0.66f, 1f, 1.5f);
            } else {
                float k = Math.min(1f, (t - 0.66f) / 0.34f);
                alpha = 1f - k;
                size = 1.5f * (1f - k);
            }
        }
        if (alpha <= 0.01f || size <= 0.01f) {
            return;
        }
        // Smooth noise in 0..1 standing in for the original's random-walk alpha wiggle.
        float wiggle = 0.5f + 0.25f * Mth.sin(age * 1.7f + ball.getId()) + 0.25f * Mth.sin(age * 3.1f + ball.getId() * 0.7f);
        int frame = Math.floorMod((int) (age / 2.5f) * 31 + ball.getId() * 17, CORES.length);

        pose.pushPose();
        Entity owner = ball.getOwner();
        if (owner != null) {
            Vec3 eye = owner.getEyePosition(partialTick);
            Vec3 centre = ball.centreFrom(eye);
            Vec3 base = new Vec3(Mth.lerp(partialTick, ball.xo, ball.getX()), Mth.lerp(partialTick, ball.yo, ball.getY()),
                    Mth.lerp(partialTick, ball.zo, ball.getZ()));
            Vec3 d = centre.subtract(base);
            pose.translate(d.x, d.y, d.z);
        }
        // The original's small circular drift.
        float phase = age / 6f;
        pose.translate(0.03 * Mth.sin(phase), 0.04 * Mth.cos(phase * 1.4f + Mth.PI / 3.5f), 0.03 * Mth.cos(phase));
        pose.mulPose(entityRenderDispatcher.cameraOrientation());

        quad(buffers.getBuffer(RenderType.entityTranslucentEmissive(GLOW)), pose, 0.7f * size, alpha * (0.3f + wiggle * 0.7f));
        quad(buffers.getBuffer(RenderType.entityTranslucentEmissive(CORES[frame])), pose, 0.5f * size, alpha * (0.8f + 0.2f * wiggle));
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
