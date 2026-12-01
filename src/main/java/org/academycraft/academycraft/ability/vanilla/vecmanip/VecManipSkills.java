package org.academycraft.academycraft.ability.vanilla.vecmanip;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.Category;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.TreeLayout;
import org.academycraft.academycraft.ability.vanilla.vecmanip.skill.AccelerationSkill;
import org.academycraft.academycraft.ability.vanilla.vecmanip.skill.AnalysedSkill;
import org.academycraft.academycraft.ability.vanilla.vecmanip.skill.BloodFlowSkill;
import org.academycraft.academycraft.ability.vanilla.vecmanip.skill.RavineSkill;
import org.academycraft.academycraft.ability.vanilla.vecmanip.skill.TactileShootSkill;
import org.academycraft.academycraft.ability.vanilla.vecmanip.skill.EarthquakeSkill;
import org.academycraft.academycraft.ability.vanilla.vecmanip.skill.FlightSkill;
import org.academycraft.academycraft.ability.vanilla.vecmanip.skill.KineticEarthSkill;
import org.academycraft.academycraft.ability.vanilla.vecmanip.skill.PlasmaSphereSkill;
import org.academycraft.academycraft.ability.vanilla.vecmanip.skill.PillarSkill;
import org.academycraft.academycraft.ability.vanilla.vecmanip.skill.VecToggleSkill;
import org.academycraft.academycraft.ability.vanilla.vecmanip.skill.VectorAnalysisSkill;
import org.academycraft.academycraft.ability.vanilla.vecmanip.skill.ZoneSkill;

/**
 * Vector Manipulation (Accelerator) skill tree -- user design 2026-11-15 (memory academycraft_vector_manipulation).
 * No abandon-a-path rule (skills have no SkillPath). Skill ids are SAVE DATA: never rename.
 * <p>
 * HORIZONTAL tree (user: "start from the left and go toward the right"): Vector Analysis is the root on the left, one
 * column per level, one row band per section; the analysis-unlocked skills (light, sound, heat) sit LEFT of the root.
 * <pre>
 * analysis -> deviation -> redirection -> plasma_sphere        (DEFENCE)
 * analysis -> earthquake -> ravine -> plasma_sphere             (GROUND)
 * analysis -> earthquake -> pillar_from_under
 * analysis -> tactile_strength -> tactile_shoot -> kinetic_earth (STRENGTH)
 * analysis -> tactile_strength -> blood_flow_control
 * analysis -> acceleration -> flight -> kinetic_earth            (MOVEMENT)
 * analysis -> light_block / sound_block / heat_mastery          (left; need LIGHT / SOUND / FIRE+HEAT fully analysed)
 * </pre>
 * Two-prerequisite skills (plasma_sphere, kinetic_earth) follow the project rule: each prerequisite at 50% exp, BOTH
 * required.
 */
public final class VecManipSkills {

    /** Column x (tree-local, widget centre) per level; the root column is level 1. */
    private static final float ROOT_X = 40, COL = 72;
    private static final float[] COLUMN_X = {0, ROOT_X, ROOT_X + COL, ROOT_X + 2 * COL, ROOT_X + 3 * COL, ROOT_X + 4 * COL};
    /** Row centres (tree-local y offsets from the canvas middle). */
    // Spread 2026-11-18 (user: pillar too close to earthquake, blood flow too close to tactile_shoot). Nodes are 24 px.
    private static final float DEFENCE = -105, GROUND = -60, GROUND_2 = -20, STRENGTH = 22, STRENGTH_2 = 60, MOVEMENT = 100;
    private static final float LEFT_X = ROOT_X - 66;

    /** No section labels (user 2026-11-15): just the level columns. */
    public static final TreeLayout LAYOUT = TreeLayout.horizontal(COLUMN_X, TreeLayout.CENTER_Y + DEFENCE - 22, TreeLayout.CENTER_Y + MOVEMENT + 18,
            List.of());

