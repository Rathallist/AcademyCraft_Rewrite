package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.WallGravityFrame;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.ability.data.WallGravityData;
import org.academycraft.academycraft.ability.vanilla.electromaster.MagnetismBlocks;
import org.academycraft.academycraft.network.ServerboundWallFacePayload;

/**
 * Server half of Magnetic Movement (2026-11-15 rework, StarMiner model). The CLIENT decides which surface the local
 * player walks on ({@code client.WallGravityController}: contact + time-to-live + hold timer) and sends it with its new
 * feet anchor ({@link ServerboundWallFacePayload}); the server VALIDATES it (toggle on, metal really there), applies it
 * (synced {@link WallGravityData#getAttachedFace} -> everyone's rotated hitbox via {@link WallGravityFrame}, zero
 * gravity modifier), drains CP / overload while attached, and forces a detach (synced) when the claimed surface has no
 * metal near for {@link #INVALID_GRACE} ticks or the player overloads.
 */
public final class WallGravityTracker {

    private static final float PER_TICK_OVERLOAD = 1.5f;
    private static final float PER_TICK_CP = 12f;
    /** Metal must be within this many blocks of the body along the claimed face (lenient: latency, edges). */
    private static final int VALIDATE_REACH = 2;
    /** Ticks the claimed surface may have no metal near before the server forces a detach. */
    private static final int INVALID_GRACE = 40;
    /** The client's re-anchored position is accepted when within this distance of the server's. */
    private static final double MAX_ANCHOR_SHIFT = 2.0;

