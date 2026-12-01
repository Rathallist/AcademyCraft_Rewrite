package org.academycraft.academycraft.ability.vanilla.vecmanip;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.academycraft.academycraft.Academycraft;

/**
 * Tactile Telekinesis (strength) throwing (user 2026-11-15). ALL tuning here.
 * <ul>
 *   <li>THROWN items (eggs, snowballs, splash potions, tridents...) thrown with Tactile on fly x{@link #THROW_SPEED} and
 *   hit for {@link #THROW_DAMAGE} (+ exp). Ender pearls are left alone (teleporting).</li>
 *   <li>RIGHT-CLICK (in the air) with an item or block that has NO right-click use of its own -- not a weapon, food,
 *   armour or anything overriding Item#use -- launches it: {@link #LAUNCH_DAMAGE_ITEM} / {@link #LAUNCH_DAMAGE_BLOCK}
 *   (+ exp), costs {@link #LAUNCH_CP} CP / {@link #LAUNCH_OL} overload (scaled by analysis); the item / block BREAKS
 *   on impact (user 2026-11-15).</li>
 * </ul>
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class TactileThrows {

    public static final double THROW_SPEED = 2.2, LAUNCH_SPEED = 2.6;
    public static final float THROW_DAMAGE = 5f, LAUNCH_DAMAGE_ITEM = 6f, LAUNCH_DAMAGE_BLOCK = 10f, DAMAGE_PER_EXP = 6f;
    public static final float LAUNCH_CP = 45f, LAUNCH_OL = 6f;
    private static final String TAG_DAMAGE = "academycraft_tactile_damage", TAG_LAUNCHED = "academycraft_tactile_launched";

    private TactileThrows() {
    }

    private static boolean tactileOn(Entity e) {
        return e instanceof ServerPlayer p && VecManip.data(p).tactile() && VecManip.learned(p, VecManip.TACTILE);
    }

    private static float bonus(ServerPlayer p) {
        return DAMAGE_PER_EXP * p.getData(org.academycraft.academycraft.ability.ModAttachments.ABILITY_DATA).getSkillExp(VecManip.TACTILE);
    }

    /** Thrown by hand with Tactile on: faster + damaging. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Projectile proj) || proj.getPersistentData().contains(TAG_DAMAGE)) {
            return;
        }
        boolean thrown = proj instanceof ThrowableItemProjectile && !(proj instanceof ThrownEnderpearl) || proj instanceof ThrownTrident;
        if (!thrown || !tactileOn(proj.getOwner()) || proj.tickCount > 1) {
            return;
        }
        ServerPlayer p = (ServerPlayer) proj.getOwner();
        proj.setDeltaMovement(proj.getDeltaMovement().scale(THROW_SPEED));
        proj.getPersistentData().putFloat(TAG_DAMAGE, THROW_DAMAGE + bonus(p));
    }

    /** Right-click in the air with a plain item / block: launch it. */
    @SubscribeEvent
    public static void onRightClick(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !tactileOn(p)) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || !launchable(stack)) {
            return;
        }
        if (!VecManip.consume(p, LAUNCH_OL, LAUNCH_CP)) {
            return;
        }
        ItemStack one = stack.copyWithCount(1);
        if (!p.getAbilities().instabuild) {
            stack.shrink(1);
        }
        Vec3 look = p.getLookAngle();
        boolean block = one.getItem() instanceof BlockItem;
        launchStack(p, one, p.getEyePosition().add(look.scale(0.4)), look.scale(LAUNCH_SPEED),
                (block ? LAUNCH_DAMAGE_BLOCK : LAUNCH_DAMAGE_ITEM) + bonus(p));
        p.swing(event.getHand(), true);
        p.level().playSound(null, p.blockPosition(), SoundEvents.BREEZE_SHOOT, SoundSource.PLAYERS, 0.8f, block ? 0.6f : 1.1f);
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    /**
     * Launches {@code one} (an item or block stack) as a Snowball that renders it, hits for {@code damage} and BREAKS on
     * impact (shared with Tactile Shoot's ripped-out blocks).
     */
    public static Snowball launchStack(ServerPlayer p, ItemStack one, Vec3 pos, Vec3 velocity, float damage) {
        Snowball proj = new Snowball(p.level(), p); // renders the launched item (ItemSupplier)
        proj.setItem(one);
        proj.setPos(pos);
        proj.setDeltaMovement(velocity);
        proj.getPersistentData().putFloat(TAG_DAMAGE, damage);
        proj.getPersistentData().put(TAG_LAUNCHED, one.save(p.registryAccess()));
        p.level().addFreshEntity(proj);
        return proj;
    }

    /** Plain items and blocks only: no weapons / tools with their own right-click, food, armour... */
    public static boolean launchable(ItemStack stack) {
        Item item = stack.getItem();
        if (stack.has(DataComponents.FOOD) || stack.has(DataComponents.TOOL) || stack.isDamageableItem()
                || item instanceof org.academycraft.academycraft.weapon.GunItem) {
            return false;
        }
        if (item instanceof BlockItem) {
            return true; // right-click in the air does nothing for a block
        }
        try {
            // Anything overriding Item#use already has a right-click effect of its own.
            return item.getClass().getMethod("use", net.minecraft.world.level.Level.class, net.minecraft.world.entity.player.Player.class,
                    net.minecraft.world.InteractionHand.class).getDeclaringClass() == Item.class;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    /** Impact: the damage (thrower = attacker); a launched item drops where it lands. */
    @SubscribeEvent
    public static void onImpact(ProjectileImpactEvent event) {
        Projectile proj = event.getProjectile();
        if (proj.level().isClientSide() || !proj.getPersistentData().contains(TAG_DAMAGE)) {
            return;
        }
        HitResult hit = event.getRayTraceResult();
        if (hit instanceof EntityHitResult eh && eh.getEntity() instanceof LivingEntity target && target != proj.getOwner()) {
            float dmg = proj.getPersistentData().getFloat(TAG_DAMAGE);
            target.invulnerableTime = 0;
            target.hurt(proj.damageSources().thrown(proj, proj.getOwner()), dmg);
            Vec3 push = proj.getDeltaMovement().normalize().scale(0.8);
            target.push(push.x, 0.25, push.z);
        }
        if (proj.getPersistentData().contains(TAG_LAUNCHED)) {
            // The launched item / block BREAKS on impact (user 2026-11-15): shatter particles + break sound, nothing dropped.
            ItemStack.parse(proj.registryAccess(), proj.getPersistentData().getCompound(TAG_LAUNCHED)).ifPresent(st -> {
                Vec3 at = hit.getLocation();
                if (proj.level() instanceof net.minecraft.server.level.ServerLevel server) {
                    if (st.getItem() instanceof BlockItem bi) {
                        server.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK,
                                bi.getBlock().defaultBlockState()), at.x, at.y, at.z, 30, 0.25, 0.25, 0.25, 0.15);
                        server.playSound(null, at.x, at.y, at.z, bi.getBlock().defaultBlockState().getSoundType().getBreakSound(),
                                SoundSource.PLAYERS, 1f, 0.9f);
                    } else {
                        server.sendParticles(new net.minecraft.core.particles.ItemParticleOption(net.minecraft.core.particles.ParticleTypes.ITEM, st),
                                at.x, at.y, at.z, 16, 0.15, 0.15, 0.15, 0.12);
                        server.playSound(null, at.x, at.y, at.z, SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.9f, 1f);
                    }
                }
            });
            proj.getPersistentData().remove(TAG_LAUNCHED);
        }
        proj.getPersistentData().remove(TAG_DAMAGE);
    }
}
