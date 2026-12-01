package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Client -> server: unlink a receiver (Metal Former, etc.) from whichever Node it's on. */
public record ServerboundReceiverDisconnectPayload(BlockPos userPos) implements CustomPacketPayload {

    public static final Type<ServerboundReceiverDisconnectPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "receiver_disconnect"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundReceiverDisconnectPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, ServerboundReceiverDisconnectPayload::userPos,
                    ServerboundReceiverDisconnectPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
