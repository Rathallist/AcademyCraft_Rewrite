package org.academycraft.academycraft.client;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * A {@link net.minecraft.client.resources.sounds.SoundInstance} for one Media Player track whose
 * volume can be changed live while playing (see {@code client.MediaPlayerState#setVolume}).
 * Implementing {@link TickableSoundInstance} is required for that: {@code SoundEngine.tick()}
 * only re-reads {@code getVolume()} every frame for instances of this interface — a plain {@link
 * net.minecraft.client.resources.sounds.SimpleSoundInstance} (this port's usual sound, e.g. Coin's
 * toss) has its volume baked in once at creation and never re-sampled.
 */
public class MediaTrackSoundInstance extends AbstractSoundInstance implements TickableSoundInstance {

    public MediaTrackSoundInstance(SoundEvent event, float initialVolume) {
        super(event, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
        this.volume = initialVolume;
        this.looping = false;
        this.delay = 0;
        this.attenuation = SoundInstance.Attenuation.NONE;
        this.relative = true;
    }

    public void setVolume(float volume) {
        this.volume = volume;
    }

    @Override
    public boolean isStopped() {
        // Never self-stops -- ordinary "the clip finished" removal is handled by SoundEngine
        // independently of this interface; explicit user-driven stopping goes through
        // SoundManager.stop(instance) (see MediaPlayerState#stop), not this flag.
        return false;
    }

    @Override
    public void tick() {
        // No-op -- volume is mutated externally via setVolume(); nothing else about this
        // instance changes over time.
    }
}
