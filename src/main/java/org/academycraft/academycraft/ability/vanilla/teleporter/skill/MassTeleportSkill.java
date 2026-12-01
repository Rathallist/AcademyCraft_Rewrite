package org.academycraft.academycraft.ability.vanilla.teleporter.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.network.ClientboundOpenLocTeleportPayload;

/**
 * Mass Teleport (L3, "Other" path; user 2026-12-01, Location Teleport's upgrade): the SAME spot menu as Location
 * Teleport, with an extra button per spot that takes you AND every creature within 5 blocks there. Logic and costs live
 * in {@link LocationTeleportSkill} (MASS_GO); its own key opens the menu too.
 */
public class MassTeleportSkill extends Skill {

    public MassTeleportSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        PacketDistributor.sendToPlayer(player, new ClientboundOpenLocTeleportPayload());
        return true;
    }
}
