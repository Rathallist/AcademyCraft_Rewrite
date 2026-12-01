package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * The live numbers behind a Node's dynamic energy/capacity bar graph (see
 * {@code client.screen.NodeScreen}) — bundled into its own small record so the outer
 * {@link ClientboundNearbyMatricesPayload} doesn't exceed {@link StreamCodec#composite}'s 6-field
 * limit. {@code range} travels here too now that it's per-{@code NodeTier} rather than a compile-
 * time constant — the screen has no other way to learn the specific Node's own range.
 */
public record NodeStats(double energy, double maxEnergy, int linkedUserCount, int userCapacity, int range) {

    public static final StreamCodec<RegistryFriendlyByteBuf, NodeStats> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, NodeStats::energy,
            ByteBufCodecs.DOUBLE, NodeStats::maxEnergy,
            ByteBufCodecs.VAR_INT, NodeStats::linkedUserCount,
            ByteBufCodecs.VAR_INT, NodeStats::userCapacity,
            ByteBufCodecs.VAR_INT, NodeStats::range,
            NodeStats::new
    );
}
