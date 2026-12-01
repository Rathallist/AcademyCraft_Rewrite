package org.academycraft.academycraft.ability.vanilla.vecmanip;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.academycraft.academycraft.Academycraft;

/**
 * Light Block / Sound Block runtime (ZoneSkill). Light zones blind everyone inside but the caster; sound zones and
 * silenced creatures make no sound (PlayLevelSoundEvent cancelled) and no vibration (VanillaGameEvent cancelled --
 * sculk sensors, the Warden). Silencing also sets the entity's own "silent" flag, restored afterwards.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class VecManipZones {

    public static final double RADIUS = 6;

    private record Zone(ResourceKey<Level> dim, Vec3 center, long until, boolean light, UUID owner) {
    }

    private record Silence(long until, boolean wasSilent) {
    }

    private static final List<Zone> ZONES = new ArrayList<>();
    private static final Map<UUID, Silence> SILENCED = new HashMap<>();

    private VecManipZones() {
    }

    public static void addZone(ServerLevel level, Vec3 center, int ticks, boolean light, UUID owner) {
        ZONES.add(new Zone(level.dimension(), center, level.getGameTime() + ticks, light, owner));
    }

    public static void silence(Entity e, int ticks) {
        Silence prev = SILENCED.get(e.getUUID());
        SILENCED.put(e.getUUID(), new Silence(e.level().getGameTime() + ticks, prev != null ? prev.wasSilent() : e.isSilent()));
        e.setSilent(true);
    }

    private static boolean inSoundZone(Level level, Vec3 pos) {
        for (Zone z : ZONES) {
            if (!z.light() && z.dim() == level.dimension() && z.center().distanceToSqr(pos) <= RADIUS * RADIUS) {
                return true;
            }
        }
        return false;
    }

    private static boolean silenced(Entity e) {
        Silence s = SILENCED.get(e.getUUID());
        return s != null && e.level().getGameTime() < s.until();
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        long now = server.overworld().getGameTime();
        ZONES.removeIf(z -> now >= z.until());
        for (Zone z : ZONES) {
            ServerLevel level = server.getLevel(z.dim());
            if (level == null || now % 10 != 0) {
                continue;
            }
            Vec3 c = z.center();
            for (int i = 0; i < 12; i++) { // boundary ring so people see the zone
                double a = level.random.nextDouble() * Math.PI * 2;
                level.sendParticles(z.light() ? ParticleTypes.SQUID_INK : ParticleTypes.NOTE, c.x + Math.cos(a) * RADIUS, c.y + 0.5,
                        c.z + Math.sin(a) * RADIUS, 1, 0, 0.3, 0, 0);
            }
            if (z.light()) {
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(RADIUS),
                        e -> !e.getUUID().equals(z.owner()) && e.position().distanceToSqr(c) <= RADIUS * RADIUS)) {
                    e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false));
                    e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false));
                }
            } else {
                for (Entity e : level.getEntities((Entity) null, new AABB(c, c).inflate(RADIUS), e -> e.position().distanceToSqr(c) <= RADIUS * RADIUS)) {
                    silence(e, 20); // refreshed while inside
                }
            }
        }
        if (now % 10 == 0 && !SILENCED.isEmpty()) {
            for (Iterator<Map.Entry<UUID, Silence>> it = SILENCED.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<UUID, Silence> en = it.next();
                if (now < en.getValue().until()) {
                    continue;
                }
                for (ServerLevel level : server.getAllLevels()) {
                    Entity e = level.getEntity(en.getKey());
                    if (e != null) {
                        e.setSilent(en.getValue().wasSilent());
                        break;
                    }
                }
                it.remove();
            }
        }
    }

    /** No vibrations from silenced creatures or inside a sound zone. */
    @SubscribeEvent
    public static void onGameEvent(VanillaGameEvent event) {
        if (ZONES.isEmpty() && SILENCED.isEmpty()) {
            return;
        }
        Entity cause = event.getCause();
        if (cause != null && silenced(cause) || inSoundZone(event.getLevel(), event.getEventPosition())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onSoundAtEntity(PlayLevelSoundEvent.AtEntity event) {
        if (!SILENCED.isEmpty() && silenced(event.getEntity()) || !ZONES.isEmpty() && inSoundZone(event.getLevel(), event.getEntity().position())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onSoundAtPosition(PlayLevelSoundEvent.AtPosition event) {
        if (!ZONES.isEmpty() && inSoundZone(event.getLevel(), event.getPosition())) {
            event.setCanceled(true);
        }
    }
}
