package org.academycraft.academycraft.entity.npc;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Esper hunter (user design 2026-11-15): student espers the city sends with the CODE RED reinforcement waves, in
 * working cities only. Electromaster for now ({@link ElectroEsperGoal}), level 1-3 picked from the target's bad
 * reputation ({@code CityTuning.ESPER_*}). Law-side like the other enforcers: non-lethal through {@code Subdue}
 * unless the target is lethal-flagged, witnesses crimes, targets wanted players only. Wave members despawn when far.
 */
public class EsperHunterEntity extends EnforcerEntity {

    private static final String[] SKINS = {"student_f_0", "student_f_1", "student_f_2", "student_m_0", "student_m_1", "student_m_2"};
    /** Health per level (index 1..3). */
    public static final double[] HEALTH = {0, 24, 32, 40};

    private int esperLevel = 1;
    private boolean pursuer;

    public EsperHunterEntity(EntityType<? extends EsperHunterEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, HEALTH[1])
                .add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 40.0);
    }

    /** Its CP / overload live in the goal; ticked from {@link #tick} (the goal only ticks while it runs). */
    private ElectroEsperGoal esperGoal;

    @Override
    protected void registerGoals() {
        super.registerGoals();
        esperGoal = new ElectroEsperGoal(this, () -> esperLevel);
        goalSelector.addGoal(1, esperGoal);
    }

    /** Out of CP / overloaded and backing off (ElectroEsperGoal). */
    public boolean isRetreating() {
        return esperGoal != null && esperGoal.isRetreating();
    }

    public int esperLevel() {
        return esperLevel;
    }

    public void setEsperLevel(int level) {
        esperLevel = Math.max(1, Math.min(3, level));
        var hp = getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) {
            hp.setBaseValue(HEALTH[esperLevel]);
            setHealth(getMaxHealth());
        }
        setCustomName(Component.translatable("entity.academycraft.esper_hunter.level", esperLevel));
    }

    @Override
    public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
                                                                   net.minecraft.world.DifficultyInstance difficulty,
                                                                   net.minecraft.world.entity.MobSpawnType type,
                                                                   net.minecraft.world.entity.SpawnGroupData data) {
        var out = super.finalizeSpawn(level, difficulty, type, data);
        setEsperLevel(esperLevel); // nameplate + health also for spawn-egg espers
        return out;
    }

    public void makePursuer(Player target) {
        pursuer = true;
        respondTo(target);
    }

    public boolean isPursuer() {
        return pursuer;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return pursuer;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && esperGoal != null) {
            esperGoal.tickGauges();
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        // A faint crackle around them: an esper, not a plain student.
        if (level().isClientSide && random.nextInt(12) == 0) {
            level().addParticle(ParticleTypes.ELECTRIC_SPARK, getRandomX(0.6), getRandomY(), getRandomZ(0.6), 0, 0.05, 0);
        }
    }

    @Override
    protected String[] skins() {
        return SKINS;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("EsperLevel", esperLevel);
        tag.putBoolean("Pursuer", pursuer);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        esperLevel = Math.max(1, Math.min(3, tag.getInt("EsperLevel")));
        pursuer = tag.getBoolean("Pursuer");
    }

    @Override
    protected boolean holdsGrudge() {
        return esperGoal != null && esperGoal.holdsGrudge();
    }
}
