package org.academycraft.academycraft.ability.vanilla.vecmanip;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.entity.EntityType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModDamageTypes;

/**
 * Vector Manipulation L4 -- Tactile Telekinesis (shoot) runtime (user design 2026-11-15: "push something with great
 * strength at close range; an entity takes damage on impact with something else; an item breaks when it falls. Full
 * mastery: can be held and launch multiple things; direction can be steered with the mouse after contact"). ALL tuning
 * here; the key handling is skill.TactileShootSkill.
 * <ul>
 *   <li>Launchable: living things, dropped items, projectiles, boats / minecarts, primed TNT, falling blocks; or the
 *   block you look at, torn out of the ground (hardness up to {@link #BLOCK_HARDNESS} + exp) and thrown -- it shatters
 *   on impact (TactileThrows.launchStack).</li>
 *   <li>A launched creature is a {@link Shot}: slamming into a wall, the ground (falling fast) or someone else hurts it
 *   (VECTOR_IMPACT, scaled by its speed) -- and that someone else too. A launched dropped item shatters on impact.</li>
 *   <li>Full mastery: while the key is held, up to {@link #MAX_HELD} things in front of you are grabbed and hover in
 *   front of you; release throws them all, and every shot then follows your crosshair for {@link #STEER_TICKS}.</li>
 * </ul>
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class VecTactileShoot {

    public static final double RANGE = 5.5, GRAB_RANGE = 7, GRAB_COS = Math.cos(Math.toRadians(35));
    public static final double SPEED = 2.4, SPEED_EXP = 1.6;
    public static final float IMPACT_BASE = 4f, IMPACT_PER_SPEED = 5f, IMPACT_EXP = 0.6f;
    public static final float BLOCK_HARDNESS = 3f, BLOCK_HARDNESS_EXP = 3f;
    public static final int MAX_HELD = 4, MAX_HOLD_TICKS = 200, STEER_TICKS = 30, SHOT_LIFE = 60;
    public static final float STEER_STRENGTH = 0.35f;
    /** Speed (blocks / tick) under which a hit wall / the ground doesn't count as an impact. */
    public static final double MIN_IMPACT_SPEED = 0.45;

    private static final List<Shot> SHOTS = new ArrayList<>();
    private static final List<Pending> PENDING = new ArrayList<>();
    /** Torn-out blocks hover this long, this far in front of the eyes, before being thrown. */
    public static final int HOVER_TICKS = 20;
    public static final double HOVER_POINT = 2.2;
    private static final Map<UUID, List<UUID>> HELD = new HashMap<>();

    private VecTactileShoot() {
    }

    // ---- what can be pushed ------------------------------------------------------------------------------------

    public static boolean launchable(ServerPlayer player, Entity e) {
        if (e == player || !e.isAlive() || e.isSpectator() || e.isPassenger() || e.isVehicle() && e.hasPassenger(player)) {
            return false;
        }
        if (e instanceof LivingEntity le) {
            return VecGround.canHit(player, le);
        }
        return e instanceof ItemEntity || e instanceof Projectile || e instanceof VehicleEntity || e instanceof PrimedTnt
                || e instanceof FallingBlockEntity;
    }

    /** Things in a cone in front of the player, nearest first (the full-mastery grab). */
    public static List<Entity> inCone(ServerPlayer player, int max) {
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        List<Entity> found = new ArrayList<>(player.level().getEntities(player, player.getBoundingBox().inflate(GRAB_RANGE), e -> {
            if (!launchable(player, e)) {
                return false;
            }
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double d = to.length();
            return d <= GRAB_RANGE && (d < 1.5 || to.scale(1 / d).dot(look) >= GRAB_COS) && player.hasLineOfSight(e);
        }));
        found.sort(Comparator.comparingDouble(e -> e.distanceToSqr(player)));
        return found.size() > max ? found.subList(0, max) : found;
    }

    public static double speed(float exp) {
        return SPEED + SPEED_EXP * exp;
    }

    // ---- launching ----------------------------------------------------------------------------------------------

    /** Throws {@code e} along the player's look; {@code steer} = follows the crosshair for a while (full mastery). */
    public static void launch(ServerPlayer player, Entity e, float exp, boolean steer) {
        Vec3 look = player.getLookAngle();
        Vec3 v = look.scale(speed(exp));
        if (e instanceof LivingEntity && e.onGround() && v.y < 0.3) {
            v = v.add(0, 0.3, 0); // unstick from the ground so the shove actually travels
        }
        if (e instanceof Projectile p) {
            p.setOwner(player);
        }
        e.setDeltaMovement(v);
        e.hurtMarked = true;
        e.hasImpulse = true;
        if (e instanceof LivingEntity || e instanceof ItemEntity) {
            SHOTS.add(new Shot(player, e, exp, steer));
        } else if (steer) {
            SHOTS.add(new Shot(player, e, exp, true)); // steering only; it handles its own impact
        }
        ServerLevel level = player.serverLevel();
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, e.getX(), e.getY(0.5), e.getZ(), 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.CLOUD, e.getX(), e.getY(0.5), e.getZ(), 6, 0.2, 0.2, 0.2, 0.08);
    }

    /**
     * Tears the looked-at block out; it first flies up to {@link #HOVER_POINT} blocks in front of you and hovers there
     * for {@link #HOVER_TICKS} (user 2026-11-17: launched straight away it was too fast to control), THEN it is thrown
     * along wherever you look at that moment (and shatters on impact). False = can't move that block.
     */
    public static boolean launchBlock(ServerPlayer player, BlockPos pos, float exp, boolean steer) {
        ServerLevel level = player.serverLevel();
        BlockState st = level.getBlockState(pos);
        if (!VecGround.changeable(level, pos, st) || st.getDestroySpeed(level, pos) > BLOCK_HARDNESS + BLOCK_HARDNESS_EXP * exp
                || !(st.getBlock().asItem() instanceof BlockItem)) {
            return false;
        }
        level.destroyBlock(pos, false, player);
        Set<BlockPos> changed = new HashSet<>();
        changed.add(pos.immutable());
        VecGround.report(player, changed);
        // Visual while hovering: a vanilla block display (no physics, can't hit anything), interpolated between ticks.
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:block_display");
        tag.put("block_state", NbtUtils.writeBlockState(st));
        tag.putInt("teleport_duration", 2);
        ListTag p = new ListTag();
        p.add(DoubleTag.valueOf(pos.getX()));
        p.add(DoubleTag.valueOf(pos.getY()));
        p.add(DoubleTag.valueOf(pos.getZ()));
        tag.put("Pos", p);
        Entity display = EntityType.loadEntityRecursive(tag, level, e -> e);
        if (display == null || !level.addFreshEntity(display)) {
            return false;
        }
        PENDING.add(new Pending(player, display, st, exp, steer));
        level.playSound(null, pos, st.getSoundType().getBreakSound(), SoundSource.PLAYERS, 1.0f, 0.7f);
        return true;
    }

    /** A torn-out block on its way to / hovering in front of the player, waiting to be thrown. */
    static final class Pending {
        final ServerLevel level;
        final UUID owner;
        final Entity display;
        final BlockState state;
        final float exp;
        final boolean steer;
        int age;

        Pending(ServerPlayer owner, Entity display, BlockState state, float exp, boolean steer) {
            this.level = owner.serverLevel();
            this.owner = owner.getUUID();
            this.display = display;
            this.state = state;
            this.exp = exp;
            this.steer = steer;
        }

        /** False once thrown (or lost). */
        boolean tick() {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
            if (player == null || !player.isAlive() || player.level() != level || !display.isAlive()) {
                shatter(display.position().add(0.5, 0.5, 0.5));
                display.discard();
                return false;
            }
            age++;
            Vec3 look = player.getLookAngle();
            // Display origin = block corner: aim its CENTRE at the hover point.
            Vec3 point = player.getEyePosition().add(look.scale(HOVER_POINT)).subtract(0.5, 0.7, 0.5);
            Vec3 at = display.position();
            Vec3 next = at.add(point.subtract(at).scale(age < HOVER_TICKS / 2 ? 0.3 : 0.6));
            display.teleportTo(next.x, next.y, next.z);
            if (age % 4 == 0) {
                level.sendParticles(ParticleTypes.END_ROD, next.x + 0.5, next.y + 0.5, next.z + 0.5, 1, 0.3, 0.3, 0.3, 0.01);
            }
            if (age < HOVER_TICKS) {
                return true;
            }
            display.discard();
            Vec3 from = next.add(0.5, 0.5, 0.5);
            float dmg = TactileThrows.LAUNCH_DAMAGE_BLOCK + TactileThrows.DAMAGE_PER_EXP * exp + IMPACT_PER_SPEED * (float) speed(exp) * 0.5f;
            Entity proj = TactileThrows.launchStack(player, new ItemStack(state.getBlock().asItem()), from, look.scale(speed(exp)), dmg);
            if (steer) {
                SHOTS.add(new Shot(player, proj, exp, true));
            }
            level.playSound(null, from.x, from.y, from.z, SoundEvents.BREEZE_SHOOT, SoundSource.PLAYERS, 1.0f, 0.6f);
            return false;
        }

        private void shatter(Vec3 at) {
            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, state), at.x, at.y, at.z,
                    20, 0.25, 0.25, 0.25, 0.1);
        }
    }

    // ---- full-mastery hold --------------------------------------------------------------------------------------

    public static void hold(ServerPlayer player, List<Entity> grabbed) {
        List<UUID> ids = new ArrayList<>();
        grabbed.forEach(e -> ids.add(e.getUUID()));
        HELD.put(player.getUUID(), ids);
    }

    /** Held things hover in a fan in front of the player; returns how many are still held. */
    public static int tickHeld(ServerPlayer player) {
        List<UUID> ids = HELD.get(player.getUUID());
        if (ids == null) {
            return 0;
        }
        ServerLevel level = player.serverLevel();
        Vec3 look = player.getLookAngle();
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
        int n = ids.size(), i = 0;
        for (Iterator<UUID> it = ids.iterator(); it.hasNext(); i++) {
            Entity e = level.getEntity(it.next());
            if (e == null || !e.isAlive() || e.distanceToSqr(player) > GRAB_RANGE * GRAB_RANGE * 4) {
                it.remove();
                continue;
            }
            double spread = n == 1 ? 0 : (i - (n - 1) / 2.0) * 1.6;
            Vec3 point = player.getEyePosition().add(look.scale(2.6 + e.getBbWidth())).add(right.scale(spread))
                    .subtract(0, e.getBbHeight() / 2, 0);
            e.setDeltaMovement(point.subtract(e.position()).scale(0.45));
            e.hurtMarked = true;
            e.fallDistance = 0;
            if (player.tickCount % 3 == 0) {
                level.sendParticles(ParticleTypes.END_ROD, e.getX(), e.getY(0.5), e.getZ(), 1, 0.3, 0.3, 0.3, 0.01);
            }
        }
        return ids.size();
    }

    /** Release: throws everything held (steered). Returns how many. */
    public static int releaseHeld(ServerPlayer player, float exp) {
        List<UUID> ids = HELD.remove(player.getUUID());
        if (ids == null) {
            return 0;
        }
        int n = 0;
        for (UUID id : ids) {
            Entity e = player.serverLevel().getEntity(id);
            if (e != null && e.isAlive()) {
                launch(player, e, exp, true);
                n++;
            }
        }
        return n;
    }

    public static void dropHeld(ServerPlayer player) {
        HELD.remove(player.getUUID());
    }

    // ---- flying shots -------------------------------------------------------------------------------------------

    static final class Shot {
        final ServerLevel level;
        final UUID owner, entity;
        final float exp;
        final boolean impacts;
        int steer, age;
        @Nullable
        Vec3 lastPos;
        Vec3 lastDelta = Vec3.ZERO, prevDelta = Vec3.ZERO;

        Shot(ServerPlayer owner, Entity e, float exp, boolean steer) {
            this.level = owner.serverLevel();
            this.owner = owner.getUUID();
            this.entity = e.getUUID();
            this.exp = exp;
            this.impacts = e instanceof LivingEntity || e instanceof ItemEntity;
            this.steer = steer ? STEER_TICKS : 0;
        }

        /** False once done. */
        boolean tick() {
            Entity e = level.getEntity(entity);
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
            if (e == null || !e.isAlive() || player == null || ++age > SHOT_LIFE) {
                return false;
            }
            // Movement measured by position (players' server-side velocity isn't reliable).
            Vec3 pos = e.position();
            if (lastPos != null) {
                prevDelta = lastDelta;
                lastDelta = pos.subtract(lastPos);
            }
            lastPos = pos;
            if (steer > 0) {
                steer--;
                Vec3 v = e.getDeltaMovement();
                double sp = Math.max(v.length(), 1.0);
                double dist = player.getEyePosition().distanceTo(pos) + sp;
                Vec3 aim = player.getEyePosition().add(player.getLookAngle().scale(dist)).subtract(e.getBoundingBox().getCenter());
                if (aim.lengthSqr() > 1e-3) {
                    Vec3 nv = v.normalize().lerp(aim.normalize(), STEER_STRENGTH).normalize().scale(sp);
                    e.setDeltaMovement(nv);
                    e.hurtMarked = true;
                }
            }
            if (!impacts) {
                return steer > 0;
            }
            if (age < 2) {
                return true;
            }
            Vec3 before = prevDelta.lengthSqr() > lastDelta.lengthSqr() ? prevDelta : lastDelta;
            double speed = before.length();
            // Someone else in the way: both take the blow.
            LivingEntity other = null;
            for (LivingEntity o : level.getEntitiesOfClass(LivingEntity.class, e.getBoundingBox().inflate(0.35),
                    o -> o != e && VecGround.canHit(player, o))) {
                other = o;
                break;
            }
            boolean wall = e.horizontalCollision && Math.hypot(before.x, before.z) > MIN_IMPACT_SPEED;
            boolean ground = e.onGround() && before.y < -MIN_IMPACT_SPEED;
            if (other != null && speed > MIN_IMPACT_SPEED * 0.6 || wall || ground) {
                impact(player, e, other, Math.max(speed, MIN_IMPACT_SPEED));
                return false;
            }
            // Came to rest without hitting anything.
            return !(age > 6 && speed < 0.12);
        }

        private void impact(ServerPlayer player, Entity e, @Nullable LivingEntity other, double speed) {
            float dmg = (IMPACT_BASE + IMPACT_PER_SPEED * (float) speed) * (1 + IMPACT_EXP * exp);
            if (e instanceof ItemEntity item) {
                ItemStack st = item.getItem();
                level.sendParticles(st.getItem() instanceof BlockItem bi
                                ? new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, bi.getBlock().defaultBlockState())
                                : new ItemParticleOption(ParticleTypes.ITEM, st),
                        e.getX(), e.getY() + 0.2, e.getZ(), 18, 0.2, 0.2, 0.2, 0.12);
                level.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.9f, 0.9f);
                item.discard(); // shatters (user: "an item breaks when it falls")
                dmg *= 0.5f;
            } else if (e instanceof LivingEntity le) {
                le.invulnerableTime = 0;
                le.hurt(ModDamageTypes.source(ModDamageTypes.VECTOR_IMPACT, player, player), dmg);
            }
            if (other != null) {
                other.invulnerableTime = 0;
                other.hurt(ModDamageTypes.source(ModDamageTypes.VECTOR_IMPACT, player, player), dmg);
                Vec3 push = lastDelta.lengthSqr() > 1e-4 ? lastDelta.normalize() : player.getLookAngle();
                other.push(push.x * 0.9, 0.3, push.z * 0.9);
                other.hurtMarked = true;
            }
            level.sendParticles(ParticleTypes.EXPLOSION, e.getX(), e.getY(0.5), e.getZ(), 1, 0, 0, 0, 0);
            level.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 1.0f, 0.8f);
            ImpactExp.grant(player);
        }
    }

    /** Exp for every impact landed. */
    static final class ImpactExp {
        static void grant(ServerPlayer player) {
            var ability = player.getData(org.academycraft.academycraft.ability.ModAttachments.ABILITY_DATA);
            var category = ability.hasCategory()
                    ? org.academycraft.academycraft.ability.CategoryManager.INSTANCE.get(ability.getCategory()) : null;
            if (category == null) {
                return;
            }
            category.getSkills().stream().filter(s -> s.getId().equals(VecManip.TACTILE_SHOOT)).findFirst().ifPresent(s -> {
                ability.addSkillExp(s, 0.003f);
                player.syncData(org.academycraft.academycraft.ability.ModAttachments.ABILITY_DATA);
            });
        }
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel server)) {
            return;
        }
        // Pending blocks first: a throw adds a Shot, ticked from the next tick on.
        PENDING.removeIf(p -> p.level == server && !p.tick());
        for (Iterator<Shot> it = SHOTS.iterator(); it.hasNext(); ) {
            Shot s = it.next();
            if (s.level == server && !s.tick()) {
                it.remove();
            }
        }
    }

    /** Hovering block displays are real (saved) entities: never leave one behind in the world. */
    @SubscribeEvent
    public static void onServerStopping(net.neoforged.neoforge.event.server.ServerStoppingEvent event) {
        PENDING.forEach(p -> p.display.discard());
        PENDING.clear();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        SHOTS.clear();
        HELD.clear();
        PENDING.clear();
    }
}
