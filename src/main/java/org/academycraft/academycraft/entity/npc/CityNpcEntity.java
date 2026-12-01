package org.academycraft.academycraft.entity.npc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.entity.robot.CityRobotEntity;
import org.academycraft.academycraft.entity.robot.CitySecurityRobotEntity;

/**
 * Base of Academy City's human NPCs (Phase 4b): students/citizens, Judgment, Anti-Skill, mission givers. Permanent
 * city population (never despawn, MISC category), drawn with generated uniform skins
 * ({@code textures/entity/npc/<skin>.png}, tools/gen_npc_skins.py) picked by a synced {@link #VARIANT}. All are in
 * {@code #academycraft:city_citizens}: killing one is the MURDER crime, hurting one is assault -- the victim
 * itself witnesses it, and nearby security robots / enforcers respond.
 */
public abstract class CityNpcEntity extends PathfinderMob {

    private static final EntityDataAccessor<Integer> VARIANT =
            SynchedEntityData.defineId(CityNpcEntity.class, EntityDataSerializers.INT);

    protected CityNpcEntity(EntityType<? extends CityNpcEntity> type, Level level) {
        super(type, level);
    }

    /** Skin names (without .png) this NPC type can wear. */
    protected abstract String[] skins();

    /** Skin name (e.g. "student_f_1"): picks the texture and, client-side, the 3D uniform pieces/hair color. */
    public String skinName() {
        String[] s = skins();
        return s[Math.floorMod(entityData.get(VARIANT), s.length)];
    }

    public ResourceLocation skinTexture() {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/entity/npc/" + skinName() + ".png");
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VARIANT, 0);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType spawnType,
                                        SpawnGroupData data) {
        entityData.set(VARIANT, getRandom().nextInt(skins().length));
        return super.finalizeSpawn(level, difficulty, spawnType, data);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        return other instanceof CityNpcEntity || other instanceof CityRobotEntity || super.isAlliedTo(other);
    }

    /** Who to run from and until when (tick) -- set when hurt; see {@link #fleeGoal}. */
    private LivingEntity fleeFrom;
    private int fleeUntil;

    /**
     * Run straight AWAY from whoever hurt us for {@code seconds}, re-pathing as they follow (vanilla's PanicGoal only
     * wanders randomly for a moment -- sometimes toward the attacker -- then stops).
     */
    protected net.minecraft.world.entity.ai.goal.Goal fleeGoal(int seconds) {
        fleeSeconds = seconds;
        fleesTerrorists = true;
        return new FleeAttackerGoal();
    }

    /** Passive NPCs (those with a flee goal) also run from TERRORISTS: Code Red players they can see (2026-11-15). */
    private boolean fleesTerrorists;
    public static final double TERRORIST_SIGHT = 16;
    public static final int TERRORIST_FLEE_TICKS = 200;

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (!fleesTerrorists || tickCount % 20 != 0 || (fleeFrom != null && fleeFrom.isAlive() && tickCount < fleeUntil)) {
            return;
        }
        net.minecraft.world.entity.player.Player terrorist = level().getNearestPlayer(getX(), getY(), getZ(), TERRORIST_SIGHT,
                e -> e instanceof net.minecraft.world.entity.player.Player p && !p.isSpectator() && p.isAlive()
                        && org.academycraft.academycraft.city.AlertCode.effective(p) == org.academycraft.academycraft.city.AlertCode.RED
                        && hasLineOfSight(p));
        if (terrorist != null) {
            fleeFrom = terrorist;
            fleeUntil = tickCount + TERRORIST_FLEE_TICKS;
        }
    }

    /** Custom (vanilla AvoidEntityGoal ignores creative players, which can't "be seen as an enemy"). */
    private class FleeAttackerGoal extends net.minecraft.world.entity.ai.goal.Goal {
        private int repath;

        FleeAttackerGoal() {
            setFlags(java.util.EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return fleeFrom != null && fleeFrom.isAlive() && tickCount < fleeUntil && distanceToSqr(fleeFrom) < 28 * 28;
        }

        @Override
        public void start() {
            repath = 0;
        }

        @Override
        public void tick() {
            if (--repath <= 0 || getNavigation().isDone()) {
                repath = 10;
                net.minecraft.world.phys.Vec3 away = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(
                        CityNpcEntity.this, 16, 7, fleeFrom.position());
                if (away != null) {
                    getNavigation().moveTo(away.x, away.y, away.z, distanceToSqr(fleeFrom) < 36 ? 1.7 : 1.4);
                }
            }
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }

    private int fleeSeconds = 15;

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && source.getEntity() instanceof LivingEntity src && src != this) {
            fleeFrom = src;
            fleeUntil = tickCount + fleeSeconds * 20;
        }
        if (hurt && level() instanceof ServerLevel && source.getEntity() instanceof LivingEntity attacker
                && !(attacker instanceof CityNpcEntity) && !(attacker instanceof CityRobotEntity)) {
            CitySecurityRobotEntity.alertNearby(this, attacker);
            org.academycraft.academycraft.city.CityCrimes.reportCitizenAssault(attacker, this);
        }
        return hurt;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Variant", entityData.get(VARIANT));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(VARIANT, tag.getInt("Variant"));
    }
}
