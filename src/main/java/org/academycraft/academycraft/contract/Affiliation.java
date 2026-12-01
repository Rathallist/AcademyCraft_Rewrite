package org.academycraft.academycraft.contract;

/**
 * Groups a player can join (Phase 5, user design 2026-11-14), all tunable here.
 * <ul>
 *   <li>{@link Kind#SCHOOL} / {@link Kind#INSTITUTE} -- the PRIMARY affiliation (one at a time): gives access to the
 *   Power Curriculum Program (screening + city-powered developers in school/institute buildings), later their shops
 *   and body mods (institutes).</li>
 *   <li>{@link Kind#LAW} -- Judgment (students: needs a school) / Anti-Skill: on top of the primary one.</li>
 *   <li>{@link Kind#DARK_SIDE} -- ITEM / SCHOOL / GROUP: registered, but joining is deferred (it needs bad reputation,
 *   which currently locks the Contract app; a contact mechanic comes later).</li>
 * </ul>
 * The first school ({@link #NAGATENJOUKI}) is open at rank D with no reputation, so a brand-new player can start
 * the Program right away.
 */
public enum Affiliation {
    NAGATENJOUKI(Kind.SCHOOL, Rank.D),
    KIRIGAOKA(Kind.SCHOOL, Rank.C),
    TOKIWADAI(Kind.SCHOOL, Rank.B),
    /** Sports school (user 2026-11-15): sells bows and arrows. Saved by NAME, so inserting it is save-safe. */
    SPORTS_ACADEMY(Kind.SCHOOL, Rank.D),
    ROBOTICS_LAB(Kind.INSTITUTE, Rank.D),
    BIOTECH_CENTER(Kind.INSTITUTE, Rank.C),
    ABILITY_INSTITUTE(Kind.INSTITUTE, Rank.B),
    JUDGMENT(Kind.LAW, Rank.C),
    ANTI_SKILL(Kind.LAW, Rank.B),
    ITEM(Kind.DARK_SIDE, Rank.D),
    SCHOOL_UNIT(Kind.DARK_SIDE, Rank.D),
    GROUP(Kind.DARK_SIDE, Rank.D);

    public enum Kind {
        SCHOOL, INSTITUTE, LAW, DARK_SIDE;

        public boolean primary() {
            return this == SCHOOL || this == INSTITUTE;
        }
    }

    public final Kind kind;
    public final Rank minRank;

    Affiliation(Kind kind, Rank minRank) {
        this.kind = kind;
        this.minRank = minRank;
    }

    public String langKey() {
        return "affiliation.academycraft." + name().toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * Small entry bar even for rank-D groups (user feedback 2026-11-14: joining must not be instant): good
     * reputation of at least {@link #ENTRY_REP} (about two easy missions) or the rank threshold, whichever is higher.
     */
    public static final int ENTRY_REP = 20;

    public int requiredRep() {
        return Math.max(ENTRY_REP, minRank.goodRepNeeded);
    }

    /**
     * Entry requirements shared by the server ({@link ContractService#joinRefusal}) and the Contract app: schools /
     * institutes need an aptitude screening first, every group needs {@link #requiredRep()} good reputation.
     * Null when they're met.
     */
    public net.minecraft.network.chat.Component entryRefusal(int bestGoodRep, boolean screened) {
        if (kind.primary() && !screened) {
            return net.minecraft.network.chat.Component.translatable("affiliation.academycraft.need_screening");
        }
        if (bestGoodRep < requiredRep()) {
            return Rank.of(bestGoodRep).atLeast(minRank)
                    ? net.minecraft.network.chat.Component.translatable("affiliation.academycraft.need_rep", bestGoodRep, requiredRep())
                    : net.minecraft.network.chat.Component.translatable("contract.academycraft.rank_too_low", minRank.name());
        }
        return null;
    }

    /** Schools/institutes whose members may use the Power Curriculum Program. */
    public boolean grantsProgram() {
        return kind.primary();
    }
}
