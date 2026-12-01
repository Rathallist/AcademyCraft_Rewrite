package org.academycraft.academycraft.entity.robot;

import java.util.EnumSet;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Canon Academy City cleaning robot (ref Desktop/toaru/Cleaning_robots.webp): a cream bin-shaped cylinder
 * with a spinning mop fringe -- "a mobile trashbin". Passive: roams, flees when hit (and calls security), and
 * literally collects litter: item entities that have been lying on the ground for {@link #LITTER_AGE} ticks
 * (so it never snatches fresh drops / mining output) go into its 9-slot bin. Destroying it spills the bin.
 */
public class CleaningRobotEntity extends CityRobotEntity {

    /** Items younger than this (10 s) are not litter yet. */
    public static final int LITTER_AGE = 200;
    private static final double SEARCH_RANGE = 10.0;

    private final SimpleContainer bin = new SimpleContainer(9);

    public CleaningRobotEntity(EntityType<? extends CleaningRobotEntity> type, Level level) {
        super(type, level);
        this.xpReward = 2;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 16.0)
                .add(Attributes.ARMOR, 2.0)
                .add(Attributes.MOVEMENT_SPEED, 0.22)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new PanicGoal(this, 1.6));
        this.goalSelector.addGoal(3, new CollectLitterGoal());
        this.goalSelector.addGoal(5, new StreetStrollGoal(this, 0.6));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    private static boolean isLitter(ItemEntity item) {
        return item.isAlive() && !item.hasPickUpDelay() && item.getAge() >= LITTER_AGE && item.onGround();
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide && isAlive() && tickCount % 5 == 0) {
            for (ItemEntity item : level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(0.6, 0.2, 0.6),
                    CleaningRobotEntity::isLitter)) {
                int before = item.getItem().getCount();
                ItemStack rest = bin.addItem(item.getItem().copy());
                if (rest.getCount() != before) {
                    take(item, before - rest.getCount());
                    playSound(SoundEvents.ITEM_PICKUP, 0.3f, 0.6f);
                }
                if (rest.isEmpty()) {
                    item.discard();
                } else {
                    item.setItem(rest);
                }
            }
        }
    }

    private boolean binHasRoom() {
        for (int i = 0; i < bin.getContainerSize(); i++) {
            ItemStack s = bin.getItem(i);
            if (s.isEmpty() || s.getCount() < s.getMaxStackSize()) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        for (ItemStack stack : bin.removeAllItems()) {
            spawnAtLocation(stack);
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("Bin", bin.createTag(registryAccess()));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        bin.fromTag(tag.getList("Bin", Tag.TAG_COMPOUND), registryAccess());
    }

    /** Roll to the nearest piece of litter in range while the bin has room. */
    private class CollectLitterGoal extends Goal {
        private ItemEntity target;
        private int recheck;

        CollectLitterGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (getRandom().nextInt(10) != 0 || !binHasRoom()) {
                return false;
            }
            List<ItemEntity> items = level().getEntitiesOfClass(ItemEntity.class,
                    getBoundingBox().inflate(SEARCH_RANGE, 3, SEARCH_RANGE), CleaningRobotEntity::isLitter);
            target = null;
            double best = Double.MAX_VALUE;
            for (ItemEntity item : items) {
                double d = distanceToSqr(item);
                if (d < best) {
                    best = d;
                    target = item;
                }
            }
            return target != null;
        }

        @Override
        public boolean canContinueToUse() {
            return target != null && target.isAlive() && binHasRoom() && !getNavigation().isDone();
        }

        @Override
        public void start() {
            recheck = 0;
        }

        @Override
        public void tick() {
            getLookControl().setLookAt(target);
            if (--recheck <= 0) {
                recheck = 10;
                getNavigation().moveTo(target, 0.9);
            }
        }

        @Override
        public void stop() {
            target = null;
            getNavigation().stop();
        }
    }
}
