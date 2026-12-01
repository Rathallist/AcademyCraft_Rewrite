package org.academycraft.academycraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.entity.CurrentWingEntity;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Client-side flight for Current Wing -- ported from the original StormWing context's local tick.
 * Player movement is client-authoritative, so this is where the flying actually happens.
 * <p>
 * While the local player's wings exist they hover (gravity cancelled); once fully formed:
 * WASD steer relative to where you look (pitch included, so W while looking up climbs), Space
 * climbs, Shift descends. Velocity approaches the target by at most {@link #ACCEL} per axis per
 * tick (the original's {@code ACCEL = 0.16}), so starts/stops have a little inertia.
 */
@EventBusSubscriber(modid = Academycraft.MODID, value = Dist.CLIENT)
public final class CurrentWingController {

    private static final double ACCEL = 0.16;
    /** Vanilla's per-tick gravity and drag, and air friction -- what LivingEntity.travel applied to the
     *  velocity after last tick's move. Undone on read so the next move uses exactly what we set
     *  (setting velocity each tick is what cancels gravity; adding gravity on top would make you climb). */
    private static final double GRAVITY = 0.08, VERTICAL_DRAG = 0.98, AIR_FRICTION = 0.91;

    private CurrentWingController() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        CurrentWingEntity wings = CurrentWingEntity.localWings();
        if (player == null || wings == null || wings.getOwner() != player || player.isSpectator()) {
            return;
        }
        if (player.getAbilities().flying && !player.isCreative()) {
            player.getAbilities().flying = false; // No sneaking into creative flight via double-tap.
        }
        if (player.isPassenger()) {
            player.stopRiding();
        }
        player.resetFallDistance();

        Vec3 target = Vec3.ZERO;
        if (wings.isFormed()) {
            float forward = player.input.forwardImpulse;
            float strafe = player.input.leftImpulse;
            double vertical = (player.input.jumping ? 1 : 0) - (player.input.shiftKeyDown ? 1 : 0);
            Vec3 look = player.getViewVector(1f);
            Vec3 left = new Vec3(look.z, 0, -look.x);
            left = left.lengthSqr() < 1.0E-6 ? Vec3.ZERO : left.normalize();
            Vec3 dir = look.scale(forward).add(left.scale(strafe)).add(0, vertical, 0);
            if (dir.lengthSqr() > 1.0E-4) {
                target = dir.normalize().scale(wings.getSpeed());
            }
        }
        Vec3 v = player.getDeltaMovement();
        double friction = player.onGround() ? 1.0 : AIR_FRICTION;
        double vx = v.x / friction, vz = v.z / friction;
        double vy = v.y / VERTICAL_DRAG + GRAVITY;
        player.setDeltaMovement(approach(vx, target.x, ACCEL), approach(vy, target.y, ACCEL), approach(vz, target.z, ACCEL));
    }

    private static double approach(double from, double to, double limit) {
        double delta = to - from;
        return from + Math.min(Math.abs(delta), limit) * Math.signum(delta);
    }
}
