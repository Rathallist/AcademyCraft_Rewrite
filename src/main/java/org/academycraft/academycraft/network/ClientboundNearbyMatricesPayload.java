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

/**
 * Server → client: full status of a Node — its linked generators/receivers (the main thing the
 * screen shows), nearby Matrices it could optionally join and its current Matrix link, and its
 * live {@link NodeStats} (energy/capacity) for the screen's dynamic bar graph. Re-sent
 * periodically while the screen is open (see {@code NodeScreen#tick}), matching the original's own
 * {@code GuiNode.scala} 2-second poll cadence rather than a true per-tick push.
 */
public record ClientboundNearbyMatricesPayload(BlockPos nodePos, NodeLinkInfo link,
                                                List<MatrixSummary> matrices,
                                                List<LinkedUserSummary> linkedUsers,
                                                NodeStats stats,
                                                NodeIdentity identity) implements CustomPacketPayload {

    public static final Type<ClientboundNearbyMatricesPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "nearby_matrices"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundNearbyMatricesPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ClientboundNearbyMatricesPayload::nodePos,
            NodeLinkInfo.STREAM_CODEC, ClientboundNearbyMatricesPayload::link,
            ByteBufCodecs.collection(ArrayList::new, MatrixSummary.STREAM_CODEC), ClientboundNearbyMatricesPayload::matrices,
            ByteBufCodecs.collection(ArrayList::new, LinkedUserSummary.STREAM_CODEC), ClientboundNearbyMatricesPayload::linkedUsers,
            NodeStats.STREAM_CODEC, ClientboundNearbyMatricesPayload::stats,
            NodeIdentity.STREAM_CODEC, ClientboundNearbyMatricesPayload::identity,
            ClientboundNearbyMatricesPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    // Convenience accessors so call sites don't need to reach through link.linked()/link.linkedMatrixPos().
    public boolean linked() {
        return link.linked();
    }

    public BlockPos linkedMatrixPos() {
        return link.linkedMatrixPos();
    }
}
