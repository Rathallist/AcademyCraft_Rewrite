package org.academycraft.academycraft.block.entity;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.academycraft.academycraft.block.GlassDoorBlock;
import org.academycraft.academycraft.block.SlidingGateBlock;

/**
 * Sliding gate panel: client-side open animation progress (0 closed .. 1 open), and for automatic Glass Doors the
 * server-side proximity sensor (run by one "anchor" panel per door -- the lowest position -- so panels don't fight).
 */
public class SlidingGateBlockEntity extends BlockEntity {

    private static final float SPEED = 0.08f;
    private float progress, progressO;
    /** Power Curriculum development-room gate: opens by itself for Program members only (see serverTick). */
    private boolean membersOnly;

    public SlidingGateBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SLIDING_GATE.get(), pos, state);
        progress = progressO = state.getValue(SlidingGateBlock.OPEN) ? 1f : 0f;
    }

    public boolean isMembersOnly() {
        return membersOnly;
    }

    public void setMembersOnly(boolean membersOnly) {
        this.membersOnly = membersOnly;
        setChanged();
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (membersOnly) {
            tag.putBoolean("MembersOnly", true);
        }
    }

    @Override
    protected void loadAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        membersOnly = tag.getBoolean("MembersOnly");
    }

    public float progress(float partial) {
        return progressO + (progress - progressO) * partial;
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, SlidingGateBlockEntity be) {
        be.progressO = be.progress;
        float target = state.getValue(SlidingGateBlock.OPEN) ? 1f : 0f;
        be.progress += Math.signum(target - be.progress) * Math.min(SPEED, Math.abs(target - be.progress));
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, SlidingGateBlockEntity be) {
        boolean glass = state.getBlock() instanceof GlassDoorBlock;
        if (!(glass || be.membersOnly) || level.getGameTime() % 5 != Math.floorMod(pos.hashCode(), 5)) {
            return;
        }
        List<BlockPos> panels = SlidingGateBlock.connected(level, pos);
        BlockPos anchor = panels.stream().min(BlockPos::compareTo).orElse(pos);
        if (!anchor.equals(pos)) {
            return;
        }
        AABB area = new AABB(pos);
        for (BlockPos p : panels) {
            area = area.minmax(new AABB(p));
        }
        if (!glass) {
            // Members-only gate: opens for a Program member walking up (no creative bypass); a non-member gets in only
            // by force (Data Wipe / Magnetic Manipulation = FORCE_GATE crime, or breaking it). It closes again once
            // nobody at all stands near it, so a forced gate isn't slammed shut in the intruder's face.
            AABB near = area.inflate(2.0, 0.5, 2.0);
            boolean member = !level.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class, near, p -> p.isAlive()
                    && !p.isSpectator() && org.academycraft.academycraft.armor.ArmorPerks.gateAccess(p)).isEmpty();
            boolean anyone = !level.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class, near,
                    p -> p.isAlive() && !p.isSpectator()).isEmpty();
            boolean open = state.getValue(SlidingGateBlock.OPEN);
            if (member && !open) {
                SlidingGateBlock.setGate(level, pos, true);
            } else if (!member && !anyone && open) {
                SlidingGateBlock.setGate(level, pos, false);
            }
            return;
        }
        area = area.inflate(1.5, 0.5, 1.5);
        // Fixed fixtures (the cameras mounted beside entrances, turrets) must not hold the door open forever.
        boolean someone = !level.getEntitiesOfClass(LivingEntity.class, area, e -> e.isAlive() && !e.isSpectator()
                && !(e instanceof org.academycraft.academycraft.entity.robot.SecurityCameraEntity)
                && !(e instanceof org.academycraft.academycraft.entity.robot.SentryTurretEntity)).isEmpty();
        if (someone != state.getValue(SlidingGateBlock.OPEN)) {
            SlidingGateBlock.setGate(level, pos, someone);
        }
    }
}
