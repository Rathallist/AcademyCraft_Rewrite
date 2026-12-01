package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * A nearby Node's public info, as shown in a receiver's (Metal Former, etc.) "connect" list.
 * Unlike {@link MatrixSummary}, Nodes have no SSID/password -- receivers link directly, matching
 * the existing Cat Engine/Ability Developer auto-link precedent ({@code WirelessHelper#toggleLink}).
 * {@code name} is the Node's own user-settable {@code NodeBlockEntity#getNodeName()} (defaults to
 * "Unnamed") -- the row list used to fall back to the raw position since this field didn't exist.
 */
public record NodeSummary(BlockPos pos, String name, boolean full) {

    public static final StreamCodec<RegistryFriendlyByteBuf, NodeSummary> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, NodeSummary::pos,
            ByteBufCodecs.STRING_UTF8, NodeSummary::name,
            ByteBufCodecs.BOOL, NodeSummary::full,
            NodeSummary::new
    );
}
