package org.academycraft.academycraft.ability.vanilla.meltdowner;

import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.ability.Category;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.TreeLayout;
import org.academycraft.academycraft.ability.vanilla.meltdowner.skill.ElectronBombSkill;
import org.academycraft.academycraft.ability.vanilla.meltdowner.skill.LightShieldSkill;
import org.academycraft.academycraft.ability.vanilla.meltdowner.skill.ParticleWaveCannonSkill;

import java.util.List;

/**
 * Meltdowner skill tree -- user rework 2026-11-18 (NOT the original's tree; original sources reused where a skill maps
 * onto one: ElectronBomb, LightShield, RayBarrage -> silicon_burn, JetEngine -> rocket_engine, ElectronMissile ->
 * electron_field, Meltdowner). Mining rays / Scatter Bomb / Radiation Intensify are not part of the rework.
 * <pre>
 * L1 electron_bomb              attack: middle range
 * L2 particle_wave_cannon       attack: long-range beam
 * L2 light_shield               defence: disintegrates projectiles, blocks shockwaves
 * L3 multi_electron_assault     attack: like the cannon, up to 5 beams at once
 * L3 silicon_burn               attack/tools: silicon tools scatter the beam in many directions over a large zone
 * L4 rocket_engine              mobility: explosive high-speed movement; self-harm chance shrinks with mastery
 * L4 electron_field             defence: floating electron mines in a wide zone around you
 * L4 electron_body_constitution passive: like AIM Electric Field, vs electric + electron (meltdowner) attacks
 * L4 unstable_state             boost: Meltdowner abilities grow stronger at low HP
 * L5 meltdowner                 attack: the original
 * L5 hard_electron_construct    creation/boost: electron arm (bare hand = right tool for any block + a weapon),
 *                               a particle wall on use, a foothold when used in the air
 *
 * electron_bomb -> particle_wave_cannon -> multi_electron_assault -> meltdowner
 * electron_bomb -> particle_wave_cannon -> silicon_burn           -> meltdowner
 * electron_bomb -> rocket_engine -> electron_field                -> meltdowner   (meltdowner: all three at 50 %)
 * electron_bomb -> light_shield -> hard_electron_construct
 * unstable_state -> hard_electron_construct                                       (construct: both at 50 %)
 * electron_body_constitution, unstable_state: no prerequisite, level only (user answer).
 * </pre>
 * Every attack needs a little charge before it fires and fires in one direction unless a silicon tool scatters it
 * (see {@link Meltdowner}). Build order like Vector Manipulation: L1-L4 accepted, L5 built 2026-11-18 --
 * skills not built yet are plain {@link Skill} stubs (learnable, "not implemented" when used).
 * <p>
 * Layout: HORIZONTAL, one column per level; positions checked so no link passes within 23 px of another node.
 */
public final class MeltdownerSkills {

    private static final float ROOT_X = 40, COL = 72;
    private static final float[] COLUMN_X = {0, ROOT_X, ROOT_X + COL, ROOT_X + 2 * COL, ROOT_X + 3 * COL, ROOT_X + 4 * COL};
    private static final float TOP = -110, BOTTOM = 130;

    public static final TreeLayout LAYOUT = TreeLayout.horizontal(COLUMN_X, TreeLayout.CENTER_Y + TOP - 22,
            TreeLayout.CENTER_Y + BOTTOM + 18, List.of());

    private MeltdownerSkills() {
    }

    private static ResourceLocation id(String path) {
        return Meltdowner.skillId(path);
    }

    private static Skill at(Skill s, float centreX, float rowY) {
        s.setPosition(centreX - TreeLayout.WIDGET_HALF, TreeLayout.CENTER_Y + rowY - TreeLayout.WIDGET_HALF);
        return s;
    }

    private static float col(int level) {
        return COLUMN_X[level];
    }

    public static void register(Category category) {
        category.setTreeLayout(LAYOUT);
        Skill bomb = at(new ElectronBombSkill(id("electron_bomb"), 1), col(1), 0);
        Skill cannon = at(new ParticleWaveCannonSkill(id("particle_wave_cannon"), 2), col(2), -70);
        Skill shield = at(new LightShieldSkill(id("light_shield"), 2), col(2), 70);
        Skill multi = at(new org.academycraft.academycraft.ability.vanilla.meltdowner.skill.MultiElectronAssaultSkill(id("multi_electron_assault"), 3), col(3), TOP);
        Skill silicon = at(new org.academycraft.academycraft.ability.vanilla.meltdowner.skill.SiliconBurnSkill(id("silicon_burn"), 3), col(3), -40);
        Skill rocket = at(new org.academycraft.academycraft.ability.vanilla.meltdowner.skill.RocketEngineSkill(id("rocket_engine"), 4), col(4), 0);
        // electron_field follows rocket_engine at the same level: half a column further right.
        Skill field = at(new org.academycraft.academycraft.ability.vanilla.meltdowner.skill.ElectronFieldSkill(id("electron_field"), 4), col(4) + COL / 2, -40);
        Skill constitution = at(new org.academycraft.academycraft.ability.vanilla.meltdowner.skill.ElectronBodyConstitutionSkill(id("electron_body_constitution"), 4), col(4), 55);
        Skill unstable = at(new org.academycraft.academycraft.ability.vanilla.meltdowner.skill.UnstableStateSkill(id("unstable_state"), 4), col(4), BOTTOM);
        Skill meltdowner = at(new org.academycraft.academycraft.ability.vanilla.meltdowner.skill.MeltdownerSkill(id("meltdowner"), 5), col(5), -90);
        Skill construct = at(new org.academycraft.academycraft.ability.vanilla.meltdowner.skill.HardElectronConstructSkill(id("hard_electron_construct"), 5), col(5), 105);

        for (Skill s : new Skill[]{bomb, cannon, shield, multi, silicon, rocket, field, constitution, unstable, meltdowner, construct}) {
            category.addSkill(s);
        }
        cannon.setParent(bomb);
        shield.setParent(bomb);
        rocket.setParent(bomb);
        multi.setParent(cannon);
        silicon.setParent(cannon);
        field.setParent(rocket);
        meltdowner.setParent(multi, 0.5f);
        meltdowner.addSkillDep(silicon, 0.5f);
        meltdowner.addSkillDep(field, 0.5f);
        construct.setParent(shield, 0.5f);
        construct.addSkillDep(unstable, 0.5f);
    }
}
