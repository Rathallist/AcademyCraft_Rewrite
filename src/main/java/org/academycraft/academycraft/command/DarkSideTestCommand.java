package org.academycraft.academycraft.command;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.contract.Affiliation;
import org.academycraft.academycraft.contract.AffiliationData;
import org.academycraft.academycraft.contract.CityDirectory;
import org.academycraft.academycraft.contract.ShopCatalog;
import org.academycraft.academycraft.entity.npc.DeskClerkEntity;

/**
 * Dark Side checks (op, dev), logged as {@code DARKTEST}:
 * <ul>
 *   <li>{@code /academycraft darkside test} -- AffiliationData codec (legacy primary=ITEM moves to the dark slot,
 *   round trip keeps dark + initiation), the black-market split (every dark entry in exactly one group market,
 *   the Shop app shows none to a member of all three, no classified file anywhere), known hideouts.</li>
 *   <li>{@code /academycraft darkside load} -- force-loads the nearest known hideout's area;
 *   {@code /academycraft darkside audit} -- there: brokers, iron door, robots inside the hideout building.</li>
 * </ul>
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class DarkSideTestCommand {

    private DarkSideTestCommand() {
    }

    private static void log(CommandSourceStack src, String s) {
        LogUtils.getLogger().info(s);
        src.sendSuccess(() -> Component.literal(s), false);
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("academycraft").requires(s -> s.hasPermission(2))
                .then(Commands.literal("darkside")
                        .then(Commands.literal("test").executes(ctx -> {
                            var src = ctx.getSource();
                            // Codec: legacy save with a Dark Side group in the primary slot.
                            CompoundTag legacy = new CompoundTag();
                            legacy.putString("primary", "ITEM");
                            legacy.putString("law", "");
                            AffiliationData d = AffiliationData.CODEC.parse(NbtOps.INSTANCE, legacy).getOrThrow();
                            log(src, "DARKTEST legacy: primary=" + d.primary() + " dark=" + d.dark() + " (expected null ITEM)");
                            d.startInitiation(Affiliation.GROUP);
                            d.addInitiationProgress(1);
                            var tag = AffiliationData.CODEC.encodeStart(NbtOps.INSTANCE, d).getOrThrow();
                            AffiliationData back = AffiliationData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
                            log(src, "DARKTEST roundtrip: dark=" + back.dark() + " initiation=" + back.initiation() + "/" + back.initiationProgress()
                                    + " isMember(ITEM)=" + back.isMember(Affiliation.ITEM) + " (expected ITEM GROUP/1 true)");

                            // Stock split.
                            List<ShopCatalog.Entry> all = ShopCatalog.all();
                            Map<ShopCatalog.Shop, Integer> counts = new EnumMap<>(ShopCatalog.Shop.class);
                            int multi = 0, darkTotal = 0;
                            List<String> samples = new ArrayList<>();
                            for (ShopCatalog.Entry e : all) {
                                long groups = e.affiliations().stream().filter(a -> a.kind == Affiliation.Kind.DARK_SIDE).count();
                                if (groups == 0) {
                                    continue;
                                }
                                darkTotal++;
                                if (groups > 1) {
                                    multi++;
                                }
                                for (ShopCatalog.Shop s : new ShopCatalog.Shop[]{ShopCatalog.Shop.ITEM_MARKET, ShopCatalog.Shop.SCHOOL_MARKET, ShopCatalog.Shop.GROUP_MARKET}) {
                                    if (ShopCatalog.accepts(s, e, null)) {
                                        counts.merge(s, 1, Integer::sum);
                                        if (samples.size() < 14 && (counts.get(s) <= 4)) {
                                            samples.add(s + ":" + BuiltInRegistries.ITEM.getKey(e.stack().getItem()).getPath() + "@" + e.price());
                                        }
                                    }
                                }
                            }
                            // A member of all three (can't happen in play) still sees no dark goods in the Shop app.
                            CompoundTag allDark = new CompoundTag();
                            allDark.putString("dark", "ITEM");
                            AffiliationData member = AffiliationData.CODEC.parse(NbtOps.INSTANCE, allDark).getOrThrow();
                            long inApp = all.stream().filter(e -> e.affiliations().stream().anyMatch(a -> a.kind == Affiliation.Kind.DARK_SIDE)
                                    && ShopCatalog.accepts(ShopCatalog.Shop.MARKET, e, member)).count();
                            long classified = all.stream().filter(e -> BuiltInRegistries.ITEM.getKey(e.stack().getItem()).getPath().equals("classified_file")).count();
                            log(src, "DARKTEST stock: dark entries=" + darkTotal + " inMoreThanOneGroup=" + multi + " perMarket=" + counts
                                    + " inShopAppForItemMember=" + inApp + " classifiedListed=" + classified + " (expected multi 0, app 0, classified 0)");
                            log(src, "DARKTEST samples: " + samples);
                            ServerLevel level = src.getServer().overworld();
                            log(src, "DARKTEST hideouts known=" + CityDirectory.hideoutCount(level) + " nearest="
                                    + CityDirectory.nearestHideout(level, BlockPos.containing(src.getPosition())));
                            return 1;
                        }))
                        .then(Commands.literal("load").executes(ctx -> {
                            ServerLevel level = ctx.getSource().getServer().overworld();
                            BlockPos door = CityDirectory.nearestHideout(level, BlockPos.containing(ctx.getSource().getPosition()));
                            if (door == null) {
                                log(ctx.getSource(), "DARKTEST no hideout known");
                                return 0;
                            }
                            ChunkPos c = new ChunkPos(door);
                            for (int dx = -2; dx <= 2; dx++) {
                                for (int dz = -1; dz <= 3; dz++) {
                                    level.setChunkForced(c.x + dx, c.z + dz, true);
                                }
                            }
                            log(ctx.getSource(), "DARKTEST loading hideout at " + door.toShortString());
                            return 1;
                        }))
                        .then(Commands.literal("audit").executes(ctx -> {
                            ServerLevel level = ctx.getSource().getServer().overworld();
                            BlockPos door = CityDirectory.nearestHideout(level, BlockPos.containing(ctx.getSource().getPosition()));
                            if (door == null) {
                                log(ctx.getSource(), "DARKTEST no hideout known");
                                return 0;
                            }
                            // Building: x door-7..door+7, z door+1..door+13 (see CityLotPiece.hideoutDoor).
                            AABB inside = new AABB(door.getX() - 7, door.getY() - 1, door.getZ() + 1, door.getX() + 8, door.getY() + 12, door.getZ() + 14);
                            var brokers = level.getEntitiesOfClass(DeskClerkEntity.class, inside, e -> e.role() == DeskClerkEntity.Role.BROKER);
                            int robots = level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, inside,
                                    e -> e instanceof org.academycraft.academycraft.entity.robot.RobotEntity).size();
                            boolean ironDoor = level.getBlockState(door.south()).is(Blocks.IRON_DOOR);
                            boolean buttonOut = level.getBlockState(door.east().above()).is(Blocks.STONE_BUTTON);
                            log(ctx.getSource(), "DARKTEST hideout " + door.toShortString() + ": brokers=" + brokers.size() + " ironDoor=" + ironDoor
                                    + " outsideButton=" + buttonOut + " robotsInside=" + robots + " (expected 1 true true 0)");
                            return 1;
                        }))));
    }
}
