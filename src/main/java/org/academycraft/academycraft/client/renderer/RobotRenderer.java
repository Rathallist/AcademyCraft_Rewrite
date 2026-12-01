package org.academycraft.academycraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Shared renderer for the city robots: the generated model + {@code textures/entity/robot/<name>.png},
 * plus a fullbright {@code <name>_glow.png} layer for eyes/visors/barrel tips (EyesLayer), optional scale.
 */
public class RobotRenderer<T extends net.minecraft.world.entity.Mob, M extends EntityModel<T>> extends MobRenderer<T, M> {

    private final ResourceLocation texture;
    private final float scale;

    public RobotRenderer(EntityRendererProvider.Context context, M model, String name, float shadow, float scale) {
        super(context, model, shadow * scale);
        this.texture = ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/entity/robot/" + name + ".png");
        this.scale = scale;
        RenderType glow = RenderType.eyes(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/entity/robot/" + name + "_glow.png"));
        addLayer(new EyesLayer<T, M>((RenderLayerParent<T, M>) this) {
            @Override
            public RenderType renderType() {
                return glow;
            }
        });
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return texture;
    }

    @Override
    protected void scale(T entity, PoseStack poseStack, float partialTick) {
        if (scale != 1f) {
            poseStack.scale(scale, scale, scale);
        }
    }
}
