package org.academycraft.academycraft.client;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import org.academycraft.academycraft.block.ImagFusorBlock;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * A real, stoppable loop for the Imag Fusor's work sound -- replaces the earlier "re-fire a
 * one-shot every 40 ticks" approximation (see {@code ImagFusorBlockEntity}'s old {@code tick()}),
 * which the user reported as audibly starting late (up to 2s after {@code LIT} flips true, since
 * it waited for the 40-tick counter) and ending late (the last-fired one-shot has no way to be cut
 * short, so its own tail plays out in full after the machine actually stops).
 * <p>
 * Mirrors {@link MediaTrackSoundInstance}/{@code MediaPlayerState}'s real
 * {@code SoundManager.play()}/{@code stop()} pattern, but as a genuine loop
 * ({@code looping = true}) anchored at the block's position instead of a relative track. {@link
 * #tick()} polls the live {@code LIT} blockstate every frame and self-stops the instant it flips
 * false via {@link AbstractTickableSoundInstance}'s own {@code stop()}/{@code isStopped()}
 * contract -- the same mechanism vanilla's own elytra-flying/minecart-riding sounds use.
 */
public class ImagFusorSoundInstance extends AbstractTickableSoundInstance {

    private final Level level;
    private final BlockPos pos;

    public ImagFusorSoundInstance(Level level, BlockPos pos) {
        super(ModSounds.MACHINE_IMAG_FUSOR_WORK.get(), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
        this.level = level;
        this.pos = pos;
        this.looping = true;
        this.delay = 0;
        this.volume = 0.6f;
        this.x = pos.getX() + 0.5;
        this.y = pos.getY() + 0.5;
        this.z = pos.getZ() + 0.5;
    }

    @Override
    public void tick() {
        if (!level.getBlockState(pos).getOptionalValue(ImagFusorBlock.LIT).orElse(false)) {
            stop();
        }
    }
}
