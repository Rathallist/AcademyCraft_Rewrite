package org.academycraft.academycraft.ability.vanilla.vecmanip.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecKinetic;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecLink;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecManip;

/**
 * Vector Manipulation L5 -- Kinetic Energy Manipulation (Earth). Needs the supercomputer link (VecLink). HOLD to gather
 * the Earth's rotation for {@code 200 -> 120} ticks, ROOTED in place ({@link #OVERLOAD} overload up front, {@code 9 -> 7} CP
 * per tick);
 * once gathered you are CHARGED (VecKinetic): your next melee hit is absurdly strong and blows a cone of destruction out
 * behind the target. Released early = wasted. Cooldown starts when the charge is spent or lost (VecKinetic).
 */
public final class KineticEarthSkill extends Skill {

    private static final float OVERLOAD = 350f;

    public KineticEarthSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    private static int gatherTime(float exp) {
        return Math.round(Mth.lerp(exp, 200f, 120f)); // user 2026-11-17: much longer (10 s -> 6 s; was 3 s -> 2 s)
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        if (!CooldownTracker.isReady(player.getUUID(), getId(), player.level().getGameTime()) || VecKinetic.isCharged(player)) {
            return false;
        }
        if (!VecLink.isLinked(player)) {
            player.displayClientMessage(VecLink.notLinkedMessage(), true);
            return false;
        }
        return VecManip.consume(player, OVERLOAD, 0f);
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        float exp = data.getSkillExp(getId());
        int gather = gatherTime(exp);
        if (!VecLink.isLinked(player) || !VecManip.consume(player, 0f, Mth.lerp(exp, 9f, 7f))) {
            return false;
        }
        VecKinetic.root(player, true);
        VecKinetic.gatherTick(player, elapsedTicks / (float) gather, elapsedTicks);
        if (elapsedTicks >= gather) {
            VecKinetic.charge(player, exp);
            return false; // gathered: the session ends by itself
        }
        return true;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        VecKinetic.root(player, false);
    }
}
