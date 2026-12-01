package org.academycraft.academycraft.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.academycraft.academycraft.ability.AbilityActions;
import org.academycraft.academycraft.ability.Category;
import org.academycraft.academycraft.ability.CategoryManager;
import org.academycraft.academycraft.ability.LearningHelper;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.ability.develop.DevelopData;
import org.academycraft.academycraft.ability.develop.DeveloperRef;
import org.academycraft.academycraft.ability.develop.action.DevelopActionLevel;
import org.academycraft.academycraft.block.entity.AbilityDeveloperBlockEntity;
import org.academycraft.academycraft.block.entity.NodeBlockEntity;

import java.util.Map;

/**
 * Admin-only {@code /academycraft} command tree. Stands in for the original's physical Ability
 * Developer block/minigame so the core ability framework (category/level/skill data model,
 * persistence, sync) can be exercised end-to-end before that machine, its energy system, and its
 * skill-tree GUI are rebuilt in a later phase.
 */
public final class AcademyDebugCommand {

    private AcademyDebugCommand() {
    }

    private static int setReputation(CommandSourceStack source, net.minecraft.server.level.ServerPlayer target, int value) {
        var rep = target.getData(org.academycraft.academycraft.ability.ModAttachments.CITY_REPUTATION);
        var before = rep.code();
        rep.setBad(value);
        target.syncData(org.academycraft.academycraft.ability.ModAttachments.CITY_REPUTATION);
        org.academycraft.academycraft.city.CityCrimes.announceIfChanged(target, before, rep.code());
        source.sendSuccess(() -> Component.literal("Set " + target.getScoreboardName() + "'s bad reputation to " + value), true);
        return value;
    }

    private static int adjustCredits(CommandSourceStack source, ServerPlayer target, long delta) {
        var data = target.getData(ModAttachments.CONTRACT_DATA);
        data.addCredits(delta, "bank.academycraft.tx.admin", "", target.level().getGameTime());
        target.syncData(ModAttachments.CONTRACT_DATA);
        long now = data.credits();
        source.sendSuccess(() -> Component.literal(target.getScoreboardName() + ": " + now + " credits"), true);
        return 1;
    }

    /** The city whose good rep the command edits: the working city the player stands in, else their first linked one. */
    private static long goodRepCity(ServerPlayer player) {
        var start = org.academycraft.academycraft.city.CityZones.workingCityAt(player.serverLevel(), player.blockPosition());
        if (start != null) {
            return org.academycraft.academycraft.city.CityZones.cityId(start);
        }
        var linked = player.getData(ModAttachments.CONTRACT_DATA).cities();
        return linked.isEmpty() ? Long.MIN_VALUE : linked.get(0).id();
    }

