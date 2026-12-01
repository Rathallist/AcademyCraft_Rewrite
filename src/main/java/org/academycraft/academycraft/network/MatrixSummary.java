package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** A nearby Matrix's public info, as shown in a Node's "connect" list. */
public record MatrixSummary(BlockPos pos, String ssid, boolean encrypted) {

    public static final StreamCodec<RegistryFriendlyByteBuf, MatrixSummary> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, MatrixSummary::pos,
            ByteBufCodecs.STRING_UTF8, MatrixSummary::ssid,
            ByteBufCodecs.BOOL, MatrixSummary::encrypted,
            MatrixSummary::new
    );
}
