package org.academycraft.academycraft.ability.clone;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.entity.CloneEntity;
import org.academycraft.academycraft.network.ClientboundCloneListPayload;
import org.academycraft.academycraft.network.ClientboundCloneVisionPayload;
import org.academycraft.academycraft.network.ServerboundCloneNetworkPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Radio Noise's "Misaka Network" (user design 2026-11-11, phase 4): what an owner who knows Radio
 * Noise gets from their clones.
 * <ul>
 *   <li><b>Computing power:</b> +{@link #REGEN_BONUS_PER_CLONE} CP regeneration per clone that isn't
 *   currently being controlled (any dimension, loaded or not -- it comes from the registry), counting
 *   at most {@link #MAX_REGEN_CLONES}.</li>
 *   <li><b>Shared vision:</b> every {@link #VISION_INTERVAL} ticks, hostile mobs within
 *   {@link #VISION_RADIUS} of each <i>loaded</i> clone (plus the clones themselves) are sent to the
 *   owner, whose client outlines them through walls.</li>
 *   <li><b>Awakened</b> ({@link #awakened}, phase 5): +max CP/overload per clone, and clones die one by
 *   one to soak an overload that would otherwise lock you out ({@link #absorbOverload}).</li>
 *   <li><b>Status list:</b> {@link #sendList} -- shown when Radio Noise is used without looking at a clone.</li>
 * </ul>
 */
public final class CloneNetwork {

    public static final float REGEN_BONUS_PER_CLONE = 0.15f;
    public static final int MAX_REGEN_CLONES = 10;
    /** Awakened network: extra max CP and max overload per free clone (same cap as the regen bonus). */
    public static final float CAPACITY_BONUS_PER_CLONE = 0.05f;
    public static final float MAX_CAPACITY_BONUS = CAPACITY_BONUS_PER_CLONE * MAX_REGEN_CLONES;
    /** Fraction of max overload a sacrificed clone soaks up, by clone level (index 1 / 2). */
    private static final float[] SACRIFICE_ABSORB = {0.4f, 0.4f, 0.6f};
    private static final int VISION_INTERVAL = 10;
    private static final double VISION_RADIUS = 16;
    private static final int MAX_MARKS = 48;

    private CloneNetwork() {
    }

    private static boolean linked(ServerPlayer player) {
        return player.getData(ModAttachments.ABILITY_DATA).isSkillLearned(CloneEntity.RADIO_NOISE_ID);
    }

    /**
     * Phase 5 "awakened" network (user design): Radio Noise mastered (full skill exp) AND Body Electric is
     * the player's final path -- another path was abandoned. Then clones add capacity and soak overload.
     */
    public static boolean awakened(ServerPlayer player) {
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        ResourceLocation abandoned = data.getAbandonedPath();
        return data.getSkillExp(CloneEntity.RADIO_NOISE_ID) >= 1f
                && abandoned != null && !abandoned.equals(Skill.SkillPath.BODY_ELECTRIC.id());
    }

    /** Extra max CP / overload as a fraction of the level's base (0 = none). Not while possessing. */
    public static float capacityBonus(ServerPlayer player) {
        if (PossessionManager.isPossessing(player) || !awakened(player)) {
            return 0f;
        }
        return CAPACITY_BONUS_PER_CLONE * networkSize(player);
    }

    /**
     * Called by CpData when an overload spend would hit the cap: free clones die one at a time, from the
     * BOTTOM of the owner's network list up (the player orders it), until the overload fits again or
     * none are left. Off when the owner disabled sharing.
     *
     * @return the overload after sacrifices
     */
    public static float absorbOverload(ServerPlayer player, float overload, float max) {
        CloneRegistry registry = CloneRegistry.get(player.server);
        if (player.isCreative() || PossessionManager.isPossessing(player) || !awakened(player)
                || !registry.isSharingEnabled(player.getUUID())) {
            return overload;
        }
        while (overload >= max) {
            CloneRegistry.CloneRecord victim = nextSacrifice(registry.clonesOf(player.getUUID()));
            if (victim == null) {
                break;
            }
            overload -= max * SACRIFICE_ABSORB[Math.max(0, Math.min(SACRIFICE_ABSORB.length - 1, victim.level))];
            sacrifice(player, registry, victim);
        }
        return Math.max(0f, overload);
    }

    /** The clone that absorbs the next overload: the last free one in list order. */
    public static CloneRegistry.CloneRecord nextSacrifice(List<CloneRegistry.CloneRecord> clones) {
        for (int i = clones.size() - 1; i >= 0; i--) {
            if (!clones.get(i).possessed) {
                return clones.get(i);
            }
        }
        return null;
    }

    /** "Name" or "One of your clones" -- the subject of network chat messages. */
    public static Component label(String name) {
        return name == null || name.isEmpty() ? Component.translatable("gui.academycraft.clone.unnamed")
                : Component.literal(name);
    }

    private static void sacrifice(ServerPlayer player, CloneRegistry registry, CloneRegistry.CloneRecord r) {
        registry.markDead(player.getUUID(), r.id);
        ServerLevel level = player.server.getLevel(r.dimension);
        if (level != null && level.getEntity(r.id) instanceof CloneEntity clone) {
            clone.sacrifice(); // Dies right now, dropping its gear.
        } // Otherwise it finishes dying (and drops) when its chunk loads -- see CloneEntity.tick.
        int left = registry.clonesOf(player.getUUID()).size();
        player.displayClientMessage(Component.translatable("gui.academycraft.clone.sacrificed",
                label(r.name), r.pos.getX(), r.pos.getY(), r.pos.getZ(), left).withStyle(ChatFormatting.AQUA), false);
        player.playNotifySound(SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.8f, 1.4f);
    }

    /** Clones (alive, not being controlled) feeding this player's network. */
    public static int networkSize(ServerPlayer player) {
        if (!linked(player)) {
            return 0;
        }
        int n = 0;
        for (CloneRegistry.CloneRecord r : CloneRegistry.get(player.server).clonesOf(player.getUUID())) {
            if (!r.possessed) {
                n++;
            }
        }
        return Math.min(n, MAX_REGEN_CLONES);
    }

    /** CP regeneration multiplier (1 = no bonus). Not while you're controlling a clone yourself. */
    public static float regenMultiplier(ServerPlayer player) {
        if (PossessionManager.isPossessing(player)) {
            return 1f;
        }
        return 1f + REGEN_BONUS_PER_CLONE * networkSize(player);
    }

    /** Called from {@code Academycraft.onPlayerTick}. */
    public static void tick(ServerPlayer player) {
        if (player.tickCount % VISION_INTERVAL != 0 || !linked(player)) {
            return;
        }
        List<ClientboundCloneVisionPayload.Mark> marks = new ArrayList<>();
        for (CloneRegistry.CloneRecord r : CloneRegistry.get(player.server).clonesOf(player.getUUID())) {
            ServerLevel level = player.server.getLevel(r.dimension);
            if (level != player.level() || !(level.getEntity(r.id) instanceof CloneEntity clone)) {
                continue; // Markers are drawn in your own world only; unloaded clones see nothing.
            }
            marks.add(ClientboundCloneVisionPayload.Mark.of(clone, false));
            for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(clone.blockPosition()).inflate(VISION_RADIUS),
                    m -> m instanceof Enemy && m.isAlive())) {
                if (marks.size() >= MAX_MARKS) {
                    break;
                }
                marks.add(ClientboundCloneVisionPayload.Mark.of(mob, true));
            }
        }
        PacketDistributor.sendToPlayer(player, new ClientboundCloneVisionPayload(marks));
    }

    /** Applies an edit from the network screen (only to the sender's own clones), then refreshes the list. */
    public static void handleEdit(ServerPlayer player, ServerboundCloneNetworkPayload payload) {
        CloneRegistry registry = CloneRegistry.get(player.server);
        UUID owner = player.getUUID();
        switch (payload.action()) {
            case TOGGLE_SHARING -> registry.setSharingEnabled(owner, !registry.isSharingEnabled(owner));
            case MOVE_UP -> registry.move(owner, payload.cloneId(), -1);
            case MOVE_DOWN -> registry.move(owner, payload.cloneId(), 1);
            case RENAME -> {
                CloneRegistry.CloneRecord r = registry.find(owner, payload.cloneId());
                if (r == null || r.dead) {
                    break;
                }
                String name = ChatFormatting.stripFormatting(payload.text()).trim();
                if (name.length() > ServerboundCloneNetworkPayload.MAX_NAME_LENGTH) {
                    name = name.substring(0, ServerboundCloneNetworkPayload.MAX_NAME_LENGTH);
                }
                registry.rename(owner, r.id, name);
                ServerLevel level = player.server.getLevel(r.dimension);
                if (level != null && level.getEntity(r.id) instanceof CloneEntity clone) {
                    clone.applyName(name); // Unloaded clones pick it up from the registry when they load.
                }
            }
        }
        sendList(player);
    }

    /** Sends the owner their clone status list (opens the network screen). */
    public static void sendList(ServerPlayer player) {
        List<ClientboundCloneListPayload.Entry> entries = new ArrayList<>();
        for (CloneRegistry.CloneRecord r : CloneRegistry.get(player.server).clonesOf(player.getUUID())) {
            entries.add(new ClientboundCloneListPayload.Entry(r.id, r.name, r.level, r.dimension.location().toString(),
                    r.pos.getX(), r.pos.getY(), r.pos.getZ(), r.health, r.maxHealth, r.possessed, (byte) r.mode));
        }
        int capacity = awakened(player) ? Math.round(capacityBonus(player) * 100) : -1;
        PacketDistributor.sendToPlayer(player, new ClientboundCloneListPayload(entries,
                Math.round((regenMultiplier(player) - 1f) * 100), networkSize(player), capacity,
                CloneRegistry.get(player.server).isSharingEnabled(player.getUUID())));
    }
}
