package org.academycraft.academycraft.client.screen;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.city.AlertCode;
import org.academycraft.academycraft.city.CityReputation;
import org.academycraft.academycraft.contract.ContractData;
import org.academycraft.academycraft.contract.Mission;
import org.academycraft.academycraft.contract.Rank;
import org.academycraft.academycraft.item.ModItems;
import org.academycraft.academycraft.network.ClientboundContractBoardPayload;
import org.academycraft.academycraft.network.ServerboundContractActionPayload;

/**
 * Contract app (Phase 4a), in the shared terminal-app style ({@link TerminalAppScreen}): status, linked cities,
 * the selected city's daily board (ACCEPT), active missions (CLAIM / DROP). At Code Orange+ the whole app shows a
 * lock notice instead (rank and app use are suspended while wanted). The server re-validates every action.
 */
public class ContractScreen extends TerminalAppScreen {

    private static final Map<Long, List<ClientboundContractBoardPayload.OfferView>> BOARDS = new HashMap<>();
    private static long selectedCity;

    private static final int OK = 0xFF80FF80, BAD = 0xFFFF7070, WARN = 0xFFFFC040;

    private int lastStateHash;
    private boolean requested;

    public ContractScreen(Screen parent) {
        super(Component.translatable("gui.academycraft.terminal.app_contract"), parent);
    }

    public static void receiveBoard(ClientboundContractBoardPayload payload) {
        BOARDS.put(payload.city(), payload.offers());
        if (Minecraft.getInstance().screen instanceof ContractScreen screen) {
            screen.refresh();
        }
    }

    /** Mission giver: open straight on this city's board (Back closes; there's no launcher behind it). */
    public static void openFor(long city) {
        selectedCity = city;
        Minecraft.getInstance().setScreen(new ContractScreen(null));
    }

    /** Any active mission ready to claim (launcher notification dot). */
    public static boolean hasClaimable(net.minecraft.world.entity.player.Player player) {
        if (player.getData(ModAttachments.CITY_REPUTATION).code().atLeast(AlertCode.ORANGE)) {
            return false;
        }
        int data = researchData(player);
        return player.getData(ModAttachments.CONTRACT_DATA).missions().stream()
                .anyMatch(m -> m.type() == Mission.Type.RETRIEVE ? data >= m.needed() : m.isDone());
    }

    private static int researchData(net.minecraft.world.entity.player.Player player) {
        int n = 0;
        for (var s : player.getInventory().items) {
            if (s.is(ModItems.RESEARCH_DATA.get())) {
                n += s.getCount();
            }
        }
        return n;
    }

    private ContractData data() {
        return minecraft.player.getData(ModAttachments.CONTRACT_DATA);
    }

    private CityReputation rep() {
        return minecraft.player.getData(ModAttachments.CITY_REPUTATION);
    }

    private static void send(int action, long city, int index, java.util.UUID mission) {
        PacketDistributor.sendToServer(new ServerboundContractActionPayload(action, city, index, mission));
    }

