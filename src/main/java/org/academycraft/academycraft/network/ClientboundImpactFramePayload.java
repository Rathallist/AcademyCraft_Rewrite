package org.academycraft.academycraft.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Server -> players near a Kinetic Earth strike: play the anime "impact frame" overlay ({@code client.ImpactFrameClient}). */
public record ClientboundImpactFramePayload(double x, double y, double z) implements CustomPacketPayload {

    public static final Type<ClientboundImpactFramePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "impact_frame"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundImpactFramePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, ClientboundImpactFramePayload::x,
            ByteBufCodecs.DOUBLE, ClientboundImpactFramePayload::y,
            ByteBufCodecs.DOUBLE, ClientboundImpactFramePayload::z,
            ClientboundImpactFramePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
