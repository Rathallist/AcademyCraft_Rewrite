package org.academycraft.academycraft.ability.vanilla.electromaster;

import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.Category;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.Skill.SkillPath;
import org.academycraft.academycraft.ability.vanilla.electromaster.skill.ArcGenSkill;
import org.academycraft.academycraft.ability.vanilla.electromaster.skill.CurrentChargingSkill;
import org.academycraft.academycraft.ability.vanilla.electromaster.skill.ElectricSenseSkill;
import org.academycraft.academycraft.ability.vanilla.electromaster.skill.IronSandManipulationSkill;
import org.academycraft.academycraft.ability.vanilla.electromaster.skill.IronSandSwordArmySkill;
import org.academycraft.academycraft.ability.vanilla.electromaster.skill.MagnetCannonSkill;
import org.academycraft.academycraft.ability.vanilla.electromaster.skill.MagneticManipulationSkill;
import org.academycraft.academycraft.ability.vanilla.electromaster.skill.MagneticMovementSkill;
import org.academycraft.academycraft.ability.vanilla.electromaster.skill.RailgunSkill;
import org.academycraft.academycraft.ability.vanilla.electromaster.skill.TempestSkill;
import org.academycraft.academycraft.ability.vanilla.electromaster.skill.ThunderBoltSkill;
import org.academycraft.academycraft.ability.vanilla.electromaster.skill.ThunderClapSkill;
import org.academycraft.academycraft.ability.vanilla.electromaster.skill.WeatherChangeSkill;

/**
 * The reworked Electromaster skill tree (user-designed, 2026-08 rework -- not a 1:1 port of the
 * original's flat 9-node {@code CatElectromaster.java} structure). {@code arc_gen} stays the single
 * level-1 root; past level 2 the tree branches into 3 named paths ({@link SkillPath}), each running
 * levels 2-5, with a hard rule enforced by {@code AbilityData#getAbandonedPath()}/
 * {@code LearningHelper}: only 2 of the 3 paths can ever reach level 4/5, the third is permanently
 * abandoned via a one-time in-game choice.
 * <p>
 * Skills tagged "same as before" in the user's design carry the original mod's real mechanic
 * (confirmed against {@code reference/AcademyCraft-original}, not guessed) -- of those,
 * {@code thunder_bolt}/{@code railgun}/{@code electric_sense} (renamed from the original's
 * {@code mine_detect}) are real single-press ({@link ArcGenSkill}-style) ported effects, and
 * {@code thunder_clap}/{@code current_charging} are real channeled ({@code isChanneled()}, hold-to-
 * charge) ported effects via {@link org.academycraft.academycraft.ability.ChannelTracker}. The rest
 * of the "same as before" skills remain bare stubs pending their own implementation pass. The
 * Magnetism path is fully implemented as of 2026-11-11 (magnet_cannon, iron_sand_manipulation and
 * iron_sand_sword_army added, the latter two drawing sand via {@link IronSandSources}). Most remaining
 * brand-new content (the body-electric boosts, data_wipe, etc.) is still deferred (current_wing is real
 * as of 2026-11-11: {@link org.academycraft.academycraft.ability.vanilla.electromaster.skill.CurrentWingSkill}) --
 * registered as real, visible, learnable-in-principle tree nodes so the tree is fully navigable, but
 * with no {@code activate()}/{@code isChanneled()} override (falls back to the existing graceful
 * "would activate" chat placeholder). {@code weather_change} is the one exception: a real channeled
 * effect ({@link org.academycraft.academycraft.ability.vanilla.electromaster.skill.WeatherChangeSkill}),
 * the first brand-new (not ported) skill with an actual implementation -- and, like every other
 * implemented skill in this tree, spends real CP/overload via
 * {@link org.academycraft.academycraft.ability.data.CpData}, this port's resource-pool system.
 * <p>
 * <b>Levels are independent of the learn-chain below</b> -- the level (used for both the radial ring
 * a skill sits on and the character-level gate in {@code LearningHelper.canLearn}) is exactly what
 * the user specified per skill in the original design pass; the parent/dependency chain (2026-08-10
 * revision, user-drawn arrows) is a separate concern and does NOT need parent.level &lt; child.level
 * (the original 1.12.2 tree itself has same-level parent/child pairs, e.g. {@code mag_manip}
 * parenting {@code magMovement} at the same level 2) -- so e.g. {@code current_wing}/{@code
 * ion_sheath} parent directly off {@code arc_gen} despite sitting several levels out on the ring.
 */
