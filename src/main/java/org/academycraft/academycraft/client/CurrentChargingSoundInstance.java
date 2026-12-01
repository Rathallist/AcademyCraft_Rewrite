package org.academycraft.academycraft.client;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * A real, stoppable loop for {@code CurrentChargingSkill}'s {@code em.charge_loop} sound --
 * mirrors {@link ImagFusorSoundInstance}'s exact pattern (real {@code AbstractTickableSoundInstance}
 * loop instead of re-firing a one-shot), but follows the LOCAL PLAYER's live position every
 * {@link #tick()} instead of staying anchored at a fixed block position, since the source here is a
 * moving caster rather than a stationary machine. Owned/started/stopped by
 * {@link CurrentChargingSounds}, which is the one place that knows whether the player is actually
 * still holding the bound key.
 */
public class CurrentChargingSoundInstance extends AbstractTickableSoundInstance {

    private final Player player;

    public CurrentChargingSoundInstance(Player player) {
        super(ModSounds.EM_CHARGE_LOOP.get(), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
        this.player = player;
        this.looping = true;
        this.delay = 0;
        this.volume = 0.35f;
        this.x = player.getX();
        this.y = player.getY();
        this.z = player.getZ();
    }

    @Override
    public void tick() {
        if (!player.isAlive() || player.isRemoved()) {
            stop();
            return;
        }
        this.x = player.getX();
        this.y = player.getY();
        this.z = player.getZ();
    }

    /** {@code AbstractTickableSoundInstance#stop()} is {@code protected} -- only reachable from
     *  within this class (or same-package-as-{@code AbstractTickableSoundInstance} code, which
     *  {@link CurrentChargingSounds} isn't) -- so it needs this public wrapper to be callable from
     *  the holder that actually knows when the player released the key. */
    public void requestStop() {
        stop();
    }
}
