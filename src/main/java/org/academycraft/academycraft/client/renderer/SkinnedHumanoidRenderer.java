package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import org.academycraft.academycraft.entity.SkinnedHumanoid;

import java.util.UUID;

/**
 * Renders Radio Noise clones and the vacant body with their owner's real skin (taken from the tab
 * list when the owner is online -- no web lookup, so it also works offline/in dev, where it falls
 * back to the UUID's default skin), on the matching wide or slim player model, with armour and held
 * items.
 */
public final class SkinnedHumanoidRenderer<T extends Mob & SkinnedHumanoid> extends HumanoidMobRenderer<T, PlayerModel<T>> {

    private final PlayerModel<T> wide;
    private final PlayerModel<T> slim;

    public SkinnedHumanoidRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
        this.wide = getModel();
        this.slim = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                context.getModelManager()));
        addLayer(new ArmbandLayer<>(this, context.getModelSet())); // Phase 6b: pinned Judgment armband
    }

    public static PlayerSkin skinOf(SkinnedHumanoid entity) {
        UUID owner = entity.getSkinOwner();
        if (owner == null) {
            return DefaultPlayerSkin.get(new UUID(0, 0));
        }
        var connection = Minecraft.getInstance().getConnection();
        PlayerInfo info = connection == null ? null : connection.getPlayerInfo(owner);
        return info != null ? info.getSkin() : DefaultPlayerSkin.get(owner);
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        this.model = skinOf(entity).model() == PlayerSkin.Model.SLIM ? slim : wide;
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    /** Same 15/16 scale vanilla's PlayerRenderer applies -- without it clones look a size bigger than players. */
    @Override
    protected void scale(T entity, PoseStack poseStack, float partialTick) {
        poseStack.scale(0.9375f, 0.9375f, 0.9375f);
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return skinOf(entity).texture();
    }
}
