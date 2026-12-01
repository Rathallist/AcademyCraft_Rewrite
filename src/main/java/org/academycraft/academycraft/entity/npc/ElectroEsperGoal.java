package org.academycraft.academycraft.entity.npc;

import java.util.EnumSet;
import java.util.List;
import java.util.function.IntSupplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.ability.ModDamageTypes;
import org.academycraft.academycraft.entity.ArcEffectEntity;
import org.academycraft.academycraft.entity.RippleMarkEntity;
import org.academycraft.academycraft.sound.ModSounds;

/**
 * NPC Electromaster combat (user 2026-11-15: NPC espers use Electromaster for now, levels 1-3; the Railgun is a
 * level 5 skill, so NPCs don't get it). Player skills are bound to ServerPlayer, so NPCs get this goal instead, a
 * scaled-down copy of the player skills' behaviour and effects. ALL tuning here.
 * <ul>
 *   <li>Level 1: Arc Generation -- arc zap at the target.</li>
 *   <li>Level 2: Thunder Bolt (direct hit + small splash + slowness), arcs while it cools down.</li>
 *   <li>Level 3: Thunder Clap (2 s charge: crackle around the esper, ripple marker on the target, then a lightning
 *   strike with area damage), Thunder Bolt while Thunder Clap cools down (user: no arcs at level 3).</li>
 * </ul>
 * <b>CP / overload</b> (user 2026-11-15: they struck too fast): each esper has the PLAYER pools of its level
 * ({@link #MAX_CP} / {@link #MAX_OVERLOAD}) and pays the player skills' costs at 0 exp; CP and overload recover at the
 * clone rates ({@link #CP_REGEN} / {@link #OVERLOAD_RECOVERY} of max per tick, via {@link #tickGauges} from the
 * entity's tick). An esper that can't afford anything RETREATS (runs away from its target, no melee) until CP is
 * back above {@link #RETURN_CP} and overload below {@link #RETURN_OVERLOAD} of max, then comes back (user 2026-11-15). Thunder Clap drains CP every charge tick and fizzles if it runs dry, like the player skill.
 * An esper with CP left but too OVERLOADED to cast anything closes in and fights hand to hand until it can cast again
 * (user 2026-11-16: it used to stand there doing nothing). It REMEMBERS its target while retreating (the target
 * goals drop a target they can't see for 3 s), so it comes back for the same opponent once recovered.
 * <p>
 * All hits are ELECTRIC with the esper as the attacker (armour insulation, implant disruption, the enforcement floor
 * {@code city.Subdue} all apply). Splash / area damage never touches citizens, city robots or players who aren't
 * wanted -- only the target and anyone hostile to the city. Keeps its distance with line of sight; takes MOVE + LOOK.
 */
public class ElectroEsperGoal extends Goal {

    public static final float ARC_RANGE = 10, ARC_DAMAGE = 4;
    public static final int ARC_COOLDOWN = 30;
    /** Player Thunder Bolt at 0 exp: 10 direct / 6 splash in 8 blocks, 120 t. NPC: same direct, smaller splash. */
    public static final float BOLT_RANGE = 16, BOLT_DAMAGE = 10, BOLT_SPLASH = 5, BOLT_SPLASH_RADIUS = 3;
    public static final int BOLT_COOLDOWN = 120, BOLT_COOLDOWN_L3 = 40;
    /** Player Thunder Clap at 0 exp: 2-3 s charge, 36 in 15 blocks. NPC: 2 s charge, 2/3 of the damage, 5 blocks. */
    public static final float CLAP_RANGE = 24, CLAP_DAMAGE = 24, CLAP_RADIUS = 5;
    public static final int CLAP_CHARGE = 40, CLAP_COOLDOWN = 300;