    private static final ResourceLocation GRAVITY_MODIFIER_ID =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "wall_gravity_movement");
    private static final AttributeModifier ZERO_GRAVITY = new AttributeModifier(
            GRAVITY_MODIFIER_ID, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    private static final Map<UUID, Integer> INVALID_TICKS = new HashMap<>();
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();

    private WallGravityTracker() {
    }

    public static void tick(ServerPlayer player) {
        WallGravityData data = player.getData(ModAttachments.WALL_GRAVITY_DATA);
        if (!data.isEnabled()) {
            if (data.getAttachedFace() != null) {
                detach(player, data);
            }
            reconcileGravity(player, data);
            syncIfDirty(player, data);
            return;
        }
        Direction face = data.getAttachedFace();
        if (face != null) {
            AbilityData aData = player.getData(ModAttachments.ABILITY_DATA);
            CpData cpData = player.getData(ModAttachments.CP_DATA);
            if (!aData.hasCategory() || !cpData.consumeMagnetism(player, PER_TICK_OVERLOAD, PER_TICK_CP) || cpData.isOverloaded()) {
                LOG.info("[MagneticMovement] server: {} auto-off (category={}, overloaded={}, cp={})", player.getName().getString(),
                        aData.hasCategory(), cpData.isOverloaded(), cpData.getCp());
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("gui.academycraft.magnetic_movement_drained")
                        .withStyle(net.minecraft.ChatFormatting.RED), true);
                data.setEnabled(false); // overloaded / out of CP: the skill switches itself off (the client follows the sync)
                detach(player, data);
            } else if (!metalNear(player, face)) {
                int n = INVALID_TICKS.merge(player.getUUID(), 1, Integer::sum);
                if (n > INVALID_GRACE) {
                    LOG.info("[MagneticMovement] server: {} forced detach from {} (no metal near for {} ticks) at {}",
                            player.getName().getString(), face, INVALID_GRACE, player.blockPosition().toShortString());
                    detach(player, data); // nothing magnetic there any more: back to normal gravity
                }
            } else {
                INVALID_TICKS.remove(player.getUUID());
            }
        }
        reconcileGravity(player, data);
        syncIfDirty(player, data);
    }

    /** The client changed its face (validated here). Rejections just re-sync the server's state to the client. */
    public static void onClientFace(ServerPlayer player, ServerboundWallFacePayload p) {
        WallGravityData data = player.getData(ModAttachments.WALL_GRAVITY_DATA);
        Direction face = p.face() >= 0 && p.face() < Direction.values().length ? Direction.values()[p.face()] : null;
        Vec3 anchor = new Vec3(p.x(), p.y(), p.z());
        boolean anchorOk = anchor.distanceToSqr(player.position()) <= MAX_ANCHOR_SHIFT * MAX_ANCHOR_SHIFT;
        if (face != null && (!data.isEnabled() || player.isPassenger())) {
            LOG.info("[MagneticMovement] server: refused {} for {} (enabled={}, passenger={})", face, player.getName().getString(),
                    data.isEnabled(), player.isPassenger());
            player.syncData(ModAttachments.WALL_GRAVITY_DATA); // refused: tell the client how things really are
            return;
        }
        if (face != null) {
            if (anchorOk) {
                player.setPos(anchor.x, anchor.y, anchor.z); // box first at the client's anchor...
            }
            data.setAttachedFace(face); // ...then the rotated box (WallGravityFrame) applies to it
            player.setPos(player.position()); // rebuild the hitbox for the new face
            if (!metalNear(player, face)) {
                LOG.info("[MagneticMovement] server: refused {} for {} (no metal within {} of box {}, anchorOk={})", face,
                        player.getName().getString(), VALIDATE_REACH, player.getBoundingBox(), anchorOk);
                detach(player, data);
                player.syncData(ModAttachments.WALL_GRAVITY_DATA);
                return;
            }
            INVALID_TICKS.remove(player.getUUID());
        } else {
            data.setAttachedFace(null);
            if (anchorOk) {
                player.setPos(anchor.x, anchor.y, anchor.z);
            } else {
                player.setPos(player.position()); // rebuild the (now upright) hitbox
            }
        }
        player.fallDistance = 0;
        reconcileGravity(player, data);
        syncIfDirty(player, data);
    }

    /** Is there magnetic metal within {@link #VALIDATE_REACH} blocks of the body along {@code face}? */
    private static boolean metalNear(ServerPlayer player, Direction face) {
        AABB box = player.getBoundingBox();
        AABB probe = box.expandTowards(Vec3.atLowerCornerOf(face.getNormal()).scale(VALIDATE_REACH));
        Level level = player.level();
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(probe.minX, probe.minY, probe.minZ),
                BlockPos.containing(probe.maxX - 1.0E-4, probe.maxY - 1.0E-4, probe.maxZ - 1.0E-4))) {
            if (MagnetismBlocks.isMetal(level.getBlockState(pos).getBlock())) {
                return true;
            }
        }
        return false;
    }

    private static void detach(ServerPlayer player, WallGravityData data) {
        Direction was = data.getAttachedFace();
        data.setAttachedFace(null);
        INVALID_TICKS.remove(player.getUUID());
        // Server-forced detach: stand the body back up around its bottom cube, like the client does.
        WallGravityFrame.reanchor(player, WallGravityFrame.boxFace(was), null);
        player.setPos(player.position());
        reconcileGravity(player, data);
    }

    /**
     * Self-healing: the zero-gravity modifier must exist EXACTLY while a face is attached. Anything that strips one
     * without the other (relog, possession swap, respawn, another mod touching the attribute) used to leave the two
     * out of step for good.
     */
    private static void reconcileGravity(ServerPlayer player, WallGravityData data) {
        AttributeInstance gravity = player.getAttribute(Attributes.GRAVITY);
        if (gravity == null) {
            return;
        }
        boolean attached = data.getAttachedFace() != null;
        if (attached && !gravity.hasModifier(GRAVITY_MODIFIER_ID)) {
            gravity.addTransientModifier(ZERO_GRAVITY);
        } else if (!attached && gravity.hasModifier(GRAVITY_MODIFIER_ID)) {
            gravity.removeModifier(GRAVITY_MODIFIER_ID);
        }
    }

    private static void syncIfDirty(ServerPlayer player, WallGravityData data) {
        if (data.consumeDirty()) {
            player.syncData(ModAttachments.WALL_GRAVITY_DATA);
        }
    }

    /** Logout / possession swap: drop the attachment AND the modifier together (never one without the other). */
    public static void onLogout(ServerPlayer player) {
        WallGravityData data = player.getData(ModAttachments.WALL_GRAVITY_DATA);
        detach(player, data);
        data.clearPendingFace();
        syncIfDirty(player, data);
    }

    @Nullable
    static Direction attachedFace(ServerPlayer player) {
        return player.getData(ModAttachments.WALL_GRAVITY_DATA).getAttachedFace();
    }
}
