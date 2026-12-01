package org.academycraft.academycraft.contract.exam;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import org.academycraft.academycraft.Academycraft;

/**
 * School exam question bank: every JSON file in {@code data/<namespace>/exam_questions/} (datapacks can add more,
 * {@code /reload} picks up edits). File format:
 * <pre>
 * { "questions": [
 *     { "topic": "theorem", "difficulty": 2, "question": "...", "answers": ["CORRECT", "wrong", "wrong", "wrong"] }
 * ] }
 * </pre>
 * The FIRST answer is the correct one (shuffled when the exam is built); 2-6 answers; difficulty 1 (rank D exam) to 5
 * (rank S exam). Topics are free text shown as a tag (theorem, math, science, culture, history, ...).
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class QuestionBank extends SimpleJsonResourceReloadListener {

    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static final Gson GSON = new Gson();
    private static volatile List<ExamQuestion.Template> questions = List.of();

    private QuestionBank() {
        super(GSON, "exam_questions");
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new QuestionBank());
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        List<ExamQuestion.Template> all = new ArrayList<>();
        files.forEach((id, json) -> {
            try {
                JsonArray arr = GsonHelper.getAsJsonArray(json.getAsJsonObject(), "questions");
                for (JsonElement e : arr) {
                    JsonObject q = e.getAsJsonObject();
                    List<String> answers = new ArrayList<>();
                    for (JsonElement a : GsonHelper.getAsJsonArray(q, "answers")) {
                        answers.add(a.getAsString());
                    }
                    if (answers.size() < 2 || answers.size() > 6 || new HashSet<>(answers).size() != answers.size()) {
                        LOGGER.warn("Exam question in {} skipped (needs 2-6 distinct answers): {}", id, q);
                        continue;
                    }
                    int diff = Math.max(1, Math.min(5, GsonHelper.getAsInt(q, "difficulty", 1)));
                    all.add(new ExamQuestion.Template(GsonHelper.getAsString(q, "topic", "general"), diff,
                            GsonHelper.getAsString(q, "question"), List.copyOf(answers)));
                }
            } catch (RuntimeException ex) {
                LOGGER.error("Bad exam question file {}: {}", id, ex.getMessage());
            }
        });
        questions = List.copyOf(all);
        LOGGER.info("Loaded {} school exam questions", all.size());
    }

    public static int size() {
        return questions.size();
    }

    /**
     * {@code count} distinct questions for an exam of {@code difficulty}: about 2/3 at that difficulty, the rest one
     * level below; falls back to the nearest difficulties when the bank is short.
     */
    public static List<ExamQuestion.Template> pick(int difficulty, int count, RandomSource random) {
        List<ExamQuestion.Template> pool = questions;
        List<ExamQuestion.Template> out = new ArrayList<>();
        Set<ExamQuestion.Template> used = new HashSet<>();
        int atLevel = difficulty <= 1 ? count : Math.round(count * 2f / 3f);
        take(pool, difficulty, atLevel, random, out, used);
        take(pool, difficulty - 1, count - out.size(), random, out, used);
        // Short bank: widen to any difficulty, nearest first.
        for (int d = 1; d <= 4 && out.size() < count; d++) {
            take(pool, difficulty - 1 - d, count - out.size(), random, out, used);
            take(pool, difficulty + d, count - out.size(), random, out, used);
        }
        return out;
    }

    private static void take(List<ExamQuestion.Template> pool, int difficulty, int n, RandomSource random,
                             List<ExamQuestion.Template> out, Set<ExamQuestion.Template> used) {
        if (n <= 0 || difficulty < 1 || difficulty > 5) {
            return;
        }
        List<ExamQuestion.Template> c = new ArrayList<>();
        for (ExamQuestion.Template t : pool) {
            if (t.difficulty() == difficulty && !used.contains(t)) {
                c.add(t);
            }
        }
        java.util.Collections.shuffle(c, new java.util.Random(random.nextLong()));
        for (int i = 0; i < n && i < c.size(); i++) {
            out.add(c.get(i));
            used.add(c.get(i));
        }
    }
}
