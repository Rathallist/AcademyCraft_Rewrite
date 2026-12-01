package org.academycraft.academycraft.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.academycraft.academycraft.ability.AbilityActions;
import org.academycraft.academycraft.ability.CategoryManager;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.PresetData;
import org.academycraft.academycraft.block.MatrixBlock;
import org.academycraft.academycraft.block.entity.AbilityDeveloperBlockEntity;
import org.academycraft.academycraft.block.entity.MatrixBlockEntity;
import org.academycraft.academycraft.block.entity.MetalFormerBlockEntity;
import org.academycraft.academycraft.block.entity.NodeBlockEntity;
import org.academycraft.academycraft.energy.IWirelessGenerator;
import org.academycraft.academycraft.energy.WirelessHelper;
import org.academycraft.academycraft.item.DeveloperPortableItem;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;
import java.util.UUID;

/**
 * Registers the mod's serverbound packet payloads. Replaces the original's
 * {@code cn.lambdalib2.s11n.network.NetworkMessage} reflection-based RPC layer with explicit,
 * typed {@link net.minecraft.network.protocol.common.custom.CustomPacketPayload}s.
 */
public final class PayloadHandler {

    private PayloadHandler() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");

        // Handlers run on the main thread by default (see RegisterPayloadHandlersEvent docs),
        // so it's safe to mutate attachment state directly here.
        registrar.playToServer(
                ServerboundShopActionPayload.TYPE,
                ServerboundShopActionPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.contract.ShopService.act((ServerPlayer) context.player(), payload)
        );
        registrar.playToServer(
                ServerboundVecTactilePayload.TYPE,
                ServerboundVecTactilePayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.ability.vanilla.vecmanip.VecManipEvents
                        .onTactileMove((ServerPlayer) context.player(), payload.superJump(), payload.charge())
        );
        registrar.playToServer(
                ServerboundWallFacePayload.TYPE,
                ServerboundWallFacePayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.ability.vanilla.electromaster.skill.WallGravityTracker
                        .onClientFace((ServerPlayer) context.player(), payload)
        );
        registrar.playToServer(
                ServerboundGunTriggerPayload.TYPE,
                ServerboundGunTriggerPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.weapon.GunTriggers.trigger((ServerPlayer) context.player(), payload.down())
        );
        registrar.playToServer(
                ServerboundReloadPayload.TYPE,
                ServerboundReloadPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.weapon.GunItem.reload((ServerPlayer) context.player())
        );
        registrar.playToServer(
                ServerboundSurgeryActionPayload.TYPE,
                ServerboundSurgeryActionPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.implant.SurgeryService.act((ServerPlayer) context.player(), payload)
        );
        registrar.playToServer(
                ServerboundDeskActionPayload.TYPE,
                ServerboundDeskActionPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.contract.DeskService.act(
                        (ServerPlayer) context.player(), payload.entityId(), payload.option())
        );
        registrar.playToServer(
                ServerboundCameraAppPayload.TYPE,
                ServerboundCameraAppPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.contract.CameraService.act((ServerPlayer) context.player(), payload)
        );
        registrar.playToServer(
                ServerboundTpInputPayload.TYPE,
                ServerboundTpInputPayload.STREAM_CODEC,
                (payload, context) -> {
                    ServerPlayer player = (ServerPlayer) context.player();
                    switch (payload.kind()) {
                        case ServerboundTpInputPayload.SCROLL ->
                                org.academycraft.academycraft.ability.vanilla.teleporter.skill.PenetrateTeleportSkill.scroll(player, payload.value());
                        case ServerboundTpInputPayload.FLASH ->
                                org.academycraft.academycraft.ability.vanilla.teleporter.skill.FlashingSkill.blink(player, payload.value());
                        case ServerboundTpInputPayload.ASPORT_TARGET ->
                                org.academycraft.academycraft.ability.vanilla.teleporter.skill.AsportSkill.aimTarget(player, payload.text());
                        case ServerboundTpInputPayload.ASPORT_VIEW ->
                                org.academycraft.academycraft.contract.CameraService.viewCamera(player, payload.value());
                        case ServerboundTpInputPayload.ASPORT_MAP ->
                                org.academycraft.academycraft.ability.vanilla.teleporter.skill.AsportSkill.mapClick(player,
                                        payload.value() / 16384, payload.value() % 16384);
                        default -> {
                        }
                    }
                }
        );
        registrar.playToServer(
                ServerboundLocTeleportPayload.TYPE,
                ServerboundLocTeleportPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.ability.vanilla.teleporter.skill.LocationTeleportSkill.act(
                        (ServerPlayer) context.player(), payload)
        );
        registrar.playToServer(
                ServerboundExamActionPayload.TYPE,
                ServerboundExamActionPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.contract.SchoolService.act(
                        (ServerPlayer) context.player(), payload.action(), payload.answers())
        );

