package org.academycraft.academycraft.entity.npc;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.academycraft.academycraft.entity.robot.CityRobotEntity;

/**
 * An Academy City student (most of the city's population): walks the streets in school uniform, glances at
 * passers-by, flees when hurt. Harmless.
 */
public class StudentEntity extends CityNpcEntity {

    private static final String[] SKINS = {"student_f_0", "student_f_1", "student_f_2", "student_m_0", "student_m_1", "student_m_2"};

    public StudentEntity(EntityType<? extends StudentEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 0.25);
    }

    @Override
    protected String[] skins() {
        return SKINS;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, fleeGoal(15));
        goalSelector.addGoal(2, new PanicGoal(this, 1.5)); // fire etc. (no attacker to run from)
        goalSelector.addGoal(5, new CityRobotEntity.StreetStrollGoal(this, 0.7));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8f));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }
}