    /**
     * NPC pools by level (index 1..3). Overload = the player's (CpData.INIT_OVERLOAD: it paces casting). CP = the
     * player's for level 1 (120, already ~4 arcs), HALF for level 2 (2000 -> 1000) and ~3/4 for level 3 (2600 -> 2000: it has no cheap arcs, so it would empty first;
     * user 2026-11-15: shorten their opening burst before they retreat).
     */
    public static final float[] MAX_CP = {0, 120, 1000, 2000}, MAX_OVERLOAD = {0, 30, 280, 500};
    /** Player skill costs at 0 exp: {overload, cp}. Thunder Clap: overload up front + CP per charge tick. */
    public static final float ARC_OL = 18, ARC_CP = 30, BOLT_OL = 50, BOLT_CP = 280, CLAP_OL = 390, CLAP_CP_PER_TICK = 12.5f; // clap charge: half the player cost, like the halved pools
    /** Recovery per tick as a fraction of the max (CloneEntity's rates: CP full in ~2 min, overload in ~12 s). */
    public static final float CP_REGEN = 0.0004f, OVERLOAD_RECOVERY = 0.004f;

    /** Back in the fight once CP >= this fraction of max AND overload <= this fraction of max. */
    public static final float RETURN_CP = 0.5f, RETURN_OVERLOAD = 0.5f;
    /*
     * Retreat only when CP can't pay for anything. Overload just PACES casting (hold position until it cools: level 1
     * has a 30 pool and one arc costs 18, so treating overload as "spent" made it run off after every second arc).
     */
    /** How far to run from the target while recovering. */
    public static final int RETREAT_DISTANCE = 16;

    private float cp = -1, overload;
    private boolean retreating;
    private int repath;

    private final PathfinderMob mob;
    private final IntSupplier level;
    private int arcCd, boltCd = 40, clapCd = 60, charging = -1, meleeCd;
    /** The opponent being fought / fled from -- restored as the target if a target goal drops it mid-retreat. */
    private LivingEntity grudge;
    /** Melee swing interval while overloaded (ticks). */
    public static final int MELEE_COOLDOWN = 20;
    private RippleMarkEntity marker;

