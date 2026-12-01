package org.academycraft.academycraft.client;

import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * Client-side mirror of the server's {@code ability.CooldownTracker} (which is deliberately
 * server-only in-memory state, see its class doc) -- exists purely so
 * {@link AbilityModeOverlay} can draw a cooldown wipe on a preset-row's ability icon.
 * Populated by {@code ClientPayloadHandler}'s handler for
 * {@code network.ClientboundSkillCooldownPayload}, sent once when a cooldown starts; the
 * remaining fraction is then computed locally each frame against the client's own
 * {@code ClientLevel} game time rather than needing a continuous resync.
 */
public final class ClientSkillCooldowns {

    private record Entry(long readyAtTick, int totalTicks) {
    }

    private static final Map<ResourceLocation, Entry> COOLDOWNS = new HashMap<>();

    public static void start(ResourceLocation skillId, int totalTicks, long nowTick) {
        COOLDOWNS.put(skillId, new Entry(nowTick + totalTicks, Math.max(1, totalTicks)));
    }

    /** 1.0 = cooldown just started, 0.0 = ready (or never on cooldown). */
    public static float remainingFraction(ResourceLocation skillId, long nowTick) {
        Entry e = COOLDOWNS.get(skillId);
        if (e == null) {
            return 0f;
        }
        long left = e.readyAtTick - nowTick;
        if (left <= 0) {
            return 0f;
        }
        return Math.min(1f, (float) left / e.totalTicks);
    }

    private ClientSkillCooldowns() {
    }
}
