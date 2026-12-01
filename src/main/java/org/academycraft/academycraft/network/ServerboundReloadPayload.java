package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Player -> server: Reload key pressed (reloads the gun in the main hand from a magazine; re-validated). */
public record ServerboundReloadPayload() implements CustomPacketPayload {

    public static final Type<ServerboundReloadPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "reload"));
    public static final StreamCodec<ByteBuf, ServerboundReloadPayload> STREAM_CODEC = StreamCodec.unit(new ServerboundReloadPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
