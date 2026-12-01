package org.academycraft.academycraft.ability;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.data.AbilityData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * A single node in a {@link Category}'s skill tree.
 * <p>
 * Mirrors {@code cn.academy.ability.Skill} from the original mod
 * (reference/AcademyCraft-original/src/main/java/cn/academy/ability/Skill.java), minus the
 * {@code Controllable}/key-binding behavior, which has no meaning until an ability line actually
 * has activatable skills.
 */
public class Skill {

    public record Dependency(Skill skill, float requiredExp) {
    }

    /**
     * Which of the Electromaster rework's three branches (post-level-2) a skill belongs to.
     * {@code null} for the level-1 root and for any skill outside a branching category. Used by
     * {@link org.academycraft.academycraft.ability.data.AbilityData#getAbandonedPath()} gating
     * (see {@link LearningHelper}) — once a path is abandoned at level 3, its level 4/5 skills
     * become permanently unlearnable.
     */
    public enum SkillPath {
        ELECTROKINETIC, MAGNETISM, BODY_ELECTRIC,
        /** Teleporter rework (2026-12-01): at level 2 the player keeps Self OR Replace (the other is abandoned). */
        TP_SELF, TP_REPLACE;

        /** Stable id for persistence ({@code academycraft:electrokinetic} etc.) -- see
         *  {@link org.academycraft.academycraft.ability.data.AbilityData}'s codec. */
        public ResourceLocation id() {
            return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, name().toLowerCase(Locale.ROOT));
        }

