package org.academycraft.academycraft.ability.vanilla.vecmanip;

import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.block.state.BlockState;
import org.academycraft.academycraft.ability.ModDamageTypes;

/**
 * Vector Manipulation's analysable "vectors" (user design 2026-11-15). Physical damage is split into BLUNT (unarmed /
 * hammer), PIERCE (trident / arrow), SLASH (sword / axe) and PROJECTILE (arrow / egg / snowball / bullet); FIRE (fire
 * things: burning, blaze attacks) is separate from HEAT (lava, hot floors) -- mastering both = heat mastery (frost
 * protection). LIGHT and SOUND aren't damage: analysed by scanning and exposure (VecManipEvents).
 * <p>
 * Each hit has ONE MAIN kind (what Deviation checks) and maybe a SECONDARY kind that is only analysed (user: an arrow
 * = PROJECTILE, also teaches PIERCE).
 */
public enum VectorKind {
    BLUNT, PIERCE, SLASH, PROJECTILE, EXPLOSION, FIRE, HEAT, FALL, ELECTRIC, MAGIC, LIGHT, SOUND,
    /**
     * Folded space (user 2026-12-01): the UNBLOCKABLE part of Teleporter damage (Dimension Folding,
     * {@code academycraft:space_fold}). Analysable only from Vector Manipulation level 5, by taking it; it never
     * deviates or redirects -- instead it cuts that damage by up to 75% (VecManipEvents#SPACE_MAX_CUT).
     */
    SPACE;

    public String langKey() {
        return "vecmanip.academycraft.kind." + name().toLowerCase(Locale.ROOT);
    }

    /** Old save names -> current kinds (MELEE was split; BULLET is a projectile now). */
    @Nullable
    public static VectorKind byName(String name) {
        return switch (name) {
            case "MELEE" -> BLUNT;
            case "BULLET" -> PROJECTILE;
            default -> {
                try {
                    yield valueOf(name);
                } catch (IllegalArgumentException e) {
                    yield null;
                }
            }
        };
    }

    /** A classified hit: the main kind (Deviation) and an optional secondary one (only analysed). */
    public record Hit(VectorKind main, @Nullable VectorKind secondary) {
        static Hit of(VectorKind main) {
            return new Hit(main, null);
        }
    }

