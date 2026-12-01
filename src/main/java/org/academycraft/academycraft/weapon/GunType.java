package org.academycraft.academycraft.weapon;

import java.util.function.Supplier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;

/**
 * Phase 6 guns (user 2026-11-15: projectiles + magazines AND energy weapons; pistol, assault rifle, shotgun, stun /
 * riot gun). All tuning lives here. Balance target (user design): stronger than vanilla weapons, weaker than level-5
 * powers. Ballistic guns load a magazine item (Reload key); the stun gun runs on stored energy (charged like the
 * Portable Developer) and fires non-lethal taser bolts (electric damage, never below half a heart).
 */
public enum GunType {
    //          dmg  pellets spread velocity cooldown auto  capacity reload lifetime kind
    PISTOL(6.0f, 1, 1.2f, 4.5f, 6, false, 12, 30, 30, BulletEntity.Kind.BULLET),
    ASSAULT_RIFLE(5.0f, 1, 1.2f, 6.0f, 3, true, 30, 45, 35, BulletEntity.Kind.BULLET),
    SHOTGUN(2.5f, 8, 9.0f, 3.5f, 18, false, 6, 50, 9, BulletEntity.Kind.PELLET),
    /** Energy: capacity / per-shot are IF; fires taser bolts. */
    STUN_GUN(2.0f, 1, 0.8f, 3.0f, 16, false, 4000, 0, 12, BulletEntity.Kind.TASER);

    /** Stun gun energy per shot (IF). */
    public static final int STUN_SHOT_ENERGY = 400;
    public static final int STUN_TICKS = 60;

    public final float damage;
    public final int pellets;
    public final float spread;
    public final float velocity;
    public final int cooldown;
    public final boolean auto;
    public final int capacity;
    public final int reloadTicks;
    public final int lifetime;
    public final BulletEntity.Kind kind;

    GunType(float damage, int pellets, float spread, float velocity, int cooldown, boolean auto, int capacity, int reloadTicks,
            int lifetime, BulletEntity.Kind kind) {
        this.damage = damage;
        this.pellets = pellets;
        this.spread = spread;
        this.velocity = velocity;
        this.cooldown = cooldown;
        this.auto = auto;
        this.capacity = capacity;
        this.reloadTicks = reloadTicks;
        this.lifetime = lifetime;
        this.kind = kind;
    }

    public boolean energy() {
        return this == STUN_GUN;
    }

    /** The magazine item a ballistic gun reloads from (null for energy guns). */
    public Supplier<? extends Item> magazine() {
        return switch (this) {
            case PISTOL -> WeaponItems.PISTOL_MAGAZINE;
            case ASSAULT_RIFLE -> WeaponItems.RIFLE_MAGAZINE;
            case SHOTGUN -> WeaponItems.SHOTGUN_SHELLS;
            case STUN_GUN -> null;
        };
    }

    public SoundEvent sound() {
        return switch (this) {
            case PISTOL -> SoundEvents.FIREWORK_ROCKET_LARGE_BLAST;
            case ASSAULT_RIFLE -> org.academycraft.academycraft.sound.ModSounds.GUN_RIFLE_SHOT.get();
            case SHOTGUN -> SoundEvents.GENERIC_EXPLODE.value();
            case STUN_GUN -> SoundEvents.BEE_STING;
        };
    }

    public float pitch() {
        return switch (this) {
            case PISTOL -> 1.6f;
            case ASSAULT_RIFLE -> 1.0f;
            case SHOTGUN -> 1.8f;
            case STUN_GUN -> 1.4f;
        };
    }

    public float volume() {
        return this == SHOTGUN ? 0.5f : this == STUN_GUN ? 0.8f : 0.9f;
    }

    /** Camera kick per shot (degrees, client). */
    public float recoil() {
        return switch (this) {
            case PISTOL -> 2.0f;
            case ASSAULT_RIFLE -> 0.45f;
            case SHOTGUN -> 5.0f;
            case STUN_GUN -> 1.0f;
        };
    }
}
