package org.academycraft.academycraft.contract.exam;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.RandomSource;

/**
 * One multiple-choice question as the player sees it: topic tag, text and the (already shuffled) answers. Which
 * answer is right never leaves the server until the exam is handed in ({@link ExamSession}).
 */
public record ExamQuestion(String topic, String text, List<String> options) {

    public static final StreamCodec<ByteBuf, ExamQuestion> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(32), ExamQuestion::topic,
            ByteBufCodecs.stringUtf8(1024), ExamQuestion::text,
            ByteBufCodecs.stringUtf8(256).apply(ByteBufCodecs.list(6)), ExamQuestion::options,
            ExamQuestion::new);

    /**
     * A question template: {@code answers.get(0)} is the correct one. {@link #shuffled} turns it into what the player
     * sees plus the index of the correct answer.
     */
    public record Template(String topic, int difficulty, String text, List<String> answers) {

        public Shuffled shuffled(RandomSource random) {
            List<Integer> order = new ArrayList<>();
            for (int i = 0; i < answers.size(); i++) {
                order.add(i);
            }
            Collections.shuffle(order, new java.util.Random(random.nextLong()));
            List<String> opts = new ArrayList<>();
            int correct = 0;
            for (int k = 0; k < order.size(); k++) {
                opts.add(answers.get(order.get(k)));
                if (order.get(k) == 0) {
                    correct = k;
                }
            }
            return new Shuffled(new ExamQuestion(topic, text, List.copyOf(opts)), correct);
        }
    }

    public record Shuffled(ExamQuestion question, int correct) {
    }
}
