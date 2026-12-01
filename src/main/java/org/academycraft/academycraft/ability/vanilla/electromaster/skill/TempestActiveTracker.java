package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side per-player tracker for {@link TempestSkill}'s post-canalisation "active" phase --
 * once the initial hold-to-charge windup completes, the storm keeps striking on its own for a fixed
 * duration regardless of whether the player still holds the ability key, so it can't live on
 * {@link org.academycraft.academycraft.ability.ChannelTracker} (which ends the instant the key is
 * released). Same plain-static-map, no-persistence convention as every other per-player tracker in
 * this system (see {@code ChannelTracker}/{@code CooldownTracker}) -- ticked from the same
 * {@code Academycraft.onPlayerTick} call site, and dropped unresolved on logout for the same reason
 * {@code ChannelTracker.onLogout} does (an unresolved session shouldn't silently resume striking
 * around wherever the player happens to log back in).
 */
public final class TempestActiveTracker {

    private static final Map<UUID, Session> ACTIVE = new ConcurrentHashMap<>();

    private static final class Session {
        final TempestSkill skill;
        final float exp;
        final int durationTicks;
        int ticks;

        Session(TempestSkill skill, float exp, int durationTicks) {
            this.skill = skill;
            this.exp = exp;
            this.durationTicks = durationTicks;
        }
    }

    private TempestActiveTracker() {
    }

    /** Starts (or, if one is somehow already running for this player, silently replaces) the active
     *  session -- called once from {@link TempestSkill#onChannelEnd} right as canalisation completes. */
    static void start(ServerPlayer player, TempestSkill skill, float exp, int durationTicks) {
        ACTIVE.put(player.getUUID(), new Session(skill, exp, durationTicks));
    }

    /** Called once per server tick for every online player, same call site as {@code ChannelTracker.tick}. */
    public static void tick(ServerPlayer player) {
        Session session = ACTIVE.get(player.getUUID());
        if (session == null) {
            return;
        }
        session.ticks++;
        boolean keepGoing = session.skill.tickActive(player, session.ticks, session.durationTicks, session.exp);
        if (!keepGoing) {
            ACTIVE.remove(player.getUUID());
            session.skill.finishActive(player, session.exp, session.durationTicks);
        }
    }

    public static void onLogout(UUID playerId) {
        ACTIVE.remove(playerId);
    }
}
