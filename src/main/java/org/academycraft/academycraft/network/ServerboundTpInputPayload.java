package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Player -> server: Teleporter skill input that isn't an ability key. {@link #SCROLL}: Penetrate Teleport's mouse
 * wheel ({@code value} = +1 further / -1 closer); {@link #FLASH}: Flashing blink in direction {@code value}
 * (FlashingSkill.DIR_*). {@code text}: unused for now.
 * Everything is re-validated server side.
 */
public record ServerboundTpInputPayload(int kind, int value, String text) implements CustomPacketPayload {

    /** ASPORT_VIEW: camera being viewed ({@code value} = entity id, -1 = left the view); ASPORT_MAP: map click
     *  ({@code value} = hand * 16384 + u * 128 + v). */
    public static final int SCROLL = 1, FLASH = 2, ASPORT_VIEW = 4, ASPORT_MAP = 5;
    /** Asport aimed spot, {@code text} = "x;y;z" (feet), empty = nothing valid. */
    public static final int ASPORT_TARGET = 6;

    public static final Type<ServerboundTpInputPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "tp_input"));

    public static final StreamCodec<ByteBuf, ServerboundTpInputPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ServerboundTpInputPayload::kind,
            ByteBufCodecs.VAR_INT, ServerboundTpInputPayload::value,
            ByteBufCodecs.stringUtf8(256), ServerboundTpInputPayload::text,
            ServerboundTpInputPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
