package org.academycraft.academycraft.ability.vanilla.vecmanip.skill;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecLink;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecManip;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecPlasma;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * Vector Manipulation L5 -- Plasma Sphere (user design: "same as before" = the original PlasmaCannon; original
 * numbers). Needs the supercomputer link (VecLink) to start AND to fire. Hold: {@code 500 -> 400} overload up front,
 * then {@code 18 -> 25} CP per tick for the {@code 60 -> 30} tick charge; once charged, keep holding to aim; release =
 * the ball flies to where you look and detonates (VecPlasma). Released early = wasted. Cooldown {@code 1000 -> 600}
 * ticks. Costs go through VecManip.consume (analysis discount). The original also pinned overload while charging --
 * not ported (CpData has no pin).
 */
public final class PlasmaSphereSkill extends Skill {

    private static final int MAX_HOLD = 600;

    public PlasmaSphereSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    private static int chargeTime(float exp) {
        return Math.round(Mth.lerp(exp, 60f, 30f));
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        if (!CooldownTracker.isReady(player.getUUID(), getId(), player.level().getGameTime())) {
            return false;
        }
        if (!VecLink.isLinked(player)) {
            player.displayClientMessage(VecLink.notLinkedMessage(), true);
            return false;
        }
        float exp = data.getSkillExp(getId());
        return VecManip.consume(player, Mth.lerp(exp, 500f, 400f), 0f);
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        float exp = data.getSkillExp(getId());
        int charge = chargeTime(exp);
        if (!VecLink.isLinked(player) || elapsedTicks > MAX_HOLD) {
            return false;
        }
        if (elapsedTicks < charge && !VecManip.consume(player, 0f, Mth.lerp(exp, 18f, 25f))) {
            return false; // out of CP mid-charge: fizzles
        }
        VecPlasma.chargeTick(player);
        if (elapsedTicks == 1) {
            player.level().playSound(null, player.blockPosition(), ModSounds.VM_PLASMA_CANNON.get(), SoundSource.PLAYERS, 1.0f, 1.0f);
        }
        if (elapsedTicks == charge) {
            player.level().playSound(null, player.blockPosition(), ModSounds.VM_PLASMA_CANNON_T.get(), SoundSource.PLAYERS, 1.0f, 1.0f);
            player.displayClientMessage(Component.translatable("vecmanip.academycraft.plasma_charged").withStyle(ChatFormatting.GOLD), true);
        }
        return true;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        float exp = data.getSkillExp(getId());
        if (elapsedTicks < chargeTime(exp) || !VecLink.isLinked(player)) {
            VecPlasma.cancel(player);
            return;
        }
        VecPlasma.fire(player, exp);
        data.addSkillExp(this, 0.008f); // original
        player.syncData(ModAttachments.ABILITY_DATA);
        int cooldown = Math.round(Mth.lerp(exp, 1000f, 600f));
        CooldownTracker.setCooldown(player.getUUID(), getId(), player.level().getGameTime(), cooldown);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), getId(), cooldown));
    }
}
