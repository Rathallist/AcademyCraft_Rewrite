package org.academycraft.academycraft.ability.vanilla.vecmanip;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.block.entity.SupercomputerBlockEntity;
import org.academycraft.academycraft.item.ChokerItem;
import org.academycraft.academycraft.item.ModDataComponents;

/**
 * Vector Manipulation L5 link (user design 2026-11-17): a Vector Manipulation user wearing a Vector Choker (helmet
 * slot) bound to an ONLINE supercomputer core in the same dimension within {@link #range} is LINKED:
 * <ul>
 *   <li>L5 skills (plasma_sphere, kinetic_earth) are usable ONLY while linked;</li>
 *   <li>bonus max CP {@link #cpBonusFor} and CP regen {@link #regenMultiplier} grow with the core's working racks
 *   (overload is NOT helped: it still builds up normally, user rule);</li>
 *   <li>losing the link (core destroyed / unpowered / overheated to 0, out of range, choker removed or unbound) =
 *   L5 gone, bonus gone AND a heavy nausea for {@link #NAUSEA_TICKS} -- the computer is the user's weak point.</li>
 * </ul>
 * Checked every {@link #CHECK_INTERVAL} ticks from VecManipEvents. ALL tuning here.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class VecLink {

    public static final int CHECK_INTERVAL = 10;
    public static final int BASE_RANGE = 64, RANGE_PER_RACK = 16;
    public static final float CP_BONUS_PER_RACK = 0.04f, CP_BONUS_MAX = 2.0f, REGEN_PER_RACK = 0.02f;
    public static final int NAUSEA_TICKS = 400, NAUSEA_SLOW_TICKS = 160;

    /** Linked players -> working racks of their core. */
    private static final Map<UUID, Integer> LINKED = new HashMap<>();

    private VecLink() {
    }

    public static int range(int workingRacks) {
        return BASE_RANGE + RANGE_PER_RACK * Math.max(0, workingRacks);
    }

    public static float cpBonusFor(int workingRacks) {
        return Math.min(CP_BONUS_MAX, CP_BONUS_PER_RACK * Math.max(0, workingRacks));
    }

    public static boolean isLinked(Player player) {
        return LINKED.containsKey(player.getUUID());
    }

    /** Extra max-CP fraction for CpData (0 when not linked). */
    public static float cpBonus(ServerPlayer player) {
        Integer n = LINKED.get(player.getUUID());
        return n == null ? 0f : cpBonusFor(n);
    }

    public static float regenMultiplier(ServerPlayer player) {
        Integer n = LINKED.get(player.getUUID());
        return n == null ? 1f : 1f + REGEN_PER_RACK * n;
    }

    /** Why the player is not linked (null = linked). */
    private static String problem(ServerPlayer player, int[] workingOut) {
        if (!VecManip.isVecManip(player)) {
            return "not_esper";
        }
        ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        if (!(head.getItem() instanceof ChokerItem)) {
            return "no_choker";
        }
        GlobalPos core = head.get(ModDataComponents.LINKED_CORE.get());
        if (core == null) {
            return "unbound";
        }
        if (core.dimension() != player.level().dimension()) {
            return "range";
        }
        int working = SupercomputerBlockEntity.workingRacks(core);
        if (working < 0) {
            return "offline";
        }
        if (player.blockPosition().distSqr(core.pos()) > (double) range(working) * range(working)) {
            return "range";
        }
        workingOut[0] = working;
        return null;
    }

    public static void tick(ServerPlayer player) {
        if (player.tickCount % CHECK_INTERVAL != 0) {
            return;
        }
        int[] working = {0};
        String why = problem(player, working);
        Integer before = LINKED.get(player.getUUID());
        if (why == null) {
            LINKED.put(player.getUUID(), working[0]);
            if (before == null) {
                player.displayClientMessage(Component.translatable("vecmanip.academycraft.link_on", working[0])
                        .withStyle(ChatFormatting.AQUA), true);
                player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.6f, 1.6f);
            }
            if (before == null || before != working[0]) {
                player.getData(ModAttachments.CP_DATA).requestBonusRefresh();
            }
            return;
        }
        if (before != null) {
            LINKED.remove(player.getUUID());
            player.getData(ModAttachments.CP_DATA).requestBonusRefresh();
            if (!"not_esper".equals(why)) {
                // The calculation support vanishes mid-thought: a violent nausea (user design).
                player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, NAUSEA_TICKS, 1));
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, NAUSEA_SLOW_TICKS, 1));
                player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, NAUSEA_SLOW_TICKS, 0));
                player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
                player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.8f, 0.7f);
                player.displayClientMessage(Component.translatable("vecmanip.academycraft.link_lost",
                        Component.translatable("vecmanip.academycraft.link_reason." + why)).withStyle(ChatFormatting.RED), true);
            }
        }
    }

    /** Shown when an L5 skill is used without the link. */
    public static Component notLinkedMessage() {
        return Component.translatable("vecmanip.academycraft.needs_link").withStyle(ChatFormatting.RED);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LINKED.remove(event.getEntity().getUUID()); // quietly: logging out isn't losing the link
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        LINKED.remove(event.getEntity().getUUID()); // dying already cost enough; no nausea on top
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        LINKED.clear();
        SupercomputerBlockEntity.clearAll();
    }
}
