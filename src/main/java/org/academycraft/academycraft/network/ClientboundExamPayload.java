package org.academycraft.academycraft.network;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.contract.exam.ExamQuestion;

/**
 * Server -> player: the school exam screen.
 * <ul>
 *   <li>{@link #OFFER} / {@link #OFFER_BLOCKED}: intro page ({@code info} = rank, fee, rules or the refusal reason);
 *   only {@link #OFFER} shows a Start button.</li>
 *   <li>{@link #EXAM}: the questions (no answers).</li>
 *   <li>{@link #RESULT}: {@code info} = score / verdict, plus the questions, the right answers and the player's own
 *   ({@code -1} = left blank) for review.</li>
 * </ul>
 */
public record ClientboundExamPayload(int stage, Component title, List<Component> info, List<ExamQuestion> questions,
                                     List<Integer> correct, List<Integer> given) implements CustomPacketPayload {

    public static final int OFFER = 0, EXAM = 1, RESULT = 2, OFFER_BLOCKED = 3;
    /** Flag OR-ed onto an OFFER / OFFER_BLOCKED stage: other exams are available ("Other exam" button). */
    public static final int MORE = 16;

    public static final Type<ClientboundExamPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "exam"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundExamPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClientboundExamPayload::stage,
            ComponentSerialization.TRUSTED_STREAM_CODEC, ClientboundExamPayload::title,
            ComponentSerialization.TRUSTED_STREAM_CODEC.apply(ByteBufCodecs.list(32)), ClientboundExamPayload::info,
            ExamQuestion.STREAM_CODEC.apply(ByteBufCodecs.list(32)), ClientboundExamPayload::questions,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(32)), ClientboundExamPayload::correct,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(32)), ClientboundExamPayload::given,
            ClientboundExamPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
