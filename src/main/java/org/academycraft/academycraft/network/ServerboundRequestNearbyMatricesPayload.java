package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Client → server: "list the Matrices within this Node's range, and tell me my current link." */
public record ServerboundRequestNearbyMatricesPayload(BlockPos nodePos) implements CustomPacketPayload {

    public static final Type<ServerboundRequestNearbyMatricesPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "request_nearby_matrices"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundRequestNearbyMatricesPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, ServerboundRequestNearbyMatricesPayload::nodePos,
                    ServerboundRequestNearbyMatricesPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
