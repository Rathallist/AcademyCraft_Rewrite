package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Player -> server: answer {@code option} in desk clerk {@code entityId}'s dialog (re-validated in DeskService). */
public record ServerboundDeskActionPayload(int entityId, int option) implements CustomPacketPayload {

    public static final Type<ServerboundDeskActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "desk_action"));

    public static final StreamCodec<ByteBuf, ServerboundDeskActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ServerboundDeskActionPayload::entityId,
            ByteBufCodecs.VAR_INT, ServerboundDeskActionPayload::option,
            ServerboundDeskActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
