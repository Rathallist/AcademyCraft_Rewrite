package org.academycraft.academycraft.ability;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Shared look-direction raytrace for skills that need to find whatever's directly in front of the
 * caster (blocks and entities both), extracted from {@link
 * org.academycraft.academycraft.ability.vanilla.electromaster.skill.ArcGenSkill}'s original inline
 * logic once a second skill needed the exact same dual raycast -- behavior is unchanged from that
 * original inline version, just no longer duplicated per skill.
 */
public final class RaytraceHelper {

    private RaytraceHelper() {
    }

    /** Traces from {@code player}'s eye along their look direction out to {@code range}, returning
     *  whichever of a block or entity hit is closer (matches the original's combined
     *  {@code Raytrace.traceLiving} result) -- a block-only miss with no entity in the way yields a
     *  {@link HitResult.Type#MISS} block result, never {@code null}. */
    public static HitResult trace(ServerPlayer player, double range) {
        Level level = player.level();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0f);
        Vec3 end = eye.add(look.scale(range));

        BlockHitResult blockHit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.WATER, player));
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(level, player, eye, end,
                player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0),
                e -> e != player && e.isAlive() && e.isPickable());

        return pickCloser(eye, blockHit, entityHit);
    }

    private static HitResult pickCloser(Vec3 eye, BlockHitResult blockHit, EntityHitResult entityHit) {
        if (entityHit == null) {
            return blockHit;
        }
        if (blockHit.getType() == HitResult.Type.MISS) {
            return entityHit;
        }
        double blockDistSq = eye.distanceToSqr(blockHit.getLocation());
        double entityDistSq = eye.distanceToSqr(entityHit.getLocation());
        return entityDistSq <= blockDistSq ? entityHit : blockHit;
    }
}
