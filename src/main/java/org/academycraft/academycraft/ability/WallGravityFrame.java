package org.academycraft.academycraft.ability;

import java.util.function.Predicate;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Magnetic Movement body frame (2026-11-15 rework, ported from StarMiner's gravity core -- see memory
 * academycraft_magnetic_movement). While a player walks on a wall / ceiling, their whole BODY is rotated like
 * StarMiner's {@code rotateAABBAt}: the hitbox lies along the surface's outward normal (still axis-aligned, so vanilla
 * collision just works), the eye sits {@code eyeHeight} out from the surface, and the entity position is the FEET
 * ANCHOR on the surface itself (no more hovering a block away). Applied by {@code mixin.EntityMixin}
 * (makeBoundingBox, getEyePosition) and {@code mixin.client.CameraMixin}.
 * <p>
 * "Face" = the direction from the player TO the surface it stands on. {@link Direction#DOWN} (a metal floor) is the
 * normal orientation, so it never rotates anything ({@link #face} returns null for it).
 * <p>
 * The local player's face is decided on the CLIENT (like StarMiner) -- {@link #isLocalPlayer}/{@link #localFace} are
 * set by the client controller; everyone else (and every player on the server) uses the synced
 * {@code WallGravityData}.
 */
public final class WallGravityFrame {

    /** Client hook: is this entity the local player (whose face the client decides)? */
    public static volatile Predicate<Entity> isLocalPlayer = e -> false;
    /** Client hook: the local player's current face. */
    public static volatile Supplier<Direction> localFace = () -> null;

    private WallGravityFrame() {
    }

    /** The rotating face for this entity right now, or null (upright: not a player, off, or on a floor). */
    @Nullable
    public static Direction face(Entity e) {
        if (!(e instanceof Player p)) {
            return null;
        }
        try {
            Direction f;
            if (p.level() != null && p.level().isClientSide && isLocalPlayer.test(p)) {
                f = localFace.get();
            } else {
                f = p.hasData(ModAttachments.WALL_GRAVITY_DATA) ? p.getData(ModAttachments.WALL_GRAVITY_DATA).activeFace() : null;
            }
            return f == Direction.DOWN ? null : f;
        } catch (RuntimeException ex) {
            return null; // very early in construction (makeBoundingBox runs in Entity's constructor)
        }
    }

    /** Unit vector pointing away from the surface ("up" in the player's frame). Null face = world up. */
    public static Vec3 out(@Nullable Direction face) {
        return face == null ? new Vec3(0, 1, 0) : Vec3.atLowerCornerOf(face.getNormal()).scale(-1);
    }

    /** The rotated hitbox: a width-sized cube at the feet, extended along {@link #out} to the full height. */
    public static AABB box(Entity e, Direction face, Vec3 pos) {
        return box(e.getDimensions(e.getPose()), face, pos);
    }

    /** The rotated hitbox for given dimensions (e.g. another pose's, for vanilla's "does this pose fit" check). */
    public static AABB box(EntityDimensions dims, Direction face, Vec3 pos) {
        double w = dims.width() / 2.0, h = dims.height();
        Vec3 out = out(face);
        Vec3 c = pos.add(out.scale(w));
        AABB cube = new AABB(c.x - w, c.y - w, c.z - w, c.x + w, c.y + w, c.z + w);
        return cube.expandTowards(out.scale(Math.max(0, h - 2 * w)));
    }

    /** Eye position for a rotated body at feet anchor {@code pos}. */
    public static Vec3 eye(Entity e, Direction face, Vec3 pos) {
        return pos.add(out(face).scale(e.getEyeHeight()));
    }

    /**
     * Re-anchors the entity for a face change {@code from -> to} (box faces: null = upright): like StarMiner's
     * rotateAABBAt about feet + half width, the BOTTOM CUBE of the body stays where it is and the rest of the body
     * swings around it -- so stepping from a wall onto its top stands you up on the top, and attaching to a wall
     * from the ground lays you against it at foot level. Call AFTER the face lookup already returns {@code to}.
     */
    public static void reanchor(Entity e, @Nullable Direction from, @Nullable Direction to) {
        if (from == to) {
            return;
        }
        double w = e.getDimensions(e.getPose()).width() / 2.0;
        Vec3 cube = e.position().add(out(from).scale(w));
        Vec3 pos = cube.subtract(out(to).scale(w));
        e.setPos(pos.x, pos.y, pos.z);
    }

    /**
     * The gravity frame: rotation carrying the normal world frame onto the surface's frame (world-up -> {@link #out}).
     * Look directions, movement and the camera are all "normal" yaw/pitch INSIDE this frame (StarMiner's
     * getGravityFixedLook) -- the same rotation the model render uses. Identity for null / DOWN.
     */
    public static org.joml.Quaternionf rotation(@Nullable Direction face) {
        org.joml.Quaternionf q = new org.joml.Quaternionf();
        if (face == null) {
            return q;
        }
        return switch (face) {
            case UP -> q.rotationX((float) Math.PI);
            case NORTH -> q.rotationX((float) (Math.PI / 2));
            case SOUTH -> q.rotationX((float) (-Math.PI / 2));
            case EAST -> q.rotationZ((float) (Math.PI / 2));
            case WEST -> q.rotationZ((float) (-Math.PI / 2));
            case DOWN -> q;
        };
    }

    /** {@code v} rotated into {@code face}'s frame. */
    public static Vec3 toWorld(@Nullable Direction face, Vec3 v) {
        if (face == null || face == Direction.DOWN) {
            return v;
        }
        org.joml.Vector3f f = new org.joml.Vector3f((float) v.x, (float) v.y, (float) v.z).rotate(rotation(face));
        return new Vec3(f.x, f.y, f.z);
    }

    /** {@link #face} semantics for a raw face value (DOWN -> null). */
    @Nullable
    public static Direction boxFace(@Nullable Direction face) {
        return face == Direction.DOWN ? null : face;
    }
}
