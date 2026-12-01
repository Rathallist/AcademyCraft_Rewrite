package org.academycraft.academycraft.ability.vanilla.teleporter;

import java.util.List;
import org.academycraft.academycraft.ability.Category;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.Skill.SkillPath;
import org.academycraft.academycraft.ability.TreeLayout;
import org.academycraft.academycraft.ability.vanilla.teleporter.skill.DimFoldingTheoremSkill;
import org.academycraft.academycraft.ability.vanilla.teleporter.skill.LocationTeleportSkill;
import org.academycraft.academycraft.ability.vanilla.teleporter.skill.AsportSkill;
import org.academycraft.academycraft.ability.vanilla.teleporter.skill.FlashingSkill;
import org.academycraft.academycraft.ability.vanilla.teleporter.skill.FleshRippingSkill;
import org.academycraft.academycraft.ability.vanilla.teleporter.skill.KillPointSkill;
import org.academycraft.academycraft.ability.vanilla.teleporter.skill.MatterAnnihilationSkill;
import org.academycraft.academycraft.ability.vanilla.teleporter.skill.PenetrateTeleportSkill;
import org.academycraft.academycraft.ability.vanilla.teleporter.skill.StringTheorySkill;
import org.academycraft.academycraft.ability.vanilla.teleporter.skill.MarkTeleportSkill;
import org.academycraft.academycraft.ability.vanilla.teleporter.skill.ReplaceSkill;
import org.academycraft.academycraft.ability.vanilla.teleporter.skill.MassTeleportSkill;
import org.academycraft.academycraft.ability.vanilla.teleporter.skill.ThreateningTeleportSkill;

/**
 * Teleporter skill tree -- user rework 2026-12-01 (original skills reused where "same as before").
 * <pre>
 * L1 location_teleport      Other   saved spots, teleport back (original)
 * L1 dim_folding_theorem    Theory  passive: part of Teleporter damage is unblockable
 * L1 threatening_teleport   Other   teleport a held item into a creature (original)
 * L2 mark_teleport          Self    hold to mark, release to teleport (original)
 * L3 mass_teleport          Other   Location Teleport's upgrade: same menu, takes nearby creatures along
 * L3 replace                Replace swap the positions of two entities
 * L3 kill_point             Other   teleport behind a creature
 * L3 space_fluct            Theory  more range
 * L4 penetrate_teleport     Replace through an obstacle (original)
 * L4 matter_annihilation    Replace channel, then annihilate matter in a cube; living things inside take massive damage
 * L4 flashing               Self    original, but no time limit: each jump costs, press again to stop
 * L4 string_theory          Theory  passive: Location / Mass Teleport work across dimensions
 * L5 asport                 Self    perfect teleportation: no range limit, anywhere you can see (cameras, maps too)
 * L5 flesh_ripping          Replace wounds that don't heal
 *
 * location -> kill_point;  location -> mass_teleport;  mark -> flashing -> asport;  dim_folding -> space_fluct -> string_theory;
 * replace -> penetrate / matter_annihilation / flesh_ripping;  threatening -> flesh_ripping (both 50 %).
 * </pre>
 * Theory = SCHOOL COURSES (user 2026-12-01): not learnable in a developer; with the ability level + prerequisite, the
 * student passes the skill's course exam at their school (SchoolService).
 * Path rule (user answer): at level 2 the player KEEPS Self or Replace; the other path is abandoned for good (all its
 * skills), Electromaster-style. Other and Theory are open to everyone. Skill ids are SAVE DATA: never rename.
 * <p>Layout: HORIZONTAL, one column per level, one row band per path (Theory, Self, Other, Replace from the top).
 * Build order level by level: L1-L5 all real (2026-12-01).
 */
public final class TeleporterSkills {

    private static final float ROOT_X = 40, COL = 72;
    private static final float[] COLUMN_X = {0, ROOT_X, ROOT_X + COL, ROOT_X + 2 * COL, ROOT_X + 3 * COL, ROOT_X + 4 * COL};
    private static final float TOP = -132, BOTTOM = 122;
    private static final float THEORY = -110, SELF = -60, OTHER = -10, REPLACE = 70;

