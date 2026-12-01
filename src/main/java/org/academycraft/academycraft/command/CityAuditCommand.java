package org.academycraft.academycraft.command;

import com.mojang.logging.LogUtils;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.city.CityZones;
import org.academycraft.academycraft.entity.npc.DeskClerkEntity;
import org.academycraft.academycraft.entity.robot.SecurityCameraEntity;
import org.academycraft.academycraft.worldgen.CityLotPiece;

/**
 * Dev/test tool for city worldgen (op only):
 * <ul>
 *   <li>{@code /academycraft city testload} -- find the nearest working city and force-load its chunks.</li>
 *   <li>{@code /academycraft city audit} -- once generated: stray vegetation, chests without a camera, desk clerks,
 *   members-only gate panels, signs, stairs. Results go to chat and the log ({@code CITYAUDIT}).</li>
 * </ul>
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class CityAuditCommand {

    private static BlockPos last;

    private CityAuditCommand() {
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("academycraft").requires(s -> s.hasPermission(2))
                .then(Commands.literal("city")
                        .then(Commands.literal("testload").executes(ctx -> {
                            ServerLevel level = ctx.getSource().getServer().overworld();
                            var reg = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
                            var holder = reg.getHolderOrThrow(CityZones.WORKING_CITY);
                            var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(holder),
                                    BlockPos.ZERO, 200, false);
                            if (found == null) {
                                log(ctx.getSource(), "no working city found");
                                return 0;
                            }
                            last = found.getFirst();
                            ChunkPos c = new ChunkPos(last);
                            for (int dx = -8; dx <= 8; dx++) {
                                for (int dz = -8; dz <= 8; dz++) {
                                    level.setChunkForced(c.x + dx, c.z + dz, true);
                                }
                            }
                            log(ctx.getSource(), "city at " + last.toShortString() + ", forceloaded 17x17 chunks");
                            return 1;
                        }))
                        .then(Commands.literal("surgeon").then(Commands.argument("institute", com.mojang.brigadier.arguments.StringArgumentType.word())
                                .suggests((c, b) -> {
                                    b.suggest("robotics_lab");
                                    b.suggest("biotech_center");
                                    b.suggest("ability_institute");
                                    return b.buildFuture();
                                })
                                .executes(ctx -> {
                                    // Old worlds: institutes generated before Phase 5c have no surgeon -- convert a desk clerk.
                                    String name = com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "institute").toUpperCase(java.util.Locale.ROOT);
                                    org.academycraft.academycraft.contract.Affiliation aff;
                                    try {
                                        aff = org.academycraft.academycraft.contract.Affiliation.valueOf(name);
                                    } catch (IllegalArgumentException e) {
                                        log(ctx.getSource(), "unknown institute " + name);
                                        return 0;
                                    }
                                    var src = ctx.getSource();
                                    var near = src.getLevel().getEntitiesOfClass(DeskClerkEntity.class,
                                            new AABB(BlockPos.containing(src.getPosition())).inflate(6), e -> true);
                                    if (near.isEmpty()) {
                                        log(src, "no desk clerk within 6 blocks (spawn one with the Receptionist egg)");
                                        return 0;
                                    }
                                    near.get(0).setup(DeskClerkEntity.Role.SURGEON, aff);
                                    log(src, "clerk is now a surgeon: " + name);
                                    return 1;
                                })))
                        // Old worlds (semi-ruins generated before 2026-11-15 have no hideout): spawn a Dark Side broker
                        // here and register this spot as a hideout (the invitation's destination).
                        .then(Commands.literal("broker").executes(ctx -> {
                            var src = ctx.getSource();
                            ServerLevel level = src.getLevel();
                            BlockPos pos = BlockPos.containing(src.getPosition());
                            DeskClerkEntity b = org.academycraft.academycraft.entity.ModEntityTypes.DESK_CLERK.get().create(level);
                            if (b == null) {
                                return 0;
                            }
                            b.setup(DeskClerkEntity.Role.BROKER, null);
                            b.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, src.getRotation().y + 180f, 0f);
                            b.setPersistenceRequired();
                            level.addFreshEntity(b);
                            org.academycraft.academycraft.contract.CityDirectory.discoveredHideout(pos);
                            log(src, "broker spawned + hideout registered at " + pos.toShortString());
                            return 1;
                        }))
                        .then(Commands.literal("shopclerk").then(Commands.argument("shop", com.mojang.brigadier.arguments.StringArgumentType.word())
                                .executes(ctx -> {
                                    String name = com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "shop").toUpperCase(java.util.Locale.ROOT);
                                    org.academycraft.academycraft.contract.Affiliation aff = null;
                                    if (!name.equals("GENERAL")) {
                                        try {
                                            aff = org.academycraft.academycraft.contract.Affiliation.valueOf(name);
                                        } catch (IllegalArgumentException e) {
                                            log(ctx.getSource(), "unknown shop " + name + " (general or a school/institute id)");
                                            return 0;
                                        }
                                        if (org.academycraft.academycraft.contract.ShopCatalog.Shop.of(aff) == null) {
                                            log(ctx.getSource(), name + " has no shop");
                                            return 0;
                                        }
                                        if (aff.kind == org.academycraft.academycraft.contract.Affiliation.Kind.DARK_SIDE) {
                                            log(ctx.getSource(), "black markets are run by a broker: /academycraft city broker");
                                            return 0;
                                        }
                                    }
                                    var src = ctx.getSource();
                                    var near = src.getLevel().getEntitiesOfClass(DeskClerkEntity.class,
                                            new AABB(BlockPos.containing(src.getPosition())).inflate(6), e -> true);
                                    if (near.isEmpty()) {
                                        log(src, "no desk clerk within 6 blocks (spawn one with the Receptionist egg)");
                                        return 0;
                                    }
                                    DeskClerkEntity c = near.get(0);
                                    c.setup(DeskClerkEntity.Role.SHOP, aff);
                                    log(src, "clerk is now a shop clerk: " + name);
                                    return 1;
                                })))
                        .then(Commands.literal("catalog").executes(ctx -> {
                            // Shop catalog sanity: size per category/rank (also logged by the build), sample prices.
                            var all = org.academycraft.academycraft.contract.ShopCatalog.all();
                            StringBuilder sb = new StringBuilder("catalog " + all.size() + " entries; samples:");
                            for (var e : all) {
                                String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.stack().getItem()).getPath();
                                if (path.matches("diamond_sword|iron_chestplate|netherite_pickaxe|bread|tnt|iron_block|diamond_ore|oak_planks|white_wool|"
                                        + "elytra|crystal_pure|city_concrete|redstone_lamp|cooked_beef|ender_pearl|golden_apple|bow|arrow|cat_engine|iron_axe|trident|crossbow|diamond_sword|iron_sword|netherite_sword|mace|tnt_minecart|end_crystal|firework_rocket|implant_cp_booster|implant_regen_cells|implant_servo_legs|implant_field_coil_arms|pistol|assault_rifle|stun_gun|pistol_magazine")) {
                                    sb.append(' ').append(path).append('=').append(e.price()).append('/').append(e.category())
                                            .append('/').append(e.minRank()).append(e.affiliations().isEmpty() ? "" : "/" + e.affiliations());
                                }
                            }
                            long potionsDark = all.stream().filter(e -> e.category() == org.academycraft.academycraft.contract.ShopCatalog.Category.POTIONS
                                    && !e.general()).count();
                            long dark = all.stream().filter(e -> e.affiliations().stream().anyMatch(a -> a.kind == org.academycraft.academycraft.contract.Affiliation.Kind.DARK_SIDE)).count();
                            sb.append(" | darkSide=").append(dark).append(" (harmful potions ").append(potionsDark).append(')');
                            log(ctx.getSource(), sb.toString());
                            return all.size();
                        }))
                        .then(Commands.literal("audit").executes(ctx -> {
                            ServerLevel level = ctx.getSource().getServer().overworld();
                            BlockPos at = last != null ? last : BlockPos.containing(ctx.getSource().getPosition());
                            StructureStart start = CityZones.workingCityAt(level, at.atY(level.getHeight(
                                    net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, at.getX(), at.getZ())));
                            if (start == null) {
                                // try every piece height: the start pos y may be off; scan by structure manager
                                for (int y = level.getMinBuildHeight(); y < level.getMaxBuildHeight() && start == null; y += 4) {
                                    start = CityZones.workingCityAt(level, at.atY(y));
                                }
                            }
                            if (start == null) {
                                log(ctx.getSource(), "no working city at " + at.toShortString());
                                return 0;
                            }
                            audit(ctx.getSource(), level, start);
                            return 1;
                        }))));
    }

    private static boolean clear(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static void log(net.minecraft.commands.CommandSourceStack src, String msg) {
        src.sendSuccess(() -> Component.literal(msg), false);
        LogUtils.getLogger().info("CITYAUDIT {}", msg);
    }

    private static void audit(net.minecraft.commands.CommandSourceStack src, ServerLevel level, StructureStart start) {
        int vines = 0, leaves = 0, mushrooms = 0, floatingLogs = 0, chests = 0, unguarded = 0, signs = 0, stairs = 0,
                gates = 0, memberGates = 0, missingChunks = 0, vending = 0, lights = 0, lowHeadroom = 0, noExit = 0,
                beds = 0, pots = 0, desks = 0, clocks = 0, benches = 0, chairs = 0, boards = 0, bigPots = 0, planters = 0, doors = 0,
                markings = 0, curtains = 0, computers = 0, shelves = 0, shelfItems = 0;
        StringBuilder unguardedAt = new StringBuilder(), badStairsAt = new StringBuilder();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (var piece : start.getPieces()) {
            if (!(piece instanceof CityLotPiece lot)) {
                continue;
            }
            BoundingBox b = lot.getBoundingBox();
            for (int x = b.minX(); x <= b.maxX(); x++) {
                for (int z = b.minZ(); z <= b.maxZ(); z++) {
                    if (!level.hasChunk(x >> 4, z >> 4)) {
                        missingChunks++;
                        continue;
                    }
                    int top = Math.min(b.maxY(), level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z));
                    for (int y = lot.cityY(); y <= top; y++) {
                        BlockState st = level.getBlockState(p.set(x, y, z));
                        if (st.isAir()) {
                            continue;
                        }
                        if (st.is(Blocks.VINE)) {
                            vines++;
                        } else if (st.getBlock() instanceof LeavesBlock && !st.getValue(LeavesBlock.PERSISTENT)) {
                            leaves++;
                        } else if (st.is(Blocks.BROWN_MUSHROOM) || st.is(Blocks.RED_MUSHROOM)) {
                            mushrooms++;
                        } else if (st.is(net.minecraft.tags.BlockTags.LOGS) && level.getBlockState(p.below()).isAir()) {
                            floatingLogs++;
                        } else if (st.is(Blocks.CHEST)) {
                            chests++;
                            AABB near = new AABB(p).inflate(3);
                            boolean seen = level.getEntitiesOfClass(SecurityCameraEntity.class, near, e -> true).stream()
                                    .anyMatch(cam -> true);
                            if (!seen) {
                                unguarded++;
                                if (unguardedAt.length() < 300) {
                                    unguardedAt.append(' ').append(p.toShortString());
                                }
                            }
                        } else if (st.is(net.minecraft.tags.BlockTags.WALL_SIGNS)) {
                            signs++;
                        } else if (st.is(org.academycraft.academycraft.block.ModBlocks.CITY_CONCRETE_STAIRS.get())) {
                            stairs++;
                            boolean low = false, exit = false;
                            for (int k = 1; k <= 3; k++) {
                                low |= !level.getBlockState(p.above(k)).getCollisionShape(level, p.above(k)).isEmpty();
                            }
                            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                                BlockPos n = p.relative(d);
                                BlockState up = level.getBlockState(n.above());
                                boolean nextStep = up.getBlock() instanceof net.minecraft.world.level.block.StairBlock
                                        && clear(level, n.above(2)) && clear(level, n.above(3));
                                boolean landing = level.getBlockState(n).isFaceSturdy(level, n, net.minecraft.core.Direction.UP)
                                        && clear(level, n.above()) && clear(level, n.above(2));
                                exit |= nextStep || landing;
                            }
                            if (low) {
                                lowHeadroom++;
                            }
                            if (!exit) {
                                noExit++;
                            }
                            if ((low || !exit) && badStairsAt.length() < 300) {
                                badStairsAt.append(' ').append(p.toShortString()).append(low ? "[low]" : "").append(exit ? "" : "[noexit]");
                            }
                        } else if (st.is(org.academycraft.academycraft.block.ModBlocks.VENDING_MACHINE.get())) {
                            if (st.getValue(org.academycraft.academycraft.block.VendingMachineBlock.HALF)
                                    == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER
                                    && level.getBlockEntity(p) instanceof org.academycraft.academycraft.block.entity.VendingMachineBlockEntity) {
                                vending++;
                            }
                        } else if (st.is(net.minecraft.tags.BlockTags.BEDS)) {
                            beds++;
                        } else if (st.is(net.minecraft.tags.BlockTags.FLOWER_POTS) || st.is(Blocks.AZALEA) || st.is(Blocks.FLOWERING_AZALEA)) {
                            pots++;
                        } else if (st.is(org.academycraft.academycraft.block.ModBlocks.CURTAIN.get())) {
                            curtains++;
                        } else if (st.is(org.academycraft.academycraft.block.ModBlocks.COMPUTER.get())) {
                            computers++;
                        } else if (st.is(org.academycraft.academycraft.block.ModBlocks.DISPLAY_SHELF.get())) {
                            shelves++;
                            if (level.getBlockEntity(p) instanceof org.academycraft.academycraft.block.entity.DisplayShelfBlockEntity sh) {
                                shelfItems += (int) sh.items().stream().filter(i -> !i.isEmpty()).count();
                            }
                        } else if (st.is(org.academycraft.academycraft.block.ModBlocks.SCHOOL_DESK.get())) {
                            desks++;
                        } else if (st.is(org.academycraft.academycraft.block.ModBlocks.SCHOOL_CHAIR.get())) {
                            chairs++;
                        } else if (st.is(org.academycraft.academycraft.block.ModBlocks.BLACKBOARD.get())) {
                            boards++;
                        } else if (st.is(org.academycraft.academycraft.block.ModBlocks.LARGE_POT.get())) {
                            bigPots++;
                        } else if (st.is(org.academycraft.academycraft.block.ModBlocks.PLANTER.get())) {
                            planters++;
                        } else if (st.is(net.minecraft.tags.BlockTags.WOODEN_DOORS)) {
                            doors++;
                        } else if (st.is(org.academycraft.academycraft.block.ModBlocks.YELLOW_FLOOR_MARKING.get())
                                || st.is(org.academycraft.academycraft.block.ModBlocks.WHITE_FLOOR_MARKING.get())) {
                            markings++;
                        } else if (st.is(Blocks.SMOOTH_QUARTZ) || st.is(Blocks.BREWING_STAND) || st.is(Blocks.CRAFTING_TABLE)) {
                            benches++;
                        } else if (st.is(org.academycraft.academycraft.block.ModBlocks.WALL_CLOCK.get())) {
                            clocks++;
                        } else if (st.is(org.academycraft.academycraft.block.ModBlocks.LIGHT_PANEL.get())) {
                            lights++;
                        } else if (st.is(org.academycraft.academycraft.block.ModBlocks.SECURITY_GATE.get())) {
                            gates++;
                            if (level.getBlockEntity(p) instanceof org.academycraft.academycraft.block.entity.SlidingGateBlockEntity g
                                    && g.isMembersOnly()) {
                                memberGates++;
                            }
                        }
                    }
                }
            }
        }
        BoundingBox all = start.getBoundingBox();
        var clerks = level.getEntitiesOfClass(DeskClerkEntity.class, AABB.of(all), e -> true);
        StringBuilder cl = new StringBuilder();
        for (DeskClerkEntity c : clerks) {
            cl.append(' ').append(c.role()).append('/').append(c.affiliation()).append('@').append(c.blockPosition().toShortString());
        }
        log(src, "missingColumns=" + missingChunks + " vines=" + vines + " wildLeaves=" + leaves + " mushrooms=" + mushrooms
                + " floatingLogs=" + floatingLogs);
        log(src, "chests=" + chests + " unguarded=" + unguarded + unguardedAt + " signs=" + signs + " stairs=" + stairs
                + " gates=" + gates + " memberGates=" + memberGates);
        log(src, "interiors beds=" + beds + " plants=" + pots + " desks=" + desks + " chairs=" + chairs + " blackboards=" + boards
                + " curtains=" + curtains + " computers=" + computers + " shelves=" + shelves + "/" + shelfItems + " items"
                + " bigPots=" + bigPots + " planters=" + planters + " doorBlocks=" + doors + " markings=" + markings
                + " labBenches=" + benches + " clocks=" + clocks
                + " itemFrames=" + level.getEntitiesOfClass(net.minecraft.world.entity.decoration.ItemFrame.class, AABB.of(start.getBoundingBox()), e -> true).size());
        log(src, "stairs lowHeadroom=" + lowHeadroom + " noExit=" + noExit + badStairsAt);
        log(src, "clerks=" + clerks.size() + cl);
        var cams = level.getEntitiesOfClass(SecurityCameraEntity.class, AABB.of(all), e -> true);
        log(src, "vendingMachines=" + vending + " lightPanels=" + lights + " cameras=" + cams.size());
    }
}