        public static SkillPath fromId(ResourceLocation id) {
            for (SkillPath path : values()) {
                if (path.id().equals(id)) {
                    return path;
                }
            }
            return null;
        }
    }

    private final ResourceLocation id;
    private final int level;
    private Category category;

    private Skill parent;
    private float parentRequiredExp;
    private final List<Dependency> dependencies = new ArrayList<>();

    private float guiX;
    private float guiY;

    private SkillPath path;

    // Mirrors the original's `protected boolean canControl = true` -- whether this skill can be
    // bound into a preset slot at all (see PresetData/PresetEditScreen). Most skills leave this at
    // the default; the original only flips it for skills with no standalone activation of their
    // own (e.g. passive "generic" skills like mind_course/brain_course).
    private boolean canControl = true;

    public Skill(ResourceLocation id, int level) {
        if (level < 1 || level > 5) {
            throw new IllegalArgumentException("Skill level must be between 1 and 5, got " + level);
        }
        this.id = id;
        this.level = level;
    }

    public Skill setCanControl(boolean canControl) {
        this.canControl = canControl;
        return this;
    }

    public boolean canControl() {
        return canControl;
    }

    public Skill setPath(SkillPath path) {
        this.path = path;
        return this;
    }

    public SkillPath getPath() {
        return path;
    }

    void setCategory(Category category) {
        this.category = category;
    }

    public ResourceLocation getId() {
        return id;
    }

    public int getLevel() {
        return level;
    }

    public Category getCategory() {
        return category;
    }

    public Skill setParent(Skill parent, float requiredExp) {
        if (this.parent != null) {
            throw new IllegalStateException("Skill " + id + " already has a parent (" + this.parent.getId() + ")");
        }
        this.parent = parent;
        this.parentRequiredExp = requiredExp;
        return this;
    }

    /** Same as {@link #setParent(Skill, float)} but defaulted to full (1.0) required exp -- the
     * project-wide rule (2026-08 rework, not the original's own convention) is that a skill needs
     * its prerequisite(s) at 100% exp before it unlocks, split evenly (1.0/N) only when a skill has
     * N total linked prerequisites (parent + any {@link #addSkillDep} deps combined). Use the
     * 2-arg overload directly for that split case; this bare overload is for the common single-
     * prerequisite case so call sites don't need to spell out "1.0f" every time. */
    public Skill setParent(Skill parent) {
        return setParent(parent, 1.0f);
    }

    public Skill getParent() {
        return parent;
    }

    public float getParentRequiredExp() {
        return parentRequiredExp;
    }

    public Skill addSkillDep(Skill skill, float requiredExp) {
        dependencies.add(new Dependency(skill, requiredExp));
        return this;
    }

    public List<Dependency> getDependencies() {
        return Collections.unmodifiableList(dependencies);
    }

    public Skill setPosition(float x, float y) {
        this.guiX = x;
        this.guiY = y;
        return this;
    }

    public float getGuiX() {
        return guiX;
    }

    public float getGuiY() {
        return guiY;
    }

    /**
     * Extra condition beyond level + prerequisites (default none) -- e.g. Vector Manipulation's light / sound / heat
     * skills need their vector FULLY analysed. Checked wherever learning is (LearningHelper.canLearn(Player, ...)).
     */
    public boolean extraRequirementMet(net.minecraft.world.entity.player.Player player) {
        return !schoolCourse;
    }

    /** Shown in the developer when {@link #extraRequirementMet} is false (null = nothing to show). */
    @javax.annotation.Nullable
    public net.minecraft.network.chat.Component extraRequirementText() {
        return schoolCourse ? net.minecraft.network.chat.Component.translatable("ability.academycraft.school_course_hint") : null;
    }

    // School course (Teleporter Theory path, user 2026-12-01): never learned in a developer -- taught at a school:
    // once the ability level and prerequisites allow it, the student passes the skill's course exam (SchoolService).
    private boolean schoolCourse;

    public Skill setSchoolCourse() {
        this.schoolCourse = true;
        return this;
    }

    public boolean isSchoolCourse() {
        return schoolCourse;
    }

    public String getTranslationKey() {
        return "ability.skill." + id.getNamespace() + "." + id.getPath() + ".name";
    }

    public String getDescriptionKey() {
        return "ability.skill." + id.getNamespace() + "." + id.getPath() + ".desc";
    }

    /** {@code textures/abilities/<category>/skills/<id>.png}, matching the original's asset layout. */
    public ResourceLocation getIconTexture() {
        return ResourceLocation.fromNamespaceAndPath(id.getNamespace(),
                "textures/abilities/" + category.getId().getPath() + "/skills/" + id.getPath() + ".png");
    }

    /**
     * Server-side hook for skills with a real bound-key effect (see
     * {@code network.PayloadHandler}'s {@code TriggerAbilityKey} handler, which calls this whenever
     * the player presses a preset-bound ability key). Mirrors the original's per-skill
     * {@code Skill.activate(ClientRuntime, int)} / server {@code Context} split, collapsed here into
     * one server-authoritative call since this port has no client-runtime skill-execution framework.
     * <p>
     * Returns {@code false} by default -- "not implemented yet" -- which the caller falls back to a
     * placeholder chat message for. A skill overriding this and returning {@code true} is expected
     * to have already applied its own effects (damage, exp via {@link AbilityData#addSkillExp},
     * cooldown, sound) and to have synced any mutated attachment itself.
     */
    public boolean activate(ServerPlayer player, AbilityData data) {
        return false;
    }

    /**
     * {@code true} for a "hold to charge, release to fire" skill (e.g. {@code ThunderClapSkill}) --
     * routed through {@link org.academycraft.academycraft.ability.ChannelTracker}'s
     * start/tick/end lifecycle below instead of the single-press {@link #activate} above. See
     * {@code network.PayloadHandler}'s {@code TriggerAbilityKey}/{@code ChannelEnd} handlers for
     * exactly where the branch happens -- a channeled skill should leave {@link #activate}
     * un-overridden (it's never called for one).
     */
    public boolean isChanneled() {
        return false;
    }

    /**
     * Fired once when the player starts holding a bound key for this (channeled) skill. Returning
     * {@code false} aborts before a session is even created (e.g. on cooldown) -- mirrors
     * {@link #activate}'s own up-front gating, just split out since a channeled skill's real payoff
     * happens in {@link #onChannelEnd}, not here.
     */
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        return true;
    }

    /**
     * Fired every server tick while a channel session is active, via {@code ChannelTracker.tick}
     * (driven by the same {@code PlayerTickEvent.Post} listener {@code DevelopData} already uses).
     * {@code elapsedTicks} counts from 1. Returning {@code false} ends the session THIS tick (e.g. a
     * charge-time cap) and immediately calls {@link #onChannelEnd} with that same tick count --
     * equally reachable by the player releasing the key early, which calls {@link #onChannelEnd}
     * directly instead.
     */
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        return false;
    }

    /**
     * Fired once a channel session ends, either because {@link #onChannelTick} returned
     * {@code false} (auto-cap) or the player released the key. {@code elapsedTicks} is however long
     * the key was actually held -- a skill with a minimum charge time should check it here and
     * simply do nothing below that threshold (matches the original's "released too early, no
     * effect" behavior) rather than that being handled generically by the tracker.
     */
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
    }

    @Override
    public String toString() {
        return "Skill[" + id + "]";
    }
}
