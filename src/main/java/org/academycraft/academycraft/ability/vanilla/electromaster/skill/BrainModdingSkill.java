package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.network.ClientboundOpenBrainModScreenPayload;

/**
 * Body Electric path, level 5 -- new content (user design 2026-11-11/13): a toggle that rewires the
 * user's own nervous system. Skill key = on/off; <b>sneak + skill key</b> = tuning menu
 * ({@code client.screen.BrainModdingScreen}) to pick modules: pain reduction, wider FOV (camera + hostile
 * awareness outlines), faster cooldowns, overload tolerance. CP drain scales with how many are on. See
 * {@link BrainModdingTracker}.
 */
public final class BrainModdingSkill extends Skill {

    public BrainModdingSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        if (player.isShiftKeyDown()) {
            PacketDistributor.sendToPlayer(player, ClientboundOpenBrainModScreenPayload.INSTANCE);
            return true;
        }
        if (BrainModdingTracker.isActive(player.getUUID())) {
            BrainModdingTracker.stop(player);
            return true;
        }
        if (!CooldownTracker.isReady(player.getUUID(), getId(), player.level().getGameTime())) {
            return true;
        }
        BrainModdingTracker.start(player, this);
        return true;
    }
}
