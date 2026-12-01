package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Player -> server: surgery at surgeon {@code entityId}. {@code action}: SurgeryService.INSTALL_OWN / BUY_INSTALL
 * ({@code index} = Implant ordinal) or REMOVE ({@code index} = ImplantSlot ordinal). Re-validated server side.
 */
public record ServerboundSurgeryActionPayload(int entityId, int action, int index) implements CustomPacketPayload {

    public static final Type<ServerboundSurgeryActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "surgery_action"));

    public static final StreamCodec<ByteBuf, ServerboundSurgeryActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ServerboundSurgeryActionPayload::entityId,
            ByteBufCodecs.VAR_INT, ServerboundSurgeryActionPayload::action,
            ByteBufCodecs.VAR_INT, ServerboundSurgeryActionPayload::index,
            ServerboundSurgeryActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
