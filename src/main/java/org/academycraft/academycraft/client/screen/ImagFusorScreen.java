package org.academycraft.academycraft.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.block.menu.ImagFusorMenu;
import org.academycraft.academycraft.network.ClientboundNearbyNodesPayload;
import org.academycraft.academycraft.network.ServerboundReceiverConnectPayload;
import org.academycraft.academycraft.network.ServerboundReceiverDisconnectPayload;
import org.academycraft.academycraft.network.ServerboundRequestNearbyNodesPayload;

import java.util.List;

/**
 * Mirrors {@code cn.academy.crafting.client.ui.GuiImagFusor} using the real layout from
 * {@code guis/rework/page_imagfusor.xml} (not guessed): the same 176x187
 * {@code parent_background.png}/{@code ui_inventory.png} pair as {@link MetalFormerScreen}, plus
 * this machine's own {@code ui_imagfusor.png} overlay (IN/OUT/imag-in/imag-out/battery slot art),
 * a center-aligned {@code text_imagneeded} label at the XML's real (68,12) 44x12 box (shows the
 * current recipe's required mB, or "IDLE" when {@code SLOT_INPUT} doesn't match one), and a
 * left-to-right progress bar at the XML's real (0,47) using {@code progress_fusor.png} (126x30,
 * 2x-scale like {@link MetalFormerScreen}'s own progress texture).
 * <p>
 * Same Wireless tab page (shared {@link WirelessPageWidget}) as {@link MetalFormerScreen}/
 * {@link NodeScreen} -- the wireless payloads are keyed by the receiver's {@code BlockPos}, not
 * typed to a specific block entity, so they're reused here as-is.
 * <p>
 * Side info panel has TWO histogram bars (energy + liquid), unlike Metal Former's one -- real
 * colors from {@code TechUI.scala}'s {@code histEnergy}/{@code histPhaseLiquid}.
 */
public class ImagFusorScreen extends AbstractContainerScreen<ImagFusorMenu> {

    private enum Page { MACHINE, WIRELESS }

    private static final ResourceLocation PARENT_BACKGROUND =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/parent/parent_background.png");
    private static final ResourceLocation UI_INVENTORY =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/ui/ui_inventory.png");
    private static final ResourceLocation UI_IMAG_FUSOR =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/ui/ui_imagfusor.png");
    private static final ResourceLocation PROGRESS_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/container/imag_fusor/progress.png");
    private static final ResourceLocation ICON_INV =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/icons/icon_inv.png");
    private static final ResourceLocation ICON_WIRELESS =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/icons/icon_wireless.png");
    private static final ResourceLocation ICON_TONODE =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/gui/sprites/icons/icon_tonode.png");
    private static final int TEX_WIDTH = 352, TEX_HEIGHT = 374;
    private static final int PROGRESS_TEX_WIDTH = 126, PROGRESS_TEX_HEIGHT = 30;
    private static final int TAB_ICON_TEX_SIZE = 48;

    // page_imagfusor.xml's real text_imagneeded/progress transforms.
    private static final int LABEL_X = 68, LABEL_Y = 12, LABEL_WIDTH = 44, LABEL_HEIGHT = 12;
    private static final int BAR_X = 55, BAR_Y = 47, BAR_WIDTH = 64, BAR_HEIGHT = 15;

    private static final int TAB_X = -24, TAB_Y = 2, TAB_SIZE = 16;
    private static final int OVERLAY_X = 4, OVERLAY_Y = 2, OVERLAY_WIDTH = 168, OVERLAY_HEIGHT = 185;
    private static final int POLL_INTERVAL_TICKS = 40;
    private static final int LINE = 0xFFFFFFFF;
    // Real colors from TechUI.scala's histEnergy/histPhaseLiquid.
    private static final int ENERGY_COLOR = 0xFF25C4FF;
    private static final int LIQUID_COLOR = 0xFF7680DE;
    private static final int INFO_PANEL_WIDTH = 90;
    private static final int INFO_PANEL_GAP = 8;
    // Same knob as MetalFormerScreen's own GRAPH_Y -- see its comment.
    private static final int GRAPH_Y = -18;
    private static final int INFO_PANEL_HEIGHT = 104;