    public ElectroEsperGoal(PathfinderMob mob, IntSupplier level) {
        this.mob = mob;
        this.level = level;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private int lvl() {
        return Math.max(1, Math.min(3, level.getAsInt()));
    }

    /** Call every server tick from the entity (the goal itself only ticks while it runs). */
    public void tickGauges() {
        int l = lvl();
        if (cp < 0) {
            cp = MAX_CP[l];
        }
        cp = Math.min(MAX_CP[l], cp + CP_REGEN * MAX_CP[l]);
        overload = Math.max(0, overload - OVERLOAD_RECOVERY * MAX_OVERLOAD[l]);
        if (retreating && cp >= RETURN_CP * MAX_CP[l] && overload <= RETURN_OVERLOAD * MAX_OVERLOAD[l]) {
            retreating = false; // recovered: back to the fight
        }
        LivingEntity t = mob.getTarget();
        if (t != null && t.isAlive()) {
            grudge = t;
        } else if (grudge != null) {
            if (!grudge.isAlive() || grudge.isRemoved() || grudge.level() != mob.level() || mob.distanceToSqr(grudge) > 48 * 48
                    || grudge instanceof Player p && (p.isCreative() || p.isSpectator())) {
                grudge = null;
            } else if (retreating) {
                mob.setTarget(grudge); // lost sight while fleeing: keep the fight going (retreat, then come back)
            } else {
                grudge = null; // dropped for another reason (stood down, subdued...): let it go
            }
        }
    }

    /** True while it is still set on an opponent it backed off from (enforcers don't stand down meanwhile). */
    public boolean holdsGrudge() {
        return retreating && grudge != null;
    }

    public boolean isRetreating() {
        return retreating;
    }

    private boolean affords(float ol, float cpCost) {
        int l = lvl();
        return cp >= cpCost && overload + ol <= MAX_OVERLOAD[l];
    }

    private void pay(float ol, float cpCost) {
        cp -= cpCost;
        overload += ol;
    }

    /** Out of CP (retreat): can't pay for the cheapest ability of this level. */
    private boolean spent() {
        return cp < (lvl() <= 2 ? ARC_CP : BOLT_CP);
    }

    /** Anything castable right now. A Thunder Clap charge in progress counts. */
    private boolean canCastAnything() {
        if (cp < 0 || charging >= 0) {
            return true;
        }
        int l = lvl();
        return (l <= 2 && affords(ARC_OL, ARC_CP)) || (l >= 2 && affords(BOLT_OL, BOLT_CP))
                || (l >= 3 && affords(CLAP_OL, CLAP_CP_PER_TICK * CLAP_CHARGE));
    }

    @Override
    public boolean canUse() {
        LivingEntity t = mob.getTarget();
        return t != null && t.isAlive(); // also runs while retreating, so melee never takes over
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
        endCharge();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    private float keepRange(int l) {
        return (l <= 2 ? ARC_RANGE : BOLT_RANGE) * 0.7f; // levels 1-2 close to arc range (level 2 arcs between bolts)
    }

    @Override
    public void tick() {
        LivingEntity t = mob.getTarget();
        if (t == null || !(mob.level() instanceof ServerLevel server)) {
            return;
        }
        int l = lvl();
        mob.getLookControl().setLookAt(t, 30f, 30f);
        double dist = mob.distanceTo(t);
        boolean see = mob.getSensing().hasLineOfSight(t);
        arcCd--;
        boltCd--;
        clapCd--;

        // Out of CP / overloaded: run away from the target until recovered (see tickGauges).
        if (charging < 0 && !retreating && !canCastAnything() && spent()) {
            retreating = true;
            repath = 0;
        }
        if (retreating) {
            if (--repath <= 0 || mob.getNavigation().isDone()) {
                repath = 20;
                double speed = dist < 8 ? 1.3 : 1.0;
                Vec3 away = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(mob, RETREAT_DISTANCE, 7, t.position());
                if (away == null || !mob.getNavigation().moveTo(away.x, away.y, away.z, speed)) {
                    retreatFallback(t, speed); // the random helper rejects water / tight spots
                }
            }
            return;
        }

        // Thunder Clap charge in progress: stand still, crackle, the marker follows the target.
        if (charging >= 0) {
            mob.getNavigation().stop();
            charging++;
            if (cp < CLAP_CP_PER_TICK) {
                endCharge(); // ran dry mid-charge: no strike (player skill rule)
                clapCd = CLAP_COOLDOWN / 2;
                return;
            }
            cp -= CLAP_CP_PER_TICK;
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 6, 2, false, false));
            if (charging % 4 == 0) {
                ArcEffectEntity.spawnSurround(server, mob, 2);
            }
            if (charging % 10 == 0) {
                server.playSound(null, mob.blockPosition(), ModSounds.EM_ARC_WEAK.get(), SoundSource.HOSTILE, 0.35f, 1.3f);
            }
            if (marker != null && marker.isAlive()) {
                marker.refresh(t.position());
            }
            if (charging >= CLAP_CHARGE) {
                Vec3 hit = t.position();
                endCharge();
                clapCd = CLAP_COOLDOWN;
                if (dist <= CLAP_RANGE) {
                    LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(server);
                    if (bolt != null) {
                        bolt.moveTo(hit);
                        bolt.setVisualOnly(true); // damage only from the area below, like the player skill
                        server.addFreshEntity(bolt);
                    }
                    for (LivingEntity v : victims(server, hit, CLAP_RADIUS, t)) {
                        hit(v, CLAP_DAMAGE);
                    }
                }
            }
            return;
        }

        meleeCd--;
        if (!canCastAnything()) {
            // CP left but too overloaded to cast: fight hand to hand until it cools down.
            mob.getNavigation().moveTo(t, 1.2);
            if (meleeCd <= 0 && mob.isWithinMeleeAttackRange(t) && see) {
                meleeCd = MELEE_COOLDOWN;
                mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                mob.doHurtTarget(t);
            }
            return;
        }
        if (dist > keepRange(l) || !see) {
            mob.getNavigation().moveTo(t, 1.1);
        } else {
            mob.getNavigation().stop();
        }
        if (!see) {
            return;
        }
        if (l >= 3 && clapCd <= 0 && dist <= CLAP_RANGE && affords(CLAP_OL, CLAP_CP_PER_TICK * CLAP_CHARGE)) {
            pay(CLAP_OL, 0);
            charging = 0;
            marker = RippleMarkEntity.spawn(server, t.position());
            server.addFreshEntity(marker);
            // NOT em.charge_loop: that's a long streamed loop a player skill stops on release -- played one-shot by
            // NPCs it ran its full length and stacked into a loud buzz (user report 2026-11-15). Short crackles instead.
            server.playSound(null, mob.blockPosition(), ModSounds.EM_ARC_STRONG.get(), SoundSource.HOSTILE, 0.6f, 1.4f);
            return;
        }
        if (l >= 2 && boltCd <= 0 && dist <= BOLT_RANGE && affords(BOLT_OL, BOLT_CP)) {
            pay(BOLT_OL, BOLT_CP);
            boltCd = l >= 3 ? BOLT_COOLDOWN_L3 : BOLT_COOLDOWN;
            thunderBolt(server, t);
            arcCd = Math.max(arcCd, 10);
            return;
        }
        if (l <= 2 && arcCd <= 0 && dist <= ARC_RANGE && affords(ARC_OL, ARC_CP)) {
            pay(ARC_OL, ARC_CP);
            arcCd = ARC_COOLDOWN;
            Vec3 eye = mob.getEyePosition();
            Vec3 aim = t.position().add(0, t.getBbHeight() * 0.5, 0);
            server.addFreshEntity(ArcEffectEntity.spawn(server, eye, aim.subtract(eye).normalize(), (float) eye.distanceTo(aim)));
            hit(t, ARC_DAMAGE);
            server.playSound(null, mob.blockPosition(), ModSounds.EM_ARC_WEAK.get(), SoundSource.HOSTILE, 0.7f, 1.1f);
            mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        }
    }

