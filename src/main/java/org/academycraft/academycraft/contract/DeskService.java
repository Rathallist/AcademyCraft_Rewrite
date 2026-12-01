package org.academycraft.academycraft.contract;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.city.AlertCode;
import org.academycraft.academycraft.city.CityZones;
import org.academycraft.academycraft.entity.npc.DeskClerkEntity;
import org.academycraft.academycraft.network.ClientboundDeskDialogPayload;
import org.academycraft.academycraft.worldgen.CityLotPiece;

/**
 * Desk clerk dialogs (server side). Every answer is re-validated here: the clerk must exist, be alive and within
 * reach; joining goes through {@link ContractService#joinRefusal} / {@link ContractService#join}.
 * <ul>
 *   <li>PROGRAM (school/institute reception): free aptitude screening (same result as the Screening Device), the
 *   offer to join this building's affiliation (with a confirmation when it would replace another enrollment), and
 *   what the Program is.</li>
 *   <li>INFO (Endymion lobby): about the city, where the school / institute / Reformatory are, your standing, the
 *   rules.</li>
 * </ul>
 */
public final class DeskService {

    private static final double REACH_SQ = 8 * 8;
    // Option ids (0 = close, handled client-side).
    private static final int BYE = 0, SCREEN = 1, JOIN = 2, ABOUT = 3, CONFIRM_JOIN = 4, BACK = 5, EXAM = 6, COURSES = 7,
            CITY = 11, PLACES = 12, STANDING = 13, RULES = 14;

    private DeskService() {
    }

    public static void open(ServerPlayer player, DeskClerkEntity clerk) {
        if (clerk.role() == DeskClerkEntity.Role.SURGEON) {
            org.academycraft.academycraft.implant.SurgeryService.open(player, clerk);
            return;
        }
        if (clerk.role() == DeskClerkEntity.Role.SHOP) {
            ShopService.openClerk(player, clerk);
            return;
        }
        show(player, clerk, -1);
    }

    public static void act(ServerPlayer player, int entityId, int option) {
        Entity e = player.level().getEntity(entityId);
        if (!(e instanceof DeskClerkEntity clerk) || !clerk.isAlive() || clerk.distanceToSqr(player) > REACH_SQ
                || clerk.role() == DeskClerkEntity.Role.SHOP || clerk.role() == DeskClerkEntity.Role.SURGEON) {
            return;
        }
        show(player, clerk, option);
    }

    private static void show(ServerPlayer player, DeskClerkEntity clerk, int option) {
        List<Component> lines = new ArrayList<>();
        List<Component> opts = new ArrayList<>();
        List<Integer> ids = new ArrayList<>();
        Component title;
        if (clerk.role() == DeskClerkEntity.Role.BROKER) {
            title = DarkSideService.dialog(player, clerk, option, lines, opts, ids);
            if (title == null) {
                return; // opened the black market instead
            }
        } else if (clerk.role() == DeskClerkEntity.Role.PROGRAM && clerk.affiliation() != null) {
            Affiliation a = clerk.affiliation();
            title = t("desk.academycraft.program.title", Component.translatable(a.langKey()));
            if (!program(player, clerk, a, option, lines, opts, ids)) {
                return; // opened the exam screen instead
            }
        } else {
            title = t("desk.academycraft.info.title");
            info(player, clerk, option, lines);
            opt(opts, ids, CITY, t("desk.academycraft.info.opt_city"));
            opt(opts, ids, PLACES, t("desk.academycraft.info.opt_places"));
            opt(opts, ids, STANDING, t("desk.academycraft.info.opt_standing"));
            opt(opts, ids, RULES, t("desk.academycraft.info.opt_rules"));
            opt(opts, ids, BYE, t("desk.academycraft.bye"));
        }
        PacketDistributor.sendToPlayer(player, new ClientboundDeskDialogPayload(clerk.getId(), title, lines, opts, ids));
    }

    private static void opt(List<Component> opts, List<Integer> ids, int id, Component label) {
        opts.add(label);
        ids.add(id);
    }

    private static net.minecraft.network.chat.MutableComponent t(String key, Object... args) {
        return Component.translatable(key, args);
    }

    // ---- school / institute reception ---------------------------------------------------------------------

