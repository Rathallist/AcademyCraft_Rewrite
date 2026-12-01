package org.academycraft.academycraft.ability.vanilla.teleporter.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.ability.Skill;

/**
 * String Theory (L4 Theory SCHOOL COURSE, passive; user design 2026-12-01, feedback pass): lets Location Teleport and
 * Mass Teleport use spots saved in OTHER dimensions -- nothing more (no key of its own). Such a trip is costed as the
 * longest one, x2 (the original's cross-dimension penalty; see LocationTeleportSkill). {@link #cross} moves the player
 * and the creatures Mass Teleport brings along.
 */
public class StringTheorySkill extends Skill {

    public StringTheorySkill(ResourceLocation id, int level) {
        super(id, level);
        setCanControl(false);
    }

    /** Moves {@code e} into {@code to} at {@code pos} (players and other entities alike). */
    public static void cross(Entity e, ServerLevel to, Vec3 pos) {
        if (e.isPassenger()) {
            e.stopRiding();
        }
        if (e instanceof ServerPlayer p) {
            p.teleportTo(to, pos.x, pos.y, pos.z, p.getYRot(), p.getXRot());
        } else {
            e.changeDimension(new DimensionTransition(to, pos, Vec3.ZERO, e.getYRot(), e.getXRot(), DimensionTransition.DO_NOTHING));
        }
        e.resetFallDistance();
    }
}
