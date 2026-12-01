package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Server → client: the sending player's real-time {@code ability.develop.DevelopData} session
 * state -- sent every 5 ticks while developing (matching the original's {@code tickSync} interval)
 * plus immediately on every state transition (start/fail/done), rather than syncing the whole
 * server-only {@code DevelopData} object. Received into {@code client.ClientDevelopProgress}, the
 * same "static client-side mirror" convention {@code ClientSkillCooldowns} already uses for
 * server-only per-player state.
 */
public record ClientboundDevelopProgressPayload(int stateOrdinal, float progress) implements CustomPacketPayload {

    public static final Type<ClientboundDevelopProgressPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "develop_progress"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundDevelopProgressPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, ClientboundDevelopProgressPayload::stateOrdinal,
                    ByteBufCodecs.FLOAT, ClientboundDevelopProgressPayload::progress,
                    ClientboundDevelopProgressPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
