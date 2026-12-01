package org.academycraft.academycraft.weapon;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.academycraft.academycraft.item.ModDataComponents;

/**
 * A Phase 6 gun. Right-click fires (semi-automatic guns: once per click with a cooldown; the assault rifle fires while
 * the button is held -- holding it slows you like a drawn bow). Ballistic guns keep their loaded rounds in
 * {@link WeaponItems#ROUNDS}; the Reload key (WeaponService.reload) swaps in a magazine item. The stun gun keeps its
 * charge in the shared ENERGY component (IEnergyStorage capability, charged at a Node). {@link #fire} is also used by
 * NPCs and clones ({@code infinite} = no ammo use).
 */
public class GunItem extends Item implements software.bernie.geckolib.animatable.GeoItem {

    private final GunType type;
    private final software.bernie.geckolib.animatable.instance.AnimatableInstanceCache cache =
            software.bernie.geckolib.util.GeckoLibUtil.createInstanceCache(this);
    /** Spread multipliers: aimed down the sights / from the hip. */
    public static final float AIM_SPREAD = 0.35f, SCOPE_SPREAD = 0.2f, HIP_SPREAD = 1.4f;

    public GunItem(GunType type, Properties properties) {
        super(properties.stacksTo(1));
        this.type = type;
    }

    public GunType type() {
        return type;
    }

    // ---- ammo ----

    public int ammo(ItemStack stack) {
        return type.energy() ? stack.getOrDefault(ModDataComponents.ENERGY.get(), 0) / GunType.STUN_SHOT_ENERGY
                : stack.getOrDefault(WeaponItems.ROUNDS.get(), 0);
    }

