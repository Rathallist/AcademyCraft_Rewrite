package org.academycraft.academycraft.ability.vanilla.vecmanip.skill;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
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
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecRavine;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;

/**
 * Vector Manipulation L4 -- Ravine (user design: "open a ravine in front of you; range depends on mastery and hold
 * time"). Hold on the ground to charge (up to {@link #MAX_CHARGE} ticks), release: the ground tears open in a straight
 * V-shaped trench along your look (VecRavine). Length 6 + 10 x charge + 14 x exp (max 30), width and depth grow with
 * both too. Fully charged = announced like Earthquake.
 */
public final class RavineSkill extends Skill {

    private static final int MIN_CHARGE = 10, MAX_CHARGE = 50;
    private static final float OVERLOAD = 50f, CP = 320f;

    public RavineSkill(ResourceLocation id, int level) {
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
        if (!(player.level() instanceof ServerLevel server)) {
            return true;
        }
        BlockPos below = player.blockPosition().below();
        if (elapsedTicks % 3 == 0 && player.onGround()) {
            VecGround.debris(server, below, server.getBlockState(below), 2 + Math.min(elapsedTicks, MAX_CHARGE) / 8);
        }
        if (elapsedTicks % 10 == 0) {
            server.playSound(null, player.blockPosition(), SoundEvents.DEEPSLATE_STEP, SoundSource.PLAYERS, 1.0f, 0.5f);
        }
        if (elapsedTicks == MAX_CHARGE) {
            server.playSound(null, player.blockPosition(), SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 1.0f, 0.4f);
            server.playSound(null, player.blockPosition(), SoundEvents.WARDEN_DIG, SoundSource.PLAYERS, 0.8f, 0.8f);
            player.displayClientMessage(Component.translatable("vecmanip.academycraft.ravine_charged").withStyle(ChatFormatting.GOLD), true);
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
        double length = 6 + 10 * charge + 14 * exp;
        double halfWidth = 0.6 + 0.6 * charge + 1.2 * exp;
        int depth = Math.round(6 + 5 * charge + 9 * exp); // user 2026-11-17: deeper (6..11 unmastered, up to 20)
        float damage = (5 + 5 * charge) * (1 + 0.5f * exp);
        VecRavine.start(new VecRavine.Rift(player, length, halfWidth, depth, damage));

        player.level().playSound(null, player.blockPosition(), org.academycraft.academycraft.sound.ModSounds.VM_GROUNDSHOCK.get(),
                SoundSource.PLAYERS, 1.2f, 0.7f);
        data.addSkillExp(this, 0.005f);
        player.syncData(ModAttachments.ABILITY_DATA);
        int cooldown = Math.round(Mth.lerp(exp, 120f, 50f));
        CooldownTracker.setCooldown(player.getUUID(), getId(), player.level().getGameTime(), cooldown);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), getId(), cooldown));
    }
}