        registrar.playToServer(
                ServerboundContractActionPayload.TYPE,
                ServerboundContractActionPayload.STREAM_CODEC,
                (payload, context) -> {
                    ServerPlayer player = (ServerPlayer) context.player();
                    switch (payload.action()) {
                        case ServerboundContractActionPayload.BOARD -> org.academycraft.academycraft.contract.ContractService.sendBoard(player, payload.city());
                        case ServerboundContractActionPayload.ACCEPT -> org.academycraft.academycraft.contract.ContractService.accept(player, payload.city(), payload.index());
                        case ServerboundContractActionPayload.CLAIM -> org.academycraft.academycraft.contract.ContractService.claim(player, payload.mission());
                        case ServerboundContractActionPayload.ABANDON -> org.academycraft.academycraft.contract.ContractService.abandon(player, payload.mission());
                        case ServerboundContractActionPayload.JOIN -> org.academycraft.academycraft.contract.ContractService.join(player, payload.index());
                        case ServerboundContractActionPayload.LEAVE -> org.academycraft.academycraft.contract.ContractService.leave(player, payload.index());
                        default -> {
                        }
                    }
                }
        );

        registrar.playToServer(
                ServerboundBrainModConfigPayload.TYPE,
                ServerboundBrainModConfigPayload.STREAM_CODEC,
                (payload, context) -> {
                    ServerPlayer player = (ServerPlayer) context.player();
                    player.getData(org.academycraft.academycraft.ability.ModAttachments.BRAIN_MOD_DATA).setMask(payload.mask());
                    player.syncData(org.academycraft.academycraft.ability.ModAttachments.BRAIN_MOD_DATA);
                    org.academycraft.academycraft.ability.vanilla.electromaster.skill.BrainModdingTracker.onModulesChanged(player);
                }
        );

        registrar.playToServer(
                ServerboundRampageDashPayload.TYPE,
                ServerboundRampageDashPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.ability.vanilla.electromaster.skill.RampageDressTracker
                        .requestDash((ServerPlayer) context.player(), payload.direction())
        );

        registrar.playToServer(
                ServerboundRequestLevelUpPayload.TYPE,
                ServerboundRequestLevelUpPayload.STREAM_CODEC,
                (payload, context) -> {
                    ServerPlayer player = (ServerPlayer) context.player();
                    AbilityActions.Result result = AbilityActions.requestLevelUp(player);
                    player.sendSystemMessage(Component.literal(result.message()));
                }
        );

        registrar.playToServer(
                ServerboundRequestLearnSkillPayload.TYPE,
                ServerboundRequestLearnSkillPayload.STREAM_CODEC,
                (payload, context) -> {
                    ServerPlayer player = (ServerPlayer) context.player();
                    AbilityActions.Result result = AbilityActions.requestLearnSkill(player, payload.skillId());
                    player.sendSystemMessage(Component.literal(result.message()));
                }
        );