    /**
     * ONE precedence for everything: electric (abilities, lightning, stun gun) > sound (sonic boom) > projectiles
     * (bullets, arrows, thrown things, fireballs) > explosion > heat (lava, hot floor) > fire > fall > magic > melee
     * (by the attacker's weapon). Null = not a vector (void, /kill, starving, drowning, suffocation, freezing...).
     */
    @Nullable
    public static Hit classify(DamageSource src) {
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return null;
        }
        if (src.is(ModDamageTypes.SPACE_FOLD)) {
            return Hit.of(SPACE); // folded space: a vector of its own (level-5 analysis)
        }
        if (src.is(ModDamageTypes.TELEPORT)) {
            return null; // matter teleported INTO the body: no motion vector to reflect (Teleporter, 2026-12-01)
        }
        if (src.is(ModDamageTypes.ELECTRON)) {
            return new Hit(ELECTRIC, LIGHT); // a meltdowner's electron beam: charged particles that glow
        }
        if (src.is(ModDamageTypes.ELECTRIC) || src.is(DamageTypes.LIGHTNING_BOLT)) {
            return Hit.of(ELECTRIC);
        }
        if (src.is(DamageTypes.SONIC_BOOM)) {
            return Hit.of(SOUND);
        }
        if (src.is(ModDamageTypes.BULLET)) {
            return new Hit(PROJECTILE, PIERCE);
        }
        if (src.is(DamageTypeTags.IS_PROJECTILE) || src.is(ModDamageTypes.MAGNETIC)) {
            Entity direct = src.getDirectEntity();
            if (direct instanceof AbstractHurtingProjectile && src.is(DamageTypeTags.IS_FIRE)) {
                return new Hit(FIRE, PROJECTILE); // blaze / ghast fireballs: "fire things like blaze attacks"
            }
            if (direct instanceof AbstractArrow || direct instanceof ThrownTrident) {
                return new Hit(PROJECTILE, PIERCE);
            }
            return new Hit(PROJECTILE, BLUNT);
        }
        if (src.is(DamageTypeTags.IS_EXPLOSION)) {
            return Hit.of(EXPLOSION);
        }
        if (src.is(DamageTypes.LAVA) || src.is(DamageTypes.HOT_FLOOR)) {
            return new Hit(HEAT, FIRE);
        }
        if (src.is(DamageTypeTags.IS_FIRE)) {
            return Hit.of(FIRE);
        }
        if (src.is(DamageTypeTags.IS_FALL) || src.is(DamageTypes.FLY_INTO_WALL) || src.is(DamageTypes.FALLING_BLOCK)
                || src.is(DamageTypes.FALLING_ANVIL) || src.is(DamageTypes.FALLING_STALACTITE) || src.is(DamageTypes.STALAGMITE)) {
            return Hit.of(FALL);
        }
        if (src.is(DamageTypes.MAGIC) || src.is(DamageTypes.INDIRECT_MAGIC) || src.is(DamageTypes.WITHER)
                || src.is(DamageTypes.WITHER_SKULL) || src.is(DamageTypes.DRAGON_BREATH) || src.is(DamageTypes.THORNS)) {
            return Hit.of(MAGIC);
        }
        if (src.is(ModDamageTypes.VECTOR_IMPACT) || src.is(ModDamageTypes.BLOOD_FLOW)) {
            return Hit.of(BLUNT); // slammed by / touched by a vector manipulator: a contact force
        }
        if (src.is(DamageTypes.STING)) {
            return Hit.of(PIERCE);
        }
        if (src.is(DamageTypes.MOB_ATTACK) || src.is(DamageTypes.MOB_ATTACK_NO_AGGRO) || src.is(DamageTypes.PLAYER_ATTACK)
                || src.is(DamageTypes.CRAMMING)) {
            return Hit.of(melee(src.getEntity()));
        }
        return null;
    }

    /** Melee by weapon: sword / axe = SLASH, trident = PIERCE, mace / anything else / unarmed = BLUNT. */
    public static VectorKind melee(@Nullable Entity attacker) {
        if (attacker instanceof LivingEntity le) {
            ItemStack w = le.getMainHandItem();
            if (w.getItem() instanceof SwordItem || w.getItem() instanceof AxeItem) {
                return SLASH;
            }
            if (w.getItem() instanceof TridentItem) {
                return PIERCE;
            }
            if (w.getItem() instanceof MaceItem) {
                return BLUNT;
            }
        }
        return BLUNT;
    }

    /** Main kind only (Deviation). */
    @Nullable
    public static VectorKind of(DamageSource src) {
        Hit h = classify(src);
        return h == null ? null : h.main();
    }

    /** What scanning this entity with Vector Analysis teaches (its way of dealing damage), or null. */
    @Nullable
    public static VectorKind ofEntity(Entity e) {
        if (e instanceof org.academycraft.academycraft.weapon.BulletEntity || e instanceof Projectile && !(e instanceof AbstractHurtingProjectile)) {
            return PROJECTILE;
        }
        if (e instanceof PrimedTnt || e instanceof Creeper) {
            return EXPLOSION;
        }
        if (e instanceof Warden) {
            return SOUND;
        }
        if (e instanceof FallingBlockEntity) {
            return FALL;
        }
        if (e instanceof Blaze || e instanceof net.minecraft.world.entity.monster.Ghast || e instanceof AbstractHurtingProjectile) {
            return FIRE;
        }
        if (e instanceof net.minecraft.world.entity.monster.MagmaCube) {
            return HEAT;
        }
        if (e instanceof org.academycraft.academycraft.entity.robot.EnergyBoltEntity
                || e instanceof org.academycraft.academycraft.entity.npc.EsperHunterEntity
                || e instanceof org.academycraft.academycraft.entity.npc.JudgmentEntity
                || e instanceof org.academycraft.academycraft.entity.robot.CitySecurityRobotEntity
                || e instanceof net.minecraft.world.entity.LightningBolt) {
            return ELECTRIC;
        }
        if (e instanceof org.academycraft.academycraft.entity.robot.SecurityGunnerEntity
                || e instanceof LivingEntity le && le.getMainHandItem().getItem() instanceof org.academycraft.academycraft.weapon.GunItem
                || e instanceof RangedAttackMob) {
            return PROJECTILE;
        }
        if (e instanceof net.minecraft.world.entity.monster.Witch || e instanceof net.minecraft.world.entity.monster.Evoker) {
            return MAGIC;
        }
        if (e instanceof LivingEntity) {
            return melee(e);
        }
        return null;
    }

    /**
     * What scanning this block teaches, or null: lava / magma = HEAT, fire / campfire = FIRE, TNT = EXPLOSION, anything
     * giving off light = LIGHT, note blocks / jukeboxes / bells = SOUND.
     */
    @Nullable
    public static VectorKind ofBlock(BlockState st) {
        if (st.is(net.minecraft.world.level.block.Blocks.LAVA) || st.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)) {
            return HEAT;
        }
        if (st.is(net.minecraft.tags.BlockTags.FIRE) || st.is(net.minecraft.tags.BlockTags.CAMPFIRES)) {
            return FIRE;
        }
        if (st.is(net.minecraft.world.level.block.Blocks.TNT)) {
            return EXPLOSION;
        }
        if (st.is(net.minecraft.world.level.block.Blocks.NOTE_BLOCK) || st.is(net.minecraft.world.level.block.Blocks.JUKEBOX)
                || st.is(net.minecraft.world.level.block.Blocks.BELL)) {
            return SOUND;
        }
        if (st.getLightEmission() > 0) {
            return LIGHT;
        }
        return null;
    }
}
