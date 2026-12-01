package org.academycraft.academycraft.city;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.contract.CityDirectory;
import org.academycraft.academycraft.contract.ContractData;

/**
 * Academy City's Reformatory (user design 2026-11-14): one per working city, on its western edge lot.
 * <ul>
 *   <li><b>Arrest</b> -- being subdued at Code Orange+, or surrendering (sneak + use a Judgment / Anti-Skill / city
 *   Security Robot; sentence halved unless a MAJOR crime is on record). Sent to a cell of the nearest Reformatory.</li>
 *   <li><b>Sentence</b> -- {@link #TICKS_PER_REP} ticks per bad-rep point (clamped), served only while online. The whole
 *   inventory is confiscated; items are seized most valuable first to pay the fine ({@link #FINE_PER_REP}/rep), any
 *   shortfall is charged to credits -- which can go negative (DEBT: always at least Code Yellow, and enforcement turns
 *   lethal at Orange+ while in debt). On release the rest is returned and bad reputation + major record are cleared.</li>
 *   <li><b>Sealed</b> -- prisoners can't use abilities, break/place blocks, throw ender pearls or eat chorus fruit,
 *   so they can't get out alone (single player: no escape at all; leaving the compound just puts you back).</li>
 *   <li><b>Escape</b> (multiplayer) -- another player breaks into the compound; a prisoner who then gets out escapes,
 *   and BOTH take {@link #ESCAPE_PENALTY} bad reputation. The confiscated items are forfeited.</li>
 * </ul>
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class Reformatory {

    public static final int TICKS_PER_REP = 120;              // 10 bad rep = 1 min
    public static final int MIN_TICKS = 1200, MAX_TICKS = 24000;
    public static final int FINE_PER_REP = 10, MIN_FINE = 50;
    public static final int ESCAPE_PENALTY = 150;
    private static final int HELP_WINDOW = 2400;              // a break-in counts as help for 2 min

    // ---- geometry (lot-local; shared with CityLotPiece) ----
    public static final int WALL_MIN = 8, WALL_MAX = 28, GATE_X0 = 17, GATE_X1 = 19;
    public static final int BLOCK_X0 = 10, BLOCK_X1 = 26, BLOCK_Z0 = 16, BLOCK_Z1 = 25, CELL_FRONT_Z = 21;
    public static final int[] CELL_X = {12, 16, 20, 24};
    public static final int CELL_Z = 23;

    /** reformatory origin -> (helper player, game time of their last break-in). */
    private static final Map<Long, Map<UUID, Long>> BREAK_INS = new HashMap<>();

    private Reformatory() {
    }

    public static PrisonData data(Player p) {
        return p.getData(ModAttachments.PRISON_DATA);
    }

    public static boolean isImprisoned(Player p) {
        return data(p).imprisoned();
    }

    private static boolean insideCompound(BlockPos origin, BlockPos pos) {
        int lx = pos.getX() - origin.getX(), lz = pos.getZ() - origin.getZ();
        return lx >= WALL_MIN && lx <= WALL_MAX && lz >= WALL_MIN && lz <= WALL_MAX
                && pos.getY() >= origin.getY() - 6 && pos.getY() <= origin.getY() + 12;
    }

    private static BlockPos gate(BlockPos origin) {
        return origin.offset((GATE_X0 + GATE_X1) / 2, 0, WALL_MIN - 2);
    }

    // =====================================================================================================
    // Arrest / release
    // =====================================================================================================

    /** @return false if no Reformatory is known (old world) or already imprisoned -- caller falls back to a stun. */
    public static boolean arrest(ServerPlayer player, boolean surrendered) {
        if (isImprisoned(player)) {
            return false;
        }
        ServerLevel overworld = player.server.overworld();
        BlockPos origin = CityDirectory.nearestReformatory(overworld, player.blockPosition());
        if (origin == null) {
            return false;
        }
        CityReputation rep = player.getData(ModAttachments.CITY_REPUTATION);
        int bad = Math.max(rep.bad(), 1);
        boolean major = rep.majorCrime();
        int ticks = Math.max(MIN_TICKS, Math.min(MAX_TICKS, bad * TICKS_PER_REP));
        boolean halved = surrendered && !major;
        if (halved) {
            ticks /= 2;
        }
        int fine = Math.max(MIN_FINE, bad * FINE_PER_REP);

        // Confiscate everything; seize the most valuable items until the fine is covered, keep the rest.
        List<ItemStack> all = new ArrayList<>();
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty()) {
                all.add(s.copy());
                inv.setItem(i, ItemStack.EMPTY);
            }
        }
        all.sort(Comparator.comparingInt(ItemValues::unitValue).reversed());
        int seized = 0;
        List<ItemStack> keep = new ArrayList<>();
        for (ItemStack s : all) {
            if (seized >= fine) {
                keep.add(s);
                continue;
            }
            int unit = Math.max(1, ItemValues.unitValue(s));
            int need = (int) Math.ceil((fine - seized) / (double) unit);
            int take = Math.min(need, s.getCount());
            seized += take * unit;
            if (take < s.getCount()) {
                ItemStack rest = s.copy();
                rest.setCount(s.getCount() - take);
                keep.add(rest);
            }
        }
        long now = overworld.getGameTime();
        ContractData contract = player.getData(ModAttachments.CONTRACT_DATA);
        int shortfall = Math.max(0, fine - seized);
        if (shortfall > 0) {
            contract.addCredits(-shortfall, "bank.academycraft.tx.fine", "", now);
        }
        int cellIndex = Math.floorMod(player.getUUID().hashCode(), CELL_X.length);
        BlockPos cell = origin.offset(CELL_X[cellIndex], 0, CELL_Z);
        data(player).imprison(ticks, cell, origin, keep);

        player.removeAllEffects();
        player.setHealth(Math.max(player.getHealth(), 10f));
        player.teleportTo(overworld, cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5, 0f, 0f);
        sync(player);
        player.sendSystemMessage(Component.translatable(surrendered ? "prison.academycraft.surrendered" : "prison.academycraft.arrested")
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        player.sendSystemMessage(Component.translatable("prison.academycraft.sentence", ticks / 1200, (ticks / 20) % 60,
                fine, Math.min(seized, fine), shortfall).withStyle(ChatFormatting.GRAY));
        if (surrendered && major) {
            player.sendSystemMessage(Component.translatable("prison.academycraft.no_halving").withStyle(ChatFormatting.GRAY));
        }
        if (contract.credits() < 0) {
            player.sendSystemMessage(Component.translatable("prison.academycraft.debt", -contract.credits()).withStyle(ChatFormatting.GOLD));
        }
        return true;
    }

    private static void release(ServerPlayer player) {
        PrisonData d = data(player);
        BlockPos origin = d.origin();
        for (ItemStack s : d.held()) {
            if (!player.getInventory().add(s.copy())) {
                player.drop(s.copy(), false);
            }
        }
        d.release();
        CityReputation rep = player.getData(ModAttachments.CITY_REPUTATION);
        AlertCode before = AlertCode.effective(player);
        rep.setBad(0);
        rep.clearMajorCrime();
        BlockPos g = gate(origin);
        player.teleportTo(player.server.overworld(), g.getX() + 0.5, g.getY(), g.getZ() + 0.5, 180f, 0f);
        sync(player);
        player.sendSystemMessage(Component.translatable("prison.academycraft.released").withStyle(ChatFormatting.GREEN));
        CityCrimes.announceIfChanged(player, before, AlertCode.effective(player));
    }

    private static void sync(ServerPlayer player) {
        player.syncData(ModAttachments.PRISON_DATA);
        player.syncData(ModAttachments.CITY_REPUTATION);
        player.syncData(ModAttachments.CONTRACT_DATA);
    }

    // =====================================================================================================
    // Serving time, escape
    // =====================================================================================================

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !isImprisoned(player)) {
            return;
        }
        PrisonData d = data(player);
        if (d.tickServed()) {
            release(player);
            return;
        }
        if (player.tickCount % 20 != 0) {
            return;
        }
        player.syncData(ModAttachments.PRISON_DATA); // HUD countdown, every second
        BlockPos origin = d.origin();
        boolean outside = player.level().dimension() != Level.OVERWORLD || !insideCompound(origin, player.blockPosition());
        if (!outside) {
            return;
        }
        // Out of the compound: an escape only if another player broke in recently (multiplayer); else back to the cell.
        Map<UUID, Long> helpers = BREAK_INS.getOrDefault(origin.asLong(), Map.of());
        long now = player.server.overworld().getGameTime();
        ServerPlayer helper = null;
        for (var e : helpers.entrySet()) {
            if (now - e.getValue() <= HELP_WINDOW && !e.getKey().equals(player.getUUID())) {
                helper = player.server.getPlayerList().getPlayer(e.getKey());
                if (helper != null) {
                    break;
                }
            }
        }
        if (helper == null) {
            BlockPos cell = d.cell();
            player.teleportTo(player.server.overworld(), cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5, 0f, 0f);
            player.displayClientMessage(Component.translatable("prison.academycraft.no_escape").withStyle(ChatFormatting.RED), true);
            return;
        }
        d.release(); // items forfeited
        penalize(player);
        penalize(helper);
        sync(player);
        player.sendSystemMessage(Component.translatable("prison.academycraft.escaped", helper.getDisplayName()).withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        helper.sendSystemMessage(Component.translatable("prison.academycraft.helped_escape", player.getDisplayName()).withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
    }

    private static void penalize(ServerPlayer p) {
        CityReputation rep = p.getData(ModAttachments.CITY_REPUTATION);
        AlertCode before = AlertCode.effective(p);
        rep.setBad(rep.bad() + ESCAPE_PENALTY);
        rep.markMajorCrime();
        p.syncData(ModAttachments.CITY_REPUTATION);
        CityCrimes.announceIfChanged(p, before, AlertCode.effective(p));
    }

    // =====================================================================================================
    // Restrictions + break-in tracking + surrender + respawn
    // =====================================================================================================

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        if (isImprisoned(player)) {
            event.setCanceled(true);
            return;
        }
        // A free player breaking into a Reformatory compound: remember them as a possible escape helper.
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
            BlockPos origin = CityDirectory.nearestReformatory(level, event.getPos());
            if (origin != null && insideCompound(origin, event.getPos())) {
                BREAK_INS.computeIfAbsent(origin.asLong(), k -> new HashMap<>()).put(player.getUUID(), level.getGameTime());
            }
        }
    }

    /**
     * A Security Gate forced open with an ability (Data Wipe / Magnetic Manipulation): opens the whole gate, is a crime
     * if witnessed in a working city, and counts as a Reformatory break-in (escape help).
     */
    public static void forceGate(ServerPlayer player, BlockPos pos) {
        org.academycraft.academycraft.block.SlidingGateBlock.setGate(player.level(), pos, true);
        player.displayClientMessage(Component.translatable("block.academycraft.security_gate.forced"), true);
        CityCrimes.report(player, CityCrimes.Crime.FORCE_GATE, pos, CityTuning.FORCE_GATE, null, false);
        ServerLevel level = player.serverLevel();
        BlockPos origin = level.dimension() == Level.OVERWORLD ? CityDirectory.nearestReformatory(level, pos) : null;
        if (origin != null && insideCompound(origin, pos)) {
            BREAK_INS.computeIfAbsent(origin.asLong(), k -> new HashMap<>()).put(player.getUUID(), level.getGameTime());
        }
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isImprisoned(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        if (isImprisoned(event.getEntity())
                && (event.getItemStack().is(Items.ENDER_PEARL) || event.getItemStack().is(Items.CHORUS_FRUIT))) {
            event.setCanceled(true);
        }
    }

    /** Surrender: sneak + use a Judgment member, Anti-Skill officer or city Security Robot. */
    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isShiftKeyDown()) {
            return;
        }
        var target = event.getTarget();
        boolean law = target instanceof org.academycraft.academycraft.entity.npc.EnforcerEntity
                || target instanceof org.academycraft.academycraft.entity.robot.CitySecurityRobotEntity;
        if (!law || isImprisoned(player)) {
            return;
        }
        event.setCanceled(true);
        if (player.getData(ModAttachments.CITY_REPUTATION).bad() <= 0) {
            player.displayClientMessage(Component.translatable("prison.academycraft.not_wanted"), true);
            return;
        }
        if (!arrest(player, true)) {
            player.displayClientMessage(Component.translatable("prison.academycraft.no_reformatory"), true);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isImprisoned(player)) {
            BlockPos cell = data(player).cell();
            player.teleportTo(player.server.overworld(), cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5, 0f, 0f);
        }
    }
}
