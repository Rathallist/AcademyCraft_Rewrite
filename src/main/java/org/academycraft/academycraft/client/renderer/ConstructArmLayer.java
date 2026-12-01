package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.vanilla.meltdowner.skill.HardElectronConstructSkill;

/**
 * Hard Electron Construct's arm, third person: the player's main arm drawn again, inflated, with a translucent glowing
 * electron texture ({@code textures/entity/construct_arm.png}), flickering. First person: see
 * {@code client.MeltdownerClient#onRenderArm}, which uses {@link #renderGlow} too.
 */
public final class ConstructArmLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    public static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/entity/construct_arm.png");
    private static final float INFLATE = 1.18f;

    public ConstructArmLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
                       float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (player.isInvisible() || !HardElectronConstructSkill.armInUse(player)) {
            return;
        }
        PlayerModel<AbstractClientPlayer> model = getParentModel();
        ModelPart arm = player.getMainArm() == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        renderGlow(arm, pose, buffers, ageInTicks + player.getId());
    }

    /** Draws {@code arm} (already posed) again, inflated, in the glowing electron texture. */
    public static void renderGlow(ModelPart arm, PoseStack pose, MultiBufferSource buffers, float time) {
        float sx = arm.xScale, sy = arm.yScale, sz = arm.zScale;
        arm.xScale = sx * INFLATE;
        arm.yScale = sy * 1.06f;
        arm.zScale = sz * INFLATE;
        float flicker = 0.55f + 0.2f * Mth.sin(time * 0.9f) + 0.1f * Mth.sin(time * 2.3f);
        int color = (Math.round(Mth.clamp(flicker, 0f, 1f) * 255) << 24) | 0xFFFFFF;
        arm.render(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE)), LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY, color);
        arm.xScale = sx;
        arm.yScale = sy;
        arm.zScale = sz;
    }
}