public final class ElectromasterSkills {

    private ElectromasterSkills() {
    }

    // Radial layout -- must stay in sync with AbilityDeveloperScreen's drawPathRings/RADIUS_X/
    // RADIUS_Y, which draws the ring guides/level labels/divider lines at these same center/radius
    // values. WIDGET_HALF mirrors that screen's WIDGET_SIZE/2 (setPosition takes the node's
    // top-left corner, not its center). Elliptical (separate X/Y radius per level) rather than a
    // true circle so the tree uses the 257-wide/139-tall canvas efficiently -- panning (see the
    // screen's right-click-drag) means the tree no longer needs to fit entirely inside that canvas
    // at once, so these can run wider than the earlier isotropic version.
    private static final float CENTER_X = 128f, CENTER_Y = 72f, WIDGET_HALF = 12f;
    private static final double ANGLE_ELECTROKINETIC = -90, ANGLE_MAGNETISM = 30, ANGLE_BODY_ELECTRIC = 150;
    // ZONE_RADIUS_X/Y[level] is the OUTER boundary of that level's annular zone (index 0 unused,
    // index 1 is the small root-level zone around arc_gen) -- these are the rings
    // AbilityDeveloperScreen actually draws (its RING_RADIUS_X/RING_RADIUS_Y, MUST match exactly).
    // A node's own placement radius is the MIDPOINT between its own zone's boundary and the
    // previous one's (see place()) -- NOT this array directly -- so it sits inside its zone's band
    // rather than straddling the boundary line (real user feedback: nodes were rendering "on the
    // circle" instead of "in" it). Level 2's zone was widened well beyond a simple linear
    // progression from the others (130 vs. an expected ~80ish) because it alone hosts 5 nodes
    // spread across 3 sections including a real 3-way sibling group (Body Electric) -- the smallest
    // zone in the tree was also the most crowded one.
    private static final float[] ZONE_RADIUS_X = {0, 25, 190, 270, 340, 400};
    private static final float[] ZONE_RADIUS_Y = {0, 22, 130, 180, 220, 260};