        registrar.playToServer(
                ServerboundRequestDeveloperInfoPayload.TYPE,
                ServerboundRequestDeveloperInfoPayload.STREAM_CODEC,
                (payload, context) -> context.reply(developerInfo(context.player().level(), payload.pos()))
        );

        registrar.playToServer(
                ServerboundDeveloperLevelUpPayload.TYPE,
                ServerboundDeveloperLevelUpPayload.STREAM_CODEC,
                (payload, context) -> {
                    ServerPlayer player = (ServerPlayer) context.player();
                    if (player.level().getBlockEntity(payload.pos()) instanceof AbilityDeveloperBlockEntity developer
                            && !org.academycraft.academycraft.block.AbilityDeveloperBlock.deniedToUse(player, player.level(), payload.pos())) {
                        developer.startLevelUp(player);
                    }
                }
        );

        registrar.playToServer(
                ServerboundDeveloperLearnSkillPayload.TYPE,
                ServerboundDeveloperLearnSkillPayload.STREAM_CODEC,
                (payload, context) -> {
                    ServerPlayer player = (ServerPlayer) context.player();
                    if (player.level().getBlockEntity(payload.pos()) instanceof AbilityDeveloperBlockEntity developer
                            && !org.academycraft.academycraft.block.AbilityDeveloperBlock.deniedToUse(player, player.level(), payload.pos())) {
                        developer.startLearnSkill(player, payload.skillId());
                    }
                }
        );

        registrar.playToServer(
                ServerboundDeveloperStartResetPayload.TYPE,
                ServerboundDeveloperStartResetPayload.STREAM_CODEC,
                (payload, context) -> {
                    ServerPlayer player = (ServerPlayer) context.player();
                    if (player.level().getBlockEntity(payload.pos()) instanceof AbilityDeveloperBlockEntity developer
                            && !org.academycraft.academycraft.block.AbilityDeveloperBlock.deniedToUse(player, player.level(), payload.pos())) {
                        developer.startReset(player);
                    }
                }
        );

        registrar.playToServer(
                ServerboundPortableDeveloperLevelUpPayload.TYPE,
                ServerboundPortableDeveloperLevelUpPayload.STREAM_CODEC,
                (payload, context) -> {
                    ServerPlayer player = (ServerPlayer) context.player();
                    if (player.getItemInHand(payload.hand()).getItem() instanceof DeveloperPortableItem developerItem) {
                        developerItem.startLevelUp(player, payload.hand());
                    }
                }
        );

        registrar.playToServer(
                ServerboundPortableDeveloperLearnSkillPayload.TYPE,
                ServerboundPortableDeveloperLearnSkillPayload.STREAM_CODEC,
                (payload, context) -> {
                    ServerPlayer player = (ServerPlayer) context.player();
                    if (player.getItemInHand(payload.hand()).getItem() instanceof DeveloperPortableItem developerItem) {
                        developerItem.startLearnSkill(player, payload.hand(), payload.skillId());
                    }
                }
        );

        registrar.playToServer(
                ServerboundPortableDeveloperStartResetPayload.TYPE,
                ServerboundPortableDeveloperStartResetPayload.STREAM_CODEC,
                (payload, context) -> {
                    ServerPlayer player = (ServerPlayer) context.player();
                    if (player.getItemInHand(payload.hand()).getItem() instanceof DeveloperPortableItem developerItem) {
                        developerItem.startReset(player, payload.hand());
                    }
                }
        );

