package org.academycraft.academycraft.ability.vanilla.vecmanip.skill;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecGround;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecManip;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;

/**
 * Vector Manipulation L3 -- Earthquake (user design: "wide cone of damage that damages the ground and slows targets";
 * the original's Groundshock). Hold to charge (on the ground), release: a shock wave runs through the ground in a cone
 * in front of you (VecGround.Wave, {@code 1.5} blocks / tick) -- cracking it (stone -> cobble, grass -> dirt), breaking
 * plants, throwing everything it crosses up a little, damaging and slowing it. Charge and exp widen and lengthen it
 * (range 6 -> 12 with charge, +12 with mastery). Over water it becomes a wave that carries boats / swimmers along.
 * Full charge is announced (sound + debris ring + action bar); release = the original vecmanip.groundshock sound.
 */
public final class EarthquakeSkill extends Skill {

    private static final int MIN_CHARGE = 6, MAX_CHARGE = 30;
    private static final float OVERLOAD = 35f, CP = 220f;

    public EarthquakeSkill(ResourceLocation id, int level) {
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
        if (elapsedTicks == MAX_CHARGE && player.level() instanceof ServerLevel server) {
            // Fully charged: a deep rumble + a ring of debris, and the action bar says so.
            server.playSound(null, player.blockPosition(), SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 1.0f, 0.5f);
            server.playSound(null, player.blockPosition(), SoundEvents.WARDEN_DIG, SoundSource.PLAYERS, 0.7f, 1.4f);
            BlockPos below = player.blockPosition().below();
            var st = server.getBlockState(below);
            if (!st.isAir()) {
                for (int i = 0; i < 16; i++) {
                    double a = i * Math.PI / 8;
                    server.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, st),
                            player.getX() + Math.cos(a) * 1.2, player.getY() + 0.1, player.getZ() + Math.sin(a) * 1.2, 3, 0.1, 0.05, 0.1, 0.1);
                }
            }
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("vecmanip.academycraft.earthquake_charged")
                    .withStyle(net.minecraft.ChatFormatting.GOLD), true);
        }
        if (elapsedTicks % 4 == 0 && player.onGround() && player.level() instanceof ServerLevel server) {
            BlockPos below = player.blockPosition().below();
            VecGround.debris(server, below, server.getBlockState(below), 3 + Math.min(elapsedTicks, MAX_CHARGE) / 6);
            if (elapsedTicks % 8 == 0) {
                server.playSound(null, player.blockPosition(), SoundEvents.GRAVEL_STEP, SoundSource.PLAYERS, 0.8f, 0.6f);
            }
        }
        return true;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        if (elapsedTicks < MIN_CHARGE || !player.onGround()) {
            return;
        }
        float charge = Math.min(1f, elapsedTicks / (float) MAX_CHARGE);
        float exp = data.getSkillExp(getId());
        float scale = 0.5f + 0.5f * charge;
        if (!VecManip.consume(player, OVERLOAD * scale, CP * scale)) {
            return;
        }
        // Mastery matters most for reach: 6..12 blocks unmastered, up to 24 fully mastered.
        double range = 6 + 6 * charge + 12 * exp;
        double halfAngle = 30 + 10 * exp;
        float damage = (6 + 6 * charge) * (1 + 0.5f * exp);
        float breakChance = 0.35f + 0.35f * charge;
        int slowTicks = Math.round(60 + 60 * charge);
        int slowAmp = charge >= 0.6f ? 2 : 1;
        VecGround.startWave(new VecGround.Wave(player, range, halfAngle, damage, breakChance, slowTicks, slowAmp));

        player.level().playSound(null, player.blockPosition(), org.academycraft.academycraft.sound.ModSounds.VM_GROUNDSHOCK.get(),
                SoundSource.PLAYERS, 1.0f, 1.0f);
        data.addSkillExp(this, 0.004f);
        player.syncData(ModAttachments.ABILITY_DATA);
        int cooldown = Math.round(Mth.lerp(exp, 80f, 40f));
        CooldownTracker.setCooldown(player.getUUID(), getId(), player.level().getGameTime(), cooldown);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), getId(), cooldown));
    }
}
