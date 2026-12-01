package org.academycraft.academycraft.contract;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.worldgen.CityKind;

/**
 * Registry of KNOWN cities (overworld) for Contract mission targets: DELIVER -> another working city, CLEAR_SEMI ->
 * a semi-ruin not cleared yet.
 * <p>
 * Why a registry and not a structure search: an on-demand ring search over the city placement grid has to generate
 * each candidate's structure start (terrain noise sampling) -- measured ~8 s on the server thread for one lookup.
 * Instead every city is recorded the moment its start is actually created ({@link #discovered}, called from
 * {@code CityStructure} on a worldgen thread -> lock-free queue -> drained into saved data on the server thread),
 * plus whenever a player is found inside one ({@link #remember}, which backfills cities from older worlds).
 * So missions target cities the world has already generated; exploring reveals more.
 * <p>
 * Also remembers cleared semi-ruins (their Heavy Mech never respawns, so they're never offered again).
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class CityDirectory {

    public static final ResourceKey<Structure> WORKING = key("city_working");
    public static final ResourceKey<Structure> SEMI_RUIN = key("city_semi_ruin");

    /** (kind ordinal, start chunk) found on worldgen threads, waiting for the server thread. */
    private static final ConcurrentLinkedQueue<long[]> PENDING = new ConcurrentLinkedQueue<>();

    private static ResourceKey<Structure> key(String path) {
        return ResourceKey.create(Registries.STRUCTURE, ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, path));
    }

    /** Worldgen thread: a city start was created. Thread-safe. */
    public static void discovered(CityKind kind, ChunkPos start) {
        PENDING.add(new long[]{kind.ordinal(), start.toLong()});
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) {
            return;
        }
        drain(event.getServer());
    }

    private static void drain(net.minecraft.server.MinecraftServer server) {
        if (PENDING.isEmpty()) {
            return;
        }
        Known known = Known.get(server.overworld());
        long[] e;
        while ((e = PENDING.poll()) != null) {
            if (e[0] == -2) {
                known.addHideout(e[1]);
            } else if (e[0] < 0) {
                known.addReformatory(e[1]);
            } else {
                known.add(CityKind.values()[(int) e[0]], e[1]);
            }
        }
    }

    /** Worldgen thread: a working city's Reformatory lot origin (road corner, street level). Thread-safe. */
    public static void discoveredReformatory(net.minecraft.core.BlockPos origin) {
        PENDING.add(new long[]{-1, origin.asLong()});
    }

    /** Worldgen thread / admin command: a Dark Side broker hideout (the broker's door position). Thread-safe. */
    public static void discoveredHideout(net.minecraft.core.BlockPos door) {
        PENDING.add(new long[]{-2, door.asLong()});
    }

    /** Nearest known broker hideout to {@code pos} (overworld), or null. */
    public static net.minecraft.core.BlockPos nearestHideout(ServerLevel level, net.minecraft.core.BlockPos pos) {
        drain(level.getServer());
        net.minecraft.core.BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (long l : Known.get(level).hideouts) {
            net.minecraft.core.BlockPos o = net.minecraft.core.BlockPos.of(l);
            double d = o.distSqr(pos);
            if (d < bestD) {
                bestD = d;
                best = o;
            }
        }
        return best;
    }

    public static int hideoutCount(ServerLevel level) {
        drain(level.getServer());
        return Known.get(level).hideouts.size();
    }

    /** Nearest known Reformatory to {@code pos} (overworld), or null. */
    public static net.minecraft.core.BlockPos nearestReformatory(ServerLevel level, net.minecraft.core.BlockPos pos) {
        drain(level.getServer());
        net.minecraft.core.BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (long l : Known.get(level).reformatories) {
            net.minecraft.core.BlockPos o = net.minecraft.core.BlockPos.of(l);
            double d = o.distSqr(pos);
            if (d < bestD) {
                bestD = d;
                best = o;
            }
        }
        return best;
    }

    /** Server thread: record a city we found by lookup (backfills cities generated before the registry existed). */
    public static void remember(ServerLevel level, CityKind kind, StructureStart start) {
        if (level.dimension() == net.minecraft.world.level.Level.OVERWORLD) {
            Known.get(level).add(kind, start.getChunkPos().toLong());
        }
    }

    /** Nearest known working city other than {@code fromCity}, or null. */
    public static ChunkPos otherWorkingCity(ServerLevel level, long fromCity) {
        return nearest(Known.get(level), CityKind.WORKING, new ChunkPos(fromCity), id -> id != fromCity);
    }

    /** Nearest known semi-ruin not cleared yet, or null. */
    public static ChunkPos uncleared(ServerLevel level, long fromCity) {
        Known known = Known.get(level);
        return nearest(known, CityKind.SEMI_RUIN, new ChunkPos(fromCity), id -> !known.isCleared(id));
    }

    private static ChunkPos nearest(Known known, CityKind kind, ChunkPos from, java.util.function.LongPredicate accept) {
        ChunkPos best = null;
        double bestD = Double.MAX_VALUE;
        for (var entry : known.kinds.long2IntEntrySet()) {
            if (entry.getIntValue() != kind.ordinal() || !accept.test(entry.getLongKey())) {
                continue;
            }
            ChunkPos c = new ChunkPos(entry.getLongKey());
            double d = Math.pow(c.x - from.x, 2) + Math.pow(c.z - from.z, 2);
            if (d < bestD) {
                bestD = d;
                best = c;
            }
        }
        return best;
    }

    public static void markCleared(ServerLevel level, long semiRuin) {
        Known.get(level).markCleared(semiRuin);
    }

    /** The semi-ruin start containing a block position (piece boxes, like CityZones), or null. */
    public static StructureStart semiRuinAt(ServerLevel level, BlockPos pos) {
        Structure semi = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(SEMI_RUIN);
        if (semi == null) {
            return null;
        }
        for (StructureStart start : level.structureManager().startsForStructure(SectionPos.of(pos), semi)) {
            for (var piece : start.getPieces()) {
                var b = piece.getBoundingBox();
                if (pos.getX() >= b.minX() && pos.getX() <= b.maxX() && pos.getZ() >= b.minZ() && pos.getZ() <= b.maxZ()) {
                    remember(level, CityKind.SEMI_RUIN, start);
                    return start;
                }
            }
        }
        return null;
    }

    public static int knownCount(ServerLevel level, CityKind kind) {
        return (int) Known.get(level).kinds.values().intStream().filter(k -> k == kind.ordinal()).count();
    }

    /** Overworld saved data: known city starts (chunk -> kind) + cleared semi-ruins. */
    public static final class Known extends SavedData {
        private static final String NAME = "academycraft_known_cities";
        private final Long2IntOpenHashMap kinds = new Long2IntOpenHashMap();
        private final LongOpenHashSet cleared = new LongOpenHashSet();
        private final LongOpenHashSet reformatories = new LongOpenHashSet();
        private final LongOpenHashSet hideouts = new LongOpenHashSet();

        void addHideout(long door) {
            if (hideouts.add(door)) {
                setDirty();
            }
        }

        void addReformatory(long origin) {
            if (reformatories.add(origin)) {
                setDirty();
            }
        }

        public static Known get(ServerLevel any) {
            ServerLevel overworld = any.getServer().overworld();
            return overworld.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Known::new, Known::load, null), NAME);
        }

        private static Known load(CompoundTag tag, HolderLookup.Provider registries) {
            Known k = new Known();
            long[] ids = tag.getLongArray("Ids");
            int[] kinds = tag.getIntArray("Kinds");
            for (int i = 0; i < Math.min(ids.length, kinds.length); i++) {
                k.kinds.put(ids[i], kinds[i]);
            }
            for (long l : tag.getLongArray("Cleared")) {
                k.cleared.add(l);
            }
            for (long l : tag.getLongArray("Reformatories")) {
                k.reformatories.add(l);
            }
            for (long l : tag.getLongArray("Hideouts")) {
                k.hideouts.add(l);
            }
            return k;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            long[] ids = kinds.keySet().toLongArray();
            int[] ks = new int[ids.length];
            for (int i = 0; i < ids.length; i++) {
                ks[i] = kinds.get(ids[i]);
            }
            tag.put("Ids", new LongArrayTag(ids));
            tag.putIntArray("Kinds", ks);
            tag.put("Cleared", new LongArrayTag(cleared.toLongArray()));
            tag.put("Reformatories", new LongArrayTag(reformatories.toLongArray()));
            tag.put("Hideouts", new LongArrayTag(hideouts.toLongArray()));
            return tag;
        }

        void add(CityKind kind, long id) {
            if (!kinds.containsKey(id) || kinds.get(id) != kind.ordinal()) {
                kinds.put(id, kind.ordinal());
                setDirty();
            }
        }

        public boolean isCleared(long id) {
            return cleared.contains(id);
        }

        void markCleared(long id) {
            if (cleared.add(id)) {
                setDirty();
            }
        }
    }

    private CityDirectory() {
    }
}
