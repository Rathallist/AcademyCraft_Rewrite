package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Client -> server: new Brain Modding module mask from the tuning screen. */
public record ServerboundBrainModConfigPayload(int mask) implements CustomPacketPayload {

    public static final Type<ServerboundBrainModConfigPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "brain_mod_config"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundBrainModConfigPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, ServerboundBrainModConfigPayload::mask,
                    ServerboundBrainModConfigPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
