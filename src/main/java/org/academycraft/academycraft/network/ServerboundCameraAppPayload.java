package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Player -> server: Cameras app -- {@link #LIST} refresh, {@link #VIEW} / {@link #UNLINK} / {@link #RENAME} (to
 * {@code name}) link {@code index}, {@link #LEAVE} the view.
 */
public record ServerboundCameraAppPayload(int action, int index, String name) implements CustomPacketPayload {

    public static final int LIST = 1, VIEW = 2, UNLINK = 3, LEAVE = 4, RENAME = 5;

    public ServerboundCameraAppPayload(int action, int index) {
        this(action, index, "");
    }

    public static final Type<ServerboundCameraAppPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "camera_app"));

    public static final StreamCodec<ByteBuf, ServerboundCameraAppPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ServerboundCameraAppPayload::action,
            ByteBufCodecs.VAR_INT, ServerboundCameraAppPayload::index,
            ByteBufCodecs.stringUtf8(128), ServerboundCameraAppPayload::name,
            ServerboundCameraAppPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
