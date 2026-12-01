package org.academycraft.academycraft.entity.robot;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import org.academycraft.academycraft.Academycraft;

/**
 * Robots are machines (user 2026-12-01): they can't be healed -- no potions (Instant Health / Regeneration), no
 * natural regeneration, no ability heals (every heal goes through {@link LivingHealEvent}) -- and poison does nothing
 * to them. Applies to everything in {@code #academycraft:robots}.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class RobotBody {

    public static final TagKey<EntityType<?>> ROBOTS =
            TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "robots"));

    private RobotBody() {
    }

    public static boolean isRobot(Entity e) {
        return e.getType().is(ROBOTS);
    }

    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        if (isRobot(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEffect(MobEffectEvent.Applicable event) {
        if (isRobot(event.getEntity()) && event.getEffectInstance().getEffect().is(MobEffects.POISON)) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }
}
