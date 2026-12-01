package org.academycraft.academycraft.sound;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.academycraft.academycraft.Academycraft;

public final class ModSounds {

    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, Academycraft.MODID);

    // cn.academy.Resources.sound("entity.flipcoin") -- played when a Coin is tossed.
    /** Phase 6 assault rifle shot (the Fate addon's Calico M950 sound, user 2026-11-15). */
    public static final DeferredHolder<SoundEvent, SoundEvent> GUN_RIFLE_SHOT = SOUND_EVENTS.register("gun.rifle_shot",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "gun.rifle_shot")));

    public static final DeferredHolder<SoundEvent, SoundEvent> FLIPCOIN = SOUND_EVENTS.register("entity.flipcoin",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "entity.flipcoin")));

    // cn.academy.Resources.sound("em.arc_weak") -- Electromaster's Arc Generation skill (see
    // ability.vanilla.electromaster.skill.ArcGenSkill).
    public static final DeferredHolder<SoundEvent, SoundEvent> EM_ARC_WEAK = SOUND_EVENTS.register("em.arc_weak",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "em.arc_weak")));

    // cn.academy.Resources.sound("em.arc_strong") -- Electromaster's Thunder Bolt skill (see
    // ability.vanilla.electromaster.skill.ThunderBoltSkill); the original's real single-press "big
    // zap" sound, distinct from arc_gen's smaller em.arc_weak.
    public static final DeferredHolder<SoundEvent, SoundEvent> EM_ARC_STRONG = SOUND_EVENTS.register("em.arc_strong",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "em.arc_strong")));

    // cn.academy.Resources.sound("em.charge_loop") -- Electromaster's Current Charging skill (see
    // ability.vanilla.electromaster.skill.CurrentChargingSkill), played as a real stoppable loop
    // (see client.CurrentChargingSoundInstance) the same way MACHINE_IMAG_FUSOR_WORK already is.
    public static final DeferredHolder<SoundEvent, SoundEvent> EM_CHARGE_LOOP = SOUND_EVENTS.register("em.charge_loop",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "em.charge_loop")));

    // cn.academy.Resources.sound("em.intensify_loop") -- the original's BodyIntensify loop, reused for
    // Body Stimulation's continuous "electricity running over your body" hum (client.BodyStimulationSounds).
    public static final DeferredHolder<SoundEvent, SoundEvent> EM_INTENSIFY_LOOP = SOUND_EVENTS.register("em.intensify_loop",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "em.intensify_loop")));

    // cn.academy.Resources.sound("em.lf_loop") -- low-frequency hum, used for Ion Sheath's shell.
    public static final DeferredHolder<SoundEvent, SoundEvent> EM_LF_LOOP = SOUND_EVENTS.register("em.lf_loop",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "em.lf_loop")));

    // cn.academy.Resources.sound("em.railgun") -- Railgun's firing sound (see RailgunSkill).
    public static final DeferredHolder<SoundEvent, SoundEvent> EM_RAILGUN = SOUND_EVENTS.register("em.railgun",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "em.railgun")));

    // cn.academy's "machine.imag_fusor_work" -- looped while TileImagFusor.isActionBlocked() is
    // false in the original (a real TileEntitySound loop). This port plays a real, stoppable loop
    // too (see client.ImagFusorSoundInstance/ImagFusorSounds) -- registered as an ordinary
    // SoundEvent like FLIPCOIN/EM_ARC_WEAK either way; "looping" here is a property of the
    // SoundInstance that plays it, not the SoundEvent itself.
    public static final DeferredHolder<SoundEvent, SoundEvent> MACHINE_IMAG_FUSOR_WORK = SOUND_EVENTS.register("machine.imag_fusor_work",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "machine.imag_fusor_work")));

    // Media Player tracks (see item.MediaTrackItem / client.MediaPlayerState). The original
    // (cn.academy.misc.media.MediaManager) decoded these itself via jorbis for full seek/pause
    // control rather than routing through Minecraft's own sound system -- this port instead
    // registers them as ordinary SoundEvents (same pattern as FLIPCOIN above), which is why
    // playback here is play/stop rather than true seekable pause/resume (see MediaPlayerState's
    // class doc).
    public static final DeferredHolder<SoundEvent, SoundEvent> MEDIA_ONLY_MY_RAILGUN = SOUND_EVENTS.register("media.only_my_railgun",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "media.only_my_railgun")));
    public static final DeferredHolder<SoundEvent, SoundEvent> MEDIA_LEVEL5_JUDGELIGHT = SOUND_EVENTS.register("media.level5_judgelight",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "media.level5_judgelight")));
    public static final DeferredHolder<SoundEvent, SoundEvent> MEDIA_SISTERS_NOISE = SOUND_EVENTS.register("media.sisters_noise",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "media.sisters_noise")));

    // ---- Meltdowner: original AcademyCraft 1.1.6 md/* sounds ----
    // Teleporter (original tp/* sounds, 2026-12-01).
    public static final DeferredHolder<SoundEvent, SoundEvent> TP_TP = SOUND_EVENTS.register("tp.tp",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "tp.tp")));
    public static final DeferredHolder<SoundEvent, SoundEvent> TP_PRE = SOUND_EVENTS.register("tp.tp_pre",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "tp.tp_pre")));
    public static final DeferredHolder<SoundEvent, SoundEvent> TP_GUTS = SOUND_EVENTS.register("tp.guts",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "tp.guts")));
    public static final DeferredHolder<SoundEvent, SoundEvent> TP_SHIFT = SOUND_EVENTS.register("tp.tp_shift",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "tp.tp_shift")));
    public static final DeferredHolder<SoundEvent, SoundEvent> TP_FLASHING = SOUND_EVENTS.register("tp.tp_flashing",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "tp.tp_flashing")));
    public static final DeferredHolder<SoundEvent, SoundEvent> MD_BALLSHOOT = SOUND_EVENTS.register("md.ballshoot",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "md.ballshoot")));
    public static final DeferredHolder<SoundEvent, SoundEvent> MD_MD_CHARGE = SOUND_EVENTS.register("md.md_charge",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "md.md_charge")));
    public static final DeferredHolder<SoundEvent, SoundEvent> MD_MELTDOWNER = SOUND_EVENTS.register("md.meltdowner",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "md.meltdowner")));
    public static final DeferredHolder<SoundEvent, SoundEvent> MD_RAY_SMALL = SOUND_EVENTS.register("md.ray_small",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "md.ray_small")));
    public static final DeferredHolder<SoundEvent, SoundEvent> MD_SHIELD_LOOP = SOUND_EVENTS.register("md.shield_loop",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "md.shield_loop")));
    public static final DeferredHolder<SoundEvent, SoundEvent> MD_SHIELD_STARTUP = SOUND_EVENTS.register("md.shield_startup",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "md.shield_startup")));
    public static final DeferredHolder<SoundEvent, SoundEvent> MD_SIMPLE_CHARGE = SOUND_EVENTS.register("md.simple_charge",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "md.simple_charge")));

    // Silicon Barn shattering (original entity.silbarn_heavy / _light).
    public static final DeferredHolder<SoundEvent, SoundEvent> SILBARN_HEAVY = SOUND_EVENTS.register("entity.silbarn_heavy",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "entity.silbarn_heavy")));
    public static final DeferredHolder<SoundEvent, SoundEvent> SILBARN_LIGHT = SOUND_EVENTS.register("entity.silbarn_light",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "entity.silbarn_light")));

    private ModSounds() {
    }

    /** Original vecmanip.storm_wing sound (AcademyCraft 1.1.6 assets). */
    public static final DeferredHolder<SoundEvent, SoundEvent> VM_STORM_WING = SOUND_EVENTS.register("vecmanip.storm_wing",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "vecmanip.storm_wing")));

    /** Original vecmanip.vec_reflection sound (AcademyCraft 1.1.6 assets). */
    public static final DeferredHolder<SoundEvent, SoundEvent> VM_VEC_REFLECTION = SOUND_EVENTS.register("vecmanip.vec_reflection",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "vecmanip.vec_reflection")));

    /** Original vecmanip.groundshock sound (AcademyCraft 1.1.6 assets). */
    public static final DeferredHolder<SoundEvent, SoundEvent> VM_GROUNDSHOCK = SOUND_EVENTS.register("vecmanip.groundshock",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "vecmanip.groundshock")));

    /** Original vecmanip.vec_deviation sound (AcademyCraft 1.1.6 assets). */
    public static final DeferredHolder<SoundEvent, SoundEvent> VM_VEC_DEVIATION = SOUND_EVENTS.register("vecmanip.vec_deviation",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "vecmanip.vec_deviation")));

    /** Original vecmanip.vec_accel sound (AcademyCraft 1.1.6 assets). */
    public static final DeferredHolder<SoundEvent, SoundEvent> VM_VEC_ACCEL = SOUND_EVENTS.register("vecmanip.vec_accel",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "vecmanip.vec_accel")));

    /** Original vecmanip.plasma_cannon (charging loop) / plasma_cannon_t (fully charged) sounds. */
    public static final DeferredHolder<SoundEvent, SoundEvent> VM_PLASMA_CANNON = SOUND_EVENTS.register("vecmanip.plasma_cannon",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "vecmanip.plasma_cannon")));
    public static final DeferredHolder<SoundEvent, SoundEvent> VM_PLASMA_CANNON_T = SOUND_EVENTS.register("vecmanip.plasma_cannon_t",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "vecmanip.plasma_cannon_t")));

    /** Kinetic Earth's first strike: synthesized "aberration" impact sting (bass crack + crushed, stuttering sweep). */
    public static final DeferredHolder<SoundEvent, SoundEvent> VM_KINETIC_IMPACT = SOUND_EVENTS.register("vecmanip.kinetic_impact",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "vecmanip.kinetic_impact")));
}