        registrar.playToServer(
                ServerboundSetPresetSlotPayload.TYPE,
                ServerboundSetPresetSlotPayload.STREAM_CODEC,
                (payload, context) -> {
                    ServerPlayer player = (ServerPlayer) context.player();
                    if (payload.presetIndex() < 0 || payload.presetIndex() >= PresetData.MAX_PRESETS
                            || payload.keySlot() < 0 || payload.keySlot() >= PresetData.MAX_KEYS) {
                        return;
                    }
                    ResourceLocation skillId = payload.skillId().orElse(null);
                    if (skillId != null) {
                        AbilityData aData = player.getData(ModAttachments.ABILITY_DATA);
                        Skill skill = CategoryManager.INSTANCE.findSkill(skillId);
                        if (skill == null || !skill.canControl() || !aData.isSkillLearned(skillId)) {
                            return;
                        }
                    }
                    PresetData data = player.getData(ModAttachments.PRESET_DATA);
                    player.setData(ModAttachments.PRESET_DATA, data.withBinding(payload.presetIndex(), payload.keySlot(), skillId));
                    player.syncData(ModAttachments.PRESET_DATA);
                }
        );

        registrar.playToServer(
                ServerboundSwitchPresetPayload.TYPE,
                ServerboundSwitchPresetPayload.STREAM_CODEC,
                (payload, context) -> {
                    ServerPlayer player = (ServerPlayer) context.player();
                    PresetData data = player.getData(ModAttachments.PRESET_DATA);
                    player.setData(ModAttachments.PRESET_DATA, data.withActivePreset(payload.index()));
                    player.syncData(ModAttachments.PRESET_DATA);
                }
        );

        registrar.playToServer(
                ServerboundSetActivatedPayload.TYPE,
                ServerboundSetActivatedPayload.STREAM_CODEC,
                (payload, context) -> {
                    ServerPlayer player = (ServerPlayer) context.player();
                    PresetData data = player.getData(ModAttachments.PRESET_DATA);
                    player.setData(ModAttachments.PRESET_DATA, data.withActivated(payload.activated()));
                    player.syncData(ModAttachments.PRESET_DATA);
                }
        );

        registrar.playToServer(
                ServerboundTriggerAbilityKeyPayload.TYPE,
                ServerboundTriggerAbilityKeyPayload.STREAM_CODEC,
                (payload, context) -> {
                    ServerPlayer player = (ServerPlayer) context.player();
                    PresetData data = player.getData(ModAttachments.PRESET_DATA);
                    if (!data.isActivated() || payload.keySlot() < 0 || payload.keySlot() >= PresetData.MAX_KEYS) {
                        return;
                    }
                    if (org.academycraft.academycraft.city.Reformatory.isImprisoned(player)) {
                        // Reformatory: the prisoner's abilities are sealed.
                        player.displayClientMessage(Component.translatable("prison.academycraft.sealed"), true);
                        return;
                    }
                    ResourceLocation skillId = data.getBound(data.getActivePreset(), payload.keySlot());
                    if (skillId == null) {
                        return;
                    }
                    Skill skill = CategoryManager.INSTANCE.findSkill(skillId);
                    AbilityData aData = player.getData(ModAttachments.ABILITY_DATA);
                    boolean possessingClone = org.academycraft.academycraft.ability.clone.PossessionManager.isPossessing(player);
                    // A controlled clone can use ANY skill up to its own level (user design), learned or not;
                    // otherwise the skill must be learned.
                    if (skill == null || (!aData.isSkillLearned(skillId) && !(possessingClone
                            && skill.getLevel() <= org.academycraft.academycraft.ability.clone.PossessionManager.effectiveLevel(player, 5)))) {
                        return;
                    }
                    boolean possessing = org.academycraft.academycraft.ability.clone.PossessionManager.isPossessing(player);
                    boolean isRadioNoise = skill instanceof org.academycraft.academycraft.ability.vanilla.electromaster.skill.RadioNoiseSkill;
                    if (possessing && !isRadioNoise
                            && skill.getLevel() > org.academycraft.academycraft.ability.clone.PossessionManager.effectiveLevel(player, aData.getLevel())) {
                        // Controlling a clone caps you at its level (Radio Noise itself stays usable to leave).
                        player.displayClientMessage(Component.translatable("gui.academycraft.clone.too_high_level"), true);
                        return;
                    }
                    if (player.getData(ModAttachments.CP_DATA).isOverloaded() && !(possessing && isRadioNoise)) {
                        // Mirrors the original's canUseAbility() -- overloaded players are locked
                        // out of every skill until it decays back to 0, see CpData.isOverloaded.
                        player.sendSystemMessage(Component.translatable("gui.academycraft.ability_mode.overloaded"));
                        return;
                    }
                    if (skill.isChanneled()) {
                        // "Press" for a channeled skill means "start charging", not an instant
                        // fire-and-forget activation -- see ChannelTracker's own class doc. The
                        // actual effect resolves later, in Skill#onChannelEnd, once the player
                        // releases the key (ServerboundChannelEndPayload below) or the charge caps.
                        org.academycraft.academycraft.ability.ChannelTracker.start(player, skill, aData);
                        return;
                    }
                    if (!skill.activate(player, aData)) {
                        // No real activation implemented for this skill yet -- placeholder feedback
                        // naming what would have fired, same as before ArcGenSkill was the first
                        // real one.
                        player.sendSystemMessage(Component.translatable("gui.academycraft.ability_mode.would_activate", Component.translatable(skill.getTranslationKey())));
                    }
                }
        );