    public static final TreeLayout LAYOUT = TreeLayout.horizontal(COLUMN_X, TreeLayout.CENTER_Y + TOP - 14,
            TreeLayout.CENTER_Y + BOTTOM + 18, List.of(
                    label("theory", col(2), THEORY - 18),
                    label("tp_self", col(3), SELF - 18),
                    label("other", col(2), OTHER - 18),
                    label("tp_replace", col(3), REPLACE - 22)));

    private TeleporterSkills() {
    }

    private static TreeLayout.PointLabel label(String key, float x, float rowY) {
        return new TreeLayout.PointLabel("gui.academycraft.ability_developer.path_choice." + key, x, TreeLayout.CENTER_Y + rowY);
    }

    private static float col(int level) {
        return COLUMN_X[level];
    }

    private static Skill at(Skill s, float centreX, float rowY) {
        s.setPosition(centreX - TreeLayout.WIDGET_HALF, TreeLayout.CENTER_Y + rowY - TreeLayout.WIDGET_HALF);
        return s;
    }

    private static Skill stub(String path, int level) {
        return new Skill(Teleporter.skillId(path), level);
    }

    public static void register(Category category) {
        category.setTreeLayout(LAYOUT);
        category.setPathRule(2, 0, true, SkillPath.TP_SELF, SkillPath.TP_REPLACE);

        // Theory
        Skill dimFolding = at(new DimFoldingTheoremSkill(Teleporter.DIM_FOLDING, 1).setSchoolCourse(), col(1), THEORY);
        Skill spaceFluct = at(stub("space_fluct", 3).setCanControl(false).setSchoolCourse(), col(3), THEORY);
        Skill stringTheory = at(new StringTheorySkill(Teleporter.STRING_THEORY, 4).setSchoolCourse(), col(4), THEORY);
        // Self
        Skill mark = at(new MarkTeleportSkill(Teleporter.MARK_TELEPORT, 2).setPath(SkillPath.TP_SELF), col(2), SELF);
        Skill flashing = at(new FlashingSkill(Teleporter.FLASHING, 4).setPath(SkillPath.TP_SELF), col(4), SELF);
        Skill asport = at(new AsportSkill(Teleporter.ASPORT, 5).setPath(SkillPath.TP_SELF), col(5), SELF);
        // Other
        Skill location = at(new LocationTeleportSkill(Teleporter.LOCATION_TELEPORT, 1), col(1), OTHER);
        Skill killPoint = at(new KillPointSkill(Teleporter.KILL_POINT, 3), col(3), OTHER);
        Skill mass = at(new MassTeleportSkill(Teleporter.MASS_TELEPORT, 3), col(3), OTHER + 35);
        Skill threatening = at(new ThreateningTeleportSkill(Teleporter.THREATENING_TELEPORT, 1), col(1), 110);
        // Replace
        Skill replace = at(new ReplaceSkill(Teleporter.REPLACE, 3).setPath(SkillPath.TP_REPLACE), col(3), REPLACE);
        Skill penetrate = at(new PenetrateTeleportSkill(Teleporter.PENETRATE_TELEPORT, 4).setPath(SkillPath.TP_REPLACE), col(4), 45);
        Skill matter = at(new MatterAnnihilationSkill(Teleporter.MATTER_ANNIHILATION, 4).setPath(SkillPath.TP_REPLACE), col(4), 120);
        Skill flesh = at(new FleshRippingSkill(Teleporter.FLESH_RIPPING, 5).setPath(SkillPath.TP_REPLACE), col(5), 80);

        for (Skill s : new Skill[]{location, dimFolding, threatening, mass, mark, replace, killPoint, spaceFluct, penetrate,
                matter, flashing, stringTheory, asport, flesh}) {
            category.addSkill(s);
        }
        killPoint.setParent(location);
        mass.setParent(location);
        flashing.setParent(mark);
        asport.setParent(flashing);
        spaceFluct.setParent(dimFolding);
        stringTheory.setParent(spaceFluct);
        penetrate.setParent(replace);
        matter.setParent(replace);
        flesh.setParent(replace, 0.5f);
        flesh.addSkillDep(threatening, 0.5f);
    }
}
