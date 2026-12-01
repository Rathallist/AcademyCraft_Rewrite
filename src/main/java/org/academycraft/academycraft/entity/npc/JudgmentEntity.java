package org.academycraft.academycraft.entity.npc;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

/**
 * Judgment: the student disciplinary committee (green armband). Patrols the streets, witnesses crimes, and
 * subdues wanted players (Code Orange+) -- weaker than Anti-Skill.
 */
public class JudgmentEntity extends EnforcerEntity {

    private static final String[] SKINS = {"judgment_0", "judgment_1"};

    public JudgmentEntity(EntityType<? extends JudgmentEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 26.0)
                .add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    /** Judgment members are espers (user 2026-11-15): Electromaster level 1 (70%) or 2, rolled once, saved. */
    public static final float LEVEL_2_CHANCE = 0.3f;
    private int esperLevel;

    /** Its CP / overload live in the goal; ticked from {@link #tick} (the goal only ticks while it runs). */
    private ElectroEsperGoal esperGoal;

    @Override
    protected void registerGoals() {
        super.registerGoals();
        esperGoal = new ElectroEsperGoal(this, () -> esperLevel);
        goalSelector.addGoal(1, esperGoal);
    }

    @Override
    public void tick() {
        super.tick();
        if (esperLevel == 0 && !level().isClientSide) {
            esperLevel = getRandom().nextFloat() < LEVEL_2_CHANCE ? 2 : 1;
        }
        if (!level().isClientSide && esperGoal != null) {
            esperGoal.tickGauges();
        }
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("EsperLevel", esperLevel);
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        esperLevel = tag.getInt("EsperLevel");
    }

    @Override
    protected String[] skins() {
        return SKINS;
    }

    @Override
    protected boolean holdsGrudge() {
        return esperGoal != null && esperGoal.holdsGrudge();
    }
}
