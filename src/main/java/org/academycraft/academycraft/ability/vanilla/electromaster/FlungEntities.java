package org.academycraft.academycraft.ability.vanilla.electromaster;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModDamageTypes;

/**
 * Creatures/robots thrown by Magnetic Manipulation (and its Magnet Cannon combo) are real projectiles now (user
 * feedback: they dealt and took no damage): for up to {@link #MAX_TICKS} the thrown entity hits the first living
 * thing it touches (full damage to it, half to itself), or takes half damage itself when it slams into a wall or the
 * ground at speed.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class FlungEntities {

    private static final int MAX_TICKS = 60;
    private static final double IMPACT_SPEED = 0.45;

    private record Flight(Player owner, float damage, int[] age, double[] lastSpeed) {
    }

    private static final Map<LivingEntity, Flight> FLYING = new ConcurrentHashMap<>();

    private FlungEntities() {
    }

    public static void track(LivingEntity thrown, Player owner, float damage) {
        FLYING.put(thrown, new Flight(owner, damage, new int[]{0}, new double[]{thrown.getDeltaMovement().length()}));
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        Iterator<Map.Entry<LivingEntity, Flight>> it = FLYING.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            LivingEntity body = e.getKey();
            Flight f = e.getValue();
            if (!body.isAlive() || ++f.age()[0] > MAX_TICKS) {
                it.remove();
                continue;
            }
            // Hit someone on the way.
            Entity victim = null;
            for (LivingEntity other : body.level().getEntitiesOfClass(LivingEntity.class, body.getBoundingBox().inflate(0.3),
                    o -> o != body && o != f.owner() && o.isAlive() && !o.isSpectator())) {
                victim = other;
                break;
            }
            if (victim != null && f.lastSpeed()[0] > 0.2) {
                victim.hurt(ModDamageTypes.magnetic(body, f.owner()), f.damage());
                body.hurt(ModDamageTypes.magnetic(body, f.owner()), f.damage() * 0.5f);
                it.remove();
                continue;
            }
            // Slammed into a wall / the ground at speed.
            if (f.age()[0] > 2 && (body.horizontalCollision || body.onGround()) && f.lastSpeed()[0] > IMPACT_SPEED) {
                body.hurt(ModDamageTypes.magnetic(body, f.owner()), f.damage() * 0.5f);
                it.remove();
                continue;
            }
            if (f.age()[0] > 2 && body.onGround()) {
                it.remove(); // landed softly
                continue;
            }
            f.lastSpeed()[0] = body.getDeltaMovement().length();
        }
    }
}
