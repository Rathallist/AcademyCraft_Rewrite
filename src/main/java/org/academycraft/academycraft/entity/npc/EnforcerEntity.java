package org.academycraft.academycraft.entity.npc;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.academycraft.academycraft.city.CityLaw;
import org.academycraft.academycraft.city.Subdue;
import org.academycraft.academycraft.entity.robot.CityRobotEntity;

/**
 * Law enforcement NPC (Judgment, Anti-Skill): goes after WANTED players ({@link CityLaw#isWanted}, Code Orange+)
 * and anyone attacking it, never other players. NON-LETHAL (user decision, placeholder for the arrest -> prison
 * step): their hits can't drop a player below half a heart -- see {@link Subdue}, which then stuns the player and
 * makes enforcers stand down for a while. Also a crime witness, like security robots.
 */
public abstract class EnforcerEntity extends CityNpcEntity {

    private int lastProvoked = -10000;
    /** Posted guard (Reformatory, gates): never wanders, walks back to its post after a fight. */
    private boolean stationary;
    private net.minecraft.core.BlockPos post;

    public void setStationary() {
        stationary = true;
        post = blockPosition();
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Stationary", stationary);
        if (post != null) {
            tag.putLong("Post", post.asLong());
        }
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        stationary = tag.getBoolean("Stationary");
        post = tag.contains("Post") ? net.minecraft.core.BlockPos.of(tag.getLong("Post")) : null;
    }

    protected EnforcerEntity(EntityType<? extends EnforcerEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, true));
        goalSelector.addGoal(5, new CityRobotEntity.StreetStrollGoal(this, 0.7) {
            @Override
            public boolean canUse() {
                return !stationary && super.canUse();
            }
        });
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10f, 0.2f));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, CityNpcEntity.class, CityRobotEntity.class));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                e -> CityLaw.isWanted(e) && !Subdue.isSubdued(e)));
    }

    /** Esper enforcers: true while retreating from an opponent they mean to come back for. */
    protected boolean holdsGrudge() {
        return false;
    }

    /** Called in on an attacker (like the security robots' alert). */
    public void respondTo(LivingEntity attacker) {
        if (getTarget() == null) {
            setTarget(attacker);
        }
        if (getTarget() == attacker) {
            lastProvoked = tickCount;
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (stationary && post != null && getTarget() == null && tickCount % 20 == 0
                && distanceToSqr(net.minecraft.world.phys.Vec3.atBottomCenterOf(post)) > 2.5 && getNavigation().isDone()) {
            getNavigation().moveTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, 0.9);
        }
        // Backing off to recover (esper NPCs) still counts as being in the fight: the 10 s stand-down clock restarts
        // when it comes back, instead of running out while it is away.
        if (holdsGrudge()) {
            lastProvoked = tickCount;
        }
        // Stand down: subdued targets, or players no longer wanted who haven't provoked us for 10 s.
        if (tickCount % 20 == 0 && getTarget() instanceof Player p
                && (Subdue.isSubdued(p) || (!CityLaw.isWanted(p) && tickCount - lastProvoked > 200))) {
            setTarget(null);
        }
    }
}
