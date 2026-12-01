package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.WallGravityData;

/**
 * Magnetism path, level 3. A complete rework, not a port of the original mod's own
 * {@code MagMovement.scala} -- real user direction: build a genuine 6-axis wall/ceiling-walking
 * mechanic (gravity reorients to whichever metal surface the player is touching) inspired by the
 * gravity-reorientation engine in a separate reference mod
 * (decompiled at {@code C:\Users\Raphaël\Desktop\Anti-Gravity-Mod-1.7.10}, its
 * {@code api.Gravity}/{@code GravityDirection}/{@code GravityConst} classes), rather than the
 * original's own effect for this skill slot.
 * <p>
 * This class itself is deliberately thin -- a plain instant {@link Skill} (NOT
 * {@link #isChanneled()}) that just flips {@link WallGravityData#setEnabled}'s toggle. Press once to
 * turn magnetic boots on, press again to turn off. All the actual physics live in
 * {@link WallGravityTracker} (server: which of the 6 axis directions is currently a metal surface,
 * and zeroing the real gravity attribute while attached) and {@code client.WallGravityController}
 * (client: remapping WASD/jump onto the attached surface's plane via
 * {@code MovementInputUpdateEvent}, and rolling the camera via
 * {@code ViewportEvent.ComputeCameraAngles} so the surface visually reads as "down") -- see both
 * classes' own docs for the full design, including the documented Phase-1 scope cuts (no third-person
 * visual correctness for observers yet, no arbitrary-angle surfaces, no corner-transition smoothing).
 * <p>
 * No upfront or per-activation CP/overload cost -- unlike every other skill here, turning the toggle
 * on/off is free; the real cost is the continuous per-tick drain in {@link WallGravityTracker} while
 * it's actually attached to a surface (same self-disable-on-overload convention as
 * {@code TempestSkill}'s active phase), and standing on normal ground with the toggle on costs
 * nothing at all.
 */
public final class MagneticMovementSkill extends Skill {

    public MagneticMovementSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        WallGravityData wallGravityData = player.getData(ModAttachments.WALL_GRAVITY_DATA);
        boolean next = !wallGravityData.isEnabled();
        wallGravityData.setEnabled(next);
        player.syncData(ModAttachments.WALL_GRAVITY_DATA);
        player.displayClientMessage(Component.translatable(next
                ? "gui.academycraft.ability_mode.magnetic_movement_on"
                : "gui.academycraft.ability_mode.magnetic_movement_off"), true);
        return true;
    }
}