    private VecManipSkills() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, path);
    }

    /** Places a node with its centre at column x / row y (tree-local). */
    private static Skill at(Skill s, float centreX, float rowY) {
        s.setPosition(centreX - TreeLayout.WIDGET_HALF, TreeLayout.CENTER_Y + rowY - TreeLayout.WIDGET_HALF);
        return s;
    }

    private static float col(int level) {
        return COLUMN_X[level];
    }

    public static void register(Category category) {
        category.setTreeLayout(LAYOUT);
        Skill analysis = at(new VectorAnalysisSkill(id("vector_analysis"), 1), col(1), 0);
        // Deviation is level 1 too: half a column right of the root, on the defence row.
        Skill deviation = at(new VecToggleSkill(id("deviation"), 1, VecToggleSkill.Kind.DEVIATION), col(1) + COL / 2, DEFENCE);
        Skill tactile = at(new VecToggleSkill(id("tactile_strength"), 2, VecToggleSkill.Kind.TACTILE), col(2), STRENGTH);
        Skill acceleration = at(new AccelerationSkill(id("acceleration"), 2), col(2), MOVEMENT);
        Skill redirection = at(new VecToggleSkill(id("redirection"), 3, VecToggleSkill.Kind.REDIRECTION), col(3), DEFENCE);
        Skill earthquake = at(new EarthquakeSkill(id("earthquake"), 3), col(3), GROUND);
        Skill pillar = at(new PillarSkill(id("pillar_from_under"), 3), col(3), GROUND_2);
        Skill flight = at(new FlightSkill(id("flight"), 3), col(3), MOVEMENT);
        // tactile_shoot sits BELOW blood flow so the flight -> kinetic_earth link passes under it, not through blood flow.
        Skill tactileShoot = at(new TactileShootSkill(id("tactile_shoot"), 4), col(4), STRENGTH_2);
        Skill bloodFlow = at(new BloodFlowSkill(id("blood_flow_control"), 4), col(4), STRENGTH);
        Skill ravine = at(new RavineSkill(id("ravine"), 4), col(4), GROUND);
        Skill plasma = at(new PlasmaSphereSkill(id("plasma_sphere"), 5), col(5), (DEFENCE + GROUND) / 2);
        Skill kinetic = at(new KineticEarthSkill(id("kinetic_earth"), 5), col(5), (STRENGTH_2 + MOVEMENT) / 2);
        // Left of the root: unlocked by fully analysing their vectors (level 3).
        Skill lightBlock = at(new ZoneSkill(id("light_block"), 3, true), LEFT_X, -36);
        Skill soundBlock = at(new ZoneSkill(id("sound_block"), 3, false), LEFT_X, 0);
        Skill heatMastery = at(new AnalysedSkill(id("heat_mastery"), 3, VectorKind.FIRE, VectorKind.HEAT), LEFT_X, 36);

        for (Skill s : new Skill[]{analysis, deviation, tactile, acceleration, redirection, earthquake, pillar, flight,
                tactileShoot, bloodFlow, ravine, plasma, kinetic, lightBlock, soundBlock, heatMastery}) {
            category.addSkill(s);
        }
        deviation.setParent(analysis);
        tactile.setParent(analysis);
        acceleration.setParent(analysis);
        earthquake.setParent(analysis);
        redirection.setParent(deviation);
        pillar.setParent(earthquake);
        flight.setParent(acceleration);
        tactileShoot.setParent(tactile);
        bloodFlow.setParent(tactile);
        ravine.setParent(earthquake);
        plasma.setParent(redirection, 0.5f);
        plasma.addSkillDep(ravine, 0.5f);
        kinetic.setParent(flight, 0.5f);
        kinetic.addSkillDep(tactileShoot, 0.5f);
        lightBlock.setParent(analysis);
        soundBlock.setParent(analysis);
        heatMastery.setParent(analysis);
    }
}
