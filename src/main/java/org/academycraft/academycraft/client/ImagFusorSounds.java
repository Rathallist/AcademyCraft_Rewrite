package org.academycraft.academycraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;

/**
 * Client-only registry of active {@link ImagFusorSoundInstance}s, one per Imag Fusor position --
 * same "client-only mutable state lives in its own holder class, not as a field on the shared
 * BlockEntity" convention as {@code ClientSkillCooldowns}/{@code MediaPlayerState}/
 * {@code FreqTransmitterController}, so {@code block.entity.ImagFusorBlockEntity} (loaded on both
 * sides) never carries a field typed to a client-only class.
 */
public final class ImagFusorSounds {

    private static final Map<BlockPos, ImagFusorSoundInstance> ACTIVE = new HashMap<>();

    private ImagFusorSounds() {
    }

    /** Called every client tick from {@code ImagFusorBlockEntity.tick()}. Starts a real loop the
     *  instant {@code lit} goes true, and simply forgets it when {@code lit} goes false -- the
     *  instance itself (see its class doc) polls the live blockstate and self-stops. */
    public static void update(Level level, BlockPos pos, boolean lit) {
        ImagFusorSoundInstance existing = ACTIVE.get(pos);
        if (lit) {
            if (existing == null || existing.isStopped()) {
                ImagFusorSoundInstance instance = new ImagFusorSoundInstance(level, pos);
                Minecraft.getInstance().getSoundManager().play(instance);
                ACTIVE.put(pos, instance);
            }
        } else if (existing != null) {
            ACTIVE.remove(pos);
        }
    }
}
