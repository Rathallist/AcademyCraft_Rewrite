package org.academycraft.academycraft.contract;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.city.AlertCode;
import org.academycraft.academycraft.city.CityCrimes;
import org.academycraft.academycraft.city.CityReputation;
import org.academycraft.academycraft.city.CityZones;
import org.academycraft.academycraft.entity.robot.HeavyMechEntity;
import org.academycraft.academycraft.entity.robot.RobotEntity;
import org.academycraft.academycraft.item.ModDataComponents;
import org.academycraft.academycraft.item.ModItems;
import org.academycraft.academycraft.network.ClientboundContractBoardPayload;
import org.academycraft.academycraft.terminal.TerminalAttachments;

/**
 * Server authority for the Contract app (Phase 4a): linking at Network Terminals, the daily boards, and every
 * accept / claim / abandon -- all re-validated here (linked city, rank, alert code below ORANGE, offer not taken,
 * active cap; items counted server-side). Mission progress hooks: hostile robot kills (DESTROY), Heavy Mech kills
 * (CLEAR_SEMI, also marks the ruin cleared for good), package delivery at the destination terminal (DELIVER).
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class ContractService {

    public static final String APP_ID = "contract";
    public static final String BANK_APP_ID = "bank";

    private ContractService() {
    }

    private static void msg(Player p, String key, ChatFormatting color, Object... args) {
        p.displayClientMessage(Component.translatable(key, args).withStyle(color), false);
    }

    private static boolean denied(ServerPlayer player) {
        if (CityCrimes.codeOf(player).atLeast(AlertCode.ORANGE)) {
            msg(player, "contract.academycraft.denied", ChatFormatting.RED);
            return true;
        }
        return false;
    }

    private static void sync(ServerPlayer player) {
        player.syncData(ModAttachments.CONTRACT_DATA);
        player.syncData(ModAttachments.CITY_REPUTATION);
    }

    public static Rank rankOf(Player player) {
        return Rank.of(player.getData(ModAttachments.CITY_REPUTATION).bestGood());
    }

    // ---- terminal ----

    /** Right-click on a Network Terminal: link this city's network and install the Contract app. */
    public static void useTerminal(ServerPlayer player, BlockPos pos) {
        StructureStart city = CityZones.workingCityAt(player.serverLevel(), pos);
        if (city == null) {
            msg(player, "contract.academycraft.no_network", ChatFormatting.GRAY);
            return;
        }
        if (!player.getData(TerminalAttachments.TERMINAL_DATA).isInstalled()) {
            msg(player, "contract.academycraft.need_terminal", ChatFormatting.YELLOW);
            return;
        }
        if (denied(player)) {
            return;
        }
        long id = CityZones.cityId(city);
        ContractData data = player.getData(ModAttachments.CONTRACT_DATA);
        boolean newLink = data.link(new ContractData.LinkedCity(id, pos.getX(), pos.getY(), pos.getZ()));
        var terminal = player.getData(TerminalAttachments.TERMINAL_DATA);
        if (!terminal.hasApp(APP_ID) || !terminal.hasApp(BANK_APP_ID) || !terminal.hasApp(ShopService.APP_ID)) {
            // Linking a city network installs the Academy City apps: Contract (missions), Bank (credits), Shop (orders).
            player.setData(TerminalAttachments.TERMINAL_DATA, terminal.installedApp(APP_ID).installedApp(BANK_APP_ID)
                    .installedApp(ShopService.APP_ID));
            player.syncData(TerminalAttachments.TERMINAL_DATA);
            msg(player, "contract.academycraft.app_installed", ChatFormatting.AQUA);
        }
        sync(player);
        msg(player, newLink ? "contract.academycraft.linked" : "contract.academycraft.already_linked", ChatFormatting.AQUA,
                ContractData.districtName(id), rankOf(player).name());
    }

    /** Talking to a mission giver: link like a terminal, then open this city's board directly. */
    public static void talkToGiver(ServerPlayer player, BlockPos pos) {
        useTerminal(player, pos);
        StructureStart city = CityZones.workingCityAt(player.serverLevel(), pos);
        if (city != null && player.getData(ModAttachments.CONTRACT_DATA).isLinked(CityZones.cityId(city))
                && !CityCrimes.codeOf(player).atLeast(AlertCode.ORANGE)) {
            PacketDistributor.sendToPlayer(player, new org.academycraft.academycraft.network.ClientboundOpenContractPayload(CityZones.cityId(city)));
        }
    }

    /** Right-click a terminal holding a sealed package: deliver it if this is its destination city. */
    public static boolean deliver(ServerPlayer player, BlockPos pos, ItemStack stack) {
        var delivery = stack.get(ModDataComponents.DELIVERY.get());
        if (delivery == null) {
            return false;
        }
        StructureStart city = CityZones.workingCityAt(player.serverLevel(), pos);
        ContractData data = player.getData(ModAttachments.CONTRACT_DATA);
        Mission m = data.mission(delivery.mission());
        if (city == null || m == null || CityZones.cityId(city) != delivery.destination()) {
            msg(player, "contract.academycraft.wrong_destination", ChatFormatting.YELLOW,
                    ContractData.districtName(delivery.destination()));
            return true;
        }
        stack.shrink(1);
        data.replace(m.withProgress(1));
        sync(player);
        msg(player, "contract.academycraft.delivered", ChatFormatting.GREEN);
        return true;
    }

    // ---- board / app actions (payloads) ----

    public static void sendBoard(ServerPlayer player, long cityId) {
        ContractData data = player.getData(ModAttachments.CONTRACT_DATA);
        if (!data.isLinked(cityId)) {
            return;
        }
        long day = MissionBoard.day(player.serverLevel().getGameTime());
        List<ClientboundContractBoardPayload.OfferView> views = new ArrayList<>();
        for (MissionBoard.Offer o : MissionBoard.offers(cityId, day)) {
            views.add(new ClientboundContractBoardPayload.OfferView(o.index(), o.type().ordinal(), o.tier().ordinal(),
                    o.needed(), o.credits(), o.reputation(), data.isTaken(o.offerId())));
        }
        PacketDistributor.sendToPlayer(player, new ClientboundContractBoardPayload(cityId, views));
    }

    public static void accept(ServerPlayer player, long cityId, int index) {
        ContractData data = player.getData(ModAttachments.CONTRACT_DATA);
        if (!data.isLinked(cityId) || denied(player)) {
            return;
        }
        ServerLevel overworld = player.server.overworld();
        long day = MissionBoard.day(overworld.getGameTime());
        List<MissionBoard.Offer> offers = MissionBoard.offers(cityId, day);
        if (index < 0 || index >= offers.size()) {
            return;
        }
        MissionBoard.Offer o = offers.get(index);
        if (data.isTaken(o.offerId())) {
            return;
        }
        if (!rankOf(player).atLeast(o.tier())) {
            msg(player, "contract.academycraft.rank_too_low", ChatFormatting.RED, o.tier().name());
            return;
        }
        if (data.missions().size() >= ContractData.MAX_ACTIVE) {
            msg(player, "contract.academycraft.too_many", ChatFormatting.RED, ContractData.MAX_ACTIVE);
            return;
        }
        long target = 0;
        int tx = 0, tz = 0;
        if (o.type() == Mission.Type.DELIVER || o.type() == Mission.Type.CLEAR_SEMI) {
            ChunkPos t = o.type() == Mission.Type.DELIVER ? CityDirectory.otherWorkingCity(overworld, cityId)
                    : CityDirectory.uncleared(overworld, cityId);
            if (t == null) {
                msg(player, o.type() == Mission.Type.DELIVER ? "contract.academycraft.no_other_city" : "contract.academycraft.no_semi_ruin",
                        ChatFormatting.YELLOW);
                return;
            }
            target = t.toLong();
            tx = t.getMinBlockX() + 18;
            tz = t.getMinBlockZ() + 18;
        }
        Mission m = new Mission(UUID.randomUUID(), o.type(), o.tier(), cityId, o.needed(), 0, target, tx, tz, o.credits(), o.reputation());
        data.addMission(m);
        data.markTaken(o.offerId(), day);
        if (m.type() == Mission.Type.DELIVER) {
            ItemStack pkg = new ItemStack(ModItems.SEALED_PACKAGE.get());
            pkg.set(ModDataComponents.DELIVERY.get(), new ModDataComponents.Delivery(m.id(), target));
            if (!player.getInventory().add(pkg)) {
                player.drop(pkg, false);
            }
        }
        sync(player);
        msg(player, "contract.academycraft.accepted", ChatFormatting.AQUA, Component.translatable(m.type().langKey(), m.needed()));
        sendBoard(player, cityId);
    }

    public static void claim(ServerPlayer player, UUID id) {
        ContractData data = player.getData(ModAttachments.CONTRACT_DATA);
        Mission m = data.mission(id);
        if (m == null || denied(player)) {
            return;
        }
        if (m.type() == Mission.Type.RETRIEVE) {
            if (count(player, ModItems.RESEARCH_DATA.get()) < m.needed()) {
                msg(player, "contract.academycraft.not_done", ChatFormatting.YELLOW);
                return;
            }
            remove(player, ModItems.RESEARCH_DATA.get(), m.needed());
        } else if (!m.isDone()) {
            msg(player, "contract.academycraft.not_done", ChatFormatting.YELLOW);
            return;
        }
        data.remove(id);
        data.addCredits(m.credits(), "bank.academycraft.tx.mission",
                "contract.academycraft.typename." + m.type().name().toLowerCase(java.util.Locale.ROOT), player.serverLevel().getGameTime());
        data.countCompleted();
        CityReputation rep = player.getData(ModAttachments.CITY_REPUTATION);
        Rank before = Rank.of(rep.bestGood());
        rep.addGood(m.city(), m.reputation());
        Rank after = Rank.of(rep.bestGood());
        sync(player);
        msg(player, "contract.academycraft.claimed", ChatFormatting.GREEN, m.credits(), m.reputation(),
                ContractData.districtName(m.city()));
        if (after != before) {
            msg(player, "contract.academycraft.rank_up", ChatFormatting.GOLD, after.name());
        }
    }

    // ---- affiliations (Phase 5) ----

    /** Why the player can't join {@code a} now, or null. */
    public static Component joinRefusal(ServerPlayer player, Affiliation a) {
        AffiliationData data = player.getData(ModAttachments.AFFILIATION_DATA);
        if (a.kind == Affiliation.Kind.DARK_SIDE) {
            return Component.translatable("affiliation.academycraft.dark_broker"); // only through a broker (DarkSideService)
        }
        if (a.kind == Affiliation.Kind.LAW && data.dark() != null) {
            return Component.translatable("affiliation.academycraft.law_vs_dark");
        }
        if (CityCrimes.codeOf(player).atLeast(AlertCode.YELLOW)) {
            return Component.translatable("affiliation.academycraft.record");
        }
        Component entry = a.entryRefusal(player.getData(ModAttachments.CITY_REPUTATION).bestGood(), data.screened() != null);
        if (entry != null) {
            return entry;
        }
        if (a == Affiliation.JUDGMENT && (data.primary() == null || data.primary().kind != Affiliation.Kind.SCHOOL)) {
            return Component.translatable("affiliation.academycraft.judgment_needs_school");
        }
        return null;
    }

    public static void join(ServerPlayer player, int index) {
        if (index < 0 || index >= Affiliation.values().length) {
            return;
        }
        Affiliation a = Affiliation.values()[index];
        Component no = joinRefusal(player, a);
        if (no != null) {
            player.displayClientMessage(no.copy().withStyle(ChatFormatting.RED), false);
            return;
        }
        AffiliationData data = player.getData(ModAttachments.AFFILIATION_DATA);
        data.join(a);
        player.syncData(ModAttachments.AFFILIATION_DATA);
        msg(player, "affiliation.academycraft.joined", ChatFormatting.GREEN, Component.translatable(a.langKey()));
        joinReward(player, a);
        if (a.kind == Affiliation.Kind.SCHOOL) {
            SchoolService.installApp(player);
        }
    }

    /** Dark Side join at a broker (DarkSideService validated the initiation): leaves no other slot touched. */
    static void joinDark(ServerPlayer player, Affiliation a) {
        AffiliationData data = player.getData(ModAttachments.AFFILIATION_DATA);
        data.join(a);
        player.syncData(ModAttachments.AFFILIATION_DATA);
        msg(player, "affiliation.academycraft.joined", ChatFormatting.DARK_PURPLE, Component.translatable(a.langKey()));
    }

    /** Phase 6b: a new Judgment member gets their armband -- once per player, so leaving and rejoining can't farm it. */
    private static void joinReward(ServerPlayer player, Affiliation a) {
        if (a != Affiliation.JUDGMENT || !player.getData(ModAttachments.AFFILIATION_DATA).issueArmband()) {
            return;
        }
        ItemStack band = new ItemStack(org.academycraft.academycraft.armor.ArmorItems.JUDGMENT_ARMBAND.get());
        if (!player.getInventory().add(band)) {
            player.drop(band, false);
        }
        msg(player, "affiliation.academycraft.armband_issued", ChatFormatting.GREEN);
    }

    /** Admin/test: set the player's primary (or law) affiliation directly, no requirements; null clears both. */
    public static void forceAffiliation(ServerPlayer player, @javax.annotation.Nullable Affiliation a) {
        AffiliationData data = player.getData(ModAttachments.AFFILIATION_DATA);
        if (a == null) {
            if (data.dark() != null) {
                data.leave(data.dark());
            }
            if (data.law() != null) {
                data.leave(data.law());
            }
            if (data.primary() != null) {
                data.leave(data.primary());
            }
        } else {
            // Law and Dark Side are exclusive even for the admin command.
            if (a.kind == Affiliation.Kind.DARK_SIDE && data.law() != null) {
                data.leave(data.law());
            } else if (a.kind == Affiliation.Kind.LAW && data.dark() != null) {
                data.leave(data.dark());
            }
            data.join(a);
            joinReward(player, a);
        }
        player.syncData(ModAttachments.AFFILIATION_DATA);
    }

    public static void leave(ServerPlayer player, int index) {
        if (index < 0 || index >= Affiliation.values().length) {
            return;
        }
        Affiliation a = Affiliation.values()[index];
        AffiliationData data = player.getData(ModAttachments.AFFILIATION_DATA);
        if (data.isMember(a)) {
            data.leave(a);
            player.syncData(ModAttachments.AFFILIATION_DATA);
            msg(player, "affiliation.academycraft.left", ChatFormatting.GRAY, Component.translatable(a.langKey()));
        }
    }

    public static void abandon(ServerPlayer player, UUID id) {
        ContractData data = player.getData(ModAttachments.CONTRACT_DATA);
        Mission m = data.mission(id);
        if (m == null) {
            return;
        }
        data.remove(id);
        // Take back this mission's package if the player still has it (a lost package doesn't block abandoning).
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            var d = inv.getItem(i).get(ModDataComponents.DELIVERY.get());
            if (d != null && d.mission().equals(id)) {
                inv.setItem(i, ItemStack.EMPTY);
            }
        }
        sync(player);
        msg(player, "contract.academycraft.abandoned", ChatFormatting.GRAY);
    }

    private static int count(Player p, net.minecraft.world.item.Item item) {
        int n = 0;
        for (ItemStack s : p.getInventory().items) {
            if (s.is(item)) {
                n += s.getCount();
            }
        }
        return n;
    }

    private static void remove(Player p, net.minecraft.world.item.Item item, int amount) {
        for (ItemStack s : p.getInventory().items) {
            if (amount <= 0) {
                return;
            }
            if (s.is(item)) {
                int take = Math.min(amount, s.getCount());
                s.shrink(take);
                amount -= take;
            }
        }
    }

    // ---- progress ----

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof RobotEntity robot) || robot.level().isClientSide) {
            return;
        }
        Player culprit = CityCrimes.culprit(event.getSource().getEntity());
        long clearedRuin = 0;
        if (robot instanceof HeavyMechEntity && robot.level() instanceof ServerLevel level) {
            StructureStart ruin = CityDirectory.semiRuinAt(level, robot.blockPosition());
            if (ruin != null) {
                clearedRuin = ruin.getChunkPos().toLong();
                CityDirectory.markCleared(level, clearedRuin);
            }
        }
        if (!(culprit instanceof ServerPlayer player)) {
            return;
        }
        ContractData data = player.getData(ModAttachments.CONTRACT_DATA);
        boolean changed = false;
        for (Mission m : data.missions()) {
            if (m.isDone()) {
                continue;
            }
            if (m.type() == Mission.Type.DESTROY_ROBOTS) {
                data.replace(m.withProgress(m.progress() + 1));
                changed = true;
            } else if (m.type() == Mission.Type.CLEAR_SEMI && clearedRuin != 0 && m.target() == clearedRuin) {
                data.replace(m.withProgress(1));
                changed = true;
            }
        }
        if (changed) {
            sync(player);
        }
    }
}