    /** Thunder Bolt: instant hit on the target, weaker splash around it, slowness (player skill, exp > 0.2 style). */
    private void thunderBolt(ServerLevel server, LivingEntity t) {
        Vec3 eye = mob.getEyePosition();
        Vec3 aim = t.position().add(0, t.getBbHeight() * 0.5, 0);
        server.addFreshEntity(ArcEffectEntity.spawn(server, eye, aim.subtract(eye).normalize(), (float) eye.distanceTo(aim)));
        hit(t, BOLT_DAMAGE);
        t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 3), mob);
        for (LivingEntity v : victims(server, aim, BOLT_SPLASH_RADIUS, t)) {
            if (v != t) {
                hit(v, BOLT_SPLASH);
            }
        }
        server.playSound(null, mob.blockPosition(), ModSounds.EM_ARC_STRONG.get(), SoundSource.HOSTILE, 0.8f, 1f);
        mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    /** Area victims: the target + whoever the city would fight anyway -- never citizens, city robots, bystanders. */
    private List<LivingEntity> victims(ServerLevel server, Vec3 at, double radius, LivingEntity target) {
        return server.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius), e -> e.isAlive() && e != mob
                && (e == target || !(e instanceof CityNpcEntity) && !(e instanceof org.academycraft.academycraft.entity.robot.CityRobotEntity)
                && (!(e instanceof Player p) || org.academycraft.academycraft.city.CityLaw.isWanted(p))
                && !(e instanceof net.minecraft.world.entity.animal.Animal)));
    }

    /** Straight away from the target, then 45 / 90 degrees off it, at 12 then 6 blocks: first reachable point wins. */
    private void retreatFallback(LivingEntity t, double speed) {
        Vec3 dir = mob.position().subtract(t.position()).multiply(1, 0, 1);
        if (dir.lengthSqr() < 1.0E-4) {
            dir = new Vec3(1, 0, 0);
        }
        dir = dir.normalize();
        for (double len : new double[]{12, 6}) {
            for (double deg : new double[]{0, 45, -45, 90, -90}) {
                Vec3 d = dir.yRot((float) Math.toRadians(deg)).scale(len);
                int x = net.minecraft.util.Mth.floor(mob.getX() + d.x), z = net.minecraft.util.Mth.floor(mob.getZ() + d.z);
                int y = mob.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (Math.abs(y - mob.getY()) <= 6 && mob.getNavigation().moveTo(x + 0.5, y, z + 0.5, speed)) {
                    return;
                }
            }
        }
    }

    private void hit(LivingEntity t, float damage) {
        t.invulnerableTime = 0;
        t.hurt(ModDamageTypes.electric(mob), damage);
    }

    private void endCharge() {
        charging = -1;
        if (marker != null) {
            marker.discard();
            marker = null;
        }
    }
}
