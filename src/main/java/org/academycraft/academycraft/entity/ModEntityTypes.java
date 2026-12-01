package org.academycraft.academycraft.entity;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.academycraft.academycraft.Academycraft;

public final class ModEntityTypes {

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, Academycraft.MODID);

    // .noSave() matches the original's own defensive readFromNBT (immediately kills itself and
    // drops a plain Coin item if it's ever somehow loaded from a save) -- this entity is purely
    // cosmetic and only ever meant to live a few seconds, so it's simpler to just never write it
    // to the chunk file in the first place. Size/tracking values match EntityCoinThrowing's own
    // setSize(0.2F, 0.2F); a short range and 1-tick update interval keep the toss animation smooth
    // since it only ever needs to be visible right next to its own owner.
    public static final DeferredHolder<EntityType<?>, EntityType<CoinThrowEntity>> COIN_THROW =
            ENTITY_TYPES.register("coin_throw", () -> EntityType.Builder.<CoinThrowEntity>of(CoinThrowEntity::new, MobCategory.MISC)
                    .sized(0.2f, 0.2f)
                    .noSave()
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("coin_throw"));

    // Purely cosmetic, lives ArcEffectEntity.LIFETIME_TICKS (10) ticks and never moves after spawn
    // -- .noSave() for the same reason as COIN_THROW, a short tracking range since it's small and
    // short-lived, 1-tick update interval so the flicker (see ArcEffectEntity.tick) stays smooth.
    public static final DeferredHolder<EntityType<?>, EntityType<ArcEffectEntity>> ARC_EFFECT =
            ENTITY_TYPES.register("arc_effect", () -> EntityType.Builder.<ArcEffectEntity>of(ArcEffectEntity::new, MobCategory.MISC)
                    .sized(0.1f, 0.1f)
                    .noSave()
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("arc_effect"));

    // Purely cosmetic, spawned once per ThunderClapSkill channel session and repositioned every
    // tick (see RippleMarkEntity's own doc) -- .noSave() for the same reason as ARC_EFFECT/
    // COIN_THROW, updateInterval(1) so viewers see it track the live aim point smoothly rather
    // than in visible steps, a wider tracking range than ARC_EFFECT since it can sit up to
    // ThunderClapSkill's own strike range away from the caster.
    public static final DeferredHolder<EntityType<?>, EntityType<RippleMarkEntity>> RIPPLE_MARK =
            ENTITY_TYPES.register("ripple_mark", () -> EntityType.Builder.<RippleMarkEntity>of(RippleMarkEntity::new, MobCategory.MISC)
                    .sized(1f, 0.1f)
                    .noSave()
                    .clientTrackingRange(12)
                    .updateInterval(1)
                    .build("ripple_mark"));

    // A real hovering/thrown block (see MagManipEntity's own doc) -- .noSave() same as the others
    // (its lifetime is always a short channel hold plus a few ticks of flight; losing one to a
    // server restart mid-hover is an acceptable, self-contained edge case). Sized 0.98x0.98,
    // matching vanilla's own EntityType.FALLING_BLOCK dimensions since it renders a real block the
    // same size. updateInterval(1) since it can move fast once launched.
    public static final DeferredHolder<EntityType<?>, EntityType<MagManipEntity>> MAG_MANIP =
            ENTITY_TYPES.register("mag_manip", () -> EntityType.Builder.<MagManipEntity>of(MagManipEntity::new, MobCategory.MISC)
                    .sized(0.98f, 0.98f)
                    .noSave()
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .build("mag_manip"));

    // Thrown iron_sand_jar (see IronSandJarEntity) -- snowball-sized/tracked exactly like vanilla's
    // own EntityType.SNOWBALL (0.25 box, range 4 chunks, update every 10 ticks).
    public static final DeferredHolder<EntityType<?>, EntityType<IronSandJarEntity>> IRON_SAND_JAR =
            ENTITY_TYPES.register("iron_sand_jar", () -> EntityType.Builder.<IronSandJarEntity>of(IronSandJarEntity::new, MobCategory.MISC)
                    .sized(0.25f, 0.25f)
                    .clientTrackingRange(4)
                    .updateInterval(10)
                    .build("iron_sand_jar"));

    // MagnetCannonSkill's slug -- small and fast, so 1-tick updates (like MAG_MANIP) to keep the
    // client's interpolation honest; .noSave() since it lives at most 3 seconds.
    public static final DeferredHolder<EntityType<?>, EntityType<MagnetSlugEntity>> MAGNET_SLUG =
            ENTITY_TYPES.register("magnet_slug", () -> EntityType.Builder.<MagnetSlugEntity>of(MagnetSlugEntity::new, MobCategory.MISC)
                    .sized(0.2f, 0.2f)
                    .noSave()
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("magnet_slug"));

    // IronSandSwordArmySkill's orbiting blades -- see IronSandBladeEntity. .noSave() + a refresh-or-
    // die TTL there means a relog/crash never leaves orphaned blades behind.
    public static final DeferredHolder<EntityType<?>, EntityType<IronSandBladeEntity>> IRON_SAND_BLADE =
            ENTITY_TYPES.register("iron_sand_blade", () -> EntityType.Builder.<IronSandBladeEntity>of(IronSandBladeEntity::new, MobCategory.MISC)
                    .sized(0.4f, 0.4f)
                    .noSave()
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("iron_sand_blade"));

    // MagnetCannonSkill's floating, spinning ammo while charging (see MagnetChargeEntity) -- the
    // renderer re-anchors it to the owner every frame, so updateInterval only matters for culling.
    public static final DeferredHolder<EntityType<?>, EntityType<MagnetChargeEntity>> MAGNET_CHARGE =
            ENTITY_TYPES.register("magnet_charge", () -> EntityType.Builder.<MagnetChargeEntity>of(MagnetChargeEntity::new, MobCategory.MISC)
                    .sized(0.3f, 0.3f)
                    .noSave()
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("magnet_charge"));

    // Railgun's beam visual (see RailgunBeamEntity) -- stationary, everything it needs is in the spawn
    // packet; wide tracking range since the beam is up to 64 blocks long and very visible.
    public static final DeferredHolder<EntityType<?>, EntityType<RailgunBeamEntity>> RAILGUN_BEAM =
            ENTITY_TYPES.register("railgun_beam", () -> EntityType.Builder.<RailgunBeamEntity>of(RailgunBeamEntity::new, MobCategory.MISC)
                    .sized(0.1f, 0.1f)
                    .noSave()
                    .clientTrackingRange(10)
                    .updateInterval(10)
                    .build("railgun_beam"));

    // CurrentWingSkill's electric wings (see CurrentWingEntity) -- re-anchored to the owner every frame.
    public static final DeferredHolder<EntityType<?>, EntityType<CurrentWingEntity>> CURRENT_WING =
            ENTITY_TYPES.register("current_wing", () -> EntityType.Builder.<CurrentWingEntity>of(CurrentWingEntity::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f)
                    .noSave()
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .build("current_wing"));

    // Pillar From Under's stone spears (see PillarSpikeEntity) -- visual only, everything in synced data.
    public static final DeferredHolder<EntityType<?>, EntityType<MdRayEntity>> MD_RAY =
            ENTITY_TYPES.register("md_ray", () -> EntityType.Builder.<MdRayEntity>of(MdRayEntity::new, MobCategory.MISC)
                    .sized(0.1f, 0.1f)
                    .noSave()
                    .clientTrackingRange(10)
                    .updateInterval(10)
                    .build("md_ray"));

    public static final DeferredHolder<EntityType<?>, EntityType<MdBallEntity>> MD_BALL =
            ENTITY_TYPES.register("md_ball", () -> EntityType.Builder.<MdBallEntity>of(MdBallEntity::new, MobCategory.MISC)
                    .sized(0.3f, 0.3f)
                    .noSave()
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("md_ball"));

    public static final DeferredHolder<EntityType<?>, EntityType<MdShieldEntity>> MD_SHIELD =
            ENTITY_TYPES.register("md_shield", () -> EntityType.Builder.<MdShieldEntity>of(MdShieldEntity::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f)
                    .noSave()
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("md_shield"));

    public static final DeferredHolder<EntityType<?>, EntityType<SilbarnEntity>> SILBARN =
            ENTITY_TYPES.register("silbarn", () -> EntityType.Builder.<SilbarnEntity>of(SilbarnEntity::new, MobCategory.MISC)
                    .sized(0.4f, 0.4f)
                    .noSave()
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("silbarn"));

    public static final DeferredHolder<EntityType<?>, EntityType<MdMineEntity>> MD_MINE =
            ENTITY_TYPES.register("md_mine", () -> EntityType.Builder.<MdMineEntity>of(MdMineEntity::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f)
                    .noSave()
                    .clientTrackingRange(8)
                    .updateInterval(20)
                    .build("md_mine"));

    public static final DeferredHolder<EntityType<?>, EntityType<PillarSpikeEntity>> PILLAR_SPIKE =
            ENTITY_TYPES.register("pillar_spike", () -> EntityType.Builder.<PillarSpikeEntity>of(PillarSpikeEntity::new, MobCategory.MISC)
                    .sized(0.9f, 1.0f)
                    .noSave()
                    .clientTrackingRange(8)
                    .updateInterval(20)
                    .build("pillar_spike"));

    // Redirection's ripple rings (see VecWaveEntity) -- visual only, direction = spawn yaw/pitch.
    public static final DeferredHolder<EntityType<?>, EntityType<VecWaveEntity>> VEC_WAVE =
            ENTITY_TYPES.register("vec_wave", () -> EntityType.Builder.<VecWaveEntity>of(VecWaveEntity::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f)
                    .noSave()
                    .clientTrackingRange(6)
                    .updateInterval(20)
                    .build("vec_wave"));

    // Radio Noise clones (see CloneEntity) -- the project's first SAVED entity: they persist with the
    // world (inventory, owner, mode), and the CloneRegistry SavedData tracks them while unloaded.
    public static final DeferredHolder<EntityType<?>, EntityType<CloneEntity>> CLONE =
            ENTITY_TYPES.register("clone", () -> EntityType.Builder.<CloneEntity>of(CloneEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .eyeHeight(1.62f)
                    .clientTrackingRange(10)
                    .build("clone"));

    // The real body left behind during a possession (see VacantBodyEntity) -- noSave: the real state
    // lives in the player's persisted PossessionData stash, never in this stand-in.
    public static final DeferredHolder<EntityType<?>, EntityType<VacantBodyEntity>> VACANT_BODY =
            ENTITY_TYPES.register("vacant_body", () -> EntityType.Builder.<VacantBodyEntity>of(VacantBodyEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .eyeHeight(1.62f)
                    .noSave()
                    .clientTrackingRange(10)
                    .build("vacant_body"));

    // ---- City robots (user design 2026-11-14), all in #academycraft:robots (Data Wipe targets) ----
    public static final DeferredHolder<EntityType<?>, EntityType<org.academycraft.academycraft.entity.robot.SecurityBotEntity>> SECURITY_BOT =
            ENTITY_TYPES.register("security_bot", () -> EntityType.Builder.<org.academycraft.academycraft.entity.robot.SecurityBotEntity>of(org.academycraft.academycraft.entity.robot.SecurityBotEntity::new, MobCategory.MONSTER)
                    .sized(0.7f, 1.95f)
                    .eyeHeight(1.65f)
                    .clientTrackingRange(10)
                    .build("security_bot"));

    public static final DeferredHolder<EntityType<?>, EntityType<org.academycraft.academycraft.entity.robot.SecurityGunnerEntity>> SECURITY_GUNNER =
            ENTITY_TYPES.register("security_gunner", () -> EntityType.Builder.<org.academycraft.academycraft.entity.robot.SecurityGunnerEntity>of(org.academycraft.academycraft.entity.robot.SecurityGunnerEntity::new, MobCategory.MONSTER)
                    .sized(0.7f, 1.95f)
                    .eyeHeight(1.65f)
                    .clientTrackingRange(10)
                    .build("security_gunner"));

    public static final DeferredHolder<EntityType<?>, EntityType<org.academycraft.academycraft.entity.robot.PatrolDroneEntity>> PATROL_DRONE =
            ENTITY_TYPES.register("patrol_drone", () -> EntityType.Builder.<org.academycraft.academycraft.entity.robot.PatrolDroneEntity>of(org.academycraft.academycraft.entity.robot.PatrolDroneEntity::new, MobCategory.MONSTER)
                    .sized(0.7f, 0.6f)
                    .eyeHeight(0.3f)
                    .clientTrackingRange(10)
                    .build("patrol_drone"));

    public static final DeferredHolder<EntityType<?>, EntityType<org.academycraft.academycraft.entity.robot.SentryTurretEntity>> SENTRY_TURRET =
            ENTITY_TYPES.register("sentry_turret", () -> EntityType.Builder.<org.academycraft.academycraft.entity.robot.SentryTurretEntity>of(org.academycraft.academycraft.entity.robot.SentryTurretEntity::new, MobCategory.MONSTER)
                    .sized(0.9f, 1.1f)
                    .eyeHeight(0.8f)
                    .clientTrackingRange(10)
                    .build("sentry_turret"));

    public static final DeferredHolder<EntityType<?>, EntityType<org.academycraft.academycraft.entity.robot.HeavyMechEntity>> HEAVY_MECH =
            ENTITY_TYPES.register("heavy_mech", () -> EntityType.Builder.<org.academycraft.academycraft.entity.robot.HeavyMechEntity>of(org.academycraft.academycraft.entity.robot.HeavyMechEntity::new, MobCategory.MONSTER)
                    .sized(1.6f, 2.8f)
                    .eyeHeight(2.4f)
                    .clientTrackingRange(10)
                    .build("heavy_mech"));

    // Working-city robots (canon designs): MISC like villagers/iron golems -- not monsters, never despawn.
    public static final DeferredHolder<EntityType<?>, EntityType<org.academycraft.academycraft.entity.robot.CitySecurityRobotEntity>> CITY_SECURITY_ROBOT =
            ENTITY_TYPES.register("city_security_robot", () -> EntityType.Builder.<org.academycraft.academycraft.entity.robot.CitySecurityRobotEntity>of(org.academycraft.academycraft.entity.robot.CitySecurityRobotEntity::new, MobCategory.MISC)
                    .sized(0.8f, 1.35f)
                    .eyeHeight(1.15f)
                    .clientTrackingRange(10)
                    .build("city_security_robot"));

    public static final DeferredHolder<EntityType<?>, EntityType<org.academycraft.academycraft.entity.robot.CleaningRobotEntity>> CLEANING_ROBOT =
            ENTITY_TYPES.register("cleaning_robot", () -> EntityType.Builder.<org.academycraft.academycraft.entity.robot.CleaningRobotEntity>of(org.academycraft.academycraft.entity.robot.CleaningRobotEntity::new, MobCategory.MISC)
                    .sized(0.75f, 1.05f)
                    .eyeHeight(0.85f)
                    .clientTrackingRange(10)
                    .build("cleaning_robot"));

    public static final DeferredHolder<EntityType<?>, EntityType<org.academycraft.academycraft.entity.robot.SecurityCameraEntity>> SECURITY_CAMERA =
            ENTITY_TYPES.register("security_camera", () -> EntityType.Builder.<org.academycraft.academycraft.entity.robot.SecurityCameraEntity>of(org.academycraft.academycraft.entity.robot.SecurityCameraEntity::new, MobCategory.MISC)
                    .sized(0.4f, 0.45f)
                    .eyeHeight(0.25f)
                    .clientTrackingRange(10)
                    .build("security_camera"));

    // Academy City NPCs (Phase 4b): MISC like villagers, never despawn (wave Anti-Skill excepted).
    public static final DeferredHolder<EntityType<?>, EntityType<org.academycraft.academycraft.entity.npc.StudentEntity>> STUDENT =
            ENTITY_TYPES.register("student", () -> EntityType.Builder.<org.academycraft.academycraft.entity.npc.StudentEntity>of(org.academycraft.academycraft.entity.npc.StudentEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .eyeHeight(1.62f)
                    .clientTrackingRange(10)
                    .build("student"));

    public static final DeferredHolder<EntityType<?>, EntityType<org.academycraft.academycraft.entity.npc.JudgmentEntity>> JUDGMENT =
            ENTITY_TYPES.register("judgment", () -> EntityType.Builder.<org.academycraft.academycraft.entity.npc.JudgmentEntity>of(org.academycraft.academycraft.entity.npc.JudgmentEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .eyeHeight(1.62f)
                    .clientTrackingRange(10)
                    .build("judgment"));

    /** Code Red esper hunters (2026-11-15): Electromaster students, levels 1-3. */
    public static final DeferredHolder<EntityType<?>, EntityType<org.academycraft.academycraft.entity.npc.EsperHunterEntity>> ESPER_HUNTER =
            ENTITY_TYPES.register("esper_hunter", () -> EntityType.Builder.<org.academycraft.academycraft.entity.npc.EsperHunterEntity>of(org.academycraft.academycraft.entity.npc.EsperHunterEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .eyeHeight(1.62f)
                    .clientTrackingRange(10)
                    .build("esper_hunter"));

    public static final DeferredHolder<EntityType<?>, EntityType<org.academycraft.academycraft.entity.npc.AntiSkillEntity>> ANTI_SKILL =
            ENTITY_TYPES.register("anti_skill", () -> EntityType.Builder.<org.academycraft.academycraft.entity.npc.AntiSkillEntity>of(org.academycraft.academycraft.entity.npc.AntiSkillEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .eyeHeight(1.62f)
                    .clientTrackingRange(10)
                    .build("anti_skill"));

    public static final DeferredHolder<EntityType<?>, EntityType<org.academycraft.academycraft.entity.npc.DeskClerkEntity>> DESK_CLERK =
            ENTITY_TYPES.register("desk_clerk", () -> EntityType.Builder.<org.academycraft.academycraft.entity.npc.DeskClerkEntity>of(org.academycraft.academycraft.entity.npc.DeskClerkEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .eyeHeight(1.62f)
                    .clientTrackingRange(10)
                    .build("desk_clerk"));

    public static final DeferredHolder<EntityType<?>, EntityType<org.academycraft.academycraft.entity.npc.MissionGiverEntity>> MISSION_GIVER =
            ENTITY_TYPES.register("mission_giver", () -> EntityType.Builder.<org.academycraft.academycraft.entity.npc.MissionGiverEntity>of(org.academycraft.academycraft.entity.npc.MissionGiverEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .eyeHeight(1.62f)
                    .clientTrackingRange(10)
                    .build("mission_giver"));

    public static final DeferredHolder<EntityType<?>, EntityType<DeliveryDroneEntity>> DELIVERY_DRONE =
            ENTITY_TYPES.register("delivery_drone", () -> EntityType.Builder.<DeliveryDroneEntity>of(DeliveryDroneEntity::new, MobCategory.MISC)
                    .sized(0.8f, 0.5f)
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .build("delivery_drone"));

    public static final DeferredHolder<EntityType<?>, EntityType<org.academycraft.academycraft.entity.robot.EnergyBoltEntity>> ENERGY_BOLT =
            ENTITY_TYPES.register("energy_bolt", () -> EntityType.Builder.<org.academycraft.academycraft.entity.robot.EnergyBoltEntity>of(org.academycraft.academycraft.entity.robot.EnergyBoltEntity::new, MobCategory.MISC)
                    .sized(0.3f, 0.3f)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("energy_bolt"));

    /** Phase 6 gun projectile (rounds, pellets, taser bolts). */
    public static final DeferredHolder<EntityType<?>, EntityType<org.academycraft.academycraft.weapon.BulletEntity>> BULLET =
            ENTITY_TYPES.register("bullet", () -> EntityType.Builder.<org.academycraft.academycraft.weapon.BulletEntity>of(
                            org.academycraft.academycraft.weapon.BulletEntity::new, MobCategory.MISC)
                    .sized(0.15f, 0.15f)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("bullet"));

    private ModEntityTypes() {
    }
}
