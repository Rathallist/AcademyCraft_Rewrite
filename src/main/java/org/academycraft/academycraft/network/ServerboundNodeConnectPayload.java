package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Client → server: attempt to link a Node to a Matrix (mirrors {@code LinkNodeEvent}). */
public record ServerboundNodeConnectPayload(BlockPos nodePos, BlockPos matrixPos, String password) implements CustomPacketPayload {

    public static final Type<ServerboundNodeConnectPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "node_connect"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundNodeConnectPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ServerboundNodeConnectPayload::nodePos,
            BlockPos.STREAM_CODEC, ServerboundNodeConnectPayload::matrixPos,
            ByteBufCodecs.STRING_UTF8, ServerboundNodeConnectPayload::password,
            ServerboundNodeConnectPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
