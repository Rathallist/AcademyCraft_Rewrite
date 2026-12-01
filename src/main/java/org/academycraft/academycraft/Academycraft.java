package org.academycraft.academycraft;

import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.develop.DevelopData;
import org.academycraft.academycraft.ability.vanilla.VanillaCategories;
import org.academycraft.academycraft.block.ModBlocks;
import org.academycraft.academycraft.block.entity.ModBlockEntities;
import org.academycraft.academycraft.block.menu.ModMenus;
import org.academycraft.academycraft.client.renderer.CatEngineBlockEntityRenderer;
import org.academycraft.academycraft.client.renderer.CoinThrowEntityRenderer;
import org.academycraft.academycraft.client.renderer.MatrixBlockEntityRenderer;
import org.academycraft.academycraft.client.screen.MatrixScreen;
import org.academycraft.academycraft.client.screen.MetalFormerScreen;
import org.academycraft.academycraft.command.AcademyDebugCommand;
import org.academycraft.academycraft.entity.ModEntityTypes;
import org.academycraft.academycraft.item.ModItems;
import org.academycraft.academycraft.network.PayloadHandler;
import org.academycraft.academycraft.recipe.ModRecipes;
import org.academycraft.academycraft.sound.ModSounds;
import org.slf4j.Logger;

// The value here should match an entry in the META-INF/neoforge.mods.toml file
@Mod(Academycraft.MODID)
public class Academycraft {
    // Define mod id in a common place for everything to reference
    public static final String MODID = "academycraft";
    // Directly reference a slf4j logger
    private static final Logger LOGGER = LogUtils.getLogger();

    // Creative tabs: see ModCreativeTabs.

