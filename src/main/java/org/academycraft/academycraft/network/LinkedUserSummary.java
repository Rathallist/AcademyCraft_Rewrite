package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * A device linked to a Node — either a generator feeding it energy or a receiver drawing from it.
 * Shown in the Node's own screen, which is the primary way a player checks/manages what's
 * actually connected (linking itself still happens at the device, e.g. right-clicking a Cat
 * Engine — see {@code energy.WirelessHelper#toggleLink}).
 */
public record LinkedUserSummary(BlockPos pos, boolean generator) {

    public static final StreamCodec<RegistryFriendlyByteBuf, LinkedUserSummary> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, LinkedUserSummary::pos,
            ByteBufCodecs.BOOL, LinkedUserSummary::generator,
            LinkedUserSummary::new
    );
}
