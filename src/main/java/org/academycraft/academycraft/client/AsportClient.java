package org.academycraft.academycraft.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.network.ServerboundTpInputPayload;

/**
 * Camera remote view (client; opened from the Data Terminal's Cameras app, Esc leaves) + Asport aiming: while viewing, the game camera sits at the linked camera's lens
 * (mixin.client.CameraMixin asks {@link #viewPos}) but turns with YOUR mouse, so you aim from there; your own body is
 * drawn (detached view) and the viewed camera's model is hidden. The mouse wheel switches camera, walking is blocked.
 * The server decides when the view starts / ends (ClientboundAsportCamerasPayload).
 */
@EventBusSubscriber(modid = Academycraft.MODID, value = Dist.CLIENT)
public final class AsportClient {

    private static final List<Integer> cameras = new ArrayList<>();
    private static int index;

    // ---- aiming (Asport held) ----
    private static boolean aiming;
    /** Reach set with the mouse wheel (kept between uses). */
    private static double reach = 32;
    private static final double WHEEL_STEP = 8, MIN_REACH = 4;
    private static Vec3 aimed;

    /** Hotbar slot held when aiming started: kept while aiming (backup for the wheel, like Penetrate's). */
    private static int lockedSlot = -1;

    public static void setAiming(boolean on) {
        aiming = on;
        aimed = null;
        Minecraft mc0 = Minecraft.getInstance();
        lockedSlot = on && mc0.player != null ? mc0.player.getInventory().selected : -1;
        if (!on) {
            TpMarkClient.receive(new org.academycraft.academycraft.network.ClientboundTpMarkerPayload(-1, 0, 0, 0,
                    org.academycraft.academycraft.network.ClientboundTpMarkerPayload.MARK
                            | org.academycraft.academycraft.network.ClientboundTpMarkerPayload.CLEAR));
        }
    }

    private static double maxReach(Minecraft mc) {
        return Math.max(64, (mc.options.getEffectiveRenderDistance() - 1) * 16.0);
    }

    /** Same rule as the server (AsportSkill.landing), from the camera lens when viewing, else your eyes. */
    private static Vec3 compute(Minecraft mc, float pt) {
        Entity cam = camera(mc);
        Vec3 from = cam != null ? cam.getEyePosition(pt) : mc.player.getEyePosition(pt);
        Vec3 dir = mc.player.getViewVector(pt);
        reach = Math.min(reach, maxReach(mc));
        return org.academycraft.academycraft.ability.vanilla.teleporter.skill.AsportSkill.landing(mc.player, from, dir, reach,
                cam != null ? cam : mc.player);
    }

    /** Every frame (before the mark is drawn): the mark sits exactly on the crosshair. */
    @SubscribeEvent
    public static void onRenderStage(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (!aiming || mc.player == null || event.getStage() != net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_SKY) {
            return;
        }
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 dest = compute(mc, pt);
        Vec3 at = dest;
        if (at == null) {
            Entity cam = camera(mc);
            Vec3 from = cam != null ? cam.getEyePosition(pt) : mc.player.getEyePosition(pt);
            at = from.add(mc.player.getViewVector(pt).scale(reach)).subtract(0, mc.player.getBbHeight() / 2, 0);
        }
        TpMarkClient.receive(new org.academycraft.academycraft.network.ClientboundTpMarkerPayload(-1, at.x, at.y, at.z,
                org.academycraft.academycraft.network.ClientboundTpMarkerPayload.MARK
                        | (dest != null ? org.academycraft.academycraft.network.ClientboundTpMarkerPayload.AVAILABLE : 0)));
    }

    private AsportClient() {
    }

    public static void setCameras(List<Integer> ids) {
        cameras.clear();
        cameras.addAll(ids);
        index = 0;
        Minecraft mc = Minecraft.getInstance();
        if (!ids.isEmpty() && mc.screen != null) {
            mc.setScreen(null); // the Cameras app (terminal) closes: you're looking through the camera now
        }
    }

