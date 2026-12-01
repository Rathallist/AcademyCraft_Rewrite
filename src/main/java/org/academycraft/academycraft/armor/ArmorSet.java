package org.academycraft.academycraft.armor;

/**
 * Phase 6b armour sets (user design 2026-11-15) -- ALL tuning lives here (protection values in
 * {@link ModArmorMaterials}, perks in {@link ArmorPerks}).
 * <ul>
 *   <li>{@link #RIOT} -- Anti-Skill riot gear: between diamond and netherite, plus {@link #RIOT_BULLET_PER_PIECE}
 *   less bullet / projectile damage per piece.</li>
 *   <li>{@link #INSULATED} -- insulated suit (Robotics Lab / Biotech Center shops): iron-like, {@link #INSULATED_ELECTRIC_PER_PIECE}
 *   less electric damage per piece (capped well below immunity: robots and stun guns must still be able to subdue
 *   for an arrest); the FULL set shields implants from disruption and shortens a taser stun.</li>
 *   <li>{@link #JUDGMENT} -- light Judgment uniform (jacket / trousers / shoes): leather-to-iron protection and a
 *   little speed. The armband itself is pinned onto any chestplate ({@link ArmorItems#ARMBAND}).</li>
 * </ul>
 */
public enum ArmorSet {
    RIOT("riot"), INSULATED("insulated"), JUDGMENT("judgment");

    /** Riot set: fraction of bullet / projectile damage removed per worn piece (4 pieces = 48%). */
    public static final float RIOT_BULLET_PER_PIECE = 0.12f;
    /** Riot set: fraction of MELEE damage (mob / player attacks, incl. robot batons) removed per piece (4 = 40%). */
    public static final float RIOT_MELEE_PER_PIECE = 0.10f;
    /** Riot set: walking slower in it (user never confirmed a penalty -- 0 = off; e.g. -0.02 per piece). */
    public static final double RIOT_SPEED_PER_PIECE = 0.0;
    /** Insulated suit: fraction of electric damage removed per worn piece (4 pieces = 60%, never immunity). */
    public static final float INSULATED_ELECTRIC_PER_PIECE = 0.15f;
    /**
     * Insulation on MIXED hits -- a robot's shock baton or energy bolt is mostly a physical hit with a charge -- is
     * this fraction of the full value (full suit 30%), so riot gear (40% melee / 48% projectile) stays the better
     * protection against robots (user feedback 2026-11-15). Pure electric (abilities, stun gun, lightning) gets full.
     */
    public static final float INSULATED_MIXED_FACTOR = 0.5f;
    /** Full insulated suit: taser slow/weakness duration multiplier. */
    public static final float INSULATED_STUN_FACTOR = 0.4f;
    /** Judgment uniform: movement speed bonus per piece (multiplies base speed; 3 pieces = +9%). */
    public static final double JUDGMENT_SPEED_PER_PIECE = 0.03;

    /** Model / texture name (geo/armor/&lt;model&gt;.geo.json, textures/armor/&lt;model&gt;.png). */
    public final String model;

    ArmorSet(String model) {
        this.model = model;
    }

    /** Movement speed modifier per piece of this set (0 = none). */
    public double speedPerPiece() {
        return switch (this) {
            case RIOT -> RIOT_SPEED_PER_PIECE;
            case JUDGMENT -> JUDGMENT_SPEED_PER_PIECE;
            default -> 0.0;
        };
    }
}