    public int energy(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.ENERGY.get(), 0);
    }

    public void setEnergy(ItemStack stack, int e) {
        stack.set(ModDataComponents.ENERGY.get(), Mth.clamp(e, 0, type.capacity));
    }

    private void useAmmo(ItemStack stack) {
        if (type.energy()) {
            setEnergy(stack, energy(stack) - GunType.STUN_SHOT_ENERGY);
        } else {
            stack.set(WeaponItems.ROUNDS.get(), Math.max(0, ammo(stack) - 1));
        }
    }

    /** Item energy capability (stun gun only): charged by Nodes / the Current Charging skill. */
    public IEnergyStorage createEnergyStorage(ItemStack stack) {
        return new IEnergyStorage() {
            @Override
            public int receiveEnergy(int max, boolean simulate) {
                int cur = energy(stack), n = Math.min(Math.min(max, 100), type.capacity - cur);
                if (n > 0 && !simulate) {
                    setEnergy(stack, cur + n);
                }
                return Math.max(0, n);
            }

            @Override
            public int extractEnergy(int max, boolean simulate) {
                return 0;
            }

            @Override
            public int getEnergyStored() {
                return energy(stack);
            }

            @Override
            public int getMaxEnergyStored() {
                return type.capacity;
            }

            @Override
            public boolean canExtract() {
                return false;
            }

            @Override
            public boolean canReceive() {
                return true;
            }
        };
    }

    // ---- firing ----

    /**
     * Fires one shot (all pellets) from {@code shooter} along its look direction, server side. Plays the sound.
     * @return false when out of ammo (dry click)
     */
    public boolean fire(LivingEntity shooter, ItemStack stack, boolean infinite) {
        return fire(shooter, stack, shooter.getEyePosition().add(shooter.getLookAngle().scale(64)), infinite, true);
    }

    /**
     * Fires from the gun's muzzle ({@link #muzzle}) toward the point {@code target} (players: what the crosshair is on,
     * see {@link #aimPoint}; NPCs / clones: their target) -- so the round visibly leaves the gun yet still lands under
     * the crosshair. {@code aimed} = down the sights (tight spread, gun raised to the eye line) vs from the hip.
     */
    public boolean fire(LivingEntity shooter, ItemStack stack, Vec3 target, boolean infinite, boolean aimed) {
        Level level = shooter.level();
        Vec3 from = muzzle(shooter, aimed && type == GunType.ASSAULT_RIFLE ? 2 : aimed ? 1 : 0);
        Vec3 look = target.subtract(from);
        look = look.lengthSqr() < 1.0e-4 ? shooter.getLookAngle() : look.normalize();
        if (!infinite && ammo(stack) <= 0) {
            level.playSound(null, shooter.blockPosition(), SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.5f, 1.8f);
            return false;
        }
        for (int k = 0; k < type.pellets; k++) {
            BulletEntity b = BulletEntity.create(level, shooter, type.kind, type.damage, type.lifetime);
            b.setPos(from.x, from.y, from.z);
            float spread = type.spread * (aimed ? (type == GunType.ASSAULT_RIFLE ? SCOPE_SPREAD : AIM_SPREAD) : HIP_SPREAD);
            if (type.pellets > 1) {
                spread = Math.max(spread, type.spread * 0.7f); // a shotgun stays a shotgun when aimed
            }
            b.shoot(look.x, look.y, look.z, type.velocity, spread);
            level.addFreshEntity(b);
        }
        if (!infinite) {
            useAmmo(stack);
        }
        level.playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(), type.sound(), SoundSource.PLAYERS, type.volume(), type.pitch());
        if (level instanceof net.minecraft.server.level.ServerLevel server) {
            Vec3 muzzle = from.add(look.scale(0.3));
            for (net.minecraft.server.level.ServerPlayer viewer : server.players()) {
                // The assault rifle's shooter gets no muzzle smoke (it fogged the scope / first-person view).
                if (viewer.distanceToSqr(muzzle) > 64 * 64 || (viewer == shooter && type == GunType.ASSAULT_RIFLE)) {
                    continue;
                }
                server.sendParticles(viewer, type.energy() ? net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK
                        : net.minecraft.core.particles.ParticleTypes.SMOKE, false, muzzle.x, muzzle.y, muzzle.z, 3, 0.03, 0.03, 0.03, 0.01);
                if (!type.energy()) {
                    server.sendParticles(viewer, net.minecraft.core.particles.ParticleTypes.FLAME, false, muzzle.x, muzzle.y, muzzle.z,
                            1, 0.02, 0.02, 0.02, 0.003);
                }
            }
        }
        return true;
    }

    /** Is {@code player} aiming this gun (right-click held)? */
    public boolean isAiming(Player player) {
        return player.isUsingItem() && player.getUseItem().getItem() == this;
    }

    /**
     * Where a round leaves the gun, relative to the eye: toward the main-hand side, lower and a bit forward (from the
     * hip); much closer to the centre line when the gun is raised to aim; dead centre under the eye through a scope.
     * Falls back to the eye when the muzzle would be inside a wall. {@code mode}: 0 hip, 1 aimed, 2 scoped.
     */
    public static Vec3 muzzle(LivingEntity shooter, int mode) {
        Vec3 eye = shooter.getEyePosition();
        Vec3 look = shooter.getLookAngle();
        double yaw = Math.toRadians(shooter.getYRot());
        double sign = shooter.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT ? -1 : 1;
        double side = sign * (mode == 0 ? 0.32 : mode == 1 ? 0.12 : 0.0);
        double down = mode == 0 ? 0.32 : mode == 1 ? 0.14 : 0.08;
        double fwd = mode == 0 ? 0.45 : 0.6;
        Vec3 p = eye.add(-Math.cos(yaw) * side, -down, -Math.sin(yaw) * side).add(look.scale(fwd));
        var clip = shooter.level().clip(new net.minecraft.world.level.ClipContext(eye, p, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, shooter));
        return clip.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? p : eye;
    }

    /** What the crosshair is on: the first block or being along the look (96 blocks) -- Fate addon's aimPoint. */
    public static Vec3 aimPoint(LivingEntity shooter) {
        Level level = shooter.level();
        Vec3 eye = shooter.getEyePosition();
        Vec3 look = shooter.getLookAngle();
        Vec3 end = eye.add(look.scale(96.0));
        var block = level.clip(new net.minecraft.world.level.ClipContext(eye, end, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, shooter));
        Vec3 aim = block.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? end : block.getLocation();
        var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(level, shooter, eye, aim,
                shooter.getBoundingBox().expandTowards(aim.subtract(eye)).inflate(1.0), e -> e.isPickable() && !e.isSpectator() && e != shooter, 0.3F);
        if (hit != null) {
            aim = hit.getEntity().getBoundingBox().getCenter();
        }
        return aim;
    }

    /** Right-click (held) = aim down the sights: zoom, tighter spread, slower walk. Shooting is the attack key. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResultHolder.pass(player.getItemInHand(hand));
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    /** Rounds / charge changing on every shot must not replay the equip animation. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        float f = type.energy() ? energy(stack) / (float) type.capacity : ammo(stack) / (float) type.capacity;
        return Math.round(13 * Mth.clamp(f, 0f, 1f));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return type.energy() ? 0x4FC3F7 : 0xE0C050;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        if (type.energy()) {
            lines.add(Component.translatable("gun.academycraft.tooltip.energy", energy(stack), type.capacity, ammo(stack))
                    .withStyle(ChatFormatting.AQUA));
            lines.add(Component.translatable("gun.academycraft.tooltip.stun").withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(Component.translatable("gun.academycraft.tooltip.rounds", ammo(stack), type.capacity).withStyle(ChatFormatting.GOLD));
            lines.add(Component.translatable("gun.academycraft.tooltip.reload", Component.translatable(type.magazine().get().getDescriptionId()))
                    .withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("gun.academycraft.tooltip.controls").withStyle(ChatFormatting.DARK_GRAY));
        lines.add(Component.translatable("gun.academycraft.tooltip.damage",
                type.pellets > 1 ? type.pellets + " x " + type.damage : String.valueOf(type.damage)).withStyle(ChatFormatting.DARK_GRAY));
    }

    /** NPC / clone shot at {@code target}'s centre (unlimited ammo). */
    public static boolean fireAt(LivingEntity shooter, LivingEntity target) {
        ItemStack stack = shooter.getMainHandItem();
        if (!(stack.getItem() instanceof GunItem g)) {
            return false;
        }
        Vec3 centre = target.position().add(0, target.getBbHeight() * 0.55, 0);
        double dist = centre.distanceTo(shooter.getEyePosition());
        // Lead a little: aim where the target will be when the round arrives.
        Vec3 aim = centre.add(target.getDeltaMovement().scale(dist / g.type.velocity));
        return g.fire(shooter, stack, aim, true, true);
    }

    // ---- GeckoLib (3D model: client.GunRenderers) ----

    @Override
    public void registerControllers(software.bernie.geckolib.animation.AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public software.bernie.geckolib.animatable.instance.AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    // ---- reload (server, from the Reload key) ----

    /** Loads a magazine from the inventory into the gun in {@code player}'s main hand. */
    public static void reload(ServerPlayer player) {
        ItemStack gun = player.getMainHandItem();
        if (!(gun.getItem() instanceof GunItem g) || g.type.energy() || player.getCooldowns().isOnCooldown(g)) {
            return;
        }
        if (g.ammo(gun) >= g.type.capacity) {
            return;
        }
        Item mag = g.type.magazine().get();
        var inv = player.getInventory();
        for (int k = 0; k < inv.getContainerSize(); k++) {
            ItemStack s = inv.getItem(k);
            if (s.is(mag)) {
                if (!player.getAbilities().instabuild) {
                    s.shrink(1);
                }
                gun.set(WeaponItems.ROUNDS.get(), g.type.capacity);
                player.getCooldowns().addCooldown(g, g.type.reloadTicks);
                player.level().playSound(null, player.blockPosition(), SoundEvents.CROSSBOW_LOADING_END.value(), SoundSource.PLAYERS, 0.8f, 1.2f);
                return;
            }
        }
        player.displayClientMessage(Component.translatable("gun.academycraft.no_magazine", Component.translatable(mag.getDescriptionId()))
                .withStyle(ChatFormatting.RED), true);
    }
}