    private static int goodRep(CommandSourceStack source, ServerPlayer target, int value, boolean set) {
        var rep = target.getData(ModAttachments.CITY_REPUTATION);
        long city = goodRepCity(target);
        if (city == Long.MIN_VALUE) {
            source.sendFailure(Component.literal(target.getScoreboardName()
                    + " is not in a working city and has no linked city (link a Network Terminal first)"));
            return 0;
        }
        if (set) {
            rep.addGood(city, value - rep.good(city));
            target.syncData(ModAttachments.CITY_REPUTATION);
        }
        int now = rep.good(city);
        source.sendSuccess(() -> Component.literal(target.getScoreboardName() + ": good reputation " + now + " with "
                + org.academycraft.academycraft.contract.ContractData.districtName(city) + " (best " + rep.bestGood() + ", rank "
                + org.academycraft.academycraft.contract.Rank.of(rep.bestGood()).name() + ")"), set);
        return now;
    }

    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        // /academycraft city info <pos>: is this position inside a working city (crime zone)? Returns 1 if so.
        dispatcher.register(Commands.literal("academycraft")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("city")
                        .then(Commands.literal("targets")
                                .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(ctx -> {
                                    // Contract mission target lookup (another working city / nearest uncleared semi-ruin), timed.
                                    BlockPos pos = BlockPosArgument.getBlockPos(ctx, "pos");
                                    var overworld = ctx.getSource().getServer().overworld();
                                    long from = new net.minecraft.world.level.ChunkPos(pos).toLong();
                                    long t0 = System.nanoTime();
                                    var city = org.academycraft.academycraft.contract.CityDirectory.otherWorkingCity(overworld, from);
                                    long t1 = System.nanoTime();
                                    var semi = org.academycraft.academycraft.contract.CityDirectory.uncleared(overworld, from);
                                    long t2 = System.nanoTime();
                                    String msg = "other working city: " + city + " (" + (t1 - t0) / 1_000_000 + " ms), uncleared semi-ruin: "
                                            + semi + " (" + (t2 - t1) / 1_000_000 + " ms); known: "
                                            + org.academycraft.academycraft.contract.CityDirectory.knownCount(overworld, org.academycraft.academycraft.worldgen.CityKind.WORKING)
                                            + " working, " + org.academycraft.academycraft.contract.CityDirectory.knownCount(overworld, org.academycraft.academycraft.worldgen.CityKind.SEMI_RUIN)
                                            + " semi-ruins; nearest Reformatory: "
                                            + org.academycraft.academycraft.contract.CityDirectory.nearestReformatory(overworld, pos);
                                    ctx.getSource().sendSuccess(() -> Component.literal(msg), false);
                                    com.mojang.logging.LogUtils.getLogger().info("CITYTARGETS {}", msg);
                                    return 1;
                                })))
                        .then(Commands.literal("info")
                                .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(ctx -> {
                                    BlockPos pos = BlockPosArgument.getBlockPos(ctx, "pos");
                                    var start = org.academycraft.academycraft.city.CityZones.workingCityAt(ctx.getSource().getLevel(), pos);
                                    if (start == null) {
                                        ctx.getSource().sendFailure(Component.literal(pos.toShortString() + " is not in a working city"));
                                        return 0;
                                    }
                                    ctx.getSource().sendSuccess(() -> Component.literal(pos.toShortString() + " is in working city #"
                                            + org.academycraft.academycraft.city.CityZones.cityId(start) + " " + start.getBoundingBox()), false);
                                    return 1;
                                })))));

        // City reputation (Phase 3): bad rep never decays -- this is the only way down until surrender/prison.
        dispatcher.register(Commands.literal("academycraft")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("reputation")
                        .then(Commands.literal("get")
                                .then(Commands.argument("player", EntityArgument.player()).executes(ctx -> {
                                    net.minecraft.server.level.ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
                                    var rep = target.getData(org.academycraft.academycraft.ability.ModAttachments.CITY_REPUTATION);
                                    ctx.getSource().sendSuccess(() -> Component.literal(target.getScoreboardName() + ": bad reputation "
                                            + rep.bad() + " (").append(Component.translatable(rep.code().langKey())).append(")"), false);
                                    return rep.bad();
                                })))
                        .then(Commands.literal("set")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("value", IntegerArgumentType.integer(0)).executes(ctx ->
                                                setReputation(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"),
                                                        IntegerArgumentType.getInteger(ctx, "value"))))))
                        .then(Commands.literal("clear")
                                .then(Commands.argument("player", EntityArgument.player()).executes(ctx ->
                                        setReputation(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), 0))))));

        // Test helpers (city economy): credits, per-city GOOD reputation (rank), affiliation.
        //   /academycraft credits get|set|add <player> [amount]
        //   /academycraft reputation good get|set|add <player> [value]   (the city the player stands in, else their
        //       first linked city -- good rep is per city; rank = best good rep)
        //   /academycraft affiliation set <player> <affiliation|none>     (skips screening/rank requirements)
        dispatcher.register(Commands.literal("academycraft")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("credits")
                        .then(Commands.literal("get").then(Commands.argument("player", EntityArgument.player()).executes(ctx -> {
                            ServerPlayer t = EntityArgument.getPlayer(ctx, "player");
                            long c = t.getData(ModAttachments.CONTRACT_DATA).credits();
                            ctx.getSource().sendSuccess(() -> Component.literal(t.getScoreboardName() + ": " + c + " credits"), false);
                            return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, c));
                        })))
                        .then(Commands.literal("set").then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("amount", com.mojang.brigadier.arguments.LongArgumentType.longArg()).executes(ctx -> {
                                    ServerPlayer t = EntityArgument.getPlayer(ctx, "player");
                                    long target = com.mojang.brigadier.arguments.LongArgumentType.getLong(ctx, "amount");
                                    return adjustCredits(ctx.getSource(), t, target - t.getData(ModAttachments.CONTRACT_DATA).credits());
                                }))))
                        .then(Commands.literal("add").then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("amount", com.mojang.brigadier.arguments.LongArgumentType.longArg()).executes(ctx ->
                                        adjustCredits(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"),
                                                com.mojang.brigadier.arguments.LongArgumentType.getLong(ctx, "amount")))))))
                .then(Commands.literal("reputation").then(Commands.literal("good")
                        .then(Commands.literal("get").then(Commands.argument("player", EntityArgument.player()).executes(ctx ->
                                goodRep(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), 0, false))))
                        .then(Commands.literal("set").then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("value", IntegerArgumentType.integer(0)).executes(ctx ->
                                        goodRep(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"),
                                                IntegerArgumentType.getInteger(ctx, "value"), true)))))
                        .then(Commands.literal("add").then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("value", IntegerArgumentType.integer()).executes(ctx -> {
                                    ServerPlayer t = EntityArgument.getPlayer(ctx, "player");
                                    long city = goodRepCity(t);
                                    int cur = city == Long.MIN_VALUE ? 0 : t.getData(ModAttachments.CITY_REPUTATION).good(city);
                                    return goodRep(ctx.getSource(), t, Math.max(0, cur + IntegerArgumentType.getInteger(ctx, "value")), true);
                                }))))))
                .then(Commands.literal("affiliation").then(Commands.literal("set")
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("affiliation", com.mojang.brigadier.arguments.StringArgumentType.word())
                                        .suggests((ctx, b) -> {
                                            b.suggest("none");
                                            for (var a : org.academycraft.academycraft.contract.Affiliation.values()) {
                                                b.suggest(a.name().toLowerCase(java.util.Locale.ROOT));
                                            }
                                            return b.buildFuture();
                                        })
                                        .executes(ctx -> {
                                            ServerPlayer t = EntityArgument.getPlayer(ctx, "player");
                                            String name = com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "affiliation");
                                            org.academycraft.academycraft.contract.Affiliation a = null;
                                            if (!name.equalsIgnoreCase("none")) {
                                                try {
                                                    a = org.academycraft.academycraft.contract.Affiliation.valueOf(name.toUpperCase(java.util.Locale.ROOT));
                                                } catch (IllegalArgumentException e) {
                                                    ctx.getSource().sendFailure(Component.literal("Unknown affiliation " + name));
                                                    return 0;
                                                }
                                            }
                                            org.academycraft.academycraft.contract.ContractService.forceAffiliation(t, a);
                                            String n = a == null ? "none" : a.name();
                                            ctx.getSource().sendSuccess(() -> Component.literal(t.getScoreboardName() + " affiliation: " + n), true);
                                            return 1;
                                        }))))));

        // Implants (Phase 5c) without credits/surgeon: /academycraft implant list|set|clear <player> [implant|all]
        dispatcher.register(Commands.literal("academycraft")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("implant")
                        .then(Commands.literal("list").then(Commands.argument("player", EntityArgument.player()).executes(ctx -> {
                            ServerPlayer t = EntityArgument.getPlayer(ctx, "player");
                            var lines = new java.util.ArrayList<Component>();
                            org.academycraft.academycraft.implant.SurgeryService.statusLines(t.getData(ModAttachments.IMPLANT_DATA),
                                    t.level().getGameTime(), lines);
                            ctx.getSource().sendSuccess(() -> Component.literal(t.getScoreboardName() + " implants:"), false);
                            lines.forEach(l -> ctx.getSource().sendSuccess(() -> l, false));
                            return lines.size();
                        })))
                        .then(Commands.literal("set").then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("implant", com.mojang.brigadier.arguments.StringArgumentType.word())
                                        .suggests((c, b) -> {
                                            for (var i : org.academycraft.academycraft.implant.Implant.values()) {
                                                b.suggest(i.id());
                                            }
                                            return b.buildFuture();
                                        })
                                        .executes(ctx -> {
                                            ServerPlayer t = EntityArgument.getPlayer(ctx, "player");
                                            var i = org.academycraft.academycraft.implant.Implant.byName(
                                                    com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "implant"));
                                            if (i == null) {
                                                ctx.getSource().sendFailure(Component.literal("Unknown implant"));
                                                return 0;
                                            }
                                            t.getData(ModAttachments.IMPLANT_DATA).install(i);
                                            t.syncData(ModAttachments.IMPLANT_DATA);
                                            org.academycraft.academycraft.implant.ImplantEffects.refresh(t);
                                            org.academycraft.academycraft.implant.SurgeryService.installApp(t);
                                            ctx.getSource().sendSuccess(() -> Component.literal("Installed " + i.id() + " (" + i.slot + ") in "
                                                    + t.getScoreboardName()), true);
                                            return 1;
                                        }))))
                        .then(Commands.literal("clear").then(Commands.argument("player", EntityArgument.player()).executes(ctx -> {
                            ServerPlayer t = EntityArgument.getPlayer(ctx, "player");
                            t.getData(ModAttachments.IMPLANT_DATA).clear();
                            t.syncData(ModAttachments.IMPLANT_DATA);
                            org.academycraft.academycraft.implant.ImplantEffects.refresh(t);
                            ctx.getSource().sendSuccess(() -> Component.literal("Removed all implants from " + t.getScoreboardName()), true);
                            return 1;
                        })))));

        // Fabricator schematics: /academycraft schematic unlock <player> <id|all>
        dispatcher.register(Commands.literal("academycraft")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("schematic")
                        .then(Commands.literal("unlock")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.literal("all").executes(ctx -> {
                                            ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
                                            org.academycraft.academycraft.item.SchematicItem.KNOWN.forEach(
                                                    id -> target.getData(ModAttachments.SCHEMATIC_DATA).unlock(id));
                                            target.syncData(ModAttachments.SCHEMATIC_DATA);
                                            ctx.getSource().sendSuccess(() -> Component.literal("Unlocked every schematic for "
                                                    + target.getName().getString()), true);
                                            return 1;
                                        }))
                                        .then(Commands.argument("schematic", ResourceLocationArgument.id()).executes(ctx -> {
                                            ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
                                            ResourceLocation id = ResourceLocationArgument.getId(ctx, "schematic");
                                            target.getData(ModAttachments.SCHEMATIC_DATA).unlock(id);
                                            target.syncData(ModAttachments.SCHEMATIC_DATA);
                                            ctx.getSource().sendSuccess(() -> Component.literal("Unlocked schematic " + id), true);
                                            return 1;
                                        }))))));

        // Radio Noise clones: /academycraft clone spawn <level> -- a clone of the executing player, at
        // their feet (stand-in for the Cloning Tank until it exists).
        dispatcher.register(Commands.literal("academycraft")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("clone")
                        .then(Commands.literal("spawn")
                                .then(Commands.argument("level", IntegerArgumentType.integer(1, 2))
                                        .executes(ctx -> {
                                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                                            org.academycraft.academycraft.entity.CloneEntity.create(player.serverLevel(), player.getUUID(),
                                                    IntegerArgumentType.getInteger(ctx, "level"), player.position(), player.getYRot());
                                            ctx.getSource().sendSuccess(() -> Component.literal("Spawned a level "
                                                    + IntegerArgumentType.getInteger(ctx, "level") + " clone."), true);
                                            return 1;
                                        })))));

        dispatcher.register(Commands.literal("academycraft")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("camera")
                        .then(Commands.literal("link").executes(ctx -> {
                            var player = ctx.getSource().getPlayerOrException();
                            var cam = org.academycraft.academycraft.ability.vanilla.teleporter.Teleporter.lookEntity(player, 64,
                                    e -> e instanceof org.academycraft.academycraft.entity.robot.SecurityCameraEntity);
                            if (cam == null) {
                                ctx.getSource().sendFailure(Component.literal("Look at a security camera (64 blocks)."));
                                return 0;
                            }
                            org.academycraft.academycraft.contract.CameraService.link(player,
                                    (org.academycraft.academycraft.entity.robot.SecurityCameraEntity) cam, true);
                            return 1;
                        }))
                        .then(Commands.literal("clear").executes(ctx -> {
                            ctx.getSource().getPlayerOrException().getData(ModAttachments.CAMERA_LINK_DATA).clear();
                            ctx.getSource().sendSuccess(() -> Component.literal("Camera links cleared."), false);
                            return 1;
                        })))
                .then(Commands.literal("school")
                        .then(Commands.literal("rank")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("rank", com.mojang.brigadier.arguments.StringArgumentType.word())
                                                .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                                        java.util.List.of("none", "D", "C", "B", "A", "S"), b))
                                                .executes(ctx -> schoolRank(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"),
                                                        com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "rank"))))))
                        .then(Commands.literal("exam")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> schoolExam(ctx.getSource(), EntityArgument.getPlayer(ctx, "player")))))
                        .then(Commands.literal("questions")
                                .executes(ctx -> {
                                    ctx.getSource().sendSuccess(() -> Component.literal("Exam question bank: "
                                            + org.academycraft.academycraft.contract.exam.QuestionBank.size() + " questions"), false);
                                    return 1;
                                })))
                .then(Commands.literal("aptitude")
                        .then(Commands.literal("get")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> aptitude(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), false))))
                        .then(Commands.literal("reroll")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> aptitude(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), true)))))
                .then(Commands.literal("category")
                        .then(Commands.literal("set")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("category", ResourceLocationArgument.id())
                                                .executes(ctx -> setCategory(
                                                        ctx.getSource(),
                                                        EntityArgument.getPlayer(ctx, "player"),
                                                        ResourceLocationArgument.getId(ctx, "category")))))))
                .then(Commands.literal("level")
                        .then(Commands.literal("up")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> levelUp(
                                                ctx.getSource(),
                                                EntityArgument.getPlayer(ctx, "player")))))
                        .then(Commands.literal("set")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("level", IntegerArgumentType.integer(1, AbilityData.MAX_LEVEL))
                                                .executes(ctx -> setLevel(
                                                        ctx.getSource(),
                                                        EntityArgument.getPlayer(ctx, "player"),
                                                        IntegerArgumentType.getInteger(ctx, "level")))))))
                .then(Commands.literal("skill")
                        .then(Commands.literal("learn")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("skill", ResourceLocationArgument.id())
                                                .executes(ctx -> learnSkill(
                                                        ctx.getSource(),
                                                        EntityArgument.getPlayer(ctx, "player"),
                                                        ResourceLocationArgument.getId(ctx, "skill"))))))
                        .then(Commands.literal("learnall")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> learnAll(
                                                ctx.getSource(),
                                                EntityArgument.getPlayer(ctx, "player")))))
                        .then(Commands.literal("exp")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("skill", ResourceLocationArgument.id())
                                                .then(Commands.argument("amount", FloatArgumentType.floatArg(0f, 1f))
                                                        .executes(ctx -> addSkillExp(
                                                                ctx.getSource(),
                                                                EntityArgument.getPlayer(ctx, "player"),
                                                                ResourceLocationArgument.getId(ctx, "skill"),
                                                                FloatArgumentType.getFloat(ctx, "amount"))))))))
                .then(Commands.literal("data")
                        .then(Commands.literal("query")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> queryData(
                                                ctx.getSource(),
                                                EntityArgument.getPlayer(ctx, "player"))))))
                .then(Commands.literal("developer")
                        .then(Commands.literal("charge")
                                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                        .then(Commands.argument("amount", DoubleArgumentType.doubleArg(0))
                                                .executes(ctx -> chargeDeveloper(
                                                        ctx.getSource(),
                                                        BlockPosArgument.getBlockPos(ctx, "pos"),
                                                        DoubleArgumentType.getDouble(ctx, "amount")))))))
                .then(Commands.literal("node")
                        .then(Commands.literal("query")
                                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                        .executes(ctx -> queryNode(
                                                ctx.getSource(),
                                                BlockPosArgument.getBlockPos(ctx, "pos"))))))
                .then(Commands.literal("develop")
                        .then(Commands.literal("start")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                                .executes(ctx -> developStart(
                                                        ctx.getSource(),
                                                        EntityArgument.getPlayer(ctx, "player"),
                                                        BlockPosArgument.getBlockPos(ctx, "pos"))))))
                        .then(Commands.literal("status")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> developStatus(
                                                ctx.getSource(),
                                                EntityArgument.getPlayer(ctx, "player"))))))
                .then(Commands.literal("cp")
                        .then(Commands.literal("query")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> queryCp(
                                                ctx.getSource(),
                                                EntityArgument.getPlayer(ctx, "player")))))
                        .then(Commands.literal("overload")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> forceOverload(
                                                ctx.getSource(),
                                                EntityArgument.getPlayer(ctx, "player")))))));
    }

    /** Dev: set the academic rank at the player's current school (theory courses). */
    private static int schoolRank(CommandSourceStack source, ServerPlayer player, String rank) {
        var school = player.getData(ModAttachments.AFFILIATION_DATA).primary();
        if (school == null || school.kind != org.academycraft.academycraft.contract.Affiliation.Kind.SCHOOL) {
            source.sendFailure(Component.literal(player.getName().getString() + " is not enrolled at a school."));
            return 0;
        }
        org.academycraft.academycraft.contract.Rank r;
        try {
            r = rank.equalsIgnoreCase("none") ? null : org.academycraft.academycraft.contract.Rank.valueOf(rank.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            source.sendFailure(Component.literal("Rank must be none, D, C, B, A or S."));
            return 0;
        }
        player.getData(ModAttachments.SCHOOL_DATA).setRank(school, r);
        player.syncData(ModAttachments.SCHOOL_DATA);
        player.getData(ModAttachments.CP_DATA).requestBonusRefresh();
        source.sendSuccess(() -> Component.literal(player.getName().getString() + "'s academic rank at " + school.name()
                + " is now " + (r == null ? "none" : r.name())), true);
        return 1;
    }

    /** Dev: open the player's school exam wherever they stand (skips the clerk / blackboard). */
    private static int schoolExam(CommandSourceStack source, ServerPlayer player) {
        var school = player.getData(ModAttachments.AFFILIATION_DATA).primary();
        if (school == null || school.kind != org.academycraft.academycraft.contract.Affiliation.Kind.SCHOOL) {
            source.sendFailure(Component.literal(player.getName().getString() + " is not enrolled at a school."));
            return 0;
        }
        org.academycraft.academycraft.contract.SchoolService.offer(player, school, player.blockPosition());
        return 1;
    }

    /** Dev: show (or re-roll, only while the player has no category) the hidden first-login aptitude. */
    private static int aptitude(CommandSourceStack source, ServerPlayer player, boolean reroll) {
        var aff = player.getData(ModAttachments.AFFILIATION_DATA);
        if (reroll) {
            if (player.getData(ModAttachments.ABILITY_DATA).hasCategory()) {
                source.sendFailure(Component.literal(player.getName().getString() + " already has a category; reset it first."));
                return 0;
            }
            aff.setAptitude(null);
            aff.setScreened(null);
            player.syncData(ModAttachments.AFFILIATION_DATA);
        }
        var cat = org.academycraft.academycraft.ability.Aptitude.get(player);
        String name = cat == null ? "none" : cat.getId().toString();
        source.sendSuccess(() -> Component.literal(player.getName().getString() + "'s aptitude: " + name
                + (reroll ? " (re-rolled, screening cleared)" : "")), false);
        return 1;
    }

    private static int setCategory(CommandSourceStack source, ServerPlayer player, ResourceLocation categoryId) {
        if (CategoryManager.INSTANCE.get(categoryId) == null) {
            source.sendFailure(Component.literal("No such category: " + categoryId));
            return 0;
        }
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        if (data.hasCategory()) {
            source.sendFailure(Component.literal(player.getName().getString() + " already has a category: " + data.getCategory()));
            return 0;
        }
        data.assignCategory(categoryId);
        player.syncData(ModAttachments.ABILITY_DATA);
        source.sendSuccess(() -> Component.literal(player.getName().getString() + " joined category " + categoryId), true);
        return 1;
    }

    private static int levelUp(CommandSourceStack source, ServerPlayer player) {
        AbilityActions.Result result = AbilityActions.requestLevelUp(player);
        if (result instanceof AbilityActions.Result.Failure) {
            source.sendFailure(Component.literal(result.message()));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(result.message()), true);
        return 1;
    }

    /**
     * Debug-only jump straight to a level, skipping {@link AbilityActions#requestLevelUp}'s
     * {@code canLevelUp()} gate entirely (see {@link AbilityData#setLevel}) -- needed to test
     * level-gated content (e.g. how many Electromaster tree nodes {@code canBePotentiallyLearned}
     * reveals at a given level) without grinding skill exp through every level in between.
     */
    private static int setLevel(CommandSourceStack source, ServerPlayer player, int level) {
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        if (!data.hasCategory()) {
            source.sendFailure(Component.literal(player.getName().getString() + " has not joined a category yet."));
            return 0;
        }
        data.setLevel(level);
        player.syncData(ModAttachments.ABILITY_DATA);
        source.sendSuccess(() -> Component.literal(player.getName().getString() + " is now level " + data.getLevel() + " (bypassed normal progress requirements)."), true);
        return 1;
    }

    private static int learnSkill(CommandSourceStack source, ServerPlayer player, ResourceLocation skillId) {
        AbilityActions.Result result = AbilityActions.requestLearnSkill(player, skillId);
        if (result instanceof AbilityActions.Result.Failure) {
            source.sendFailure(Component.literal(result.message()));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(result.message()), true);
        return 1;
    }

    /**
     * Debug-only: force-learns every skill in the player's joined category at full (1.0) exp,
     * bypassing {@link LearningHelper#canLearn}'s level/prerequisite gates entirely (unlike
     * {@link #learnSkill}, which still goes through the real gate) -- needed to inspect/test a whole
     * tree (e.g. every Electromaster node's icon/tooltip/activation) without hand-sequencing 22
     * individual {@code skill learn}/{@code skill exp} calls in prerequisite order. Skips skills on
     * an already-abandoned path ({@link AbilityData#isAbandoned}) rather than force-learning them
     * too -- that choice is permanent by design (see {@code setAbandonedPath}), and silently
     * overriding it here would contradict every other place in the game that respects it.
     */
    private static int learnAll(CommandSourceStack source, ServerPlayer player) {
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        if (!data.hasCategory()) {
            source.sendFailure(Component.literal(player.getName().getString() + " has not joined a category yet."));
            return 0;
        }
        Category category = CategoryManager.INSTANCE.get(data.getCategory());
        if (category == null) {
            source.sendFailure(Component.literal("No such category: " + data.getCategory()));
            return 0;
        }
        int count = 0;
        for (Skill skill : category.getSkills()) {
            if (data.isAbandoned(skill)) {
                continue;
            }
            data.addSkillExp(skill, 1.0f);
            count++;
        }
        player.syncData(ModAttachments.ABILITY_DATA);
        int learnedCount = count;
        source.sendSuccess(() -> Component.literal("Learned " + learnedCount + " skills for " + player.getName().getString() + " in " + data.getCategory() + "."), true);
        return 1;
    }

    /**
     * Grants raw skill exp directly, bypassing {@link AbilityActions}'s learn/level flow. Needed
     * to test the level-up path end to end: nothing in-game grants skill exp yet (ability effects
     * aren't implemented), so without this, {@code AbilityData.getLevelProgress()} can never reach
     * 1 once a category has real skills.
     */
    private static int addSkillExp(CommandSourceStack source, ServerPlayer player, ResourceLocation skillId, float amount) {
        Skill skill = CategoryManager.INSTANCE.findSkill(skillId);
        if (skill == null) {
            source.sendFailure(Component.literal("No such skill: " + skillId));
            return 0;
        }
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        if (!skill.getCategory().getId().equals(data.getCategory())) {
            source.sendFailure(Component.literal(player.getName().getString() + " has not joined category " + skill.getCategory().getId()));
            return 0;
        }
        data.addSkillExp(skill, amount);
        player.syncData(ModAttachments.ABILITY_DATA);
        source.sendSuccess(() -> Component.literal(player.getName().getString() + ": " + skillId + " exp now "
                + String.format("%.2f", data.getSkillExp(skillId)) + " (level progress " + String.format("%.2f", data.getLevelProgress()) + ")"), true);
        return 1;
    }

    private static int queryData(CommandSourceStack source, ServerPlayer player) {
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        StringBuilder sb = new StringBuilder();
        sb.append(player.getName().getString()).append(": ");
        if (!data.hasCategory()) {
            sb.append("no category");
        } else {
            sb.append("category=").append(data.getCategory())
                    .append(", level=").append(data.getLevel())
                    .append(", progress=").append(String.format("%.2f", data.getLevelProgress()))
                    .append(", learnedSkills=[");
            boolean first = true;
            for (Map.Entry<ResourceLocation, Float> entry : data.getLearnedSkills().entrySet()) {
                if (!first) {
                    sb.append(", ");
                }
                sb.append(entry.getKey()).append("=").append(String.format("%.2f", entry.getValue()));
                first = false;
            }
            sb.append("]");
        }
        String message = sb.toString();
        source.sendSuccess(() -> Component.literal(message), false);
        return 1;
    }

    /**
     * Stopgap for charging an Ability Developer's energy buffer until the wireless power grid
     * (Matrix/Node/generator blocks) exists to do it for real — see the porting plan.
     */
    private static int chargeDeveloper(CommandSourceStack source, BlockPos pos, double amount) {
        if (!(source.getLevel().getBlockEntity(pos) instanceof AbilityDeveloperBlockEntity blockEntity)) {
            source.sendFailure(Component.literal("No Ability Developer at " + pos.toShortString()));
            return 0;
        }
        blockEntity.addEnergy(amount);
        source.sendSuccess(() -> Component.literal("Charged to " + blockEntity.getEnergy() + "/" + blockEntity.getCapacity()), true);
        return 1;
    }

    /**
     * Proves the real timed {@link DevelopData#tick} loop end to end (energy drain, stim/tickThisStim
     * advancement, DONE transition) before any UI is built on top of it -- same "verify the tick
     * loop actually runs before trusting it" discipline the Wind Generator's {@code getTicker} bug
     * cost a whole debugging round to learn.
     */
    private static int developStart(CommandSourceStack source, ServerPlayer player, BlockPos pos) {
        if (!(source.getLevel().getBlockEntity(pos) instanceof AbilityDeveloperBlockEntity developer)) {
            source.sendFailure(Component.literal("No Ability Developer at " + pos.toShortString()));
            return 0;
        }
        DevelopData.get(player.getUUID()).startDeveloping(player, new DeveloperRef.OfBlock(pos), new DevelopActionLevel(), developer.tier);
        source.sendSuccess(() -> Component.literal("Started developing for " + player.getName().getString() + " against " + pos.toShortString()), true);
        return 1;
    }

    private static int developStatus(CommandSourceStack source, ServerPlayer player) {
        DevelopData data = DevelopData.get(player.getUUID());
        String message = player.getName().getString() + ": state=" + data.getState()
                + ", progress=" + String.format("%.3f", data.getDevelopProgress());
        source.sendSuccess(() -> Component.literal(message), false);
        return 1;
    }

    private static int queryCp(CommandSourceStack source, ServerPlayer player) {
        CpData data = player.getData(ModAttachments.CP_DATA);
        String message = player.getName().getString()
                + ": cp=" + String.format("%.0f", data.getCp()) + "/" + String.format("%.0f", data.getMaxCp())
                + ", overload=" + String.format("%.0f", data.getOverload()) + "/" + String.format("%.0f", data.getMaxOverload())
                + ", overloaded=" + data.isOverloaded();
        source.sendSuccess(() -> Component.literal(message), false);
        return 1;
    }

    /**
     * Debug-only: exercises the full overload-lockout path (HUD swap, {@code PayloadHandler}'s
     * refusal, decay-back-to-0 unlock) on demand instead of grinding real skill casts to build
     * overload up naturally -- see {@link CpData#forceOverload}.
     */
    private static int forceOverload(CommandSourceStack source, ServerPlayer player) {
        CpData data = player.getData(ModAttachments.CP_DATA);
        data.forceOverload();
        player.syncData(ModAttachments.CP_DATA);
        source.sendSuccess(() -> Component.literal(player.getName().getString() + " is now overloaded ("
                + String.format("%.0f", data.getOverload()) + "/" + String.format("%.0f", data.getMaxOverload())
                + ") -- locked out of all skills until it decays back to 0."), true);
        return 1;
    }

    private static int queryNode(CommandSourceStack source, BlockPos pos) {
        if (!(source.getLevel().getBlockEntity(pos) instanceof NodeBlockEntity node)) {
            source.sendFailure(Component.literal("No Node at " + pos.toShortString()));
            return 0;
        }
        String message = "Node at " + pos.toShortString() + ": energy=" + node.getEnergy() + "/" + node.getCapacity()
                + ", matrix=" + (node.getLinkedMatrix() == null ? "none" : node.getLinkedMatrix().toShortString())
                + ", users=" + node.getLinkedUsers().size() + "/" + node.getUserCapacity();
        source.sendSuccess(() -> Component.literal(message), false);
        return 1;
    }
}
