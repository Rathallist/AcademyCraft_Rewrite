package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Client → server: the Frequency Transmitter app's password-gated variant of linking a
 * receiver/generator to a Node (mirrors {@code FreqTransmitterUI.StateDoNodeLink}, which links
 * only after a separate node-password check). Deliberately a distinct payload from {@link
 * ServerboundReceiverConnectPayload} rather than adding a password field there — that payload's
 * passwordless design is this port's own deliberate mirror of {@code GuiMetalFormer.scala}'s
 * in-menu convenience link (see {@code client.screen.WirelessPageWidget}'s class doc), a separate
 * real behavior in the original that this shouldn't collapse into.
 */
public record ServerboundFreqLinkUserPayload(BlockPos userPos, BlockPos nodePos, String password) implements CustomPacketPayload {

    public static final Type<ServerboundFreqLinkUserPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "freq_link_user"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundFreqLinkUserPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ServerboundFreqLinkUserPayload::userPos,
            BlockPos.STREAM_CODEC, ServerboundFreqLinkUserPayload::nodePos,
            ByteBufCodecs.STRING_UTF8, ServerboundFreqLinkUserPayload::password,
            ServerboundFreqLinkUserPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
