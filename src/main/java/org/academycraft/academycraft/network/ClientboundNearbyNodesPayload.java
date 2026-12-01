package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

import java.util.ArrayList;
import java.util.List;

/** Server -> client: a receiver's current Node link plus nearby candidate Nodes it could join. */
public record ClientboundNearbyNodesPayload(BlockPos userPos, boolean linked, BlockPos linkedNodePos,
                                             List<NodeSummary> nodes) implements CustomPacketPayload {

    public static final Type<ClientboundNearbyNodesPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "nearby_nodes"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundNearbyNodesPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ClientboundNearbyNodesPayload::userPos,
            ByteBufCodecs.BOOL, ClientboundNearbyNodesPayload::linked,
            BlockPos.STREAM_CODEC, ClientboundNearbyNodesPayload::linkedNodePos,
            ByteBufCodecs.collection(ArrayList::new, NodeSummary.STREAM_CODEC), ClientboundNearbyNodesPayload::nodes,
            ClientboundNearbyNodesPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
