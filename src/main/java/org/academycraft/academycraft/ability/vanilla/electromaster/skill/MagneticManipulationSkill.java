package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.RaytraceHelper;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.ability.vanilla.electromaster.MagnetismBlocks;
import org.academycraft.academycraft.entity.ArcEffectEntity;
import org.academycraft.academycraft.entity.MagManipEntity;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Magnetism path, level 2. Ported from {@code reference/AcademyCraft-original/.../electromaster/
 * skill/MagManip.java} + its {@code MagManipEntityBlock}/{@code EntityBlock}: hold the bound key to
 * rip a metal block out of your hand (or out of the world, if you're not holding one) and hover it in
 * front of you, following your aim; release to launch it at wherever you're looking, damaging
 * whatever it hits and settling back into the world as a real block (or a dropped item if there's
 * nowhere sane to put it). See {@link MagManipEntity}'s own doc for the entity/rendering/damage side.
 * <p>
 * {@link MagnetismBlocks#METAL_BLOCKS} (shared with {@code MagneticMovementSkill}, which needs the
 * identical whitelist for its own "is this surface metal" check) is a substantially wider whitelist
 * than the original mod's own defaults (which only covered 1.12's metal roster) -- real user feedback
 * that most metal-looking blocks weren't targetable. See that class's own doc for exactly what's
 * covered.
 * <p>
 * A world-sourced {@link DoorBlock} is normalized to its LOWER half's position and state before
 * capture, and BOTH halves are removed together (real bug fix -- grabbing just whichever half the
 * raytrace happened to hit left the other half behind as a broken, orphaned door slice); see
 * {@link MagManipEntity}'s own doc for the matching both-halves-together placement on the way back
 * down. The held-item ammo path needs no such handling -- a fresh {@code DoorItem} in hand was never
 * split across two world positions to begin with.
 * <p>
 * Three new ammo sources beyond a held item or a world block (checked in this priority order in
 * {@link #onChannelStart}, all new mechanics, not from the original mod):
 * <ol>
 *   <li><b>Steal an in-flight/hovering {@link MagManipEntity}</b> -- aim at another magnetic block
 *   (yours or another player's) within {@link #SOURCE_TRACE_RANGE} and it's yanked out of the air
 *   into your own hover, discarding the original. Makes a magnetic duel possible: intercept an
 *   incoming block before it hits you.</li>
 *   <li><b>Possess a metal creature</b> -- aim at an {@link EntityType#IRON_GOLEM} or any minecart
 *   ({@link #METAL_ENTITY_TYPES}) and it hovers (AI disabled via {@link Mob#setNoAi} while a
 *   {@link Mob}) in front of you exactly like a block, tracked in {@link #ACTIVE_CREATURES} instead of
 *   {@link #ACTIVE} -- release to fling it at your aim with the same speed curve as a block. AI is
 *   re-enabled the instant it's launched (or the hold is aborted), so a flung golem behaves normally
 *   again the moment it's out of your hands -- no custom mid-flight hit-detection is added for this
 *   path (scope cut below).</li>
 *   <li>A held metal item, or a metal block raytraced out of the world -- the original two paths,
 *   unchanged.</li>
 * </ol>
 * <p>
 * Damage ({@code lerp(exp, 8, 15)}), launch speed ({@code lerp(exp, 0.5, 1.0)}), and cooldown
 * ({@code lerp(exp, 60, 40)} ticks) are the original's own real numbers, paid/granted only once at
 * launch ({@link #onChannelEnd}), matching the original's own "cost only charged on a real attempt"
 * shape -- holding and then releasing too far from the hovering block/creature, or canceling outright,
 * costs nothing (mirrors the original's {@code distsq < 25} gate). The CP/overload split itself is
 * deliberately NOT the original's own numbers (which were CP-heavy) -- real user direction (see
 * {@code RailgunSkill}'s own doc and {@code CpData}'s derivation comment): every Magnetism-path skill
 * should cost less CP and more overload than a comparable-weight skill from another path, so this
 * port uses {@code overload lerp(exp, 200, 130)} / {@code CP lerp(exp, 120, 60)} instead -- the
 * opposite skew from {@code ThunderBoltSkill}'s comparable level-2 Electrokinetic cost, and the same
 * overload headroom under the shared L2 pool that {@code ThunderBoltSkill}/{@code ElectricSenseSkill}
 * already clear it with.
 * <p>
 * <b>Scope cuts</b> (documented, not silent): no charge-time cap (mirrors {@code CurrentChargingSkill}'s
 * own "hold indefinitely" shape, matching the original's own hold-to-aim-then-release flow); the
 * original's exhaustive 27-cell block-placement fallback search is a 2-step fallback instead (see
 * {@link MagManipEntity}'s own doc); no mid-flight bounce-and-continue after hitting an entity (a
 * single clean hit, block discarded); a flung creature deals no custom impact damage of its own --
 * once launched it's a normal entity again and only hurts anyone the ordinary way (a golem's own AI
 * re-aggroing on landing, vanilla entity-collision push, etc.).
 */
public final class MagneticManipulationSkill extends Skill {

    private static final double HOVER_DISTANCE = 2.0;
    private static final double SOURCE_TRACE_RANGE = 10;
    private static final double LAUNCH_AIM_RANGE = 20;
    private static final double MAX_LAUNCH_DISTANCE_SQ = 25;
    private static final int EFFECT_INTERVAL_TICKS = 4;
    private static final int EFFECT_COUNT = 2;

    /** Living creatures made of metal that can be possessed directly (hovered/flung) instead of
     *  copied into a {@link MagManipEntity} -- new mechanic, not from the original mod. */
    /** Small robots (drones, turrets, city robots, cameras) can be grabbed too (user request). */
    private static final net.minecraft.tags.TagKey<EntityType<?>> MAGNETIC_ENTITIES = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.ENTITY_TYPE,
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(org.academycraft.academycraft.Academycraft.MODID, "magnetic_entities"));

    private static final Set<EntityType<?>> METAL_ENTITY_TYPES = Set.of(
            EntityType.IRON_GOLEM, EntityType.MINECART, EntityType.CHEST_MINECART, EntityType.FURNACE_MINECART,
            EntityType.TNT_MINECART, EntityType.HOPPER_MINECART, EntityType.SPAWNER_MINECART, EntityType.COMMAND_BLOCK_MINECART
    );

    // Per-player active hover target -- exactly one of the two maps holds an entry at a time (a
    // channel session only ever grabs one ammo source), spawned-in-start/repositioned-in-tick/
    // resolved-in-end, same convention as ThunderClapSkill's own ACTIVE_MARKERS.
    private static final Map<UUID, MagManipEntity> ACTIVE = new ConcurrentHashMap<>();
    private static final Map<UUID, LivingEntity> ACTIVE_CREATURES = new ConcurrentHashMap<>();

    public MagneticManipulationSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        if (!CooldownTracker.isReady(player.getUUID(), getId(), player.level().getGameTime())) {
            return false;
        }

        Level level = player.level();
        float exp = data.getSkillExp(getId());
        Vec3 hoverPos = hoverPosition(player);

        MagManipEntity stolen = findClosestAlongSight(player, MagManipEntity.class, e -> true);
        if (stolen != null) {
            BlockState state = stolen.getBlockState();
            stolen.discard();
            spawnHoverBlock(player, level, state, exp, hoverPos);
            return true;
        }

        LivingEntity creature = findClosestAlongSight(player, LivingEntity.class,
                e -> METAL_ENTITY_TYPES.contains(e.getType()) || e.getType().is(MAGNETIC_ENTITIES));
        if (creature != null) {
            if (creature instanceof Mob mob) {
                mob.setNoAi(true);
            }
            creature.setDeltaMovement(Vec3.ZERO);
            ACTIVE_CREATURES.put(player.getUUID(), creature);
            return true;
        }

        BlockState sourceState;
        ItemStack mainHand = player.getMainHandItem();
        Block heldBlock = Block.byItem(mainHand.getItem());
        if (heldBlock != Blocks.AIR && MagnetismBlocks.isMetal(heldBlock)) {
            sourceState = heldBlock.defaultBlockState();
            if (!player.isCreative()) {
                mainHand.shrink(1);
            }
        } else {
            Vec3 eye = player.getEyePosition();
            Vec3 end = eye.add(player.getViewVector(1.0f).scale(SOURCE_TRACE_RANGE));
            BlockHitResult hit = level.clip(new ClipContext(eye, end,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            BlockPos hitPos = hit.getBlockPos();
            BlockState hitState = level.getBlockState(hitPos);
            if (hit.getType() == HitResult.Type.BLOCK && hitState.getBlock() instanceof org.academycraft.academycraft.block.SecurityGateBlock) {
                // A steel Security Gate is pried open (whole gate), not torn out as a block.
                org.academycraft.academycraft.city.Reformatory.forceGate(player, hitPos);
                return false;
            }
            if (hit.getType() != HitResult.Type.BLOCK || !MagnetismBlocks.isMetal(hitState.getBlock())) {
                return false;
            }
            if (isLampPart(hitState)) {
                // A street lamp is one steel pole: grab the WHOLE column (plinth post .. lamp head), not one slice.
                BlockPos bottom = hitPos;
                while (isLampPart(level.getBlockState(bottom.below()))) {
                    bottom = bottom.below();
                }
                java.util.List<BlockPos> cells = new java.util.ArrayList<>();
                for (BlockPos p = bottom; isLampPart(level.getBlockState(p)) && cells.size() < 16; p = p.above()) {
                    cells.add(p.immutable());
                }
                java.util.List<BlockState> above = new java.util.ArrayList<>();
                BlockState base = level.getBlockState(cells.get(0));
                for (int i = 1; i < cells.size(); i++) {
                    above.add(level.getBlockState(cells.get(i)));
                }
                for (int i = cells.size() - 1; i >= 0; i--) {
                    level.removeBlock(cells.get(i), false);
                }
                org.academycraft.academycraft.city.CityCrimes.reportAbilityBlocks(player, cells);
                spawnHoverBlock(player, level, base, exp, hoverPos);
                ACTIVE.get(player.getUUID()).setStack(above);
                return true;
            }
            if (hitState.getBlock() instanceof DoorBlock) {
                // A door is a real 2-tall structure -- normalize to the LOWER half's position/state
                // (MagManipEntity always carries the lower half, see its own doc) and remove BOTH
                // halves together, otherwise the untouched half is left behind as an orphaned,
                // broken door slice (the actual bug being fixed here).
                BlockPos lowerPos = hitState.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? hitPos : hitPos.below();
                sourceState = level.getBlockState(lowerPos);
                level.removeBlock(lowerPos, false);
                level.removeBlock(lowerPos.above(), false);
            } else {
                sourceState = hitState;
                level.removeBlock(hitPos, false);
            }
            org.academycraft.academycraft.city.CityCrimes.reportAbilityBlock(player, hitPos);
        }

        spawnHoverBlock(player, level, sourceState, exp, hoverPos);
        return true;
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        MagManipEntity block = ACTIVE.get(player.getUUID());
        if (block != null) {
            if (!block.isAlive()) {
                return false;
            }
            block.hover(hoverPosition(player));
            if (elapsedTicks % EFFECT_INTERVAL_TICKS == 0) {
                ArcEffectEntity.spawnSurround(player.level(), player, EFFECT_COUNT);
            }
            return true;
        }

        LivingEntity creature = ACTIVE_CREATURES.get(player.getUUID());
        if (creature != null) {
            if (!creature.isAlive()) {
                ACTIVE_CREATURES.remove(player.getUUID());
                return false;
            }
            Vec3 pos = hoverPosition(player);
            creature.moveTo(pos.x, pos.y, pos.z, creature.getYRot(), creature.getXRot());
            creature.setDeltaMovement(Vec3.ZERO);
            if (elapsedTicks % EFFECT_INTERVAL_TICKS == 0) {
                ArcEffectEntity.spawnSurround(player.level(), player, EFFECT_COUNT);
            }
            return true;
        }

        return false;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        MagManipEntity block = ACTIVE.remove(player.getUUID());
        if (block != null) {
            endBlock(player, data, block);
            return;
        }

        LivingEntity creature = ACTIVE_CREATURES.remove(player.getUUID());
        if (creature != null) {
            endCreature(player, data, creature);
        }
    }

    private void endBlock(ServerPlayer player, AbilityData data, MagManipEntity entity) {
        if (!entity.isAlive()) {
            return;
        }
        if (entity.distanceToSqr(player) >= MAX_LAUNCH_DISTANCE_SQ) {
            entity.abort();
            return;
        }
        float exp = data.getSkillExp(getId());
        if (!consumeCost(player, exp)) {
            entity.abort();
            return;
        }
        float speed = Mth.lerp(exp, 0.5f, 1.0f);
        entity.launch(aimDirection(player, entity.position()).scale(speed));
        grantSuccess(player, data, exp);
    }

    private void endCreature(ServerPlayer player, AbilityData data, LivingEntity creature) {
        if (!creature.isAlive()) {
            return;
        }
        if (creature.distanceToSqr(player) >= MAX_LAUNCH_DISTANCE_SQ) {
            releaseCreature(creature);
            return;
        }
        float exp = data.getSkillExp(getId());
        if (!consumeCost(player, exp)) {
            releaseCreature(creature);
            return;
        }
        float speed = Mth.lerp(exp, 0.5f, 1.0f);
        creature.setDeltaMovement(aimDirection(player, creature.position()).scale(speed));
        creature.hasImpulse = true;
        releaseCreature(creature);
        org.academycraft.academycraft.ability.vanilla.electromaster.FlungEntities.track(creature, player, Mth.lerp(exp, 8f, 15f));
        grantSuccess(player, data, exp);
    }

    /**
     * Magnet Cannon combo: launch whatever this player holds at {@code speed} (damage x{@code damageMult} for a
     * block). The cannon pays for it, so no Magnetic Manipulation cost here. @return false if nothing is held.
     */
    public boolean cannonThrow(ServerPlayer player, float speed, float damageMult) {
        MagManipEntity block = ACTIVE.remove(player.getUUID());
        if (block != null && block.isAlive()) {
            block.multiplyDamage(damageMult);
            block.launch(aimDirection(player, block.position()).scale(speed));
            return true;
        }
        LivingEntity creature = ACTIVE_CREATURES.remove(player.getUUID());
        if (creature != null && creature.isAlive()) {
            creature.setDeltaMovement(aimDirection(player, creature.position()).scale(speed * 0.6f));
            creature.hasImpulse = true;
            releaseCreature(creature);
            org.academycraft.academycraft.ability.vanilla.electromaster.FlungEntities.track(creature, player, 12f * damageMult);
            return true;
        }
        return false;
    }

    private static void releaseCreature(LivingEntity creature) {
        if (creature instanceof Mob mob) {
            mob.setNoAi(false);
        }
    }

    private boolean consumeCost(ServerPlayer player, float exp) {
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        return cpData.consumeMagnetism(player, Mth.lerp(exp, 200f, 130f), Mth.lerp(exp, 120f, 60f));
    }

    private static Vec3 aimDirection(ServerPlayer player, Vec3 from) {
        HitResult aim = RaytraceHelper.trace(player, LAUNCH_AIM_RANGE);
        Vec3 delta = aim.getLocation().subtract(from);
        return delta.lengthSqr() > 1.0E-6 ? delta.normalize() : player.getViewVector(1.0f);
    }

    private void grantSuccess(ServerPlayer player, AbilityData data, float exp) {
        ResourceLocation skillId = getId();
        Level level = player.level();
        int cooldownTicks = Math.round(Mth.lerp(exp, 60f, 40f));

        data.addSkillExp(this, 0.005f);
        player.syncData(ModAttachments.ABILITY_DATA);

        CooldownTracker.setCooldown(player.getUUID(), skillId, level.getGameTime(), cooldownTicks);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), skillId, cooldownTicks));
    }

    private static void spawnHoverBlock(ServerPlayer player, Level level, BlockState state, float exp, Vec3 hoverPos) {
        float damage = Mth.lerp(exp, 8f, 15f);
        MagManipEntity entity = MagManipEntity.spawn(level, player, state, damage, hoverPos);
        level.addFreshEntity(entity);
        ACTIVE.put(player.getUUID(), entity);
    }

    private static boolean isLampPart(BlockState state) {
        return state.getBlock() instanceof org.academycraft.academycraft.block.StreetLampPostBlock
                || state.getBlock() instanceof org.academycraft.academycraft.block.StreetLampBlock;
    }

    private static Vec3 hoverPosition(ServerPlayer player) {
        Vec3 origin = player.getEyePosition().subtract(0, 0.1, 0);
        return origin.add(player.getViewVector(1.0f).scale(HOVER_DISTANCE));
    }

    /** Nearest {@code type} entity (matching {@code filter}) whose bounding box the player's sightline
     *  actually crosses within {@link #SOURCE_TRACE_RANGE} -- shared by the block-steal and
     *  creature-possess checks in {@link #onChannelStart}. */
    private static <T extends Entity> T findClosestAlongSight(ServerPlayer player, Class<T> type, Predicate<T> filter) {
        Level level = player.level();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0f);
        Vec3 end = eye.add(look.scale(SOURCE_TRACE_RANGE));
        AABB searchBox = player.getBoundingBox().expandTowards(look.scale(SOURCE_TRACE_RANGE)).inflate(1.0);

        T closest = null;
        double closestDistSq = Double.MAX_VALUE;
        for (T candidate : level.getEntitiesOfClass(type, searchBox, c -> c != player && c.isAlive() && filter.test(c))) {
            Optional<Vec3> clip = candidate.getBoundingBox().inflate(0.3).clip(eye, end);
            if (clip.isPresent()) {
                double distSq = eye.distanceToSqr(clip.get());
                if (distSq < closestDistSq) {
                    closestDistSq = distSq;
                    closest = candidate;
                }
            }
        }
        return closest;
    }
}
