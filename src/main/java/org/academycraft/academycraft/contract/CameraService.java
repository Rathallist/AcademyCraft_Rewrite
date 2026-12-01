package org.academycraft.academycraft.contract;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.vanilla.teleporter.CameraLinkData;
import org.academycraft.academycraft.entity.robot.SecurityCameraEntity;
import org.academycraft.academycraft.network.ClientboundAsportCamerasPayload;
import org.academycraft.academycraft.network.ClientboundCameraListPayload;
import org.academycraft.academycraft.network.ServerboundCameraAppPayload;
import org.academycraft.academycraft.terminal.TerminalAttachments;

/**
 * Camera links and remote viewing (user 2026-12-01). A player links cameras -- their own Personal Cameras by right-
 * clicking them, other cameras with the Camera Hacking Tool (sold on the Dark Side GROUP market) -- and watches them
 * through the Data Terminal's Cameras app (installed with the first link). Anyone can watch; an Asport user can hold
 * Asport while watching to teleport where the camera sees (AsportSkill aims from {@link #viewedCamera}).
 * <p>A camera can be watched when it's alive, not Data-Wiped, in your dimension and within your view distance (the
 * game only has that area loaded on your client).
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class CameraService {

    public static final String APP_ID = "cameras";

    /** Camera each player is looking through (entity id). */
    private static final Map<UUID, Integer> VIEW = new ConcurrentHashMap<>();

    private CameraService() {
    }

    // ---- linking ----

    public static void link(ServerPlayer player, SecurityCameraEntity cam, boolean hacked) {
        CameraLinkData data = player.getData(ModAttachments.CAMERA_LINK_DATA);
        if (!data.link(new CameraLinkData.Link(cam.getUUID(), cam.level().dimension(), cam.blockPosition(), hacked))) {
            player.displayClientMessage(Component.translatable("camera.academycraft.full", CameraLinkData.MAX_LINKS).withStyle(ChatFormatting.RED), true);
            return;
        }
        player.displayClientMessage(Component.translatable(hacked ? "camera.academycraft.hacked" : "camera.academycraft.linked")
                .withStyle(ChatFormatting.AQUA), true);
        var terminal = player.getData(TerminalAttachments.TERMINAL_DATA);
        if (terminal.isInstalled() && !terminal.hasApp(APP_ID)) {
            player.setData(TerminalAttachments.TERMINAL_DATA, terminal.installedApp(APP_ID));
            player.syncData(TerminalAttachments.TERMINAL_DATA);
            player.displayClientMessage(Component.translatable("camera.academycraft.app_installed").withStyle(ChatFormatting.AQUA), false);
        }
    }

    // ---- viewing ----

    public static double reach(ServerPlayer player) {
        return Math.max(64, (player.server.getPlayerList().getViewDistance() - 1) * 16.0);
    }

    /** The camera entity of a link if it can be watched right now, else null. */
    private static Entity usable(ServerPlayer player, CameraLinkData.Link link) {
        if (link.dimension() != player.level().dimension()) {
            return null;
        }
        Entity e = player.serverLevel().getEntity(link.camera());
        if (e == null || !e.isAlive() || e.distanceTo(player) > reach(player)
                || e instanceof SecurityCameraEntity cam && cam.isWiped()) {
            return null;
        }
        return e;
    }

    private static List<Entity> usableCameras(ServerPlayer player) {
        List<Entity> out = new ArrayList<>();
        for (CameraLinkData.Link l : player.getData(ModAttachments.CAMERA_LINK_DATA).links()) {
            Entity e = usable(player, l);
            if (e != null) {
                out.add(e);
            }
        }
        return out;
    }

    /** The camera this player is looking through, or null (stale views are closed). */
    public static Entity viewedCamera(ServerPlayer player) {
        Integer id = VIEW.get(player.getUUID());
        if (id == null) {
            return null;
        }
        Entity e = player.serverLevel().getEntity(id);
        CameraLinkData data = player.getData(ModAttachments.CAMERA_LINK_DATA);
        if (e == null || !data.has(e.getUUID()) || data.links().stream().filter(l -> l.camera().equals(e.getUUID()))
                .map(l -> usable(player, l)).findFirst().orElse(null) == null) {
            leave(player);
            return null;
        }
        return e;
    }

    /** Closes the view (if any) on both sides. */
    public static void leave(ServerPlayer player) {
        if (VIEW.remove(player.getUUID()) != null) {
            PacketDistributor.sendToPlayer(player, new ClientboundAsportCamerasPayload(List.of()));
        }
    }

    /** The client switched camera with the wheel (ServerboundTpInputPayload.ASPORT_VIEW) or left (-1). */
    public static void viewCamera(ServerPlayer player, int entityId) {
        if (entityId < 0) {
            VIEW.remove(player.getUUID());
            return;
        }
        if (usableCameras(player).stream().anyMatch(e -> e.getId() == entityId)) {
            VIEW.put(player.getUUID(), entityId);
        }
    }

    // ---- the Cameras app ----

    public static void act(ServerPlayer player, ServerboundCameraAppPayload p) {
        List<CameraLinkData.Link> links = player.getData(ModAttachments.CAMERA_LINK_DATA).links();
        CameraLinkData.Link link = p.index() >= 0 && p.index() < links.size() ? links.get(p.index()) : null;
        switch (p.action()) {
            case ServerboundCameraAppPayload.VIEW -> {
                Entity cam = link == null ? null : usable(player, link);
                if (cam == null) {
                    player.displayClientMessage(Component.translatable("camera.academycraft.offline").withStyle(ChatFormatting.RED), true);
                    break;
                }
                VIEW.put(player.getUUID(), cam.getId());
                List<Integer> ids = new ArrayList<>();
                ids.add(cam.getId());
                usableCameras(player).stream().map(Entity::getId).filter(i -> i != cam.getId()).forEach(ids::add);
                PacketDistributor.sendToPlayer(player, new ClientboundAsportCamerasPayload(ids));
                return;
            }
            case ServerboundCameraAppPayload.UNLINK -> {
                if (link != null) {
                    player.getData(ModAttachments.CAMERA_LINK_DATA).unlink(link.camera());
                }
            }
            case ServerboundCameraAppPayload.RENAME -> player.getData(ModAttachments.CAMERA_LINK_DATA).rename(p.index(), p.name());
            case ServerboundCameraAppPayload.LEAVE -> {
                leave(player);
                return;
            }
            default -> {
            }
        }
        sendList(player);
    }

    private static void sendList(ServerPlayer player) {
        List<ClientboundCameraListPayload.Entry> out = new ArrayList<>();
        for (CameraLinkData.Link l : player.getData(ModAttachments.CAMERA_LINK_DATA).links()) {
            Entity e = usable(player, l);
            var pos = e != null ? e.blockPosition() : l.pos();
            out.add(new ClientboundCameraListPayload.Entry(l.name(), pos.getX(), pos.getY(), pos.getZ(), l.dimension().location().toString(),
                    e != null, l.hacked()));
        }
        PacketDistributor.sendToPlayer(player, new ClientboundCameraListPayload(out));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        VIEW.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            leave(p);
        }
    }
}