        registrar.playToServer(
                ServerboundFabricatePayload.TYPE,
                ServerboundFabricatePayload.STREAM_CODEC,
                (payload, context) -> {
                    ServerPlayer player = (ServerPlayer) context.player();
                    if (player.distanceToSqr(payload.pos().getCenter()) <= 64
                            && player.level().getBlockEntity(payload.pos()) instanceof org.academycraft.academycraft.block.entity.FabricatorBlockEntity fab) {
                        fab.manufacture(player, payload.recipeId());
                    }
                }
        );

        registrar.playToServer(
                ServerboundCloneNetworkPayload.TYPE,
                ServerboundCloneNetworkPayload.STREAM_CODEC,
                (payload, context) -> org.academycraft.academycraft.ability.clone.CloneNetwork
                        .handleEdit((ServerPlayer) context.player(), payload)
        );

        registrar.playToServer(
                ServerboundChannelEndPayload.TYPE,
                ServerboundChannelEndPayload.STREAM_CODEC,
                (payload, context) -> {
                    ServerPlayer player = (ServerPlayer) context.player();
                    org.academycraft.academycraft.ability.ChannelTracker.end(player);
                }
        );

        registrar.playToServer(
                ServerboundChoosePathPayload.TYPE,
                ServerboundChoosePathPayload.STREAM_CODEC,
                (payload, context) -> {
                    ServerPlayer player = (ServerPlayer) context.player();
                    AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
                    var cat = data.getCategory() == null ? null
                            : org.academycraft.academycraft.ability.CategoryManager.INSTANCE.get(data.getCategory());
                    // Abandon-a-path categories only (Electromaster) -- Vector Manipulation has no such rule.
                    if (cat != null && cat.hasPaths() && data.getLevel() >= cat.getPathChoiceLevel()
                            && data.getAbandonedPath() == null && cat.getPathChoices().contains(payload.abandonedPath())) {
                        data.setAbandonedPath(payload.abandonedPath().id());
                        player.syncData(ModAttachments.ABILITY_DATA);
                    }
                }
        );

        registrar.playToServer(
                ServerboundCycleMetalFormerModePayload.TYPE,
                ServerboundCycleMetalFormerModePayload.STREAM_CODEC,
                (payload, context) -> {
                    if (context.player().level().getBlockEntity(payload.pos()) instanceof MetalFormerBlockEntity blockEntity) {
                        blockEntity.cycleMode(payload.direction());
                    }
                }
        );

        registrar.playToServer(
                ServerboundRequestMatrixInfoPayload.TYPE,
                ServerboundRequestMatrixInfoPayload.STREAM_CODEC,
                (payload, context) -> context.reply(matrixInfo(context.player().level(), payload.pos(), context.player().getUUID()))
        );

