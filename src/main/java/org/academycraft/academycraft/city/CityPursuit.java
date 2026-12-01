package org.academycraft.academycraft.city;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.entity.ModEntityTypes;
import org.academycraft.academycraft.entity.robot.CitySecurityRobotEntity;

/**
 * Code Red: while a RED player is inside any working city, reinforcement waves converge on them every
 * {@link CityTuning#WAVE_INTERVAL} ticks -- {@link CityTuning#WAVE_SIZE} security robots (flagged as pursuers, so
 * they can despawn) + a patrol drone, spawned on open ground 18-28 blocks away inside the city, capped at
 * {@link CityTuning#MAX_PURSUERS} live pursuers, + 2 Anti-Skill + esper hunters by bad reputation
 * ({@link CityTuning#esperWave}). Later: powered suits.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class CityPursuit {

    private static final Map<UUID, Long> NEXT_WAVE = new HashMap<>();

    private CityPursuit() {
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 0
                || player.isCreative() || player.isSpectator() || !player.isAlive()) {
            return;
        }
        if (CityCrimes.codeOf(player) != AlertCode.RED) {
            NEXT_WAVE.remove(player.getUUID());
            return;
        }
        ServerLevel level = player.serverLevel();
        if (!CityZones.inWorkingCity(level, player.blockPosition())) {
            return;
        }
        long now = level.getGameTime();
        Long next = NEXT_WAVE.get(player.getUUID());
        if (next == null) {
            // Entering a city while RED: first wave after a short grace period.
            NEXT_WAVE.put(player.getUUID(), now + 200);
            return;
        }
        if (now < next) {
            return;
        }
        NEXT_WAVE.put(player.getUUID(), now + CityTuning.WAVE_INTERVAL);
        int live = level.getEntitiesOfClass(CitySecurityRobotEntity.class, new AABB(player.blockPosition()).inflate(64),
                r -> r.isPursuer() && r.isAlive()).size();
        int toSpawn = Math.min(CityTuning.WAVE_SIZE, CityTuning.MAX_PURSUERS - live);
        if (toSpawn <= 0) {
            return;
        }
        RandomSource rng = player.getRandom();
        int spawned = 0;
        for (int attempt = 0; attempt < 16 && spawned < toSpawn; attempt++) {
            BlockPos at = groundSpot(level, player, rng);
            if (at == null) {
                continue;
            }
            CitySecurityRobotEntity robot = ModEntityTypes.CITY_SECURITY_ROBOT.get().create(level);
            if (robot == null) {
                continue;
            }
            robot.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, rng.nextFloat() * 360f, 0);
            robot.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.REINFORCEMENT, null);
            robot.makePursuer(player);
            level.addFreshEntity(robot);
            spawned++;
        }
        if (spawned > 0) {
            // Anti-Skill officers join the wave (they replaced the hostile semi-ruin drones, which also attacked
            // uninvolved players in multiplayer). Non-lethal: see Subdue.
            for (int k = 0; k < 2; k++) {
                BlockPos at = groundSpot(level, player, rng);
                if (at == null) {
                    continue;
                }
                var officer = ModEntityTypes.ANTI_SKILL.get().create(level);
                if (officer != null) {
                    officer.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, rng.nextFloat() * 360f, 0);
                    officer.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.REINFORCEMENT, null);
                    officer.makePursuer(player);
                    level.addFreshEntity(officer);
                }
            }
            // Esper hunters (Electromaster students, level by bad reputation), capped per player.
            int liveEspers = level.getEntitiesOfClass(org.academycraft.academycraft.entity.npc.EsperHunterEntity.class,
                    new AABB(player.blockPosition()).inflate(64), e -> e.isPursuer() && e.isAlive()).size();
            for (int lvl : CityTuning.esperWave(player.getData(org.academycraft.academycraft.ability.ModAttachments.CITY_REPUTATION).bad())) {
                if (liveEspers >= CityTuning.MAX_ESPERS) {
                    break;
                }
                BlockPos at = groundSpot(level, player, rng);
                var esper = at == null ? null : ModEntityTypes.ESPER_HUNTER.get().create(level);
                if (esper != null) {
                    esper.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, rng.nextFloat() * 360f, 0);
                    esper.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.REINFORCEMENT, null);
                    esper.setEsperLevel(lvl);
                    esper.makePursuer(player);
                    level.addFreshEntity(esper);
                    liveEspers++;
                }
            }
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("city.academycraft.reinforcements")
                    .withStyle(net.minecraft.ChatFormatting.RED, net.minecraft.ChatFormatting.BOLD), true);
        }
    }

    /** Open, standable ground inside the city at 18-28 blocks from the player (surface; rooftops allowed). */
    private static BlockPos groundSpot(ServerLevel level, ServerPlayer player, RandomSource rng) {
        double a = rng.nextDouble() * Math.PI * 2;
        double d = CityTuning.WAVE_MIN_DIST + rng.nextDouble() * (CityTuning.WAVE_MAX_DIST - CityTuning.WAVE_MIN_DIST);
        int x = (int) Math.floor(player.getX() + Math.cos(a) * d), z = (int) Math.floor(player.getZ() + Math.sin(a) * d);
        if (!level.hasChunkAt(new BlockPos(x, 0, z))) {
            return null;
        }
        // Prefer street level near the player's height over rooftops: scan down from a bit above the player.
        for (int y = (int) player.getY() + 4; y > player.getY() - 12; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            if (level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)
                    && level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()) {
                return CityZones.inWorkingCity(level, pos) ? pos : null;
            }
        }
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos pos = new BlockPos(x, top, z);
        return CityZones.inWorkingCity(level, pos) ? pos : null;
    }

    @SubscribeEvent
    public static void onLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        NEXT_WAVE.remove(event.getEntity().getUUID());
    }
}
