package org.academycraft.academycraft.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

/**
 * A whole Academy City district as ONE structure: a square grid of {@link CityLotPiece}s (32x32 lots, each a
 * road corner + sidewalk + one building/park/turbine) around the start chunk, plus closing road strips on the
 * east/south edge.
 * <p>
 * Size limit: structure starts are only referenced from chunks within 8 chunks of the start chunk
 * ({@code ChunkGenerator.createReferences}), so pieces must stay inside that: radius 3 lots = 6 chunks each
 * way + the 5-block closing road, OK.
 * <p>
 * The whole city sits on one flat level ({@code cityY}): the median of a 5x5 terrain sample; too-hilly or
 * underwater spots are rejected (the urban biome replaces plains, so this rarely triggers).
 */
public class CityStructure extends Structure {

    public static final int LOT = 32;
    public static final int MAX_RADIUS = 3;

    public static final MapCodec<CityStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            settingsCodec(i),
            CityKind.CODEC.fieldOf("kind").forGetter(s -> s.kind),
            Codec.intRange(1, MAX_RADIUS).fieldOf("radius").forGetter(s -> s.radius)
    ).apply(i, CityStructure::new));

    private final CityKind kind;
    private final int radius;

    public CityStructure(StructureSettings settings, CityKind kind, int radius) {
        super(settings);
        this.kind = kind;
        this.radius = radius;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        ChunkPos cp = ctx.chunkPos();
        int ox = cp.getMinBlockX(), oz = cp.getMinBlockZ();
        int half = radius * LOT;
        int[] heights = new int[25];
        int n = 0;
        for (int a = 0; a < 5; a++) {
            for (int b = 0; b < 5; b++) {
                int x = ox - half + a * half / 2, z = oz - half + b * half / 2;
                heights[n++] = ctx.chunkGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG,
                        ctx.heightAccessor(), ctx.randomState());
            }
        }
        Arrays.sort(heights);
        int cityY = heights[12] + 1;
        int sea = ctx.chunkGenerator().getSeaLevel();
        if (cityY <= sea || heights[20] - heights[4] > 14) {
            com.mojang.logging.LogUtils.getLogger().debug("City {} rejected at {}: y={} sea={} spread={}",
                    kind.getSerializedName(), cp, cityY, sea, heights[20] - heights[4]);
            return Optional.empty();
        }
        com.mojang.logging.LogUtils.getLogger().debug("City {} start at chunk {} (block {} {} {})",
                kind.getSerializedName(), cp, ox, cityY, oz);
        long seed = ctx.seed() ^ (cp.toLong() * 0x9E3779B97F4A7C15L);
        return Optional.of(new GenerationStub(new BlockPos(ox, cityY, oz),
                builder -> addPieces(builder, ox, oz, cityY, seed)));
    }

    private void addPieces(StructurePiecesBuilder builder, int ox, int oz, int cityY, long seed) {
        // Runs exactly once per city start actually created (worldgen thread): register it for Contract missions.
        org.academycraft.academycraft.contract.CityDirectory.discovered(kind, new net.minecraft.world.level.ChunkPos(ox >> 4, oz >> 4));
        if (kind == CityKind.WORKING) {
            // The Reformatory lot is on the western edge (lot -radius,0): origin = its road corner at street level.
            org.academycraft.academycraft.contract.CityDirectory.discoveredReformatory(new BlockPos(ox - radius * LOT, cityY, oz));
        }
        if (kind == CityKind.SEMI_RUIN) {
            // The Dark Side broker's hideout (lot -radius,-radius): its door is the invitation's destination.
            org.academycraft.academycraft.contract.CityDirectory.discoveredHideout(CityLotPiece.hideoutDoor(radius, ox, oz, cityY));
        }
        // Lot (0,0) first: StructureStart uses the first piece's box for its reference point.
        builder.addPiece(new CityLotPiece(kind, 0, 0, radius, ox, oz, cityY, seed));
        for (int i = -radius; i <= radius; i++) {
            for (int j = -radius; j <= radius; j++) {
                if (i != 0 || j != 0) {
                    builder.addPiece(new CityLotPiece(kind, i, j, radius, ox, oz, cityY, seed));
                }
            }
        }
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.CITY.get();
    }
}
