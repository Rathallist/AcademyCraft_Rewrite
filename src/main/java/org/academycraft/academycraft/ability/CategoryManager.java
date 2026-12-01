package org.academycraft.academycraft.ability;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Central registry of all {@link Category}s.
 * <p>
 * The original ({@code cn.academy.ability.CategoryManager}) is populated via reflection, scanning
 * the whole mod for {@code @RegCategory}-annotated static fields at FML init time, then assigns
 * numeric ids by sorting categories alphabetically at "bake" time. We don't have (or want) that
 * reflection framework, and numeric ids that shift based on sort order are fragile — categories
 * are registered explicitly via {@link #register(Category)} and identified by their own stable
 * {@link ResourceLocation}.
 */
public final class CategoryManager {

    public static final CategoryManager INSTANCE = new CategoryManager();

    private final Map<ResourceLocation, Category> categories = new LinkedHashMap<>();

    private CategoryManager() {
    }

    public void register(Category category) {
        ResourceLocation id = category.getId();
        if (categories.containsKey(id)) {
            throw new IllegalArgumentException("Duplicate category id " + id);
        }
        categories.put(id, category);
    }

    @Nullable
    public Category get(ResourceLocation id) {
        return categories.get(id);
    }

    public Collection<Category> all() {
        return Collections.unmodifiableCollection(categories.values());
    }

    /**
     * Finds a skill by id across all registered categories.
     */
    @Nullable
    public Skill findSkill(ResourceLocation id) {
        for (Category category : categories.values()) {
            for (Skill skill : category.getSkills()) {
                if (skill.getId().equals(id)) {
                    return skill;
                }
            }
        }
        return null;
    }
}
