package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.armor.ArmorItems;
import org.academycraft.academycraft.client.model.NpcUniformModel;

/**
 * Phase 6b: a Judgment armband pinned on the worn chestplate, drawn on the right upper arm. Reuses the Judgment NPCs'
 * armband piece + texture (NpcUniformModel "armband", uniform_layer.png), widened around the arm so it sits over a
 * sleeve / shoulder pad instead of sinking into it.
 */
public final class ArmbandLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/entity/npc/uniform_layer.png");
    /** Widening around the arm axis (x/z) so the band clears chest armour; arm axis at x = -1 px in arm space. */
    private static final float WIDEN = 1.22f, ARM_AXIS_X = -1f / 16f;

    private final ModelPart armband;

    public ArmbandLayer(RenderLayerParent<T, M> parent, EntityModelSet models) {
        super(parent);
        this.armband = models.bakeLayer(NpcUniformModel.LAYER).getChild("armband");
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity.isInvisible() || !ArmorItems.hasArmband(entity.getItemBySlot(EquipmentSlot.CHEST))) {
            return;
        }
        pose.pushPose();
        getParentModel().rightArm.translateAndRotate(pose);
        // Slim arms are 3 px, centred half a pixel further in: re-centre the 4-px band there and narrow it.
        boolean slim = org.academycraft.academycraft.client.ArmorClient.isSlim(entity);
        float axis = slim ? ARM_AXIS_X / 2f : ARM_AXIS_X;
        pose.translate(axis, 0, 0);
        pose.scale(WIDEN * (slim ? 0.75f : 1f), 1f, WIDEN);
        pose.translate(-ARM_AXIS_X, 0, 0);
        armband.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light,
                LivingEntityRenderer.getOverlayCoords(entity, 0.0F));
        pose.popPose();
    }
}
