package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Random;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.entity.CurrentWingEntity;

/**
 * Vector Manipulation Flight's wings = a port of the original's StormWingEffect + TornadoEffect/TornadoRenderer: four
 * little tornadoes (stacked, wobbling, spinning rings textured with the original effects/tornado_ring) sprouting from
 * the upper back in an X, tilted backwards. Called by CurrentWingRenderer for {@link CurrentWingEntity#STYLE_VECTOR}.
 */
final class StormWingRender {

    private static final ResourceLocation TEXTURE = TornadoRender.TEXTURE;

    /** TornadoEffect(ht = 2, sz = 0.16, dscale = 2.0), divide = 40 (original values). */
    private static final double HT = 2, SZ = 0.16, DSCALE = 2.0;

    /** Per tornado: translation + rotation (deg) from the original StormWingEffect (sep = 45). */
    private static final double[][] SUB = {
            {-0.1, -0.3, 0.1, 0, 45, 45},
            {0.1, -0.3, 0.1, 0, -45, -45},
            {-0.1, -0.5, -0.1, 0, -45, 45},
            {0.1, -0.5, -0.1, 0, 45, -45}};

    private StormWingRender() {
    }

    static void render(CurrentWingEntity wings, Entity owner, float partialTick, PoseStack poseStack, MultiBufferSource buffers) {
        // Original alpha: grows to 0.7 while charging.
        float alpha = 0.7f * wings.getGrowth(partialTick);
        if (alpha <= 0.02f) {
            return;
        }
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
        float bodyYaw = owner instanceof LivingEntity l ? Mth.rotLerp(partialTick, l.yBodyRotO, l.yBodyRot) : owner.getYRot();
        float pitch = owner.getViewXRot(partialTick);
        double time = (wings.level().getGameTime() + partialTick) / 20.0 * 4.0;

        poseStack.pushPose();
        // Anchor: owner position + 1.6 (original), relative to the wing entity's own render origin.
        var anchor = owner.getPosition(partialTick);
        var here = wings.getPosition(partialTick);
        poseStack.translate(anchor.x - here.x, anchor.y - here.y + (owner.isCrouching() ? 1.3 : 1.6), anchor.z - here.z);
        poseStack.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch * 0.2f));
        poseStack.mulPose(Axis.XP.rotationDegrees(-70));
        poseStack.translate(0, 0.2, -0.5);
        for (int i = 0; i < SUB.length; i++) {
            double[] t = SUB[i];
            poseStack.pushPose();
            poseStack.translate(t[0], t[1], t[2]);
            poseStack.mulPose(Axis.XP.rotationDegrees((float) t[3]));
            poseStack.mulPose(Axis.YP.rotationDegrees((float) t[4]));
            poseStack.mulPose(Axis.ZP.rotationDegrees((float) t[5]));
            tornado(vc, poseStack.last(), new Random(wings.getId() * 131L + i), time, alpha * 0.7f);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    /** One TornadoEffect(ht = 2, sz = 0.16, dscale = 2.0) -- see {@link TornadoRender}. */
    private static void tornado(VertexConsumer vc, PoseStack.Pose pose, Random rng, double gameTime, float alpha) {
        TornadoRender.draw(vc, pose, rng, gameTime, alpha, HT, SZ, 1.0, DSCALE);
    }
}
