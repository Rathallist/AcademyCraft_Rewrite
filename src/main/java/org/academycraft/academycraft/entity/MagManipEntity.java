package org.academycraft.academycraft.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The real levitating/thrown block from {@code MagneticManipulationSkill} -- mirrors {@code
 * reference/AcademyCraft-original/.../entity/MagManipEntityBlock.java} (and its {@code EntityBlock}
 * base): a real block hovers in front of the caster while the ability key is held, then flies toward
 * wherever they're looking on release, damaging whatever it hits and settling back into the world as
 * a real block (or a dropped item, if there's nowhere sane to put it).
 * <p>
 * Extends vanilla {@link ThrowableProjectile} rather than {@link net.minecraft.world.entity.item.FallingBlockEntity}
 * -- the latter looks like the obvious reuse (it already renders an arbitrary {@link BlockState} and
 * places itself on landing) but its {@code blockState} field is private with no subclass-visible
 * setter, and it only ever deals "crush" damage to whatever's still under it the tick it lands, not
 * to anything it flies through -- the original's whole point (hurl a block AT an enemy) needs real
 * continuous hit-detection during flight, which is exactly what {@code ThrowableProjectile}'s
 * inherited {@code tick()} already does (raycasts along the movement vector every tick and calls
 * {@link #onHitEntity}/{@link #onHitBlock}). {@link #getDefaultGravity} is zero while hovering (a
 * held-in-place levitation) but a real {@link #LAUNCHED_GRAVITY} once launched, so a shot that misses
 * everything arcs down and lands instead of flying dead straight forever (a real bug in an earlier
 * version, which zeroed gravity unconditionally).
 * <p>
 * A hit on a {@link LivingEntity} also applies {@link #applyMetalArmorSlow} -- a new mechanic (not
 * from the original mod): Slowness scaled by how many of the victim's 4 armor pieces are iron, gold,
 * chainmail, or netherite (0 pieces: no effect; 4: Slowness IV for 2 minutes) -- the more metal
 * they're wearing, the more the caster's own field can drag on them.
 * <p>
 * {@link #hover} is called every {@code onChannelTick} while the key is held (same "reposition an
 * already-spawned entity every tick" convention as {@link RippleMarkEntity#refresh}), each call also
 * resetting a short self-cleanup countdown ({@link #HOVER_TTL_TICKS}, same belt-and-suspenders
 * purpose as {@code RippleMarkEntity.TTL_TICKS}) so an orphaned hover session (e.g. the player logs
 * out mid-channel) resolves itself back into the world instead of hanging in the air forever.
 * <p>
 * The block's own {@code BlockState} rides the entity's spawn packet exactly like
 * {@code FallingBlockEntity} does ({@link #getAddEntityPacket}/{@link #recreateFromPacket} pack/unpack
 * its numeric block-state id via the packet's generic "data" field) rather than a
 * {@link net.minecraft.network.syncher.SynchedEntityData} field -- it never changes after spawn, so
 * one-shot delivery is all that's needed, same reasoning {@code FallingBlockEntity} itself uses.
 * <p>
 * <b>Scope cuts</b> (documented, not silent): hitting an entity mid-flight damages it once and
 * discards the block (a clean single-target hit) rather than the original's Rigidbody physics
 * continuing the flight afterward; landing-on-a-solid-block placement is a 2-step fallback (hit cell,
 * then the face's adjacent cell) instead of the original's exhaustive 27-cell search; no decorative
 * yaw/pitch tumble while flying (cosmetic only). A captured {@link DoorBlock} still renders as a
 * single flying door-half (this entity only ever draws one {@code BlockState} at one point -- a real
 * 2-tall door's model is inherently split across both halves, there's no single state that renders as
 * a whole door) -- but the WORLD STATE is handled correctly on both ends: both halves are removed
 * together on capture ({@code MagneticManipulationSkill}'s own doc) and {@link #placeDoorAt} always
 * places both back together, so a captured door never leaves a broken orphaned half behind either way.
 */
public final class MagManipEntity extends ThrowableProjectile {

    private static final int HOVER_TTL_TICKS = 5;
    private static final double LAUNCHED_GRAVITY = 0.04;
    private static final EquipmentSlot[] ARMOR_SLOTS =
            {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};

    private BlockState blockState = Blocks.IRON_BLOCK.defaultBlockState();
    /**
     * Blocks carried ABOVE {@link #blockState}, bottom to top (empty for a single block) -- e.g. a whole street
     * lamp (posts + head) grabbed as one pole. Synced (the spawn packet only carries the base state).
     */
    private static final net.minecraft.network.syncher.EntityDataAccessor<CompoundTag> STACK =
            net.minecraft.network.syncher.SynchedEntityData.defineId(MagManipEntity.class,
                    net.minecraft.network.syncher.EntityDataSerializers.COMPOUND_TAG);
    private java.util.List<BlockState> stack = java.util.List.of();
    private float damage;
    private boolean launched;
    private int hoverTtl = HOVER_TTL_TICKS;

    public MagManipEntity(EntityType<? extends MagManipEntity> type, Level level) {
        super(type, level);
    }

    public static MagManipEntity spawn(Level level, ServerPlayer owner, BlockState blockState, float damage, Vec3 hoverPos) {
        MagManipEntity entity = new MagManipEntity(ModEntityTypes.MAG_MANIP.get(), level);
        entity.setOwner(owner);
        entity.blockState = blockState;
        entity.damage = damage;
        entity.setPos(hoverPos.x, hoverPos.y, hoverPos.z);
        return entity;
    }

    public BlockState getBlockState() {
        return blockState;
    }

    /** Base block + everything stacked above it, bottom to top. */
    public java.util.List<BlockState> getColumn() {
        java.util.List<BlockState> all = new java.util.ArrayList<>(stack.size() + 1);
        all.add(blockState);
        all.addAll(stack);
        return all;
    }

    /** Server: carry {@code above} on top of the base block (a whole pole). Heavier = harder hit. */
    public void setStack(java.util.List<BlockState> above) {
        int[] ids = above.stream().mapToInt(Block::getId).toArray();
        CompoundTag tag = new CompoundTag();
        tag.putIntArray("S", ids);
        entityData.set(STACK, tag);
        damage *= 1f + 0.3f * above.size();
    }

    @Override
    public void onSyncedDataUpdated(net.minecraft.network.syncher.EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STACK.equals(key)) {
            java.util.List<BlockState> s = new java.util.ArrayList<>();
            for (int id : entityData.get(STACK).getIntArray("S")) {
                s.add(Block.stateById(id));
            }
            stack = java.util.List.copyOf(s);
            refreshDimensions();
        }
    }

    /** A carried pole is as tall as its column, so it hits things along its whole length. */
    @Override
    public net.minecraft.world.entity.EntityDimensions getDimensions(net.minecraft.world.entity.Pose pose) {
        return net.minecraft.world.entity.EntityDimensions.fixed(0.98f, 0.98f + (stack == null ? 0 : stack.size())); // may run before field init
    }

    private void dropAll(BlockPos pos) {
        for (BlockState s : getColumn()) {
            Block.popResource(level(), pos, new ItemStack(s.getBlock()));
        }
    }

    /** Magnet Cannon combo: a cannon-fired block hits harder. */
    public void multiplyDamage(float mult) {
        damage *= mult;
    }

    /** Moves the hovering block to follow the caster's aim -- called every channel tick, resets the
     *  self-cleanup countdown same as {@link RippleMarkEntity#refresh}. */
    public void hover(Vec3 pos) {
        setPos(pos.x, pos.y, pos.z);
        setDeltaMovement(Vec3.ZERO);
        hoverTtl = HOVER_TTL_TICKS;
    }

    /** Launches the block as a real damaging projectile toward {@code velocity}. */
    public void launch(Vec3 velocity) {
        launched = true;
        setDeltaMovement(velocity);
    }

    /** Ends the hover without ever launching -- places the block back into the world if there's
     *  anywhere sane to put it, otherwise drops it as a real item; either way the player doesn't
     *  just lose it (matches {@code MagneticManipulationSkill}'s "aborted, no cost paid" path and
     *  this entity's own {@link #HOVER_TTL_TICKS} self-cleanup). */
    public void abort() {
        if (level().isClientSide) {
            return;
        }
        if (!placeAt(blockPosition(), null)) {
            dropAll(blockPosition());
        }
        discard();
    }

    @Override
    public void tick() {
        super.tick();
        if (!launched && !level().isClientSide && --hoverTtl <= 0) {
            abort();
        }
    }

    // Zero while hovering (a held-in-place levitation, not a fall) but real once launched -- a
    // previous version of this entity always returned 0 here, which was a real bug: a launched
    // block that missed everything just flew in a perfectly straight line forever instead of
    // eventually arcing down and landing.
    @Override
    protected double getDefaultGravity() {
        return launched ? LAUNCHED_GRAVITY : 0;
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (level().isClientSide || !launched || isRemoved()) {
            return;
        }
        Entity target = result.getEntity();
        if (target instanceof LivingEntity victim && getOwner() instanceof ServerPlayer owner) {
            victim.hurt(org.academycraft.academycraft.ability.ModDamageTypes.magnetic(this, owner), damage);
            applyMetalArmorSlow(victim);
        }
        discard();
    }

    /** A magnetic hit drags on whatever metal armor the victim is wearing -- Slowness scales with how
     *  many of their 4 armor pieces are iron/gold/chainmail/netherite (0 pieces: no effect at all;
     *  4 pieces: Slowness IV for 2 minutes). New mechanic, not from the original mod. */
    private static void applyMetalArmorSlow(LivingEntity victim) {
        int metalPieces = 0;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack piece = victim.getItemBySlot(slot);
            if (piece.getItem() instanceof ArmorItem armor && isMetalArmor(armor)) {
                metalPieces++;
            }
        }
        if (metalPieces > 0) {
            int amplifier = metalPieces - 1;
            int durationTicks = 40 + metalPieces * 20;
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, durationTicks, amplifier));
        }
    }

    private static boolean isMetalArmor(ArmorItem armor) {
        Holder<ArmorMaterial> material = armor.getMaterial();
        return material.is(ArmorMaterials.IRON) || material.is(ArmorMaterials.GOLD)
                || material.is(ArmorMaterials.CHAIN) || material.is(ArmorMaterials.NETHERITE);
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (level().isClientSide || !launched || isRemoved()) {
            return;
        }
        if (!placeAt(result.getBlockPos(), result.getDirection())) {
            dropAll(result.getBlockPos());
        }
        discard();
    }

    /** Places {@link #blockState} at {@code pos} if it's replaceable, else the adjacent cell in
     *  {@code fallbackDirection} (when given) -- a 2-step fallback, deliberately simpler than the
     *  original's exhaustive 27-cell search. Returns whether placement succeeded.
     *  <p>
     *  A {@link DoorBlock} is a real 2-tall structure (a separate {@code BlockState} for each half,
     *  {@link #blockState} always carrying the LOWER one -- see {@code MagneticManipulationSkill}'s
     *  own doc for why it's normalized to that on capture), so this places BOTH halves together
     *  ({@link #placeDoorAt}) rather than a single block -- placing only one half would leave a
     *  broken, orphaned door slice behind, exactly the bug this replaces. */
    private boolean placeAt(BlockPos pos, Direction fallbackDirection) {
        if (!stack.isEmpty()) {
            return placeColumnAt(pos) || (fallbackDirection != null && placeColumnAt(pos.relative(fallbackDirection)));
        }
        if (blockState.getBlock() instanceof DoorBlock) {
            return placeDoorAt(pos) || (fallbackDirection != null && placeDoorAt(pos.relative(fallbackDirection)));
        }
        Level level = level();
        if (level.getBlockState(pos).canBeReplaced()) {
            return level.setBlockAndUpdate(pos, blockState);
        }
        if (fallbackDirection != null) {
            BlockPos adjacent = pos.relative(fallbackDirection);
            if (level.getBlockState(adjacent).canBeReplaced()) {
                return level.setBlockAndUpdate(adjacent, blockState);
            }
        }
        return false;
    }

    /** Plants the whole carried column upright at {@code base} if every cell is free (else nothing). */
    private boolean placeColumnAt(BlockPos base) {
        java.util.List<BlockState> column = getColumn();
        for (int i = 0; i < column.size(); i++) {
            if (!level().getBlockState(base.above(i)).canBeReplaced()) {
                return false;
            }
        }
        for (int i = 0; i < column.size(); i++) {
            level().setBlockAndUpdate(base.above(i), column.get(i));
        }
        return true;
    }

    /** Places both halves of a captured door at once -- {@code lowerPos}/{@code lowerPos.above()} --
     *  only if both cells are free; a door half-hanging in solid rock is worse than just dropping the
     *  item, so this doesn't fall back to a single-half placement. */
    private boolean placeDoorAt(BlockPos lowerPos) {
        Level level = level();
        BlockPos upperPos = lowerPos.above();
        if (!level.getBlockState(lowerPos).canBeReplaced() || !level.getBlockState(upperPos).canBeReplaced()) {
            return false;
        }
        level.setBlockAndUpdate(lowerPos, blockState.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        level.setBlockAndUpdate(upperPos, blockState.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        return true;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket(ServerEntity entityTrackingEntry) {
        return new ClientboundAddEntityPacket(this, entityTrackingEntry, Block.getId(blockState));
    }

    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        this.blockState = Block.stateById(packet.getData());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STACK, new CompoundTag());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
