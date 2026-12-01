package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Client → server: unlink a specific generator/receiver from a Node, from the Node's own screen. */
public record ServerboundNodeUnlinkUserPayload(BlockPos nodePos, BlockPos userPos) implements CustomPacketPayload {

    public static final Type<ServerboundNodeUnlinkUserPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "node_unlink_user"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundNodeUnlinkUserPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, ServerboundNodeUnlinkUserPayload::nodePos,
                    BlockPos.STREAM_CODEC, ServerboundNodeUnlinkUserPayload::userPos,
                    ServerboundNodeUnlinkUserPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