    public static void register(Category category) {
        Skill arcGen = new ArcGenSkill(id("arc_gen"), 1);
        arcGen.setPosition(CENTER_X - WIDGET_HALF, CENTER_Y - WIDGET_HALF);
        category.addSkill(arcGen);

        // --- Electrokinetic ---
        Skill thunderBolt = skill(new ThunderBoltSkill(id("thunder_bolt"), 2), SkillPath.ELECTROKINETIC, ANGLE_ELECTROKINETIC, 0, 1);
        Skill thunderClap = skill(new ThunderClapSkill(id("thunder_clap"), 3), SkillPath.ELECTROKINETIC, ANGLE_ELECTROKINETIC, 0, 2);
        Skill currentCharging = skill(new CurrentChargingSkill(id("current_charging"), 3), SkillPath.ELECTROKINETIC, ANGLE_ELECTROKINETIC, 1, 2);
        // Explicit angles (not the usual sibling fan) for these 4: weather_change/data_wipe/tempest/
        // current_wing all parent from arc_gen or thunder_clap directly (skip-edges, see below), and
        // the generic ±13° sibling offset would put weather_change/tempest exactly on top of
        // thunder_clap's own ray (-103°) and data_wipe/current_wing exactly on top of
        // current_charging's (-77°) -- 3 nodes stacked dead straight on 2 rays, since every level's
        // "index 0 of 2" sibling lands at the same offset regardless of level. Widening the offset by
        // level (real user feedback: electrokinetic's lines were crossing icons) keeps each level's
        // pair comfortably separated from the pair below/above it instead of stacking.
        //
        // weather_change specifically got pushed further still (-21 -> -35, 2026-08-13 real user
        // feedback: "the icon for weather control is wrongly placed, it makes it look like
        // thunder_clap is a requirement"). At -21 the arc_gen->weather_change connector passed
        // ~31.6 local units from thunder_clap's center -- just outside drawConnector's own
        // NODE_AVOID_RADIUS (27.5), so the automatic gap-carving safety net never triggered and the
        // line visibly grazed thunder_clap's icon plate even though they aren't actually linked
        // (weather_change's real parent is arc_gen directly). -35 clears thunder_clap by ~75 units,
        // a real margin instead of a near-miss.
        Skill weatherChange = skillAt(new WeatherChangeSkill(id("weather_change"), 4), SkillPath.ELECTROKINETIC, ANGLE_ELECTROKINETIC - 35);
        Skill dataWipe = skillAt(new org.academycraft.academycraft.ability.vanilla.electromaster.skill.DataWipeSkill(id("data_wipe"), 4), SkillPath.ELECTROKINETIC, ANGLE_ELECTROKINETIC + 21);
        Skill tempest = skillAt(new TempestSkill(id("tempest"), 5), SkillPath.ELECTROKINETIC, ANGLE_ELECTROKINETIC - 29);
        Skill currentWing = skillAt(new org.academycraft.academycraft.ability.vanilla.electromaster.skill.CurrentWingSkill(id("current_wing"), 5), SkillPath.ELECTROKINETIC, ANGLE_ELECTROKINETIC + 29);

        // --- Magnetism ---
        // Path-wide cost rule (real user direction, 2026-08-14): Magnetism skills manipulate
        // physical ammo/tools (iron ingots/blocks, magnetic force on metal) rather than drawing on
        // the caster's own concentration the way Electrokinetic/Body Electric skills do -- so every
        // skill on this path should cost less CP and more overload than a comparable-weight skill
        // from another path, once implemented. See RailgunSkill's own doc for the first real
        // application of this rule and CpData's derivation comment for how the level-5 overload pool
        // was sized specifically to let a Magnetism skill overload the caster from one use.
        Skill magneticManipulation = skill(new MagneticManipulationSkill(id("magnetic_manipulation"), 2), SkillPath.MAGNETISM, ANGLE_MAGNETISM, 0, 1);
        Skill magneticMovement = skill(new MagneticMovementSkill(id("magnetic_movement"), 3), SkillPath.MAGNETISM, ANGLE_MAGNETISM, 0, 1);
        Skill magnetCannon = skill(new MagnetCannonSkill(id("magnet_cannon"), 4), SkillPath.MAGNETISM, ANGLE_MAGNETISM, 0, 2);
        Skill ironSandManipulation = skill(new IronSandManipulationSkill(id("iron_sand_manipulation"), 4), SkillPath.MAGNETISM, ANGLE_MAGNETISM, 1, 2);
        Skill railgun = skill(new RailgunSkill(id("railgun"), 5), SkillPath.MAGNETISM, ANGLE_MAGNETISM, 0, 2);
        Skill ironSandSwordArmy = skill(new IronSandSwordArmySkill(id("iron_sand_sword_army"), 5), SkillPath.MAGNETISM, ANGLE_MAGNETISM, 1, 2);

        // --- Body Electric ---
        Skill electricSense = skill(new ElectricSenseSkill(id("electric_sense"), 2), SkillPath.BODY_ELECTRIC, ANGLE_BODY_ELECTRIC, 0, 3);
        Skill aimElectricField = skill(new org.academycraft.academycraft.ability.vanilla.electromaster.skill.AimElectricFieldSkill(id("aim_electric_field"), 2), SkillPath.BODY_ELECTRIC, ANGLE_BODY_ELECTRIC, 1, 3);
        Skill radioNoise = skill(new org.academycraft.academycraft.ability.vanilla.electromaster.skill.RadioNoiseSkill(id("radio_noise"), 2), SkillPath.BODY_ELECTRIC, ANGLE_BODY_ELECTRIC, 2, 3);
        // Explicit angle: body_stimulation parents from arc_gen directly (a skip past level 2), and
        // the 3-way sibling group's middle slot (aim_electric_field, index 1 of 3) sits exactly at
        // the unmodified base angle -- body_stimulation would otherwise land exactly on top of it
        // (real user feedback: these two read as "on the same line"). No sibling of its own at
        // level 3 to stay spaced from, so a plain offset is safe.
        Skill bodyStimulation = skillAt(new org.academycraft.academycraft.ability.vanilla.electromaster.skill.BodyStimulationSkill(id("body_stimulation"), 3), SkillPath.BODY_ELECTRIC, ANGLE_BODY_ELECTRIC + 25);
        Skill ionSheath = skill(new org.academycraft.academycraft.ability.vanilla.electromaster.skill.IonSheathSkill(id("ion_sheath"), 4), SkillPath.BODY_ELECTRIC, ANGLE_BODY_ELECTRIC, 0, 2);
        Skill rampageDress = skill(new org.academycraft.academycraft.ability.vanilla.electromaster.skill.RampageDressSkill(id("rampage_dress"), 4, org.academycraft.academycraft.ability.vanilla.electromaster.skill.RampageDressTracker.Profile.RAMPAGE_DRESS), SkillPath.BODY_ELECTRIC, ANGLE_BODY_ELECTRIC, 1, 2);
        Skill brainModding = skill(new org.academycraft.academycraft.ability.vanilla.electromaster.skill.BrainModdingSkill(id("brain_modding"), 5), SkillPath.BODY_ELECTRIC, ANGLE_BODY_ELECTRIC, 0, 2);
        Skill heavenlyGarment = skill(new org.academycraft.academycraft.ability.vanilla.electromaster.skill.RampageDressSkill(id("heavenly_garment"), 5, org.academycraft.academycraft.ability.vanilla.electromaster.skill.RampageDressTracker.Profile.HEAVENLY_GARMENT), SkillPath.BODY_ELECTRIC, ANGLE_BODY_ELECTRIC, 1, 2);

        for (Skill s : new Skill[]{
                thunderBolt, thunderClap, currentCharging, weatherChange, dataWipe, tempest, currentWing,
                magneticManipulation, magneticMovement, magnetCannon, ironSandManipulation, railgun, ironSandSwordArmy,
                electricSense, aimElectricField, radioNoise, bodyStimulation, ionSheath, rampageDress, brainModding, heavenlyGarment
        }) {
            category.addSkill(s);
        }

        // 2026-08-10 chain revision (user-drawn), replacing the earlier per-path spine:
        // arc_gen -> thunder_bolt -> thunder_clap -> tempest
        // arc_gen -> current_charging -> data_wipe
        // arc_gen -> weather_change -> tempest        (tempest: 2 parents, thunder_clap primary)
        // arc_gen -> current_wing
        //
        // Required-exp rule (2026-08-13, real user feedback: "most of the skills have wrong
        // requirement"): a skill needs its prerequisite(s) at 100% exp, split evenly (1.0/N) only
        // when it has N total linked prerequisites (parent + any addSkillDep combined). A single
        // prerequisite always needs the full 1.0 -- the bare setParent(Skill) overload now defaults
        // to that (see Skill's own doc), so only genuinely multi-prerequisite skills below spell out
        // an explicit fraction. Previously several single-prerequisite skills used leftover
        // placeholder fractions (0.5/0.7) from before this rule existed, and tempest's 2 prerequisites
        // were mismatched (1.0 + 0.5 instead of 0.5 + 0.5) -- both fixed here.
        thunderBolt.setParent(arcGen);
        thunderClap.setParent(thunderBolt);
        currentCharging.setParent(arcGen);
        dataWipe.setParent(currentCharging);
        weatherChange.setParent(arcGen);
        tempest.setParent(thunderClap, 0.5f);
        tempest.addSkillDep(weatherChange, 0.5f);
        currentWing.setParent(arcGen);

        // arc_gen -> magnetic_manipulation -> magnetic_movement (leaf)
        //                                  -> magnet_cannon -> railgun
        //                                  -> iron_sand_manipulation -> iron_sand_sword_army
        // arc_gen -> ion_sheath (leaf)
        magneticManipulation.setParent(arcGen);
        magneticMovement.setParent(magneticManipulation);
        magnetCannon.setParent(magneticManipulation);
        railgun.setParent(magnetCannon);
        ironSandManipulation.setParent(magneticManipulation);
        ironSandSwordArmy.setParent(ironSandManipulation);
        ionSheath.setParent(arcGen);

        // arc_gen -> electric_sense -> radio_noise -> brain_modding
        // arc_gen -> aim_electric_field -> radio_noise            (radio_noise: 2 parents, electric_sense primary)
        // arc_gen -> body_stimulation -> rampage_dress -> heavenly_garment
        electricSense.setParent(arcGen);
        aimElectricField.setParent(arcGen);
        radioNoise.setParent(electricSense, 0.5f);
        radioNoise.addSkillDep(aimElectricField, 0.5f);
        brainModding.setParent(radioNoise);
        bodyStimulation.setParent(arcGen);
        rampageDress.setParent(bodyStimulation);
        heavenlyGarment.setParent(rampageDress);
    }

