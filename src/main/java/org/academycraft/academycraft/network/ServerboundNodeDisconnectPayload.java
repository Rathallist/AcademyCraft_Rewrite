package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Client → server: unlink a Node from its current Matrix. */
public record ServerboundNodeDisconnectPayload(BlockPos nodePos) implements CustomPacketPayload {

    public static final Type<ServerboundNodeDisconnectPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "node_disconnect"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundNodeDisconnectPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, ServerboundNodeDisconnectPayload::nodePos,
                    ServerboundNodeDisconnectPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