        registrar.playToServer(
                ServerboundMatrixInitPayload.TYPE,
                ServerboundMatrixInitPayload.STREAM_CODEC,
                (payload, context) -> {
                    Level level = context.player().level();
                    MatrixBlockEntity matrix = MatrixBlock.resolve(level, payload.pos());
                    if (matrix != null && matrix.canEdit(context.player().getUUID())) {
                        matrix.initNetwork(payload.ssid(), payload.password());
                    }
                    context.reply(matrixInfo(level, payload.pos(), context.player().getUUID()));
                }
        );

        registrar.playToServer(
                ServerboundRequestNearbyMatricesPayload.TYPE,
                ServerboundRequestNearbyMatricesPayload.STREAM_CODEC,
                (payload, context) -> context.reply(nearbyMatrices(context.player().level(), payload.nodePos(), context.player().getUUID()))
        );

        registrar.playToServer(
                ServerboundNodeConnectPayload.TYPE,
                ServerboundNodeConnectPayload.STREAM_CODEC,
                (payload, context) -> {
                    Level level = context.player().level();
                    if (level.getBlockEntity(payload.nodePos()) instanceof NodeBlockEntity node
                            && level.getBlockEntity(payload.matrixPos()) instanceof MatrixBlockEntity matrix
                            && matrix.hasNetwork()
                            && matrix.checkPassword(payload.password())
                            && payload.nodePos().distSqr(payload.matrixPos()) <= (double) node.getRange() * node.getRange()) {
                        node.setLinkedMatrix(payload.matrixPos());
                    }
                    context.reply(nearbyMatrices(level, payload.nodePos(), context.player().getUUID()));
                }
        );

        registrar.playToServer(
                ServerboundNodeDisconnectPayload.TYPE,
                ServerboundNodeDisconnectPayload.STREAM_CODEC,
                (payload, context) -> {
                    Level level = context.player().level();
                    if (level.getBlockEntity(payload.nodePos()) instanceof NodeBlockEntity node) {
                        node.setLinkedMatrix(null);
                    }
                    context.reply(nearbyMatrices(level, payload.nodePos(), context.player().getUUID()));
                }
        );

        registrar.playToServer(
                ServerboundNodeUnlinkUserPayload.TYPE,
                ServerboundNodeUnlinkUserPayload.STREAM_CODEC,
                (payload, context) -> {
                    Level level = context.player().level();
                    if (level.getBlockEntity(payload.nodePos()) instanceof NodeBlockEntity node) {
                        node.unlinkUser(payload.userPos());
                    }
                    context.reply(nearbyMatrices(level, payload.nodePos(), context.player().getUUID()));
                }
        );

        registrar.playToServer(
                ServerboundNodeInitPayload.TYPE,
                ServerboundNodeInitPayload.STREAM_CODEC,
                (payload, context) -> {
                    Level level = context.player().level();
                    if (level.getBlockEntity(payload.nodePos()) instanceof NodeBlockEntity node
                            && node.canEdit(context.player().getUUID())) {
                        node.setNodeName(payload.nodeName());
                        node.setPassword(payload.password());
                    }
                    context.reply(nearbyMatrices(level, payload.nodePos(), context.player().getUUID()));
                }
        );

        registrar.playToServer(
                ServerboundRequestNearbyNodesPayload.TYPE,
                ServerboundRequestNearbyNodesPayload.STREAM_CODEC,
                (payload, context) -> context.reply(nearbyNodes(context.player().level(), payload.userPos()))
        );

