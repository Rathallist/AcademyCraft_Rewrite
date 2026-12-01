package org.academycraft.academycraft.effect;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.vanilla.electromaster.skill.BodyEffects;

/**
 * "Data Wiped" -- applied by Data Wipe to robots ({@code #academycraft:robots}): the robot's control system
 * is scrambled for the duration. Implemented as a real (saved) mob effect rather than a temporary
 * {@code setNoAi} flag, so a chunk unloading mid-stun can't leave a robot permanently frozen:
 * <ul>
 *   <li>movement speed -100% (attribute modifier, removed with the effect);</li>
 *   <li>every tick: navigation stopped, target cleared;</li>
 *   <li>any damage it would deal is cancelled (melee or projectiles it owns);</li>
 *   <li>bluish arc bursts crackle over it every half second (client {@code BodyEffectClient}).</li>
 * </ul>
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class DataWipedEffect extends MobEffect {

    public DataWipedEffect() {
        super(MobEffectCategory.HARMFUL, 0x5FA8FF);
        addAttributeModifier(Attributes.MOVEMENT_SPEED,
                ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "effect.data_wiped"), -1.0,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return true;
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity instanceof Mob mob) {
            mob.getNavigation().stop();
            mob.setTarget(null);
            mob.setAggressive(false);
        }
        if (!entity.level().isClientSide && entity.tickCount % 10 == 0) {
            BodyEffects.burst(entity, BodyEffects.ION_SHEATH, 0, 0);
        }
        return true;
    }

    /** A wiped robot can't hurt anything (including with projectiles it fired). */
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof LivingEntity attacker && attacker.hasEffect(ModMobEffects.DATA_WIPED)) {
            event.setCanceled(true);
        }
    }
}
