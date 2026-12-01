package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Client -> server: the client detected a double-tap of a movement key while Rampage Dress is on
 * ({@code client.RampageDashInput}); the server re-validates and pays for it
 * ({@code RampageDressTracker.requestDash}). {@code direction}: 0 forward, 1 back, 2 left, 3 right.
 */
public record ServerboundRampageDashPayload(int direction) implements CustomPacketPayload {

    public static final Type<ServerboundRampageDashPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "rampage_dash"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundRampageDashPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, ServerboundRampageDashPayload::direction,
                    ServerboundRampageDashPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
