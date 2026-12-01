package org.academycraft.academycraft.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.academycraft.academycraft.ability.CategoryManager;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.develop.DevelopData;
import org.academycraft.academycraft.ability.develop.DeveloperRef;
import org.academycraft.academycraft.ability.develop.IDeveloper;
import org.academycraft.academycraft.ability.develop.action.DevelopActionLevel;
import org.academycraft.academycraft.ability.develop.action.DevelopActionReset;
import org.academycraft.academycraft.ability.develop.action.DevelopActionSkill;
import org.academycraft.academycraft.block.AbilityDeveloperBlock;
import org.academycraft.academycraft.block.DeveloperTier;
import org.academycraft.academycraft.energy.IWirelessReceiver;

/**
 * The master position of the Ability Developer multiblock. Mirrors the original's
 * {@code TileDeveloper} (energy side, {@code cn.academy.block.tileentity.TileReceiverBase}),
 * shared by both {@link DeveloperTier}s (see {@link #tier}, read back off the placed block at
 * construction — same pattern as {@code NodeBlockEntity}). Implements {@link IWirelessReceiver} so
 * a linked {@code NodeBlockEntity} can push real generated power into it; {@link #addEnergy(double)}
 * is also still reachable via {@code /academycraft developer charge} as a testing fallback.
 * <p>
 * Learning/leveling is driven by {@link org.academycraft.academycraft.client.screen.AbilityDeveloperScreen}
 * via {@link #startLevelUp}/{@link #startLearnSkill}/{@link #startReset}, each starting a real
 * timed {@link DevelopData} session against this machine (an {@link IDeveloper}) rather than the
 * old instant lump-sum deduction — matches the original's real-time "developing" minigame.
 */
public class AbilityDeveloperBlockEntity extends BlockEntity implements IWirelessReceiver, IDeveloper {

    public final DeveloperTier tier;

    private double energy;
    /** Power Curriculum lab developer (school/institute buildings): powered by the city, members only. */
    private boolean cityPowered;

    public void setCityPowered() {
        cityPowered = true;
        setChanged();
    }

    public boolean isCityPowered() {
        return cityPowered;
    }

    public AbilityDeveloperBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ABILITY_DEVELOPER.get(), pos, state);
        this.tier = state.getBlock() instanceof AbilityDeveloperBlock block ? block.tier : DeveloperTier.NORMAL;
    }

    public double getEnergy() {
        if (cityPowered) {
            return tier.capacity;
        }
        return energy;
    }

    public double getCapacity() {
        return tier.capacity;
    }

    public void addEnergy(double amount) {
        energy = Math.min(tier.capacity, energy + amount);
        setChanged();
    }

    @Override
    public double receiveEnergy(double maxAmount) {
        double accepted = Math.min(maxAmount, tier.capacity - energy);
        if (accepted > 0) {
            energy += accepted;
            setChanged();
        }
        return accepted;
    }

    @Override
    public DeveloperTier tier() {
        return tier;
    }

    @Override
    public boolean tryPullEnergy(double amount) {
        if (cityPowered) {
            return true;
        }
        if (energy < amount) {
            return false;
        }
        energy -= amount;
        setChanged();
        return true;
    }

    /**
     * Starts (or overrides an in-flight) timed develop session for joining/levelling up, draining
     * this machine's own energy buffer tick by tick via {@link DevelopData#tick} -- replaces the
     * old instant lump-sum {@code tryLevelUp}, which deducted {@link #levelUpCost} up front with no
     * real-time process to reproduce the original's console progress readout.
     */
    public void startLevelUp(ServerPlayer player) {
        DevelopData.get(player.getUUID()).startDeveloping(player, new DeveloperRef.OfBlock(getBlockPos()), new DevelopActionLevel(), tier);
    }

    public void startLearnSkill(ServerPlayer player, ResourceLocation skillId) {
        Skill skill = CategoryManager.INSTANCE.findSkill(skillId);
        if (skill == null) {
            return;
        }
        DevelopData.get(player.getUUID()).startDeveloping(player, new DeveloperRef.OfBlock(getBlockPos()), new DevelopActionSkill(skill), tier);
    }

    /** Only reachable at {@link DeveloperTier#ADVANCED} -- see {@code DevelopActionReset.canReset},
     *  re-validated once the session completes, not gated here (matches the original: starting a
     *  session that turns out invalid just ends in {@code DevState.FAILED}). */
    public void startReset(ServerPlayer player) {
        DevelopData.get(player.getUUID()).startDeveloping(player, new DeveloperRef.OfBlock(getBlockPos()), new DevelopActionReset(), tier);
    }

    /** Public so the GUI can show the same number in its confirm prompt before the player commits
     *  (via the synced {@code tier.cps} in {@code ClientboundDeveloperInfoPayload}, not a live
     *  instance -- the machine panel may be showing a different world position than any locally
     *  loaded block entity). */
    public static double levelUpCost(double cps, int currentLevel) {
        return 5.0 * (currentLevel + 1) * cps;
    }

    public static double learnCost(double cps, int skillLevel) {
        return 5.0 * skillLevel * cps;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("Energy", energy);
        tag.putBoolean("CityPowered", cityPowered);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy = tag.getDouble("Energy");
        cityPowered = tag.getBoolean("CityPowered");
    }
}
