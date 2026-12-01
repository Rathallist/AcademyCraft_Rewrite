package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import org.academycraft.academycraft.client.model.SentryTurretModel;
import org.academycraft.academycraft.entity.robot.SentryTurretEntity;

/**
 * Sentry turret: shulker-style mount rotation (model "up" points away from the host block, rotated around
 * the cell center) plus the slide-out: while (re)deploying the whole turret is translated back into the
 * host block by {@code 1 - progress}. Fully retracted = not drawn at all (and no shadow).
 */
public class SentryTurretRenderer extends RobotRenderer<SentryTurretEntity, SentryTurretModel<SentryTurretEntity>> {

    public SentryTurretRenderer(EntityRendererProvider.Context context) {
        super(context, new SentryTurretModel<>(context.bakeLayer(SentryTurretModel.LAYER)), "sentry_turret", 0.6f, 1f);
    }

    @Override
    public void render(SentryTurretEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float p = entity.getDeployProgress(partialTick);
        if (p <= 0.001f) {
            return;
        }
        shadowRadius = entity.getAttachFace() == net.minecraft.core.Direction.DOWN ? 0.6f * p : 0f;
        super.render(entity, yaw, partialTick, pose, buffers, light);
    }

    @Override
    protected void setupRotations(SentryTurretEntity entity, PoseStack pose, float bob, float yBodyRot, float partialTick, float scale) {
        pose.rotateAround(entity.getAttachFace().getOpposite().getRotation(), 0f, 0.5f, 0f);
        float p = entity.getDeployProgress(partialTick);
        pose.translate(0, -(1f - p) * 0.95f, 0);
        super.setupRotations(entity, pose, bob, yBodyRot, partialTick, scale);
    }
}
