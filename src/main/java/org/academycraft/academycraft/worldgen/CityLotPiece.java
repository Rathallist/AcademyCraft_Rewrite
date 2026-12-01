package org.academycraft.academycraft.worldgen;

import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import org.academycraft.academycraft.block.ModBlocks;
import org.academycraft.academycraft.entity.ModEntityTypes;
import org.academycraft.academycraft.entity.robot.SentryTurretEntity;

/**
 * One 32x32 city lot, procedurally built in code (user decision: procedural, pieces swappable later).
 * <pre>
 *   lz 0..4   road (east-west), lx 0..4 road (north-south)  -> every lot owns the road corner on its NW
 *   ring 5..6 / 30..31 sidewalk, 7..29 lot interior (building footprint / park / turbine)
 * </pre>
 * Lots with i == radius or j == radius are "closers": only the road strip that closes the grid's E/S edge.
 * <p>
 * Determinism: a piece is post-processed once per chunk it overlaps (each call may only write inside that
 * chunk's {@code box}), so every decision comes from {@link #plan()} (seeded per lot, drawn in a fixed order)
 * or from position hashes ({@link #hash}) -- never from the per-chunk {@code RandomSource} (only used for
 * chest loot seeds and spawner setup, which are per-block anyway).
 */
public class CityLotPiece extends StructurePiece {

    private static final int FH = 4;
    /** Endymion-style tower (working-city center): flared glass body height, and spire top above street level. */
    private static final int ENDYMION_BODY = 150, ENDYMION_TOP = 200, ENDYMION_BASE_R = 20;          // floor height: slab + 3 air
    private static final int ROAD = 5, WALK = 2, IN0 = ROAD + WALK, IN1 = CityStructure.LOT - 1 - WALK; // 7..29

    enum Use { ROAD_ONLY, BUILDING, PARK, TURBINE, CIVIC, BOSS_PLAZA, REFORMATORY }

    private final CityKind kind;
    private final int i, j, radius, ox, oz, cityY;
    private final long seed;

    // ---- plan (derived, not saved) ----
    private Use use;
    private int bx0, bz0, bx1, bz1, floors, keptFloors, style, roofType;
    private boolean intactRoof;
    /** School lab lot: own look (white concrete, window bands, yard, rooftop fence, clock). */
    private boolean school;
    private boolean hospital;
    /** Semi-ruin Dark Side hideout (lot -radius,-radius): an intact, sealed building -- no decay, robots or turrets. */
    private boolean hideout;

    public CityLotPiece(CityKind kind, int i, int j, int radius, int ox, int oz, int cityY, long seed) {
        super(ModStructures.CITY_LOT.get(), 0, box(i, j, radius, ox, oz, cityY));
        this.kind = kind;
        this.i = i;
        this.j = j;
        this.radius = radius;
        this.ox = ox;
        this.oz = oz;
        this.cityY = cityY;
        this.seed = seed;
        plan();
    }

    public CityLotPiece(CompoundTag tag) {
        super(ModStructures.CITY_LOT.get(), tag);
        this.kind = CityKind.values()[Mth.clamp(tag.getByte("Kind"), 0, CityKind.values().length - 1)];
        this.i = tag.getInt("I");
        this.j = tag.getInt("J");
        this.radius = tag.getInt("R");
        this.ox = tag.getInt("OX");
        this.oz = tag.getInt("OZ");
        this.cityY = tag.getInt("Y");
        this.seed = tag.getLong("Seed");
        plan();
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putByte("Kind", (byte) kind.ordinal());
        tag.putInt("I", i);
        tag.putInt("J", j);
        tag.putInt("R", radius);
        tag.putInt("OX", ox);
        tag.putInt("OZ", oz);
        tag.putInt("Y", cityY);
        tag.putLong("Seed", seed);
    }

    public CityKind kind() {
        return kind;
    }

    public int cityY() {
        return cityY;
    }

    /**
     * The school (lot 1,0) / institute (lot 0,1) this lab lot is, or null: picked per city from its seed, and the
     * city always offers at least one rank-D option so a newcomer can join somewhere.
     */
    public org.academycraft.academycraft.contract.Affiliation labAffiliation() {
        if (!isLabLot()) {
            return null;
        }
        long h = seed * 0x9E3779B97F4A7C15L;
        h ^= h >>> 29;
        org.academycraft.academycraft.contract.Affiliation[] schools = {
                org.academycraft.academycraft.contract.Affiliation.NAGATENJOUKI,
                org.academycraft.academycraft.contract.Affiliation.KIRIGAOKA,
                org.academycraft.academycraft.contract.Affiliation.TOKIWADAI};
        org.academycraft.academycraft.contract.Affiliation[] institutes = {
                org.academycraft.academycraft.contract.Affiliation.ROBOTICS_LAB,
                org.academycraft.academycraft.contract.Affiliation.BIOTECH_CENTER,
                org.academycraft.academycraft.contract.Affiliation.ABILITY_INSTITUTE};
        var sc = schools[(int) Math.floorMod(h, 3L)];
        if (Math.floorMod(h >>> 16, 4L) == 0) {
            sc = org.academycraft.academycraft.contract.Affiliation.SPORTS_ACADEMY; // its yard already has the running track
        }
        var in = institutes[(int) Math.floorMod(h >>> 8, 3L)];
        if (sc.minRank != org.academycraft.academycraft.contract.Rank.D && in.minRank != org.academycraft.academycraft.contract.Rank.D) {
            in = org.academycraft.academycraft.contract.Affiliation.ROBOTICS_LAB;
        }
        return i == 1 ? sc : in;
    }

    public boolean isReformatoryLot() {
        return use == Use.REFORMATORY;
    }

    /** Where to walk to: a building's front door, the Reformatory gate, else the lot centre (street level). */
    public BlockPos entrance() {
        if (use == Use.BUILDING) {
            return new BlockPos((bx0 + bx1) / 2, cityY, bz0 - 1);
        }
        if (use == Use.REFORMATORY) {
            return new BlockPos(lx0() + (org.academycraft.academycraft.city.Reformatory.GATE_X0
                    + org.academycraft.academycraft.city.Reformatory.GATE_X1) / 2, cityY,
                    lz0() + org.academycraft.academycraft.city.Reformatory.WALL_MIN - 1);
        }
        return new BlockPos(lx0() + CityStructure.LOT / 2, cityY, lz0() + CityStructure.LOT / 2);
    }

    /** Working cities: the Endymion tower stands on a 2x2-lot superblock (lots -1..0 x -1..0, inner roads removed). */
    private boolean isCivicLot() {
        return kind == CityKind.WORKING && radius >= 2 && (i == 0 || i == -1) && (j == 0 || j == -1);
    }

    private static BoundingBox box(int i, int j, int radius, int ox, int oz, int cityY) {
        int x0 = ox + i * CityStructure.LOT, z0 = oz + j * CityStructure.LOT;
        int x1 = x0 + (i == radius ? ROAD : CityStructure.LOT) - 1;
        int z1 = z0 + (j == radius ? ROAD : CityStructure.LOT) - 1;
        // minY = street level: beard_thin terrain adaptation fills terrain up to it and clears above.
        int top = (i == 0 || i == -1) && (j == 0 || j == -1) ? ENDYMION_TOP : 96; // Endymion superblock
        return new BoundingBox(x0, cityY, z0, x1, cityY + top, z1);
    }

    private int lx0() {
        return ox + i * CityStructure.LOT;
    }

    private int lz0() {
        return oz + j * CityStructure.LOT;
    }

    // =====================================================================================================
    // Plan
    // =====================================================================================================

    private void plan() {
        RandomSource r = RandomSource.create(seed ^ (i * 341873128712L + j * 132897987541L));
        if (i == radius || j == radius) {
            use = Use.ROAD_ONLY;
            return;
        }
        double d = Math.max(Math.abs(i + 0.5), Math.abs(j + 0.5)) / radius; // ~0.17 center .. 0.83 edge
        if (isCivicLot()) {
            use = Use.CIVIC;
        } else if (isLabLot()) {
            use = Use.BUILDING; // school (1,0) / institute (0,1): ground-floor Power Curriculum lab
        } else if (isStoreLot()) {
            use = Use.BUILDING; // convenience store: ground-floor shop with a clerk (Phase 5b)
        } else if (isHospitalLot()) {
            use = Use.BUILDING; // hospital: surgeon (own implants only) + wards (2026-11-15)
        } else if (isJudgmentLot()) {
            use = Use.BUILDING; // Judgment branch office: members' counter (Phase 6b)
        } else if (i == -radius && j == 0 && kind == CityKind.WORKING) {
            use = Use.REFORMATORY; // on the city's western edge; CityStructure registers its origin for arrests
        } else if (isHideoutLot()) {
            use = Use.BUILDING; // Dark Side broker's hideout (2026-11-15)
        } else if (i == 0 && j == 0 && kind == CityKind.SEMI_RUIN) {
            use = Use.BOSS_PLAZA;
        } else {
            float roll = r.nextFloat();
            use = roll < 0.12f ? Use.PARK : roll < 0.18f ? Use.TURBINE : Use.BUILDING;
        }
        // Building parameters drawn for every lot (fixed draw order keeps all lots deterministic).
        int maxF = Math.round(3 + 15 * (float) (1 - d) * (kind == CityKind.WORKING ? 1f : 0.8f));
        int minF = Math.max(2, maxF / 3);
        floors = minF + r.nextInt(Math.max(1, maxF - minF + 1));
        int size = floors >= 8 ? 13 + r.nextInt(5) * 2 : 15 + r.nextInt(5) * 2;   // odd, 13..23
        int sizeZ = floors >= 8 ? size : Math.min(23, size + (r.nextInt(3) - 1) * 4);
        int cx = (IN0 + IN1) / 2, cz = (IN0 + IN1) / 2;
        bx0 = lx0() + cx - size / 2;
        bx1 = bx0 + size - 1;
        bz0 = lz0() + cz - sizeZ / 2;
        bz1 = bz0 + sizeZ - 1;
        style = r.nextInt(4);
        roofType = r.nextInt(4);
        float cut = r.nextFloat();
        switch (kind) {
            case RUIN -> keptFloors = Math.max(1, Math.round(floors * (0.15f + 0.45f * cut)));
            case SEMI_RUIN -> keptFloors = cut < 0.55f ? floors : Math.max(1, Math.round(floors * (0.5f + 0.4f * cut)));
            default -> keptFloors = floors;
        }
        intactRoof = keptFloors == floors;
        if (use == Use.CIVIC) {
            bx0 = lx0() + cx - 9;
            bx1 = bx0 + 18;
            bz0 = lz0() + cz - 9;
            bz1 = bz0 + 18;
            floors = keptFloors = 3;
            intactRoof = true;
        }
        // Lab lots: fixed footprints (a school with its yard in front / a glass institute), lobby + development room.
        school = isLabLot() && i == 1;
        if (isLabLot()) {
            bx0 = lx0() + IN0;
            bx1 = lx0() + IN1;
            if (school) {
                bz1 = lz0() + IN1;
                bz0 = bz1 - 12;
                floors = keptFloors = 4;
                style = 1;
                roofType = 0;
            } else {
                bz0 = lz0() + IN0 + 2;
                bz1 = bz0 + 18;
                floors = keptFloors = 7;
                style = 0;
                roofType = 1;
            }
            intactRoof = true;
        }
        hospital = isHospitalLot();
        hideout = isHideoutLot();
        if (hideout) {
            bx0 = lx0() + HIDEOUT_X0;
            bx1 = bx0 + 14;
            bz0 = lz0() + HIDEOUT_Z0;
            bz1 = bz0 + 12;
            floors = keptFloors = 2;
            style = 0;
            roofType = 0;
            intactRoof = true;
        }
        if (hospital) {
            bx0 = lx0() + IN0 + 1;
            bx1 = bx0 + 20;
            bz0 = lz0() + IN0 + 1;
            bz1 = bz0 + 16;
            floors = keptFloors = 4;
            style = 3; // small windows: patients' privacy
            roofType = 0;
            intactRoof = true;
        }
        if (isJudgmentLot()) {
            bx0 = lx0() + IN0 + 3;
            bx1 = bx0 + 14;
            bz0 = lz0() + IN0 + 4;
            bz1 = bz0 + 12;
            floors = keptFloors = 3;
            style = 0;
            roofType = 0;
            intactRoof = true;
        }
        if (isStoreLot()) {
            bx0 = lx0() + IN0 + 2;
            bx1 = bx0 + 16;
            bz0 = lz0() + IN0 + 3;
            bz1 = bz0 + 12;
            floors = keptFloors = 3;
            style = 2;
            roofType = 0;
            intactRoof = true;
        }
    }

