package org.academycraft.academycraft.client;

import org.academycraft.academycraft.ability.develop.DevelopData;

/**
 * Client-side mirror of the local player's server-only {@code ability.develop.DevelopData} session
 * -- same "static mirror populated by a dedicated payload" convention as {@link ClientSkillCooldowns}.
 * Populated by {@code ClientPayloadHandler}'s handler for {@code network.ClientboundDevelopProgressPayload},
 * sent on every state transition and every 5 ticks while developing. Read by the Ability Developer
 * screen's console (see {@code client.screen.AbilityDeveloperScreen}) to live-update its
 * {@code Progress: NN%} line and react once when the state flips away from {@code DEVELOPING}.
 */
public final class ClientDevelopProgress {

    private static volatile DevelopData.DevState state = DevelopData.DevState.IDLE;
    private static volatile float progress = 0f;

    public static void update(int stateOrdinal, float newProgress) {
        DevelopData.DevState[] values = DevelopData.DevState.values();
        state = stateOrdinal >= 0 && stateOrdinal < values.length ? values[stateOrdinal] : DevelopData.DevState.IDLE;
        progress = newProgress;
    }

    /**
     * Called right after sending a start-develop payload, before the server's own sync can
     * possibly have arrived -- without this, a poll task started right after a PREVIOUS session's
     * {@code DONE}/{@code FAILED} would see that stale terminal state on its very first check and
     * report success/failure instantly, before the new session even began. The poll task itself
     * must still treat {@code IDLE} as non-terminal (see {@code AbilityDeveloperScreen}'s console),
     * since the server's real {@code DEVELOPING} sync can arrive a tick or two after this local reset.
     */
    public static void reset() {
        state = DevelopData.DevState.IDLE;
        progress = 0f;
    }

    public static DevelopData.DevState getState() {
        return state;
    }

    public static float getProgress() {
        return progress;
    }

    private ClientDevelopProgress() {
    }
}
