package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/** Player -> server: Tactile Telekinesis super jump (charge 0..1) or dash happened client-side; pay for it. */
public record ServerboundVecTactilePayload(boolean superJump, float charge) implements CustomPacketPayload {

    public static final Type<ServerboundVecTactilePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "vec_tactile"));
    public static final StreamCodec<ByteBuf, ServerboundVecTactilePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, ServerboundVecTactilePayload::superJump,
            ByteBufCodecs.FLOAT, ServerboundVecTactilePayload::charge,
            ServerboundVecTactilePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