        registrar.playToServer(
                ServerboundReceiverConnectPayload.TYPE,
                ServerboundReceiverConnectPayload.STREAM_CODEC,
                (payload, context) -> {
                    Level level = context.player().level();
                    if (level.getBlockEntity(payload.nodePos()) instanceof NodeBlockEntity node
                            && node.hasUserCapacity()
                            && payload.userPos().distSqr(payload.nodePos()) <= (double) WirelessHelper.DEFAULT_LINK_RANGE * WirelessHelper.DEFAULT_LINK_RANGE) {
                        NodeBlockEntity current = WirelessHelper.findLinkedNode(level, payload.userPos(), WirelessHelper.DEFAULT_LINK_RANGE);
                        if (current != null) {
                            current.unlinkUser(payload.userPos());
                        }
                        node.linkUser(payload.userPos());
                    }
                    context.reply(nearbyNodes(level, payload.userPos()));
                }
        );

        registrar.playToServer(
                ServerboundReceiverDisconnectPayload.TYPE,
                ServerboundReceiverDisconnectPayload.STREAM_CODEC,
                (payload, context) -> {
                    Level level = context.player().level();
                    NodeBlockEntity current = WirelessHelper.findLinkedNode(level, payload.userPos(), WirelessHelper.DEFAULT_LINK_RANGE);
                    if (current != null) {
                        current.unlinkUser(payload.userPos());
                    }
                    context.reply(nearbyNodes(level, payload.userPos()));
                }
        );

        registrar.playToServer(
                ServerboundFreqLinkUserPayload.TYPE,
                ServerboundFreqLinkUserPayload.STREAM_CODEC,
                (payload, context) -> {
                    Level level = context.player().level();
                    boolean success = false;
                    if (level.getBlockEntity(payload.nodePos()) instanceof NodeBlockEntity node
                            && node.getPassword().equals(payload.password())
                            && node.hasUserCapacity()
                            && payload.userPos().distSqr(payload.nodePos()) <= (double) WirelessHelper.DEFAULT_LINK_RANGE * WirelessHelper.DEFAULT_LINK_RANGE) {
                        NodeBlockEntity current = WirelessHelper.findLinkedNode(level, payload.userPos(), WirelessHelper.DEFAULT_LINK_RANGE);
                        if (current != null) {
                            current.unlinkUser(payload.userPos());
                        }
                        node.linkUser(payload.userPos());
                        success = true;
                    }
                    context.reply(new ClientboundFreqLinkResultPayload(success, payload.userPos(), payload.nodePos()));
                }
        );

