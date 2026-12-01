package org.academycraft.academycraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

/**
 * Client-only holder for the local player's single {@link CurrentChargingSoundInstance} -- same
 * "client-only mutable state lives in its own holder class" convention as {@link ImagFusorSounds}/
 * {@code MediaPlayerState}/{@code FreqTransmitterController}. Only ever one instance (there's only
 * one local player to hear it), unlike {@code ImagFusorSounds}' per-block map.
 * <p>
 * Driven from {@code ClientEventHandler.onClientTick}'s own per-tick ability-slot poll, which
 * already knows -- from the same {@code KeyMapping.isDown()} state the channel release-edge
 * detector reads -- whether a slot bound to {@code current_charging} is currently held. That
 * "holding" boolean is computed there (it needs {@code PresetData}, which this class has no
 * business reaching into) and just handed to {@link #update}.
 */
public final class CurrentChargingSounds {

    private static CurrentChargingSoundInstance active;

    private CurrentChargingSounds() {
    }

    public static void update(Player player, boolean holding) {
        if (holding) {
            if (active == null || active.isStopped()) {
                active = new CurrentChargingSoundInstance(player);
                Minecraft.getInstance().getSoundManager().play(active);
            }
        } else if (active != null) {
            active.requestStop();
            active = null;
        }
    }
}
