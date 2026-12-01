package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Player -> server: Magnetic Movement's CLIENT-decided face changed (StarMiner model: the client decides, the server
 * validates). {@code face} = Direction ordinal or -1 (normal gravity); {@code x,y,z} = the client's new feet anchor
 * after re-anchoring, so the server's rotated hitbox matches immediately (no rubber-banding).
 */
public record ServerboundWallFacePayload(int face, double x, double y, double z) implements CustomPacketPayload {

    public static final Type<ServerboundWallFacePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "wall_face"));
    public static final StreamCodec<ByteBuf, ServerboundWallFacePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ServerboundWallFacePayload::face,
            ByteBufCodecs.DOUBLE, ServerboundWallFacePayload::x,
            ByteBufCodecs.DOUBLE, ServerboundWallFacePayload::y,
            ByteBufCodecs.DOUBLE, ServerboundWallFacePayload::z,
            ServerboundWallFacePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
