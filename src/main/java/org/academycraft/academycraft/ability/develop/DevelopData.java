package org.academycraft.academycraft.ability.develop;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.block.DeveloperTier;
import org.academycraft.academycraft.network.ClientboundDevelopProgressPayload;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side per-player timed develop session -- mirrors {@code cn.academy.ability.develop.DevelopData}'s
 * state machine and {@code tick()} logic (see the class doc's field-by-field notes for the 2
 * deliberate deviations). The original was a {@code DataPart<EntityPlayer>} attachment auto-ticked
 * and auto-synced by its framework; this port has no such attachment-ticking mechanism, so instead
 * this follows the plain-static-map convention {@code ability.CooldownTracker} already established
 * for transient (non-persisted) per-player server state -- a relog or server restart mid-develop
 * just discards the in-flight session, matching the original's own effective behavior (it never
 * persisted {@code developer}/{@code type} either, only the already-mostly-useless {@code stim}/
 * {@code maxStim}/{@code state} fields).
 * <p>
 * Deviation 1: {@link #developerRef} is a re-resolved {@link DeveloperRef} locator, not a live
 * {@link IDeveloper} reference -- see {@link DeveloperRef}'s class doc for why.
 * <p>
 * Deviation 2: sync to the client happens by directly sending {@link ClientboundDevelopProgressPayload}
 * at each state transition and every 5 ticks while developing, rather than the original's
 * dirty-flag-checked-next-tick indirection (an implementation artifact of the DataPart framework's
 * generic {@code sync()}, not a deliberate design choice worth reproducing).
 */
public final class DevelopData {

    private static final Map<UUID, DevelopData> INSTANCES = new ConcurrentHashMap<>();

    public static DevelopData get(UUID playerId) {
        return INSTANCES.computeIfAbsent(playerId, id -> new DevelopData());
    }

    public enum DevState { IDLE, FAILED, DEVELOPING, DONE }

    private DeveloperRef developerRef;
    private IDevelopAction type;
    private DeveloperTier tier;

    private int stim;
    private int maxStim;
    private DevState state = DevState.IDLE;

    private int tickThisStim;
    private int tickSync;

    private DevelopData() {
    }

    /** Starts (or overrides an in-flight) develop session -- single-slot, no queue, matching the original. */
    public void startDeveloping(ServerPlayer player, DeveloperRef ref, IDevelopAction action, DeveloperTier tier) {
        resetProgress(false);
        this.developerRef = ref;
        this.type = action;
        this.tier = tier;
        this.state = DevState.DEVELOPING;
        this.maxStim = action.getStimulations(player);
        sync(player);
    }

    public boolean isDeveloping() {
        return developerRef != null;
    }

    public DevState getState() {
        return state;
    }

    /**
     * [0, 1], 0 if not developing. Deviation from the original: its formula was
     * {@code stim/maxStim + tickThisStim/tps} -- the second term ranges 0-1 PER STIM, not scaled
     * down by {@code maxStim}, so with e.g. maxStim=5 the reported progress actually sawtoothed
     * 0%→100%→20%→120%→... every stim instead of climbing smoothly to 100% once at the end. A real
     * bug in the original (its own console's live {@code Progress: NN%} readout would have shown
     * this), fixed here as a scaling correction (divide the whole sum by {@code maxStim}) rather
     * than reproduced.
     */
    public double getDevelopProgress() {
        if (!isDeveloping() || tier == null || maxStim <= 0) {
            return 0;
        }
        return (stim + (double) tickThisStim / tier.tps) / maxStim;
    }

    /** Cancels an in-flight session, marking it {@link DevState#FAILED} -- mirrors the original's
     *  own {@code abort()} (which also called {@code resetProgress(true)}). Not currently called
     *  from anywhere in this port (the original's own callers for this vs. plain {@code reset()}
     *  weren't conclusively identified in {@code SkillTree.scala}), kept as public API rather than
     *  invented behavior wired to screen-close. */
    public void abort(ServerPlayer player) {
        if (state == DevState.DEVELOPING) {
            resetProgress(true);
            sync(player);
        }
    }

    private void resetProgress(boolean failed) {
        developerRef = null;
        type = null;
        tier = null;
        tickSync = 5;
        stim = maxStim = tickThisStim = 0;
        state = failed ? DevState.FAILED : DevState.IDLE;
    }

    /** Called once per server tick for every online player (see the {@code PlayerTickEvent.Post} listener in Academycraft). */
    public void tick(ServerPlayer player) {
        if (!isDeveloping()) {
            return;
        }

        IDeveloper developer = developerRef.resolve(player);
        if (developer == null) {
            // The block was broken, its chunk unloaded, or the portable stack left the player's
            // hand -- the original never had to handle this (its reference couldn't go stale
            // mid-tick), see DeveloperRef's class doc.
            resetProgress(true);
            sync(player);
            return;
        }

        if (tickSync-- == 0) {
            tickSync = 5;
            sync(player);
        }

        double consume = tier.cps / tier.tps;
        if (!developer.tryPullEnergy(consume)) {
            resetProgress(true);
            sync(player);
            return;
        }

        if (++tickThisStim > tier.tps) {
            tickThisStim = 0;
            ++stim;

            if (stim >= maxStim) {
                boolean success = type.validate(player, developer);
                if (success) {
                    type.onLearned(player);
                }
                resetProgress(!success);
                if (success) {
                    state = DevState.DONE;
                }
                sync(player);
            }
        }
    }

    private void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new ClientboundDevelopProgressPayload(state.ordinal(), (float) getDevelopProgress()));
    }
}
