package org.academycraft.academycraft.network;

import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;

/**
 * Player -> server: exam screen action ({@link #START} pays the fee and gets the questions, {@link #SUBMIT} hands in
 * {@code answers} (one per question, -1 = blank), {@link #CANCEL} closes the intro / forfeits a started exam).
 * Re-validated in SchoolService.
 */
public record ServerboundExamActionPayload(int action, List<Integer> answers) implements CustomPacketPayload {

    public static final int START = 1, SUBMIT = 2, CANCEL = 3, NEXT = 4;

    public static final Type<ServerboundExamActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "exam_action"));

    public static final StreamCodec<ByteBuf, ServerboundExamActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ServerboundExamActionPayload::action,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(32)), ServerboundExamActionPayload::answers,
            ServerboundExamActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
