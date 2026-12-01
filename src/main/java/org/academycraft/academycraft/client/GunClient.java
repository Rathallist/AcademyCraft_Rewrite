package org.academycraft.academycraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.network.ClientboundGunFiredPayload;
import org.academycraft.academycraft.network.ServerboundGunTriggerPayload;
import org.academycraft.academycraft.weapon.GunItem;
import org.academycraft.academycraft.weapon.WeaponItems;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/**
 * Gun controls + rendering, client side (user 2026-11-15: RIGHT-click aims, LEFT-click shoots; GeckoLib 3D models;
 * adapted from the Fate addon's KiritsuguClient):
 * <ul>
 *   <li>The attack key with a gun in the main hand never swings / mines / hits: it is the trigger -- its down / up
 *   state goes to the server (weapon.GunTriggers), which fires (held = full-auto for automatic guns).</li>
 *   <li>Aiming (use held): zoom, both arms up, walk at half speed (instead of the 20% of a drawn bow).</li>
 *   <li>Recoil only when the server confirms a shot (ClientboundGunFiredPayload).</li>
 * </ul>
 */
@EventBusSubscriber(modid = Academycraft.MODID, value = Dist.CLIENT)
public final class GunClient {

    private static boolean triggerDown;

    private GunClient() {
    }

    private static boolean holdingGun(Player p) {
        return p != null && p.getMainHandItem().getItem() instanceof GunItem;
    }

    private static boolean aiming(Player p) {
        return p != null && p.isUsingItem() && p.getUseItem().getItem() instanceof GunItem;
    }

