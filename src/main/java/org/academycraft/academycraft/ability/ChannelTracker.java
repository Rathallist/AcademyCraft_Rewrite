package org.academycraft.academycraft.ability;

import net.minecraft.server.level.ServerPlayer;
import org.academycraft.academycraft.ability.data.AbilityData;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side per-player "hold to charge, release to fire" session tracker for {@link Skill}s
 * where {@link Skill#isChanneled()} is {@code true} (e.g. {@code ThunderClapSkill}) -- same
 * plain-static-map, no-persistence convention as {@link CooldownTracker} and
 * {@code ability.develop.DevelopData} (a relog or server restart mid-channel just discards the
 * in-flight session; see {@link #onLogout} for the one case that needed an explicit guard instead
 * of just letting it discard).
 * <p>
 * Single-slot per player, same as {@code DevelopData} -- starting a new channel while one is
 * already active is a silent no-op (see {@link #start}), which also absorbs the harmless case of
 * the client's key-repeat re-sending a "press" while the original press is still being held (GLFW
 * repeat events increment {@code KeyMapping}'s click count same as a fresh press -- there's no
 * clean way to distinguish them client-side without touching the validated instant-fire path, so
 * this idempotency guard handles it here instead).
 */
public final class ChannelTracker {

    private static final Map<UUID, Session> ACTIVE = new ConcurrentHashMap<>();

    private static final class Session {
        final Skill skill;
        int ticks;

        Session(Skill skill) {
            this.skill = skill;
        }
    }

    private ChannelTracker() {
    }

    /** {@code true} if this player currently has an active channel session (any skill). */
    public static boolean isChanneling(UUID playerId) {
        return ACTIVE.containsKey(playerId);
    }

    /**
     * Starts a new session for {@code skill}, calling its {@link Skill#onChannelStart} up-front gate
     * first -- a {@code false} return (e.g. on cooldown) aborts before any session is created, so
     * {@link #tick}/{@link #end} never see it.
     */
    public static void start(ServerPlayer player, Skill skill, AbilityData data) {
        UUID playerId = player.getUUID();
        Session current = ACTIVE.get(playerId);
        if (current != null) {
            // Combo (user request): Magnet Cannon while holding a Magnetic Manipulation block/creature fires
            // THAT as the projectile -- the manipulation session ends with the shot.
            // The cannon takes over the hold and CHARGES (the block keeps hovering); releasing fires it.
            if (current.skill instanceof org.academycraft.academycraft.ability.vanilla.electromaster.skill.MagneticManipulationSkill manip
                    && skill instanceof org.academycraft.academycraft.ability.vanilla.electromaster.skill.MagnetCannonSkill cannon
                    && cannon.startHeldCharge(player, manip)) {
                ACTIVE.put(playerId, new Session(skill));
            }
            return;
        }
        if (!skill.onChannelStart(player, data)) {
            return;
        }
        ACTIVE.put(playerId, new Session(skill));
    }

    /** Called once per server tick for every online player (see {@code Academycraft}'s {@code onPlayerTick}). */
    public static void tick(ServerPlayer player) {
        Session session = ACTIVE.get(player.getUUID());
        if (session == null) {
            return;
        }
        AbilityData data = player.getData(org.academycraft.academycraft.ability.ModAttachments.ABILITY_DATA);
        session.ticks++;
        boolean keepGoing = session.skill.onChannelTick(player, data, session.ticks);
        if (!keepGoing) {
            ACTIVE.remove(player.getUUID());
            session.skill.onChannelEnd(player, data, session.ticks);
        }
    }

    /** Called when the player releases the held key -- a no-op if nothing's actually active
     *  (e.g. the key wasn't bound to a channeled skill, or a same-tick auto-cap already ended it). */
    public static void end(ServerPlayer player) {
        Session session = ACTIVE.remove(player.getUUID());
        if (session == null) {
            return;
        }
        AbilityData data = player.getData(org.academycraft.academycraft.ability.ModAttachments.ABILITY_DATA);
        session.skill.onChannelEnd(player, data, session.ticks);
    }

    /** Drops any in-flight session on logout without resolving it -- unlike a benign discarded
     *  develop session, an unresolved channel could otherwise resume ticking after relog (same
     *  UUID) and fire an attack at wherever the player happens to be looking on rejoin. */
    public static void onLogout(UUID playerId) {
        ACTIVE.remove(playerId);
    }
}
