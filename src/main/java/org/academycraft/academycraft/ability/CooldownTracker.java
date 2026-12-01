package org.academycraft.academycraft.ability;

import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight in-memory per-player, per-skill cooldown gate for {@link Skill#activate}
 * implementations. Mirrors the original's {@code CooldownData}, minus persistence: these cooldowns
 * are short (Arc Generation's is 5-15 ticks) and resetting them on logout/server restart has no
 * real downside, so this deliberately stays a plain static map rather than a Data Attachment --
 * there's no established pattern in this port for transient (non-saved) per-player state, and
 * forcing one through the codec/attachment machinery for a value that only needs to survive a few
 * ticks would be pure overhead.
 */
public final class CooldownTracker {

    private static final Map<UUID, Map<ResourceLocation, Long>> READY_AT_TICK = new ConcurrentHashMap<>();

    private CooldownTracker() {
    }

    public static int scale(UUID player, int ticks) {
        return Math.round(ticks * org.academycraft.academycraft.ability.vanilla.electromaster.skill.BrainModdingTracker.cooldownFactor(player));
    }

    public static boolean isReady(UUID player, ResourceLocation skillId, long gameTime) {
        Map<ResourceLocation, Long> bySkill = READY_AT_TICK.get(player);
        if (bySkill == null) {
            return true;
        }
        Long readyAt = bySkill.get(skillId);
        return readyAt == null || gameTime >= readyAt;
    }

    /** Sets a cooldown, scaled by Brain Modding's fast-cooldown module when active. Callers send the
     *  client the same value via {@code ClientboundSkillCooldownPayload.scaled}. */
    public static void setCooldown(UUID player, ResourceLocation skillId, long gameTime, int ticks) {
        ticks = scale(player, ticks);
        READY_AT_TICK.computeIfAbsent(player, k -> new ConcurrentHashMap<>()).put(skillId, gameTime + ticks);
    }
}
