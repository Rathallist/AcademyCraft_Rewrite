package org.academycraft.academycraft.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.armor.ArmorItems;
import org.academycraft.academycraft.armor.GearArmorItem;
import org.academycraft.academycraft.client.renderer.ArmbandLayer;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoArmorRenderer;

/**
 * Phase 6b armour visuals: each piece is worn as its set's GeckoLib model (geo/armor/&lt;set&gt;.geo.json from
 * tools/gen_armor_models.py; pattern from the Fate addon's GilgameshClientSetup), and a pinned Judgment armband is
 * drawn on the right arm of players ({@link ArmbandLayer}; clones get it in SkinnedHumanoidRenderer).
 */
@EventBusSubscriber(modid = Academycraft.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ArmorClient {

    private ArmorClient() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, path);
    }

    private static GeoModel<GearArmorItem> model(String set) {
        return new GeoModel<>() {
            @Override
            public ResourceLocation getModelResource(GearArmorItem animatable) {
                return id("geo/armor/" + set + ".geo.json");
            }

            @Override
            public ResourceLocation getTextureResource(GearArmorItem animatable) {
                return id("textures/armor/" + set + ".png");
            }

            @Override
            public ResourceLocation getAnimationResource(GearArmorItem animatable) {
                return id("animations/armor/" + set + ".animation.json");
            }
        };
    }

    @SubscribeEvent
    public static void registerExtensions(RegisterClientExtensionsEvent event) {
        for (var holder : ArmorItems.pieces()) {
            GearArmorItem item = holder.get();
            event.registerItem(new IClientItemExtensions() {
                private Renderer renderer;

                @Override
                public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                    if (renderer == null) {
                        renderer = new Renderer(model(item.set.model), item.set == org.academycraft.academycraft.armor.ArmorSet.RIOT);
                    }
                    renderer.prepForRender(entity, stack, slot, original);
                    return renderer;
                }
            }, item);
        }
    }

    /** Vector Choker: GeckoLib neck band + side electrode (no cables: user 2026-11-17). */
    @SubscribeEvent
    public static void registerChoker(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            private GeoArmorRenderer<org.academycraft.academycraft.item.ChokerItem> renderer;

            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                if (renderer == null) {
                    renderer = new GeoArmorRenderer<org.academycraft.academycraft.item.ChokerItem>(new GeoModel<org.academycraft.academycraft.item.ChokerItem>() {
                        @Override
                        public ResourceLocation getModelResource(org.academycraft.academycraft.item.ChokerItem a) {
                            return id("geo/armor/vector_choker.geo.json");
                        }

                        @Override
                        public ResourceLocation getTextureResource(org.academycraft.academycraft.item.ChokerItem a) {
                            return id("textures/armor/vector_choker.png");
                        }

                        @Override
                        public ResourceLocation getAnimationResource(org.academycraft.academycraft.item.ChokerItem a) {
                            return id("animations/armor/vector_choker.animation.json");
                        }
                    });
                }
                renderer.prepForRender(entity, stack, slot, original);
                return renderer;
            }
        }, org.academycraft.academycraft.item.ModItems.VECTOR_CHOKER.get());
    }

    /**
     * GeoArmorRenderer + (a) translucent render type for sets with see-through parts (riot face shield), (b) slim
     * arms: the models are built for the 4-px arm, so on 3-px (slim) players / clones the arm bones are narrowed
     * around their pivot -- otherwise pads and gloves float off the arm (user screenshot 2026-11-15).
     */
    private static final class Renderer extends GeoArmorRenderer<GearArmorItem> {
        private static final float SLIM_ARM = 0.75f, SLIM_SHIFT = 0.25f;
        private final boolean translucent;

        Renderer(GeoModel<GearArmorItem> model, boolean translucent) {
            super(model);
            this.translucent = translucent;
        }

        @Override
        public net.minecraft.client.renderer.RenderType getRenderType(GearArmorItem animatable, ResourceLocation texture,
                                                                      net.minecraft.client.renderer.MultiBufferSource buffers, float partialTick) {
            return translucent ? net.minecraft.client.renderer.RenderType.entityTranslucent(texture)
                    : super.getRenderType(animatable, texture, buffers, partialTick);
        }

        @Override
        protected void applyBaseTransformations(HumanoidModel<?> baseModel) {
            super.applyBaseTransformations(baseModel);
            boolean slim = isSlim(currentEntity);
            float sx = slim ? SLIM_ARM : 1f;
            // Scaling about the bone pivot (x -5 / +5) puts the arm's centre at 5.75; a slim arm's centre is 5.5 ->
            // also shift it 0.25 px toward the body (posX follows the vanilla part's x), else its inner side shows.
            var right = getRightArmBone(getGeoModel());
            var left = getLeftArmBone(getGeoModel());
            if (right != null) {
                right.updateScale(sx, 1f, 1f);
                if (slim) {
                    right.setPosX(right.getPosX() + SLIM_SHIFT);
                }
            }
            if (left != null) {
                left.updateScale(sx, 1f, 1f);
                if (slim) {
                    left.setPosX(left.getPosX() - SLIM_SHIFT);
                }
            }
        }

    }

    /** Slim (3-px arm) player or clone. */
    public static boolean isSlim(net.minecraft.world.entity.Entity e) {
        if (e instanceof AbstractClientPlayer p) {
            return p.getSkin().model() == PlayerSkin.Model.SLIM;
        }
        if (e instanceof org.academycraft.academycraft.entity.SkinnedHumanoid h) {
            return org.academycraft.academycraft.client.renderer.SkinnedHumanoidRenderer.skinOf(h).model() == PlayerSkin.Model.SLIM;
        }
        return false;
    }

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                renderer.addLayer(new ArmbandLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>>(renderer, event.getEntityModels()));
                renderer.addLayer(new org.academycraft.academycraft.client.renderer.ConstructArmLayer(renderer));
            }
        }
    }
}
