package org.academycraft.academycraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import javax.annotation.Nullable;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.block.MatrixBlock;
import org.academycraft.academycraft.block.entity.NodeBlockEntity;
import org.academycraft.academycraft.client.screen.AcademyFont;
import org.academycraft.academycraft.client.screen.FreqTransmitterPasswordScreen;
import org.academycraft.academycraft.client.screen.TerminalScreen;
import org.academycraft.academycraft.energy.IWirelessGenerator;
import org.academycraft.academycraft.energy.IWirelessReceiver;
import org.academycraft.academycraft.network.ClientboundFreqLinkResultPayload;
import org.academycraft.academycraft.network.ClientboundMatrixInfoPayload;
import org.academycraft.academycraft.network.ClientboundNearbyMatricesPayload;
import org.academycraft.academycraft.network.ServerboundFreqLinkUserPayload;
import org.academycraft.academycraft.network.ServerboundNodeConnectPayload;
import org.academycraft.academycraft.network.ServerboundRequestMatrixInfoPayload;

/**
 * Client-only state machine driving the Frequency Transmitter app — mirrors
 * {@code cn.academy.client.auxgui.FreqTransmitterUI}: a crosshair-driven targeting overlay (no
 * {@link net.minecraft.client.gui.screens.Screen} open, mouse stays grabbed, right-click is
 * intercepted rather than placing/using blocks) that walks Node/Matrix or receiver/Node through a
 * password-gated link. Unlike the original's own raw-keyboard password capture (see
 * {@link FreqTransmitterPasswordScreen}'s class doc), password entry here briefly opens a real,
 * transparent, non-pausing Screen — everything else (pure targeting) stays overlay-only.
 * <p>
 * Registered once as a static event subscriber (matching {@code client.ClientEventHandler}'s
 * pattern) rather than dynamically (de)registered per session — every handler bails immediately
 * when {@link #phase} is {@link Phase#INACTIVE}, which is the common case.
 */
