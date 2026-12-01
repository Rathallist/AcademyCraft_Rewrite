package org.academycraft.academycraft.contract;

/**
 * Theory courses (user design 2026-12-01; the original mod's "generic" Brain Course / Brain Course Advanced / Mind
 * Course, rescaled to percentages because our pools are far smaller than the original's +1000 CP). One course per
 * ACADEMIC rank, unlocked by passing that rank's school exam ({@link SchoolService}); the boosts only apply while the
 * player is enrolled at the school where they earned them. Small at low ranks, medium at the top; all fractions
 * stack additively with implants / Dark Side perks in CpData.
 * <p>Cumulative at rank S: +25% max CP, +20% max overload, +25% CP regen, +20% overload recovery.
 */
public enum Course {
    /** Original "Mind Course": learn to relax your brain -> faster CP recovery. */
    MIND_COURSE(Rank.D, 0f, 0f, 0.10f, 0f),
    /** Original "Brain Course": brain training -> bigger CP pool. */
    BRAIN_COURSE(Rank.C, 0.10f, 0f, 0f, 0f),
    /** New: AIM field theory -> the brain sheds calculation strain faster. */
    AIM_THEORY(Rank.B, 0f, 0f, 0f, 0.20f),
    /** Original "Brain Course Advanced": deep thinking development -> CP and overload. */
    BRAIN_COURSE_ADVANCED(Rank.A, 0.15f, 0.10f, 0f, 0f),
    /** New: Personal Reality seminar -> a firmer grip on your own reality. */
    PERSONAL_REALITY(Rank.S, 0f, 0.10f, 0.15f, 0f);

    public final Rank rank;
    public final float maxCp, maxOverload, cpRegen, overloadRecovery;

    Course(Rank rank, float maxCp, float maxOverload, float cpRegen, float overloadRecovery) {
        this.rank = rank;
        this.maxCp = maxCp;
        this.maxOverload = maxOverload;
        this.cpRegen = cpRegen;
        this.overloadRecovery = overloadRecovery;
    }

    public String langKey() {
        return "course.academycraft." + name().toLowerCase(java.util.Locale.ROOT);
    }

    public String descKey() {
        return langKey() + ".desc";
    }

    /** Card icon: the original generic course art (mind / brain / brain advanced), two new ones in the same style. */
    public net.minecraft.resources.ResourceLocation icon() {
        return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("academycraft",
                "textures/gui/course/" + name().toLowerCase(java.util.Locale.ROOT) + ".png");
    }
}
