package org.academycraft.academycraft.contract;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.Category;
import org.academycraft.academycraft.ability.CategoryManager;
import org.academycraft.academycraft.ability.LearningHelper;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.city.CityZones;
import org.academycraft.academycraft.contract.exam.ExamQuestion;
import org.academycraft.academycraft.contract.exam.MathQuestions;
import org.academycraft.academycraft.contract.exam.QuestionBank;
import org.academycraft.academycraft.network.ClientboundExamPayload;
import org.academycraft.academycraft.network.ServerboundExamActionPayload;
import org.academycraft.academycraft.worldgen.CityLotPiece;

/**
 * School exams and theory courses (user design 2026-12-01). An enrolled student takes the exam for their next
 * ACADEMIC rank (D..S, {@link SchoolData}) at their school's reception clerk or at a classroom blackboard of their
 * school; every attempt costs a credits fee (no cooldown). The exam is a multiple-choice test: {@link #QUESTIONS}
 * questions -- {@link #MATH_QUESTIONS} generated math + the rest from the JSON bank (theorems, science, culture) at
 * the rank's difficulty -- and {@link #PASS} right answers pass. Passing raises the rank, which unlocks that rank's
 * {@link Course}; course boosts apply while enrolled at that school.
 * <p>Sessions live only on the server (correct answers never reach the client before hand-in); closing the screen
 * mid-exam forfeits it, logging out drops it.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class SchoolService {

    public static final int QUESTIONS = 10, MATH_QUESTIONS = 3, PASS = 7;
    /** Fee per attempt, by the rank the exam awards (missions pay ~100-500 credits). */
    private static final int[] FEES = {100, 250, 500, 1000, 2000};
    /** The player must stay near where the exam was offered (clerk / blackboard). */
    private static final double REACH_SQ = 12 * 12;
    /** A started exam expires after 30 minutes. */
    private static final long TIME_LIMIT = 20 * 60 * 30;

    /**
     * One exam a student can take: the next ACADEMIC RANK ({@code rank}) or an ability COURSE ({@code course}: a skill
     * flagged Skill#isSchoolCourse, e.g. the Teleporter Theory path) whose ability level + prerequisites are met.
     */
    public record Exam(@Nullable Rank rank, @Nullable Skill course) {

        public int level() {
            return rank != null ? rank.ordinal() + 1 : course.getLevel();
        }

        public int fee() {
            return FEES[level() - 1];
        }

        /** Letter stored in the exam history (a course exam records the letter of its level). */
        public Rank letter() {
            return rank != null ? rank : Rank.values()[level() - 1];
        }

        public Component title(Affiliation school) {
            return rank != null
                    ? Component.translatable("exam.academycraft.title", Component.translatable(school.langKey()), rank.name())
                    : Component.translatable("exam.academycraft.course_title", Component.translatable(school.langKey()),
                    Component.translatable(course.getTranslationKey()));
        }

        boolean same(Exam o) {
            return o != null && rank == o.rank && course == o.course;
        }
    }

    private static final class Session {
        final Affiliation school;
        final BlockPos origin;
        final ResourceKey<Level> dimension;
        final List<Exam> candidates;
        int index;
        List<ExamQuestion.Shuffled> questions = List.of();
        long expires;

        Session(Affiliation school, BlockPos origin, ResourceKey<Level> dimension, List<Exam> candidates) {
            this.school = school;
            this.origin = origin;
            this.dimension = dimension;
            this.candidates = candidates;
        }

        @Nullable
        Exam exam() {
            return candidates.isEmpty() ? null : candidates.get(index);
        }

        boolean started() {
            return !questions.isEmpty();
        }
    }

    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();

    private SchoolService() {
    }

    public static int fee(Rank target) {
        return FEES[target.ordinal()];
    }

    /** Fee of an ability course exam (by the skill's level, same scale as the rank exams). */
    public static int fee(Skill course) {
        return FEES[course.getLevel() - 1];
    }

    // ---- course bonuses (CpData through ImplantEffects) -------------------------------------------------------

    /** The academic rank whose courses are active: the one at the school the player is enrolled in, or null. */
    @Nullable
    public static Rank activeRank(net.minecraft.world.entity.player.Player player) {
        Affiliation school = player.getData(ModAttachments.AFFILIATION_DATA).primary();
        if (school == null || school.kind != Affiliation.Kind.SCHOOL) {
            return null;
        }
        return player.getData(ModAttachments.SCHOOL_DATA).rank(school);
    }

    public static List<Course> activeCourses(net.minecraft.world.entity.player.Player player) {
        Rank r = activeRank(player);
        List<Course> out = new ArrayList<>();
        if (r != null) {
            for (Course c : Course.values()) {
                if (r.atLeast(c.rank)) {
                    out.add(c);
                }
            }
        }
        return out;
    }

    public static float cpBonus(ServerPlayer player) {
        float f = 0;
        for (Course c : activeCourses(player)) {
            f += c.maxCp;
        }
        return f;
    }

    public static float overloadBonus(ServerPlayer player) {
        float f = 0;
        for (Course c : activeCourses(player)) {
            f += c.maxOverload;
        }
        return f;
    }

    public static float cpRegenMultiplier(ServerPlayer player) {
        float f = 1;
        for (Course c : activeCourses(player)) {
            f += c.cpRegen;
        }
        return f;
    }

    public static float overloadRecoveryMultiplier(ServerPlayer player) {
        float f = 1;
        for (Course c : activeCourses(player)) {
            f += c.overloadRecovery;
        }
        return f;
    }

    // ---- where exams are held ---------------------------------------------------------------------------------

    /** The school whose city lot contains {@code pos} (classroom blackboards), or null. */
    @Nullable
    public static Affiliation schoolAt(ServerLevel level, BlockPos pos) {
        StructureStart city = CityZones.workingCityAt(level, pos);
        if (city == null) {
            return null;
        }
        for (var piece : city.getPieces()) {
            if (piece instanceof CityLotPiece lot && piece.getBoundingBox().isInside(pos)) {
                Affiliation a = lot.labAffiliation();
                if (a != null && a.kind == Affiliation.Kind.SCHOOL) {
                    return a;
                }
            }
        }
        return null;
    }

    /** Classroom blackboard: the exam of the school the board stands in. */
    public static void offerAtBlackboard(ServerPlayer player, BlockPos pos) {
        Affiliation school = schoolAt(player.serverLevel(), pos);
        if (school == null) {
            player.displayClientMessage(Component.translatable("exam.academycraft.not_a_school").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        offer(player, school, pos);
    }

    /** Course list + current rank, for the reception clerk's dialog. */
    public static void courseLines(ServerPlayer player, Affiliation school, List<Component> lines) {
        Rank r = player.getData(ModAttachments.SCHOOL_DATA).rank(school);
        lines.add(Component.translatable("exam.academycraft.your_rank",
                r == null ? Component.translatable("exam.academycraft.no_rank") : Component.literal(r.name())).withStyle(ChatFormatting.AQUA));
        for (Course c : Course.values()) {
            boolean has = r != null && r.atLeast(c.rank);
            lines.add(Component.literal((has ? "✔ " : "✖ ") + c.rank.name() + "  ").withStyle(has ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY)
                    .append(Component.translatable(c.langKey()).withStyle(has ? ChatFormatting.WHITE : ChatFormatting.GRAY))
                    .append(Component.literal(" - ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable(c.descKey()).withStyle(ChatFormatting.GRAY)));
        }
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        Category cat = data.getCategory() == null ? null : CategoryManager.INSTANCE.get(data.getCategory());
        if (cat != null && cat.getSkills().stream().anyMatch(Skill::isSchoolCourse)) {
            lines.add(Component.translatable("exam.academycraft.ability_courses", Component.translatable(cat.getTranslationKey()))
                    .withStyle(ChatFormatting.AQUA));
            for (Skill sk : cat.getSkills()) {
                if (!sk.isSchoolCourse()) {
                    continue;
                }
                boolean has = data.isSkillLearned(sk.getId());
                boolean open = !has && LearningHelper.canLearn(data, sk);
                lines.add(Component.literal(has ? "✔ " : open ? "▶ " : "✖ ")
                        .withStyle(has ? ChatFormatting.GREEN : open ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY)
                        .append(Component.translatable(sk.getTranslationKey()).withStyle(has ? ChatFormatting.WHITE : ChatFormatting.GRAY))
                        .append(Component.literal(" - ").withStyle(ChatFormatting.DARK_GRAY))
                        .append(has ? Component.translatable("exam.academycraft.course_done")
                                : open ? Component.translatable("exam.academycraft.course_open", fee(sk))
                                : Component.translatable("exam.academycraft.course_locked", sk.getLevel())));
            }
        }
    }

    // ---- exam flow -------------------------------------------------------------------------------------------

    /** Every exam {@code player} may take at {@code school} now: the next academic rank, then open ability courses. */
    public static List<Exam> candidates(ServerPlayer player, Affiliation school) {
        List<Exam> out = new ArrayList<>();
        Rank next = player.getData(ModAttachments.SCHOOL_DATA).nextRank(school);
        if (next != null) {
            out.add(new Exam(next, null));
        }
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        Category cat = data.getCategory() == null ? null : CategoryManager.INSTANCE.get(data.getCategory());
        if (cat != null) {
            for (Skill sk : cat.getSkills()) {
                if (sk.isSchoolCourse() && LearningHelper.canLearn(data, sk)) {
                    out.add(new Exam(null, sk));
                }
            }
        }
        return out;
    }

    @Nullable
    private static Component refusal(ServerPlayer player, Affiliation school, @Nullable Exam exam) {
        if (player.getData(ModAttachments.AFFILIATION_DATA).primary() != school) {
            return Component.translatable("exam.academycraft.not_enrolled", Component.translatable(school.langKey()));
        }
        if (exam == null) {
            return Component.translatable("exam.academycraft.max_rank");
        }
        long credits = player.getData(ModAttachments.CONTRACT_DATA).credits();
        if (credits < exam.fee()) {
            return Component.translatable("exam.academycraft.no_credits", exam.fee(), credits);
        }
        if (QuestionBank.size() < QUESTIONS - MATH_QUESTIONS) {
            return Component.translatable("exam.academycraft.no_questions");
        }
        return null;
    }

    /** Shows the intro page of the first available exam (rank, fee, rules), or why none can be taken. Charges nothing. */
    public static void offer(ServerPlayer player, Affiliation school, BlockPos origin) {
        Session old = SESSIONS.remove(player.getUUID());
        if (old != null && old.started()) {
            forfeit(player, old);
        }
        if (player.getData(ModAttachments.AFFILIATION_DATA).primary() == school) {
            installApp(player);
        }
        Session s = new Session(school, origin.immutable(), player.level().dimension(), candidates(player, school));
        SESSIONS.put(player.getUUID(), s);
        sendOffer(player, s);
    }

    private static void sendOffer(ServerPlayer player, Session s) {
        Exam exam = s.exam();
        int more = s.candidates.size() > 1 ? ClientboundExamPayload.MORE : 0;
        Component title = exam == null ? Component.translatable("exam.academycraft.title", Component.translatable(s.school.langKey()), "-")
                : exam.title(s.school);
        List<Component> info = new ArrayList<>();
        Component no = refusal(player, s.school, exam);
        if (no != null) {
            info.add(no.copy().withStyle(ChatFormatting.RED));
            if (more == 0) {
                SESSIONS.remove(player.getUUID());
            }
            send(player, ClientboundExamPayload.OFFER_BLOCKED | more, title, info, List.of(), List.of(), List.of());
            return;
        }
        if (exam.rank() != null) {
            Course course = Course.values()[exam.rank().ordinal()];
            info.add(Component.translatable("exam.academycraft.intro", exam.rank().name()));
            info.add(Component.translatable("exam.academycraft.rules", QUESTIONS, PASS));
            info.add(Component.translatable("exam.academycraft.fee", exam.fee()).withStyle(ChatFormatting.GOLD));
            info.add(Component.translatable("exam.academycraft.unlocks", Component.translatable(course.langKey()),
                    Component.translatable(course.descKey())).withStyle(ChatFormatting.AQUA));
        } else {
            Component name = Component.translatable(exam.course().getTranslationKey());
            info.add(Component.translatable("exam.academycraft.course_intro", name));
            info.add(Component.translatable("exam.academycraft.rules", QUESTIONS, PASS));
            info.add(Component.translatable("exam.academycraft.fee", exam.fee()).withStyle(ChatFormatting.GOLD));
            info.add(Component.translatable("exam.academycraft.course_unlocks", name,
                    Component.translatable(exam.course().getDescriptionKey())).withStyle(ChatFormatting.AQUA));
        }
        info.add(Component.translatable("exam.academycraft.warning").withStyle(ChatFormatting.GRAY));
        send(player, ClientboundExamPayload.OFFER | more, title, info, List.of(), List.of(), List.of());
    }

    public static void act(ServerPlayer player, int action, List<Integer> answers) {
        Session s = SESSIONS.get(player.getUUID());
        if (s == null) {
            return;
        }
        switch (action) {
            case ServerboundExamActionPayload.START -> start(player, s);
            case ServerboundExamActionPayload.SUBMIT -> submit(player, s, answers);
            case ServerboundExamActionPayload.NEXT -> {
                if (!s.started() && s.candidates.size() > 1) {
                    s.index = (s.index + 1) % s.candidates.size();
                    sendOffer(player, s);
                }
            }
            case ServerboundExamActionPayload.CANCEL -> {
                SESSIONS.remove(player.getUUID());
                if (s.started()) {
                    forfeit(player, s);
                }
            }
            default -> {
            }
        }
    }

    private static boolean stillThere(ServerPlayer player, Session s) {
        return player.level().dimension() == s.dimension
                && player.distanceToSqr(s.origin.getX() + 0.5, s.origin.getY() + 0.5, s.origin.getZ() + 0.5) <= REACH_SQ
                && player.getData(ModAttachments.AFFILIATION_DATA).primary() == s.school;
    }

    private static void start(ServerPlayer player, Session s) {
        Exam exam = s.exam();
        if (s.started() || exam == null) {
            return;
        }
        Component no = refusal(player, s.school, exam);
        if (no == null && candidates(player, s.school).stream().noneMatch(exam::same)) {
            no = Component.translatable("exam.academycraft.not_available"); // changed meanwhile (learned, admin command)
        }
        if (no == null && !stillThere(player, s)) {
            no = Component.translatable("exam.academycraft.too_far");
        }
        if (no != null) {
            SESSIONS.remove(player.getUUID());
            send(player, ClientboundExamPayload.OFFER_BLOCKED, exam.title(s.school),
                    List.of(no.copy().withStyle(ChatFormatting.RED)), List.of(), List.of(), List.of());
            return;
        }
        ContractData contract = player.getData(ModAttachments.CONTRACT_DATA);
        contract.addCredits(-exam.fee(), "bank.academycraft.tx.exam", s.school.langKey(), player.level().getGameTime());
        player.syncData(ModAttachments.CONTRACT_DATA);

        var random = player.getRandom();
        int difficulty = exam.level();
        List<ExamQuestion.Template> templates = new ArrayList<>(QuestionBank.pick(difficulty, QUESTIONS - MATH_QUESTIONS, random));
        while (templates.size() < QUESTIONS) {
            templates.add(MathQuestions.generate(difficulty, random));
        }
        java.util.Collections.shuffle(templates, new java.util.Random(random.nextLong()));
        List<ExamQuestion.Shuffled> qs = new ArrayList<>();
        List<ExamQuestion> view = new ArrayList<>();
        for (ExamQuestion.Template t : templates) {
            ExamQuestion.Shuffled sh = t.shuffled(random);
            qs.add(sh);
            view.add(sh.question());
        }
        s.questions = List.copyOf(qs);
        s.expires = player.level().getGameTime() + TIME_LIMIT;
        send(player, ClientboundExamPayload.EXAM, exam.title(s.school), List.of(), view, List.of(), List.of());
    }

    private static void submit(ServerPlayer player, Session s, List<Integer> answers) {
        Exam exam = s.exam();
        if (!s.started() || exam == null) {
            return;
        }
        SESSIONS.remove(player.getUUID());
        if (player.level().getGameTime() > s.expires) {
            player.displayClientMessage(Component.translatable("exam.academycraft.expired").withStyle(ChatFormatting.RED), false);
            forfeit(player, s);
            return;
        }
        if (!stillThere(player, s)) {
            player.displayClientMessage(Component.translatable("exam.academycraft.too_far").withStyle(ChatFormatting.RED), false);
            forfeit(player, s);
            return;
        }
        int score = 0;
        List<Integer> correct = new ArrayList<>();
        List<Integer> given = new ArrayList<>();
        List<ExamQuestion> view = new ArrayList<>();
        for (int i = 0; i < s.questions.size(); i++) {
            ExamQuestion.Shuffled q = s.questions.get(i);
            int a = i < answers.size() ? answers.get(i) : -1;
            if (a < 0 || a >= q.question().options().size()) {
                a = -1;
            }
            if (a == q.correct()) {
                score++;
            }
            correct.add(q.correct());
            given.add(a);
            view.add(q.question());
        }
        boolean passed = score >= PASS;
        record(player, s, exam, score, passed);
        List<Component> info = new ArrayList<>();
        info.add(Component.translatable("exam.academycraft.score", score, s.questions.size(), PASS));
        Component school = Component.translatable(s.school.langKey());
        if (passed && exam.rank() != null) {
            SchoolData data = player.getData(ModAttachments.SCHOOL_DATA);
            data.setRank(s.school, exam.rank());
            player.syncData(ModAttachments.SCHOOL_DATA);
            player.getData(ModAttachments.CP_DATA).requestBonusRefresh();
            Course course = Course.values()[exam.rank().ordinal()];
            info.add(Component.translatable("exam.academycraft.passed", exam.rank().name()).withStyle(ChatFormatting.GREEN));
            info.add(Component.translatable("exam.academycraft.course_unlocked", Component.translatable(course.langKey()),
                    Component.translatable(course.descKey())).withStyle(ChatFormatting.AQUA));
            player.displayClientMessage(Component.translatable("exam.academycraft.passed_chat", school, exam.rank().name(),
                    Component.translatable(course.langKey())).withStyle(ChatFormatting.GREEN), false);
        } else if (passed) {
            AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
            data.learnSkill(exam.course());
            player.syncData(ModAttachments.ABILITY_DATA);
            Component name = Component.translatable(exam.course().getTranslationKey());
            info.add(Component.translatable("exam.academycraft.course_passed", name).withStyle(ChatFormatting.GREEN));
            player.displayClientMessage(Component.translatable("exam.academycraft.course_passed_chat", school, name)
                    .withStyle(ChatFormatting.GREEN), false);
        } else {
            info.add(Component.translatable("exam.academycraft.failed").withStyle(ChatFormatting.RED));
            player.displayClientMessage(Component.translatable("exam.academycraft.failed_chat", school, score, s.questions.size())
                    .withStyle(ChatFormatting.RED), false);
        }
        player.level().playSound(null, player.blockPosition(), passed ? SoundEvents.PLAYER_LEVELUP : SoundEvents.VILLAGER_NO,
                SoundSource.PLAYERS, passed ? 0.8f : 0.6f, passed ? 1.2f : 1f);
        send(player, ClientboundExamPayload.RESULT, exam.title(s.school), info, view, correct, given);
    }

    private static void record(ServerPlayer player, Session s, Exam exam, int score, boolean passed) {
        player.getData(ModAttachments.SCHOOL_DATA).record(new SchoolData.Attempt(s.school, exam.letter(), score, s.questions.size(),
                passed, player.level().getGameTime(), exam.course() == null ? "" : exam.course().getId().toString()));
        player.syncData(ModAttachments.SCHOOL_DATA);
    }

    private static void forfeit(ServerPlayer player, Session s) {
        Exam exam = s.exam();
        if (exam != null) {
            record(player, s, exam, 0, false);
        }
        player.displayClientMessage(Component.translatable("exam.academycraft.forfeit", Component.translatable(s.school.langKey()))
                .withStyle(ChatFormatting.RED), false);
    }

    private static void send(ServerPlayer player, int stage, Component title, List<Component> info, List<ExamQuestion> questions,
                             List<Integer> correct, List<Integer> given) {
        PacketDistributor.sendToPlayer(player, new ClientboundExamPayload(stage, title, info, questions, correct, given));
    }

    // ---- School app ------------------------------------------------------------------------------------------

    public static final String APP_ID = "school";

    /** The School terminal app comes with enrolling at a school (when a terminal is installed). */
    public static void installApp(ServerPlayer player) {
        var terminal = player.getData(org.academycraft.academycraft.terminal.TerminalAttachments.TERMINAL_DATA);
        if (terminal.isInstalled() && !terminal.hasApp(APP_ID)) {
            player.setData(org.academycraft.academycraft.terminal.TerminalAttachments.TERMINAL_DATA, terminal.installedApp(APP_ID));
            player.syncData(org.academycraft.academycraft.terminal.TerminalAttachments.TERMINAL_DATA);
            player.displayClientMessage(Component.translatable("school.academycraft.app_installed").withStyle(ChatFormatting.AQUA), false);
        }
    }

    /** Students enrolled before the app existed (or before installing a terminal) get it on their next login. */
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Affiliation a = player.getData(ModAttachments.AFFILIATION_DATA).primary();
            if (a != null && a.kind == Affiliation.Kind.SCHOOL) {
                installApp(player);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SESSIONS.remove(event.getEntity().getUUID());
    }
}
