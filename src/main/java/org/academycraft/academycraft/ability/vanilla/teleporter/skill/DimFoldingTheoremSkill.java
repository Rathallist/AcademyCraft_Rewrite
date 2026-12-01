package org.academycraft.academycraft.ability.vanilla.teleporter.skill;

import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.ability.Skill;

/**
 * Dimension Folding Theorem (L1 passive, "Theory" path; user rework 2026-12-01, replacing the original's crit
 * chance): part of every Teleporter skill's damage folds space instead of striking -- 10% -> 40% with mastery, dealt
 * as {@code academycraft:space_fold}, which no armour, shield, enchantment or Resistance stops. The effect lives in
 * {@code Teleporter.attack}; mastery grows a little with each folded hit.
 */
public class DimFoldingTheoremSkill extends Skill {

    public DimFoldingTheoremSkill(ResourceLocation id, int level) {
        super(id, level);
        setCanControl(false);
    }
}
