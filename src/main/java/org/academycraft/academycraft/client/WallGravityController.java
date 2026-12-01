package org.academycraft.academycraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.WallGravityFrame;
import org.academycraft.academycraft.ability.data.WallGravityData;
import org.academycraft.academycraft.ability.vanilla.electromaster.MagnetismBlocks;
import org.academycraft.academycraft.network.ServerboundWallFacePayload;
import org.joml.Quaternionf;

/**
 * Client half of Magnetic Movement -- 2026-11-15 rework after the StarMiner comparison (see memory
 * academycraft_magnetic_movement; the pre-rework version is in reference/backup_magnetic_movement_2026-11-15).
 * <p>
 * <b>The client decides the local player's surface</b> (StarMiner model, the server only validates:
 * {@code WallGravityTracker.onClientFace}), every tick in {@link #onClientTick}:
 * <ul>
 *   <li>CONTACT: the (rotated) body touching magnetic metal on a side ({@link #touchingMetal}). Touching the current
 *   surface refreshes a {@link #CONTACT_TTL}-tick time-to-live (StarMiner's {@code setTemporaryGravityDirection(dir,
 *   15)}); losing contact -- walking off an edge, jumping away -- keeps the current surface until it runs out, then
 *   normal gravity returns. So walking up past the top of a wall carries you over the edge onto the top.</li>
 *   <li>A different surface is taken when touched while moving toward it; plain (non-metal) GROUND under you while
 *   moving down onto it returns to normal gravity. After any change, {@link #HOLD_TICKS} ticks of hold (StarMiner's
 *   {@code keepGravityDirTick}) so it can't flicker back.</li>
 *   <li>Each change RE-ANCHORS the body around its bottom cube ({@link WallGravityFrame#reanchor}) -- the hitbox and eye
 *   are rotated by mixins -- and sends the face + new anchor to the server.</li>
 * </ul>
 * Movement while attached ({@link #onMovementInput}): vanilla's yaw walking INSIDE the surface's frame + a constant
 * push into the surface (gravity's job; collision stops it), applied with {@code Player.move}. Jump = push off the
 * surface (contact is lost; after the time-to-live, normal gravity). Camera ({@link #onComputeCameraAngles}): the
 * whole view is rotated into the surface's frame (StarMiner's gravity-fixed look) with an eased turn; the eye is
 * moved by the camera mixin and the aiming look by the entity mixin. Third person / other players: the model is rotated about its feet
 * anchor, which now sits ON the surface.
 */