    private static Skill skill(String path, int level, SkillPath skillPath, double baseAngleDeg, int siblingIndex, int siblingCount) {
        return skill(new Skill(id(path), level), skillPath, baseAngleDeg, siblingIndex, siblingCount);
    }

    /** Same placement logic as the bare-stub overload above, but for a pre-built {@link Skill}
     *  subclass instance (a real ported effect like {@link ThunderBoltSkill}) instead of a plain stub. */
    private static Skill skill(Skill s, SkillPath skillPath, double baseAngleDeg, int siblingIndex, int siblingCount) {
        s.setPath(skillPath);
        place(s, baseAngleDeg, siblingIndex, siblingCount, s.getLevel());
        return s;
    }

    private static void place(Skill skill, double baseAngleDeg, int siblingIndex, int siblingCount, int level) {
        placeAt(skill, siblingAngle(baseAngleDeg, siblingIndex, siblingCount), level);
    }

    /** A skill placed at an explicit angle rather than the usual sibling fan-out -- for the handful
     *  of skip-edge cases where the generic per-level sibling offset would land exactly on another
     *  level's node (see the call sites' own comments). */
    private static Skill skillAt(String path, int level, SkillPath skillPath, double angleDeg) {
        Skill s = new Skill(id(path), level).setPath(skillPath);
        placeAt(s, angleDeg, level);
        return s;
    }