    @Override
    protected void buildRows() {
        ContractData data = data();
        CityReputation rep = rep();
        lastStateHash = stateHash();

        AlertCode effective = AlertCode.effective(minecraft.player);
        if (effective.atLeast(AlertCode.ORANGE)) {
            addWrapped(Component.translatable("contract.academycraft.locked.title", Component.translatable(effective.langKey())), BAD);
            rows.add(Row.text(Component.empty(), DIM));
            addWrapped(Component.translatable("contract.academycraft.locked.text"), DIM);
            return;
        }

        Rank rank = Rank.of(rep.bestGood());
        rows.add(Row.text(Component.translatable("contract.academycraft.status", data.credits(), rank.name()), LINE));
        rows.add(Row.text(rank == Rank.S ? Component.translatable("contract.academycraft.max_rank")
                : Component.translatable("contract.academycraft.next_rank", rank.next().name(), rank.next().goodRepNeeded), DIM));

        List<ContractData.LinkedCity> cities = data.cities();
        if (cities.isEmpty()) {
            rows.add(Row.text(Component.empty(), DIM));
            addWrapped(Component.translatable("contract.academycraft.no_cities"), DIM);
            affiliationRows(rank);
            return;
        }
        if (cities.stream().noneMatch(c -> c.id() == selectedCity)) {
            selectedCity = cities.get(0).id();
        }
        if (!requested) {
            requested = true;
            send(ServerboundContractActionPayload.BOARD, selectedCity, 0, ServerboundContractActionPayload.NONE);
        }

        rows.add(Row.text(Component.empty(), DIM));
        rows.add(Row.text(Component.translatable("contract.academycraft.cities"), HEADER));
        for (ContractData.LinkedCity c : cities) {
            long id = c.id();
            boolean sel = id == selectedCity;
            rows.add(new Row(Component.literal((sel ? "> " : "  ") + ContractData.districtName(id) + "  (" + rep.good(id) + " rep)"),
                    sel ? LINE : DIM, sel ? null : Component.translatable("contract.academycraft.view"), DIM, sel ? null : () -> {
                selectedCity = id;
                send(ServerboundContractActionPayload.BOARD, id, 0, ServerboundContractActionPayload.NONE);
                refresh();
            }));
        }

        rows.add(Row.text(Component.empty(), DIM));
        rows.add(Row.text(Component.translatable("contract.academycraft.board", ContractData.districtName(selectedCity)), HEADER));
        boolean full = data.missions().size() >= ContractData.MAX_ACTIVE;
        List<ClientboundContractBoardPayload.OfferView> board = BOARDS.get(selectedCity);
        if (board == null) {
            rows.add(Row.text(Component.translatable("contract.academycraft.loading"), DIM));
        } else {
            for (ClientboundContractBoardPayload.OfferView o : board) {
                Mission.Type type = Mission.Type.values()[o.type()];
                Rank tier = Rank.values()[o.tier()];
                boolean rankOk = rank.atLeast(tier);
                rows.add(Row.text(Component.literal("[" + tier.name() + "] ").append(Component.translatable(type.langKey(), o.needed())),
                        o.taken() ? 0xFF666666 : rankOk ? LINE : 0xFF997777));
                Component action;
                int color;
                Runnable click = null;
                if (o.taken()) {
                    action = Component.translatable("contract.academycraft.taken");
                    color = 0xFF666666;
                } else if (!rankOk) {
                    action = Component.translatable("contract.academycraft.need_rank", tier.name());
                    color = BAD;
                } else if (full) {
                    action = Component.translatable("contract.academycraft.full");
                    color = WARN;
                } else {
                    action = Component.translatable("contract.academycraft.accept");
                    color = OK;
                    click = () -> send(ServerboundContractActionPayload.ACCEPT, selectedCity, o.index(), ServerboundContractActionPayload.NONE);
                }
                rows.add(new Row(Component.literal("   " + o.credits() + " cr, +" + o.reputation() + " rep"), DIM, action, color, click));
            }
        }

        rows.add(Row.text(Component.empty(), DIM));
        rows.add(Row.text(Component.translatable("contract.academycraft.active", data.missions().size(), ContractData.MAX_ACTIVE), HEADER));
        if (data.missions().isEmpty()) {
            rows.add(Row.text(Component.translatable("contract.academycraft.none"), DIM));
        }
        int research = researchData(minecraft.player);
        for (Mission m : data.missions()) {
            boolean done = m.type() == Mission.Type.RETRIEVE ? research >= m.needed() : m.isDone();
            int progress = m.type() == Mission.Type.RETRIEVE ? Math.min(research, m.needed()) : m.progress();
            rows.add(new Row(Component.translatable(m.type().langKey(), m.needed()), done ? OK : LINE,
                    Component.translatable("contract.academycraft.abandon"), DIM,
                    () -> send(ServerboundContractActionPayload.ABANDON, 0, 0, m.id())));
            String where = m.type() == Mission.Type.DELIVER || m.type() == Mission.Type.CLEAR_SEMI
                    ? "  @ " + m.targetX() + ", " + m.targetZ() : "";
            rows.add(new Row(Component.literal("   " + progress + "/" + m.needed() + where), DIM,
                    done ? Component.translatable("contract.academycraft.claim") : null, OK,
                    done ? () -> send(ServerboundContractActionPayload.CLAIM, 0, 0, m.id()) : null));
        }
        affiliationRows(rank);
    }