    // The constructor for the mod class is the first code that is run when your mod is loaded.
    // FML will recognize some parameter types like IEventBus or ModContainer and pass them in automatically.
    public Academycraft(IEventBus modEventBus, ModContainer modContainer) {
        // Register the commonSetup method for modloading
        modEventBus.addListener(this::commonSetup);

        // Blocks / items / recipes / block entities / menus for the resource-processing chain
        org.academycraft.academycraft.fluid.ModFluidTypes.FLUID_TYPES.register(modEventBus);
        org.academycraft.academycraft.fluid.ModFluids.FLUIDS.register(modEventBus);
        ModBlocks.BLOCKS.register(modEventBus);
        org.academycraft.academycraft.armor.ModArmorMaterials.ARMOR_MATERIALS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        org.academycraft.academycraft.item.ModDataComponents.DATA_COMPONENT_TYPES.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITY_TYPES.register(modEventBus);
        ModMenus.MENUS.register(modEventBus);
        ModRecipes.RECIPE_TYPES.register(modEventBus);
        ModRecipes.RECIPE_SERIALIZERS.register(modEventBus);
        ModEntityTypes.ENTITY_TYPES.register(modEventBus);
        // Academy City structures (city type + lot pieces)
        org.academycraft.academycraft.worldgen.ModStructures.register(modEventBus);
        ModSounds.SOUND_EVENTS.register(modEventBus);
        org.academycraft.academycraft.particle.ModParticles.PARTICLE_TYPES.register(modEventBus);
        org.academycraft.academycraft.effect.ModMobEffects.MOB_EFFECTS.register(modEventBus);
        ModCreativeTabs.TABS.register(modEventBus);
        modEventBus.addListener(ModBlockEntities::registerCapabilities);
        modEventBus.addListener(ModItems::registerCapabilities);

        // Register the ability framework's data attachments (per-player Category/level/skill state)
        ModAttachments.ATTACHMENT_TYPES.register(modEventBus);
        // Register the Data Terminal's per-player "installed" flag attachment
        org.academycraft.academycraft.terminal.TerminalAttachments.ATTACHMENT_TYPES.register(modEventBus);
        // Register the packet payloads used to request ability actions from the client
        modEventBus.addListener(PayloadHandler::register);
        org.academycraft.academycraft.ability.AbilityDeathRules.init();
        modEventBus.addListener((net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent event) -> {
            event.put(ModEntityTypes.CLONE.get(), org.academycraft.academycraft.entity.CloneEntity.createAttributes().build());
            event.put(ModEntityTypes.VACANT_BODY.get(), org.academycraft.academycraft.entity.VacantBodyEntity.createAttributes().build());
            event.put(ModEntityTypes.SECURITY_BOT.get(), org.academycraft.academycraft.entity.robot.SecurityBotEntity.createAttributes().build());
            event.put(ModEntityTypes.SECURITY_GUNNER.get(), org.academycraft.academycraft.entity.robot.SecurityGunnerEntity.createAttributes().build());
            event.put(ModEntityTypes.PATROL_DRONE.get(), org.academycraft.academycraft.entity.robot.PatrolDroneEntity.createAttributes().build());
            event.put(ModEntityTypes.SENTRY_TURRET.get(), org.academycraft.academycraft.entity.robot.SentryTurretEntity.createAttributes().build());
            event.put(ModEntityTypes.HEAVY_MECH.get(), org.academycraft.academycraft.entity.robot.HeavyMechEntity.createAttributes().build());
            event.put(ModEntityTypes.CITY_SECURITY_ROBOT.get(), org.academycraft.academycraft.entity.robot.CitySecurityRobotEntity.createAttributes().build());
            event.put(ModEntityTypes.CLEANING_ROBOT.get(), org.academycraft.academycraft.entity.robot.CleaningRobotEntity.createAttributes().build());
            event.put(ModEntityTypes.SECURITY_CAMERA.get(), org.academycraft.academycraft.entity.robot.SecurityCameraEntity.createAttributes().build());
            event.put(ModEntityTypes.STUDENT.get(), org.academycraft.academycraft.entity.npc.StudentEntity.createAttributes().build());
            event.put(ModEntityTypes.JUDGMENT.get(), org.academycraft.academycraft.entity.npc.JudgmentEntity.createAttributes().build());
            event.put(ModEntityTypes.ANTI_SKILL.get(), org.academycraft.academycraft.entity.npc.AntiSkillEntity.createAttributes().build());
            event.put(ModEntityTypes.ESPER_HUNTER.get(), org.academycraft.academycraft.entity.npc.EsperHunterEntity.createAttributes().build());
            event.put(ModEntityTypes.DESK_CLERK.get(), org.academycraft.academycraft.entity.npc.DeskClerkEntity.createAttributes().build());
            event.put(ModEntityTypes.MISSION_GIVER.get(), org.academycraft.academycraft.entity.npc.MissionGiverEntity.createAttributes().build());
        });
        // Register the vanilla ability categories (Electromaster, Meltdowner, Teleporter, Vecmanip)
        VanillaCategories.registerAll();

        // Register ourselves for server and other game events we are interested in.
        NeoForge.EVENT_BUS.register(this);
        // Register the /academycraft debug command
        NeoForge.EVENT_BUS.addListener(AcademyDebugCommand::register);

        // Register our mod's ModConfigSpec so that FML can create and load the config file for us
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        // Client-side Data Terminal "Settings" app toggles (attackPlayer/destroyBlocks/etc.)
        modContainer.registerConfig(ModConfig.Type.CLIENT, Config.CLIENT_SPEC);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        LOGGER.info("AcademyCraft common setup");
        event.enqueueWork(org.academycraft.academycraft.worldgen.UrbanRegion::register);
    }

