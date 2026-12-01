package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.network.ClientboundBodyEffectPayload;

/**
 * Shared server -> client sync for the Body Electric body effects (loop sound + crackling arcs drawn by
 * {@code client.BodyEffectClient}). Kind ids must match the client's {@code BodyEffectClient.Kind}.
 */
public final class BodyEffects {

    public static final int STIMULATION = 0, ION_SHEATH = 1, RAMPAGE = 2, HEAVENLY = 3, BRAIN = 4;

    /** How often an active effect re-announces itself (late trackers, culled sound instances). */
    public static final int RESYNC_TICKS = 100;

    private BodyEffects() {
    }

    public static void setActive(ServerPlayer player, int kind, boolean active) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new ClientboundBodyEffectPayload(player.getId(), kind,
                active ? ClientboundBodyEffectPayload.ACTION_ON : ClientboundBodyEffectPayload.ACTION_OFF, 0f, 0f));
    }

    /** One-off arc burst on the side of the body facing horizontal direction ({@code dx}, {@code dz}). */
    public static void burst(net.minecraft.world.entity.Entity entity, int kind, double dx, double dz) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, new ClientboundBodyEffectPayload(entity.getId(), kind,
                ClientboundBodyEffectPayload.ACTION_BURST, (float) dx, (float) dz));
    }
}
