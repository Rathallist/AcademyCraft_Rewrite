package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;

/**
 * Body Electric path, level 4 -- new content (user design 2026-11-13): a toggle that wraps the body in a
 * charged shell. While on it blunts melee and projectile hits (each blocked point costs CP), zaps melee
 * attackers, and softens the user's own self-damaging techniques (Rampage Dress strain/recoil, Body
 * Stimulation starvation). See {@link IonSheathTracker}.
 */
public final class IonSheathSkill extends Skill {

    public IonSheathSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        if (IonSheathTracker.isActive(player.getUUID())) {
            IonSheathTracker.stop(player);
            return true;
        }
        if (!CooldownTracker.isReady(player.getUUID(), getId(), player.level().getGameTime())) {
            return true;
        }
        if (RampageDressTracker.isHeavenly(player.getUUID())) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "gui.academycraft.ability_mode.heavenly_garment_blocks"), true);
            return true;
        }
        IonSheathTracker.start(player, this);
        return true;
    }
}
