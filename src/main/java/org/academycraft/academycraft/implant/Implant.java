package org.academycraft.academycraft.implant;

import java.util.Locale;
import javax.annotation.Nullable;
import org.academycraft.academycraft.contract.Affiliation;
import org.academycraft.academycraft.contract.Rank;

/**
 * Every body implant (Phase 5c). All numbers live here. User design 2026-11-15: body-part slots; installed by a
 * surgeon NPC in research institutes (Biotech Center: everything, Robotics Lab: cybernetics + senses, Ability
 * Institute: ability implants); downsides are mostly COST (expensive to buy/craft, to install, and even more to
 * change) and REPUTATION (each implant needs a rank) plus an ELECTRIC WEAKNESS for electronic implants (more
 * electric damage taken, and a strong electric hit knocks them offline for a few seconds -- see
 * {@link ImplantEffects}).
 *
 * <p>{@link #kind} decides which surgeon installs it and which institute shop sells it; {@link #electronic}
 * decides the electric weakness. Saved by NAME (never by ordinal), so implants can be appended/reordered.
 */
public enum Implant {
    // BRAIN
    CP_BOOSTER(ImplantSlot.BRAIN, Kind.ABILITY, true, Rank.B, 3000),
    CALC_COPROCESSOR(ImplantSlot.BRAIN, Kind.ABILITY, true, Rank.C, 2000),
    // EYES
    NIGHT_OPTICS(ImplantSlot.EYES, Kind.SENSES, true, Rank.C, 1200),
    THREAT_SCANNER(ImplantSlot.EYES, Kind.SENSES, true, Rank.B, 2200),
    // SPINE
    REINFORCED_SKELETON(ImplantSlot.SPINE, Kind.CYBER, true, Rank.C, 1800),
    NEURAL_ACCELERATOR(ImplantSlot.SPINE, Kind.ABILITY, true, Rank.B, 2500),
    // TORSO
    OVERLOAD_BUFFER(ImplantSlot.TORSO, Kind.ABILITY, true, Rank.B, 3000),
    REGEN_CELLS(ImplantSlot.TORSO, Kind.BIO, false, Rank.C, 1500),
    TOXIN_FILTER(ImplantSlot.TORSO, Kind.BIO, false, Rank.C, 1200),
    ADRENAL_GLAND(ImplantSlot.TORSO, Kind.BIO, false, Rank.B, 2000),
    // ARMS
    GRIP_SERVOS(ImplantSlot.ARMS, Kind.CYBER, true, Rank.C, 1500),
    /** Phase 6 (user: the Magnetism overload tool is an implant): forearm field coils. */
    FIELD_COIL_ARMS(ImplantSlot.ARMS, Kind.ABILITY, true, Rank.B, 2800),
    // LEGS
    SERVO_LEGS(ImplantSlot.LEGS, Kind.CYBER, true, Rank.C, 1600),
    // SKIN
    SUBDERMAL_PLATING(ImplantSlot.SKIN, Kind.CYBER, true, Rank.B, 2200);

    /** What the implant is (surgeon + shop). */
    public enum Kind {
        ABILITY, CYBER, SENSES, BIO;

        /** The institute whose surgeon (besides Biotech's, who does everything) installs it, and whose shop sells it. */
        public Affiliation institute() {
            return switch (this) {
                case ABILITY -> Affiliation.ABILITY_INSTITUTE;
                case CYBER, SENSES -> Affiliation.ROBOTICS_LAB;
                case BIO -> Affiliation.BIOTECH_CENTER;
            };
        }
    }

    // ---- tuning ----
    public static final float CP_BOOST = 0.15f;              // CP_BOOSTER: +max CP
    public static final float CP_REGEN = 0.30f;              // CALC_COPROCESSOR: +CP regen
    public static final float OVERLOAD_BOOST = 0.20f;        // OVERLOAD_BUFFER: +max overload
    public static final float OVERLOAD_RECOVERY = 0.40f;     // NEURAL_ACCELERATOR: faster overload recovery
    public static final float MAGNETISM_OVERLOAD_CUT = 0.30f; // FIELD_COIL_ARMS: -30% overload on Magnetism skills
    public static final int SCANNER_RANGE = 24;              // THREAT_SCANNER outline radius
    public static final int REGEN_INTERVAL = 160, REGEN_MIN_FOOD = 7; // REGEN_CELLS: 1 HP / 8 s while fed
    public static final float ADRENAL_HEALTH = 0.3f;         // ADRENAL_GLAND triggers below 30% health
    public static final int ADRENAL_TICKS = 200, ADRENAL_COOLDOWN = 2400;
    /** Electric weakness: +8% electric damage per electronic implant (max +40%); a hit of >= 2 knocks them offline. */
    public static final float ELECTRIC_PER_IMPLANT = 0.08f, ELECTRIC_MAX = 0.40f, DISRUPT_MIN_DAMAGE = 2f;
    public static final int DISRUPT_TICKS = 80;
    /** Surgery fees, fractions of the implant price: install / remove (= change: "even more"). Members get a discount. */
    public static final float INSTALL_FEE = 0.40f, REMOVE_FEE = 0.80f, MEMBER_DISCOUNT = 0.25f;

    public final ImplantSlot slot;
    public final Kind kind;
    public final boolean electronic;
    public final Rank rank;
    public final int price;

    Implant(ImplantSlot slot, Kind kind, boolean electronic, Rank rank, int price) {
        this.slot = slot;
        this.kind = kind;
        this.electronic = electronic;
        this.rank = rank;
        this.price = price;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Registry path of the implant's item. */
    public String itemId() {
        return "implant_" + id();
    }

    public String langKey() {
        return "item.academycraft." + itemId();
    }

    public String descKey() {
        return "implant.academycraft.desc." + id();
    }

    /** Can a surgeon of {@code institute} perform this surgery? Biotech does everything. */
    public boolean surgeonCan(@Nullable Affiliation institute) {
        return institute == Affiliation.BIOTECH_CENTER || institute == kind.institute();
    }

    @Nullable
    public static Implant byName(String s) {
        try {
            return valueOf(s.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
