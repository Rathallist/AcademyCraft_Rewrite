package org.academycraft.academycraft.ability.vanilla.teleporter.skill;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.teleporter.Teleporter;
import org.academycraft.academycraft.contract.CameraService;
import org.academycraft.academycraft.network.ClientboundTpStatePayload;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * Asport (L5, "Self" path, after Flashing; user design 2026-12-01): perfect teleportation, no range limit -- anywhere
 * you can SEE. Three ways to see:
 * <ul>
 *   <li>HOLD: the original's ghost mark sits on your crosshair (computed client side every frame); the MOUSE WHEEL sets
 *   the reach fast (8 blocks a notch, up to your view distance); release to appear there -- on the first surface along
 *   your aim, or in the AIR at that reach (no fall damage for 5 s after an Asport).</li>
 *   <li>While watching a linked camera through the Data Terminal's Cameras app (contract.CameraService; your own
 *   Personal Cameras or ones taken over with the Camera Hacking Tool): HOLD aims from the camera, release teleports
 *   you where it sees.</li>
 *   <li>Holding a FILLED MAP + press: the map opens full screen (client.screen.AsportMapScreen); click a point to
 *   appear on the ground there (same dimension as the map).</li>
 * </ul>
 * Costs for the L5 pool (4200 CP / 700 OL): CP 150 + 4 -> 2 per block, overload 120 -> 80, cooldown 3 -> 1 s. Exp
 * +0.002 + 0.00005 per block.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public class AsportSkill extends Skill {


    public AsportSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    private static float cpCost(float exp, double distance) {
        return 150f + Mth.lerp(exp, 4f, 2f) * (float) distance;
    }

    /** How far "anywhere you can see" reaches: what the player's client has loaded. */
    private static double reach(ServerPlayer player) {
        return Math.max(64, (player.server.getPlayerList().getViewDistance() - 1) * 16.0);
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        if (!Teleporter.ready(player, getId())) {
            return false;
        }
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack s = player.getItemInHand(hand);
            if (s.is(Items.FILLED_MAP)) {
                PacketDistributor.sendToPlayer(player, new ClientboundTpStatePayload(ClientboundTpStatePayload.ASPORT_MAP, hand.ordinal()));
                return false;
            }
        }
        TARGET.remove(player.getUUID());
        PacketDistributor.sendToPlayer(player, new ClientboundTpStatePayload(ClientboundTpStatePayload.ASPORT_AIM, 1));
        return true;
    }

    // ---- aiming (crosshair or camera) ----
    // The mark is computed CLIENT side every frame (client.AsportClient, user feedback: it lagged behind the cursor,
    // worst when looking up / down) with the same landing() rule; the client streams the chosen spot
    // (ServerboundTpInputPayload.ASPORT_TARGET) and the server only validates it on release.

    /** Last spot the client aimed at, per player. */
    private static final Map<UUID, Vec3> TARGET = new ConcurrentHashMap<>();
    /** No fall damage until this game time (Asport into the sky must not be a death trap). */
    private static final Map<UUID, Long> SAFE_FALL = new ConcurrentHashMap<>();

    /** Where you look from: the camera you're viewing through, else your eyes. */
    private static Vec3 origin(ServerPlayer player) {
        Entity cam = CameraService.viewedCamera(player);
        return cam != null ? cam.getEyePosition() : player.getEyePosition();
    }

    /**
     * Shared landing rule (client preview + server check): along {@code dir} from {@code from} up to {@code distance}
     * (the mouse wheel's reach): the first surface hit -> standing on / under / in front of it; nothing hit -> in the
     * air at that distance (body centred on the aimed point). Pulled back towards the viewpoint until the body fits;
     * null if it never does.
     */
    public static Vec3 landing(net.minecraft.world.entity.player.Player player, Vec3 from, Vec3 dir, double distance, Entity viewer) {
        Vec3 end = from.add(dir.scale(distance));
        BlockHitResult hit = player.level().clip(new ClipContext(from, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer));
        Vec3 feet;
        if (hit.getType() == HitResult.Type.MISS) {
            feet = end.subtract(0, player.getBbHeight() / 2, 0);
        } else {
            Vec3 p = hit.getLocation();
            Direction side = hit.getDirection();
            feet = switch (side) {
                case UP -> p;
                case DOWN -> p.subtract(0, player.getBbHeight() + 0.05, 0);
                default -> new Vec3(p.x + side.getStepX() * 0.35, hit.getBlockPos().getY(), p.z + side.getStepZ() * 0.35);
            };
        }
        Vec3 back = dir.scale(-0.3);
        for (int i = 0; i < 40; i++) {
            if (player.level().noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(feet).deflate(0.01))) {
                return feet;
            }
            Vec3 up = feet.add(0, 1, 0);
            if (player.level().noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(up).deflate(0.01))) {
                return up;
            }
            feet = feet.add(back);
        }
        return null;
    }

    /** The client's current aim (ServerboundTpInputPayload.ASPORT_TARGET; empty text = nothing valid). */
    public static void aimTarget(ServerPlayer player, String text) {
        String[] parts = text.split(";");
        if (parts.length != 3) {
            TARGET.remove(player.getUUID());
            return;
        }
        try {
            TARGET.put(player.getUUID(), new Vec3(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]), Double.parseDouble(parts[2])));
        } catch (NumberFormatException e) {
            TARGET.remove(player.getUUID());
        }
    }

    /** Server check of a client-chosen spot: within reach of the viewpoint, in its line of sight, room for the body. */
    private static boolean valid(ServerPlayer player, Vec3 feet) {
        Vec3 from = origin(player);
        Vec3 centre = feet.add(0, player.getBbHeight() / 2, 0);
        double d = from.distanceTo(centre);
        if (d > reach(player) + 8 || !Teleporter.fits(player, feet)) {
            return false;
        }
        Entity cam = CameraService.viewedCamera(player);
        BlockHitResult hit = player.level().clip(new ClipContext(from, centre, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                cam != null ? cam : player));
        return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceTo(from) >= d - 2.5;
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        return true;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        PacketDistributor.sendToPlayer(player, new ClientboundTpStatePayload(ClientboundTpStatePayload.ASPORT_AIM, 0));
        Vec3 dest = TARGET.remove(player.getUUID());
        if (dest != null && valid(player, dest) && jump(player, dest)) {
            CameraService.leave(player); // arrived: leave the camera view (if any)
        }
    }

    @SubscribeEvent
    public static void onFall(net.neoforged.neoforge.event.entity.living.LivingFallEvent event) {
        Long until = SAFE_FALL.get(event.getEntity().getUUID());
        if (until != null) {
            if (event.getEntity().level().getGameTime() <= until) {
                event.setCanceled(true);
            } else {
                SAFE_FALL.remove(event.getEntity().getUUID());
            }
        }
    }

    /** Pays and teleports; false if it couldn't. */
    private static boolean jump(ServerPlayer player, Vec3 dest) {
        float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(Teleporter.ASPORT);
        double distance = player.position().distanceTo(dest);
        if (distance < 2 || !Teleporter.ready(player, Teleporter.ASPORT)
                || !Teleporter.consume(player, Mth.lerp(exp, 120f, 80f), cpCost(exp, distance))) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        Teleporter.puff(level, player.position(), player.getBbHeight());
        Teleporter.sound(level, player.position(), ModSounds.TP_TP.get(), 0.5f, 1f);
        Teleporter.move(player, dest);
        Teleporter.puff(level, dest, player.getBbHeight());
        Teleporter.sound(level, dest, ModSounds.TP_TP.get(), 0.5f, 1f);
        Teleporter.addExp(player, Teleporter.ASPORT, 0.002f + 0.00005f * (float) Math.min(distance, 1000));
        Teleporter.cooldown(player, Teleporter.ASPORT, Math.round(Mth.lerp(exp, 60f, 20f)));
        SAFE_FALL.put(player.getUUID(), level.getGameTime() + 100);
        return true;
    }

    // ---- map ----

    /** A click on the full-screen map ({@code pixel} = u * 128 + v). */
    public static void mapClick(ServerPlayer player, int hand, int pixel) {
        if (!Teleporter.learned(player, Teleporter.ASPORT) || hand < 0 || hand > 1 || pixel < 0 || pixel >= 128 * 128) {
            return;
        }
        ItemStack stack = player.getItemInHand(InteractionHand.values()[hand]);
        MapItemSavedData map = stack.is(Items.FILLED_MAP) ? MapItem.getSavedData(stack, player.level()) : null;
        if (map == null || stack.get(DataComponents.MAP_ID) == null) {
            return;
        }
        if (map.dimension != player.level().dimension()) {
            player.displayClientMessage(Component.translatable("ability.academycraft.asport.map_other_dim").withStyle(ChatFormatting.RED), true);
            return;
        }
        int scale = 1 << map.scale;
        int u = pixel / 128, v = pixel % 128;
        int x = map.centerX + (u - 64) * scale, z = map.centerZ + (v - 64) * scale;
        ServerLevel level = player.serverLevel();
        level.getChunk(x >> 4, z >> 4);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        Vec3 dest = new Vec3(x + 0.5, y, z + 0.5);
        if (!Teleporter.fits(player, dest)) {
            player.displayClientMessage(Component.translatable("ability.academycraft.asport.no_room").withStyle(ChatFormatting.RED), true);
            return;
        }
        if (!jump(player, dest)) {
            player.displayClientMessage(Component.translatable("ability.academycraft.loctp.no_cp").withStyle(ChatFormatting.RED), true);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        TARGET.remove(event.getEntity().getUUID());
        SAFE_FALL.remove(event.getEntity().getUUID());
    }

}