    /** With a gun in hand, left-click is the trigger, never a blow or a dig. */
    @SubscribeEvent
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (event.isAttack() && holdingGun(Minecraft.getInstance().player)) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        boolean down = mc.player != null && mc.screen == null && holdingGun(mc.player) && mc.options.keyAttack.isDown();
        if (down != triggerDown) {
            triggerDown = down;
            if (mc.getConnection() != null) {
                PacketDistributor.sendToServer(new ServerboundGunTriggerPayload(down));
            }
        }
    }

    /** Aiming walks at half speed (vanilla cuts item-use movement to 20% right after this event). */
    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        Player p = event.getEntity();
        if (aiming(p) && !p.isPassenger()) {
            event.getInput().leftImpulse *= 2.5f;
            event.getInput().forwardImpulse *= 2.5f;
        }
    }

    // ---- aiming visuals (user 2026-11-15: light guns move like the petal addon's Japanese rifle; scoped guns like
    // its White Death rifle, with less zoom) ----

    /** Light guns: a very low zoom. Scoped guns (assault rifle): a real scope, milder than White Death's 0.35. */
    private static final float LIGHT_FOV = 0.85f, SCOPE_FOV = 0.5f;
    /** Japanese-rifle raise-to-aim: eased progress per tick and the first-person offset at full aim. */
    private static final float AIM_STEP = 0.15f, AIM_X = -0.20f, AIM_Y = 0.35f, AIM_Z = 0.20f, AIM_PITCH = -15f;
    private static final ResourceLocation SCOPE = id("textures/gui/gun/scope.png");
    private static float aimProgress;
    private static float lastFov = 1f;

    private static boolean scoped(GunItem gun) {
        return gun.type() == org.academycraft.academycraft.weapon.GunType.ASSAULT_RIFLE;
    }

    /** Scoped right now: aiming a scoped gun. */
    private static boolean scopedNow(Player p) {
        return aiming(p) && p.getUseItem().getItem() instanceof GunItem g && scoped(g);
    }

    @SubscribeEvent
    public static void onFov(ComputeFovModifierEvent event) {
        Player p = event.getPlayer();
        if (aiming(p) && p.getUseItem().getItem() instanceof GunItem gun) {
            lastFov = scoped(gun) ? SCOPE_FOV : LIGHT_FOV;
            event.setNewFovModifier(lastFov);
        }
    }

    /** Mouse sensitivity scales with the zoom (else turning feels wildly over-sensitive when zoomed). */
    @SubscribeEvent
    public static void onTurn(net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent event) {
        if (aiming(Minecraft.getInstance().player)) {
            event.setMouseSensitivity(event.getMouseSensitivity() * lastFov);
        }
    }

    @SubscribeEvent
    public static void onAimTick(ClientTickEvent.Post event) {
        Player p = Minecraft.getInstance().player;
        float target = aiming(p) ? 1f : 0f;
        aimProgress = net.minecraft.util.Mth.clamp(aimProgress + Math.signum(target - aimProgress) * AIM_STEP, 0f, 1f);
    }

    /** Scoped: no hands/gun in view (you look through the scope). Light guns: raised toward the eye line. */
    @SubscribeEvent
    public static void onRenderHand(net.neoforged.neoforge.client.event.RenderHandEvent event) {
        Player p = Minecraft.getInstance().player;
        if (scopedNow(p)) {
            event.setCanceled(true);
            return;
        }
        if (aimProgress <= 0f || !(event.getItemStack().getItem() instanceof GunItem)) {
            return;
        }
        var pose = event.getPoseStack();
        pose.translate(AIM_X * aimProgress, AIM_Y * aimProgress, AIM_Z * aimProgress);
        pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(AIM_PITCH * aimProgress));
    }

    /** While scoped the wheel never cycles the hotbar. */
    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        if (scopedNow(Minecraft.getInstance().player)) {
            event.setCanceled(true);
        }
    }

    /** Scope view (White Death technique, like vanilla's spyglass): the vignette in a centred square, black bars around. */
    @SubscribeEvent
    public static void onRenderGui(net.neoforged.neoforge.client.event.RenderGuiEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || !scopedNow(mc.player) || !mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        var g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight(), size = Math.min(w, h);
        int x = (w - size) / 2, y = (h - size) / 2;
        g.blit(SCOPE, x, y, size, size, 0f, 0f, 64, 64, 64, 64);
        int black = 0xFF000000;
        g.fill(0, 0, w, y, black);
        g.fill(0, y + size, w, h, black);
        g.fill(0, y, x, y + size, black);
        g.fill(x + size, y, w, y + size, black);
    }

    public static void onFired(ClientboundGunFiredPayload payload) {
        Player p = Minecraft.getInstance().player;
        if (p == null) {
            return;
        }
        float k = scopedNow(p) ? 0.4f : aiming(p) ? 0.6f : 1f;
        p.setXRot(p.getXRot() - payload.recoil() * k);
        p.setYRot(p.getYRot() + (p.getRandom().nextFloat() - 0.5f) * payload.recoil() * 0.4f * k);
    }

    // ---- rendering ----

    /** GeckoLib renderers (geo/item/<gun>.geo.json, textures/item/<gun>_model.png) + the aiming arm pose. */
    public static void registerExtensions(RegisterClientExtensionsEvent event) {
        register(event, WeaponItems.PISTOL.get(), "pistol");
        register(event, WeaponItems.ASSAULT_RIFLE.get(), "assault_rifle");
        register(event, WeaponItems.SHOTGUN.get(), "shotgun");
        register(event, WeaponItems.STUN_GUN.get(), "stun_gun");
    }

    private static void register(RegisterClientExtensionsEvent event, GunItem item, String name) {
        event.registerItem(new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
                return entity.isUsingItem() && entity.getUseItem() == stack ? HumanoidModel.ArmPose.CROSSBOW_HOLD : HumanoidModel.ArmPose.ITEM;
            }

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new GeoItemRenderer<GunItem>(model(name));
                }
                return renderer;
            }
        }, item);
    }

    private static GeoModel<GunItem> model(String name) {
        return new GeoModel<>() {
            @Override
            public ResourceLocation getModelResource(GunItem animatable) {
                return id("geo/item/" + name + ".geo.json");
            }

            @Override
            public ResourceLocation getTextureResource(GunItem animatable) {
                return id("textures/item/" + name + "_model.png");
            }

            @Override
            public ResourceLocation getAnimationResource(GunItem animatable) {
                return id("animations/item/" + name + ".animation.json");
            }
        };
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, path);
    }
}
