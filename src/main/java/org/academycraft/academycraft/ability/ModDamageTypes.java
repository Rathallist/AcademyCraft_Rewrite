package org.academycraft.academycraft.ability;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.clone.PossessionManager;
import org.academycraft.academycraft.entity.CloneEntity;

import javax.annotation.Nullable;

/**
 * Ability damage categories (user request 2026-11-11, so AIM Electric Field blocks exactly what it
 * should). Defined as data ({@code data/academycraft/damage_type/*.json}):
 * <ul>
 *   <li>{@link #ELECTRIC} -- arcs, thunder, Tempest, Railgun, clone zaps. Blockable by AIM.</li>
 *   <li>{@link #MAGNETIC} -- physical stuff moved by magnetism (iron sand, thrown blocks). Not blockable.</li>
 *   <li>{@link #MENTAL} -- reserved for future mental abilities. Blockable by AIM.</li>
 * </ul>
 * {@link #AIM_BLOCKABLE} is the tag AIM checks. {@link #abilityLevel} gives the level an attacker
 * casts at -- a player's ability level (their clone's while controlling one), a clone's own level.
 */
public final class ModDamageTypes {

    public static final ResourceKey<DamageType> ELECTRIC = key("electric");
    public static final ResourceKey<DamageType> MAGNETIC = key("magnetic");
    public static final ResourceKey<DamageType> MENTAL = key("mental");
    /** Self-inflicted strain from body-overdrive techniques (Rampage Dress / Heavenly Garment). Bypasses armor. */
    public static final ResourceKey<DamageType> OVEREXERTION = key("overexertion");
    /** Phase 6 gun rounds / pellets (a projectile type: armour applies). */
    public static final ResourceKey<DamageType> BULLET = key("bullet");
    /** Vector Manipulation Blood Flow Control: bypasses armour AND protection enchantments. */
    public static final ResourceKey<DamageType> BLOOD_FLOW = key("blood_flow");
    /** Vector Manipulation Tactile Shoot: a launched thing slammed into a wall / the ground / someone else. */
    public static final ResourceKey<DamageType> VECTOR_IMPACT = key("vector_impact");
    /** Meltdowner electron beams / bombs / shield contact. NOT AIM-blockable (Electron Body Constitution covers it). */
    public static final ResourceKey<DamageType> ELECTRON = key("electron");
    /** Teleporter attacks (things teleported into a body): bypasses armour, like the original's attackIgnoreArmor. */
    public static final ResourceKey<DamageType> TELEPORT = key("teleport");
    /** The part of Teleporter damage that Dimension Folding Theorem makes UNBLOCKABLE: armour, shields, enchantments,
     *  resistance -- nothing stops it. */
    public static final ResourceKey<DamageType> SPACE_FOLD = key("space_fold");

    public static final TagKey<DamageType> AIM_BLOCKABLE =
            TagKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "aim_field_blockable"));

    /** What Meltdowner's Electron Body Constitution dulls: electric + electron (+ vanilla lightning). */
    public static final TagKey<DamageType> ELECTRON_BODY_BLOCKABLE =
            TagKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "electron_body_blockable"));

    private ModDamageTypes() {
    }

    private static ResourceKey<DamageType> key(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, name));
    }

    /** A damage source of {@code type}, dealt by {@code direct} (the arc/projectile/entity) on behalf of {@code attacker}. */
    public static DamageSource source(ResourceKey<DamageType> type, Entity direct, @Nullable Entity attacker) {
        return new DamageSource(direct.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type),
                direct, attacker);
    }

    public static DamageSource electric(Entity caster) {
        return source(ELECTRIC, caster, caster);
    }

    public static DamageSource electron(Entity direct, Entity caster) {
        return source(ELECTRON, direct, caster);
    }

    public static DamageSource overexertion(Entity self) {
        return new DamageSource(self.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(OVEREXERTION));
    }

    public static DamageSource magnetic(Entity direct, Entity caster) {
        return source(MAGNETIC, direct, caster);
    }

    /** The ability level an entity attacks/defends at; 0 for anything without one. */
    public static int abilityLevel(@Nullable Entity entity) {
        if (entity instanceof ServerPlayer player) {
            var data = player.getData(ModAttachments.ABILITY_DATA);
            return data.hasCategory() ? PossessionManager.effectiveLevel(player, data.getLevel()) : 0;
        }
        if (entity instanceof CloneEntity clone) {
            return clone.getCloneLevel();
        }
        return 0;
    }
}
