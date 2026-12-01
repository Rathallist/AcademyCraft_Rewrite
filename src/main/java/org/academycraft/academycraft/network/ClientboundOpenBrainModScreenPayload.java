package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Server -> client: open the Brain Modding tuning screen (sneak + Brain Modding key). */
public record ClientboundOpenBrainModScreenPayload() implements CustomPacketPayload {

    public static final ClientboundOpenBrainModScreenPayload INSTANCE = new ClientboundOpenBrainModScreenPayload();

    public static final Type<ClientboundOpenBrainModScreenPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "open_brain_mod_screen"));

    public static final StreamCodec<ByteBuf, ClientboundOpenBrainModScreenPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
