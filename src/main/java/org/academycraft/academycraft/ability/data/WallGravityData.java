package org.academycraft.academycraft.ability.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * Per-player "which way is down" state for {@code MagneticMovementSkill}'s wall/ceiling walking --
 * mutable, in-place, throttled-manual-sync shape copied from {@link CpData} (not {@link PresetData}'s
 * copy-on-write style), since {@code WallGravityTracker} updates {@link #attachedFace} from real
 * physics every server tick rather than from occasional player commands.
 * <p>
 * {@link #enabled} is the skill's own on/off toggle (flipped once by {@code MagneticMovementSkill.activate()});
 * {@link #attachedFace} is which of the 6 axis directions currently has a metal surface pulling the
 * player toward it -- {@code null} while {@link #enabled} is true but no metal surface is adjacent
 * (falls back to normal gravity without turning the skill off), always {@code null} while disabled.
 * Attached via {@link org.academycraft.academycraft.ability.ModAttachments#WALL_GRAVITY_DATA}, synced
 * to every nearby client (plain {@code .sync(...)} builder, same as every other attachment here) so a
 * future third-person rendering pass can see it too, not just the owning player.
 */
public final class WallGravityData {

    private boolean enabled;
    @Nullable
    private Direction attachedFace;

    private transient boolean dirty;

    // Corner-transition hysteresis (server-only bookkeeping, never synced -- same convention as
    // CpData's own transient tick/sync counters). Real bug fix: WallGravityTracker's own "prefer
    // keeping the current face" rule (to avoid flicker) meant an alternate face was never even
    // reconsidered once the current one stayed valid -- so climbing a wall that continues right up to
    // where a ceiling begins just kept calling it a wall forever, since the wall itself never actually
    // became invalid at that corner. These track how long a DIFFERENT face has ALSO been valid
    // alongside the current one; once that's held steady for long enough, the tracker switches to it.
    @Nullable
    private transient Direction pendingFace;
    private transient int pendingFaceTicks;

    // Real bug fix, reported behavior: a corner-transition candidate used to switch to purely on
    // proximity + elapsed time, with no regard for whether the player was actually moving toward it --
    // "when on ceiling if there is a wall somewhat close the player will switch from ceiling to wall"
    // even while just standing still or moving along the ceiling, nowhere near that wall. Tracking the
    // player's own position tick-to-tick lets WallGravityTracker gate the transition on genuinely
    // approaching the candidate surface instead of merely being near it for long enough.
    @Nullable
    private transient Vec3 lastPosition;

    public WallGravityData() {
    }

    private WallGravityData(boolean enabled, @Nullable Direction attachedFace) {
        this.enabled = enabled;
        this.attachedFace = attachedFace;
    }

    // Real bug fix (user 2026-11-15, "the effect while the skill was off and no effect while it was on"): the attached
    // face used to be SAVED while the zero-gravity modifier that goes with it is transient -- after a relog the face
    // came back without the modifier, the tracker saw "same face, nothing to do", and the client kept rolling the camera
    // / remapping input while real gravity pulled down. Only the toggle is saved now; the face is always re-resolved.
    // (An old save's "attached_face" key is simply ignored.)
    public static final Codec<WallGravityData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.fieldOf("enabled").forGetter(d -> d.enabled)
    ).apply(instance, enabled -> new WallGravityData(enabled, null)));

    public static final StreamCodec<RegistryFriendlyByteBuf, WallGravityData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, d -> d.enabled,
            ByteBufCodecs.optional(Direction.STREAM_CODEC), d -> Optional.ofNullable(d.attachedFace),
            (enabled, attachedFace) -> new WallGravityData(enabled, attachedFace.orElse(null))
    );

    public boolean isEnabled() {
        return enabled;
    }

    /** Flips the skill's own toggle -- does NOT touch {@link #attachedFace} directly, that's
     *  {@code WallGravityTracker}'s job the next tick (turning it off here still leaves a stale
     *  attached face for one tick, which the tracker clears immediately on its own {@code !enabled}
     *  check before anything else observes it). */
    public void setEnabled(boolean enabled) {
        if (this.enabled != enabled) {
            this.enabled = enabled;
            dirty = true;
        }
    }

    @Nullable
    public Direction getAttachedFace() {
        return attachedFace;
    }

    /** The face to ACT on: null whenever the toggle is off, even if a stale face is still around (client gate). */
    @Nullable
    public Direction activeFace() {
        return enabled ? attachedFace : null;
    }

    public void setAttachedFace(@Nullable Direction attachedFace) {
        if (this.attachedFace != attachedFace) {
            this.attachedFace = attachedFace;
            dirty = true;
        }
    }

    /** {@code true} (and clears the flag) exactly once per actual change -- lets
     *  {@code WallGravityTracker} sync only on real transitions instead of every tick. */
    public boolean consumeDirty() {
        boolean was = dirty;
        dirty = false;
        return was;
    }

    @Nullable
    public Direction getPendingFace() {
        return pendingFace;
    }

    public int getPendingFaceTicks() {
        return pendingFaceTicks;
    }

    /** Starts (or continues) tracking {@code face} as a sustained alternate to the current attachment. */
    public void trackPendingFace(Direction face) {
        if (face == pendingFace) {
            pendingFaceTicks++;
        } else {
            pendingFace = face;
            pendingFaceTicks = 1;
        }
    }

    public void clearPendingFace() {
        pendingFace = null;
        pendingFaceTicks = 0;
    }

    @Nullable
    public Vec3 getLastPosition() {
        return lastPosition;
    }

    public void setLastPosition(Vec3 position) {
        lastPosition = position;
    }
}