@EventBusSubscriber(modid = Academycraft.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class FreqTransmitterController {

    private enum Phase {
        INACTIVE, START, AWAIT_MATRIX_INFO, AUTHORIZE_MATRIX, DO_MATRIX_LINK, AUTHORIZE_NODE, DO_NODE_LINK, NOTIFY
    }

    private static final ResourceLocation ICON = ResourceLocation.fromNamespaceAndPath(
            Academycraft.MODID, "textures/gui/apps/freq_transmitter/icon.png");
    private static final int ICON_NATIVE_SIZE = 128;
    private static final int LINE = 0xFFFFFFFF;
    private static final int DIM = 0xAAFFFFFF;
    private static final int PANEL_FILL = 0x77272727;
    // Original's own default per-state timeout (FreqTransmitterUI.State#timeout) -- how long a
    // targeting/waiting phase can sit idle before this gives up and closes on its own, so a lost
    // reply packet can't leave an invisible, input-eating overlay stuck open forever.
    private static final long PHASE_TIMEOUT_NANOS = 20_000_000_000L;
    private static final long NOTIFY_DURATION_NANOS = 1_200_000_000L;

    private static Phase phase = Phase.INACTIVE;
    private static BlockPos matrixPos;
    private static BlockPos nodePos;
    private static String password = "";
    private static String ssid = "";
    private static BlockPos pendingTargetPos;
    private static boolean awaitingReply;
    private static long phaseStartNanos;
    @Nullable
    private static Phase notifyReturnPhase;
    private static Component notifyMessage = Component.empty();

    private FreqTransmitterController() {
    }

    public static void open(TerminalScreen terminalScreen) {
        Minecraft.getInstance().setScreen(null);
        matrixPos = null;
        nodePos = null;
        password = "";
        ssid = "";
        awaitingReply = false;
        enterPhase(Phase.START);
    }

    private static void enterPhase(Phase next) {
        phase = next;
        phaseStartNanos = System.nanoTime();
    }

    private static void dispose() {
        phase = Phase.INACTIVE;
        awaitingReply = false;
    }

    private static void notifyThenDispose(String key) {
        notifyMessage = Component.translatable("gui.academycraft.terminal.freq_transmitter." + key);
        notifyReturnPhase = null;
        enterPhase(Phase.NOTIFY);
    }

    private static void notifyThenReturn(String key, Phase returnPhase) {
        notifyMessage = Component.translatable("gui.academycraft.terminal.freq_transmitter." + key);
        notifyReturnPhase = returnPhase;
        enterPhase(Phase.NOTIFY);
    }

    // TICK -- safety net (idle timeout, and closing if some other screen unexpectedly took over
    // input, e.g. the player opened their inventory or died) rather than the primary flow driver.
    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (phase == Phase.INACTIVE) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            dispose();
            return;
        }
        boolean ownScreenOpen = phase == Phase.AUTHORIZE_MATRIX || phase == Phase.AUTHORIZE_NODE;
        if (!ownScreenOpen && mc.screen != null) {
            dispose();
            return;
        }
        if (phase != Phase.NOTIFY && System.nanoTime() - phaseStartNanos > PHASE_TIMEOUT_NANOS) {
            notifyThenDispose("e_timeout");
        }
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        if (phase == Phase.INACTIVE) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null && phase != Phase.AUTHORIZE_MATRIX && phase != Phase.AUTHORIZE_NODE) {
            return;
        }

        GuiGraphics graphics = event.getGuiGraphics();
        int width = graphics.guiWidth();

        if (phase == Phase.NOTIFY && System.nanoTime() - phaseStartNanos > NOTIFY_DURATION_NANOS) {
            if (notifyReturnPhase != null) {
                enterPhase(notifyReturnPhase);
            } else {
                dispose();
                return;
            }
        }

        // App badge, top-left -- mirrors FreqTransmitterUI.draw()'s own icon+name box.
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        Component appName = Component.translatable("gui.academycraft.terminal.app_freq_transmitter");
        graphics.fill(15, 15, 15 + 18 + 6 + font().width(AcademyFont.of(appName)) + 6, 15 + 18, PANEL_FILL);
        graphics.blit(ICON, 17, 15, 18, 18, 0, 0, ICON_NATIVE_SIZE, ICON_NATIVE_SIZE, ICON_NATIVE_SIZE, ICON_NATIVE_SIZE);
        graphics.drawString(font(), AcademyFont.of(appName), 15 + 18 + 6, 15 + 5, LINE, false);

        Component prompt = switch (phase) {
            case START -> Component.translatable("gui.academycraft.terminal.freq_transmitter.s0_0");
            case AWAIT_MATRIX_INFO -> Component.translatable("gui.academycraft.terminal.freq_transmitter.s1_0");
            case DO_MATRIX_LINK -> Component.translatable("gui.academycraft.terminal.freq_transmitter.s2_0");
            case DO_NODE_LINK -> Component.translatable("gui.academycraft.terminal.freq_transmitter.s3_0");
            case NOTIFY -> notifyMessage;
            default -> null;
        };
        if (prompt != null) {
            int boxWidth = Math.min(160, font().width(AcademyFont.of(prompt)) + 10);
            int x = width / 2 - boxWidth / 2, y = graphics.guiHeight() / 2 + 10;
            graphics.fill(x, y, x + boxWidth, y + 18, PANEL_FILL);
            graphics.drawString(font(), AcademyFont.of(prompt), x + 5, y + 5, LINE, false);
        }
    }

    private static net.minecraft.client.gui.Font font() {
        return Minecraft.getInstance().font;
    }

    // CLICK HANDLING -- InteractionKeyMappingTriggered instead of raw MouseButton so this respects
    // rebound keymappings the same way vanilla interaction does, and cancelling it here (rather
    // than a raw MouseButton.Pre) is scoped to just "Use Item", leaving Attack/Pick Block alone.
    @SubscribeEvent
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (phase == Phase.INACTIVE || !event.isUseItem()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) {
            return;
        }
        event.setCanceled(true);
        if (awaitingReply) {
            return;
        }

        switch (phase) {
            case START -> handleStartClick(mc);
            case DO_MATRIX_LINK -> handleDoMatrixLinkClick(mc);
            case DO_NODE_LINK -> handleDoNodeLinkClick(mc);
            default -> {
            }
        }
    }

    private static BlockPos targetedBlock(Minecraft mc) {
        if (mc.hitResult instanceof BlockHitResult blockHit && blockHit.getType() == HitResult.Type.BLOCK) {
            return blockHit.getBlockPos();
        }
        return null;
    }

    private static void handleStartClick(Minecraft mc) {
        BlockPos pos = targetedBlock(mc);
        if (pos == null || mc.level == null) {
            dispose();
            return;
        }
        Level level = mc.level;
        if (level.getBlockEntity(pos) instanceof NodeBlockEntity node) {
            nodePos = node.getBlockPos();
            openPasswordScreen(Phase.AUTHORIZE_NODE,
                    Component.translatable("gui.academycraft.terminal.freq_transmitter.auth_node_title"),
                    Component.literal(node.getNodeName()));
            return;
        }
        var matrix = MatrixBlock.resolve(level, pos);
        if (matrix != null) {
            matrixPos = matrix.getBlockPos();
            enterPhase(Phase.AWAIT_MATRIX_INFO);
            PacketDistributor.sendToServer(new ServerboundRequestMatrixInfoPayload(matrixPos));
            return;
        }
        notifyThenDispose("e4");
    }

    public static void handleMatrixInfo(ClientboundMatrixInfoPayload payload) {
        if (phase != Phase.AWAIT_MATRIX_INFO || matrixPos == null || !matrixPos.equals(payload.pos())) {
            return;
        }
        if (!payload.hasNetwork()) {
            notifyThenDispose("e0");
            return;
        }
        ssid = payload.ssid();
        openPasswordScreen(Phase.AUTHORIZE_MATRIX,
                Component.translatable("gui.academycraft.terminal.freq_transmitter.auth_matrix_title"),
                Component.literal(ssid));
    }

    private static void openPasswordScreen(Phase authPhase, Component title, Component subtitle) {
        enterPhase(authPhase);
        Minecraft.getInstance().setScreen(new FreqTransmitterPasswordScreen(title, subtitle,
                FreqTransmitterController::onPasswordSubmitted, FreqTransmitterController::dispose));
    }

    private static void onPasswordSubmitted(String enteredPassword) {
        password = enteredPassword;
        Minecraft.getInstance().setScreen(null);
        if (phase == Phase.AUTHORIZE_MATRIX) {
            enterPhase(Phase.DO_MATRIX_LINK);
        } else if (phase == Phase.AUTHORIZE_NODE) {
            enterPhase(Phase.DO_NODE_LINK);
        }
    }

    private static void handleDoMatrixLinkClick(Minecraft mc) {
        BlockPos pos = targetedBlock(mc);
        if (pos == null || mc.level == null || !(mc.level.getBlockEntity(pos) instanceof NodeBlockEntity)) {
            notifyThenDispose("e4");
            return;
        }
        pendingTargetPos = pos;
        awaitingReply = true;
        PacketDistributor.sendToServer(new ServerboundNodeConnectPayload(pos, matrixPos, password));
    }

    public static void handleNodeLinkResult(ClientboundNearbyMatricesPayload payload) {
        if (phase != Phase.DO_MATRIX_LINK || !awaitingReply || pendingTargetPos == null
                || !pendingTargetPos.equals(payload.nodePos())) {
            return;
        }
        awaitingReply = false;
        boolean success = payload.linked() && matrixPos.equals(payload.linkedMatrixPos());
        if (success) {
            notifyThenReturn("e6", Phase.DO_MATRIX_LINK);
        } else {
            notifyThenDispose("e2");
        }
    }

    private static void handleDoNodeLinkClick(Minecraft mc) {
        BlockPos pos = targetedBlock(mc);
        if (pos == null || mc.level == null) {
            notifyThenDispose("e4");
            return;
        }
        BlockEntity target = mc.level.getBlockEntity(pos);
        if (!(target instanceof IWirelessGenerator) && !(target instanceof IWirelessReceiver)) {
            notifyThenDispose("e4");
            return;
        }
        pendingTargetPos = pos;
        awaitingReply = true;
        PacketDistributor.sendToServer(new ServerboundFreqLinkUserPayload(pos, nodePos, password));
    }

    public static void handleUserLinkResult(ClientboundFreqLinkResultPayload payload) {
        if (phase != Phase.DO_NODE_LINK || !awaitingReply || pendingTargetPos == null
                || !pendingTargetPos.equals(payload.userPos()) || !nodePos.equals(payload.nodePos())) {
            return;
        }
        awaitingReply = false;
        if (payload.success()) {
            notifyThenReturn("e6", Phase.DO_NODE_LINK);
        } else {
            notifyThenDispose("e3");
        }
    }
}
