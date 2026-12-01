package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.RaytraceHelper;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.energy.IWirelessReceiver;
import org.academycraft.academycraft.entity.ArcEffectEntity;

/**
 * Electrokinetic path, level 3. Ported from {@code reference/AcademyCraft-original/.../electromaster/
 * skill/CurrentCharging.scala}: hold the bound key to continuously push energy into whatever's in
 * front of you, or into your held item -- no minimum/maximum charge time like {@link ThunderClapSkill},
 * it just runs for as long as the key stays down (this port's 2nd channeled skill, same {@code
 * ChannelTracker} plumbing).
 * <p>
 * The original targets the old mod's FE-adapter layer ({@code EnergyBlockHelper}/{@code
 * EnergyItemHelper}, themselves bridging to IC2/RF -- deliberately out of scope for this port, see
 * the porting plan's own integration notes). This port has no such generic adapter, but it DOES have
 * its own real energy interfaces already: {@link IWirelessReceiver} (implemented by every receiver
 * block this port has -- Ability Developer, Imag Fusor, Metal Former, Node) for the "aim at a block"
 * case, and the standard NeoForge {@code IEnergyStorage} item capability (already implemented by
 * {@code EnergyItemBase}, e.g. {@code EnergyUnitItem}/{@code DeveloperPortableItem}) for the "charge
 * your held item" case -- so this is a faithful adaptation of the same skill concept onto the energy
 * system this port actually has, not an invented replacement.
 * <p>
 * Costs {@code CP lerp(exp, 8, 4)} per tick, no overload -- matches the original's per-tick-upkeep
 * style channels (e.g. {@code LightShield}'s continuous drain) rather than {@link ThunderClapSkill}'s
 * upfront-overload-plus-drain shape, since this skill has no min/max hold to gate against. Running
 * out of CP mid-channel ends it early, same as releasing the key.
 * <p>
 * <b>Scope cuts</b> (documented, not silent):
 * <ul>
 *   <li>Held-item-vs-aimed-block mode is re-checked every tick (whatever's in your main hand THIS
 *   tick), not locked in once at channel start like the original -- simpler and more intuitive
 *   (swap an item in mid-channel and it starts charging immediately) at the cost of an exact
 *   behavioral match.</li>
 *   <li>The original's continuous arc-beam entity is approximated as {@link ArcEffectEntity#spawnSurround}
 *   (short crackling arcs around the caster's body, reusing the same entity/renderer every other
 *   Electrokinetic skill already uses) rather than the original's single sustained beam entity aimed
 *   at the target, which would need a dedicated renderer. The looping {@code em.charge_loop} sound
 *   is real, not approximated -- see {@code client.CurrentChargingSoundInstance}.</li>
 * </ul>
 */
public final class CurrentChargingSkill extends Skill {

    private static final double DISTANCE = 15.0;
    private static final int EFFECT_INTERVAL_TICKS = 4;
    private static final int EFFECT_COUNT = 2;

    public CurrentChargingSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        float exp = data.getSkillExp(getId());
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, 0f, Mth.lerp(exp, 8f, 4f))) {
            return false;
        }

        float chargeAmount = Mth.lerp(exp, 15f, 35f);

        boolean effective = chargeHeldItem(player, chargeAmount);
        if (!effective) {
            effective = chargeAimedBlock(player, chargeAmount);
        }

        data.addSkillExp(this, effective ? 0.0001f : 0.00003f);
        if (elapsedTicks % EFFECT_INTERVAL_TICKS == 0) {
            player.syncData(ModAttachments.ABILITY_DATA);
            ArcEffectEntity.spawnSurround(player.level(), player, EFFECT_COUNT);
        }
        return true;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        player.syncData(ModAttachments.ABILITY_DATA);
    }

    private boolean chargeHeldItem(ServerPlayer player, float chargeAmount) {
        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty()) {
            return false;
        }
        IEnergyStorage storage = stack.getCapability(Capabilities.EnergyStorage.ITEM);
        if (storage == null || !storage.canReceive()) {
            return false;
        }
        return storage.receiveEnergy(Math.round(chargeAmount), false) > 0;
    }

    private boolean chargeAimedBlock(ServerPlayer player, float chargeAmount) {
        HitResult result = RaytraceHelper.trace(player, DISTANCE);
        if (!(result instanceof BlockHitResult blockHit) || blockHit.getType() != HitResult.Type.BLOCK) {
            return false;
        }
        Level level = player.level();
        BlockPos pos = blockHit.getBlockPos();
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof IWirelessReceiver receiver)) {
            return false;
        }
        return receiver.receiveEnergy(chargeAmount) > 0;
    }
}
