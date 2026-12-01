package org.academycraft.academycraft.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.client.screen.AbilityDeveloperScreen;
import org.academycraft.academycraft.client.screen.MatrixScreen;
import org.academycraft.academycraft.client.screen.MetalFormerScreen;
import org.academycraft.academycraft.client.screen.NodeScreen;
import org.academycraft.academycraft.network.ClientboundDeveloperInfoPayload;
import org.academycraft.academycraft.network.ClientboundDevelopProgressPayload;
import org.academycraft.academycraft.network.ClientboundFreqLinkResultPayload;
import org.academycraft.academycraft.network.ClientboundMatrixInfoPayload;
import org.academycraft.academycraft.network.ClientboundNearbyMatricesPayload;
import org.academycraft.academycraft.network.ClientboundNearbyNodesPayload;
import org.academycraft.academycraft.network.ClientboundOpenAbilityDeveloperPayload;
import org.academycraft.academycraft.network.ClientboundOreHighlightPayload;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;

/**
 * Registers payloads the client *receives*, separately from {@link org.academycraft.academycraft.network.PayloadHandler}
 * (which handles serverbound traffic and must stay common-safe). The handlers here reference
 * client-only classes (e.g. {@link MatrixScreen}, which extends {@code Screen}), so this whole
 * class is gated {@code Dist.CLIENT} — on a dedicated server it's never loaded, avoiding a
 * {@code NoClassDefFoundError} the moment a handler lambda referencing a client class got resolved.
 */