    /** Same explicit-angle placement as the bare-stub overload above, but for a pre-built
     *  {@link Skill} subclass instance (a real effect like {@link WeatherChangeSkill}) instead of a
     *  plain stub -- mirrors how the sibling-fan {@code skill(Skill, ...)} overload relates to its own
     *  bare-stub {@code skill(String, ...)} counterpart. */
    private static Skill skillAt(Skill s, SkillPath skillPath, double angleDeg) {
        s.setPath(skillPath);
        placeAt(s, angleDeg, s.getLevel());
        return s;
    }

    private static void placeAt(Skill skill, double angleDeg, int level) {
        double rad = Math.toRadians(angleDeg);
        // Midpoint between this level's own zone boundary and the previous level's -- puts the node
        // inside its annular band, not sitting on the boundary ring AbilityDeveloperScreen draws.
        float radiusX = (ZONE_RADIUS_X[level - 1] + ZONE_RADIUS_X[level]) / 2f;
        float radiusY = (ZONE_RADIUS_Y[level - 1] + ZONE_RADIUS_Y[level]) / 2f;
        float x = (float) (CENTER_X + radiusX * Math.cos(rad));
        float y = (float) (CENTER_Y + radiusY * Math.sin(rad));
        skill.setPosition(x - WIDGET_HALF, y - WIDGET_HALF);
    }

    /** Fans siblings at the same level/path across a small arc around the path's base angle so they
     *  don't stack on top of each other -- 2 siblings end up ±13° apart (step 26°), 3 siblings ±50°
     *  apart (step 50°, since {@code index-(count-1)/2.0} spans -1..+1 for a 3-way group instead of
     *  -0.5..+0.5 for a 2-way one). The only 3-way group, Body Electric's level-2 trio, needed a much
     *  wider spread than 2-way groups to clear {@code TOTAL_SIZE}-diameter icons at this level's
     *  radius -- verified by hand against the actual chord distance between adjacent siblings, not
     *  just picked by eye. */
    private static double siblingAngle(double baseAngleDeg, int index, int count) {
        if (count <= 1) {
            return baseAngleDeg;
        }
        double step = count == 2 ? 26 : 50;
        return baseAngleDeg + step * (index - (count - 1) / 2.0);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, path);
    }
}
