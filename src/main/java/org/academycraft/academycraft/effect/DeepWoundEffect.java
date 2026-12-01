package org.academycraft.academycraft.effect;

import java.util.Set;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.EffectCure;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import org.academycraft.academycraft.Academycraft;

/**
 * "Deep Wound" -- Teleporter Flesh Ripping (user 2026-12-01: "wounds that don't heal"): while it lasts the creature
 * can't be healed at all -- natural regeneration, Regeneration / Instant Health, food, golden apples, ability heals
 * (every heal goes through {@link LivingHealEvent}). Milk / Honey don't cure it (no cures); only time does.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class DeepWoundEffect extends MobEffect {

    public DeepWoundEffect() {
        super(MobEffectCategory.HARMFUL, 0x8A0303);
    }

    @Override
    public void fillEffectCures(Set<EffectCure> cures, MobEffectInstance instance) {
        // no cures: the wound closes only with time
    }

    @SubscribeEvent
    public static void onHeal(LivingHealEvent event) {
        if (event.getEntity().hasEffect(ModMobEffects.DEEP_WOUND)) {
            event.setCanceled(true);
        }
    }
}
