package org.academycraft.academycraft.block;

/**
 * Mirrors {@code cn.academy.ability.develop.DeveloperType}'s 3 tiers, now including {@code PORTABLE}
 * (originally left out of this enum with a comment saying the handheld item "keeps its own CPS
 * constant rather than sharing this enum" -- now it does share it, see
 * {@code item.DeveloperPortableItem}'s {@code CAPACITY}/{@code CPS} constants, which just read
 * {@link #PORTABLE}'s fields instead of duplicating the numbers). Needed uniformly across all 3
 * tiers now that the real timed {@code ability.develop.DevelopData} process (ported from the
 * original's own {@code DeveloperType}) needs {@code tps} to compute per-tick energy drain and
 * develop-progress, not just an instant lump-sum cost. Same {@code capacity}/{@code cps}/{@code tps}
 * pattern as {@link NodeTier}'s per-tier fields. {@code bandwidth} still isn't tracked separately
 * (see the original version of this doc) -- kept consistent across all 3 tiers rather than adding a
 * bandwidth cap to only some.
 */
public enum DeveloperTier {
    PORTABLE(10000, 750, 25),
    // Energy per stim doubled 2026-11-14 (user: the Power Curriculum Program must be the easy path; a full
    // Lv4->5 session is 25 stims * cps, still within capacity: 35000/50000, 30000/200000). City lab developers are
    // city-powered and unaffected.
    NORMAL(50000, 1400, 20),
    // tps bumped down from 15 to 6 (2026-08-13, real user feedback: Advanced should give skills in
    // noticeably less time than Normal when developing/learning) -- tps is ticks-needed-per-stim
    // (see DevelopData.tick's ++tickThisStim > tier.tps check), so a full session's wall-clock time
    // is roughly maxStim*tps ticks: this takes Advanced from ~25% faster than Normal (15 vs 20) to
    // ~3.3x faster (6 vs 20), a real tier upgrade instead of a marginal one. Total energy spent per
    // session is unaffected (tick-rate consume = cps/tps scales inversely with tps, so consume*ticks
    // stays ~cps regardless) -- only wall-clock duration changes.
    ADVANCED(200000, 1200, 6);

    public final double capacity;
    public final double cps;
    public final int tps;

    DeveloperTier(double capacity, double cps, int tps) {
        this.capacity = capacity;
        this.cps = cps;
        this.tps = tps;
    }
}
