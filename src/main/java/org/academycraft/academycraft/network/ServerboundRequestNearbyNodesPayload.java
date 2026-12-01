package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Client -> server: "list the Nodes within range of this receiver, and tell me my current link." */
public record ServerboundRequestNearbyNodesPayload(BlockPos userPos) implements CustomPacketPayload {

    public static final Type<ServerboundRequestNearbyNodesPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "request_nearby_nodes"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundRequestNearbyNodesPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, ServerboundRequestNearbyNodesPayload::userPos,
                    ServerboundRequestNearbyNodesPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
