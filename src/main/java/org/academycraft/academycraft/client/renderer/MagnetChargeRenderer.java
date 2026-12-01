package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.entity.MagnetChargeEntity;

/**
 * Draws {@link MagnetChargeEntity}'s ammo item hovering in front of its owner, re-anchored every frame
 * to the owner's interpolated eye/look (see {@link MagnetChargeEntity#anchor}) so it stays glued to
 * the view instead of trailing a tick behind. The item faces along the owner's look and spins around
 * that axis (rifling-style), accelerating with charge, with a small wobble that tightens as it charges.
 */
public final class MagnetChargeRenderer extends EntityRenderer<MagnetChargeEntity> {

    private static final float SCALE = 0.55f;

    private final ItemRenderer itemRenderer;

    public MagnetChargeRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public boolean shouldRender(MagnetChargeEntity entity, Frustum frustum, double x, double y, double z) {
        return entity.isAlive();
    }

    @Override
    public void render(MagnetChargeEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        ItemStack stack = entity.getItem();
        if (stack.isEmpty()) {
            return;
        }
        poseStack.pushPose();
        Entity owner = entity.getOwner();
        float yaw, pitch;
        if (owner != null) {
            Vec3 target = MagnetChargeEntity.anchor(owner, partialTick);
            Vec3 here = entity.getPosition(partialTick);
            poseStack.translate(target.x - here.x, target.y - here.y, target.z - here.z);
            yaw = owner.getViewYRot(partialTick);
            pitch = owner.getViewXRot(partialTick);
        } else {
            yaw = entity.getYRot();
            pitch = entity.getXRot();
        }
        float charge = entity.getCharge(partialTick);
        float time = entity.tickCount + partialTick;
        // Gentle bob that calms down as the charge locks in.
        poseStack.translate(0, Mth.sin(time * 0.25f) * 0.03f * (1f - charge), 0);
        poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        // The flat item sprite now faces the viewer along the look axis; spin it around that axis.
        poseStack.mulPose(Axis.ZP.rotationDegrees(entity.getSpinDegrees(partialTick)));
        float s = SCALE * (1f + 0.15f * charge);
        poseStack.scale(s, s, s);
        itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, 0xF000F0, OverlayTexture.NO_OVERLAY,
                poseStack, bufferSource, entity.level(), entity.getId());
        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(MagnetChargeEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