@EventBusSubscriber(modid = Academycraft.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class WallGravityController {

    /** Walking speed on a surface: ~vanilla walk (0.2158 b/t) at the default 0.1 movement speed attribute. */
    private static final float MOVE_SCALE = 2.2f;
    /** Push into the surface every tick (stands in for gravity; collision stops it at the surface). */
    private static final float STICK = 0.08f;
    private static final float JUMP_OFF_SPEED = 0.42f;
    /** Ticks the current surface survives without contact (StarMiner: 15). */
    private static final int CONTACT_TTL = 15;
    /** Ticks after a change before another change is allowed (StarMiner keepGravityDirTick: 15). */
    private static final int HOLD_TICKS = 15;
    /** Ticks a jump ignores contact with the surface it jumped off. */
    private static final int JUMP_GRACE_TICKS = 6;
    /** Contact probe thickness beyond the body. */
    private static final double PROBE = 0.06;
    /** Movement toward a surface (blocks/tick) counted as "moving toward it". */
    private static final double APPROACH = 0.005;
    /** If the server keeps saying "no surface" this long while the client has one, the client gives in. */
    private static final int SERVER_DISAGREE_TICKS = 40;


    // ---- local player state (client is authoritative for its own surface) ----
    @Nullable
    private static Direction localFace;
    private static int contactTtl, holdTicks, jumpGraceTicks, disagreeTicks;
    private static Vec3 lastPos;


    static {
        WallGravityFrame.isLocalPlayer = e -> e == Minecraft.getInstance().player;
        WallGravityFrame.localFace = () -> localFace;
    }

    private WallGravityController() {
    }

    // ================================================================================================
    // Surface decision (StarMiner: contact + time-to-live + hold)
    // ================================================================================================

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            localFace = null;
            return;
        }
        WallGravityData data = player.getData(ModAttachments.WALL_GRAVITY_DATA);
        Vec3 pos = player.position();
        Vec3 moved = lastPos == null ? Vec3.ZERO : pos.subtract(lastPos);
        lastPos = pos;
        if (holdTicks > 0) {
            holdTicks--;
        }
        if (jumpGraceTicks > 0) {
            jumpGraceTicks--;
        }
        if (!data.isEnabled() || player.isPassenger() || player.getAbilities().flying || player.isSpectator()) {
            if (localFace != null) {
                change(player, null, !data.isEnabled() ? "skill off (server)" : "passenger/flying/spectator");
            }
            return;
        }
        // The server refused / force-detached: give in after a while (it re-syncs on every refusal).
        if (localFace != null && data.getAttachedFace() == null) {
            if (++disagreeTicks > SERVER_DISAGREE_TICKS) {
                disagreeTicks = 0;
                change(player, null, "server has no surface for " + SERVER_DISAGREE_TICKS + " ticks");
                return;
            }
        } else {
            disagreeTicks = 0;
        }

        // Keep the current surface alive while touching it.
        if (localFace != null) {
            if (jumpGraceTicks == 0 && touchingMetal(player, localFace)) {
                contactTtl = CONTACT_TTL;
            } else if (contactTtl == CONTACT_TTL) {
                logContact(player, localFace, "contact lost");
                // First tick off the surface by WALKING (user 2026-11-15): wrap around the edge onto the face just
                // below it if it's metal; off a metal floor with nothing to wrap onto, fall right away (no slow fall).
                if (jumpGraceTicks == 0 && wrapAroundEdge(player, moved)) {
                    return;
                }
                if (jumpGraceTicks == 0 && localFace == Direction.DOWN) {
                    change(player, null, "walked off a metal floor");
                    return;
                }
                contactTtl--;
            } else if (--contactTtl <= 0) {
                change(player, null, "no contact with " + localFace + " for " + CONTACT_TTL + " ticks"); // StarMiner's TTL
                return;
            }
        }
        if (holdTicks > 0 || jumpGraceTicks > 0) {
            return;
        }
        // A new surface: touched while moving toward it (from no surface: just touched).
        for (Direction d : Direction.values()) {
            if (d == localFace || !touchingMetal(player, d)) {
                continue;
            }
            if (localFace == null || movingToward(player, moved, d)) {
                change(player, d, "touched metal " + d);
                return;
            }
        }
        // Plain ground under you while coming down onto it: back to normal gravity.
        if (localFace != null && localFace != Direction.DOWN && touchingSolid(player, Direction.DOWN)
                && !touchingMetal(player, Direction.DOWN) && movingToward(player, moved, Direction.DOWN)) {
            change(player, null, "stepped onto plain ground");
        }
    }

    private static boolean movingToward(Player player, Vec3 moved, Direction d) {
        Vec3 n = Vec3.atLowerCornerOf(d.getNormal());
        return moved.dot(n) > APPROACH || player.getDeltaMovement().dot(n) > APPROACH;
    }

    /**
     * Outside-edge wrap: walking past the edge of the current surface (moving along {@code m} on it) onto the
     * metal face just around the corner (= the face pointing along {@code m}, seen from the player: direction
     * {@code m.getOpposite()}). Places the feet cube just below the edge, flat against that face. True if it wrapped.
     */
    private static boolean wrapAroundEdge(LocalPlayer player, Vec3 moved) {
        Direction old = localFace;
        Vec3 down = Vec3.atLowerCornerOf(old.getNormal());
        Vec3 along = moved.subtract(down.scale(moved.dot(down)));
        if (along.lengthSqr() < 1.0E-4) {
            return false;
        }
        Direction m = Direction.getNearest(along.x, along.y, along.z);
        Direction to = m.getOpposite();
        if (to.getAxis() == old.getAxis()) {
            return false;
        }
        double w = player.getDimensions(player.getPose()).width() / 2.0;
        // Feet cube now, then moved "down" past the edge so it sits beside the new face.
        Vec3 cube = player.position().add(WallGravityFrame.out(WallGravityFrame.boxFace(old)).scale(w)).add(down.scale(2 * w));
        Vec3 n = Vec3.atLowerCornerOf(to.getNormal());
        BlockPos block = BlockPos.containing(cube.add(n.scale(w + 0.3)));
        if (!MagnetismBlocks.isMetal(player.level().getBlockState(block).getBlock())) {
            return false;
        }
        // The face plane (the block's side facing us) along the new axis; feet anchor ON it.
        double plane = switch (to) {
            case EAST -> block.getX();
            case WEST -> block.getX() + 1;
            case SOUTH -> block.getZ();
            case NORTH -> block.getZ() + 1;
            case UP -> block.getY();
            case DOWN -> block.getY() + 1;
        };
        Vec3 anchor = switch (to.getAxis()) {
            case X -> new Vec3(plane, cube.y, cube.z);
            case Y -> new Vec3(cube.x, plane, cube.z);
            case Z -> new Vec3(cube.x, cube.y, plane);
        };
        com.mojang.logging.LogUtils.getLogger().info("[MagneticMovement] client surface {} -> {} (wrapped around the edge) at {}", old, to,
                player.blockPosition().toShortString());
        localFace = to;
        player.setPos(anchor.x, anchor.y, anchor.z);
        player.setDeltaMovement(Vec3.ZERO);
        contactTtl = CONTACT_TTL;
        holdTicks = HOLD_TICKS;
        disagreeTicks = 0;
        player.fallDistance = 0;
        PacketDistributor.sendToServer(new ServerboundWallFacePayload(to.ordinal(), player.getX(), player.getY(), player.getZ()));
        return true;
    }

    /** Switches the local surface: re-anchor the body, tell the server. */
    private static void change(LocalPlayer player, @Nullable Direction to, String reason) {
        Direction from = localFace;
        com.mojang.logging.LogUtils.getLogger().info("[MagneticMovement] client surface {} -> {} ({}) at {}", from, to, reason,
                player.blockPosition().toShortString());
        // Pivot on the part of the body that actually TOUCHES the new surface (user log 2026-11-15: touching a wall
        // with the waist/head and pivoting on the feet laid the body against non-metal at foot level -> no contact
        // -> dropped 15 ticks later, every time). Falls back to the feet pivot (StarMiner's rotateAABBAt).
        Vec3 pivotCube = WallGravityFrame.boxFace(to) == null ? null : touchingCube(player, WallGravityFrame.boxFace(from), to);
        localFace = to;
        if (pivotCube != null) {
            double w = player.getDimensions(player.getPose()).width() / 2.0;
            Vec3 anchor = pivotCube.subtract(WallGravityFrame.out(to).scale(w));
            player.setPos(anchor.x, anchor.y, anchor.z);
        } else {
            WallGravityFrame.reanchor(player, WallGravityFrame.boxFace(from), WallGravityFrame.boxFace(to));
        }
        player.setPos(player.position()); // rebuild the hitbox for the new face even when the anchor didn't move
        if (to != null) {
            logContact(player, to, "after attach");
        }
        contactTtl = CONTACT_TTL;
        holdTicks = HOLD_TICKS;
        disagreeTicks = 0;
        player.fallDistance = 0;
        if (to == null && from != null && from != Direction.DOWN) {
            // Keep a little of the motion along the old surface's "up", so stepping off an edge carries you over it.
            player.setDeltaMovement(player.getDeltaMovement().scale(0.5));
        }
        PacketDistributor.sendToServer(new ServerboundWallFacePayload(to == null ? -1 : to.ordinal(), player.getX(), player.getY(), player.getZ()));
    }

    /** Is the body touching a magnetic block on side {@code d}? (thin probe just beyond the hitbox) */
    private static boolean touchingMetal(Player player, Direction d) {
        return touching(player, d, true);
    }

    private static boolean touchingSolid(Player player, Direction d) {
        return touching(player, d, false);
    }

    private static boolean touching(Player player, Direction d, boolean metalOnly) {
        return touchingBox(player.level(), player.getBoundingBox(), d, metalOnly);
    }

    /**
     * Centre of the body's width-cube, walking from the feet along the body (old frame {@code fromBox}), that touches
     * metal on side {@code to}; null when none does.
     */
    @Nullable
    private static Vec3 touchingCube(Player player, @Nullable Direction fromBox, Direction to) {
        double w = player.getDimensions(player.getPose()).width() / 2.0;
        double len = Math.max(0, player.getDimensions(player.getPose()).height() - 2 * w);
        Vec3 out = WallGravityFrame.out(fromBox);
        Vec3 c0 = player.position().add(out.scale(w));
        for (double t = 0; t <= len + 1.0E-6; t += 0.1) {
            Vec3 c = c0.add(out.scale(t));
            AABB cube = new AABB(c.x - w, c.y - w, c.z - w, c.x + w, c.y + w, c.z + w);
            if (touchingBox(player.level(), cube, to, true)) {
                return c;
            }
        }
        return null;
    }

    /** Debug: what the contact probe sees next to the feet cube (latest.log, "[MagneticMovement] contact"). */
    private static void logContact(Player player, Direction face, String when) {
        double w = player.getDimensions(player.getPose()).width() / 2.0;
        Vec3 c = player.position().add(WallGravityFrame.out(WallGravityFrame.boxFace(face)).scale(w));
        BlockPos beyond = BlockPos.containing(c.add(Vec3.atLowerCornerOf(face.getNormal()).scale(w + 0.05)));
        BlockState st = player.level().getBlockState(beyond);
        com.mojang.logging.LogUtils.getLogger().info("[MagneticMovement] contact {} {}: box {} feet-cube {} next block {} = {} (metal={})",
                when, face, player.getBoundingBox(), c, beyond.toShortString(),
                net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock()), MagnetismBlocks.isMetal(st.getBlock()));
    }

    private static boolean touchingBox(Level level, AABB box, Direction d, boolean metalOnly) {
        AABB probe = slice(box, d).deflate(d.getAxis() == Direction.Axis.X ? 0 : 0.02, d.getAxis() == Direction.Axis.Y ? 0 : 0.02,
                d.getAxis() == Direction.Axis.Z ? 0 : 0.02);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(probe.minX, probe.minY, probe.minZ),
                BlockPos.containing(probe.maxX, probe.maxY, probe.maxZ))) {
            BlockState st = level.getBlockState(pos);
            if (metalOnly && !MagnetismBlocks.isMetal(st.getBlock())) {
                continue;
            }
            VoxelShape shape = st.getCollisionShape(level, pos);
            if (!shape.isEmpty() && shape.bounds().move(pos).intersects(probe)) {
                return true;
            }
        }
        return false;
    }

    /** A thin box just outside {@code box} on side {@code d}. */
    private static AABB slice(AABB box, Direction d) {
        return switch (d) {
            case DOWN -> new AABB(box.minX, box.minY - PROBE, box.minZ, box.maxX, box.minY, box.maxZ);
            case UP -> new AABB(box.minX, box.maxY, box.minZ, box.maxX, box.maxY + PROBE, box.maxZ);
            case NORTH -> new AABB(box.minX, box.minY, box.minZ - PROBE, box.maxX, box.maxY, box.minZ);
            case SOUTH -> new AABB(box.minX, box.minY, box.maxZ, box.maxX, box.maxY, box.maxZ + PROBE);
            case WEST -> new AABB(box.minX - PROBE, box.minY, box.minZ, box.minX, box.maxY, box.maxZ);
            case EAST -> new AABB(box.maxX, box.minY, box.minZ, box.maxX + PROBE, box.maxY, box.maxZ);
        };
    }

    // ================================================================================================
    // Movement on the surface
    // ================================================================================================

    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        Player player = event.getEntity();
        if (player != Minecraft.getInstance().player || player.getAbilities().flying || jumpGraceTicks > 0) {
            return;
        }
        Direction face = localFace;
        if (face == null) {
            return;
        }
        Input input = event.getInput();
        float forward = input.forwardImpulse;
        float strafe = input.leftImpulse;
        boolean jump = input.jumping;
        input.forwardImpulse = 0;
        input.leftImpulse = 0;
        input.jumping = false;
        if (jump) {
            // Jump = let go (user 2026-11-15: "fall if jumped"): normal gravity right away, with the push off the surface.
            Vec3 push = WallGravityFrame.out(face).scale(JUMP_OFF_SPEED);
            change((LocalPlayer) player, null, "jumped off");
            player.setDeltaMovement(push);
            jumpGraceTicks = JUMP_GRACE_TICKS;
            return;
        }
        // Movement = vanilla's yaw-only walking, but INSIDE the surface's frame (the view is rotated the same way).
        Vec3 into = Vec3.atLowerCornerOf(face.getNormal());
        double yawRad = Math.toRadians(player.getYRot());
        Vec3 forwardOnSurface = WallGravityFrame.toWorld(face, new Vec3(-Math.sin(yawRad), 0, Math.cos(yawRad)));
        Vec3 rightOnSurface = forwardOnSurface.cross(into).normalize();
        double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED) * (player.isShiftKeyDown() ? 0.3 : 1.0);
        Vec3 tangential = forwardOnSurface.scale(forward * speed * MOVE_SCALE).add(rightOnSurface.scale(strafe * speed * MOVE_SCALE));
        player.move(MoverType.SELF, tangential.add(into.scale(STICK)));
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
    }

    // ================================================================================================
    // Camera: the whole view is turned into the surface's frame (StarMiner's gravity-fixed look), eased on a change.
    // The eye position itself is moved by mixin.client.CameraMixin; the look used for aiming by mixin.EntityMixin.
    // ================================================================================================

    /** Camera frame turn speed (degrees per second) toward the current surface's frame. */
    private static final float TURN_DEG_PER_SEC = 300f;
    private static final org.joml.Quaternionf viewFrame = new org.joml.Quaternionf();
    private static long lastFrameNanos;

    /** The eased gravity frame for the camera (applied as a quaternion by mixin.client.CameraMixin). */
    public static org.joml.Quaternionf viewFrame() {
        return viewFrame;
    }

    /** Eases the camera frame toward the current surface's frame (runs inside Camera.setup, before the mixin). */
    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Direction face = null;
        if (event.getCamera().getEntity() instanceof Player player) {
            face = player == Minecraft.getInstance().player ? localFace : player.getData(ModAttachments.WALL_GRAVITY_DATA).activeFace();
        }
        org.joml.Quaternionf target = WallGravityFrame.rotation(face);
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0 ? 0f : Math.min(0.25f, (now - lastFrameNanos) / 1.0E9f);
        lastFrameNanos = now;
        float angle = (float) Math.toDegrees(angleBetween(viewFrame, target));
        if (angle < 0.01f) {
            viewFrame.set(target);
        } else {
            viewFrame.slerp(target, Math.min(1f, TURN_DEG_PER_SEC * dt / angle));
        }
    }

    /** Rotation angle (radians) between two orientations. */
    private static float angleBetween(org.joml.Quaternionf a, org.joml.Quaternionf b) {
        float dot = Math.abs(a.dot(b));
        return 2f * (float) Math.acos(Math.min(1f, dot));
    }

    // ================================================================================================
    // Model rotation (third person + other players): about the feet anchor, which is ON the surface now
    // ================================================================================================

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderLivingEvent.Pre<?, ?> event) {
        Direction face = rotatableFace(event.getEntity());
        if (face == null) {
            return;
        }
        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        poseStack.mulPose(worldUpToSurfaceRotation(face));
    }

    @SubscribeEvent
    public static void onRenderPlayerPost(RenderLivingEvent.Post<?, ?> event) {
        if (rotatableFace(event.getEntity()) != null) {
            event.getPoseStack().popPose();
        }
    }

    @Nullable
    private static Direction rotatableFace(LivingEntity entity) {
        return entity instanceof Player ? WallGravityFrame.face(entity) : null;
    }

    /** 90 deg (180 for the ceiling) about a world axis carrying world-up onto the surface's outward normal. */
    private static Quaternionf worldUpToSurfaceRotation(Direction face) {
        return switch (face) {
            case UP -> Axis.XP.rotationDegrees(180f);
            case NORTH -> Axis.XP.rotationDegrees(90f);
            case SOUTH -> Axis.XP.rotationDegrees(-90f);
            case EAST -> Axis.ZP.rotationDegrees(90f);
            case WEST -> Axis.ZP.rotationDegrees(-90f);
            case DOWN -> new Quaternionf();
        };
    }
}
