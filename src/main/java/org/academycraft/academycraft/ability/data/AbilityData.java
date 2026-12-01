package org.academycraft.academycraft.ability.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.ability.Category;
import org.academycraft.academycraft.ability.CategoryManager;
import org.academycraft.academycraft.ability.Skill;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Per-player ability progression: which {@link Category} (if any) the player has joined, their
 * level within it, and per-skill learn state/progress.
 * <p>
 * Mirrors {@code cn.academy.datapart.AbilityData} from the original mod
 * (reference/AcademyCraft-original/src/main/java/cn/academy/datapart/AbilityData.java), with the
 * original's {@code BitSet learnedSkills} + {@code float[] skillExps} (indexed positionally, tied
 * to registration order) replaced by a single {@code Map<ResourceLocation, Float>} keyed by stable
 * skill id: presence in the map means the skill is learned, and the value is its 0-1 progress.
 * <p>
 * Attached to {@link net.minecraft.world.entity.player.Player} via
 * {@link org.academycraft.academycraft.ability.ModAttachments#ABILITY_DATA}.
 */
public final class AbilityData {

    public static final int MAX_LEVEL = 5;

    @Nullable
    private ResourceLocation category;
    private int level;
    private float expAddedThisLevel;
    private final Map<ResourceLocation, Float> skillExp;
    @Nullable
    private ResourceLocation abandonedPath;

    public AbilityData() {
        this(null, 0, 0f, new HashMap<>(), null);
    }

    private AbilityData(@Nullable ResourceLocation category, int level, float expAddedThisLevel,
                         Map<ResourceLocation, Float> skillExp, @Nullable ResourceLocation abandonedPath) {
        this.category = category;
        this.level = level;
        this.expAddedThisLevel = expAddedThisLevel;
        this.skillExp = new HashMap<>(skillExp);
        this.abandonedPath = abandonedPath;
    }

    public static final Codec<AbilityData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.optionalFieldOf("category").forGetter(d -> Optional.ofNullable(d.category)),
            Codec.INT.fieldOf("level").forGetter(d -> d.level),
            Codec.FLOAT.fieldOf("exp_added_this_level").forGetter(d -> d.expAddedThisLevel),
            Codec.unboundedMap(ResourceLocation.CODEC, Codec.FLOAT).fieldOf("skill_exp").forGetter(d -> d.skillExp),
            ResourceLocation.CODEC.optionalFieldOf("abandoned_path").forGetter(d -> Optional.ofNullable(d.abandonedPath))
    ).apply(instance, (category, level, exp, skillExp, abandonedPath) ->
            new AbilityData(category.orElse(null), level, exp, skillExp, abandonedPath.orElse(null))));

    public static final StreamCodec<RegistryFriendlyByteBuf, AbilityData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC), d -> Optional.ofNullable(d.category),
            ByteBufCodecs.VAR_INT, d -> d.level,
            ByteBufCodecs.FLOAT, d -> d.expAddedThisLevel,
            ByteBufCodecs.map(HashMap::new, ResourceLocation.STREAM_CODEC, ByteBufCodecs.FLOAT), d -> d.skillExp,
            ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC), d -> Optional.ofNullable(d.abandonedPath),
            (category, level, exp, skillExp, abandonedPath) ->
                    new AbilityData(category.orElse(null), level, exp, skillExp, abandonedPath.orElse(null))
    );

    @Nullable
    public ResourceLocation getCategory() {
        return category;
    }

    public boolean hasCategory() {
        return category != null;
    }

    public int getLevel() {
        return level;
    }

    /**
     * Assigns the player's category for the first time and sets them to level 1. Mirrors the
     * "first-ever level up = category selection" branch of the original's
     * {@code DevelopActionLevel.onLearned}.
     */
    public void assignCategory(ResourceLocation categoryId) {
        if (this.category != null) {
            throw new IllegalStateException("Category already assigned: " + this.category);
        }
        this.category = categoryId;
        this.level = 1;
        this.expAddedThisLevel = 0f;
    }

    /**
     * Whether the player has accumulated enough level progress to advance. Once a category has
     * skills at the player's current level (via {@link Category#getSkillsOfLevel}), this requires
     * real {@link #getLevelProgress()} == 1. Until then (categories are still empty in this phase)
     * there is nothing to gate against, so progress is treated as already satisfied.
     */
    public boolean canLevelUp() {
        return category != null && level > 0 && level < MAX_LEVEL && getLevelProgress() >= 1f;
    }

    public void levelUp() {
        if (!canLevelUp()) {
            throw new IllegalStateException("Cannot level up right now");
        }
        level++;
        expAddedThisLevel = 0f;
    }

    /**
     * Debug-only: force the player straight to a given level, bypassing {@link #canLevelUp()}'s exp
     * gate entirely (unlike {@link #levelUp()}, which only ever advances one level at a time and
     * only once real progress is full). Used by {@code AcademyDebugCommand}'s {@code level set} to
     * jump to a level for testing level-gated content (e.g. the Electromaster tree's per-level node
     * visibility) without grinding skill exp through every intervening level. Requires a category
     * already assigned -- there's no level to set without one -- and clamps to {@code [1, MAX_LEVEL]}
     * rather than rejecting an out-of-range value, since the command's own argument type already
     * restricts the range and a hard failure here would just be friction for a debug tool.
     */
    public void setLevel(int level) {
        if (category == null) {
            throw new IllegalStateException("No category assigned");
        }
        this.level = Math.max(1, Math.min(MAX_LEVEL, level));
        this.expAddedThisLevel = 0f;
    }

    /**
     * Overwrites the category and level directly, bypassing {@link #assignCategory}/{@link #levelUp}'s
     * preconditions. Used only by the Reset develop action ({@code ability.develop.action.DevelopActionReset}),
     * which validates its own constraints (level/tier/coil/factor, see {@code canReset}) before
     * calling this. Learned-skill exp for the OLD category is left untouched, matching the
     * original's own {@code DevelopActionReset.onLearned} — any exp keyed to the old category's
     * skill ids just becomes inert rather than being explicitly cleared.
     */
    /** Category reset (Developer + Magnetic Coil + Induction Factor): new (or the same) category at
     *  {@code newLevel}, with learned skills and the abandoned-path choice wiped -- a fresh start, like
     *  the original's setCategory, so a same-category reset lets you choose different paths. */
    public void resetTo(ResourceLocation newCategory, int newLevel) {
        this.category = newCategory;
        this.level = newLevel;
        this.expAddedThisLevel = 0f;
        this.skillExp.clear();
        this.abandonedPath = null;
    }

    public float getLevelProgress() {
        if (category == null || level <= 0 || level >= MAX_LEVEL) {
            return 0f;
        }
        int total = getLevelTotalExp();
        if (total <= 0) {
            return 1f;
        }
        // Matches the original's asymmetric threshold: level 4 needs proportionally more progress
        // than levels 1-3 before the next level is reachable.
        float scale = level == 4 ? 1.333f : 0.666f;
        return Math.max(0f, Math.min(1f, expAddedThisLevel / (total * scale)));
    }

    private int getLevelTotalExp() {
        if (category == null) {
            return 0;
        }
        Category cat = CategoryManager.INSTANCE.get(category);
        return cat == null ? 0 : cat.getSkillsOfLevel(level).size();
    }

    @Nullable
    public ResourceLocation getAbandonedPath() {
        return abandonedPath;
    }

    /**
     * One-time choice made once {@link #getLevel()} reaches 3 (see the Ability Developer screen's
     * {@code PATH_CHOICE} modal) -- permanently excludes the named path's level 4/5 skills from
     * {@link org.academycraft.academycraft.ability.LearningHelper}. Never overwritable once set.
     */
    public void setAbandonedPath(ResourceLocation path) {
        if (this.abandonedPath != null) {
            throw new IllegalStateException("Abandoned path already chosen: " + this.abandonedPath);
        }
        this.abandonedPath = path;
    }

    /** Set while controlling a Radio Noise clone: the clone's skill use mustn't train (or teach) your
     *  own skills -- addSkillExp would otherwise auto-learn a skill only the clone has access to.
     *  Transient: possession always ends before a save/after a load (see PossessionManager). */
    private transient boolean expFrozen;

    public void setExpFrozen(boolean frozen) {
        this.expFrozen = frozen;
    }

    public boolean isSkillLearned(ResourceLocation skillId) {
        return skillExp.containsKey(skillId);
    }

    public float getSkillExp(ResourceLocation skillId) {
        return skillExp.getOrDefault(skillId, 0f);
    }

    public void learnSkill(Skill skill) {
        skillExp.putIfAbsent(skill.getId(), 0f);
    }

    /**
     * Adds skill-usage progress, implicitly learning the skill if it wasn't already (mirrors the
     * original's {@code AbilityData.addSkillExp}), and feeds a portion of it into level progress.
     */
    public void addSkillExp(Skill skill, float amount) {
        if (category == null || expFrozen) {
            return;
        }
        ResourceLocation skillId = skill.getId();
        if (!isSkillLearned(skillId)) {
            learnSkill(skill);
        }
        float current = skillExp.getOrDefault(skillId, 0f);
        float updated = Math.min(1f, current + amount);
        skillExp.put(skillId, updated);
        float consumed = updated - current;

        Category cat = CategoryManager.INSTANCE.get(category);
        if (cat != null) {
            expAddedThisLevel += consumed * cat.getProgIncrRate();
        }
    }

    public Map<ResourceLocation, Float> getLearnedSkills() {
        return java.util.Collections.unmodifiableMap(skillExp);
    }

    /**
     * Every learned skill in the joined category that can be bound into a preset slot. Mirrors the
     * original's {@code AbilityData.getControllableSkillList} ({@code s.canControl() &&
     * isSkillLearned(s)}) -- feeds {@code client.screen.PresetEditScreen}'s slot selector.
     */
    public java.util.List<Skill> getControllableSkillList() {
        if (category == null) {
            return java.util.List.of();
        }
        Category cat = CategoryManager.INSTANCE.get(category);
        if (cat == null) {
            return java.util.List.of();
        }
        return cat.getSkills().stream()
                .filter(s -> s.canControl() && isSkillLearned(s.getId()) && !isAbandoned(s))
                .toList();
    }

    /** {@code true} if {@code skill} sits above level 3 on a path this player has already
     *  abandoned (see {@link #setAbandonedPath}) -- shared by {@link #getControllableSkillList()}
     *  and {@link org.academycraft.academycraft.ability.LearningHelper}. */
    public boolean isAbandoned(Skill skill) {
        if (abandonedPath == null || skill.getPath() == null || !skill.getPath().id().equals(abandonedPath)) {
            return false;
        }
        Category cat = skill.getCategory();
        return skill.getLevel() > (cat == null ? 3 : cat.getPathLockAboveLevel());
    }
}
