package org.academycraft.academycraft.ability.vanilla.teleporter;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.CategoryManager;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.ModDamageTypes;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;

/**
 * Teleporter shared helpers (user rework 2026-12-01, see {@link TeleporterSkills}): skill ids, costs, cooldowns, the
 * teleport move itself, and {@link #attack} -- every Teleporter hit goes through it so Dimension Folding Theorem can
 * turn part of the damage into unblockable {@link ModDamageTypes#SPACE_FOLD} damage.
 */
public final class Teleporter {

    public static ResourceLocation skillId(String path) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, path);
    }

    public static final ResourceLocation LOCATION_TELEPORT = skillId("location_teleport");
    public static final ResourceLocation DIM_FOLDING = skillId("dim_folding_theorem");
    public static final ResourceLocation THREATENING_TELEPORT = skillId("threatening_teleport");
    public static final ResourceLocation MASS_TELEPORT = skillId("mass_teleport");
    public static final ResourceLocation MARK_TELEPORT = skillId("mark_teleport");
    public static final ResourceLocation REPLACE = skillId("replace");
    public static final ResourceLocation KILL_POINT = skillId("kill_point");
    public static final ResourceLocation SPACE_FLUCT = skillId("space_fluct");
    public static final ResourceLocation PENETRATE_TELEPORT = skillId("penetrate_teleport");
    public static final ResourceLocation MATTER_ANNIHILATION = skillId("matter_annihilation");
    public static final ResourceLocation FLASHING = skillId("flashing");
    public static final ResourceLocation STRING_THEORY = skillId("string_theory");
    public static final ResourceLocation ASPORT = skillId("asport");
    public static final ResourceLocation FLESH_RIPPING = skillId("flesh_ripping");

    private Teleporter() {
    }

    public static boolean consume(ServerPlayer player, float overload, float cp) {
        return player.getData(ModAttachments.CP_DATA).consume(player, overload, cp);
    }

    public static boolean canAfford(ServerPlayer player, float cp) {
        return player.getData(ModAttachments.CP_DATA).getCp() >= cp;
    }

    public static boolean ready(ServerPlayer player, ResourceLocation skill) {
        return CooldownTracker.isReady(player.getUUID(), skill, player.level().getGameTime());
    }

    public static void cooldown(ServerPlayer player, ResourceLocation skill, int ticks) {
        if (ticks <= 0) {
            return;
        }
        CooldownTracker.setCooldown(player.getUUID(), skill, player.level().getGameTime(), ticks);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), skill, ticks));
    }

    public static float exp(AbilityData data, ResourceLocation skill) {
        return data.getSkillExp(skill);
    }

    public static boolean learned(net.minecraft.world.entity.player.Player player, ResourceLocation skill) {
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        Skill s = skill(skill);
        return data.isSkillLearned(skill) && s != null && !data.isAbandoned(s);
    }

    public static Skill skill(ResourceLocation id) {
        var cat = CategoryManager.INSTANCE.get(org.academycraft.academycraft.ability.vanilla.VanillaCategories.TELEPORTER.getId());
        if (cat == null) {
            return null;
        }
        for (Skill s : cat.getSkills()) {
            if (s.getId().equals(id)) {
                return s;
            }
        }
        return null;
    }

    public static void addExp(ServerPlayer player, ResourceLocation skill, float amount) {
        Skill s = skill(skill);
        if (s != null) {
            AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
            data.addSkillExp(s, amount);
            player.syncData(ModAttachments.ABILITY_DATA);
        }
    }

    // ---- damage --------------------------------------------------------------------------------------------

    /**
     * Fraction of Teleporter damage made unblockable by Dimension Folding Theorem (user answer 2026-12-01: Teleporter
     * skills only, 10% -> 40% with mastery); 0 when not learned.
     */
    public static float foldFraction(ServerPlayer caster) {
        if (!learned(caster, DIM_FOLDING)) {
            return 0f;
        }
        return Mth.lerp(caster.getData(ModAttachments.ABILITY_DATA).getSkillExp(DIM_FOLDING), 0.10f, 0.40f);
    }

    /**
     * A Teleporter hit: {@link ModDamageTypes#TELEPORT} (ignores armour) for the normal part, then the folded part as
     * {@link ModDamageTypes#SPACE_FOLD} (ignores everything). Each folded hit trains Dimension Folding a little.
     */
    public static boolean attack(ServerPlayer caster, Entity target, float damage) {
        return attack(caster, target, damage, ModDamageTypes.source(ModDamageTypes.TELEPORT, caster, caster));
    }

    /**
     * Same with another source for the normal part (Kill Point: a plain player melee hit, so armour applies to it);
     * the folded part is always {@link ModDamageTypes#SPACE_FOLD}.
     */
    public static boolean attack(ServerPlayer caster, Entity target, float damage, net.minecraft.world.damagesource.DamageSource base) {
        float fold = foldFraction(caster);
        boolean hit = target.hurt(base, damage * (1 - fold));
        if (fold > 0 && target.isAlive()) {
            target.invulnerableTime = 0;
            hit |= target.hurt(ModDamageTypes.source(ModDamageTypes.SPACE_FOLD, caster, caster), damage * fold);
            if (hit && target instanceof LivingEntity) {
                addExp(caster, DIM_FOLDING, 0.004f);
            }
        }
        return hit;
    }

    // ---- Space Fluctuation -----------------------------------------------------------------------------------

    /**
     * Space Fluctuation (L3 passive school course, user 2026-12-01): every Teleporter RANGE x 1.2 -> 1.5 with mastery
     * (Mark, Threatening, Kill Point, Replace and later ones; Location / Mass Teleport have no range). 1 when not
     * learned.
     */
    public static float rangeMultiplier(net.minecraft.world.entity.player.Player player) {
        if (!learned(player, SPACE_FLUCT)) {
            return 1f;
        }
        return Mth.lerp(player.getData(ModAttachments.ABILITY_DATA).getSkillExp(SPACE_FLUCT), 1.2f, 1.5f);
    }

    /** A teleport that used the stretched range: trains Space Fluctuation a little. */
    public static void trainRange(ServerPlayer player) {
        if (learned(player, SPACE_FLUCT)) {
            addExp(player, SPACE_FLUCT, 0.002f);
        }
    }

    /** The entity under the crosshair within {@code range} (blocks stop the trace), or null. */
    @javax.annotation.Nullable
    public static Entity lookEntity(ServerPlayer player, double range, java.util.function.Predicate<Entity> filter) {
        ServerLevel level = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        var block = level.clip(new net.minecraft.world.level.ClipContext(eye, end, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, player));
        Vec3 stop = block.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? end : block.getLocation();
        var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(level, player, eye, stop,
                new net.minecraft.world.phys.AABB(eye, stop).inflate(1.0),
                e -> e != player && e.isAlive() && !e.isSpectator() && e.isPickable() && filter.test(e)); // not hidden (sentry turrets)
        return hit == null ? null : hit.getEntity();
    }

    /** Does {@code e}'s box fit at feet position {@code feet} (no block collision)? */
    public static boolean fits(Entity e, Vec3 feet) {
        var box = e.getDimensions(e.getPose()).makeBoundingBox(feet).deflate(0.01);
        return e.level().noCollision(e, box);
    }

    // ---- moving things -------------------------------------------------------------------------------------

    /** Moves {@code e} to {@code to} in its own level: dismounts, keeps rotation, clears fall distance. */
    public static void move(Entity e, Vec3 to) {
        if (e.isPassenger()) {
            e.stopRiding();
        }
        if (e instanceof ServerPlayer p) {
            p.connection.teleport(to.x, to.y, to.z, p.getYRot(), p.getXRot());
        } else {
            e.teleportTo(to.x, to.y, to.z);
        }
        e.fallDistance = 0;
        e.resetFallDistance();
    }

    /**
     * Vanish/appear effect at a teleport's start or end: only the original's faint {@code tp_particle} specks (user
     * 2026-12-01: no vanilla portal / end-rod particles), scattered over the body and drifting up like the mark's.
     */
    public static void puff(ServerLevel level, Vec3 at, double height) {
        var r = level.getRandom();
        for (int i = 0; i < 8; i++) {
            level.sendParticles(org.academycraft.academycraft.particle.ModParticles.TP.get(),
                    at.x + r.nextDouble() - 0.5, at.y + 0.2 + r.nextDouble() * Math.max(0.2, height - 0.4), at.z + r.nextDouble() - 0.5,
                    0, r.nextDouble() * 0.06 - 0.03, r.nextDouble() * 0.05, r.nextDouble() * 0.06 - 0.03, 1.0);
        }
    }

    public static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
    }
}
