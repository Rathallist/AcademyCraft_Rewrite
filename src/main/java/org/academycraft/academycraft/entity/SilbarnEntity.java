package org.academycraft.academycraft.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.particle.ModParticles;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * A flying Silicon Barn -- port of the original's {@code EntitySilbarn}, but launched by Silicon Burn instead of thrown
 * by hand (user design 2026-11-18). Leaves the caster's eyes along their look at {@link #SPEED} blocks / tick and
 * brakes hard (x{@link #DRAG} per tick -> stops ~5 blocks out; user 2026-11-18: the original's ~20 blocks was too far),
 * hovers, then falls ({@link #GRAVITY} from tick {@link #GRAVITY_FROM}). Shatters on touching a block (light sound) or when the skill's
 * ray hits it ({@link #shatter}, heavy sound): 18..27 tumbling shards. Never saved.
 */
public final class SilbarnEntity extends Entity {

    public static final double DRAG = 0.82, GRAVITY = 0.03, SPEED = 0.9;
    public static final int GRAVITY_FROM = 60, MAX_LIFE = 120;

    public SilbarnEntity(EntityType<? extends SilbarnEntity> type, Level level) {
        super(type, level);
    }

    public static SilbarnEntity launch(Player caster) {
        SilbarnEntity e = new SilbarnEntity(ModEntityTypes.SILBARN.get(), caster.level());
        Vec3 look = caster.getLookAngle();
        e.setPos(caster.getEyePosition().add(look.scale(0.6)).subtract(0, 0.2, 0));
        e.setDeltaMovement(look.scale(SPEED));
        e.setYRot(caster.getYHeadRot());
        e.yRotO = e.getYRot();
        caster.level().addFreshEntity(e);
        return e;
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 v = getDeltaMovement().scale(DRAG);
        if (tickCount >= GRAVITY_FROM) {
            v = v.add(0, -GRAVITY, 0);
        }
        setDeltaMovement(v);
        move(MoverType.SELF, v);
        if (level().isClientSide) {
            return;
        }
        if (horizontalCollision || verticalCollision || tickCount > MAX_LIFE) {
            shatter(false);
        }
    }

    /** Breaks into shards (server side). {@code heavy}: hit by a ray (the original's silbarn_heavy), else a bump. */
    public void shatter(boolean heavy) {
        if (isRemoved() || !(level() instanceof ServerLevel server)) {
            return;
        }
        int n = 18 + random.nextInt(10);
        for (int i = 0; i < n; i++) {
            double vel = 0.08 + random.nextDouble() * 0.1;
            Vec3 d = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize().scale(vel);
            server.sendParticles(ModParticles.SILBARN_FRAG.get(), getX(), getY(), getZ(), 0, d.x, d.y + 0.2, d.z, 1.0);
        }
        server.playSound(null, getX(), getY(), getZ(), heavy ? ModSounds.SILBARN_HEAVY.get() : ModSounds.SILBARN_LIGHT.get(),
                SoundSource.NEUTRAL, 0.5f, 1.0f);
        discard();
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 96 * 96;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