    /** Esc while watching a camera leaves the view instead of opening the pause menu. */
    @SubscribeEvent
    public static void onScreenOpen(net.neoforged.neoforge.client.event.ScreenEvent.Opening event) {
        if (viewing() && event.getNewScreen() instanceof net.minecraft.client.gui.screens.PauseScreen) {
            event.setCanceled(true);
            cameras.clear();
            PacketDistributor.sendToServer(new org.academycraft.academycraft.network.ServerboundCameraAppPayload(
                    org.academycraft.academycraft.network.ServerboundCameraAppPayload.LEAVE, 0));
        }
    }

    public static boolean viewing() {
        return !cameras.isEmpty();
    }

    private static Entity camera(Minecraft mc) {
        if (cameras.isEmpty() || mc.level == null) {
            return null;
        }
        return mc.level.getEntity(cameras.get(Math.floorMod(index, cameras.size())));
    }

    /** Where the game camera should sit (the viewed camera's lens), or null when not viewing. */
    public static Vec3 viewPos(float partialTick) {
        Entity cam = camera(Minecraft.getInstance());
        return cam == null ? null : cam.getEyePosition(partialTick);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || event.getScrollDeltaY() == 0) {
            return;
        }
        if (aiming) { // the wheel sets Asport's reach (fast)
            reach = Math.max(MIN_REACH, Math.min(maxReach(mc), reach + (event.getScrollDeltaY() > 0 ? WHEEL_STEP : -WHEEL_STEP)));
            mc.player.displayClientMessage(Component.translatable("ability.academycraft.asport.reach", Math.round(reach)), true);
            event.setCanceled(true);
            return;
        }
        if (!viewing()) {
            return;
        }
        index = Math.floorMod(index + (event.getScrollDeltaY() > 0 ? -1 : 1), cameras.size());
        Entity cam = camera(mc);
        PacketDistributor.sendToServer(new ServerboundTpInputPayload(ServerboundTpInputPayload.ASPORT_VIEW, cam == null ? -1 : cam.getId(), ""));
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (aiming && mc.player != null && lockedSlot >= 0 && mc.player.getInventory().selected != lockedSlot) {
            int diff = Math.floorMod(mc.player.getInventory().selected - lockedSlot, 9); // moved right = wheel down
            reach = Math.max(MIN_REACH, Math.min(maxReach(mc), reach + (diff <= 4 ? -WHEEL_STEP : WHEEL_STEP)));
            mc.player.getInventory().selected = lockedSlot;
            mc.player.displayClientMessage(Component.translatable("ability.academycraft.asport.reach", Math.round(reach)), true);
        }
        if (aiming && mc.player != null) { // stream the aimed spot; the server validates it on release
            Vec3 dest = compute(mc, 1f);
            if (dest == null ? aimed != null : !dest.equals(aimed)) {
                aimed = dest;
                PacketDistributor.sendToServer(new ServerboundTpInputPayload(ServerboundTpInputPayload.ASPORT_TARGET, 0,
                        dest == null ? "" : dest.x + ";" + dest.y + ";" + dest.z));
            }
        }
        if (viewing() && (mc.player == null || camera(mc) == null)) {
            cameras.clear();
            PacketDistributor.sendToServer(new ServerboundTpInputPayload(ServerboundTpInputPayload.ASPORT_VIEW, -1, ""));
        }
    }

    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (!viewing()) {
            return;
        }
        var in = event.getInput();
        in.forwardImpulse = 0;
        in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = false;
        in.jumping = false;
    }

    /** Don't draw the camera we're looking through (its model would fill the view). */
    @SubscribeEvent
    public static void onRenderLiving(RenderLivingEvent.Pre<?, ?> event) {
        Entity cam = camera(Minecraft.getInstance());
        if (cam != null && event.getEntity() == cam) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!viewing() || mc.options.hideGui) {
            return;
        }
        var g = event.getGuiGraphics();
        Component line = Component.translatable("ability.academycraft.asport.camera_hud", Math.floorMod(index, cameras.size()) + 1, cameras.size())
                .withStyle(ChatFormatting.GRAY);
        g.drawString(mc.font, line, (g.guiWidth() - mc.font.width(line)) / 2, 8, 0xFFFFFFFF, true);
    }
}
