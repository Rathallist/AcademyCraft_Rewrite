package org.academycraft.academycraft.client.screen;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.contract.Affiliation;
import org.academycraft.academycraft.contract.Course;
import org.academycraft.academycraft.contract.Rank;
import org.academycraft.academycraft.contract.SchoolData;
import org.academycraft.academycraft.contract.SchoolService;

/**
 * School app (installed when enrolling at a school, 2026-12-01): academic rank at the current school, the next exam
 * and its fee, every theory course with its bonus (finished ones highlighted), the total active bonus, ranks kept at
 * other schools, and the history of exam attempts.
 */
public class SchoolAppScreen extends TerminalAppScreen {

    private static final int OK = 0xFF80FF80, BAD = 0xFFFF7070, INFO = 0xFF8FD8F0;
    private int lastHash;

    public SchoolAppScreen(Screen parent) {
        super(Component.translatable("gui.academycraft.terminal.app_school"), parent);
    }

    private SchoolData data() {
        return minecraft.player.getData(ModAttachments.SCHOOL_DATA);
    }

    private Affiliation school() {
        Affiliation a = minecraft.player.getData(ModAttachments.AFFILIATION_DATA).primary();
        return a != null && a.kind == Affiliation.Kind.SCHOOL ? a : null;
    }

    private int stateHash() {
        Affiliation a = school();
        return java.util.Objects.hash(a, data().rank(a), data().history(), minecraft.player.getData(ModAttachments.ABILITY_DATA).getLevel());
    }

    @Override
    protected void buildRows() {
        lastHash = stateHash();
        SchoolData d = data();
        Affiliation school = school();
        Rank rank = d.rank(school);

        // ---- standing ----
        if (school == null) {
            addWrapped(Component.translatable("school.academycraft.app.not_enrolled"), BAD);
        } else {
            rows.add(new Row(Component.translatable(school.langKey()), HEADER,
                    rank == null ? Component.translatable("school.academycraft.app.no_rank")
                            : Component.translatable("school.academycraft.app.rank", rank.name()),
                    rank == null ? DIM : OK, null));
            Rank next = d.nextRank(school);
            addWrapped(next == null ? Component.translatable("school.academycraft.app.max_rank")
                    : Component.translatable("school.academycraft.app.next_exam", next.name(), SchoolService.fee(next)), INFO);
        }

        // ---- courses ----
        rows.add(Row.text(Component.empty(), DIM));
        rows.add(Row.text(Component.translatable("school.academycraft.app.courses"), HEADER));
        float cp = 0, ol = 0, regen = 0, rec = 0;
        for (Course c : Course.values()) {
            boolean done = rank != null && rank.atLeast(c.rank);
            if (done) {
                cp += c.maxCp;
                ol += c.maxOverload;
                regen += c.cpRegen;
                rec += c.overloadRecovery;
            }
            addCard(c.icon(), 32, Component.translatable(c.langKey()), done ? OK : LINE,
                    Component.translatable(done ? "school.academycraft.app.finished" : "school.academycraft.app.needs_rank", c.rank.name()),
                    done ? OK : DIM, Component.translatable(c.descKey()), DIM);
        }
        if (cp + ol + regen + rec == 0) {
            addWrapped(Component.translatable("school.academycraft.app.no_bonus"), DIM);
        } else {
            addWrapped(Component.translatable("school.academycraft.app.total", pct(cp), pct(ol), pct(regen), pct(rec)), OK);
        }

        // ---- ability courses (skills taught at school, e.g. the Teleporter Theory path) ----
        var ability = minecraft.player.getData(ModAttachments.ABILITY_DATA);
        var cat = ability.getCategory() == null ? null
                : org.academycraft.academycraft.ability.CategoryManager.INSTANCE.get(ability.getCategory());
        if (cat != null && cat.getSkills().stream().anyMatch(org.academycraft.academycraft.ability.Skill::isSchoolCourse)) {
            rows.add(Row.text(Component.empty(), DIM));
            rows.add(Row.text(Component.translatable("school.academycraft.app.ability_courses",
                    Component.translatable(cat.getTranslationKey())), HEADER));
            for (var sk : cat.getSkills()) {
                if (!sk.isSchoolCourse()) {
                    continue;
                }
                boolean has = ability.isSkillLearned(sk.getId());
                boolean open = !has && org.academycraft.academycraft.ability.LearningHelper.canLearn(ability, sk);
                Component state = has ? Component.translatable("school.academycraft.app.course_learned")
                        : open ? Component.translatable("school.academycraft.app.course_open", SchoolService.fee(sk))
                        : Component.translatable("school.academycraft.app.course_locked", sk.getLevel());
                addCard(sk.getIconTexture(), 32, Component.translatable(sk.getTranslationKey()), has ? OK : LINE,
                        state, has ? OK : open ? INFO : DIM, shortDescription(sk), DIM);
            }
        }

        // ---- ranks kept at other schools (inactive) ----
        for (Affiliation a : Affiliation.values()) {
            Rank r = d.rank(a);
            if (a.kind == Affiliation.Kind.SCHOOL && a != school && r != null) {
                addWrapped(Component.translatable("school.academycraft.app.other_school", Component.translatable(a.langKey()), r.name()), DIM);
            }
        }

        // ---- exam results ----
        rows.add(Row.text(Component.empty(), DIM));
        rows.add(Row.text(Component.translatable("school.academycraft.app.results"), HEADER));
        if (d.history().isEmpty()) {
            addWrapped(Component.translatable("school.academycraft.app.no_results"), DIM);
        }
        for (SchoolData.Attempt at : d.history()) {
            long day = at.gameTime() / 24000L + 1;
            Component what = at.isCourse()
                    ? Component.translatable("ability.skill." + at.course().replace(':', '.') + ".name")
                    : Component.translatable("school.academycraft.app.rank", at.rank().name());
            rows.add(new Row(Component.translatable("school.academycraft.app.result_line", day, what), LINE,
                    Component.translatable(at.passed() ? "school.academycraft.app.passed" : "school.academycraft.app.failed",
                            at.score(), at.total()), at.passed() ? OK : BAD, null));
        }
    }

    /** A one-line summary for the card ({@code school.academycraft.course_short.<skill>}), else the skill's description. */
    private static Component shortDescription(org.academycraft.academycraft.ability.Skill sk) {
        String key = "school.academycraft.course_short." + sk.getId().getPath();
        return net.minecraft.client.resources.language.I18n.exists(key) ? Component.translatable(key)
                : Component.translatable(sk.getDescriptionKey());
    }

    private static String pct(float f) {
        return Integer.toString(Math.round(f * 100));
    }

    @Override
    public void tick() {
        super.tick();
        if (minecraft.player.tickCount % 10 == 0 && stateHash() != lastHash) {
            refresh();
        }
    }
}