    /** False when the answer opened another screen (the school exam) instead of refreshing the dialog. */
    private static boolean program(ServerPlayer player, DeskClerkEntity clerk, Affiliation a, int option,
                                List<Component> lines, List<Component> opts, List<Integer> ids) {
        AffiliationData data = player.getData(ModAttachments.AFFILIATION_DATA);
        Component name = Component.translatable(a.langKey());
        Affiliation other = data.primary() != null && data.primary() != a ? data.primary() : null;
        switch (option) {
            case SCREEN -> {
                lines.add(t("desk.academycraft.program.screening").withStyle(ChatFormatting.AQUA));
                lines.addAll(ProgramService.screenLines(player, clerk.blockPosition()));
                if (!data.isMember(a)) {
                    lines.add(Component.empty());
                    lines.add(t("desk.academycraft.program.offer", name));
                }
            }
            case JOIN, CONFIRM_JOIN -> {
                Component no = ContractService.joinRefusal(player, a);
                if (no != null) {
                    lines.add(no.copy().withStyle(ChatFormatting.RED));
                    if (data.screened() == null) {
                        lines.add(t("desk.academycraft.program.screen_hint"));
                    } else if (player.getData(ModAttachments.CITY_REPUTATION).bestGood() < a.requiredRep()) {
                        lines.add(t("desk.academycraft.program.rank_hint"));
                    }
                } else if (option == JOIN && other != null) {
                    lines.add(t("desk.academycraft.program.replace", Component.translatable(other.langKey()), name)
                            .withStyle(ChatFormatting.GOLD));
                    opt(opts, ids, CONFIRM_JOIN, t("desk.academycraft.program.opt_confirm", name));
                    opt(opts, ids, BACK, t("desk.academycraft.back"));
                    return true;
                } else {
                    ContractService.join(player, a.ordinal());
                    lines.add(t("desk.academycraft.program.joined", name).withStyle(ChatFormatting.GREEN));
                }
            }
            case EXAM -> {
                SchoolService.offer(player, a, clerk.blockPosition());
                return false;
            }
            case COURSES -> SchoolService.courseLines(player, a, lines);
            case ABOUT -> {
                lines.add(t("desk.academycraft.program.about1"));
                lines.add(t("desk.academycraft.program.about2"));
                lines.add(t("desk.academycraft.program.about3"));
                lines.add(Component.empty());
                if (a.kind == Affiliation.Kind.SCHOOL) {
                    lines.add(t("desk.academycraft.program.about_exam", SchoolService.QUESTIONS, SchoolService.PASS));
                    lines.add(t("desk.academycraft.program.about_courses"));
                    for (Course c : Course.values()) {
                        lines.add(Component.literal("  " + c.rank.name() + "  ").withStyle(ChatFormatting.AQUA)
                                .append(Component.translatable(c.langKey()).withStyle(ChatFormatting.WHITE))
                                .append(Component.literal(" - ").withStyle(ChatFormatting.DARK_GRAY))
                                .append(Component.translatable(c.descKey()).withStyle(ChatFormatting.GRAY)));
                    }
                    lines.add(t("desk.academycraft.program.about_fees", SchoolService.fee(Rank.D), SchoolService.fee(Rank.S)));
                } else {
                    lines.add(t("desk.academycraft.program.about_no_courses"));
                }
            }
            default -> {
                if (data.isMember(a)) {
                    lines.add(t("desk.academycraft.program.welcome_member"));
                } else if (data.hasProgramAccess()) {
                    lines.add(t("desk.academycraft.program.welcome_other", Component.translatable(data.primary().langKey())));
                } else {
                    lines.add(t("desk.academycraft.program.welcome", name));
                }
            }
        }
        opt(opts, ids, SCREEN, t("desk.academycraft.program.opt_screen"));
        if (!data.isMember(a)) {
            opt(opts, ids, JOIN, t("desk.academycraft.program.opt_join", name, a.requiredRep()));
        }
        if (a.kind == Affiliation.Kind.SCHOOL && data.primary() == a) {
            opt(opts, ids, COURSES, t("desk.academycraft.program.opt_courses"));
            var exams = SchoolService.candidates(player, a);
            if (exams.size() > 1) {
                opt(opts, ids, EXAM, t("desk.academycraft.program.opt_exams", exams.size()));
            } else if (exams.size() == 1 && exams.get(0).rank() != null) {
                opt(opts, ids, EXAM, t("desk.academycraft.program.opt_exam", exams.get(0).rank().name(), exams.get(0).fee()));
            } else if (exams.size() == 1) {
                opt(opts, ids, EXAM, t("desk.academycraft.program.opt_course_exam",
                        Component.translatable(exams.get(0).course().getTranslationKey()), exams.get(0).fee()));
            }
        }
        opt(opts, ids, ABOUT, t("desk.academycraft.program.opt_about"));
        opt(opts, ids, BYE, t("desk.academycraft.bye"));
        return true;
    }

