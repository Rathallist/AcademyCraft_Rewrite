package org.academycraft.academycraft.ability.vanilla.vecmanip.skill;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecManip;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecManipEvents;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;

/**
 * Vector Manipulation L2 -- Acceleration (user design 2026-11-15: "dash in a direction, like the old one but not
 * necessarily a jump"; the original's VecAccel). Hold the key to charge (up to {@link #MAX_CHARGE} ticks), release to
 * dash along your look direction -- horizontal, up or down. Fall damage from the dash itself is cancelled
 * (VecManipEvents' landing window).
 */
public final class AccelerationSkill extends Skill {

    private static final int MIN_CHARGE = 4, MAX_CHARGE = 20;
    private static final float OVERLOAD = 25f, CP = 140f;

    public AccelerationSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        return CooldownTracker.isReady(player.getUUID(), getId(), player.level().getGameTime());
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        if (elapsedTicks % 3 == 0 && player.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.1, player.getZ(), 3, 0.3, 0.05, 0.3, 0.01);
        }
        return true; // keep charging while held (the charge caps at MAX_CHARGE)
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        if (elapsedTicks < MIN_CHARGE) {
            return;
        }
        float charge = Math.min(1f, elapsedTicks / (float) MAX_CHARGE);
        float exp = data.getSkillExp(getId());
        if (!VecManip.consume(player, OVERLOAD * (0.4f + 0.6f * charge), CP * (0.4f + 0.6f * charge))) {
            return;
        }
        double speed = Mth.lerp(charge, 0.9, 2.2) * (1 + 0.3 * exp);
        Vec3 look = player.getLookAngle();
        player.setDeltaMovement(look.scale(speed).add(0, player.onGround() && look.y < 0.2 ? 0.25 : 0, 0));
        player.hurtMarked = true; // send the new velocity to the client
        player.fallDistance = 0;
        VecManipEvents.startLandingWindow(player);
        data.addSkillExp(this, Mth.lerp(exp, 0.01f, 0.006f));
        player.syncData(ModAttachments.ABILITY_DATA);
        // Fully mastered (exp 1.0): no cooldown at all (user 2026-11-15) -- only CP / overload limit it.
        int cooldown = exp >= 1f ? 0 : Math.round(Mth.lerp(exp, 40f, 20f));
        if (cooldown > 0) {
            long now = player.level().getGameTime();
            CooldownTracker.setCooldown(player.getUUID(), getId(), now, cooldown);
            PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), getId(), cooldown));
        }
        player.level().playSound(null, player.blockPosition(), org.academycraft.academycraft.sound.ModSounds.VM_VEC_ACCEL.get(),
                SoundSource.PLAYERS, 0.5f, 1.0f);
    }
}
