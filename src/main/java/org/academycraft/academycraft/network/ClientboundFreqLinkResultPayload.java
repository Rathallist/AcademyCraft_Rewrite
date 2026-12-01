package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Server → client: reply to {@link ServerboundFreqLinkUserPayload}, whether the link succeeded. */
public record ClientboundFreqLinkResultPayload(boolean success, BlockPos userPos, BlockPos nodePos) implements CustomPacketPayload {

    public static final Type<ClientboundFreqLinkResultPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "freq_link_result"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundFreqLinkResultPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, ClientboundFreqLinkResultPayload::success,
            BlockPos.STREAM_CODEC, ClientboundFreqLinkResultPayload::userPos,
            BlockPos.STREAM_CODEC, ClientboundFreqLinkResultPayload::nodePos,
            ClientboundFreqLinkResultPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