    private void affiliationRows(Rank rank) {
        var aff = minecraft.player.getData(ModAttachments.AFFILIATION_DATA);
        rows.add(Row.text(Component.empty(), DIM));
        rows.add(Row.text(Component.translatable("affiliation.academycraft.header"), HEADER));
        for (org.academycraft.academycraft.contract.Affiliation a : org.academycraft.academycraft.contract.Affiliation.values()) {
            boolean member = aff.isMember(a);
            Component action;
            int color;
            Runnable click = null;
            if (member) {
                action = Component.translatable("affiliation.academycraft.leave");
                color = DIM;
                click = () -> send(ServerboundContractActionPayload.LEAVE, 0, a.ordinal(), ServerboundContractActionPayload.NONE);
            } else if (a.kind == org.academycraft.academycraft.contract.Affiliation.Kind.DARK_SIDE) {
                // Joined only through a broker; shows the initiation job in progress, else stays a mystery.
                action = aff.initiation() == a ? Component.translatable("darkside.academycraft.app_job") : Component.literal("???");
                color = aff.initiation() == a ? 0xFFAA66CC : 0xFF666666;
            } else if (a.kind == org.academycraft.academycraft.contract.Affiliation.Kind.LAW && aff.dark() != null) {
                action = Component.translatable("affiliation.academycraft.law_vs_dark_short");
                color = BAD;
            } else if (!rank.atLeast(a.minRank)) {
                action = Component.translatable("contract.academycraft.need_rank", a.minRank.name());
                color = BAD;
            } else if (a.kind.primary() && aff.screened() == null) {
                action = Component.translatable("affiliation.academycraft.need_screening_short");
                color = BAD;
            } else if (rep().bestGood() < a.requiredRep()) {
                action = Component.translatable("affiliation.academycraft.need_rep_short", rep().bestGood(), a.requiredRep());
                color = BAD;
            } else {
                action = Component.translatable("affiliation.academycraft.join");
                color = OK;
                click = () -> send(ServerboundContractActionPayload.JOIN, 0, a.ordinal(), ServerboundContractActionPayload.NONE);
            }
            rows.add(new Row(Component.literal((member ? "* " : "  ")).append(Component.translatable(a.langKey())),
                    member ? OK : LINE, action, color, click));
            // Academic rank on its own line: appended to the name it was cut off by the row's width.
            var academic = minecraft.player.getData(ModAttachments.SCHOOL_DATA).rank(a);
            if (member && academic != null) {
                rows.add(Row.text(Component.translatable("exam.academycraft.app_rank", academic.name()), DIM));
            }
        }
    }

    private int stateHash() {
        return java.util.Objects.hash(minecraft.player.getData(ModAttachments.AFFILIATION_DATA).primary(),
                minecraft.player.getData(ModAttachments.AFFILIATION_DATA).law(), data().missions(), data().credits(), data().cities().size(), rep().bestGood(),
                rep().code(), researchData(minecraft.player), BOARDS.get(selectedCity),
                minecraft.player.getData(ModAttachments.SCHOOL_DATA).rank(minecraft.player.getData(ModAttachments.AFFILIATION_DATA).primary()));
    }

    @Override
    public void tick() {
        super.tick();
        if (stateHash() != lastStateHash) {
            refresh();
        }
    }
}