        registrar.playToServer(
                ServerboundMarkTutorialOpenedPayload.TYPE,
                ServerboundMarkTutorialOpenedPayload.STREAM_CODEC,
                (payload, context) -> {
                    ServerPlayer player = (ServerPlayer) context.player();
                    org.academycraft.academycraft.terminal.TerminalData data =
                            player.getData(org.academycraft.academycraft.terminal.TerminalAttachments.TERMINAL_DATA);
                    if (!data.isTutorialOpened()) {
                        player.setData(org.academycraft.academycraft.terminal.TerminalAttachments.TERMINAL_DATA, data.tutorialOpened());
                        player.syncData(org.academycraft.academycraft.terminal.TerminalAttachments.TERMINAL_DATA);
                    }
                }
        );
    }

    private static ClientboundDeveloperInfoPayload developerInfo(Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof AbilityDeveloperBlockEntity developer)) {
            return new ClientboundDeveloperInfoPayload(pos, 0, org.academycraft.academycraft.block.DeveloperTier.NORMAL.capacity,
                    org.academycraft.academycraft.block.DeveloperTier.NORMAL.cps, org.academycraft.academycraft.block.DeveloperTier.NORMAL.ordinal());
        }
        return new ClientboundDeveloperInfoPayload(pos, developer.getEnergy(), developer.getCapacity(), developer.tier.cps, developer.tier.ordinal());
    }

    private static ClientboundNearbyNodesPayload nearbyNodes(Level level, BlockPos userPos) {
        List<NodeSummary> nodes = WirelessHelper.findNodesInRange(level, userPos, WirelessHelper.DEFAULT_LINK_RANGE).stream()
                .map(n -> new NodeSummary(n.getBlockPos(), n.getNodeName(), !n.hasUserCapacity()))
                .toList();
        NodeBlockEntity linkedNode = WirelessHelper.findLinkedNode(level, userPos, WirelessHelper.DEFAULT_LINK_RANGE);
        boolean linked = linkedNode != null;
        BlockPos linkedNodePos = linked ? linkedNode.getBlockPos() : BlockPos.ZERO;
        return new ClientboundNearbyNodesPayload(userPos, linked, linkedNodePos, nodes);
    }

    private static ClientboundNearbyMatricesPayload nearbyMatrices(Level level, BlockPos nodePos, UUID viewer) {
        NodeBlockEntity node = level.getBlockEntity(nodePos) instanceof NodeBlockEntity n ? n : null;
        int searchRange = node == null ? NodeBlockEntity.MAX_SEARCH_RANGE : node.getRange();
        List<MatrixSummary> matrices = WirelessHelper.findMatricesInRange(level, nodePos, searchRange).stream()
                .map(m -> new MatrixSummary(m.getBlockPos(), m.getSsid(), m.isEncrypted()))
                .toList();
        boolean linked = node != null && node.getLinkedMatrix() != null;
        BlockPos linkedMatrixPos = linked ? node.getLinkedMatrix() : BlockPos.ZERO;
        List<LinkedUserSummary> linkedUsers = node == null ? List.of() : node.getLinkedUsers().stream()
                .map(userPos -> {
                    BlockEntity userEntity = level.getBlockEntity(userPos);
                    return new LinkedUserSummary(userPos, userEntity instanceof IWirelessGenerator);
                })
                .toList();
        NodeStats stats = node == null
                ? new NodeStats(0, 0, 0, 0, 0)
                : new NodeStats(node.getEnergy(), node.getCapacity(), node.getLinkedUsers().size(), node.getUserCapacity(), node.getRange());
        NodeIdentity identity = node == null
                ? new NodeIdentity("", "", "", false)
                : new NodeIdentity(resolvePlayerName(level, node.getPlacer()), node.getNodeName(), node.getPassword(), node.canEdit(viewer));
        return new ClientboundNearbyMatricesPayload(nodePos, new NodeLinkInfo(linked, linkedMatrixPos), matrices, linkedUsers, stats, identity);
    }

    /** Matches GuiMatrix2's tile.getPlacerName -- resolved from the profile cache since the placer may be offline. */
    private static String resolvePlayerName(Level level, UUID placer) {
        if (placer == null || level.getServer() == null || level.getServer().getProfileCache() == null) {
            return "";
        }
        return level.getServer().getProfileCache().get(placer).map(com.mojang.authlib.GameProfile::getName).orElse("");
    }

    private static ClientboundMatrixInfoPayload matrixInfo(Level level, BlockPos pos, UUID viewer) {
        MatrixBlockEntity matrix = MatrixBlock.resolve(level, pos);
        if (matrix == null) {
            return new ClientboundMatrixInfoPayload(pos, false, "", "", false, 0, "");
        }
        // load = count of Nodes linked to this Matrix, matching GuiMatrix2's data.load. Scans out
        // to the widest possible per-tier range since a Node's own actual range varies by tier
        // (MAX_SEARCH_RANGE), then filters by the real link pointer, not by re-checking distance.
        int load = (int) WirelessHelper.findNodesInRange(level, pos, NodeBlockEntity.MAX_SEARCH_RANGE).stream()
                .filter(n -> pos.equals(n.getLinkedMatrix()))
                .count();
        return new ClientboundMatrixInfoPayload(pos, matrix.hasNetwork(),
                matrix.getSsid() == null ? "" : matrix.getSsid(),
                matrix.getPassword() == null ? "" : matrix.getPassword(),
                matrix.canEdit(viewer), load, resolvePlayerName(level, matrix.getPlacer()));
    }
}