    // ---- Endymion information desk ------------------------------------------------------------------------

    private static void info(ServerPlayer player, DeskClerkEntity clerk, int option, List<Component> lines) {
        switch (option) {
            case CITY -> {
                lines.add(t("desk.academycraft.info.city1"));
                lines.add(t("desk.academycraft.info.city2"));
                lines.add(t("desk.academycraft.info.city3"));
                lines.add(t("desk.academycraft.info.city4"));
            }
            case PLACES -> places(player, clerk, lines);
            case STANDING -> {
                AlertCode code = AlertCode.effective(player);
                ContractData contract = player.getData(ModAttachments.CONTRACT_DATA);
                AffiliationData aff = player.getData(ModAttachments.AFFILIATION_DATA);
                lines.add(t("desk.academycraft.info.code", Component.translatable(code.langKey())));
                lines.add(t("desk.academycraft.info.rank", ContractService.rankOf(player).name(), contract.credits()));
                Component prim = aff.primary() == null ? t("desk.academycraft.info.none") : Component.translatable(aff.primary().langKey());
                lines.add(aff.law() == null ? t("desk.academycraft.info.enrolled", prim)
                        : t("desk.academycraft.info.enrolled_law", prim, Component.translatable(aff.law().langKey())));
                if (contract.credits() < 0) {
                    lines.add(t("desk.academycraft.info.debt", -contract.credits()).withStyle(ChatFormatting.GOLD));
                }
                if (code.atLeast(AlertCode.YELLOW)) {
                    lines.add(t("desk.academycraft.info.surrender").withStyle(ChatFormatting.GOLD));
                }
            }
            case RULES -> {
                lines.add(t("desk.academycraft.info.rules1"));
                lines.add(t("desk.academycraft.info.rules2"));
                lines.add(t("desk.academycraft.info.rules3"));
                lines.add(t("desk.academycraft.info.rules4"));
            }
            default -> lines.add(t("desk.academycraft.info.welcome"));
        }
    }

    private static void places(ServerPlayer player, DeskClerkEntity clerk, List<Component> lines) {
        StructureStart city = CityZones.workingCityAt(player.serverLevel(), clerk.blockPosition());
        if (city == null) {
            lines.add(t("desk.academycraft.info.no_city"));
            return;
        }
        for (var piece : city.getPieces()) {
            if (!(piece instanceof CityLotPiece lot)) {
                continue;
            }
            Affiliation a = lot.labAffiliation();
            if (a != null) {
                lines.add(t("desk.academycraft.info.place", Component.translatable(a.langKey()), where(clerk, lot.entrance())));
            } else if (lot.isHospitalLot()) {
                lines.add(t("desk.academycraft.info.place", t("desk.academycraft.info.hospital"), where(clerk, lot.entrance())));
            } else if (lot.isStoreLot()) {
                lines.add(t("desk.academycraft.info.place", t("desk.academycraft.info.store"), where(clerk, lot.entrance())));
            } else if (lot.isJudgmentLot()) {
                lines.add(t("desk.academycraft.info.place", t("desk.academycraft.info.judgment_office"), where(clerk, lot.entrance())));
            } else if (lot.isReformatoryLot()) {
                lines.add(t("desk.academycraft.info.place", t("desk.academycraft.info.reformatory"), where(clerk, lot.entrance())));
            }
        }
        lines.add(t("desk.academycraft.info.places_hint"));
    }

    /** "120 m north-east (x 340, z -96)". */
    private static Component where(Entity from, BlockPos to) {
        double dx = to.getX() + 0.5 - from.getX(), dz = to.getZ() + 0.5 - from.getZ();
        int dist = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
        // 8-way compass; in Minecraft -Z is north.
        String[] dirs = {"east", "south_east", "south", "south_west", "west", "north_west", "north", "north_east"};
        int k = Math.floorMod((int) Math.round(Math.atan2(dz, dx) / (Math.PI / 4)), 8);
        return t("desk.academycraft.info.where", dist, t("desk.academycraft.dir." + dirs[k]), to.getX(), to.getZ());
    }
}