    private final BlockPos pos;
    private Page page = Page.MACHINE;
    private final WirelessPageWidget wireless = new WirelessPageWidget(ICON_TONODE, false);
    private boolean linked;
    private BlockPos linkedNodePos;
    private int pollTicker;

    public ImagFusorScreen(ImagFusorMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.pos = menu.getBlockEntityPos();
        imageWidth = 176;
        imageHeight = 187;
        inventoryLabelY = 105;
    }

    @Override
    protected void init() {
        super.init();
        PacketDistributor.sendToServer(new ServerboundRequestNearbyNodesPayload(pos));
        syncWidgets();
    }

    public static void handleNearby(ClientboundNearbyNodesPayload payload) {
        if (net.minecraft.client.Minecraft.getInstance().screen instanceof ImagFusorScreen screen && screen.pos.equals(payload.userPos())) {
            screen.linked = payload.linked();
            screen.linkedNodePos = payload.linkedNodePos();
            List<WirelessPageWidget.Row> rows = payload.nodes().stream()
                    .map(n -> new WirelessPageWidget.Row(n.pos(), Component.literal(n.name()), n.full(), false))
                    .toList();
            Component connectedLabel = screen.linked
                    ? payload.nodes().stream().filter(n -> n.pos().equals(screen.linkedNodePos)).findFirst()
                            .map(n -> (Component) Component.literal(n.name()))
                            .orElseGet(() -> Component.literal(screen.linkedNodePos.toShortString()))
                    : Component.translatable("gui.academycraft.wireless.unconnected");
            screen.wireless.updateData(rows, screen.linked, screen.linkedNodePos, connectedLabel);
            screen.syncWidgets();
        }
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (++pollTicker >= POLL_INTERVAL_TICKS) {
            pollTicker = 0;
            PacketDistributor.sendToServer(new ServerboundRequestNearbyNodesPayload(pos));
        }
    }

