package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Whether this Node is currently linked to a Matrix, and which one -- bundled into its own small
 * record so the outer {@link ClientboundNearbyMatricesPayload} doesn't exceed {@link
 * StreamCodec#composite}'s 6-field limit. {@code linkedMatrixPos} is {@link BlockPos#ZERO} when
 * {@code linked} is false, same placeholder convention used elsewhere in this project.
 */
public record NodeLinkInfo(boolean linked, BlockPos linkedMatrixPos) {

    public static final StreamCodec<RegistryFriendlyByteBuf, NodeLinkInfo> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, NodeLinkInfo::linked,
            BlockPos.STREAM_CODEC, NodeLinkInfo::linkedMatrixPos,
            NodeLinkInfo::new
    );
}
