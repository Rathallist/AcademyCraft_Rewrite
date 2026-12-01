package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Client -> server: link a receiver (Metal Former, etc.) to a Node -- no password, unlike Node/Matrix. */
public record ServerboundReceiverConnectPayload(BlockPos userPos, BlockPos nodePos) implements CustomPacketPayload {

    public static final Type<ServerboundReceiverConnectPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "receiver_connect"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundReceiverConnectPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ServerboundReceiverConnectPayload::userPos,
            BlockPos.STREAM_CODEC, ServerboundReceiverConnectPayload::nodePos,
            ServerboundReceiverConnectPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
