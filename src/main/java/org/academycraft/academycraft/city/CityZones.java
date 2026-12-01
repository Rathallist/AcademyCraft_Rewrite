package org.academycraft.academycraft.city;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.academycraft.academycraft.Academycraft;

/**
 * "Is this position inside a working city, and which one?" -- the lookup every crime and the Code Red waves use.
 * <p>
 * Trap: the city's pieces start at street level ({@code cityY}) but roads, sidewalks and ground floors are the
 * blocks at {@code cityY - 1}, so a plain 3D bounding-box test misses them. We test X/Z against the start's
 * box and allow {@link #BELOW} blocks under it (foundations).
 * <p>
 * Uses the chunk's structure references, so it covers naturally generated cities (a {@code /place}d city may
 * not be registered as a start).
 */
public final class CityZones {

    public static final ResourceKey<Structure> WORKING_CITY =
            ResourceKey.create(Registries.STRUCTURE, ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "city_working"));
    /** Street-level blocks sit at cityY - 1, one below the pieces' boxes; foundations go a few deeper. */
    private static final int BELOW = 4;

    /** The working city containing {@code pos}, or null. */
    public static StructureStart workingCityAt(ServerLevel level, BlockPos pos) {
        Structure city = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(WORKING_CITY);
        if (city == null) {
            return null;
        }
        for (StructureStart start : level.structureManager().startsForStructure(SectionPos.of(pos), city)) {
            // NOT start.getBoundingBox(): Structure.adjustBoundingBox inflates it by 12 on every side for terrain
            // adaptation, which would make the crime zone overflow the city. The lot pieces are the real extent.
            for (var piece : start.getPieces()) {
                BoundingBox b = piece.getBoundingBox();
                if (pos.getX() >= b.minX() && pos.getX() <= b.maxX() && pos.getZ() >= b.minZ() && pos.getZ() <= b.maxZ()
                        && pos.getY() >= b.minY() - BELOW && pos.getY() <= b.maxY()) {
                    org.academycraft.academycraft.contract.CityDirectory.remember(level,
                            org.academycraft.academycraft.worldgen.CityKind.WORKING, start);
                    return start;
                }
            }
        }
        return null;
    }

    public static boolean inWorkingCity(ServerLevel level, BlockPos pos) {
        return workingCityAt(level, pos) != null;
    }

    /** Stable id of a city (its start chunk), for per-city good reputation. */
    public static long cityId(StructureStart start) {
        return start.getChunkPos().toLong();
    }

    private CityZones() {
    }
}
