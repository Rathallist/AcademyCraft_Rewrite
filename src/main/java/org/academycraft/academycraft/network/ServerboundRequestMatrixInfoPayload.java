package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Client → server: "send me the current state of the Matrix at (or belonging to) pos." */
public record ServerboundRequestMatrixInfoPayload(BlockPos pos) implements CustomPacketPayload {

    public static final Type<ServerboundRequestMatrixInfoPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "request_matrix_info"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundRequestMatrixInfoPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, ServerboundRequestMatrixInfoPayload::pos,
                    ServerboundRequestMatrixInfoPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
