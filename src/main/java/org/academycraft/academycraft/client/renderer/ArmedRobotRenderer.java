package org.academycraft.academycraft.client.renderer;

import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;

/** A {@link RobotRenderer} that also draws held items (vanilla ItemInHandLayer): the Security Gunner's real rifle. */
public class ArmedRobotRenderer<T extends net.minecraft.world.entity.Mob, M extends EntityModel<T> & ArmedModel> extends RobotRenderer<T, M> {

    public ArmedRobotRenderer(EntityRendererProvider.Context context, M model, String name, float shadow, float scale) {
        super(context, model, name, shadow, scale);
        addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
    }
}