@EventBusSubscriber(modid = Academycraft.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientPayloadHandler {

    private ClientPayloadHandler() {
    }

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");

        registrar.playToClient(
                org.academycraft.academycraft.network.ClientboundCloneVisionPayload.TYPE,
                org.academycraft.academycraft.network.ClientboundCloneVisionPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.client.CloneVisionRenderer.handle(payload)
        );

        registrar.playToClient(
                org.academycraft.academycraft.network.ClientboundShopOpenPayload.TYPE,
                org.academycraft.academycraft.network.ClientboundShopOpenPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.client.screen.ShopScreen.open(payload)
        );
        registrar.playToClient(
                org.academycraft.academycraft.network.ClientboundGunFiredPayload.TYPE,
                org.academycraft.academycraft.network.ClientboundGunFiredPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.client.GunClient.onFired(payload)
        );
        registrar.playToClient(
                org.academycraft.academycraft.network.ClientboundSurgeryOpenPayload.TYPE,
                org.academycraft.academycraft.network.ClientboundSurgeryOpenPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.client.screen.SurgeryScreen.open(payload)
        );
        registrar.playToClient(
                org.academycraft.academycraft.network.ClientboundDeskDialogPayload.TYPE,
                org.academycraft.academycraft.network.ClientboundDeskDialogPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.client.screen.DeskDialogScreen.show(payload)
        );
        registrar.playToClient(
                org.academycraft.academycraft.network.ClientboundTpStatePayload.TYPE,
                org.academycraft.academycraft.network.ClientboundTpStatePayload.STREAM_CODEC,
                (payload, context) -> {
                    if (payload.kind() == org.academycraft.academycraft.network.ClientboundTpStatePayload.FLASHING) {
                        org.academycraft.academycraft.client.FlashingClient.setActive(payload.value() == 1);
                    } else if (payload.kind() == org.academycraft.academycraft.network.ClientboundTpStatePayload.ASPORT_AIM) {
                        org.academycraft.academycraft.client.AsportClient.setAiming(payload.value() == 1);
                    } else if (payload.kind() == org.academycraft.academycraft.network.ClientboundTpStatePayload.ASPORT_MAP) {
                        org.academycraft.academycraft.client.screen.AsportMapScreen.open(payload.value());
                    }
                }
        );
        registrar.playToClient(
                org.academycraft.academycraft.network.ClientboundCameraListPayload.TYPE,
                org.academycraft.academycraft.network.ClientboundCameraListPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.client.screen.CamerasAppScreen.receive(payload)
        );
        registrar.playToClient(
                org.academycraft.academycraft.network.ClientboundAsportCamerasPayload.TYPE,
                org.academycraft.academycraft.network.ClientboundAsportCamerasPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.client.AsportClient.setCameras(payload.cameraIds())
        );
        registrar.playToClient(
                org.academycraft.academycraft.network.ClientboundTpMarkerPayload.TYPE,
                org.academycraft.academycraft.network.ClientboundTpMarkerPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.client.TpMarkerClient.receive(payload)
        );
        registrar.playToClient(
                org.academycraft.academycraft.network.ClientboundOpenLocTeleportPayload.TYPE,
                org.academycraft.academycraft.network.ClientboundOpenLocTeleportPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.client.screen.LocationTeleportScreen.open()
        );
        registrar.playToClient(
                org.academycraft.academycraft.network.ClientboundExamPayload.TYPE,
                org.academycraft.academycraft.network.ClientboundExamPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.client.screen.ExamScreen.show(payload)
        );

        registrar.playToClient(
                org.academycraft.academycraft.network.ClientboundContractBoardPayload.TYPE,
                org.academycraft.academycraft.network.ClientboundContractBoardPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.client.screen.ContractScreen.receiveBoard(payload)
        );

        registrar.playToClient(
                org.academycraft.academycraft.network.ClientboundOpenContractPayload.TYPE,
                org.academycraft.academycraft.network.ClientboundOpenContractPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.client.screen.ContractScreen.openFor(payload.city())
        );

        registrar.playToClient(
                org.academycraft.academycraft.network.ClientboundCloneListPayload.TYPE,
                org.academycraft.academycraft.network.ClientboundCloneListPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.client.screen.CloneListScreen.open(payload)
        );

        registrar.playToClient(
                org.academycraft.academycraft.network.ClientboundIronSandFxPayload.TYPE,
                org.academycraft.academycraft.network.ClientboundIronSandFxPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.client.particle.IronSandFx.handle(payload)
        );

        registrar.playToClient(
                ClientboundMatrixInfoPayload.TYPE,
                ClientboundMatrixInfoPayload.STREAM_CODEC,
                (payload, context) -> {
                    MatrixScreen.handleInfo(payload);
                    FreqTransmitterController.handleMatrixInfo(payload);
                }
        );

        registrar.playToClient(
                ClientboundNearbyMatricesPayload.TYPE,
                ClientboundNearbyMatricesPayload.STREAM_CODEC,
                (payload, context) -> {
                    NodeScreen.handleNearby(payload);
                    FreqTransmitterController.handleNodeLinkResult(payload);
                }
        );

        registrar.playToClient(
                ClientboundNearbyNodesPayload.TYPE,
                ClientboundNearbyNodesPayload.STREAM_CODEC,
                (payload, context) -> {
                    MetalFormerScreen.handleNearby(payload);
                    AbilityDeveloperScreen.handleNearby(payload);
                    org.academycraft.academycraft.client.screen.ImagFusorScreen.handleNearby(payload);
                    org.academycraft.academycraft.client.screen.CloningTankScreen.handleNearby(payload);
                    org.academycraft.academycraft.client.screen.FabricatorScreen.handleNearby(payload);
                    org.academycraft.academycraft.client.screen.PhaseGenScreen.handleNearby(payload);
                    org.academycraft.academycraft.client.screen.SolarGenScreen.handleNearby(payload);
                    org.academycraft.academycraft.client.screen.WindGenBaseScreen.handleNearby(payload);
                }
        );

        registrar.playToClient(
                ClientboundFreqLinkResultPayload.TYPE,
                ClientboundFreqLinkResultPayload.STREAM_CODEC,
                (payload, context) -> FreqTransmitterController.handleUserLinkResult(payload)
        );

        registrar.playToClient(
                ClientboundOpenAbilityDeveloperPayload.TYPE,
                ClientboundOpenAbilityDeveloperPayload.STREAM_CODEC,
                (payload, context) -> net.minecraft.client.Minecraft.getInstance()
                        .setScreen(new AbilityDeveloperScreen(payload.masterPos()))
        );

        registrar.playToClient(
                ClientboundDeveloperInfoPayload.TYPE,
                ClientboundDeveloperInfoPayload.STREAM_CODEC,
                (payload, context) -> AbilityDeveloperScreen.handleInfo(payload)
        );

        registrar.playToClient(
                ClientboundSkillCooldownPayload.TYPE,
                ClientboundSkillCooldownPayload.STREAM_CODEC,
                (payload, context) -> {
                    net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                    long now = mc.level != null ? mc.level.getGameTime() : 0L;
                    ClientSkillCooldowns.start(payload.skillId(), payload.cooldownTicks(), now);
                }
        );

        registrar.playToClient(
                org.academycraft.academycraft.network.ClientboundOpenBrainModScreenPayload.TYPE,
                org.academycraft.academycraft.network.ClientboundOpenBrainModScreenPayload.STREAM_CODEC,
                (payload, context) -> net.minecraft.client.Minecraft.getInstance()
                        .setScreen(new org.academycraft.academycraft.client.screen.BrainModdingScreen())
        );

        registrar.playToClient(
                org.academycraft.academycraft.network.ClientboundImpactFramePayload.TYPE,
                org.academycraft.academycraft.network.ClientboundImpactFramePayload.STREAM_CODEC,
                (payload, context) -> ImpactFrameClient.trigger(payload)
        );

        registrar.playToClient(
                org.academycraft.academycraft.network.ClientboundPlasmaPayload.TYPE,
                org.academycraft.academycraft.network.ClientboundPlasmaPayload.STREAM_CODEC,
                (payload, context) -> PlasmaClient.handle(payload)
        );

        registrar.playToClient(
                org.academycraft.academycraft.network.ClientboundBodyEffectPayload.TYPE,
                org.academycraft.academycraft.network.ClientboundBodyEffectPayload.STREAM_CODEC,
                (payload, context) -> BodyEffectClient.handle(payload)
        );

        registrar.playToClient(
                ClientboundDevelopProgressPayload.TYPE,
                ClientboundDevelopProgressPayload.STREAM_CODEC,
                (payload, context) -> ClientDevelopProgress.update(payload.stateOrdinal(), payload.progress())
        );

        registrar.playToClient(
                ClientboundOreHighlightPayload.TYPE,
                ClientboundOreHighlightPayload.STREAM_CODEC,
                (payload, context) -> {
                    net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                    long now = mc.level != null ? mc.level.getGameTime() : 0L;
                    ClientOreHighlights.start(payload.positions(), payload.durationTicks(), now);
                }
        );
    }
}
