package org.academycraft.academycraft.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.ability.vanilla.meltdowner.Meltdowner;
import org.academycraft.academycraft.sound.ModSounds;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * A static electron bomb floating in place -- Meltdowner's Electron Field mine (user design 2026-11-18: "summon static
 * electron bombs in a wide zone around you"; answer: floating mines). Arms after {@link #ARM_TICKS}; when a HOSTILE
 * comes within its trigger radius it bursts: every hostile within {@link #BURST_RADIUS} takes electron damage from the
 * owner, small rays + motes. Hostile = a monster ({@link Enemy}), a mob targeting the owner, or another (survival)
 * player -- never the owner, the owner's tamed pets, animals or bystanders. Expires after its life; removed if the
 * owner leaves. Server spawned, never saved. Rendered by {@code client.renderer.MdMineRenderer} (the original's
 * {@code mdball_active} frames).
 */
public final class MdMineEntity extends Entity {

    public static final int ARM_TICKS = 10;
    public static final double BURST_RADIUS = 3.0;

    @Nullable
    private UUID owner;
    private int life = 600;
    private double triggerRadius = 2.0;
    private float damage = 10f;

    public MdMineEntity(EntityType<? extends MdMineEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public static MdMineEntity place(ServerPlayer owner, Vec3 pos, int life, double triggerRadius, float damage) {
        MdMineEntity mine = new MdMineEntity(ModEntityTypes.MD_MINE.get(), owner.level());
        mine.owner = owner.getUUID();
        mine.life = life;
        mine.triggerRadius = triggerRadius;
        mine.damage = damage;
        mine.setPos(pos);
        owner.level().addFreshEntity(mine);
        return mine;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            return;
        }
        ServerPlayer player = owner == null ? null : (ServerPlayer) level().getPlayerByUUID(owner);
        if (player == null || !player.isAlive() || tickCount > life) {
            if (tickCount > life && level() instanceof ServerLevel server) {
                Meltdowner.motes(server, position(), 4, 0.15, 0.02);
            }
            discard();
            return;
        }
        if (tickCount < ARM_TICKS || tickCount % 2 != 0) {
            return;
        }
        List<LivingEntity> near = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(triggerRadius + 1),
                e -> isHostile(e, player) && reach(e) <= triggerRadius);
        if (!near.isEmpty()) {
            burst(player, near);
        }
    }

    /** The ball's visual centre (the renderer floats it ~0.3 above the entity origin). */
    public Vec3 centre() {
        return position().add(0, 0.3, 0);
    }

    /** Distance from the ball to the nearest point of {@code e}'s body (not its feet: tall / low mobs count right). */
    private double reach(LivingEntity e) {
        Vec3 c = centre();
        var box = e.getBoundingBox();
        double dx = Math.max(Math.max(box.minX - c.x, 0), c.x - box.maxX);
        double dy = Math.max(Math.max(box.minY - c.y, 0), c.y - box.maxY);
        double dz = Math.max(Math.max(box.minZ - c.z, 0), c.z - box.maxZ);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /**
     * Explodes: electron damage to every hostile whose body is within {@link #BURST_RADIUS} (at least the trigger
     * radius + 0.5) -- and ALWAYS to whatever set it off (fix 2026-11-18: trigger and burst used to measure from the
     * mob's feet with different radii, so the triggering mob could end up just outside the burst and take nothing).
     * No block check: nothing between a mine and its victim can stop the burst.
     */
    public void burst(ServerPlayer player, List<LivingEntity> triggered) {
        if (!(level() instanceof ServerLevel server) || isRemoved()) {
            return;
        }
        Vec3 c = centre();
        double radius = Math.max(BURST_RADIUS, triggerRadius + 0.5);
        java.util.Set<LivingEntity> victims = new java.util.LinkedHashSet<>(triggered);
        victims.addAll(server.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(radius + 1),
                e -> isHostile(e, player) && reach(e) <= radius));
        for (LivingEntity e : victims) {
            Vec3 to = e.getBoundingBox().getCenter();
            MdRayEntity.spawn(server, player, c, to.subtract(c), (float) c.distanceTo(to), MdRayEntity.Style.SMALL);
            Meltdowner.volleyHit(player, e, damage);
        }
        Meltdowner.motes(server, c, 18, 0.35, 0.09);
        server.playSound(null, c.x, c.y, c.z, ModSounds.MD_RAY_SMALL.get(), SoundSource.PLAYERS, 0.8f, 1.3f);
        server.playSound(null, c.x, c.y, c.z, ModSounds.MD_BALLSHOOT.get(), SoundSource.PLAYERS, 0.5f, 1.2f);
        org.academycraft.academycraft.ability.vanilla.meltdowner.skill.ElectronFieldSkill.onBurst(player);
        discard();
    }

    static boolean isHostile(LivingEntity e, Player owner) {
        if (e == owner || !e.isAlive() || e.isSpectator() || !Meltdowner.NOT_EFFECT.test(e)) {
            return false;
        }
        if (e instanceof OwnableEntity own && owner.getUUID().equals(own.getOwnerUUID())) {
            return false;
        }
        if (e instanceof Player p) {
            return !p.isCreative();
        }
        return e instanceof Enemy || (e instanceof Mob mob && mob.getTarget() == owner);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 64 * 64;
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
