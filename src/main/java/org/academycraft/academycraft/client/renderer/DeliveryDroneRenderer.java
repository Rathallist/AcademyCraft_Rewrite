package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.client.model.PatrolDroneModel;
import org.academycraft.academycraft.entity.DeliveryDroneEntity;

/**
 * Delivery drone: the Patrol Drone's geometry in a white/orange delivery livery (own texture), rotors spinning, the
 * ordered item hanging under it until it's handed over.
 */
public class DeliveryDroneRenderer extends EntityRenderer<DeliveryDroneEntity> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/entity/robot/delivery_drone.png");

    private final ModelPart root;
    private final ModelPart[] rotors;
    private final ItemRenderer items;

    public DeliveryDroneRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        root = ctx.bakeLayer(PatrolDroneModel.LAYER);
        ModelPart core = root.getChild("core");
        rotors = new ModelPart[]{core.getChild("rotor_ne"), core.getChild("rotor_nw"), core.getChild("rotor_se"), core.getChild("rotor_sw")};
        items = ctx.getItemRenderer();
        shadowRadius = 0.3f;
    }

    @Override
    public void render(DeliveryDroneEntity drone, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180f - drone.getYRot()));
        float spin = (drone.tickCount + partialTick) * 1.6f;
        for (int k = 0; k < rotors.length; k++) {
            rotors[k].yRot = k % 2 == 0 ? spin : -spin;
        }
        pose.pushPose();
        pose.scale(-1f, -1f, 1f);
        pose.translate(0f, -1.501f, 0f);
        root.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        ItemStack cargo = drone.cargo();
        if (!cargo.isEmpty()) {
            pose.translate(0f, -0.35f, 0f);
            pose.scale(0.8f, 0.8f, 0.8f);
            items.renderStatic(cargo, ItemDisplayContext.GROUND, light, OverlayTexture.NO_OVERLAY, pose, buffers, drone.level(), drone.getId());
        }
        pose.popPose();
        super.render(drone, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(DeliveryDroneEntity drone) {
        return TEXTURE;
    }
}
