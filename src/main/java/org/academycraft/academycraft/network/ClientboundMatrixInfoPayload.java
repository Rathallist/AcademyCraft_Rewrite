package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Server → client: current Matrix state, sent in reply to a request or after a successful init.
 * {@code load} mirrors {@code GuiMatrix2}'s {@code histCapacity(() => data.load, capacity)} -- the
 * count of Nodes currently linked to this Matrix, not the Matrix's own capacity.
 */
public record ClientboundMatrixInfoPayload(BlockPos pos, boolean hasNetwork, String ssid, String password,
                                            boolean canEdit, int load, String owner) implements CustomPacketPayload {

    public static final Type<ClientboundMatrixInfoPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "matrix_info"));

    // StreamCodec.composite tops out at 6 fields -- hasNetwork/canEdit are packed into one byte's
    // low two bits to stay under that limit rather than splitting this into a nested record.
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundMatrixInfoPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ClientboundMatrixInfoPayload::pos,
            ByteBufCodecs.STRING_UTF8, ClientboundMatrixInfoPayload::ssid,
            ByteBufCodecs.STRING_UTF8, ClientboundMatrixInfoPayload::password,
            ByteBufCodecs.STRING_UTF8, ClientboundMatrixInfoPayload::owner,
            ByteBufCodecs.VAR_INT, ClientboundMatrixInfoPayload::load,
            ByteBufCodecs.BYTE, (ClientboundMatrixInfoPayload p) -> (byte) ((p.hasNetwork() ? 1 : 0) | (p.canEdit() ? 2 : 0)),
            (pos, ssid, password, owner, load, flags) ->
                    new ClientboundMatrixInfoPayload(pos, (flags & 1) != 0, ssid, password, (flags & 2) != 0, load, owner)
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
