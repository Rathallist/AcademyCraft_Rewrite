package org.academycraft.academycraft.command;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.entity.ModEntityTypes;
import org.academycraft.academycraft.entity.npc.EsperHunterEntity;

/**
 * {@code /academycraft esper test} (op, dev): an esper hunter of each level (1-3) attacks a NoAI iron golem 10 blocks
 * away for 300 ticks; logs damage dealt and railgun beams seen ({@code ESPERTEST}). Level 3 should deal clearly
 * more (thunder + railgun), level 2 more than level 1 (thunder).
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class EsperTestCommand {

    private record Pending(int level, EsperHunterEntity esper, IronGolem golem, float before, long at) {
    }

    private static final List<Pending> PENDING = new ArrayList<>();

    private EsperTestCommand() {
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("academycraft").requires(s -> s.hasPermission(2))
                .then(Commands.literal("esper").then(Commands.literal("test").executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    // Own flat arena (stone floor at y 120, open air above): natural terrain near spawn is water, where
                    // retreat paths fail and results mean nothing.
                    Vec3 base = new Vec3(8, 121, 8);
                    for (int x = -18; x <= 44; x++) {
                        for (int z = -18; z <= 34; z++) {
                            level.setBlock(new net.minecraft.core.BlockPos(x, 120, z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
                        }
                    }
                    for (int l = 1; l <= 3; l++) {
                        Vec3 p = base.add((l - 1) * 12, 0, 0); // inside the arena and the test world's force-loaded chunks
                        IronGolem golem = EntityType.IRON_GOLEM.create(level);
                        EsperHunterEntity esper = ModEntityTypes.ESPER_HUNTER.get().create(level);
                        // On the surface (spawning in mid-air let them fall apart onto uneven ground).
                        int gx = (int) Math.floor(p.x), gz = (int) Math.floor(p.z);
                        int gy = 121, ey = 121;
                        golem.moveTo(gx + 0.5, gy, gz + 10.5, 180f, 0f);
                        golem.setNoAi(true);
                        esper.moveTo(gx + 0.5, ey, gz + 0.5, 0f, 0f);
                        esper.finalizeSpawn(level, level.getCurrentDifficultyAt(esper.blockPosition()), MobSpawnType.COMMAND, null);
                        esper.setEsperLevel(l);
                        level.addFreshEntity(golem);
                        level.addFreshEntity(esper);
                        esper.setTarget(golem);
                        PENDING.add(new Pending(l, esper, golem, golem.getHealth(), level.getGameTime() + 300));
                    }
                    ctx.getSource().sendSuccess(() -> Component.literal("Esper test running; results in 300 ticks (log ESPERTEST)"), false);
                    return 1;
                }))));
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) {
            return;
        }
        long now = event.getServer().overworld().getGameTime();
        PENDING.removeIf(p -> {
            if (p.esper().getTarget() != p.golem() && p.golem().isAlive()) {
                p.esper().setTarget(p.golem()); // keep it on the dummy
            }
            if (now < p.at()) {
                return false;
            }
            String msg = "ESPERTEST level " + p.level() + ": golem " + p.before() + " -> " + p.golem().getHealth()
                    + " (dealt " + (p.before() - p.golem().getHealth()) + ", name=" + (p.esper().getCustomName() == null ? null : p.esper().getCustomName().getString())
                    + ", hp=" + p.esper().getMaxHealth() + ", retreating=" + p.esper().isRetreating()
                    + ", distance=" + String.format("%.1f", p.esper().distanceTo(p.golem())) + ")";
            LogUtils.getLogger().info(msg);
            event.getServer().getPlayerList().broadcastSystemMessage(Component.literal(msg), false);
            p.golem().discard();
            p.esper().discard();
            return true;
        });
    }
}
