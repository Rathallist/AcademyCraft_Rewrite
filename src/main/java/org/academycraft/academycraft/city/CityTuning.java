package org.academycraft.academycraft.city;

/**
 * Every Phase 3 number in one place (crime severities, alert thresholds, witness/pursuit tuning).
 * Bad reputation never decays (user design): until Phase 4's surrender/prison, only
 * {@code /academycraft reputation clear|set} lowers it.
 */
public final class CityTuning {

    // ---- Alert code thresholds (global bad reputation) ----
    public static final int YELLOW_AT = 10;
    public static final int ORANGE_AT = 40;
    public static final int RED_AT = 100;

    // ---- Crime severities (bad reputation added per witnessed crime) ----
    public static final int BREAK_BLOCK = 1;
    /** Breaking city infrastructure in {@code #academycraft:city_machines} (generators, street lamps...). */
    public static final int BREAK_MACHINE = 8;
    /** Forcing a Security Gate with an ability (Data Wipe hack / Magnetic Manipulation pry). */
    public static final int FORCE_GATE = 8;
    /** Kicking a vending machine (canon nod: free drink, but it's vandalism). */
    public static final int VANDALISM = 2;
    /** Destroying a security camera. */
    public static final int KILL_CAMERA = 10;
    /** Ability block destruction (Railgun tunnel...) is one crime per cast, capped at this. */
    public static final int ABILITY_BLOCKS_MAX = 15;
    public static final int LOOT_CHEST = 4;
    public static final int ATTACK_ROBOT = 3;
    /** Hurting a citizen (student, Judgment, Anti-Skill, researcher). */
    public static final int ATTACK_CITIZEN = 5;
    /** Phase 6b: hurting a Judgment officer on duty; wearing the armband as a non-member (repeats every REPEAT_COOLDOWN). */
    public static final int ASSAULT_OFFICER = 8, IMPERSONATION = 4;
    public static final int KILL_CLEANING_ROBOT = 15;
    public static final int KILL_SECURITY_ROBOT = 25;
    public static final int ABILITY_USE = 3;
    public static final int KILL_CITIZEN = 30;

    /** A crime of the same kind by the same player is only counted once per this many ticks (hits, ability spam). */
    public static final int REPEAT_COOLDOWN = 100;

    // ---- Witnesses ----
    public static final double WITNESS_RANGE = 16.0;
    /** Security cameras see farther than robots, but only inside their view cone. */
    public static final double CAMERA_RANGE = 20.0;

    // ---- Code Yellow tailing / Code Red pursuit ----
    public static final double TAIL_RANGE = 20.0, TAIL_DISTANCE = 6.0;
    public static final int WAVE_INTERVAL = 600;     // ticks between reinforcement waves (30 s)
    public static final int WAVE_SIZE = 3;           // security robots per wave (+ 1 patrol drone)
    public static final int MAX_PURSUERS = 6;        // live pursuers per player
    /**
     * Code Red esper hunters per wave (2026-11-15), by bad reputation: Red (100+) one level-1; ESPER_L2_AT+ a level-2
     * and a level-1; ESPER_L3_AT+ a level-3 and a level-2. At most MAX_ESPERS live per player.
     */
    public static final int ESPER_L2_AT = 150, ESPER_L3_AT = 250, MAX_ESPERS = 3;
    /** Anti-Skill switch to lethal force against bad reputation ABOVE this (AlertCode.antiSkillLethal). */
    public static final int ANTI_SKILL_LETHAL_ABOVE = 100;

    /** Esper levels to send in one wave against this bad reputation. */
    public static int[] esperWave(int bad) {
        return bad >= ESPER_L3_AT ? new int[]{3, 2} : bad >= ESPER_L2_AT ? new int[]{2, 1} : new int[]{1};
    }
    public static final double WAVE_MIN_DIST = 18, WAVE_MAX_DIST = 28;

    private CityTuning() {
    }
}
