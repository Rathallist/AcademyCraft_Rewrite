package org.academycraft.academycraft.effect;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.academycraft.academycraft.Academycraft;

/** The mod's mob effects (first one: {@link DataWipedEffect}). */
public final class ModMobEffects {

    public static final DeferredRegister<MobEffect> MOB_EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, Academycraft.MODID);

    public static final DeferredHolder<MobEffect, DataWipedEffect> DATA_WIPED = MOB_EFFECTS.register("data_wiped", DataWipedEffect::new);
    /** Teleporter Flesh Ripping: no healing while it lasts. */
    public static final DeferredHolder<MobEffect, DeepWoundEffect> DEEP_WOUND = MOB_EFFECTS.register("deep_wound", DeepWoundEffect::new);

    private ModMobEffects() {
    }
}