    private boolean isOverTab(double mouseX, double mouseY, int index) {
        int x = leftPos + TAB_X;
        int y = topPos + TAB_Y + index * (TAB_SIZE + 2);
        return mouseX >= x && mouseX <= x + TAB_SIZE && mouseY >= y && mouseY <= y + TAB_SIZE;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (isOverTab(mouseX, mouseY, 0) && page != Page.MACHINE) {
                page = Page.MACHINE;
                syncWidgets();
                return true;
            }
            if (isOverTab(mouseX, mouseY, 1) && page != Page.WIRELESS) {
                page = Page.WIRELESS;
                syncWidgets();
                return true;
            }
            if (page == Page.WIRELESS) {
                boolean handled = wireless.mouseClicked(mouseX, mouseY, leftPos + OVERLAY_X, topPos + OVERLAY_Y, OVERLAY_WIDTH, OVERLAY_HEIGHT,
                        (row, password) -> PacketDistributor.sendToServer(new ServerboundReceiverConnectPayload(pos, row.pos())),
                        () -> PacketDistributor.sendToServer(new ServerboundReceiverDisconnectPayload(pos)),
                        row -> "");
                if (handled) {
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void syncWidgets() {
        clearWidgets();
    }

    /** Same reasoning as MetalFormerScreen.renderLabels -- the real texture already carries branding. */
    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
    }

    /** Same reasoning as MetalFormerScreen.renderSlot/renderSlotHighlight -- hide slots on the Wireless page. */
    @Override
    protected void renderSlot(GuiGraphics graphics, net.minecraft.world.inventory.Slot slot) {
        if (page != Page.WIRELESS) {
            super.renderSlot(graphics, slot);
        }
    }

    @Override
    protected void renderSlotHighlight(GuiGraphics graphics, net.minecraft.world.inventory.Slot slot, int mouseX, int mouseY, float partialTick) {
        if (page != Page.WIRELESS) {
            super.renderSlotHighlight(graphics, slot, mouseX, mouseY, partialTick);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(PARENT_BACKGROUND, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);
        if (page == Page.WIRELESS) {
            return;
        }
        graphics.blit(UI_INVENTORY, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);
        graphics.blit(UI_IMAG_FUSOR, leftPos, topPos, imageWidth, imageHeight, 0, 0, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);

        float progress = menu.getProgress();
        if (progress > 0) {
            int filledWidth = Math.max(1, (int) (BAR_WIDTH * progress));
            int texFilledWidth = Math.max(1, (int) (PROGRESS_TEX_WIDTH * progress));
            graphics.blit(PROGRESS_TEXTURE, leftPos + BAR_X, topPos + BAR_Y, filledWidth, BAR_HEIGHT,
                    0, 0, texFilledWidth, PROGRESS_TEX_HEIGHT, PROGRESS_TEX_WIDTH, PROGRESS_TEX_HEIGHT);
        }

        int required = menu.getRequiredLiquid();
        Component label = required <= 0
                ? Component.translatable("gui.academycraft.imag_fusor.idle")
                : Component.translatable("gui.academycraft.imag_fusor.needed", required);
        int textWidth = font.width(AcademyFont.of(label));
        graphics.drawString(font, AcademyFont.of(label),
                leftPos + LABEL_X + (LABEL_WIDTH - textWidth) / 2, topPos + LABEL_Y + (LABEL_HEIGHT - font.lineHeight) / 2,
                0xCCFFFFFF, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        if (page == Page.WIRELESS) {
            wireless.render(graphics, font, leftPos + OVERLAY_X, topPos + OVERLAY_Y, OVERLAY_WIDTH, OVERLAY_HEIGHT, mouseX, mouseY);
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(ICON_INV, leftPos + TAB_X, topPos + TAB_Y, TAB_SIZE, TAB_SIZE,
                0, 0, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE);
        graphics.blit(ICON_WIRELESS, leftPos + TAB_X, topPos + TAB_Y + TAB_SIZE + 2, TAB_SIZE, TAB_SIZE,
                0, 0, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE, TAB_ICON_TEX_SIZE);

        int infoX = leftPos + imageWidth + INFO_PANEL_GAP;
        graphics.hLine(infoX, infoX + INFO_PANEL_WIDTH - 1, topPos, LINE);
        graphics.hLine(infoX, infoX + INFO_PANEL_WIDTH - 1, topPos + INFO_PANEL_HEIGHT - 1, LINE);
        drawInfoGraph(graphics, infoX, topPos);

        if (page != Page.WIRELESS) {
            renderTooltip(graphics, mouseX, mouseY);
        }
    }

    private void drawInfoGraph(GuiGraphics graphics, int x, int y) {
        double energyPct = menu.getMaxEnergy() <= 0 ? 0 : menu.getEnergy() / menu.getMaxEnergy();
        double liquidPct = menu.getTankSize() <= 0 ? 0 : (double) menu.getLiquidAmount() / menu.getTankSize();
        int graphBottom = HistogramGraph.render(graphics, x + 3, y + GRAPH_Y,
                new HistogramGraph.Bar(energyPct, ENERGY_COLOR), new HistogramGraph.Bar(liquidPct, LIQUID_COLOR));

        int legendY = y + GRAPH_Y + graphBottom + 6;
        graphics.fill(x + 2, legendY, x + 8, legendY + 6, ENERGY_COLOR);
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.imag_fusor.energy", (int) menu.getEnergy())), x + 12, legendY - 1, LINE, false);

        int legendY2 = legendY + 10;
        graphics.fill(x + 2, legendY2, x + 8, legendY2 + 6, LIQUID_COLOR);
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.imag_fusor.liquid", menu.getLiquidAmount(), menu.getTankSize())), x + 12, legendY2 - 1, LINE, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
