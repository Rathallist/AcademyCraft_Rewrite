package org.academycraft.academycraft.ability;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * An ability "faction" / skill line (e.g. Electromaster, Meltdowner) — a named collection of
 * {@link Skill}s a player can progress through once they've chosen this category.
 * <p>
 * Mirrors {@code cn.academy.ability.Category} from the original mod
 * (reference/AcademyCraft-original/src/main/java/cn/academy/ability/Category.java), minus
 * config-driven tuning, which doesn't exist yet in this rewrite.
 */
public class Category {

    private final ResourceLocation id;
    private final List<Skill> skills = new ArrayList<>();

    // Real per-category RGBA tint (0-255 each) for the ability-mode screen vignette (see
    // client.AbilityModeOverlay) -- mirrors the original's Category.setColorStyle/getColorStyle,
    // real values copied from each Cat*.java's own constructor call (not invented): Electromaster
    // (20,113,208,100), Meltdowner (126,255,132,80), Teleporter (164,164,164,145). Defaults to
    // fully transparent (alpha 0) for any category that never calls setColorStyle -- matches the
    // original's Vecmanip, which explicitly sets color with alpha 0 (i.e. disabled).
    private int colorR, colorG, colorB, colorA = 0;

    public Category(ResourceLocation id) {
        this.id = id;
    }

    public void setColorStyle(int r, int g, int b, int a) {
        this.colorR = r;
        this.colorG = g;
        this.colorB = b;
        this.colorA = a;
    }

    public int getColorR() {
        return colorR;
    }

    public int getColorG() {
        return colorG;
    }

    public int getColorB() {
        return colorB;
    }

    public int getColorA() {
        return colorA;
    }

    public ResourceLocation getId() {
        return id;
    }

    public String getTranslationKey() {
        return "ability.category." + id.getNamespace() + "." + id.getPath() + ".name";
    }

    /** {@code textures/abilities/<category>/icon_overlay.png} -- the small logo docked at the end
     *  of the CP bar (see {@code client.AbilityModeOverlay}), matching the original's
     *  {@code Category.getOverlayIcon()} and {@link Skill#getIconTexture()}'s same asset-layout
     *  convention. */
    public ResourceLocation getOverlayIconTexture() {
        return ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "textures/abilities/" + id.getPath() + "/icon_overlay.png");
    }

    public void addSkill(Skill skill) {
        if (skills.stream().anyMatch(s -> s.getId().equals(skill.getId()))) {
            throw new IllegalArgumentException("Duplicate skill id " + skill.getId() + " in category " + id);
        }
        skills.add(skill);
        skill.setCategory(this);
    }

    public List<Skill> getSkills() {
        return Collections.unmodifiableList(skills);
    }

    private TreeLayout treeLayout = TreeLayout.ELECTROMASTER;

    /** Developer-screen tree decoration (rings, dividers, section labels). */
    public TreeLayout getTreeLayout() {
        return treeLayout;
    }

    public Category setTreeLayout(TreeLayout layout) {
        this.treeLayout = layout;
        return this;
    }

    // ---- abandon-a-path rule (per category since the Teleporter rework, 2026-12-01) ----
    // Electromaster: at level 3 abandon 1 of 3 paths, which locks its level 4-5 skills.
    // Teleporter:    at level 2 KEEP Self or Replace; the other path is locked entirely.
    private int pathChoiceLevel = 3;
    private int pathLockAboveLevel = 3;
    private boolean pathChoiceKeeps = false;
    private List<Skill.SkillPath> pathChoices = List.of(Skill.SkillPath.ELECTROKINETIC, Skill.SkillPath.MAGNETISM,
            Skill.SkillPath.BODY_ELECTRIC);

    /**
     * {@code choiceLevel}: level at which the choice is forced. Skills of the abandoned path ABOVE
     * {@code lockAboveLevel} become unlearnable / unusable. {@code keeps}: the player picks the path to KEEP (the
     * others are abandoned) instead of the one to abandon (only meaningful with 2 choices).
     */
    public Category setPathRule(int choiceLevel, int lockAboveLevel, boolean keeps, Skill.SkillPath... choices) {
        this.pathChoiceLevel = choiceLevel;
        this.pathLockAboveLevel = lockAboveLevel;
        this.pathChoiceKeeps = keeps;
        this.pathChoices = List.of(choices);
        return this;
    }

    public int getPathChoiceLevel() {
        return pathChoiceLevel;
    }

    public int getPathLockAboveLevel() {
        return pathLockAboveLevel;
    }

    public boolean isPathChoiceKeeps() {
        return pathChoiceKeeps;
    }

    public List<Skill.SkillPath> getPathChoices() {
        return pathChoices;
    }

    /** Translation key prefix of the path-choice modal's title/desc (category-specific text). */
    public String getPathChoiceKey(String part) {
        return "gui.academycraft.ability_developer.path_choice." + part + (id.getPath().equals("electromaster") ? "" : "." + id.getPath());
    }

    /** Does this category use the abandon-a-path rule (any skill on a {@link Skill.SkillPath})? */
    public boolean hasPaths() {
        return skills.stream().anyMatch(s -> s.getPath() != null);
    }

    public List<Skill> getSkillsOfLevel(int level) {
        return skills.stream().filter(s -> s.getLevel() == level).toList();
    }

    /**
     * How fast skill exp converts into level progress. The original reads this per-category from
     * a HOCON config file (reference/AcademyCraft-original/.../Category.java:137-139) — hardcoded
     * to 1.0 until config support is ported.
     */
    public float getProgIncrRate() {
        return 1.0f;
    }

    @Override
    public String toString() {
        return "Category[" + id + "]";
    }
}