    // =====================================================================================================
    // Post-process (per chunk)
    // =====================================================================================================

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                            RandomSource random, BoundingBox box, net.minecraft.world.level.ChunkPos chunkPos, BlockPos pivot) {
        ground(level, box);
        switch (use) {
            case BUILDING -> {
                building(level, box, random);
                if (isLabLot()) {
                    lab(level, box);
                }
                if (isStoreLot()) {
                    store(level, box);
                }
                if (hospital) {
                    hospitalGround(level, box);
                }
                if (isJudgmentLot()) {
                    judgmentOffice(level, box);
                }
                if (hideout) {
                    hideout(level, box);
                } else {
                    lotPopulation(level, box); // no robots patrol the hideout's lot
                }
            }
            case PARK -> {
                park(level, box);
                lotPopulation(level, box);
            }
            case TURBINE -> {
                turbine(level, box);
                lotPopulation(level, box);
            }
            case CIVIC -> civic(level, box);
            case REFORMATORY -> {
                reformatory(level, box);
                // Name sign on the outer wall, left of the gate.
                int sx = lx0() + org.academycraft.academycraft.city.Reformatory.GATE_X0 - 2;
                int sz = lz0() + org.academycraft.academycraft.city.Reformatory.WALL_MIN - 1;
                wallSign(level, box, sx, cityY + 2, sz, Direction.NORTH, net.minecraft.world.item.DyeColor.ORANGE, Component.empty(),
                        Component.translatable("sign.academycraft.reformatory.1"), Component.translatable("sign.academycraft.reformatory.2"),
                        Component.empty());
            }
            case BOSS_PLAZA -> bossPlaza(level, box, random);
            default -> {
            }
        }
    }

    // ---- block helpers ----------------------------------------------------------------------------------

    private final BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();

    private void set(WorldGenLevel level, BoundingBox box, int x, int y, int z, BlockState state) {
        if (box.isInside(x, y, z)) {
            level.setBlock(mpos.set(x, y, z), state, 2);
        }
    }

    private BlockState get(WorldGenLevel level, int x, int y, int z) {
        return level.getBlockState(mpos.set(x, y, z));
    }

    /** Deterministic [0,1) noise per position + salt. */
    private double hash(int x, int y, int z, int salt) {
        long h = seed + salt * 0x632BE59BD9B4E019L + (i * 7919L + j) * 0x5851F42D4C957F2DL; // per lot
        h ^= x * 0x9E3779B97F4A7C15L;
        h = Long.rotateLeft(h, 23) ^ (y * 0xC2B2AE3D27D4EB4FL);
        h = Long.rotateLeft(h, 29) ^ (z * 0x165667B19E3779F9L);
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        return (h >>> 11) * 0x1.0p-53;
    }

    private static BlockState s(net.minecraft.world.level.block.Block b) {
        return b.defaultBlockState();
    }

    private static BlockState s(net.neoforged.neoforge.registries.DeferredBlock<?> b) {
        return b.get().defaultBlockState();
    }

    /** Steel I-beam along {@code axis} (modern styles' structural frame). */
    private static BlockState beam(Direction.Axis axis) {
        return s(ModBlocks.STEEL_BEAM).setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, axis);
    }

    private boolean ruin() {
        return kind == CityKind.RUIN;
    }

    private boolean semi() {
        return kind == CityKind.SEMI_RUIN;
    }

    // ---- ground: clear terrain, foundation, roads, sidewalks, lot surface -------------------------------

    private void ground(WorldGenLevel level, BoundingBox box) {
        BoundingBox lot = getBoundingBox();
        for (int x = Math.max(lot.minX(), box.minX()); x <= Math.min(lot.maxX(), box.maxX()); x++) {
            for (int z = Math.max(lot.minZ(), box.minZ()); z <= Math.min(lot.maxZ(), box.maxZ()); z++) {
                int lx = x - lx0(), lz = z - lz0();
                boolean road = (lx < ROAD && !(use == Use.CIVIC && i == 0)) || (lz < ROAD && !(use == Use.CIVIC && j == 0));
                if (use == Use.ROAD_ONLY) {
                    // Closing strip: only the bit of road that continues the grid edge.
                    boolean keep = (i == radius && lx < ROAD && (j < radius || lz < ROAD))
                            || (j == radius && lz < ROAD && (i < radius || lx < ROAD));
                    if (!keep) {
                        continue;
                    }
                }
                // Clear terrain/trees above street level -- all of it (a 40-block cap left floating hill tops).
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                for (int y = cityY; y <= top; y++) {
                    if (!get(level, x, y, z).isAir()) {
                        set(level, box, x, y, z, s(Blocks.AIR));
                    }
                }
                // Foundation down to solid ground.
                for (int y = cityY - 2; y > cityY - 14; y--) {
                    BlockState b = get(level, x, y, z);
                    if (!b.isAir() && b.getFluidState().isEmpty() && !b.canBeReplaced()) {
                        break;
                    }
                    set(level, box, x, y, z, s(y > cityY - 4 ? Blocks.DIRT : Blocks.STONE));
                }
                set(level, box, x, cityY - 1, z, road ? roadBlock(x, z, lx, lz) : lx <= IN0 - 1 || lz <= IN0 - 1
                        || lx > IN1 || lz > IN1 ? sidewalk(x, z) : lotSurface(x, z));
                if (!road && lx >= IN0 && lz >= IN0 && lx <= IN1 && lz <= IN1 && use != Use.CIVIC && use != Use.BOSS_PLAZA) {
                    decorateGround(level, box, x, z);
                } else if (road && ruin() && hash(x, 0, z, 7) < 0.3 && box.isInside(x, cityY - 1, z)
                        && get(level, x, cityY - 1, z).is(net.minecraft.tags.BlockTags.DIRT)) {
                    // Weeds only where the road has rotted back to dirt.
                    set(level, box, x, cityY, z, s(Blocks.SHORT_GRASS));
                }
            }
        }
        if (use != Use.ROAD_ONLY) {
            streetLamps(level, box);
        }
    }

    /**
     * The block this lot puts at street level (cityY - 1) in column (x, z) -- same rules as ground() / building() --
     * or null when the lot doesn't touch that column. Used to repair features spilled in from a neighbour chunk
     * after the city was built (lava lakes: CityVegetationSweep).
     */
    @javax.annotation.Nullable
    public BlockState expectedSurface(int x, int z) {
        BoundingBox lot = getBoundingBox();
        if (x < lot.minX() || x > lot.maxX() || z < lot.minZ() || z > lot.maxZ()) {
            return null;
        }
        int lx = x - lx0(), lz = z - lz0();
        boolean road = (lx < ROAD && !(use == Use.CIVIC && i == 0)) || (lz < ROAD && !(use == Use.CIVIC && j == 0));
        if (use == Use.ROAD_ONLY) {
            boolean keep = (i == radius && lx < ROAD && (j < radius || lz < ROAD)) || (j == radius && lz < ROAD && (i < radius || lx < ROAD));
            if (!keep) {
                return null;
            }
        }
        if (use == Use.BUILDING && x >= bx0 && x <= bx1 && z >= bz0 && z <= bz1) {
            return floorBlock();
        }
        return road ? roadBlock(x, z, lx, lz) : lx <= IN0 - 1 || lz <= IN0 - 1 || lx > IN1 || lz > IN1 ? sidewalk(x, z) : lotSurface(x, z);
    }

    private BlockState roadBlock(int x, int z, int lx, int lz) {
        double h = hash(x, 0, z, 1);
        if (ruin()) {
            return h < 0.25 ? s(Blocks.GRAVEL) : h < 0.45 ? s(Blocks.COARSE_DIRT) : h < 0.6 ? s(Blocks.GRASS_BLOCK)
                    : h < 0.7 ? s(Blocks.COBBLESTONE) : s(ModBlocks.ASPHALT);
        }
        if (semi() && h < 0.15) {
            return h < 0.06 ? s(Blocks.GRAVEL) : s(ModBlocks.CRACKED_CITY_CONCRETE);
        }
        boolean intersection = lx < ROAD && lz < ROAD;
        boolean marking = !intersection && ((lx == 2 && lz >= ROAD && lz % 4 < 2) || (lz == 2 && lx >= ROAD && lx % 4 < 2));
        // Zebra crossings right after each intersection.
        boolean zebra = (lx < ROAD && lz >= ROAD && lz <= ROAD + 2 && lx % 2 == 0)
                || (lz < ROAD && lx >= ROAD && lx <= ROAD + 2 && lz % 2 == 0);
        if ((marking || zebra) && !(semi() && h < 0.4)) {
            return s(ModBlocks.ROAD_PAINT);
        }
        return s(ModBlocks.ASPHALT);
    }

    private BlockState sidewalk(int x, int z) {
        double h = hash(x, 0, z, 2);
        if (ruin()) {
            return h < 0.3 ? s(ModBlocks.MOSSY_CITY_CONCRETE) : h < 0.5 ? s(Blocks.GRAVEL) : s(ModBlocks.CRACKED_CITY_CONCRETE);
        }
        if (semi() && h < 0.2) {
            return s(ModBlocks.CRACKED_CITY_CONCRETE);
        }
        return s(ModBlocks.SIDEWALK_TILES);
    }

    private BlockState lotSurface(int x, int z) {
        double h = hash(x, 0, z, 3);
        if (ruin()) {
            return h < 0.3 ? s(Blocks.COARSE_DIRT) : h < 0.4 ? s(Blocks.MOSS_BLOCK) : s(Blocks.GRASS_BLOCK);
        }
        if (semi() && h < 0.2) {
            return s(Blocks.COARSE_DIRT);
        }
        return s(Blocks.GRASS_BLOCK);
    }

    private void decorateGround(WorldGenLevel level, BoundingBox box, int x, int z) {
        double h = hash(x, 1, z, 4);
        if (ruin()) {
            if (h < 0.25) {
                set(level, box, x, cityY, z, s(Blocks.SHORT_GRASS));
            } else if (h < 0.3) {
                set(level, box, x, cityY, z, s(Blocks.MOSS_CARPET));
            }
        } else if (h < 0.06) {
            set(level, box, x, cityY, z, s(Blocks.SHORT_GRASS));
        }
    }

    private void streetLamps(WorldGenLevel level, BoundingBox box) {
        if (ruin()) {
            return;
        }
        // {local x, local z, arm direction (toward the road)}
        Object[][] spots = {{ROAD, 9, Direction.WEST}, {ROAD, 23, Direction.WEST}, {9, ROAD, Direction.NORTH}, {23, ROAD, Direction.NORTH}};
        for (Object[] sp : spots) {
            if (use == Use.CIVIC && ((sp[2] == Direction.WEST && i == 0) || (sp[2] == Direction.NORTH && j == 0))) {
                continue; // that road was removed (Endymion superblock)
            }
            int x = lx0() + (int) sp[0], z = lz0() + (int) sp[1];
            boolean broken = semi() && hash(x, 2, z, 5) < 0.4;
            int poleH = broken ? 1 + (int) (hash(x, 3, z, 6) * 2) : 4;
            for (int y = 0; y < poleH; y++) {
                set(level, box, x, cityY + y, z, s(ModBlocks.STREET_LAMP_POST)
                        .setValue(org.academycraft.academycraft.block.StreetLampPostBlock.BASE, y == 0));
            }
            if (!broken) {
                set(level, box, x, cityY + poleH, z, s(ModBlocks.STREET_LAMP)
                        .setValue(org.academycraft.academycraft.block.StreetLampBlock.FACING, (Direction) sp[2]));
            }
        }
    }

    // ---- buildings ------------------------------------------------------------------------------------

    /** Modern styles (glass tower, office) are steel-framed; the others are plain concrete. */
    private boolean steelFrame() {
        return style <= 1;
    }

    /** Horizontal frame (floor belts, parapet) running along a wall parallel to {@code axis}. */
    private BlockState frame(Direction.Axis axis) {
        if (school || hospital) {
            return s(ModBlocks.CONCRETE_PANEL);
        }
        return steelFrame() ? beam(axis) : style == 2 ? s(ModBlocks.CITY_CONCRETE_GREY) : s(ModBlocks.CITY_CONCRETE);
    }

    /** Vertical frame (corners, pillar columns). */
    private BlockState pillar() {
        if (hospital) {
            return s(Blocks.WHITE_CONCRETE);
        }
        if (school) {
            return s(ModBlocks.CITY_CONCRETE);
        }
        return steelFrame() ? beam(Direction.Axis.Y) : s(ModBlocks.CITY_CONCRETE_GREY);
    }

    private BlockState wall() {
        if (hospital) {
            return s(Blocks.WHITE_CONCRETE);
        }
        if (school) {
            return s(ModBlocks.CITY_CONCRETE);
        }
        return switch (style) {
            case 0 -> s(ModBlocks.CITY_CONCRETE);
            case 1 -> s(ModBlocks.CITY_CONCRETE_GREY);
            case 2 -> s(ModBlocks.CONCRETE_PANEL);
            default -> s(ModBlocks.CITY_CONCRETE);
        };
    }

    private BlockState glass() {
        return s(ModBlocks.WINDOW_GLASS);
    }

    private BlockState floorBlock() {
        if (school) {
            return s(ModBlocks.CITY_CONCRETE_GREY);
        }
        return steelFrame() ? s(ModBlocks.STEEL_FLOOR_PLATE) : s(ModBlocks.CITY_CONCRETE_GREY);
    }

    /** Facade pattern: u = position along the wall, lvl = height inside the floor (1..3; 0 = slab). */
    private boolean isWindow(int u, int len, int lvl) {
        if (u == 0 || u == len - 1) {
            return false;
        }
        return switch (style) {
            case 0 -> true;                                // curtain wall
            case 1 -> lvl <= 2 && u % 4 != 0;              // horizontal bands
            case 2 -> u % 3 == 1;                          // vertical strips
            default -> lvl == 2 && u % 3 != 0;             // dorm: small windows
        };
    }

    private BlockState decayWall(int x, int y, int z, BlockState state, boolean glassBlock) {
        if (kind == CityKind.WORKING || hideout) {
            return state;
        }
        double h = hash(x, y, z, 10);
        if (glassBlock) {
            return h < (ruin() ? 0.85 : 0.45) ? s(Blocks.AIR) : state;
        }
        if (h < (ruin() ? 0.12 : 0.04)) {
            return s(Blocks.AIR);
        }
        if (ruin() && state.is(ModBlocks.STEEL_BEAM.get())) {
            // Stripped structure: the frame shows as bare girder lattice.
            return h < 0.45 ? s(ModBlocks.STEEL_GIRDER) : state;
        }
        if (ruin() && h < 0.4) {
            double g = hash(x, y, z, 11);
            return g < 0.45 ? s(ModBlocks.CRACKED_CITY_CONCRETE) : g < 0.75 ? s(ModBlocks.MOSSY_CITY_CONCRETE) : s(Blocks.COBBLESTONE);
        }
        if (semi() && h < 0.15 && !state.is(ModBlocks.STEEL_BEAM.get())) {
            return s(ModBlocks.CRACKED_CITY_CONCRETE);
        }
        return state;
    }

    private int columnTop(int x, int z) {
        int top = cityY - 1 + keptFloors * FH;
        if (intactRoof) {
            return top + 1; // + parapet
        } else {
            // Jagged broken top.
            top += (int) (hash(x, 0, z, 12) * 4) - 2;
        }
        return top;
    }

    private void building(WorldGenLevel level, BoundingBox box, RandomSource random) {
        int roofY = cityY - 1 + floors * FH;
        int lenX = bx1 - bx0 + 1, lenZ = bz1 - bz0 + 1;
        int doorMid = (bx0 + bx1) / 2;
        BlockState floorBlock = floorBlock();
        for (int x = Math.max(bx0, box.minX()); x <= Math.min(bx1, box.maxX()); x++) {
            for (int z = Math.max(bz0, box.minZ()); z <= Math.min(bz1, box.maxZ()); z++) {
                boolean edgeX = x == bx0 || x == bx1, edgeZ = z == bz0 || z == bz1, edge = edgeX || edgeZ;
                boolean stairCol = stairColumn(x, z);
                boolean storageWall = x == bx1 && z == storageZ(); // backs the camera-watched storage alcove
                int top = Math.min(columnTop(x, z), roofY + 1);
                set(level, box, x, cityY - 1, z, floorBlock);
                for (int y = cityY; y <= top; y++) {
                    int rel = y - (cityY - 1);
                    int lvl = rel % FH;
                    BlockState st;
                    if (y == roofY + 1) {
                        st = edge ? (edgeX && edgeZ ? pillar() : frame(edgeZ ? Direction.Axis.X : Direction.Axis.Z)) : null; // parapet
                    } else if (stairCol && stairCell(x, y, z) != null) {
                        st = stairCell(x, y, z);
                    } else if (lvl == 0) {
                        if (edge) {
                            BlockState fr = edgeX && edgeZ ? pillar() : frame(edgeZ ? Direction.Axis.X : Direction.Axis.Z);
                            st = storageWall ? fr : decayWall(x, y, z, fr, false);
                        } else if (!ruin() && (x - bx0) % 5 == 2 && (z - bz0) % 5 == 2 && y < roofY
                                && (kind == CityKind.WORKING || hash(x, y, z, 14) < 0.3)) {
                            st = s(ModBlocks.LIGHT_PANEL);
                        } else {
                            st = (ruin() && hash(x, y, z, 13) < 0.15) || (semi() && !hideout && hash(x, y, z, 13) < 0.04)
                                    ? s(Blocks.AIR) : floorBlock;
                        }
                    } else if (edge) {
                        int u = edgeZ && !edgeX ? x - bx0 : z - bz0;
                        int len = edgeZ && !edgeX ? lenX : lenZ;
                        boolean corner = edgeX && edgeZ;
                        boolean door = z == bz0 && rel < FH && Math.abs(x - doorMid) <= 1 && lvl <= 2;
                        if (door) {
                            st = kind == CityKind.WORKING ? s(ModBlocks.GLASS_DOOR) : s(Blocks.AIR); // automatic sliding door
                        } else if (storageWall) {
                            st = pillar(); // never a window / never decays: the storage camera is mounted on it
                        } else if (kind == CityKind.WORKING && z == bz0 && Math.abs(x - doorMid) <= 1 && y == cityY + 2) {
                            st = wall(); // solid band above the door: the building's name sign hangs on it
                        } else if (school && z == bz0 && Math.abs(x - doorMid) <= 1 && y >= roofY - 3 && y < roofY) {
                            st = s(ModBlocks.CONCRETE_PANEL); // the school clock's backing
                        } else if (!corner && isWindow(u, len, lvl) && !(school && z == bz1)) {
                            st = decayWall(x, y, z, glass(), true);
                        } else {
                            st = decayWall(x, y, z, corner || u % 4 == 0 ? pillar() : wall(), false);
                        }
                    } else {
                        st = s(Blocks.AIR);
                    }
                    if (st != null) {
                        set(level, box, x, y, z, st);
                    }
                }
                if (intactRoof && !edge && !stairArea(x, z)) {
                    roofFeature(level, box, x, roofY + 1, z);
                }
            }
        }
        // Path from the north sidewalk to the door.
        for (int z = lz0() + IN0; z < bz0; z++) {
            for (int x = doorMid - 1; x <= doorMid + 1; x++) {
                set(level, box, x, cityY - 1, z, sidewalk(x, z));
                set(level, box, x, cityY, z, s(Blocks.AIR));
            }
        }
        if (!ruin()) {
            furnish(level, box);
        }
        if (!hideout) {
            buildingContents(level, box, random); // the hideout has no turrets / loot alcoves
        }
        if (ruin()) {
            rubble(level, box);
        }
        if (kind == CityKind.WORKING) {
            buildingSign(level, box, doorMid);
        }
        if (school) {
            schoolGrounds(level, box, doorMid, roofY);
        }
    }

    private static final String[] BUILDING_TYPES = {"dorm", "apartments", "offices", "labs"};

    /** Name sign above the front door: the school/institute name, else what the building is + its number. */
    private void buildingSign(WorldGenLevel level, BoundingBox box, int doorMid) {
        var aff = labAffiliation();
        if (aff != null) {
            String k = "sign.academycraft." + aff.name().toLowerCase(java.util.Locale.ROOT);
            wallSign(level, box, doorMid, cityY + 2, bz0 - 1, Direction.NORTH, net.minecraft.world.item.DyeColor.LIGHT_BLUE,
                    Component.empty(), Component.translatable(k + ".1"), Component.translatable(k + ".2"), Component.empty());
            return;
        }
        if (hospital) {
            wallSign(level, box, doorMid, cityY + 2, bz0 - 1, Direction.NORTH, net.minecraft.world.item.DyeColor.RED,
                    Component.empty(), Component.translatable("sign.academycraft.hospital.1"), Component.translatable("sign.academycraft.hospital.2"),
                    Component.empty());
            return;
        }
        if (isJudgmentLot()) {
            wallSign(level, box, doorMid, cityY + 2, bz0 - 1, Direction.NORTH, net.minecraft.world.item.DyeColor.GREEN,
                    Component.empty(), Component.translatable("sign.academycraft.judgment_office.1"),
                    Component.translatable("sign.academycraft.judgment_office.2"), Component.empty());
            return;
        }
        if (isStoreLot()) {
            wallSign(level, box, doorMid, cityY + 2, bz0 - 1, Direction.NORTH, net.minecraft.world.item.DyeColor.LIME,
                    Component.empty(), Component.translatable("sign.academycraft.store.1"), Component.translatable("sign.academycraft.store.2"),
                    Component.empty());
            return;
        }
        String type = BUILDING_TYPES[(int) (hash(0, 0, 0, 120) * BUILDING_TYPES.length)];
        int number = (i + radius) * (2 * radius + 1) + (j + radius) + 1;
        wallSign(level, box, doorMid, cityY + 2, bz0 - 1, Direction.NORTH, net.minecraft.world.item.DyeColor.WHITE,
                Component.empty(), Component.translatable("sign.academycraft.building." + type),
                Component.translatable("sign.academycraft.building.number", number), Component.empty());
    }

    /**
     * A glowing, waxed wall sign facing {@code facing}, its back against the block behind (which must be solid --
     * callers place it on planned solid wall cells). Text set only when the cell is in this chunk.
     */
    private void wallSign(WorldGenLevel level, BoundingBox box, int x, int y, int z, Direction facing,
                          net.minecraft.world.item.DyeColor color, Component... lines) {
        if (!box.isInside(x, y, z)) {
            return;
        }
        set(level, box, x, y, z, s(Blocks.DARK_OAK_WALL_SIGN).setValue(net.minecraft.world.level.block.WallSignBlock.FACING, facing));
        if (level.getBlockEntity(mpos.set(x, y, z)) instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign) {
            net.minecraft.world.level.block.entity.SignText text = new net.minecraft.world.level.block.entity.SignText();
            for (int k = 0; k < Math.min(4, lines.length); k++) {
                text = text.setMessage(k, lines[k]);
            }
            // Not setText()/setWaxed(): they push a block update through the BE's level, which is null in a
            // worldgen proto-chunk (crashed feature placement). Load the same data as saved NBT instead.
            var ops = level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
            CompoundTag tag = new CompoundTag();
            net.minecraft.world.level.block.entity.SignText.DIRECT_CODEC
                    .encodeStart(ops, text.setColor(color).setHasGlowingText(true))
                    .result().ifPresent(t -> tag.put("front_text", t));
            tag.putBoolean("is_waxed", true);
            sign.loadCustomOnly(tag, level.registryAccess());
        }
    }

    /** Iron bars with explicit connections (worldgen doesn't update shapes). */
    private static BlockState bars(boolean alongX, boolean alongZ) {
        return s(Blocks.IRON_BARS)
                .setValue(net.minecraft.world.level.block.IronBarsBlock.EAST, alongX)
                .setValue(net.minecraft.world.level.block.IronBarsBlock.WEST, alongX)
                .setValue(net.minecraft.world.level.block.IronBarsBlock.NORTH, alongZ)
                .setValue(net.minecraft.world.level.block.IronBarsBlock.SOUTH, alongZ);
    }

    /**
     * What makes the school read as a school: a fenced schoolyard with a running track between the street and the
     * building, a front gate with its nameplate, cherry trees, the rooftop safety fence, and a clock over the door.
     */
    private void schoolGrounds(WorldGenLevel level, BoundingBox box, int doorMid, int roofY) {
        int yardZ0 = lz0() + IN0, yardZ1 = bz0 - 1, x0 = lx0() + IN0, x1 = lx0() + IN1;
        for (int x = x0; x <= x1; x++) {
            for (int z = yardZ0; z <= yardZ1; z++) {
                boolean fenceRow = z == yardZ0, fenceCol = x == x0 || x == x1;
                boolean path = Math.abs(x - doorMid) <= 1;
                if (fenceRow && path) {
                    continue; // the gate opening
                }
                if (fenceRow && Math.abs(x - doorMid) == 2) {
                    for (int dy = 0; dy < 3; dy++) {
                        set(level, box, x, cityY + dy, z, s(ModBlocks.CITY_CONCRETE)); // gate pillars
                    }
                    continue;
                }
                if (fenceRow || fenceCol) {
                    BlockState b = bars(fenceRow, fenceCol);
                    set(level, box, x, cityY, z, b);
                    set(level, box, x, cityY + 1, z, b);
                    continue;
                }
                if (path) {
                    continue; // the sidewalk path to the door stays
                }
                boolean track = (x == x0 + 3 || x == x1 - 3) && z >= yardZ0 + 2 && z <= yardZ1 - 2
                        || (z == yardZ0 + 2 || z == yardZ1 - 2) && x >= x0 + 3 && x <= x1 - 3;
                set(level, box, x, cityY - 1, z, track ? s(Blocks.WHITE_CONCRETE) : s(Blocks.PACKED_MUD));
            }
        }
        wallSign(level, box, doorMid - 2, cityY + 1, yardZ0 - 1, Direction.NORTH, net.minecraft.world.item.DyeColor.WHITE,
                Component.empty(), Component.translatable("sign.academycraft." + labAffiliation().name().toLowerCase(java.util.Locale.ROOT) + ".1"),
                Component.translatable("sign.academycraft." + labAffiliation().name().toLowerCase(java.util.Locale.ROOT) + ".2"), Component.empty());
        BlockState cherryLog = s(Blocks.CHERRY_LOG);
        BlockState cherryLeaves = s(Blocks.CHERRY_LEAVES).setValue(LeavesBlock.PERSISTENT, true);
        int midZ = (yardZ0 + yardZ1) / 2;
        tree(level, box, x0 + 1, yardZ0 + 1, cherryLog, cherryLeaves);
        tree(level, box, x1 - 1, yardZ0 + 1, cherryLog, cherryLeaves);
        tree(level, box, x0 + 1, midZ + 2, cherryLog, cherryLeaves);
        tree(level, box, x1 - 1, midZ + 2, cherryLog, cherryLeaves);
        // Rooftop safety fence on the parapet.
        for (int x = bx0; x <= bx1; x++) {
            for (int z = bz0; z <= bz1; z++) {
                boolean ex = x == bx0 || x == bx1, ez = z == bz0 || z == bz1;
                if (ex || ez) {
                    BlockState b = bars(ez, ex);
                    set(level, box, x, roofY + 2, z, b);
                    set(level, box, x, roofY + 3, z, b);
                }
            }
        }
        // The clock over the entrance: the big animated wall clock on its concrete-panel backing.
        set(level, box, doorMid, roofY - 2, bz0 - 1, s(ModBlocks.WALL_CLOCK).setValue(org.academycraft.academycraft.block.WallClockBlock.FACING,
                Direction.NORTH));
    }

    // ---- stairwell: a 2-wide switchback in the north-west corner (x = bx0+1 / bx0+2, z = bz0+1 .. bz0+6) -------
    // Even storeys climb SOUTH along x = bx0+1 (steps at z = bz0+2..5, landing bz0+6), odd storeys climb NORTH along
    // x = bx0+2 (steps at z = bz0+5..2, landing bz0+1). FH = 4: FOUR steps per storey, the last one sitting in the
    // slab layer so its top is flush with the next floor (a 3-step run ended one full block short = forced jump).
    // Headroom: the slab is opened over the first three steps, so every step has 3 clear cells above it (the
    // player's box still overlaps the lower step while stepping up). The top storey's run opens onto the roof.

    private boolean stairColumn(int x, int z) {
        return (x == bx0 + 1 || x == bx0 + 2) && z >= bz0 + 2 && z <= bz0 + 5;
    }

    /** Stairwell incl. both landings: kept free of roof features (the top run exits onto the roof here). */
    private boolean stairArea(int x, int z) {
        return (x == bx0 + 1 || x == bx0 + 2) && z >= bz0 + 1 && z <= bz0 + 6;
    }

    /** The stairwell block at (x,y,z): a step, an opening (AIR), or null if this cell isn't part of a run. */
    private BlockState stairCell(int x, int y, int z) {
        int s = Math.floorDiv(y - cityY, FH), k = Math.floorMod(y - cityY, FH);
        if (s < 0 || s >= keptFloors) {
            return null;
        }
        boolean even = s % 2 == 0;
        if (x != (even ? bx0 + 1 : bx0 + 2)) {
            return null;
        }
        int zz = even ? z - (bz0 + 2) : (bz0 + 5) - z;
        if (zz == k) {
            return s(ModBlocks.CITY_CONCRETE_STAIRS).setValue(net.minecraft.world.level.block.StairBlock.FACING,
                    even ? Direction.SOUTH : Direction.NORTH);
        }
        return k == 3 && zz >= 0 && zz <= 2 ? s(Blocks.AIR) : null;
    }

    /** Z of the storage alcove on the east wall: a pillar position ((z - bz0) % 4 == 0), mid-depth. */
    private int storageZ() {
        return bz0 + 4 * Math.max(1, (bz1 - bz0) / 8);
    }

    private void roofFeature(WorldGenLevel level, BoundingBox box, int x, int y, int z) {
        int u = x - bx0, v = z - bz0;
        switch (roofType) {
            case 1 -> { // solar panels
                // Small array of real (ticking) Solar Generators: 2 rows x 4 = 8 per roof, fewer in semi-ruins.
                if (u >= 2 && u <= 5 && (v == 2 || v == 4) && !(semi() && hash(x, y, z, 22) < 0.5)) {
                    set(level, box, x, y, z, s(ModBlocks.SOLAR_GEN));
                }
            }
            case 2 -> { // rooftop garden: soil laid ON the structural roof slab (the ceiling below stays concrete/steel)
                set(level, box, x, y, z, s(Blocks.GRASS_BLOCK));
                if (hash(x, y, z, 20) < 0.12) {
                    set(level, box, x, y + 1, z, s(Blocks.OAK_LEAVES).setValue(LeavesBlock.PERSISTENT, true));
                } else if (hash(x, y, z, 21) < 0.2) {
                    set(level, box, x, y + 1, z, s(Blocks.SHORT_GRASS));
                }
            }
            case 3 -> { // HVAC boxes
                if (u % 6 >= 2 && u % 6 <= 3 && v % 6 >= 2 && v % 6 <= 3) {
                    set(level, box, x, y, z, s(Blocks.IRON_BLOCK));
                    set(level, box, x, y + 1, z, s(Blocks.IRON_BLOCK));
                }
            }
            default -> {
            }
        }
    }

    private void rubble(WorldGenLevel level, BoundingBox box) {
        for (int k = 0; k < 6; k++) {
            int x = lx0() + IN0 + (int) (hash(k, 0, 0, 30) * (IN1 - IN0));
            int z = lz0() + IN0 + (int) (hash(k, 0, 0, 31) * (IN1 - IN0));
            int h = 1 + (int) (hash(k, 0, 0, 32) * 2);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int hh = (dx == 0 && dz == 0) ? h : (hash(x + dx, 0, z + dz, 33) < 0.5 ? 1 : 0);
                    for (int y = 0; y < hh; y++) {
                        double g = hash(x + dx, y, z + dz, 34);
                        set(level, box, x + dx, cityY + y, z + dz, g < 0.4 ? s(ModBlocks.CRACKED_CITY_CONCRETE)
                                : g < 0.6 ? s(ModBlocks.STEEL_GIRDER) : g < 0.8 ? s(Blocks.COBBLESTONE) : s(Blocks.GRAVEL));
                    }
                }
            }
        }
        // Vines on the outside of the west wall.
        for (int z = bz0; z <= bz1; z++) {
            if (hash(bx0, 0, z, 35) < 0.35) {
                int len = 2 + (int) (hash(bx0, 1, z, 36) * 6);
                for (int y = cityY + len; y >= cityY + 1; y--) {
                    if (get(level, bx0, y, z).isSolid()) {
                        set(level, box, bx0 - 1, y, z, s(Blocks.VINE).setValue(VineBlock.EAST, true));
                    }
                }
            }
        }
    }

    /** Chests, spawners, traps and robots inside a building (per floor that still exists). */
    private void buildingContents(WorldGenLevel level, BoundingBox box, RandomSource random) {
        int innerW = bx1 - bx0 - 3, innerD = bz1 - bz0 - 3;
        for (int f = 0; f < keptFloors; f++) {
            int y = cityY + f * FH;
            // Storage alcove on every third floor, always at the same spot (east wall, mid-depth): a chest between two
            // pillars, and in working cities a camera right above it looking into the room -- looting it is filmed.
            // Ruins keep a chance (loot stays scarce there), at the same fixed spot.
            double chestChance = switch (kind) {
                case RUIN -> 0.6;
                case SEMI_RUIN -> 0.75;
                case WORKING -> 1.0;
            };
            if (f % 3 == 0 && !((isLabLot() || isStoreLot() || hospital) && f == 0) && hash(f, 0, 0, 40) < chestChance) {
                storageAlcove(level, box, random, y);
            }
            if (ruin() && f == 0 && hash(0, 0, 0, 44) < 0.4) {
                int x = bx0 + 2 + innerW / 2, z = bz0 + 2 + innerD / 2;
                EntityType<?> mob = switch ((int) (hash(0, 0, 0, 45) * 3)) {
                    case 0 -> EntityType.ZOMBIE;
                    case 1 -> EntityType.SKELETON;
                    default -> EntityType.SPIDER;
                };
                set(level, box, x, y, z, s(Blocks.SPAWNER));
                if (box.isInside(x, y, z) && level.getBlockEntity(mpos.set(x, y, z)) instanceof SpawnerBlockEntity sp) {
                    sp.setEntityId(mob, random);
                }
            }
            if (semi() && f < keptFloors) {
                // Turrets hidden in the walls (shulker-style), one or two per floor on some floors.
                if (hash(f, 0, 0, 46) < 0.5) {
                    int x = bx0 + 2 + (int) (hash(f, 1, 0, 47) * (innerW - 1));
                    mountTurret(level, box, x, y + 1, bz1 - 1, Direction.SOUTH);
                }
                if (hash(f, 0, 0, 48) < 0.3) {
                    int z = bz0 + 3 + (int) (hash(f, 1, 0, 49) * (innerD - 1));
                    mountTurret(level, box, bx1 - 1, y + 1, z, Direction.EAST);
                }
            }
        }
        int doorMid = (bx0 + bx1) / 2;
        if (kind == CityKind.WORKING) {
            // Surveillance: two cameras outside the entrance watching the street, one inside on ~half the floors.
            camera(level, box, doorMid - 3, cityY + 2, bz0 - 1, Direction.SOUTH);
            camera(level, box, doorMid + 3, cityY + 2, bz0 - 1, Direction.SOUTH);
            for (int f = 0; f < keptFloors; f++) {
                if (hash(f, 0, 0, 55) < 0.5) {
                    int x = bx0 + 3 + (int) (hash(f, 1, 0, 56) * Math.max(1, bx1 - bx0 - 5));
                    camera(level, box, x, cityY + f * FH + 2, bz1 - 1, Direction.SOUTH);
                }
            }
        }
        if (ruin() && hash(0, 0, 0, 50) < 0.3) {
            // Pressure-plate TNT trap just inside the door: the plate powers the floor, which primes the TNT.
            set(level, box, doorMid, cityY, bz0 + 1, s(Blocks.STONE_PRESSURE_PLATE));
            set(level, box, doorMid, cityY - 2, bz0 + 1, s(Blocks.TNT));
        }
        if (semi()) {
            spawnGuard(level, box, hash(0, 0, 0, 51) < 0.4, doorMid + 0.5, cityY, bz0 + 3.5);
        }
    }

    private void storageAlcove(WorldGenLevel level, BoundingBox box, RandomSource random, int y) {
        int x = bx1 - 1, zc = storageZ();
        for (int dy = 0; dy < FH - 1; dy++) {
            set(level, box, x, y + dy, zc - 1, pillar());
            set(level, box, x, y + dy, zc + 1, pillar());
        }
        chest(level, box, random, x, y, zc, Direction.WEST);
        if (kind == CityKind.WORKING) {
            plannedCamera(level, box, x, y + 2, zc, Direction.EAST); // wall behind (x = bx1) is always a pillar
        }
    }

    private void chest(WorldGenLevel level, BoundingBox box, RandomSource random, int x, int y, int z, Direction facing) {
        if (!box.isInside(x, y, z) || !get(level, x, y - 1, z).isSolid()) {
            return;
        }
        set(level, box, x, y, z, s(Blocks.CHEST).setValue(ChestBlock.FACING, facing));
        RandomizableContainer.setBlockEntityLootTable(level, random, new BlockPos(x, y, z), kind.chestLoot());
    }

    /** A security camera in the air cell (x,y,z), mounted on the solid wall toward {@code toWall}. */
    private void camera(WorldGenLevel level, BoundingBox box, int x, int y, int z, Direction toWall) {
        if (!box.isInside(x, y, z) || !get(level, x, y, z).isAir()
                || !get(level, x + toWall.getStepX(), y, z + toWall.getStepZ()).isSolid()) {
            return;
        }
        spawn(level, box, ModEntityTypes.SECURITY_CAMERA.get(), x + 0.5,
                y + org.academycraft.academycraft.entity.robot.SecurityCameraEntity.MOUNT_HEIGHT, z + 0.5, c -> c.mount(toWall));
    }

    private void mountTurret(WorldGenLevel level, BoundingBox box, int x, int y, int z, Direction toHost) {
        if (!get(level, x + toHost.getStepX(), y, z + toHost.getStepZ()).isSolid()) {
            return; // wall decayed here: no host
        }
        spawn(level, box, ModEntityTypes.SENTRY_TURRET.get(), x + 0.5, y, z + 0.5, t -> t.mountHidden(toHost));
    }

    // ---- parks / turbines / special lots --------------------------------------------------------------

    private void park(WorldGenLevel level, BoundingBox box) {
        int c = (IN0 + IN1) / 2;
        for (int lx = IN0; lx <= IN1; lx++) {
            for (int lz = IN0; lz <= IN1; lz++) {
                int x = lx0() + lx, z = lz0() + lz;
                boolean path = Math.abs(lx - c) <= 1 || Math.abs(lz - c) <= 1;
                int dc = Math.max(Math.abs(lx - c), Math.abs(lz - c));
                if (dc <= 3) {
                    // Fountain: ring + water (dry and grassy in ruins).
                    set(level, box, x, cityY, z, s(Blocks.AIR));
                    if (dc == 3) {
                        set(level, box, x, cityY - 1, z, s(ModBlocks.CITY_CONCRETE));
                        set(level, box, x, cityY, z, s(Blocks.SMOOTH_STONE_SLAB));
                    } else {
                        set(level, box, x, cityY - 2, z, s(ModBlocks.CITY_CONCRETE));
                        set(level, box, x, cityY - 1, z, ruin() ? s(Blocks.GRASS_BLOCK) : s(Blocks.WATER));
                    }
                } else if (path) {
                    set(level, box, x, cityY - 1, z, ruin() ? s(Blocks.GRAVEL) : s(ModBlocks.SIDEWALK_TILES));
                    set(level, box, x, cityY, z, s(Blocks.AIR));
                    if (!ruin() && (Math.abs(lx - c) == 2 || Math.abs(lz - c) == 2) && (lx + lz) % 7 == 0) {
                        Direction face = Math.abs(lx - c) == 2 ? (lx < c ? Direction.EAST : Direction.WEST)
                                : (lz < c ? Direction.SOUTH : Direction.NORTH);
                        set(level, box, x, cityY, z, s(Blocks.OAK_STAIRS).setValue(StairBlock.FACING, face.getOpposite()));
                    }
                }
            }
        }
        for (int k = 0; k < 7; k++) {
            int lx = IN0 + 1 + (int) (hash(k, 0, 0, 60) * (IN1 - IN0 - 2));
            int lz = IN0 + 1 + (int) (hash(k, 0, 0, 61) * (IN1 - IN0 - 2));
            if (Math.abs(lx - c) <= 3 || Math.abs(lz - c) <= 3) {
                continue;
            }
            tree(level, box, lx0() + lx, lz0() + lz, hash(k, 0, 0, 62) < 0.5);
        }
    }

    private void tree(WorldGenLevel level, BoundingBox box, int x, int z, boolean birch) {
        tree(level, box, x, z, s(birch ? Blocks.BIRCH_LOG : Blocks.OAK_LOG),
                s(birch ? Blocks.BIRCH_LEAVES : Blocks.OAK_LEAVES).setValue(LeavesBlock.PERSISTENT, true));
    }

    private void tree(WorldGenLevel level, BoundingBox box, int x, int z, BlockState log, BlockState leaves) {
        int h = 4 + (int) (hash(x, 0, z, 63) * 2);
        for (int dy = -2; dy <= 1; dy++) {
            int rr = dy >= 0 ? 1 : 2;
            for (int dx = -rr; dx <= rr; dx++) {
                for (int dz = -rr; dz <= rr; dz++) {
                    if (Math.abs(dx) == rr && Math.abs(dz) == rr && hash(x + dx, dy, z + dz, 64) < 0.6) {
                        continue;
                    }
                    set(level, box, x + dx, cityY + h + dy, z + dz, leaves);
                }
            }
        }
        for (int y = 0; y < h; y++) {
            set(level, box, x, cityY + y, z, log);
        }
    }

    /**
     * A real Wind Generator multiblock (base + part, pillar stack, main + 2 parts, fan): exactly what a player
     * would build, so it works (generates energy, spins) when complete. Working: complete with fan. Semi-ruin:
     * complete but the fan is gone. Ruin: only the base and a broken pillar stub.
     */
    private void turbine(WorldGenLevel level, BoundingBox box) {
        int c = (IN0 + IN1) / 2;
        int x = lx0() + c, z = lz0() + c;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                set(level, box, x + dx, cityY - 1, z + dz, s(ModBlocks.CITY_CONCRETE_GREY));
            }
        }
        BlockPos base = new BlockPos(x, cityY, z);
        set(level, box, x, cityY, z, s(ModBlocks.WINDGEN_BASE));
        setPart(level, box, base.above(), base);
        int pillars = ruin() ? 2 + (int) (hash(0, 0, 0, 70) * 5) : 32; // high: clears most rooftops (fan obstacle check) + better output
        for (int k = 0; k < pillars; k++) {
            set(level, box, x, cityY + 2 + k, z, s(ModBlocks.WINDGEN_PILLAR));
        }
        if (ruin()) {
            return;
        }
        BlockPos main = new BlockPos(x, cityY + 2 + pillars, z);
        // FACING SOUTH: parts on Z, fan mounted (and the obstacle check done) toward +Z.
        set(level, box, main.getX(), main.getY(), main.getZ(), s(ModBlocks.WINDGEN_MAIN)
                .setValue(org.academycraft.academycraft.block.WindGenMainBlock.FACING, Direction.SOUTH));
        setPart(level, box, main.north(), main);
        setPart(level, box, main.south(), main);
        if (kind == CityKind.WORKING && box.isInside(main)
                && level.getBlockEntity(main) instanceof org.academycraft.academycraft.block.entity.WindGenMainBlockEntity be) {
            be.getInventory().setStackInSlot(0, new net.minecraft.world.item.ItemStack(org.academycraft.academycraft.item.ModItems.WINDGEN_FAN.get()));
        }
    }

    private void setPart(WorldGenLevel level, BoundingBox box, BlockPos pos, BlockPos master) {
        if (!box.isInside(pos)) {
            return;
        }
        set(level, box, pos.getX(), pos.getY(), pos.getZ(), s(ModBlocks.WINDGEN_PART));
        if (level.getBlockEntity(pos) instanceof org.academycraft.academycraft.block.entity.WindGenPartBlockEntity part) {
            part.setMasterPos(master);
        }
    }

    /**
     * Working-city center (user ref Desktop/toaru/city/EndymionDay.webp): an Endymion-style tower -- a flared
     * glass body held by four curved white ribs that splay out at street level and converge upward, observation
     * decks inside (climb the ladder on the core), and a glowing core that continues as a thin spire far above
     * the skyline. The ground hall keeps a pedestal for the Phase 4 network terminal.
     */
    /** Interior decks every 10 blocks up to here; the spiral stair around the core climbs to it. */
    private static final int ENDYMION_STAIR_TOP = 70;

    private static double endymionRadius(int h) {
        double t = h / (double) ENDYMION_BODY;
        return 2.5 + (ENDYMION_BASE_R - 2.5) * Math.pow(1 - t, 2.4); // flared profile
    }

    /** Position (0..15) of a cell on the stair ring (Chebyshev distance 2 around the core), clockwise from NW. */
    private static int ringIndex(int dx, int dz) {
        if (dz == -2) {
            return dx + 2;
        }
        if (dx == 2) {
            return 4 + dz + 2;
        }
        if (dz == 2) {
            return 8 + 2 - dx;
        }
        return 12 + 2 - dz;
    }

    /**
     * The Endymion tower (working-city centre), now on a 2x2-lot superblock: a flared glass body (base radius
     * {@value #ENDYMION_BASE_R}) with four concrete ribs and four tall entrances, a glowing core continuing as a
     * spire, steel decks every 10 blocks reached by a spiral staircase wound around the core (no ladders), and a
     * ground-floor lobby with the information desk, the Network Terminal and the mission giver. Each of the four lots
     * draws its own quarter from the same global centre.
     */
    private void civic(WorldGenLevel level, BoundingBox box) {
        int gx = ox + 2, gz = oz + 2; // superblock centre (plaza spans ox-27 .. ox+31 on both axes)
        int spireTop = Math.min(cityY + ENDYMION_TOP, level.getMaxBuildHeight() - 2);
        int lot = CityStructure.LOT;
        int x0 = lx0() + (i == -1 ? ROAD : 0), z0 = lz0() + (j == -1 ? ROAD : 0);
        int x1 = lx0() + lot - 1, z1 = lz0() + lot - 1;
        int edgeLo = ox - lot + ROAD, edgeHi = ox + lot - 1;
        Direction[] climb = {Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.NORTH};
        for (int x = Math.max(x0, box.minX()); x <= Math.min(x1, box.maxX()); x++) {
            for (int z = Math.max(z0, box.minZ()); z <= Math.min(z1, box.maxZ()); z++) {
                int dx = x - gx, dz = z - gz, cd = Math.max(Math.abs(dx), Math.abs(dz));
                double dist = Math.sqrt(dx * dx + dz * dz);
                boolean walk = x < edgeLo + WALK || z < oz - lot + ROAD + WALK || x > edgeHi - WALK || z > oz + lot - 1 - WALK;
                BlockState ground;
                if (walk) {
                    ground = s(ModBlocks.SIDEWALK_TILES);
                } else if (Math.abs(dist - 24.5) < 0.5 || Math.abs(dist - 21.5) < 0.5 && (dx + dz) % 2 == 0) {
                    ground = s(ModBlocks.LIGHT_PANEL); // light rings around the base
                } else {
                    ground = (x + z) % 2 == 0 ? s(ModBlocks.SIDEWALK_TILES) : s(ModBlocks.CITY_CONCRETE);
                }
                set(level, box, x, cityY - 1, z, ground);
                if (dist > ENDYMION_BASE_R + 1) {
                    continue;
                }
                double ang = Math.atan2(dz, dx);
                for (int y = cityY; y <= spireTop; y++) {
                    int h = y - cityY;
                    BlockState st = null;
                    if (cd == 0) {
                        st = s(Blocks.SEA_LANTERN); // glowing core / spire
                    } else if (h < ENDYMION_BODY) {
                        double r = endymionRadius(h);
                        boolean shell = dist <= r && dist > r - 1.15;
                        double rib = Math.abs(Math.IEEEremainder(ang - Math.PI / 4, Math.PI / 2));
                        boolean onRib = rib * Math.max(r, 1) < 1.1;
                        boolean deck = h > 0 && h % 10 == 0 && h <= ENDYMION_STAIR_TOP;
                        if (shell) {
                            boolean entrance = h < 5 && !onRib && Math.abs(Math.IEEEremainder(ang, Math.PI / 2)) * r < 2.6;
                            st = entrance ? s(Blocks.AIR) : onRib ? s(ModBlocks.CITY_CONCRETE) : s(ModBlocks.WINDOW_GLASS);
                        } else if (dist < r - 1.15) {
                            if (cd == 1) {
                                // Core casing: the stair winds around it; light panels on its faces light the stairwell.
                                st = h <= ENDYMION_STAIR_TOP + 2 && h % 3 == 1 && (dx == 0 || dz == 0)
                                        ? s(ModBlocks.LIGHT_PANEL) : s(ModBlocks.CITY_CONCRETE);
                            } else if (cd == 2 && h <= ENDYMION_STAIR_TOP) {
                                int a = ringIndex(dx, dz);
                                if (h % 16 == a) {
                                    // Corner steps face the way you ARRIVE (low half first); facing the new direction
                                    // put the high half across your path and forced a jump into the deck above.
                                    st = s(ModBlocks.CITY_CONCRETE_STAIRS).setValue(net.minecraft.world.level.block.StairBlock.FACING,
                                            climb[Math.floorMod(a - 1, 16) / 4]);
                                } else if (deck && (a == Math.floorMod(h - 1, 16) || a == Math.floorMod(h - 2, 16)
                                        || a == Math.floorMod(h - 3, 16))) {
                                    st = s(Blocks.AIR); // stairwell opening in the deck: 3 clear cells over every step
                                } else {
                                    st = deck ? s(ModBlocks.STEEL_FLOOR_PLATE) : s(Blocks.AIR);
                                }
                            } else if (deck) {
                                st = Math.abs(dist - (r - 2)) < 0.5 && (x + z) % 3 == 0 ? s(ModBlocks.LIGHT_PANEL) : s(ModBlocks.STEEL_FLOOR_PLATE);
                            } else {
                                st = s(Blocks.AIR);
                            }
                        }
                    } else if (h < ENDYMION_BODY + 30) {
                        // Upper spire: white sleeve around the core, tapering to nothing.
                        double r = 1.8 * (1 - (h - ENDYMION_BODY) / 30.0);
                        if (dist <= r + 0.2) {
                            st = s(ModBlocks.CITY_CONCRETE);
                        }
                    }
                    if (st != null) {
                        set(level, box, x, y, z, st);
                    }
                }
            }
        }
        set(level, box, gx, spireTop, gz, s(ModBlocks.LIGHT_PANEL));
        endymionSecurity(level, box, gx, gz);
        // ---- lobby (south side, facing the south entrance) ----
        int deskZ = gz + 9;
        for (int x = gx - 3; x <= gx + 3; x++) {
            set(level, box, x, cityY, deskZ, s(ModBlocks.CONCRETE_PANEL));
        }
        set(level, box, gx - 3, cityY, deskZ - 1, s(ModBlocks.CONCRETE_PANEL));
        set(level, box, gx + 3, cityY, deskZ - 1, s(ModBlocks.CONCRETE_PANEL));
        spawn(level, box, ModEntityTypes.DESK_CLERK.get(), gx + 0.5, cityY, deskZ - 0.5, m -> {
            m.setup(org.academycraft.academycraft.entity.npc.DeskClerkEntity.Role.INFO, null);
            m.setYRot(0f);
            m.setYHeadRot(0f);
            m.yBodyRot = 0f;
        });
        // Network Terminal (Contract app link point) on its pedestal, screen toward the south entrance.
        set(level, box, gx - 7, cityY, deskZ, s(ModBlocks.CONCRETE_PANEL));
        set(level, box, gx - 7, cityY + 1, deskZ, s(ModBlocks.NETWORK_TERMINAL)
                .setValue(org.academycraft.academycraft.block.NetworkTerminalBlock.FACING, Direction.SOUTH));
        spawn(level, box, ModEntityTypes.MISSION_GIVER.get(), gx + 7.5, cityY, deskZ + 0.5, m -> {
        });
        vending(level, box, gx - 10, cityY, gz + 6, Direction.SOUTH);
        vending(level, box, gx + 10, cityY, gz + 6, Direction.SOUTH);
        // Anti-Skill at the south entrance, security robots on two plaza corners.
        spawn(level, box, ModEntityTypes.ANTI_SKILL.get(), gx - 3.5, cityY, gz + ENDYMION_BASE_R + 2.5, m -> {
        });
        spawn(level, box, ModEntityTypes.ANTI_SKILL.get(), gx + 4.5, cityY, gz + ENDYMION_BASE_R + 2.5, m -> {
        });
        spawn(level, box, ModEntityTypes.CITY_SECURITY_ROBOT.get(), edgeLo + 3.5, cityY, oz - lot + ROAD + 3.5, m -> {
        });
        spawn(level, box, ModEntityTypes.CITY_SECURITY_ROBOT.get(), edgeHi - 2.5, cityY, oz + lot - 3.5, m -> {
        });
        // Name monument in front of the south entrance.
        int mz = gz + 26;
        for (int x = gx - 1; x <= gx + 1; x++) {
            set(level, box, x, cityY, mz, s(ModBlocks.CONCRETE_PANEL));
            set(level, box, x, cityY + 1, mz, s(ModBlocks.CONCRETE_PANEL));
        }
        var c = net.minecraft.world.item.DyeColor.LIGHT_BLUE;
        wallSign(level, box, gx - 1, cityY + 1, mz + 1, Direction.SOUTH, c, Component.empty(),
                Component.translatable("sign.academycraft.endymion.l1"), Component.translatable("sign.academycraft.endymion.l2"), Component.empty());
        wallSign(level, box, gx, cityY + 1, mz + 1, Direction.SOUTH, c, Component.empty(),
                Component.translatable("sign.academycraft.endymion.c1"), Component.translatable("sign.academycraft.endymion.c2"), Component.empty());
        wallSign(level, box, gx + 1, cityY + 1, mz + 1, Direction.SOUTH, c, Component.empty(),
                Component.translatable("sign.academycraft.endymion.r1"), Component.translatable("sign.academycraft.endymion.r2"), Component.empty());
    }

    /**
     * The Reformatory (prison step): a walled compound (concrete, girder crown, gate on the north side guarded by
     * Anti-Skill) around a cell block -- 4 barred cells along the back wall, a corridor, light panels, a Security
     * Robot inside. Geometry constants are shared with city.Reformatory (where arrests put prisoners).
     */
    private void reformatory(WorldGenLevel level, BoundingBox box) {
        int y = cityY;
        BlockState wall = s(ModBlocks.CITY_CONCRETE_GREY), floor = s(ModBlocks.STEEL_FLOOR_PLATE);
        BlockState bars = s(Blocks.IRON_BARS).setValue(net.minecraft.world.level.block.IronBarsBlock.EAST, true)
                .setValue(net.minecraft.world.level.block.IronBarsBlock.WEST, true);
        int W0 = org.academycraft.academycraft.city.Reformatory.WALL_MIN, W1 = org.academycraft.academycraft.city.Reformatory.WALL_MAX;
        int G0 = org.academycraft.academycraft.city.Reformatory.GATE_X0, G1 = org.academycraft.academycraft.city.Reformatory.GATE_X1;
        int BX0 = org.academycraft.academycraft.city.Reformatory.BLOCK_X0, BX1 = org.academycraft.academycraft.city.Reformatory.BLOCK_X1;
        int BZ0 = org.academycraft.academycraft.city.Reformatory.BLOCK_Z0, BZ1 = org.academycraft.academycraft.city.Reformatory.BLOCK_Z1;
        int FZ = org.academycraft.academycraft.city.Reformatory.CELL_FRONT_Z;
        int[] cells = org.academycraft.academycraft.city.Reformatory.CELL_X;
        for (int lx = IN0; lx <= IN1; lx++) {
            for (int lz = IN0; lz <= IN1; lz++) {
                int x = lx0() + lx, z = lz0() + lz;
                // Yard: concrete.
                set(level, box, x, y - 1, z, s(ModBlocks.CITY_CONCRETE));
                for (int h = 0; h < 7; h++) {
                    set(level, box, x, y + h, z, s(Blocks.AIR));
                }
                boolean onWall = (lx == W0 || lx == W1 || lz == W0 || lz == W1) && lx >= W0 && lx <= W1 && lz >= W0 && lz <= W1;
                if (onWall) {
                    boolean gate = lz == W0 && lx >= G0 && lx <= G1;
                    // Barbed wire crowns the wall (connected along it, both ways at the corners).
                    boolean alongX = lz == W0 || lz == W1, alongZ = lx == W0 || lx == W1;
                    BlockState wire = s(ModBlocks.BARBED_WIRE)
                            .setValue(net.minecraft.world.level.block.IronBarsBlock.EAST, alongX && lx < W1)
                            .setValue(net.minecraft.world.level.block.IronBarsBlock.WEST, alongX && lx > W0)
                            .setValue(net.minecraft.world.level.block.IronBarsBlock.SOUTH, alongZ && lz < W1)
                            .setValue(net.minecraft.world.level.block.IronBarsBlock.NORTH, alongZ && lz > W0);
                    for (int h = 0; h < 6; h++) {
                        // The compound's main gate: a closed 3x4 Security Gate under the wall's lintel.
                        set(level, box, x, y + h, z, gate && h < 4 ? s(ModBlocks.SECURITY_GATE) : h == 5 ? wire : wall);
                    }
                }
                // Cell block.
                if (lx >= BX0 && lx <= BX1 && lz >= BZ0 && lz <= BZ1) {
                    boolean edge = lx == BX0 || lx == BX1 || lz == BZ0 || lz == BZ1;
                    set(level, box, x, y - 1, z, floor);
                    set(level, box, x, y + 4, z, wall); // roof
                    boolean door = lz == BZ0 && lx >= G0 && lx <= G1;
                    for (int h = 0; h < 4; h++) {
                        BlockState st = null;
                        if (edge && door && h < 3) {
                            st = s(ModBlocks.SECURITY_GATE); // cell block door
                        } else if (edge) {
                            st = wall;
                        } else if (lz > FZ && !edge) {
                            // Cells: dividers between them (cells are 3 wide, centered on CELL_X).
                            boolean inCell = false;
                            for (int c : cells) {
                                inCell |= Math.abs(lx - c) <= 1;
                            }
                            st = inCell ? null : wall;
                        } else if (lz == FZ && !edge) {
                            boolean inCell = false;
                            for (int c : cells) {
                                inCell |= Math.abs(lx - c) <= 1;
                            }
                            st = inCell ? bars : wall; // barred cell fronts
                        }
                        if (st != null) {
                            set(level, box, x, y + h, z, st);
                        }
                    }
                    if (!edge && (lx - BX0) % 4 == 2 && lz % 3 == 0) {
                        set(level, box, x, y + 3, z, s(ModBlocks.LIGHT_PANEL));
                    }
                }
            }
        }
        // A bed in each cell, along the east side (foot toward the bars, head at the back wall).
        for (int c : cells) {
            int bx = lx0() + c + 1, fz = lz0() + FZ + 2;
            set(level, box, bx, y, fz, s(Blocks.WHITE_BED).setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.SOUTH)
                    .setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT));
            set(level, box, bx, y, fz + 1, s(Blocks.WHITE_BED).setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.SOUTH)
                    .setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        }
        // Posted guards: two at the gate (outside), one in the cell corridor.
        spawn(level, box, ModEntityTypes.ANTI_SKILL.get(), lx0() + G0 - 1.5, y, lz0() + W0 - 0.5,
                org.academycraft.academycraft.entity.npc.EnforcerEntity::setStationary);
        spawn(level, box, ModEntityTypes.ANTI_SKILL.get(), lx0() + G1 + 2.5, y, lz0() + W0 - 0.5,
                org.academycraft.academycraft.entity.npc.EnforcerEntity::setStationary);
        spawn(level, box, ModEntityTypes.ANTI_SKILL.get(), lx0() + (BX0 + BX1) / 2 + 0.5, y, lz0() + FZ - 1.5,
                org.academycraft.academycraft.entity.npc.EnforcerEntity::setStationary);
        spawn(level, box, ModEntityTypes.CITY_SECURITY_ROBOT.get(), lx0() + (BX0 + BX1) / 2 + 0.5, y, lz0() + FZ - 2.5, m -> {
        });
        camera(level, box, lx0() + BX0 + 1, y + 3, lz0() + BZ0 + 1, Direction.NORTH);
        // Anti-Skill members' counter in the yard, west of the gate (Phase 6b: riot gear, stun gun).
        for (int lx = W0 + 2; lx <= W0 + 6; lx++) {
            set(level, box, lx0() + lx, y, lz0() + W0 + 4, s(ModBlocks.CONCRETE_PANEL));
        }
        spawn(level, box, ModEntityTypes.DESK_CLERK.get(), lx0() + W0 + 4.5, y, lz0() + W0 + 5.5, m -> {
            m.setup(org.academycraft.academycraft.entity.npc.DeskClerkEntity.Role.SHOP, org.academycraft.academycraft.contract.Affiliation.ANTI_SKILL);
            m.setYRot(180f);
            m.setYHeadRot(180f);
            m.yBodyRot = 180f;
        });
    }

    /** Working cities: the hospital (lot 1,1). */
    public boolean isHospitalLot() {
        return kind == CityKind.WORKING && radius >= 2 && i == 1 && j == 1;
    }

    /**
     * Hospital ground floor (2026-11-15): waiting room + reception by the entrance, and at the back the operating
     * room with the hospital surgeon (DeskClerkEntity SURGEON, no affiliation = installs ANY implant you bring, at a
     * higher fee -- see implant.SurgeryService). Wards upstairs (furnish), helipad on the roof.
     */
    private void hospitalGround(WorldGenLevel level, BoundingBox box) {
        int y = cityY;
        int doorMid = (bx0 + bx1) / 2;
        int pz = bz1 - 7; // operating room partition
        for (int x = bx0 + 1; x <= bx1 - 1; x++) {
            for (int dy = 0; dy < FH - 1; dy++) {
                boolean door = Math.abs(x - doorMid) <= 1 && dy < 2;
                set(level, box, x, y + dy, pz, door ? s(Blocks.AIR) : s(Blocks.WHITE_CONCRETE));
            }
        }
        // Reception (east of the door) and waiting chairs (west).
        for (int x = doorMid + 3; x <= doorMid + 6; x++) {
            set(level, box, x, y, bz0 + 4, s(ModBlocks.CONCRETE_PANEL));
        }
        for (int x = bx0 + 5; x <= doorMid - 3; x++) {
            set(level, box, x, y, bz0 + 5, s(Blocks.SMOOTH_QUARTZ_STAIRS).setValue(StairBlock.FACING, Direction.SOUTH));
        }
        plant(level, box, bx1 - 1, y, bz0 + 1);
        bushBed(level, box, bx1 - 4, bx1 - 1, y, pz - 1);
        // Operating room: table, the surgeon behind a counter, equipment.
        // Operating table in the south-west corner (out of the way between the door and the surgeon).
        bed(level, box, bx0 + 1, y, bz1 - 1, Direction.SOUTH, Blocks.WHITE_BED);
        int cx = bx1 - 6;
        for (int z = bz1 - 5; z <= bz1 - 2; z++) {
            set(level, box, cx, y, z, s(ModBlocks.CONCRETE_PANEL));
        }
        set(level, box, cx, y + 1, bz1 - 2, s(Blocks.BREWING_STAND));
        spawn(level, box, ModEntityTypes.DESK_CLERK.get(), cx + 1.5, y, bz1 - 3.5, m -> {
            m.setup(org.academycraft.academycraft.entity.npc.DeskClerkEntity.Role.SURGEON, null);
            m.setYRot(90f);
            m.setYHeadRot(90f);
            m.yBodyRot = 90f;
        });
        for (int x = bx0 + 3; x <= bx0 + 5; x++) {
            set(level, box, x, y, bz1 - 1, s(Blocks.WHITE_CONCRETE));
            set(level, box, x, y + 1, bz1 - 1, x == bx0 + 4 ? s(Blocks.CAULDRON) : s(Blocks.WHITE_STAINED_GLASS_PANE));
        }
        plant(level, box, bx1 - 1, y, bz1 - 1);
        // Helipad: painted floor markings on the roof -- a yellow H inside a white ring.
        int ry = cityY - 1 + floors * FH + 1, hz = (bz0 + bz1) / 2 + 2;
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                double r = Math.sqrt(dx * dx + dz * dz);
                boolean h = (Math.abs(dx) == 2 && Math.abs(dz) <= 2) || (dz == 0 && Math.abs(dx) <= 2);
                if (h) {
                    set(level, box, doorMid + dx, ry, hz + dz, s(ModBlocks.YELLOW_FLOOR_MARKING));
                } else if (r >= 4.3 && r <= 5.2) {
                    set(level, box, doorMid + dx, ry, hz + dz, s(ModBlocks.WHITE_FLOOR_MARKING));
                }
            }
        }
    }

    // ---- interiors (2026-11-15, pass 2: custom furniture, big pots / planter beds, doors, fuller rooms) ------------

    /** Plants for large pots / planters: tall ones take the two cells above (floors are 3 high). */
    private static final net.minecraft.world.level.block.Block[] TALL = {Blocks.LARGE_FERN, Blocks.LILAC, Blocks.PEONY, Blocks.ROSE_BUSH};
    private static final net.minecraft.world.level.block.Block[] BUSH = {Blocks.AZALEA, Blocks.FLOWERING_AZALEA, Blocks.FERN};

    /** A big floor pot with a bush or a tall plant. Only into air; some missing in semi-ruins. */
    private void plant(WorldGenLevel level, BoundingBox box, int x, int y, int z) {
        if (!box.isInside(x, y, z) || !get(level, x, y, z).isAir() || (semi() && hash(x, y, z, 70) < 0.4)) {
            return;
        }
        set(level, box, x, y, z, s(ModBlocks.LARGE_POT));
        greenery(level, box, x, y + 1, z);
    }

    /** Bush or tall plant on a soil block at y - 1 (needs air at y, and y + 1 for the tall ones). */
    private void greenery(WorldGenLevel level, BoundingBox box, int x, int y, int z) {
        if (!get(level, x, y, z).isAir()) {
            return;
        }
        double h = hash(x, y, z, 71);
        if (h < 0.45 && get(level, x, y + 1, z).isAir()) {
            BlockState lower = s(TALL[(int) (hash(x, y, z, 72) * TALL.length)]);
            set(level, box, x, y, z, lower);
            set(level, box, x, y + 1, z, lower.setValue(net.minecraft.world.level.block.DoublePlantBlock.HALF,
                    net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        } else {
            set(level, box, x, y, z, s(BUSH[(int) (hash(x, y, z, 73) * BUSH.length)]));
        }
    }

    /** A bush bed: a row of planter boxes along x (z fixed) with greenery on top. */
    private void bushBed(WorldGenLevel level, BoundingBox box, int x0, int x1, int y, int z) {
        for (int x = x0; x <= x1; x++) {
            if (box.isInside(x, y, z) && get(level, x, y, z).isAir() && !inStairZone(x, z)) {
                set(level, box, x, y, z, s(ModBlocks.PLANTER));
                greenery(level, box, x, y + 1, z);
            }
        }
    }

    /** Furniture: only into air, never in the stairwell zone, and some missing in semi-ruins. */
    private void put(WorldGenLevel level, BoundingBox box, int x, int y, int z, BlockState st) {
        if (!box.isInside(x, y, z) || x <= bx0 || x >= bx1 || z <= bz0 || z >= bz1 || inStairZone(x, z)
                || !get(level, x, y, z).isAir() || (semi() && hash(x, y, z, 74) < 0.3)) {
            return;
        }
        set(level, box, x, y, z, st);
    }

    /** Partition walls: like put, but never decayed (a missing wall block looks like a bug). */
    private void partition(WorldGenLevel level, BoundingBox box, int x, int y, int z, BlockState st) {
        if (!box.isInside(x, y, z) || x <= bx0 || x >= bx1 || z <= bz0 || z >= bz1 || inStairZone(x, z)) {
            return;
        }
        set(level, box, x, y, z, st);
    }

    /** Stairwell, its landings and the access column next to it. */
    private boolean inStairZone(int x, int z) {
        return x <= bx0 + 3 && z <= bz0 + 7;
    }

    private static BlockState facing(net.neoforged.neoforge.registries.DeferredBlock<?> b, Direction d) {
        return s(b).setValue(org.academycraft.academycraft.block.FurnitureBlock.FACING, d);
    }

    private void bed(WorldGenLevel level, BoundingBox box, int x, int y, int headZ, Direction toHead,
                     net.minecraft.world.level.block.Block bedBlock) {
        int footZ = headZ - toHead.getStepZ();
        if (!box.isInside(x, y, headZ) || !box.isInside(x, y, footZ) || !get(level, x, y, headZ).isAir()
                || !get(level, x, y, footZ).isAir() || inStairZone(x, footZ)) {
            return;
        }
        BlockState b = s(bedBlock).setValue(net.minecraft.world.level.block.BedBlock.FACING, toHead);
        set(level, box, x, y, headZ, b.setValue(net.minecraft.world.level.block.BedBlock.PART,
                net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        set(level, box, x, y, footZ, b.setValue(net.minecraft.world.level.block.BedBlock.PART,
                net.minecraft.world.level.block.state.properties.BedPart.FOOT));
    }

    /** A closed wooden door (2 high) in a wall along X at (x, y, z). */
    private void door(WorldGenLevel level, BoundingBox box, int x, int y, int z, Direction facing, net.minecraft.world.level.block.Block doorBlock) {
        BlockState d = s(doorBlock).setValue(net.minecraft.world.level.block.DoorBlock.FACING, facing);
        set(level, box, x, y, z, d.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER));
        set(level, box, x, y + 1, z, d.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
    }

    /** Which interior each floor gets: by building kind (school / institute / hospital / store / plain type). */
    private void furnish(WorldGenLevel level, BoundingBox box) {
        String type = BUILDING_TYPES[(int) (hash(0, 0, 0, 120) * BUILDING_TYPES.length)];
        boolean lab = isLabLot(), store = isStoreLot(), judgment = isJudgmentLot();
        for (int f = 0; f < keptFloors; f++) {
            int y = cityY + f * FH;
            if (judgment && f > 0) {
                offices(level, box, y);
                continue;
            }
            if (f == 0) {
                if (!lab && !store && !hospital && !judgment && !hideout) {
                    lobby(level, box, y);
                }
                continue; // lab / store / hospital ground floors have their own layouts
            }
            if (school) {
                classroom(level, box, y);
            } else if (lab) {
                if (f >= 2) {
                    research(level, box, y);
                } else {
                    cornerPlants(level, box, y); // surgery ward floor
                }
            } else if (hospital) {
                ward(level, box, y);
            } else if (store) {
                stockroom(level, box, y);
            } else {
                switch (type) {
                    case "dorm", "apartments" -> rooms(level, box, y, type.equals("dorm"));
                    case "offices" -> offices(level, box, y);
                    default -> research(level, box, y);
                }
            }
        }
        if (store) {
            storeAisles(level, box);
        }
    }

    private void cornerPlants(WorldGenLevel level, BoundingBox box, int y) {
        plant(level, box, bx1 - 1, y, bz0 + 1);
        plant(level, box, bx1 - 1, y, bz1 - 1);
        plant(level, box, bx0 + 1, y, bz1 - 1);
    }

    /** Ground floor of plain buildings: a bush bed along the back wall, big pots by the door, benches. */
    private void lobby(WorldGenLevel level, BoundingBox box, int y) {
        int doorMid = (bx0 + bx1) / 2;
        plant(level, box, doorMid - 2, y, bz0 + 1);
        plant(level, box, doorMid + 2, y, bz0 + 1);
        bushBed(level, box, doorMid - 3, doorMid + 3, y, bz1 - 1);
        plant(level, box, bx1 - 1, y, bz0 + 1);
        for (int x = doorMid + 3; x <= Math.min(doorMid + 5, bx1 - 2); x++) {
            put(level, box, x, y, bz0 + 4, s(Blocks.SMOOTH_QUARTZ_STAIRS).setValue(StairBlock.FACING, Direction.SOUTH));
        }
    }

    /**
     * Dorm / apartment floor: a corridor across the building (kept clear, a big pot at its far end), rooms on both
     * sides behind walls with a real door, each furnished: bed(s), desk + chair, bookshelf, wardrobe, rug, a plant.
     */
    private void rooms(WorldGenLevel level, BoundingBox box, int y, boolean dorm) {
        int zc = Math.max(bz0 + 8, (bz0 + bz1) / 2);
        BlockState wall = s(Blocks.WHITE_CONCRETE);
        net.minecraft.world.level.block.Block bedBlock = dorm ? Blocks.LIGHT_BLUE_BED : Blocks.WHITE_BED;
        // North band: x from bx0+4 (east of the stairwell), back row bz0+1, front wall at zc-1.
        if (zc - 1 - (bz0 + 1) >= 3) {
            roomBand(level, box, y, bx0 + 4, zc - 1, bz0 + 1, -1, wall, bedBlock, dorm);
        }
        // South band: x from bx0+1, front wall at zc+2, back row bz1-1.
        if (bz1 - 1 - (zc + 2) >= 3) {
            roomBand(level, box, y, bx0 + 1, zc + 2, bz1 - 1, 1, wall, bedBlock, dorm);
        }
        plant(level, box, bx1 - 1, y, zc);
    }

    /**
     * One row of rooms. front = z of the wall on the corridor side, back = z of the room's last row against the outer
     * wall; dir = +1 when the back is south of the front, -1 when north. Inside a room: rows front+dir .. back.
     */
    private void roomBand(WorldGenLevel level, BoundingBox box, int y, int xStart, int front, int back, int dir, BlockState wall,
                          net.minecraft.world.level.block.Block bedBlock, boolean dorm) {
        int lo = Math.min(front, back), hi = Math.max(front, back);
        Direction toBack = dir > 0 ? Direction.SOUTH : Direction.NORTH;
        int inFront = front + dir; // first row inside the room
        int rooms = (bx1 - xStart) / 5;
        if (rooms == 0 && bx1 - xStart >= 4) {
            rooms = 1;
        }
        for (int r = 0; r < rooms; r++) {
            int x0 = xStart + 5 * r;
            int x1 = r == rooms - 1 ? bx1 : x0 + 5; // the last room runs to the outer wall (takes the leftover width)
            for (int dy = 0; dy < FH - 1; dy++) {
                for (int z = lo; z <= hi; z++) {
                    partition(level, box, x0, y + dy, z, wall); // west partition
                }
                for (int x = x0 + 1; x < x1; x++) {
                    partition(level, box, x, y + dy, front, x == x0 + 1 && dy < 2 ? s(Blocks.AIR) : wall);
                }
            }
            if (box.isInside(x0 + 1, y, front) && !inStairZone(x0 + 1, front)) {
                door(level, box, x0 + 1, y, front, toBack, dorm ? Blocks.BIRCH_DOOR : Blocks.OAK_DOOR);
            }
            int rx0 = x0 + 1, rx1 = x1 - 1;
            // Beds against the outer wall (west side of the room), desk + chair on the east side.
            bed(level, box, rx0, y, back, toBack, bedBlock);
            if (dorm && rx1 - rx0 >= 3) {
                bed(level, box, rx0 + 1, y, back, toBack, bedBlock);
            }
            put(level, box, rx1, y, back, facing(ModBlocks.SCHOOL_DESK, toBack));
            put(level, box, rx1, y, back - dir, facing(ModBlocks.SCHOOL_CHAIR, toBack));
            if (hash(rx1, y, back, 79) < 0.6) {
                put(level, box, rx1, y + 1, back, facing(ModBlocks.COMPUTER, toBack));
            }
            // Wardrobe (two barrels) and a bookshelf by the door side, a rug in the middle, a big pot in a corner.
            put(level, box, rx1, y, inFront, s(Blocks.BARREL).setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.WEST));
            put(level, box, rx1, y + 1, inFront, s(Blocks.BARREL).setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.WEST));
            put(level, box, rx1 - 1, y, inFront, s(Blocks.BOOKSHELF));
            for (int x = rx0 + 1; x <= rx1 - 1; x++) {
                put(level, box, x, y, back - dir, s(dorm ? Blocks.LIGHT_BLUE_CARPET : Blocks.GRAY_CARPET));
            }
            if (Math.abs(back - inFront) >= 3) {
                plant(level, box, rx0, y, inFront + dir);
            }
        }
    }

    /** Office floor: desk clusters with chairs, bookshelves on the west wall, a bush bed and big pots. */
    private void offices(WorldGenLevel level, BoundingBox box, int y) {
        for (int z = bz0 + 3; z + 1 <= bz1 - 2; z += 4) {
            for (int x = bx0 + 5; x + 1 <= bx1 - 2; x += 4) {
                put(level, box, x, y, z, facing(ModBlocks.SCHOOL_DESK, Direction.NORTH));
                put(level, box, x + 1, y, z, facing(ModBlocks.SCHOOL_DESK, Direction.NORTH));
                put(level, box, x, y, z + 1, facing(ModBlocks.SCHOOL_CHAIR, Direction.NORTH));
                put(level, box, x + 1, y, z + 1, facing(ModBlocks.SCHOOL_CHAIR, Direction.NORTH));
                if (get(level, x, y, z).is(ModBlocks.SCHOOL_DESK.get())) {
                    put(level, box, x, y + 1, z, facing(ModBlocks.COMPUTER, Direction.NORTH));
                }
                if (get(level, x + 1, y, z).is(ModBlocks.SCHOOL_DESK.get())) {
                    put(level, box, x + 1, y + 1, z, facing(ModBlocks.COMPUTER, Direction.NORTH));
                }
            }
        }
        for (int z = bz0 + 8; z <= bz1 - 2; z++) {
            put(level, box, bx0 + 1, y, z, s(Blocks.BOOKSHELF));
            put(level, box, bx0 + 1, y + 1, z, s(Blocks.BOOKSHELF));
        }
        cornerPlants(level, box, y);
    }

    /** Research room: lab benches with equipment on top, equipment along the south wall, big pots. */
    private void research(WorldGenLevel level, BoundingBox box, int y) {
        net.minecraft.world.level.block.Block[] top = {Blocks.BREWING_STAND, Blocks.AIR, Blocks.LANTERN, Blocks.AIR,
                Blocks.AMETHYST_CLUSTER, Blocks.AIR, Blocks.WHITE_CANDLE};
        for (int z = bz0 + 9; z <= bz1 - 3; z += 4) {
            for (int x = bx0 + 5; x <= bx1 - 3; x++) {
                double h = hash(x, y, z, 75);
                put(level, box, x, y, z, h < 0.15 ? s(Blocks.CRAFTING_TABLE) : h < 0.3 ? s(Blocks.SMITHING_TABLE) : s(Blocks.SMOOTH_QUARTZ));
                var t = top[(int) (hash(x, y, z, 76) * top.length)];
                if (t != Blocks.AIR) {
                    put(level, box, x, y + 1, z, s(t));
                }
            }
        }
        net.minecraft.world.level.block.Block[] wall = {Blocks.CAULDRON, Blocks.BLAST_FURNACE, Blocks.BOOKSHELF, Blocks.LECTERN,
                Blocks.FLETCHING_TABLE, Blocks.CARTOGRAPHY_TABLE, Blocks.SMOKER};
        for (int x = bx0 + 2; x <= bx1 - 2; x += 2) {
            put(level, box, x, y, bz1 - 1, s(wall[(int) (hash(x, y, 0, 77) * wall.length)]));
        }
        cornerPlants(level, box, y);
    }

    /**
     * Classroom: one blackboard across the south wall (that wall has no windows in schools), the teacher's desk in
     * front of it, rows of school desks + chairs facing it, big pots in the back corners.
     */
    private void classroom(WorldGenLevel level, BoundingBox box, int y) {
        int mid = (bx0 + bx1) / 2;
        int bxa = mid - 3, bxb = mid + 3;
        for (int x = bxa; x <= bxb; x++) {
            for (int dy = 1; dy <= 2; dy++) {
                // Joined board: frames only on the outer edges (left = east for a north-facing board).
                BlockState bb = s(ModBlocks.BLACKBOARD).setValue(org.academycraft.academycraft.block.BlackboardBlock.FACING, Direction.NORTH)
                        .setValue(org.academycraft.academycraft.block.BlackboardBlock.UP, dy == 1)
                        .setValue(org.academycraft.academycraft.block.BlackboardBlock.DOWN, dy == 2)
                        .setValue(org.academycraft.academycraft.block.BlackboardBlock.LEFT, x < bxb)
                        .setValue(org.academycraft.academycraft.block.BlackboardBlock.RIGHT, x > bxa);
                put(level, box, x, y + dy, bz1 - 1, bb);
            }
        }
        for (int x = mid - 1; x <= mid + 1; x++) {
            put(level, box, x, y, bz1 - 3, facing(ModBlocks.SCHOOL_DESK, Direction.NORTH));
        }
        put(level, box, mid, y, bz1 - 2, facing(ModBlocks.SCHOOL_CHAIR, Direction.NORTH));
        put(level, box, mid, y + 1, bz1 - 3, facing(ModBlocks.COMPUTER, Direction.SOUTH)); // screen toward the teacher
        for (int z = bz0 + 2; z + 1 <= bz1 - 5; z += 2) {
            for (int x = bx0 + 5; x <= bx1 - 2; x += 2) {
                put(level, box, x, y, z, facing(ModBlocks.SCHOOL_CHAIR, Direction.SOUTH));
                put(level, box, x, y, z + 1, facing(ModBlocks.SCHOOL_DESK, Direction.SOUTH));
            }
        }
        plant(level, box, bx1 - 1, y, bz1 - 1);
        plant(level, box, bx0 + 1, y, bz1 - 1);
    }

    /** Hospital ward: beds along both long walls, each pair separated by a 2-high curtain the length of a bed. */
    private void ward(WorldGenLevel level, BoundingBox box, int y) {
        for (int x = bx0 + 5; x <= bx1 - 2; x += 2) {
            bed(level, box, x, y, bz0 + 1, Direction.NORTH, Blocks.WHITE_BED);
            bed(level, box, x, y, bz1 - 1, Direction.SOUTH, Blocks.WHITE_BED);
            for (int dy = 0; dy <= 2; dy++) { // floor to ceiling
                curtainZ(level, box, x + 1, y + dy, bz0 + 1, bz0 + 2);
                curtainZ(level, box, x + 1, y + dy, bz1 - 2, bz1 - 1);
            }
        }
        cornerPlants(level, box, y);
    }

    /**
     * A curtain line along Z from z0 to z1 (inclusive) at (x, y): each cell joined to its neighbours, and to the
     * outer wall at either end (like glass panes).
     */
    private void curtainZ(WorldGenLevel level, BoundingBox box, int x, int y, int z0, int z1) {
        for (int z = z0; z <= z1; z++) {
            boolean n = z > z0 || z0 - 1 == bz0, sth = z < z1 || z1 + 1 == bz1;
            put(level, box, x, y, z, s(ModBlocks.CURTAIN).setValue(net.minecraft.world.level.block.IronBarsBlock.NORTH, n)
                    .setValue(net.minecraft.world.level.block.IronBarsBlock.SOUTH, sth));
        }
    }

    /** A curtain line along X from x0 to x1 (inclusive) at (y, z), joined to the outer wall at either end. */
    private void curtainX(WorldGenLevel level, BoundingBox box, int x0, int x1, int y, int z) {
        for (int x = x0; x <= x1; x++) {
            boolean w = x > x0 || x0 - 1 == bx0, e = x < x1 || x1 + 1 == bx1;
            put(level, box, x, y, z, s(ModBlocks.CURTAIN).setValue(net.minecraft.world.level.block.IronBarsBlock.WEST, w)
                    .setValue(net.minecraft.world.level.block.IronBarsBlock.EAST, e));
        }
    }

    /** Store upper floors: stockroom (barrels in rows -- empty, nothing to steal). */
    private void stockroom(WorldGenLevel level, BoundingBox box, int y) {
        for (int z = bz0 + 3; z <= bz1 - 2; z += 3) {
            for (int x = bx0 + 5; x <= bx1 - 3; x++) {
                put(level, box, x, y, z, s(Blocks.BARREL));
                if (hash(x, y, z, 78) < 0.5) {
                    put(level, box, x, y + 1, z, s(Blocks.BARREL));
                }
            }
        }
    }

    /**
     * Convenience store aisles (ground floor), one per category: shelves with a few items on display (item frames)
     * and the category's name on a sign at the aisle end.
     */
    private void storeAisles(WorldGenLevel level, BoundingBox box) {
        int y = cityY;
        String[] keys = {"food", "tools", "academy"};
        net.minecraft.world.item.Item[][] goods = {
                {net.minecraft.world.item.Items.BREAD, org.academycraft.academycraft.item.ModItems.MELON_BREAD.get(),
                        org.academycraft.academycraft.item.ModItems.COCONUT_CIDER.get(), net.minecraft.world.item.Items.APPLE,
                        org.academycraft.academycraft.item.ModItems.BLACK_BEAN_CIDER.get(), net.minecraft.world.item.Items.COOKIE,
                        net.minecraft.world.item.Items.COOKED_BEEF, org.academycraft.academycraft.item.ModItems.STRAWBERRY_ODEN.get()},
                {net.minecraft.world.item.Items.IRON_PICKAXE, net.minecraft.world.item.Items.BRICKS, net.minecraft.world.item.Items.TORCH,
                        net.minecraft.world.item.Items.SHEARS, net.minecraft.world.item.Items.GLASS, net.minecraft.world.item.Items.LANTERN,
                        net.minecraft.world.item.Items.BUCKET, org.academycraft.academycraft.item.ModItems.CITY_CONCRETE.get()},
                {org.academycraft.academycraft.item.ModItems.CRYSTAL_LOW.get(), org.academycraft.academycraft.item.ModItems.CIRCUIT_BOARD.get(),
                        org.academycraft.academycraft.item.ModItems.COIN.get(), org.academycraft.academycraft.item.ModItems.ENERGY_UNIT.get(),
                        org.academycraft.academycraft.item.ModItems.RESO_CRYSTAL.get(), org.academycraft.academycraft.item.ModItems.SERVO_MOTOR.get(),
                        org.academycraft.academycraft.item.ModItems.MATTER_UNIT.get(), org.academycraft.academycraft.item.ModItems.REINFORCED_IRON_PLATE.get()}};
        int k = 0;
        for (int z = bz0 + 6; z <= bz1 - 2 && k < keys.length; z += 2, k++) {
            int n = 0;
            for (int x = bx0 + 5; x <= bx1 - 5; x++, n++) {
                set(level, box, x, y, z, s(Blocks.LIGHT_GRAY_CONCRETE));
                set(level, box, x, y + 1, z, s(ModBlocks.DISPLAY_SHELF).setValue(org.academycraft.academycraft.block.DisplayShelfBlock.FACING,
                        Direction.NORTH));
                if (box.isInside(x, y + 1, z) && level.getBlockEntity(mpos.set(x, y + 1, z))
                        instanceof org.academycraft.academycraft.block.entity.DisplayShelfBlockEntity shelf) {
                    java.util.List<net.minecraft.world.item.ItemStack> shown = new java.util.ArrayList<>();
                    for (int m = 0; m < org.academycraft.academycraft.block.entity.DisplayShelfBlockEntity.SLOTS; m++) {
                        shown.add(new net.minecraft.world.item.ItemStack(goods[k][(n * 3 + m) % goods[k].length]));
                    }
                    shelf.setDisplay(shown, true);
                }
            }
            wallSign(level, box, bx0 + 4, y + 1, z, Direction.WEST, net.minecraft.world.item.DyeColor.BLACK,
                    Component.empty(), Component.translatable("sign.academycraft.aisle." + keys[k]), Component.empty(), Component.empty());
        }
    }

    private void displayFrame(WorldGenLevel level, BoundingBox box, int x, int y, int z, Direction facing, net.minecraft.world.item.Item item) {
        if (!box.isInside(x, y, z) || !get(level, x, y, z).isAir()) {
            return;
        }
        net.minecraft.world.entity.decoration.ItemFrame frame = new net.minecraft.world.entity.decoration.ItemFrame(
                level.getLevel(), new BlockPos(x, y, z), facing);
        frame.setItem(new net.minecraft.world.item.ItemStack(item), false);
        frame.setInvulnerable(true);
        level.addFreshEntity(frame);
    }

    /** Working cities: the convenience store (lot -1,1), next to the Endymion superblock. */
    /** Hideout building corner inside its lot (fixed, so CityStructure can register the door without planning). */
    private static final int HIDEOUT_X0 = IN0 + 3, HIDEOUT_Z0 = IN0 + 4;

    /** Semi-ruins: the Dark Side broker's hideout (lot -radius,-radius). */
    public boolean isHideoutLot() {
        return kind == CityKind.SEMI_RUIN && i == -radius && j == -radius;
    }

    /** The hideout's front door (outside cell, street level) for a semi-ruin with this origin -- the invitation's target. */
    public static BlockPos hideoutDoor(int radius, int ox, int oz, int cityY) {
        int lx0 = ox - radius * CityStructure.LOT, lz0 = oz - radius * CityStructure.LOT;
        return new BlockPos(lx0 + HIDEOUT_X0 + 7, cityY, lz0 + HIDEOUT_Z0 - 1);
    }

    /**
     * Dark Side hideout, ground floor (2026-11-15): the 3-wide entrance is walled up around an IRON door with a button
     * on each side (robots can't open it), lanterns, crates, and the broker (DeskClerkEntity BROKER: initiation jobs,
     * black market, invulnerable) behind a counter at the back.
     */
    private void hideout(WorldGenLevel level, BoundingBox box) {
        int y = cityY;
        int doorMid = (bx0 + bx1) / 2;
        BlockState wallSt = s(ModBlocks.CITY_CONCRETE);
        for (int dx = -1; dx <= 1; dx++) {
            for (int h = 0; h <= 2; h++) {
                if (dx != 0 || h == 2) {
                    set(level, box, doorMid + dx, y + h, bz0, wallSt);
                }
            }
        }
        BlockState door = s(Blocks.IRON_DOOR).setValue(net.minecraft.world.level.block.DoorBlock.FACING, Direction.SOUTH);
        set(level, box, doorMid, y, bz0, door.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER));
        set(level, box, doorMid, y + 1, bz0, door.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        BlockState button = s(Blocks.STONE_BUTTON).setValue(net.minecraft.world.level.block.ButtonBlock.FACE,
                net.minecraft.world.level.block.state.properties.AttachFace.WALL);
        set(level, box, doorMid + 1, y + 1, bz0 - 1, button.setValue(net.minecraft.world.level.block.ButtonBlock.FACING, Direction.NORTH));
        set(level, box, doorMid - 1, y + 1, bz0 + 1, button.setValue(net.minecraft.world.level.block.ButtonBlock.FACING, Direction.SOUTH));
        // Counter + broker at the back.
        for (int x = doorMid - 2; x <= doorMid + 2; x++) {
            set(level, box, x, y, bz1 - 4, s(ModBlocks.CONCRETE_PANEL));
        }
        spawn(level, box, ModEntityTypes.DESK_CLERK.get(), doorMid + 0.5, y, bz1 - 2.5, m -> {
            m.setup(org.academycraft.academycraft.entity.npc.DeskClerkEntity.Role.BROKER, null);
            m.setYRot(180f);
            m.setYHeadRot(180f);
            m.yBodyRot = 180f;
        });
        // Crates along the east wall, lanterns on the floor.
        for (int z = bz0 + 3; z <= bz0 + 6; z++) {
            set(level, box, bx1 - 1, y, z, s(Blocks.BARREL));
            if (z % 2 == 0) {
                set(level, box, bx1 - 1, y + 1, z, s(Blocks.BARREL));
            }
        }
        set(level, box, doorMid - 3, y, bz1 - 4, s(Blocks.LANTERN));
        set(level, box, doorMid + 3, y, bz1 - 4, s(Blocks.LANTERN));
        set(level, box, bx1 - 1, y, bz1 - 1, s(Blocks.LANTERN));
    }

    /** Working cities: the Judgment branch office (lot 1,-1), Phase 6b. */
    public boolean isJudgmentLot() {
        return kind == CityKind.WORKING && radius >= 2 && i == 1 && j == -1;
    }

    /**
     * Judgment branch office, ground floor (Phase 6b): the members' counter (DeskClerkEntity SHOP / JUDGMENT: uniform,
     * spare armbands, stun gun) to the right of the entrance, an officer on duty by the door, plants. Offices upstairs.
     */
    private void judgmentOffice(WorldGenLevel level, BoundingBox box) {
        int y = cityY;
        int doorMid = (bx0 + bx1) / 2;
        for (int x = bx1 - 6; x <= bx1 - 2; x++) {
            set(level, box, x, y, bz0 + 3, s(ModBlocks.CONCRETE_PANEL));
        }
        spawn(level, box, ModEntityTypes.DESK_CLERK.get(), bx1 - 3.5, y, bz0 + 4.5, m -> {
            m.setup(org.academycraft.academycraft.entity.npc.DeskClerkEntity.Role.SHOP, org.academycraft.academycraft.contract.Affiliation.JUDGMENT);
            m.setYRot(180f);
            m.setYHeadRot(180f);
            m.yBodyRot = 180f;
        });
        spawn(level, box, ModEntityTypes.JUDGMENT.get(), doorMid - 2.5, y, bz0 + 2.5, // west of the door, clear of the counter
                org.academycraft.academycraft.entity.npc.EnforcerEntity::setStationary);
        plant(level, box, bx1 - 1, y, bz1 - 1);
        plant(level, box, doorMid - 2, y, bz1 - 1);
    }

    public boolean isStoreLot() {
        return kind == CityKind.WORKING && radius >= 2 && i == -1 && j == 1;
    }

    /**
     * Convenience store, ground floor (Phase 5b): a counter by the entrance with the general-store clerk
     * (DeskClerkEntity SHOP role: buys and sells), shelving rows, and two vending machines outside the door.
     */
    private void store(WorldGenLevel level, BoundingBox box) {
        int y = cityY;
        int doorMid = (bx0 + bx1) / 2;
        for (int x = bx1 - 6; x <= bx1 - 2; x++) {
            set(level, box, x, y, bz0 + 3, s(ModBlocks.CONCRETE_PANEL));
        }
        spawn(level, box, ModEntityTypes.DESK_CLERK.get(), bx1 - 3.5, y, bz0 + 4.5, m -> {
            m.setup(org.academycraft.academycraft.entity.npc.DeskClerkEntity.Role.SHOP, null);
            m.setYRot(180f);
            m.setYHeadRot(180f);
            m.yBodyRot = 180f;
        });
        // Category aisles: see storeAisles (placed by furnish).
        vending(level, box, doorMid - 3, y, bz0 - 1, Direction.NORTH);
        vending(level, box, doorMid + 3, y, bz0 - 1, Direction.NORTH);
    }

    /** A vending machine (two blocks) with its front toward {@code facing}. */
    private void vending(WorldGenLevel level, BoundingBox box, int x, int y, int z, Direction facing) {
        BlockState st = s(ModBlocks.VENDING_MACHINE).setValue(org.academycraft.academycraft.block.VendingMachineBlock.FACING, facing);
        set(level, box, x, y - 1, z, s(ModBlocks.CITY_CONCRETE));
        set(level, box, x, y, z, st);
        set(level, box, x, y + 1, z, st.setValue(org.academycraft.academycraft.block.VendingMachineBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
    }

    /**
     * Institutes only, first floor (Phase 5c): the surgery ward -- a counter with the implant surgeon behind it
     * (DeskClerkEntity SURGEON role, this institute's specialty; Biotech does every implant) and two recovery beds.
     * Reached by the stairwell (north-west); everything here sits east of it.
     */
    private void surgeryWard(WorldGenLevel level, BoundingBox box) {
        int y = cityY + FH;
        int cx = bx1 - 6;
        for (int z = bz0 + 3; z <= bz0 + 7; z++) {
            set(level, box, cx, y, z, s(ModBlocks.CONCRETE_PANEL));
        }
        var aff = labAffiliation();
        spawn(level, box, ModEntityTypes.DESK_CLERK.get(), cx + 1.5, y, bz0 + 5.5, m -> {
            m.setup(org.academycraft.academycraft.entity.npc.DeskClerkEntity.Role.SURGEON, aff);
            m.setYRot(90f);
            m.setYHeadRot(90f);
            m.yBodyRot = 90f;
        });
        for (int dy = 0; dy <= 2; dy++) { // floor to ceiling
            curtainX(level, box, bx1 - 3, bx1 - 1, y + dy, bz0 + 11); // privacy between the two recovery beds
            curtainX(level, box, bx1 - 3, bx1 - 1, y + dy, bz0 + 14);
        }
        for (int z : new int[]{bz0 + 10, bz0 + 13}) {
            BlockState foot = s(Blocks.WHITE_BED).setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.EAST);
            set(level, box, bx1 - 3, y, z, foot.setValue(net.minecraft.world.level.block.BedBlock.PART,
                    net.minecraft.world.level.block.state.properties.BedPart.FOOT));
            set(level, box, bx1 - 2, y, z, foot.setValue(net.minecraft.world.level.block.BedBlock.PART,
                    net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        }
    }

    /** Working cities: a school (lot 1,0) and a research institute (lot 0,1), each with a Power Curriculum lab. */
    private boolean isLabLot() {
        return kind == CityKind.WORKING && ((i == 1 && j == 0) || (i == 0 && j == 1));
    }

    /**
     * Power Curriculum lab, ground floor (user layout): the entrance opens on a LOBBY with a front desk -- the
     * receptionist screens visitors and offers to join this building's affiliation (DeskClerkEntity, PROGRAM role;
     * the Screening Device sits behind the desk). The DEVELOPMENT ROOM (east wing, city-powered Ability Developer) is
     * walled off behind a members-only Security Gate that opens by itself for Program members; anyone else gets in
     * only by force or destruction (filmed by a camera), and the developer itself still refuses non-members.
     */
    private void lab(WorldGenLevel level, BoundingBox box) {
        int y = cityY;
        if (!school) {
            surgeryWard(level, box);
        }
        int px = bx1 - 8;                  // partition wall between the lobby and the development room
        int gz0 = bz0 + 3, gz1 = bz0 + 5;  // members-only gate in it (3 wide, full storey height)
        for (int z = bz0 + 1; z <= bz1 - 1; z++) {
            for (int dy = 0; dy < FH - 1; dy++) {
                boolean gate = z >= gz0 && z <= gz1;
                set(level, box, px, y + dy, z, gate ? s(ModBlocks.SECURITY_GATE) : wall());
                if (gate && box.isInside(px, y + dy, z)
                        && level.getBlockEntity(mpos.set(px, y + dy, z)) instanceof org.academycraft.academycraft.block.entity.SlidingGateBlockEntity g) {
                    g.setMembersOnly(true);
                }
            }
        }
        wallSign(level, box, px - 1, y + 1, gz1 + 1, Direction.WEST, net.minecraft.world.item.DyeColor.LIGHT_BLUE,
                Component.translatable("sign.academycraft.dev_room.1"), Component.translatable("sign.academycraft.dev_room.2"),
                Component.translatable("sign.academycraft.dev_room.3"), Component.empty());
        // Front desk: counter facing the entrance, receptionist behind it, Screening Device at the counter's end.
        int dx0 = bx0 + 5, dx1 = bx0 + 9, dz = bz0 + 5;
        for (int x = dx0; x <= dx1; x++) {
            set(level, box, x, y, dz, s(ModBlocks.CONCRETE_PANEL));
        }
        set(level, box, dx1, y, dz + 1, s(ModBlocks.SCREENING_DEVICE)
                .setValue(org.academycraft.academycraft.block.ScreeningDeviceBlock.FACING, Direction.NORTH));
        var aff = labAffiliation();
        spawn(level, box, ModEntityTypes.DESK_CLERK.get(), dx0 + 2.5, y, dz + 1.5, m -> {
            m.setup(org.academycraft.academycraft.entity.npc.DeskClerkEntity.Role.PROGRAM, aff);
            m.setYRot(180f);
            m.setYHeadRot(180f);
            m.yBodyRot = 180f;
        });
        // Developer multiblock: master + parts along +Z / up (AbilityDeveloperBlock.PART_OFFSETS).
        BlockPos master = new BlockPos(bx1 - 4, y, bz0 + 6);
        for (BlockPos off : org.academycraft.academycraft.block.AbilityDeveloperBlock.PART_OFFSETS) {
            BlockPos p = master.offset(off);
            if (!box.isInside(p)) {
                continue;
            }
            set(level, box, p.getX(), p.getY(), p.getZ(), s(ModBlocks.ABILITY_DEVELOPER_PART));
            if (level.getBlockEntity(p) instanceof org.academycraft.academycraft.block.entity.AbilityDeveloperPartBlockEntity part) {
                part.setMasterPos(master);
            }
        }
        if (box.isInside(master)) {
            set(level, box, master.getX(), master.getY(), master.getZ(), s(ModBlocks.ABILITY_DEVELOPER_ADVANCED));
            if (level.getBlockEntity(master) instanceof org.academycraft.academycraft.block.entity.AbilityDeveloperBlockEntity be) {
                be.setCityPowered();
            }
        }
        // Members' shop counter at the back of the lobby (this affiliation's themed stock, members only).
        for (int x = px - 5; x <= px - 2; x++) {
            set(level, box, x, y, bz1 - 3, s(ModBlocks.CONCRETE_PANEL));
        }
        wallSign(level, box, px - 4, y, bz1 - 4, Direction.NORTH, net.minecraft.world.item.DyeColor.LIGHT_BLUE,
                Component.empty(), Component.translatable("sign.academycraft.members_shop.1"),
                Component.translatable("sign.academycraft.members_shop.2"), Component.empty());
        spawn(level, box, ModEntityTypes.DESK_CLERK.get(), px - 2.5, y, bz1 - 1.5, m -> {
            m.setup(org.academycraft.academycraft.entity.npc.DeskClerkEntity.Role.SHOP, aff);
            m.setYRot(180f);
            m.setYHeadRot(180f);
            m.yBodyRot = 180f;
        });
        vending(level, box, bx0 + 4, y, bz1 - 1, Direction.NORTH);
        // Cameras on the partition (planned solid wall): one over the lobby, one over the development room.
        plannedCamera(level, box, px - 1, y + 2, bz1 - 1, Direction.EAST);
        plannedCamera(level, box, px + 1, y + 2, bz1 - 1, Direction.WEST);
    }

    /**
     * Endymion cameras. Inside: on the core casing, facing out over the lobby (all four faces) and over every deck
     * (one face per deck, picked so no stair step runs under or through the camera). Outside: four lamp posts on the
     * plaza diagonals, each with two cameras looking out over the plaza.
     */
    private void endymionSecurity(WorldGenLevel level, BoundingBox box, int gx, int gz) {
        // Middle cell of each stair-ring face: ring index, offset from the centre, wall (the casing) behind it.
        int[] faceIndex = {2, 6, 10, 14};
        int[][] faceCell = {{0, -2}, {2, 0}, {0, 2}, {-2, 0}};
        Direction[] toCasing = {Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST};
        for (int f = 0; f < 4; f++) {
            // Lobby: height 4, or 7 where a step passes at 2..4.
            int h = stairFree(4, faceIndex[f]) ? 4 : 7;
            plannedCamera(level, box, gx + faceCell[f][0], cityY + h, gz + faceCell[f][1], toCasing[f]);
        }
        for (int deck = 10; deck <= ENDYMION_STAIR_TOP; deck += 10) {
            int h = deck + 3;
            for (int k = 0; k < 4; k++) {
                int f = (deck / 10 + k) % 4; // rotate the preferred face from deck to deck
                if (stairFree(h, faceIndex[f])) {
                    plannedCamera(level, box, gx + faceCell[f][0], cityY + h, gz + faceCell[f][1], toCasing[f]);
                    break;
                }
            }
        }
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                int px = gx + 18 * sx, pz = gz + 18 * sz;
                for (int y = cityY; y < cityY + 4; y++) {
                    set(level, box, px, y, pz, s(ModBlocks.CITY_CONCRETE));
                }
                set(level, box, px, cityY + 4, pz, s(ModBlocks.LIGHT_PANEL));
                plannedCamera(level, box, px + sx, cityY + 3, pz, sx > 0 ? Direction.WEST : Direction.EAST);
                plannedCamera(level, box, px, cityY + 3, pz + sz, sz > 0 ? Direction.NORTH : Direction.SOUTH);
            }
        }
    }

    /** True when no Endymion stair step is in ring cell {@code a} at height h or within the two blocks below it. */
    private static boolean stairFree(int h, int a) {
        int d = Math.floorMod(h - a, 16);
        return d > 2;
    }

    /** Camera on a wall cell the plan guarantees solid (no neighbour-chunk read, so chunk order can't drop it). */
    private void plannedCamera(WorldGenLevel level, BoundingBox box, int x, int y, int z, Direction toWall) {
        spawn(level, box, ModEntityTypes.SECURITY_CAMERA.get(), x + 0.5,
                y + org.academycraft.academycraft.entity.robot.SecurityCameraEntity.MOUNT_HEIGHT, z + 0.5, c -> c.mount(toWall));
    }

    /** Semi-ruin center: wrecked plaza guarded by the Heavy Mech, floor turrets, two good chests. */
    private void bossPlaza(WorldGenLevel level, BoundingBox box, RandomSource random) {
        int c = (IN0 + IN1) / 2;
        for (int lx = IN0; lx <= IN1; lx++) {
            for (int lz = IN0; lz <= IN1; lz++) {
                int x = lx0() + lx, z = lz0() + lz;
                double h = hash(x, 0, z, 80);
                set(level, box, x, cityY - 1, z, h < 0.2 ? s(ModBlocks.CRACKED_CITY_CONCRETE) : h < 0.3 ? s(Blocks.GRAVEL) : s(ModBlocks.ASPHALT));
            }
        }
        // Collapsed tower stump in one corner.
        keptFloors = 2;
        floors = 6;
        intactRoof = false;
        style = 0;
        bx0 = lx0() + IN0 + 1;
        bz0 = lz0() + IN0 + 1;
        bx1 = bx0 + 8;
        bz1 = bz0 + 8;
        int y0 = cityY;
        for (int x = bx0; x <= bx1; x++) {
            for (int z = bz0; z <= bz1; z++) {
                boolean edge = x == bx0 || x == bx1 || z == bz0 || z == bz1;
                if (!edge) {
                    continue;
                }
                int top = y0 + 3 + (int) (hash(x, 0, z, 81) * 6);
                for (int y = y0; y < top; y++) {
                    set(level, box, x, y, z, decayWall(x, y, z, s(ModBlocks.CITY_CONCRETE), false));
                }
            }
        }
        chest(level, box, random, bx0 + 2, cityY, bz0 + 2, Direction.SOUTH);
        chest(level, box, random, lx0() + IN1 - 2, cityY, lz0() + IN1 - 2, Direction.NORTH);
        spawn(level, box, ModEntityTypes.HEAVY_MECH.get(), lx0() + c + 0.5, cityY, lz0() + c + 0.5, m -> {
        });
        mountTurret(level, box, lx0() + IN1 - 3, cityY, lz0() + c, Direction.DOWN);
        mountTurret(level, box, lx0() + c, cityY, lz0() + IN1 - 3, Direction.DOWN);
    }

    // ---- inhabitants ----------------------------------------------------------------------------------

    /** Street population of an ordinary lot (semi-ruin: hostile patrols; working: canon city robots). */
    private void lotPopulation(WorldGenLevel level, BoundingBox box) {
        double a = hash(1, 2, 3, 90), b = hash(4, 5, 6, 91), p = hash(7, 8, 9, 92);
        int along = 8 + (int) (p * 20);
        switch (kind) {
            case WORKING -> {
                if (a < 0.4) {
                    spawn(level, box, ModEntityTypes.CITY_SECURITY_ROBOT.get(), lx0() + ROAD + 1.5, cityY, lz0() + along + 0.5, m -> {
                    });
                }
                if (b < 0.45) {
                    spawn(level, box, ModEntityTypes.CLEANING_ROBOT.get(), lx0() + along + 0.5, cityY, lz0() + ROAD + 1.5, m -> {
                    });
                }
                // People: students on the sidewalks, sometimes a Judgment patrol.
                double c = hash(2, 4, 6, 93), d = hash(3, 5, 7, 94), e = hash(8, 6, 4, 95);
                if (c < 0.7) {
                    spawn(level, box, ModEntityTypes.STUDENT.get(), lx0() + ROAD + 1.5, cityY, lz0() + 8 + (int) (d * 20) + 0.5, m -> {
                    });
                }
                if (d < 0.4) {
                    spawn(level, box, ModEntityTypes.STUDENT.get(), lx0() + 8 + (int) (e * 20) + 0.5, cityY, lz0() + ROAD + 1.5, m -> {
                    });
                }
                if (e < 0.12) {
                    spawn(level, box, ModEntityTypes.JUDGMENT.get(), lx0() + ROAD + 1.5, cityY, lz0() + 20.5, m -> {
                    });
                }
            }
            case SEMI_RUIN -> {
                spawnGuard(level, box, a < 0.35, lx0() + 2.5, cityY, lz0() + along + 0.5);
                if (b < 0.3) {
                    spawn(level, box, ModEntityTypes.PATROL_DRONE.get(), lx0() + along + 0.5, cityY + 6, lz0() + 2.5, m -> {
                    });
                }
                if (p < 0.25) {
                    // Floor turret hidden under the sidewalk.
                    mountTurret(level, box, lx0() + ROAD, cityY, lz0() + along, Direction.DOWN);
                }
            }
            default -> {
            }
        }
    }

    /** Semi-ruin security bot, or its ranged gunner variant. */
    private void spawnGuard(WorldGenLevel level, BoundingBox box, boolean gunner, double x, int y, double z) {
        if (gunner) {
            spawn(level, box, ModEntityTypes.SECURITY_GUNNER.get(), x, y, z, m -> {
            });
        } else {
            spawn(level, box, ModEntityTypes.SECURITY_BOT.get(), x, y, z, m -> {
            });
        }
    }

    private <T extends Mob> void spawn(WorldGenLevel level, BoundingBox box, EntityType<T> type, double x, double y, double z,
                                       Consumer<T> init) {
        if (!box.isInside(Mth.floor(x), Mth.floor(y), Mth.floor(z))) {
            return;
        }
        T mob = type.create(level.getLevel());
        if (mob == null) {
            return;
        }
        mob.moveTo(x, y, z, (float) (hash(Mth.floor(x), Mth.floor(y), Mth.floor(z), 99) * 360), 0);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.STRUCTURE, null);
        init.accept(mob);
        mob.setPersistenceRequired();
        level.addFreshEntityWithPassengers(mob);
    }
}