    // You can use SubscribeEvent and let the Event Bus discover methods to call
    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        // Do something when the server starts
        LOGGER.info("HELLO from server starting");
    }

    /** Drives every online player's timed {@code ability.develop.DevelopData} session -- see its
     *  class doc for why this replaces the original's {@code DataPart} auto-tick framework. Also
     *  drives {@link org.academycraft.academycraft.ability.ChannelTracker}'s per-player "hold to
     *  charge" sessions the same way, once a category has a channeled skill (first one:
     *  {@code ThunderClapSkill}), and {@link org.academycraft.academycraft.ability.data.CpData}'s
     *  CP/overload regen -- same "attachment, but still needs a per-tick mutation hook" shape as
     *  {@code ChannelTracker}, just persisted instead of transient (see that class's own doc). */
    @SubscribeEvent
    public void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            DevelopData.get(serverPlayer.getUUID()).tick(serverPlayer);
            serverPlayer.getData(ModAttachments.CP_DATA).tick(serverPlayer);
            org.academycraft.academycraft.ability.ChannelTracker.tick(serverPlayer);
            org.academycraft.academycraft.ability.vanilla.electromaster.skill.TempestActiveTracker.tick(serverPlayer);
            org.academycraft.academycraft.ability.vanilla.electromaster.skill.WallGravityTracker.tick(serverPlayer);
            org.academycraft.academycraft.ability.vanilla.electromaster.skill.SwordArmyTracker.tick(serverPlayer);
            org.academycraft.academycraft.ability.vanilla.electromaster.skill.CurrentWingTracker.tick(serverPlayer);
            org.academycraft.academycraft.ability.vanilla.electromaster.skill.BodyStimulationTracker.tick(serverPlayer);
            org.academycraft.academycraft.ability.vanilla.electromaster.skill.IonSheathTracker.tick(serverPlayer);
            org.academycraft.academycraft.ability.vanilla.electromaster.skill.RampageDressTracker.tick(serverPlayer);
            org.academycraft.academycraft.ability.vanilla.electromaster.skill.BrainModdingTracker.tick(serverPlayer);
            org.academycraft.academycraft.terminal.CloudUnlocks.tick(serverPlayer);
            org.academycraft.academycraft.ability.clone.CloneNetwork.tick(serverPlayer);
        }
    }

    /** Drops any in-flight channel session (and any in-flight {@code TempestSkill} active-phase
     *  session) on logout rather than letting it silently resume ticking after relog -- see
     *  {@link org.academycraft.academycraft.ability.ChannelTracker#onLogout}. Also drops any
     *  {@code MagneticMovementSkill} gravity-attribute modifier, same reasoning. */
    @SubscribeEvent
    public void onPlayerLoggedOut(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        org.academycraft.academycraft.ability.ChannelTracker.onLogout(event.getEntity().getUUID());
        org.academycraft.academycraft.ability.vanilla.electromaster.skill.TempestActiveTracker.onLogout(event.getEntity().getUUID());
        org.academycraft.academycraft.ability.vanilla.electromaster.IronSandSources.onLogout(event.getEntity().getUUID());
        org.academycraft.academycraft.ability.vanilla.electromaster.skill.SwordArmyTracker.onLogout(event.getEntity().getUUID());
        org.academycraft.academycraft.ability.vanilla.electromaster.skill.MagnetCannonSkill.onLogout(event.getEntity().getUUID());
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            org.academycraft.academycraft.ability.vanilla.electromaster.skill.WallGravityTracker.onLogout(serverPlayer);
            org.academycraft.academycraft.ability.vanilla.electromaster.skill.CurrentWingTracker.onLogout(serverPlayer);
            org.academycraft.academycraft.ability.vanilla.electromaster.skill.BodyStimulationTracker.onLogout(serverPlayer);
            org.academycraft.academycraft.ability.vanilla.electromaster.skill.IonSheathTracker.onLogout(serverPlayer);
            org.academycraft.academycraft.ability.vanilla.electromaster.skill.RampageDressTracker.onLogout(serverPlayer);
            org.academycraft.academycraft.ability.vanilla.electromaster.skill.BrainModdingTracker.onLogout(serverPlayer);
        }
    }

    /** Full CP/overload refill on waking up in a bed -- mirrors the original's
     *  {@code CPData.Events.playerWakeup} ({@code PlayerWakeUpEvent}, not merely lying down). */
    @SubscribeEvent
    public void onPlayerWakeUp(net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            serverPlayer.getData(ModAttachments.CP_DATA).recoverAll(serverPlayer);
        }
    }

    // You can use EventBusSubscriber to automatically register all static methods in the class annotated with @SubscribeEvent
    @EventBusSubscriber(modid = MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ClientModEvents {
        @SubscribeEvent
        public static void registerScreens(RegisterMenuScreensEvent event) {
            event.register(ModMenus.METAL_FORMER_MENU.get(), MetalFormerScreen::new);
            event.register(ModMenus.MATRIX_MENU.get(), MatrixScreen::new);
            event.register(ModMenus.NODE_MENU.get(), org.academycraft.academycraft.client.screen.NodeScreen::new);
            event.register(ModMenus.IMAG_FUSOR_MENU.get(), org.academycraft.academycraft.client.screen.ImagFusorScreen::new);
            event.register(ModMenus.CLONING_TANK_MENU.get(), org.academycraft.academycraft.client.screen.CloningTankScreen::new);
            event.register(ModMenus.FABRICATOR_MENU.get(), org.academycraft.academycraft.client.screen.FabricatorScreen::new);
            event.register(ModMenus.PHASE_GEN_MENU.get(), org.academycraft.academycraft.client.screen.PhaseGenScreen::new);
            event.register(ModMenus.SOLAR_GEN_MENU.get(), org.academycraft.academycraft.client.screen.SolarGenScreen::new);
            event.register(ModMenus.WINDGEN_BASE_MENU.get(), org.academycraft.academycraft.client.screen.WindGenBaseScreen::new);
            event.register(ModMenus.WINDGEN_MAIN_MENU.get(), org.academycraft.academycraft.client.screen.WindGenMainScreen::new);
        }

        // Gives Imag Phase Liquid its still/flowing textures + tint -- FluidType itself (registered
        // common-side in fluid.ModFluidTypes) has no room for client-only rendering data, this is the
        // separate client-only wiring NeoForge splits it into (FluidType#initializeClient is
        // deprecated as of 1.21; this event is the replacement).
        @SubscribeEvent
        public static void registerClientFluidExtensions(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
            // Guns: GeckoLib 3D models + aiming arm pose (client.GunClient).
            org.academycraft.academycraft.client.GunClient.registerExtensions(event);
            // Body Stimulation's night vision (ambient, no particles, no icon -- a signature no potion or
            // beacon produces) is hidden from the inventory list too, not just the HUD.
            event.registerMobEffect(new net.neoforged.neoforge.client.extensions.common.IClientMobEffectExtensions() {
                @Override
                public boolean isVisibleInInventory(net.minecraft.world.effect.MobEffectInstance instance) {
                    return !(instance.isAmbient() && !instance.isVisible() && !instance.showIcon());
                }

                @Override
                public boolean isVisibleInGui(net.minecraft.world.effect.MobEffectInstance instance) {
                    return isVisibleInInventory(instance);
                }
            }, net.minecraft.world.effect.MobEffects.NIGHT_VISION.value());
            event.registerFluidType(new net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions() {
                private static final ResourceLocation STILL =
                        ResourceLocation.fromNamespaceAndPath(MODID, "block/imag_phase_liquid_still");
                private static final ResourceLocation FLOWING =
                        ResourceLocation.fromNamespaceAndPath(MODID, "block/imag_phase_liquid_flow");

                @Override
                public ResourceLocation getStillTexture() {
                    return STILL;
                }

                @Override
                public ResourceLocation getFlowingTexture() {
                    return FLOWING;
                }
            }, org.academycraft.academycraft.fluid.ModFluidTypes.IMAG_PHASE_LIQUID.get());
        }

        // The Shield-only model (Main/Core hidden) isn't referenced by any blockstate, so it's
        // never baked unless explicitly registered here -- MatrixBlockEntityRenderer fetches it
        // from the ModelManager by this same ModelResourceLocation.
        @SubscribeEvent
        public static void registerModels(ModelEvent.RegisterAdditional event) {
            event.register(ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(MODID, "block/matrix_shield")));
            // The fan model is never referenced by any blockstate (it's not part of WindGenMainBlock's
            // own model) -- WindGenMainBlockEntityRenderer fetches it from the ModelManager by this
            // same ModelResourceLocation, same reasoning as matrix_shield above.
            event.register(ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(MODID, "block/windgen_fan")));
        }

        @SubscribeEvent
        public static void registerParticleProviders(net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent event) {
            event.registerSpriteSet(org.academycraft.academycraft.particle.ModParticles.IRON_SAND.get(),
                    org.academycraft.academycraft.client.particle.IronSandParticle.Provider::new);
            event.registerSpriteSet(org.academycraft.academycraft.particle.ModParticles.MD.get(),
                    org.academycraft.academycraft.client.particle.MdParticle.Provider::new);
            event.registerSpriteSet(org.academycraft.academycraft.particle.ModParticles.BLOOD_SPLASH.get(),
                    org.academycraft.academycraft.client.particle.BloodSplashParticle.Provider::new);
            event.registerSpriteSet(org.academycraft.academycraft.particle.ModParticles.OIL_SPLASH.get(),
                    org.academycraft.academycraft.client.particle.BloodSplashParticle.OilProvider::new);
            event.registerSpriteSet(org.academycraft.academycraft.particle.ModParticles.TP.get(),
                    org.academycraft.academycraft.client.particle.TpParticle.Provider::new);
            event.registerSpriteSet(org.academycraft.academycraft.particle.ModParticles.SILBARN_FRAG.get(),
                    org.academycraft.academycraft.client.particle.SilbarnFragParticle.Provider::new);
        }

        @SubscribeEvent
        public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(org.academycraft.academycraft.client.model.SecurityBotModel.LAYER, org.academycraft.academycraft.client.model.SecurityBotModel::createBodyLayer);
            event.registerLayerDefinition(org.academycraft.academycraft.client.model.PatrolDroneModel.LAYER, org.academycraft.academycraft.client.model.PatrolDroneModel::createBodyLayer);
            event.registerLayerDefinition(org.academycraft.academycraft.client.model.SentryTurretModel.LAYER, org.academycraft.academycraft.client.model.SentryTurretModel::createBodyLayer);
            event.registerLayerDefinition(org.academycraft.academycraft.client.model.HeavyMechModel.LAYER, org.academycraft.academycraft.client.model.HeavyMechModel::createBodyLayer);
            event.registerLayerDefinition(org.academycraft.academycraft.client.model.CitySecurityRobotModel.LAYER, org.academycraft.academycraft.client.model.CitySecurityRobotModel::createBodyLayer);
            event.registerLayerDefinition(org.academycraft.academycraft.client.model.CleaningRobotModel.LAYER, org.academycraft.academycraft.client.model.CleaningRobotModel::createBodyLayer);
            event.registerLayerDefinition(org.academycraft.academycraft.client.model.SecurityCameraModel.LAYER, org.academycraft.academycraft.client.model.SecurityCameraModel::createBodyLayer);
            event.registerLayerDefinition(org.academycraft.academycraft.client.model.NpcUniformModel.LAYER, org.academycraft.academycraft.client.model.NpcUniformModel::createLayer);
        }

        @SubscribeEvent
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(ModEntityTypes.SECURITY_BOT.get(), ctx -> new org.academycraft.academycraft.client.renderer.RobotRenderer<>(ctx,
                    new org.academycraft.academycraft.client.model.SecurityBotModel<>(ctx.bakeLayer(org.academycraft.academycraft.client.model.SecurityBotModel.LAYER)), "security_bot", 0.5f, 1f));
            event.registerEntityRenderer(ModEntityTypes.PATROL_DRONE.get(), ctx -> new org.academycraft.academycraft.client.renderer.RobotRenderer<>(ctx,
                    new org.academycraft.academycraft.client.model.PatrolDroneModel<>(ctx.bakeLayer(org.academycraft.academycraft.client.model.PatrolDroneModel.LAYER)), "patrol_drone", 0.4f, 1f));
            event.registerEntityRenderer(ModEntityTypes.SENTRY_TURRET.get(), org.academycraft.academycraft.client.renderer.SentryTurretRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.SECURITY_GUNNER.get(), ctx -> new org.academycraft.academycraft.client.renderer.ArmedRobotRenderer<>(ctx,
                    new org.academycraft.academycraft.client.model.SecurityBotModel<>(ctx.bakeLayer(org.academycraft.academycraft.client.model.SecurityBotModel.LAYER)), "security_bot", 0.5f, 1f));
            event.registerEntityRenderer(ModEntityTypes.HEAVY_MECH.get(), ctx -> new org.academycraft.academycraft.client.renderer.RobotRenderer<>(ctx,
                    new org.academycraft.academycraft.client.model.HeavyMechModel<>(ctx.bakeLayer(org.academycraft.academycraft.client.model.HeavyMechModel.LAYER)), "heavy_mech", 0.8f, 1.5f));
            event.registerEntityRenderer(ModEntityTypes.CITY_SECURITY_ROBOT.get(), ctx -> new org.academycraft.academycraft.client.renderer.RobotRenderer<>(ctx,
                    new org.academycraft.academycraft.client.model.CitySecurityRobotModel<>(ctx.bakeLayer(org.academycraft.academycraft.client.model.CitySecurityRobotModel.LAYER)), "city_security_robot", 0.5f, 1f));
            event.registerEntityRenderer(ModEntityTypes.CLEANING_ROBOT.get(), ctx -> new org.academycraft.academycraft.client.renderer.RobotRenderer<>(ctx,
                    new org.academycraft.academycraft.client.model.CleaningRobotModel<>(ctx.bakeLayer(org.academycraft.academycraft.client.model.CleaningRobotModel.LAYER)), "cleaning_robot", 0.45f, 1f));
            event.registerEntityRenderer(ModEntityTypes.SECURITY_CAMERA.get(), ctx -> new org.academycraft.academycraft.client.renderer.RobotRenderer<>(ctx,
                    new org.academycraft.academycraft.client.model.SecurityCameraModel<>(ctx.bakeLayer(org.academycraft.academycraft.client.model.SecurityCameraModel.LAYER)), "security_camera", 0f, 1f));
            event.registerEntityRenderer(ModEntityTypes.STUDENT.get(), org.academycraft.academycraft.client.renderer.CityNpcRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.JUDGMENT.get(), org.academycraft.academycraft.client.renderer.CityNpcRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.ANTI_SKILL.get(), org.academycraft.academycraft.client.renderer.CityNpcRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.ESPER_HUNTER.get(), org.academycraft.academycraft.client.renderer.CityNpcRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.DESK_CLERK.get(), org.academycraft.academycraft.client.renderer.CityNpcRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.MISSION_GIVER.get(), org.academycraft.academycraft.client.renderer.CityNpcRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.ENERGY_BOLT.get(), org.academycraft.academycraft.client.renderer.EnergyBoltRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.BULLET.get(), org.academycraft.academycraft.client.renderer.BulletRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.DELIVERY_DRONE.get(), org.academycraft.academycraft.client.renderer.DeliveryDroneRenderer::new);
            event.registerBlockEntityRenderer(ModBlockEntities.MATRIX.get(), MatrixBlockEntityRenderer::new);
            event.registerBlockEntityRenderer(ModBlockEntities.SLIDING_GATE.get(), org.academycraft.academycraft.client.renderer.SlidingGateRenderer::new);
            event.registerBlockEntityRenderer(ModBlockEntities.WALL_CLOCK.get(), org.academycraft.academycraft.client.renderer.WallClockRenderer::new);
            event.registerBlockEntityRenderer(ModBlockEntities.DISPLAY_SHELF.get(), org.academycraft.academycraft.client.renderer.DisplayShelfRenderer::new);
            event.registerBlockEntityRenderer(ModBlockEntities.CAT_ENGINE.get(), CatEngineBlockEntityRenderer::new);
            event.registerBlockEntityRenderer(ModBlockEntities.IMAG_PHASE_LIQUID.get(), org.academycraft.academycraft.client.renderer.ImagPhaseLiquidRenderer::new);
            event.registerBlockEntityRenderer(ModBlockEntities.WINDGEN_MAIN.get(), org.academycraft.academycraft.client.renderer.WindGenMainBlockEntityRenderer::new);
            event.registerBlockEntityRenderer(ModBlockEntities.CLONING_TANK.get(), org.academycraft.academycraft.client.renderer.CloningTankRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.COIN_THROW.get(), CoinThrowEntityRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.ARC_EFFECT.get(), org.academycraft.academycraft.client.renderer.ArcEffectEntityRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.RIPPLE_MARK.get(), org.academycraft.academycraft.client.renderer.RippleMarkEntityRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.MAG_MANIP.get(), org.academycraft.academycraft.client.renderer.MagManipEntityRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.IRON_SAND_JAR.get(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.MAGNET_SLUG.get(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.IRON_SAND_BLADE.get(), org.academycraft.academycraft.client.renderer.IronSandBladeRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.MAGNET_CHARGE.get(), org.academycraft.academycraft.client.renderer.MagnetChargeRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.RAILGUN_BEAM.get(), org.academycraft.academycraft.client.renderer.RailgunBeamRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.CURRENT_WING.get(), org.academycraft.academycraft.client.renderer.CurrentWingRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.PILLAR_SPIKE.get(), org.academycraft.academycraft.client.renderer.PillarSpikeRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.MD_RAY.get(), org.academycraft.academycraft.client.renderer.MdRayRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.MD_BALL.get(), org.academycraft.academycraft.client.renderer.MdBallRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.MD_SHIELD.get(), org.academycraft.academycraft.client.renderer.MdShieldRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.SILBARN.get(), org.academycraft.academycraft.client.renderer.SilbarnRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.MD_MINE.get(), org.academycraft.academycraft.client.renderer.MdMineRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.VEC_WAVE.get(), org.academycraft.academycraft.client.renderer.VecWaveRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.CLONE.get(), org.academycraft.academycraft.client.renderer.SkinnedHumanoidRenderer::new);
            event.registerEntityRenderer(ModEntityTypes.VACANT_BODY.get(), org.academycraft.academycraft.client.renderer.SkinnedHumanoidRenderer::new);
        }
    }
}
